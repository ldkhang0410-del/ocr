package com.eddie.ocr.infrastructure.extraction;

import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class DocumentTypeClassifier {

    private static final Pattern CCCD_TD1_MRZ = Pattern.compile(
            ".*IDVNM[A-Z0-9<]{18,}.*[0-9OQDISBZL]{6}[0-9OQDISBZL]?[MF][0-9OQDISBZL]{6}[0-9OQDISBZL]?VNM.*",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    private final VietnameseTextNormalizer normalizer;

    public DocumentTypeClassifier(VietnameseTextNormalizer normalizer) {
        this.normalizer = normalizer;
    }

    public OcrDocumentType classify(OcrDocumentType hint, OcrQrResult qrResult, String fullText) {
        if (hint != null && hint != OcrDocumentType.UNKNOWN) {
            return hint;
        }
        if (qrResult.found() && qrResult.parsed().containsKey("idNumber")) {
            return OcrDocumentType.CCCD_FRONT;
        }
        String ascii = normalizer.removeDiacritics(fullText).toLowerCase(Locale.ROOT);
        if (isCccdBack(ascii)) {
            return OcrDocumentType.CCCD_BACK;
        }
        if (ascii.contains("passport") || ascii.contains("ho chieu") || ascii.contains("p<")) {
            return OcrDocumentType.PASSPORT;
        }
        if (ascii.contains("giay chung nhan") || ascii.contains("quyen su dung dat") || ascii.contains("thua dat")) {
            return OcrDocumentType.LAND_CERTIFICATE;
        }
        if (ascii.contains("can cuoc cong dan") || ascii.contains("cong hoa xa hoi chu nghia")) {
            return OcrDocumentType.CCCD_FRONT;
        }
        if (ascii.contains("chung minh nhan dan")) {
            return OcrDocumentType.CITIZEN_ID;
        }
        return OcrDocumentType.UNKNOWN;
    }

    private boolean isCccdBack(String asciiText) {
        String compact = asciiText.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9<]", "");
        String compactWords = asciiText.replaceAll("[^a-z0-9]+", "");
        return (asciiText.contains("personal identification") && !compactWords.contains("personalidentificationnumber"))
                || asciiText.contains("dac diem nhan dang")
                || asciiText.contains("ac diem nhan dang")
                || asciiText.contains("left index finger")
                || asciiText.contains("right index finger")
                || asciiText.contains("ngon tro")
                || CCCD_TD1_MRZ.matcher(compact).matches();
    }
}
