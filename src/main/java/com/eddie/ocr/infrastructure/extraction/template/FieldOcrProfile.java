package com.eddie.ocr.infrastructure.extraction.template;

import java.util.Locale;

/**
 * Per-field recognition configuration for template-based field OCR.
 *
 * <p>Each profile drives two things: (1) engine-level recognition hints for engines that support them
 * (Tesseract character whitelist + page-segmentation mode) and (2) an engine-agnostic post-OCR cleanup
 * applied to every result, since ONNX engines such as Paddle use a fixed vocabulary and cannot be
 * whitelisted. This keeps recognition field-aware without making regex the primary mapping mechanism.
 */
public enum FieldOcrProfile {

    /** Digits only, e.g. the 9/12-digit citizen number. */
    NUMERIC("0123456789", 7),
    /** Digits plus date separators ({@code / - .}). */
    DATE("0123456789/.-", 7),
    /** Vietnamese personal name; single line, no charset restriction. */
    VIETNAMESE_TEXT(null, 7),
    /** Vietnamese address / free text; multi-line block. */
    VIETNAMESE_TEXT_PUNCT(null, 6),
    /** Short Vietnamese token such as gender or nationality. */
    SHORT_TEXT(null, 7);

    private final String tesseractWhitelist;
    private final int pageSegMode;

    FieldOcrProfile(String tesseractWhitelist, int pageSegMode) {
        this.tesseractWhitelist = tesseractWhitelist;
        this.pageSegMode = pageSegMode;
    }

    /** Tesseract {@code tessedit_char_whitelist} value, or {@code null} for no restriction. */
    public String tesseractWhitelist() {
        return tesseractWhitelist;
    }

    /** Tesseract page-segmentation mode (7 = single line, 6 = uniform block). */
    public int pageSegMode() {
        return pageSegMode;
    }

    /**
     * Engine-agnostic post-OCR cleanup. For numeric/date profiles this also repairs common
     * OCR letter-for-digit confusions (O/0, I/1, S/5, ...) and strips disallowed characters.
     */
    public String cleanup(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.replace('\n', ' ').trim();
        return switch (this) {
            case NUMERIC -> fixDigits(value).replaceAll("[^0-9]", "");
            case DATE -> fixDigits(value).replaceAll("[^0-9/.\\-]", "").replaceAll("\\s+", "");
            default -> value.replaceAll("\\s+", " ").trim();
        };
    }

    private static String fixDigits(String value) {
        return value.toUpperCase(Locale.ROOT)
                .replace('O', '0')
                .replace('Q', '0')
                .replace('D', '0')
                .replace('I', '1')
                .replace('L', '1')
                .replace('S', '5')
                .replace('B', '8')
                .replace('Z', '2');
    }
}
