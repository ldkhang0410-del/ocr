package com.eddie.ocr.infrastructure.engine;

import com.eddie.ocr.infrastructure.config.OcrProperties;
import com.eddie.ocr.infrastructure.image.PreprocessedImage;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class OcrEngineRouter {

    private final PaddleOnnxOcrEngine paddle;
    private final TesseractOcrEngine tesseract;
    private final OcrProperties properties;

    public OcrEngineRouter(PaddleOnnxOcrEngine paddle, TesseractOcrEngine tesseract, OcrProperties properties) {
        this.paddle = paddle;
        this.tesseract = tesseract;
        this.properties = properties;
    }

    public RoutedOcrResult recognize(BufferedImage original, List<PreprocessedImage> variants) {
        if (!paddle.isAvailable()) {
            if (tesseract.isAvailable()) {
                OcrEngineResult primary = tesseract.recognize(original, variants);
                return new RoutedOcrResult(primary, null, primary, primary.warnings());
            }
            OcrEngineResult empty = OcrEngineResult.empty(
                    com.eddie.ocr.domain.OcrEngineType.PADDLE_ONNX,
                    List.of(com.eddie.ocr.domain.OcrWarningCode.OCR_MODEL_NOT_FOUND)
            );
            return new RoutedOcrResult(empty, null, empty, empty.warnings());
        }

        OcrEngineResult primary = paddle.recognize(original, variants);
        OcrEngineResult fallback = null;
        boolean needsFallback = !primary.hasUsableText()
                || primary.confidence() < properties.getPaddle().getConfidenceThreshold();
        if (needsFallback && tesseract.isAvailable()) {
            fallback = tesseract.recognize(original, variants);
        }
        OcrEngineResult best = chooseBest(primary, fallback);
        List<com.eddie.ocr.domain.OcrWarningCode> warnings = new ArrayList<>();
        warnings.addAll(primary.warnings());
        if (fallback != null) {
            warnings.addAll(fallback.warnings());
        }
        return new RoutedOcrResult(primary, fallback, best, warnings);
    }

    private OcrEngineResult chooseBest(OcrEngineResult primary, OcrEngineResult fallback) {
        if (fallback == null || !fallback.hasUsableText()) {
            return primary;
        }
        if (!primary.hasUsableText() || fallback.confidence() > primary.confidence()) {
            return fallback;
        }
        return primary;
    }

    public record RoutedOcrResult(
            OcrEngineResult primary,
            OcrEngineResult fallback,
            OcrEngineResult best,
            List<com.eddie.ocr.domain.OcrWarningCode> warnings
    ) {
        public String runtime() {
            return best.engineType() == com.eddie.ocr.domain.OcrEngineType.TESSERACT
                    ? "TESSERACT_NATIVE_CPU"
                    : "ONNX_RUNTIME_JAVA_CPU";
        }
    }
}
