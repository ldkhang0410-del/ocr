package com.eddie.ocr.api.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record DocumentOcrSummaryResponse(
        String engine,
        String workerVersion,
        String textPreview,
        Double confidence,
        boolean qrFound,
        String qrRaw,
        Map<String, String> qrParsed,
        String mrzRaw,
        Map<String, String> mrzParsed,
        int textBoxCount,
        int layoutBlockCount,
        int tableCount,
        String debugImagePath,
        List<String> errors,
        long processingTimeMs,
        OffsetDateTime createdAt
) {
}
