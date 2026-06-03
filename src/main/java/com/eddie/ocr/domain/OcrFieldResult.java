package com.eddie.ocr.domain;

public record OcrFieldResult(
        String value,
        double confidence,
        String source,
        String rawValue
) {
}
