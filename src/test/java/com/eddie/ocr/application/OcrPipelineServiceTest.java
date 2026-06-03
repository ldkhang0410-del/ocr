package com.eddie.ocr.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.domain.OcrEngineType;
import com.eddie.ocr.infrastructure.engine.OcrEngineResult;
import com.eddie.ocr.infrastructure.engine.OcrEngineRouter;
import com.eddie.ocr.infrastructure.extraction.DocumentTypeClassifier;
import com.eddie.ocr.infrastructure.extraction.FieldExtractionService;
import com.eddie.ocr.infrastructure.image.ImageQualityAnalyzer;
import com.eddie.ocr.infrastructure.image.OpenCvImagePreprocessor;
import com.eddie.ocr.infrastructure.image.PdfToImageConverter;
import com.eddie.ocr.infrastructure.image.PreprocessedImage;
import com.eddie.ocr.infrastructure.persistence.OcrJobEntity;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import com.eddie.ocr.infrastructure.qr.ZxingQrReader;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;

class OcrPipelineServiceTest {

    @TempDir
    java.nio.file.Path tempDir;

    @Test
    void readsQrBeforeOcrRecognition() throws Exception {
        PdfToImageConverter pdf = mock(PdfToImageConverter.class);
        ImageQualityAnalyzer quality = mock(ImageQualityAnalyzer.class);
        OpenCvImagePreprocessor preprocessor = mock(OpenCvImagePreprocessor.class);
        ZxingQrReader qrReader = mock(ZxingQrReader.class);
        OcrEngineRouter router = mock(OcrEngineRouter.class);
        DocumentTypeClassifier classifier = mock(DocumentTypeClassifier.class);
        FieldExtractionService fields = mock(FieldExtractionService.class);
        OcrPipelineService pipeline = new OcrPipelineService(pdf, quality, preprocessor, qrReader, router, classifier, fields);

        BufferedImage image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        java.nio.file.Path imagePath = tempDir.resolve("sample.png");
        ImageIO.write(image, "png", Files.newOutputStream(imagePath));
        List<PreprocessedImage> variants = List.of(new PreprocessedImage("original", image));
        OcrEngineResult primary = new OcrEngineResult(OcrEngineType.PADDLE_ONNX, "Căn cước công dân", 0.9, List.of(), List.of());
        when(quality.analyze(any())).thenReturn(new ImageQualityAnalyzer.ImageQuality(0.2, 0.7, 0, true, List.of()));
        when(preprocessor.createPreprocessingVariants(any())).thenReturn(variants);
        when(qrReader.read(variants)).thenReturn(OcrQrResult.notFound());
        when(router.recognize(any(), any())).thenReturn(new OcrEngineRouter.RoutedOcrResult(primary, null, primary, List.of()));
        when(classifier.classify(any(), any(), any())).thenReturn(OcrDocumentType.CCCD_FRONT);
        when(fields.extract(any(), any(), any())).thenReturn(Map.of());

        OcrJobEntity job = new OcrJobEntity();
        job.setJobId("ocr_test_pipeline");
        job.setStoredFilePath(imagePath.toString());

        assertThat(pipeline.process(job, (progress, step) -> {
        }).documentType()).isEqualTo(OcrDocumentType.CCCD_FRONT);

        InOrder inOrder = inOrder(qrReader, router);
        inOrder.verify(qrReader).read(variants);
        inOrder.verify(router).recognize(any(), any());
    }
}
