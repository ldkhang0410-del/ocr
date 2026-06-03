package com.eddie.ocr.infrastructure.engine;

import com.eddie.ocr.domain.OcrEngineType;
import com.eddie.ocr.domain.OcrWarningCode;
import com.eddie.ocr.infrastructure.config.OcrProperties;
import com.eddie.ocr.infrastructure.image.PreprocessedImage;
import jakarta.annotation.PostConstruct;
import java.awt.image.BufferedImage;
import java.util.List;
import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Tesseract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TesseractOcrEngine implements OcrEngine {

    private static final Logger log = LoggerFactory.getLogger(TesseractOcrEngine.class);

    private final OcrProperties properties;

    public TesseractOcrEngine(OcrProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void configureNativeLibraryPath() {
        String libraryPath = properties.getTesseract().getLibraryPath();
        if (libraryPath == null || libraryPath.isBlank()) {
            return;
        }
        // tess4j loads libtesseract via JNA; prepend the configured dir so JNA finds it
        // (e.g. Homebrew's /opt/homebrew/lib, which is not on JNA's default search path).
        String existing = System.getProperty("jna.library.path");
        String updated = (existing == null || existing.isBlank())
                ? libraryPath
                : libraryPath + java.io.File.pathSeparator + existing;
        System.setProperty("jna.library.path", updated);
        log.info("Set jna.library.path for Tesseract native lib: {}", updated);
    }

    @Override
    public OcrEngineType type() {
        return OcrEngineType.TESSERACT;
    }

    @Override
    public boolean isAvailable() {
        return properties.getTesseract().isEnabled();
    }

    @Override
    public OcrEngineResult recognize(BufferedImage original, List<PreprocessedImage> variants) {
        if (!isAvailable()) {
            return OcrEngineResult.empty(type(), List.of(OcrWarningCode.FALLBACK_FAILED));
        }
        BufferedImage bestInput = variants.stream()
                .filter(variant -> "threshold".equals(variant.name()) || "grayscale".equals(variant.name()))
                .findFirst()
                .map(PreprocessedImage::image)
                .orElse(original);
        try {
            ITesseract tesseract = new Tesseract();
            tesseract.setDatapath(properties.getTesseract().getTessdataPath());
            tesseract.setLanguage(properties.getTesseract().getLanguages());
            String text = tesseract.doOCR(bestInput);
            return new OcrEngineResult(type(), text == null ? "" : text.trim(), text == null || text.isBlank() ? 0.0 : 0.65,
                    List.of(), List.of());
        } catch (Throwable ex) {
            log.warn("Tesseract fallback failed: {}", ex.toString(), ex);
            return OcrEngineResult.empty(type(), List.of(OcrWarningCode.FALLBACK_FAILED));
        }
    }
}
