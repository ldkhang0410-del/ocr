package com.eddie.ocr.infrastructure.extraction.template;

import static com.eddie.ocr.infrastructure.extraction.template.FieldOcrProfile.DATE;
import static com.eddie.ocr.infrastructure.extraction.template.FieldOcrProfile.NUMERIC;
import static com.eddie.ocr.infrastructure.extraction.template.FieldOcrProfile.SHORT_TEXT;
import static com.eddie.ocr.infrastructure.extraction.template.FieldOcrProfile.VIETNAMESE_TEXT;
import static com.eddie.ocr.infrastructure.extraction.template.FieldOcrProfile.VIETNAMESE_TEXT_PUNCT;

import com.eddie.ocr.domain.OcrDocumentType;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Built-in, code-defined layout templates for Vietnamese citizen ID cards (CCCD).
 *
 * <p>Relative coordinates approximate the standard CCCD layout; the {@link FieldRegion#labelAnchors()}
 * let the region locator snap each crop to the actual printed label when OCR text boxes are available,
 * so the static coordinates only need to be close. Templates can later be overridden from the
 * {@code document_templates} tables, but built-in defaults keep the feature self-contained.
 */
@Component
public class DocumentTemplateRegistry {

    private final Map<OcrDocumentType, DocumentTemplate> templates;

    public DocumentTemplateRegistry() {
        DocumentTemplate front = cccdFront();
        this.templates = Map.of(
                OcrDocumentType.CCCD_FRONT, front,
                OcrDocumentType.CITIZEN_ID, front,
                OcrDocumentType.CCCD_BACK, cccdBack()
        );
    }

    /** Returns the template for the given document type, if a template-based path is supported. */
    public Optional<DocumentTemplate> find(OcrDocumentType documentType) {
        return Optional.ofNullable(documentType).map(templates::get);
    }

    private DocumentTemplate cccdFront() {
        List<FieldRegion> regions = List.of(
                new FieldRegion("idNumber", 0.36, 0.30, 0.60, 0.10, NUMERIC, true,
                        List.of("so", "no", "personal identification number")),
                new FieldRegion("fullName", 0.36, 0.40, 0.60, 0.10, VIETNAMESE_TEXT, true,
                        List.of("ho va ten", "full name")),
                new FieldRegion("dateOfBirth", 0.36, 0.50, 0.32, 0.08, DATE, true,
                        List.of("ngay sinh", "date of birth")),
                new FieldRegion("gender", 0.68, 0.50, 0.28, 0.08, SHORT_TEXT, false,
                        List.of("gioi tinh", "sex")),
                new FieldRegion("nationality", 0.36, 0.58, 0.60, 0.08, SHORT_TEXT, false,
                        List.of("quoc tich", "nationality")),
                new FieldRegion("placeOfOrigin", 0.36, 0.66, 0.60, 0.10, VIETNAMESE_TEXT_PUNCT, false,
                        List.of("que quan", "place of origin")),
                new FieldRegion("placeOfResidence", 0.36, 0.76, 0.60, 0.16, VIETNAMESE_TEXT_PUNCT, false,
                        List.of("noi thuong tru", "noi cu tru", "place of residence")),
                new FieldRegion("expiryDate", 0.03, 0.90, 0.30, 0.09, DATE, false,
                        List.of("gia tri den", "date of expiry"))
        );
        FieldRegion qr = new FieldRegion("qr", 0.78, 0.04, 0.20, 0.30, SHORT_TEXT, false, List.of());
        return new DocumentTemplate(OcrDocumentType.CCCD_FRONT, "cccd-front-v1", regions, qr);
    }

    private DocumentTemplate cccdBack() {
        // Back-side identity fields (id/name/dob/gender/expiry) come primarily from the MRZ;
        // template regions cover the printed residence/issue-date block.
        List<FieldRegion> regions = List.of(
                new FieldRegion("placeOfResidence", 0.05, 0.05, 0.90, 0.22, VIETNAMESE_TEXT_PUNCT, false,
                        List.of("noi cu tru", "noi thuong tru", "place of residence")),
                new FieldRegion("personalIdentification", 0.30, 0.20, 0.65, 0.15, VIETNAMESE_TEXT_PUNCT, false,
                        List.of("dac diem nhan dang", "personal identification")),
                new FieldRegion("issueDate", 0.28, 0.78, 0.50, 0.10, DATE, false,
                        List.of("ngay cap", "date of issue", "ngay, thang, nam"))
        );
        return new DocumentTemplate(OcrDocumentType.CCCD_BACK, "cccd-back-v1", regions, null);
    }
}
