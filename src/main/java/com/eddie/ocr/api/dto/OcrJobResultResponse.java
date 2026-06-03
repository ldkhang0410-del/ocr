package com.eddie.ocr.api.dto;

import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.domain.OcrJobStatus;
import java.util.List;
import java.util.Map;

public record OcrJobResultResponse(
        String jobId,
        OcrJobStatus status,
        OcrDocumentType documentType,
        OcrEngineDto engine,
        OcrQualityDto quality,
        OcrQrDto qr,
        OcrTextDto ocr,
        Map<String, OcrFieldDto> fields,
        List<String> warnings,
        long processingTimeMs
) {
}
