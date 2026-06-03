package com.eddie.ocr.infrastructure.extraction;

import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.domain.OcrFieldResult;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class PassportFieldExtractor extends AbstractFieldExtractor {

    public PassportFieldExtractor(VietnameseTextNormalizer normalizer) {
        super(normalizer);
    }

    @Override
    public boolean supports(OcrDocumentType documentType) {
        return documentType == OcrDocumentType.PASSPORT;
    }

    @Override
    public Map<String, OcrFieldResult> extract(String fullText, OcrQrResult qrResult) {
        Map<String, OcrFieldResult> fields = ordered();
        String text = normalizer.normalizeSpaces(fullText);
        putOcr(fields, "passportNumber", match(text, "(?:Passport No\\.?|Số hộ chiếu|So ho chieu)[:\\s]*([A-Z0-9]{6,12})"), 0.9);
        putOcr(fields, "fullName", match(text, "(?:Họ và tên|Ho va ten|Full name|Name)[:\\s]*([A-ZĐa-zđÀ-ỹ\\s]{5,80})").map(normalizer::normalizeName), 0.84);
        putOcr(fields, "nationality", match(text, "(?:Nationality|Quốc tịch|Quoc tich)[:\\s]*([A-ZĐa-zđÀ-ỹ\\s]{3,40})"), 0.82);
        putOcr(fields, "dateOfBirth", match(text, "(?:Date of birth|Ngày sinh|Ngay sinh)[:\\s]*(\\d{2}[./-]\\d{2}[./-]\\d{4}|\\d{8})").flatMap(normalizer::normalizeDate), 0.86);
        putOcr(fields, "gender", match(text, "(?:Sex|Giới tính|Gioi tinh)[:\\s]*(M|F|Nam|Nữ|Nu|Male|Female)"), 0.8);
        putOcr(fields, "dateOfIssue", match(text, "(?:Date of issue|Ngày cấp|Ngay cap)[:\\s]*(\\d{2}[./-]\\d{2}[./-]\\d{4}|\\d{8})").flatMap(normalizer::normalizeDate), 0.82);
        putOcr(fields, "dateOfExpiry", match(text, "(?:Date of expiry|Có giá trị đến|Co gia tri den)[:\\s]*(\\d{2}[./-]\\d{2}[./-]\\d{4}|\\d{8})").flatMap(normalizer::normalizeDate), 0.82);
        putOcr(fields, "placeOfIssue", match(text, "(?:Place of issue|Nơi cấp|Noi cap)[:\\s]*([^\\n]{3,80})"), 0.76);
        Optional<String> mrz = match(text, "([A-Z0-9<]{30,}\\s+[A-Z0-9<]{30,})");
        putOcr(fields, "mrz", mrz, 0.86);
        return fields;
    }
}
