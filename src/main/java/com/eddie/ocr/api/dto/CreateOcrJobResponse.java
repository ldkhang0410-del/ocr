package com.eddie.ocr.api.dto;

import com.eddie.ocr.domain.OcrJobStatus;

public record CreateOcrJobResponse(String jobId, OcrJobStatus status) {
}
