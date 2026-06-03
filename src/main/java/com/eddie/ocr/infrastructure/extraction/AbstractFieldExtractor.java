package com.eddie.ocr.infrastructure.extraction;

import com.eddie.ocr.domain.OcrFieldResult;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

abstract class AbstractFieldExtractor implements FieldExtractor {

    protected final VietnameseTextNormalizer normalizer;

    AbstractFieldExtractor(VietnameseTextNormalizer normalizer) {
        this.normalizer = normalizer;
    }

    protected void putOcr(Map<String, OcrFieldResult> fields, String name, Optional<String> value, double confidence) {
        value.filter(text -> !text.isBlank())
                .ifPresent(text -> fields.put(name, new OcrFieldResult(text, confidence, "OCR", text)));
    }

    protected void putQr(Map<String, OcrFieldResult> fields, String name, OcrQrResult qr, String qrKey, double confidence) {
        if (qr.found() && qr.parsed().containsKey(qrKey) && !qr.parsed().get(qrKey).isBlank()) {
            fields.put(name, new OcrFieldResult(qr.parsed().get(qrKey), confidence, "QR", qr.parsed().get(qrKey)));
        }
    }

    protected void mergeQrAndOcr(Map<String, OcrFieldResult> fields, String name, OcrQrResult qr, String qrKey, Optional<String> ocrValue) {
        if (qr.found() && qr.parsed().containsKey(qrKey) && ocrValue.isPresent()) {
            fields.put(name, new OcrFieldResult(qr.parsed().get(qrKey), 0.98, "QR_AND_OCR", ocrValue.get()));
        } else if (qr.found() && qr.parsed().containsKey(qrKey)) {
            putQr(fields, name, qr, qrKey, 0.95);
        } else {
            putOcr(fields, name, ocrValue, 0.82);
        }
    }

    protected Optional<String> match(String text, String regex) {
        return normalizer.firstMatch(text, Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
    }

    protected Map<String, OcrFieldResult> ordered() {
        return new LinkedHashMap<>();
    }
}
