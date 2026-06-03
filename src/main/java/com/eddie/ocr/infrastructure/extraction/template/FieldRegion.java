package com.eddie.ocr.infrastructure.extraction.template;

import java.util.List;

/**
 * A template-defined field region expressed as a <em>relative</em> rectangle (fractions {@code 0..1})
 * within a reference frame (the detected card area, or the whole working image).
 *
 * <p>The relative coordinates make the template resolution-independent. {@code labelAnchors} are
 * lowercase, diacritics-stripped substrings of the printed field label (e.g. {@code "ho va ten"}),
 * used by the region locator to refine the rectangle against detected OCR text boxes when present.
 */
public record FieldRegion(
        String fieldName,
        double x,
        double y,
        double width,
        double height,
        FieldOcrProfile profile,
        boolean required,
        List<String> labelAnchors
) {
    public FieldRegion {
        labelAnchors = labelAnchors == null ? List.of() : List.copyOf(labelAnchors);
    }
}
