package com.eddie.ocr.application.document.field;

import com.eddie.ocr.domain.FieldSource;
import java.util.List;

/**
 * The resolved value for a single document field, with full provenance for review and training.
 *
 * @param fieldName       logical field name (e.g. {@code idNumber})
 * @param normalizedValue the cleaned, validated value used downstream
 * @param fieldOcrRaw     raw per-field OCR output (separate from full-document OCR text); null when
 *                        the value did not come from field OCR
 * @param cropImagePath   path to the saved field crop PNG, or null when no crop was produced
 * @param source          provenance ({@link FieldSource})
 * @param confidence      rule/confidence score in {@code [0,1]}
 * @param validationStatus {@code ACCEPTED} or {@code REVIEW}
 * @param needsReview     whether this field should be queued for human review
 * @param bbox            pixel bbox {@code [x1,y1,x2,y2]} of the crop on the working image, or null
 */
public record FieldExtraction(
        String fieldName,
        String normalizedValue,
        String fieldOcrRaw,
        String cropImagePath,
        FieldSource source,
        double confidence,
        String validationStatus,
        boolean needsReview,
        List<Integer> bbox
) {
}
