package com.eddie.ocr.infrastructure.extraction;

import static org.assertj.core.api.Assertions.assertThat;

import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DocumentTypeClassifierTest {

    private final DocumentTypeClassifier classifier = new DocumentTypeClassifier(new VietnameseTextNormalizer());

    @Test
    void qrIdClassifiesAsCccdFront() {
        OcrQrResult qr = new OcrQrResult(true, "raw", Map.of("idNumber", "012345678901"));

        assertThat(classifier.classify(null, qr, "")).isEqualTo(OcrDocumentType.CCCD_FRONT);
    }

    @Test
    void landKeywordsClassifyLandCertificate() {
        assertThat(classifier.classify(null, OcrQrResult.notFound(), "GIẤY CHỨNG NHẬN QUYỀN SỬ DỤNG ĐẤT"))
                .isEqualTo(OcrDocumentType.LAND_CERTIFICATE);
    }

    @Test
    void mrzAndBackSideKeywordsClassifyAsCccdBack() {
        String text = """
                Personal identification
                Ngày, tháng, năm /Date, month, year:25/04/2021
                IDVNM2030024546091203002454<<4
                0310044M2810043VNM<<<<<<<<<<<4
                LE<<DUY<KHANG<<<<<<<<<<<<<<<<<
                """;

        assertThat(classifier.classify(null, OcrQrResult.notFound(), text))
                .isEqualTo(OcrDocumentType.CCCD_BACK);
    }

    @Test
    void personalIdentificationNumberDoesNotClassifyAsCccdBack() {
        String text = """
                CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM
                IDENTITY CARD
                Số định danh cá nhân/Personal identificationnumber: 052201007539
                Họ, chữ đệm và tên/Full name: NGUYỄN HỮU HƯNG
                """;

        assertThat(classifier.classify(null, OcrQrResult.notFound(), text))
                .isEqualTo(OcrDocumentType.CCCD_FRONT);
    }
}
