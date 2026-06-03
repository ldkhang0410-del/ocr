package com.eddie.ocr.application.document;

import com.eddie.ocr.application.document.field.FieldExtraction;
import com.eddie.ocr.domain.DocumentJobStatus;
import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.util.List;
import java.util.Map;

public record DocumentProcessingOutcome(
        OcrDocumentType documentType,
        DocumentJobStatus finalStatus,
        boolean needsReview,
        List<String> reviewReasons,
        List<PreprocessingArtifact> artifacts,
        OcrQrResult qr,
        OcrInferenceResult ocr,
        MrzExtractionResult mrz,
        Map<String, FieldExtraction> fields,
        long processingTimeMs
) {
}
