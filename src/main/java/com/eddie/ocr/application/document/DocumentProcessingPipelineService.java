package com.eddie.ocr.application.document;

import com.eddie.ocr.application.document.field.FieldExtraction;
import com.eddie.ocr.application.document.field.TemplateFieldExtractionService;
import com.eddie.ocr.domain.DocumentJobStatus;
import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.infrastructure.extraction.DocumentTypeClassifier;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import com.eddie.ocr.infrastructure.qr.ZxingQrReader;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import org.springframework.stereotype.Service;

@Service
public class DocumentProcessingPipelineService {

    private static final double LOW_FIELD_CONFIDENCE = 0.75;

    private final DocumentPreprocessingService preprocessingService;
    private final ZxingQrReader qrReader;
    private final DocumentOcrInferenceService ocrInferenceService;
    private final MrzExtractionService mrzExtractionService;
    private final DocumentTypeClassifier classifier;
    private final TemplateFieldExtractionService fieldExtractionService;

    public DocumentProcessingPipelineService(
            DocumentPreprocessingService preprocessingService,
            ZxingQrReader qrReader,
            DocumentOcrInferenceService ocrInferenceService,
            MrzExtractionService mrzExtractionService,
            DocumentTypeClassifier classifier,
            TemplateFieldExtractionService fieldExtractionService
    ) {
        this.preprocessingService = preprocessingService;
        this.qrReader = qrReader;
        this.ocrInferenceService = ocrInferenceService;
        this.mrzExtractionService = mrzExtractionService;
        this.classifier = classifier;
        this.fieldExtractionService = fieldExtractionService;
    }

    public DocumentProcessingOutcome process(DocumentWorkerCommand command, BiConsumer<Integer, String> progress) {
        Instant started = Instant.now();

        progress.accept(10, "PREPROCESSING");
        PreprocessingResult preprocessing = preprocessingService.preprocess(command.inputs(), command.outputDir());

        progress.accept(30, "QR_READING");
        OcrQrResult qr = qrReader.read(preprocessing.variants());

        progress.accept(50, "OCR_RECOGNITION");
        OcrInferenceResult ocr = ocrInferenceService.recognize(preprocessing);

        progress.accept(65, "MRZ_EXTRACTION");
        MrzExtractionResult mrz = mrzExtractionService.extract(ocr.fullText());

        progress.accept(75, "DOCUMENT_CLASSIFICATION");
        OcrDocumentType hint = parseDocumentType(command.documentTypeHint());
        OcrDocumentType documentType = classifier.classify(hint, qr, ocr.fullText());

        progress.accept(85, "FIELD_EXTRACTION");
        Map<String, FieldExtraction> fields = fieldExtractionService.extract(
                documentType, preprocessing.image(), ocr.textBlocks(), qr, mrz, ocr.fullText(), command.outputDir());
        List<String> reviewReasons = reviewReasons(documentType, command.documentTypeHint(), fields, ocr, qr, mrz);
        boolean needsReview = !reviewReasons.isEmpty();

        progress.accept(95, "PERSISTING_RESULTS");
        long elapsed = Duration.between(started, Instant.now()).toMillis();
        return new DocumentProcessingOutcome(
                documentType,
                needsReview ? DocumentJobStatus.NEEDS_REVIEW : DocumentJobStatus.COMPLETED,
                needsReview,
                reviewReasons,
                preprocessing.artifacts(),
                qr,
                ocr,
                mrz,
                fields,
                elapsed
        );
    }

    private OcrDocumentType parseDocumentType(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT);
        if ("CCCD".equals(normalized) || "CITIZEN_ID_CARD".equals(normalized)) {
            return OcrDocumentType.CCCD_FRONT;
        }
        try {
            return OcrDocumentType.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return OcrDocumentType.UNKNOWN;
        }
    }

    private List<String> reviewReasons(
            OcrDocumentType documentType,
            String documentTypeHint,
            Map<String, FieldExtraction> fields,
            OcrInferenceResult ocr,
            OcrQrResult qr,
            MrzExtractionResult mrz
    ) {
        List<String> reasons = new ArrayList<>();
        boolean cccdLike = isCccdLike(documentType, documentTypeHint);
        if (fields.isEmpty()) {
            reasons.add("NO_FIELDS_EXTRACTED");
        }
        if (cccdLike) {
            require(fields, "idNumber", reasons);
            require(fields, "fullName", reasons);
            require(fields, "dateOfBirth", reasons);
            if (!fields.containsKey("placeOfResidence") && !fields.containsKey("address")) {
                reasons.add("MISSING_ADDRESS");
            }
            if (!fields.containsKey("placeOfOrigin") && documentType == OcrDocumentType.CCCD_FRONT) {
                reasons.add("MISSING_ORIGIN");
            }
        }
        fields.forEach((name, field) -> {
            if (field.confidence() < LOW_FIELD_CONFIDENCE) {
                reasons.add("LOW_CONFIDENCE_" + name);
            }
        });
        if (ocr.confidence() == null && !qr.found() && !mrz.found()) {
            reasons.add("NO_CONFIDENT_SOURCE");
        }
        if (qr.found() && fields.containsKey("idNumber") && qr.parsed().containsKey("idNumber")) {
            String qrId = qr.parsed().get("idNumber").replaceAll("\\D", "");
            String fieldId = fields.get("idNumber").normalizedValue().replaceAll("\\D", "");
            if (!qrId.equals(fieldId)) {
                reasons.add("QR_FIELD_CONFLICT_idNumber");
            }
        }
        return reasons.stream().distinct().toList();
    }

    private void require(Map<String, FieldExtraction> fields, String fieldName, List<String> reasons) {
        FieldExtraction value = fields.get(fieldName);
        if (value == null || value.normalizedValue() == null || value.normalizedValue().isBlank()) {
            reasons.add("MISSING_" + fieldName);
        }
    }

    private boolean isCccdLike(OcrDocumentType documentType, String documentTypeHint) {
        String hint = documentTypeHint == null ? "" : documentTypeHint.toUpperCase(Locale.ROOT);
        return documentType == OcrDocumentType.CCCD_FRONT
                || documentType == OcrDocumentType.CCCD_BACK
                || documentType == OcrDocumentType.CITIZEN_ID
                || hint.contains("CCCD")
                || hint.contains("CITIZEN");
    }
}
