package com.eddie.ocr.infrastructure.qr;

import java.util.Map;

public record OcrQrResult(boolean found, String raw, Map<String, String> parsed) {

    public static OcrQrResult notFound() {
        return new OcrQrResult(false, null, Map.of());
    }
}
