package com.eddie.ocr.infrastructure.extraction;

import static org.assertj.core.api.Assertions.assertThat;

import com.eddie.ocr.domain.OcrFieldResult;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CccdFieldExtractorTest {

    private final VietnameseTextNormalizer normalizer = new VietnameseTextNormalizer();
    private final CccdFieldExtractor extractor = new CccdFieldExtractor(normalizer);

    @Test
    void extractsCccdNumberNameAndDateFromOcrText() {
        String text = """
                CĂN CƯỚC CÔNG DÂN
                Số: 012345678901
                Họ và tên: Nguyễn Văn A
                Ngày sinh: 01/01/1990
                Giới tính: Nam
                Quốc tịch: Việt Nam
                """;

        Map<String, OcrFieldResult> fields = extractor.extract(text, OcrQrResult.notFound());

        assertThat(fields.get("idNumber").value()).isEqualTo("012345678901");
        assertThat(fields.get("fullName").value()).contains("NGUYỄN VĂN A");
        assertThat(fields.get("dateOfBirth").value()).isEqualTo("1990-01-01");
    }

    @Test
    void qrValuesOverrideMatchingOcrFields() {
        OcrQrResult qr = new OcrQrResult(true, "012345678901|old|NGUYEN VAN A|01011990|Nam|Ha Noi",
                Map.of("idNumber", "012345678901", "fullName", "NGUYEN VAN A", "dateOfBirth", "01011990"));

        Map<String, OcrFieldResult> fields = extractor.extract("Số: 012345678901", qr);

        assertThat(fields.get("idNumber").source()).isEqualTo("QR_AND_OCR");
        assertThat(fields.get("dateOfBirth").value()).isEqualTo("1990-01-01");
    }

    @Test
    void trimsNoisyFrontFieldsAtNextLabel() {
        String text = """
                ae CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIETNAM m:gz+-:(zị
                Độc lập - Tự do - Hạnh phúc wa SEC
                7 ~ SOCIALIST REPUBLIC OF VIET NAM cane VI?
                ý ý Independence - Freedom = Happiness ian
                CAN CUO'C CONG DAN 84522
                Citizen Identity Card m®m
                sé/No'091203002454
                Họ và tên / Full name
                = > LE DUY KHANG
                ~- Ngay sinh / Date of birth: 04/10/2003
                ha Giới tính/ Sex: Nam Quốc tich/ Nationality: Việt Nam
                L Qué quán / Place of origin:
                Minh Hoa, Chau Thanh, Kién Giang
                8 gia vị đến: 60a Noi thường trú / Place of residence Tổ 2, Ap Minh Tan
                22 2000/22 Minh Hòa, Châu Thành, Kiên Giang\\
                """;

        Map<String, OcrFieldResult> fields = extractor.extract(text, OcrQrResult.notFound());

        assertThat(fields.get("idNumber").value()).isEqualTo("091203002454");
        assertThat(fields.get("fullName").value()).isEqualTo("LE DUY KHANG");
        assertThat(fields.get("dateOfBirth").value()).isEqualTo("2003-10-04");
        assertThat(fields.get("gender").value()).isEqualTo("Nam");
        assertThat(fields.get("nationality").value()).isEqualTo("Việt Nam");
        assertThat(fields.get("placeOfOrigin").value()).isEqualTo("Minh Hoa, Chau Thanh, Kién Giang");
        assertThat(fields.get("placeOfResidence").value())
                .isEqualTo("Tổ 2, Ap Minh Tan Minh Hòa, Châu Thành, Kiên Giang");
    }

    @Test
    void trimsNewIdentityCardFrontFieldsBeforeBackSideSection() {
        String text = """
                IDENTITY CARD
                Số định danh cá nhân/Personal Identification number:
                052201007539
                Họ, chữ đệm và tên/Full name:
                NGUYỄN HỮU HƯNG
                Ngày, tháng, năm sinh /Date of bith: Giới tính / Sox. Nam
                19/01/2001
                quốc tịch /Nationaliy: Việt Nam. eee Sr |
                Mặt sau
                Nơi cư trú /Place of residence: Thôn An Lương
                An Lương, Gia Lai
                Nơi đăng ký khai sinh / Place of binh: An Lương, Gia Lai
                Ngày, tháng, năm cấp / Date of issue: 26/01/2026
                """;

        Map<String, OcrFieldResult> fields = extractor.extract(text, OcrQrResult.notFound());

        assertThat(fields.get("idNumber").value()).isEqualTo("052201007539");
        assertThat(fields.get("fullName").value()).isEqualTo("NGUYỄN HỮU HƯNG");
        assertThat(fields.get("dateOfBirth").value()).isEqualTo("2001-01-19");
        assertThat(fields.get("gender").value()).isEqualTo("Nam");
        assertThat(fields.get("nationality").value()).isEqualTo("Việt Nam");
        assertThat(fields.get("placeOfResidence").value()).isEqualTo("Thôn An Lương An Lương, Gia Lai");
    }

    @Test
    void extractsCccdBackFieldsFromNoisyMrzText() {
        String text = """
                ac điểm nhân dạng / Personal identification p= '%. ZZec
                Seaton 04em C2em canoe WE Sw GZ `
                Ngày, tháng, năm /Date, month, year:25/04/2021 7
                Gis mae ls? ary NO 22 Ầ
                = =e) _
                (ee) v< A LAN Ngón trò trái“ ˆ '⁄2 ˆ“ˆ ZNgón:trỏ phat.
                LY Wie Left index finger 22221, BiGht Widex Anger ee
                Pham Céng Nguyén
                IDVNM2030024546091203002454<<4
                0310044M2810043VNM<<<<<<<<<<<4
                LE<<DUY<KHANG<<<<<<<<<<<<<<<<<
                """;

        Map<String, OcrFieldResult> fields = extractor.extract(text, OcrQrResult.notFound());

        assertThat(fields.get("idNumber").value()).isEqualTo("091203002454");
        assertThat(fields.get("documentNumber").value()).isEqualTo("203002454");
        assertThat(fields.get("fullName").value()).isEqualTo("LE DUY KHANG");
        assertThat(fields.get("dateOfBirth").value()).isEqualTo("2003-10-04");
        assertThat(fields.get("gender").value()).isEqualTo("Nam");
        assertThat(fields.get("nationality").value()).isEqualTo("VNM");
        assertThat(fields.get("expiryDate").value()).isEqualTo("2028-10-04");
        assertThat(fields.get("issueDate").value()).isEqualTo("2021-04-25");
        assertThat(fields.get("mrz").value()).contains("IDVNM2030024546091203002454<<4");
    }
}
