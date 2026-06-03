package com.eddie.ocr.infrastructure.engine;

import com.eddie.ocr.infrastructure.config.OcrProperties;
import com.eddie.ocr.infrastructure.extraction.template.FieldOcrProfile;
import java.awt.image.BufferedImage;
import java.util.List;
import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Tesseract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Default {@link FieldOcrRecognizer}: runs each field crop through Tesseract with a per-field
 * character whitelist and single-line page-segmentation mode for accuracy on tight crops, and falls
 * back to the shared {@link OcrEngineRouter} (Paddle/Tesseract) when Tesseract is unavailable.
 *
 * <p>Whitelisting only applies at the Tesseract layer; for any engine, {@link FieldOcrProfile#cleanup}
 * is the engine-agnostic safety net the orchestrator applies to the returned text.
 */
@Service
public class TesseractFieldOcrRecognizer implements FieldOcrRecognizer {

    private static final Logger log = LoggerFactory.getLogger(TesseractFieldOcrRecognizer.class);
    private static final double TESSERACT_FIELD_CONFIDENCE = 0.7;

    private final OcrProperties properties;
    private final OcrEngineRouter engineRouter;

    public TesseractFieldOcrRecognizer(OcrProperties properties, OcrEngineRouter engineRouter) {
        this.properties = properties;
        this.engineRouter = engineRouter;
    }

    @Override
    public FieldOcrText recognize(BufferedImage crop, FieldOcrProfile profile) {
        if (crop == null) {
            return FieldOcrText.empty();
        }
        if (properties.getTesseract().isEnabled()) {
            FieldOcrText viaTesseract = recognizeWithTesseract(crop, profile);
            if (viaTesseract != null) {
                return viaTesseract;
            }
        }
        return recognizeWithRouter(crop);
    }

    private FieldOcrText recognizeWithTesseract(BufferedImage crop, FieldOcrProfile profile) {
        try {
            ITesseract tesseract = new Tesseract();
            tesseract.setDatapath(properties.getTesseract().getTessdataPath());
            tesseract.setLanguage(properties.getTesseract().getLanguages());
            tesseract.setPageSegMode(profile.pageSegMode());
            if (profile.tesseractWhitelist() != null) {
                tesseract.setVariable("tessedit_char_whitelist", profile.tesseractWhitelist());
            }
            String text = tesseract.doOCR(crop);
            return new FieldOcrText(text == null ? "" : text.trim(),
                    text == null || text.isBlank() ? 0.0 : TESSERACT_FIELD_CONFIDENCE);
        } catch (Throwable ex) {
            // Native lib / tessdata missing, or recognition failed — fall back to the router.
            log.debug("Tesseract field OCR unavailable, falling back to router: {}", ex.toString());
            return null;
        }
    }

    private FieldOcrText recognizeWithRouter(BufferedImage crop) {
        try {
            OcrEngineRouter.RoutedOcrResult routed = engineRouter.recognize(crop, List.of());
            OcrEngineResult best = routed.best();
            if (best == null || !best.hasUsableText()) {
                return FieldOcrText.empty();
            }
            return new FieldOcrText(best.fullText().trim(), best.confidence());
        } catch (Throwable ex) {
            log.debug("Router field OCR failed: {}", ex.toString());
            return FieldOcrText.empty();
        }
    }
}
