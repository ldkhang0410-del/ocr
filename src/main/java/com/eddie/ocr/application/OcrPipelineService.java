package com.eddie.ocr.application;

import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.domain.OcrFieldResult;
import com.eddie.ocr.domain.OcrJobResult;
import com.eddie.ocr.domain.OcrJobStatus;
import com.eddie.ocr.domain.OcrWarningCode;
import com.eddie.ocr.infrastructure.engine.OcrEngineRouter;
import com.eddie.ocr.infrastructure.engine.OcrEngineRouter.RoutedOcrResult;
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
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Service;

@Service
public class OcrPipelineService {

    private final PdfToImageConverter pdfToImageConverter;
    private final ImageQualityAnalyzer qualityAnalyzer;
    private final OpenCvImagePreprocessor preprocessor;
    private final ZxingQrReader qrReader;
    private final OcrEngineRouter engineRouter;
    private final DocumentTypeClassifier classifier;
    private final FieldExtractionService fieldExtractionService;

    public OcrPipelineService(
            PdfToImageConverter pdfToImageConverter,
            ImageQualityAnalyzer qualityAnalyzer,
            OpenCvImagePreprocessor preprocessor,
            ZxingQrReader qrReader,
            OcrEngineRouter engineRouter,
            DocumentTypeClassifier classifier,
            FieldExtractionService fieldExtractionService
    ) {
        this.pdfToImageConverter = pdfToImageConverter;
        this.qualityAnalyzer = qualityAnalyzer;
        this.preprocessor = preprocessor;
        this.qrReader = qrReader;
        this.engineRouter = engineRouter;
        this.classifier = classifier;
        this.fieldExtractionService = fieldExtractionService;
    }

    public OcrJobResult process(OcrJobEntity job, BiConsumer<Integer, String> progress) {
        Instant started = Instant.now();
        List<OcrWarningCode> warnings = new ArrayList<>();
        progress.accept(10, "FILE_VALIDATION");
        BufferedImage image = readInputImage(job.getStoredFilePath());

        progress.accept(20, "IMAGE_QUALITY_ANALYSIS");
        ImageQualityAnalyzer.ImageQuality quality = qualityAnalyzer.analyze(image);
        warnings.addAll(quality.warnings());

        progress.accept(30, "IMAGE_PREPROCESSING");
        List<PreprocessedImage> variants = preprocessor.createPreprocessingVariants(image);

        progress.accept(40, "QR_READING");
        OcrQrResult qrResult = qrReader.read(variants);

        progress.accept(60, "OCR_RECOGNITION");
        RoutedOcrResult routed = engineRouter.recognize(image, variants);
        warnings.addAll(routed.warnings());

        progress.accept(75, "DOCUMENT_CLASSIFICATION");
        OcrDocumentType documentType = classifier.classify(job.getDocumentTypeHint(), qrResult, routed.best().fullText());
        if (documentType == OcrDocumentType.UNKNOWN) {
            warnings.add(OcrWarningCode.DOCUMENT_TYPE_UNKNOWN);
        }

        progress.accept(85, "FIELD_EXTRACTION");
        Map<String, OcrFieldResult> fields = fieldExtractionService.extract(documentType, routed.best().fullText(), qrResult);
        warnings.addAll(validateFields(documentType, fields, qrResult));

        progress.accept(95, "RESULT_SERIALIZATION");
        Map<String, Object> qr = new LinkedHashMap<>();
        qr.put("found", qrResult.found());
        qr.put("raw", qrResult.raw());
        qr.put("parsed", qrResult.parsed());
        long elapsed = Duration.between(started, Instant.now()).toMillis();
        return new OcrJobResult(
                job.getJobId(),
                OcrJobStatus.DONE,
                documentType,
                routed.primary().engineType().name(),
                routed.fallback() == null ? null : routed.fallback().engineType().name(),
                routed.runtime(),
                quality.toMap(),
                qr,
                routed.best().fullText(),
                routed.best().confidence(),
                fields,
                warnings.stream().distinct().toList(),
                elapsed
        );
    }

    private BufferedImage readInputImage(String storedFilePath) {
        Path path = Path.of(storedFilePath);
        if (storedFilePath.toLowerCase().endsWith(".pdf")) {
            return pdfToImageConverter.firstPage(path);
        }
        try {
            BufferedImage image = ImageIO.read(path.toFile());
            if (image == null) {
                throw new IOException("Unsupported image content");
            }
            return image;
        } catch (IOException ex) {
            throw new com.eddie.ocr.domain.OcrException(
                    com.eddie.ocr.domain.OcrErrorCode.IMAGE_CONVERSION_FAILED,
                    "Unable to read OCR image input",
                    ex
            );
        }
    }

    private List<OcrWarningCode> validateFields(
            OcrDocumentType documentType,
            Map<String, OcrFieldResult> fields,
            OcrQrResult qrResult
    ) {
        List<OcrWarningCode> warnings = new ArrayList<>();
        if ((documentType == OcrDocumentType.CCCD_FRONT || documentType == OcrDocumentType.CITIZEN_ID)
                && (!fields.containsKey("idNumber") || !fields.containsKey("fullName"))) {
            warnings.add(OcrWarningCode.MISSING_REQUIRED_FIELD);
        }
        if (qrResult.found() && qrResult.parsed().containsKey("idNumber") && fields.containsKey("idNumber")) {
            String qrId = qrResult.parsed().get("idNumber").replaceAll("\\D", "");
            String fieldId = fields.get("idNumber").value().replaceAll("\\D", "");
            if (!qrId.equals(fieldId)) {
                warnings.add(OcrWarningCode.QR_OCR_MISMATCH);
            }
        }
        fields.forEach((name, field) -> {
            if (field.confidence() < 0.75) {
                warnings.add("address".equalsIgnoreCase(name)
                        ? OcrWarningCode.ADDRESS_LOW_CONFIDENCE
                        : OcrWarningCode.LOW_CONFIDENCE);
            }
        });
        return warnings;
    }
}
