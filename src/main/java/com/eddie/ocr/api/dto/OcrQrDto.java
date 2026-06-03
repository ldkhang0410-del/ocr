package com.eddie.ocr.api.dto;

import java.util.Map;

public record OcrQrDto(
        boolean found,
        String raw,
        Map<String, String> parsed
) {
}
