package com.eddie.ocr.domain;

import java.util.List;
import java.util.Map;

public record OcrJobResult(
        String jobId,
        OcrJobStatus status,
        OcrDocumentType documentType,
        String enginePrimary,
        String engineFallback,
        String runtime,
        Map<String, Object> quality,
        Map<String, Object> qr,
        String fullText,
        double confidence,
        Map<String, OcrFieldResult> fields,
        List<OcrWarningCode> warnings,
        long processingTimeMs
) {
}
