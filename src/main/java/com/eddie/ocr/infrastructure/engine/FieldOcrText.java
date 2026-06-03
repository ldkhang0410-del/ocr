package com.eddie.ocr.infrastructure.engine;

/** Raw output of running OCR on a single cropped field region, before validation/normalization. */
public record FieldOcrText(String rawText, double confidence) {

    public boolean hasText() {
        return rawText != null && !rawText.isBlank();
    }

    public static FieldOcrText empty() {
        return new FieldOcrText("", 0.0);
    }
}
