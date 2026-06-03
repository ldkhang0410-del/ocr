package com.eddie.ocr.api.dto;

import com.eddie.ocr.domain.OcrJobStatus;
import java.time.OffsetDateTime;

public record OcrJobStatusResponse(
        String jobId,
        OcrJobStatus status,
        int progress,
        String currentStep,
        OffsetDateTime createdAt,
        OffsetDateTime startedAt,
        OffsetDateTime completedAt,
        String errorMessage
) {
}
