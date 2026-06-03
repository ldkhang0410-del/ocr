package com.eddie.ocr.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.eddie.ocr.domain.OcrEngineType;
import com.eddie.ocr.domain.OcrWarningCode;
import com.eddie.ocr.infrastructure.config.OcrProperties;
import com.eddie.ocr.infrastructure.engine.OcrEngineResult;
import com.eddie.ocr.infrastructure.engine.OcrEngineRouter;
import com.eddie.ocr.infrastructure.engine.PaddleOnnxOcrEngine;
import com.eddie.ocr.infrastructure.engine.TesseractOcrEngine;
import com.eddie.ocr.infrastructure.image.PreprocessedImage;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

class OcrEngineRouterTest {

    @Test
    void lowPrimaryConfidenceTriggersFallback() {
        PaddleOnnxOcrEngine paddle = mock(PaddleOnnxOcrEngine.class);
        TesseractOcrEngine tesseract = mock(TesseractOcrEngine.class);
        OcrProperties properties = new OcrProperties();
        properties.getPaddle().setConfidenceThreshold(0.8);
        OcrEngineRouter router = new OcrEngineRouter(paddle, tesseract, properties);
        BufferedImage image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        List<PreprocessedImage> variants = List.of(new PreprocessedImage("original", image));
        when(paddle.isAvailable()).thenReturn(true);
        when(paddle.recognize(any(), any())).thenReturn(new OcrEngineResult(OcrEngineType.PADDLE_ONNX, "weak", 0.3, List.of(), List.of()));
        when(tesseract.isAvailable()).thenReturn(true);
        when(tesseract.recognize(any(), any())).thenReturn(new OcrEngineResult(OcrEngineType.TESSERACT, "better", 0.65, List.of(), List.of()));

        OcrEngineRouter.RoutedOcrResult result = router.recognize(image, variants);

        verify(tesseract).recognize(any(), any());
        assertThat(result.best().engineType()).isEqualTo(OcrEngineType.TESSERACT);
    }

    @Test
    void disabledPaddleUsesTesseractWithoutModelWarning() {
        PaddleOnnxOcrEngine paddle = mock(PaddleOnnxOcrEngine.class);
        TesseractOcrEngine tesseract = mock(TesseractOcrEngine.class);
        OcrEngineRouter router = new OcrEngineRouter(paddle, tesseract, new OcrProperties());
        BufferedImage image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        List<PreprocessedImage> variants = List.of(new PreprocessedImage("original", image));
        when(paddle.isAvailable()).thenReturn(false);
        when(tesseract.isAvailable()).thenReturn(true);
        when(tesseract.recognize(any(), any())).thenReturn(new OcrEngineResult(OcrEngineType.TESSERACT, "ok", 0.65, List.of(), List.of()));

        OcrEngineRouter.RoutedOcrResult result = router.recognize(image, variants);

        verify(paddle, never()).recognize(any(), any());
        assertThat(result.best().engineType()).isEqualTo(OcrEngineType.TESSERACT);
        assertThat(result.warnings()).doesNotContain(OcrWarningCode.OCR_MODEL_NOT_FOUND);
        assertThat(result.runtime()).isEqualTo("TESSERACT_NATIVE_CPU");
    }
}
