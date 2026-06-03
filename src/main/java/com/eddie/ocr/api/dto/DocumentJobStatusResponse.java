package com.eddie.ocr.api.dto;

import com.eddie.ocr.domain.DocumentJobStatus;
import java.time.OffsetDateTime;
import java.util.List;

public record DocumentJobStatusResponse(
        String jobId,
        DocumentJobStatus status,
        String documentTypeHint,
        String detectedDocumentType,
        boolean needsReview,
        int priority,
        int progress,
        String currentStep,
        int retryCount,
        int maxRetries,
        String workerName,
        String workerCommand,
        String outputDirectory,
        OffsetDateTime createdAt,
        OffsetDateTime queuedAt,
        OffsetDateTime startedAt,
        OffsetDateTime completedAt,
        String errorCode,
        String errorMessage,
        List<DocumentFileResponse> files,
        DocumentOcrSummaryResponse ocr,
        List<DocumentExtractedFieldResponse> fields
) {
}
