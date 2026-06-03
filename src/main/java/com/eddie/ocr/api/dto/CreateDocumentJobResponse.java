package com.eddie.ocr.api.dto;

import com.eddie.ocr.domain.DocumentJobStatus;
import java.time.OffsetDateTime;

public record CreateDocumentJobResponse(
        String jobId,
        DocumentJobStatus status,
        String documentTypeHint,
        OffsetDateTime createdAt
) {
}
