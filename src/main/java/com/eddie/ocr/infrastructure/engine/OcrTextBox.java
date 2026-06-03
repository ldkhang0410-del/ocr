package com.eddie.ocr.infrastructure.engine;

public record OcrTextBox(
        String text,
        double confidence,
        int x,
        int y,
        int width,
        int height
) {
}
