package com.eddie.ocr.api.dto;

public record OcrEngineDto(
        String primary,
        String fallback,
        String runtime
) {
}
