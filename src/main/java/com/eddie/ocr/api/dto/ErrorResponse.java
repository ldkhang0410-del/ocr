package com.eddie.ocr.api.dto;

import com.eddie.ocr.domain.OcrErrorCode;
import java.time.OffsetDateTime;

public record ErrorResponse(
        OcrErrorCode code,
        String message,
        OffsetDateTime timestamp
) {
}
