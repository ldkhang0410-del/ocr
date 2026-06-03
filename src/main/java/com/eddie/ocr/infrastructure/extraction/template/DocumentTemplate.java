package com.eddie.ocr.infrastructure.extraction.template;

import com.eddie.ocr.domain.OcrDocumentType;
import java.util.List;
import java.util.Optional;

/**
 * A layout template for one document type: the set of field regions to crop and OCR, plus an
 * optional QR region. Templates are the primary field-mapping mechanism; regex is only a fallback.
 */
public record DocumentTemplate(
        OcrDocumentType documentType,
        String version,
        List<FieldRegion> regions,
        FieldRegion qrRegion
) {
    public DocumentTemplate {
        regions = regions == null ? List.of() : List.copyOf(regions);
    }

    public Optional<FieldRegion> qr() {
        return Optional.ofNullable(qrRegion);
    }
}
