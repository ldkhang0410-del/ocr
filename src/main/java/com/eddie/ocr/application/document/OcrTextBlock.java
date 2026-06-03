package com.eddie.ocr.application.document;

import java.util.List;

public record OcrTextBlock(
        String text,
        Double confidence,
        List<Integer> bbox
) {
}
