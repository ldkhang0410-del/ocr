package com.eddie.ocr.infrastructure.extraction;

import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.domain.OcrFieldResult;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class LandCertificateFieldExtractor extends AbstractFieldExtractor {

    public LandCertificateFieldExtractor(VietnameseTextNormalizer normalizer) {
        super(normalizer);
    }

    @Override
    public boolean supports(OcrDocumentType documentType) {
        return documentType == OcrDocumentType.LAND_CERTIFICATE;
    }

    @Override
    public Map<String, OcrFieldResult> extract(String fullText, OcrQrResult qrResult) {
        Map<String, OcrFieldResult> fields = ordered();
        String text = normalizer.normalizeSpaces(fullText);
        putOcr(fields, "certificateNumber", match(text, "(?:Số vào sổ|So vao so|Số GCN|So GCN)[:\\s]*([A-Z0-9/-]{4,30})"), 0.84);
        putOcr(fields, "ownerName", match(text, "(?:Người sử dụng đất|Nguoi su dung dat|Ông|Bà)[:\\s]*([A-ZĐa-zđÀ-ỹ\\s]{5,100})").map(normalizer::normalizeName), 0.78);
        putOcr(fields, "address", match(text, "(?:Địa chỉ|Dia chi)[:\\s]*([^\\n]{5,180})"), 0.76);
        putOcr(fields, "landParcelNumber", match(text, "(?:Thửa đất số|Thua dat so)[:\\s]*([0-9A-Z/-]{1,30})"), 0.84);
        putOcr(fields, "mapSheetNumber", match(text, "(?:Tờ bản đồ số|To ban do so)[:\\s]*([0-9A-Z/-]{1,30})"), 0.84);
        putOcr(fields, "landArea", match(text, "(?:Diện tích|Dien tich)[:\\s]*([0-9.,]+\\s*m2?)"), 0.82);
        putOcr(fields, "landUsePurpose", match(text, "(?:Mục đích sử dụng|Muc dich su dung)[:\\s]*([^\\n]{3,120})"), 0.74);
        putOcr(fields, "issueDate", match(text, "(?:Ngày cấp|Ngay cap)[:\\s]*(\\d{2}[./-]\\d{2}[./-]\\d{4}|\\d{8})").flatMap(normalizer::normalizeDate), 0.78);
        putOcr(fields, "issuingAuthority", match(text, "(?:Cơ quan cấp|Co quan cap|Ủy ban nhân dân|Uy ban nhan dan)[:\\s]*([^\\n]{5,120})"), 0.72);
        return fields;
    }
}
