package com.eddie.ocr.api.dto;

public record OcrTextDto(
        String fullText,
        double confidence
) {
}
