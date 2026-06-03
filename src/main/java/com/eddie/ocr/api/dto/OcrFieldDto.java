package com.eddie.ocr.api.dto;

public record OcrFieldDto(
        String value,
        double confidence,
        String source,
        String rawValue
) {
}
