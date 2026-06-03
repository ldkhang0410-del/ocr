package com.eddie.ocr.api.dto;

import com.eddie.ocr.domain.DocumentFileRole;
import java.time.OffsetDateTime;

public record DocumentFileResponse(
        String fileId,
        DocumentFileRole role,
        String originalFileName,
        String storedFilePath,
        String contentType,
        String extension,
        long fileSize,
        String sha256,
        Integer pageIndex,
        Integer pageCount,
        OffsetDateTime createdAt
) {
}
