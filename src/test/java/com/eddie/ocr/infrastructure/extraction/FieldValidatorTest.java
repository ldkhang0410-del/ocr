package com.eddie.ocr.infrastructure.extraction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FieldValidatorTest {

    private final VietnameseTextNormalizer normalizer = new VietnameseTextNormalizer();
    private final FieldValidator validator = new FieldValidator(normalizer);

    @Test
    void acceptsTwelveDigitCccdAndNineDigitCmnd() {
        assertThat(validator.validateIdNumber("012345678901")).contains("012345678901");
        assertThat(validator.validateIdNumber("Số 091203002454")).contains("091203002454");
        assertThat(validator.validateIdNumber("091203002")).contains("091203002");
    }

    @Test
    void rejectsIdNumberWithWrongLength() {
        assertThat(validator.validateIdNumber("12345")).isEmpty();
        assertThat(validator.validateIdNumber("01234567890101011990")).isEmpty();
    }

    @Test
    void validatesAndNormalizesDates() {
        assertThat(validator.validateDate("01/01/1990")).contains("1990-01-01");
        assertThat(validator.validateDate("04-10-2003")).contains("2003-10-04");
        assertThat(validator.validateDate("not a date")).isEmpty();
    }

    @Test
    void normalizesGenderToVietnamese() {
        assertThat(validator.normalizeGender("Nam")).contains("Nam");
        assertThat(validator.normalizeGender("Male")).contains("Nam");
        assertThat(validator.normalizeGender("Nữ")).contains("Nữ");
        assertThat(validator.normalizeGender("Female")).contains("Nữ");
        assertThat(validator.normalizeGender("xyz")).isEmpty();
    }

    @Test
    void normalizesNationality() {
        assertThat(validator.normalizeNationality("Việt Nam")).contains("Việt Nam");
        assertThat(validator.normalizeNationality("VIETNAM")).contains("Việt Nam");
        assertThat(validator.normalizeNationality("VNM")).contains("VNM");
        assertThat(validator.normalizeNationality("123")).isEmpty();
    }

    @Test
    void validateAndNormalizeDispatchesByFieldNameAndRejectsImplausibleValues() {
        assertThat(validator.validateAndNormalize("fullName", "Nguyễn Văn A")).contains("NGUYỄN VĂN A");
        // A name containing digits (e.g. a whole-text crop leaking through) must be rejected.
        assertThat(validator.validateAndNormalize("fullName", "Số 012345678901 Nguyen")).isEmpty();
        assertThat(validator.validateAndNormalize("placeOfResidence", "Tổ 2, Minh Hòa, Kiên Giang"))
                .contains("Tổ 2, Minh Hòa, Kiên Giang");
    }

    @Test
    void matchesComparesIdsByDigitsOnly() {
        assertThat(validator.matches("idNumber", "012345678901", "012.345.678.901")).isTrue();
        assertThat(validator.matches("idNumber", "012345678901", "999999999999")).isFalse();
    }
}
