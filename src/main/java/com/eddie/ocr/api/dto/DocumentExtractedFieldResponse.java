package com.eddie.ocr.api.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record DocumentExtractedFieldResponse(
        String fieldName,
        String extractedValue,
        String normalizedValue,
        String source,
        double confidence,
        List<Integer> bbox,
        boolean needsReview,
        String validationStatus,
        String validationMessage,
        OffsetDateTime updatedAt
) {
}
