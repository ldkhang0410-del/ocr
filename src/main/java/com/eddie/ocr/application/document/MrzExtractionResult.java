package com.eddie.ocr.application.document;

import java.util.Map;

public record MrzExtractionResult(
        boolean found,
        String raw,
        Map<String, String> parsed
) {
    public static MrzExtractionResult notFound() {
        return new MrzExtractionResult(false, null, Map.of());
    }
}
