package com.eddie.ocr.domain;

/**
 * Provenance of an extracted field value, in descending order of trust.
 *
 * <p>The document pipeline resolves each field in this priority: {@link #QR} (trusted QR payload),
 * then {@link #FIELD_OCR} (OCR run on a cropped template region), then {@link #MRZ} (machine-readable
 * zone parsing), and only finally {@link #FULL_TEXT_REGEX_FALLBACK} when a field crop is missing or
 * fails validation. Regex over full OCR text is therefore a fallback, not the primary mapping.
 */
public enum FieldSource {
    /** Value taken from a readable, trusted QR payload. */
    QR,
    /** Value recognized by running OCR on a cropped, template-defined field region. */
    FIELD_OCR,
    /** Value parsed structurally from the machine-readable zone. */
    MRZ,
    /** QR value confirmed by an agreeing field-level OCR / MRZ reading. */
    QR_AND_OCR,
    /** Value from full-document OCR without template cropping (legacy/non-CCCD path). */
    OCR,
    /** Last-resort value mapped by regex over full OCR text when the field crop failed. */
    FULL_TEXT_REGEX_FALLBACK;

    /**
     * Maps the legacy free-form source strings produced by the regex extractors
     * ({@code "OCR"}, {@code "QR"}, {@code "MRZ"}, {@code "QR_AND_OCR"}) to a {@link FieldSource}.
     */
    public static FieldSource fromLegacy(String value) {
        if (value == null) {
            return OCR;
        }
        try {
            return valueOf(value);
        } catch (IllegalArgumentException ex) {
            return OCR;
        }
    }
}
