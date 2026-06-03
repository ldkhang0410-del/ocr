package com.eddie.ocr.application.document.field;

import static org.assertj.core.api.Assertions.assertThat;

import com.eddie.ocr.application.document.MrzExtractionResult;
import com.eddie.ocr.application.document.OcrTextBlock;
import com.eddie.ocr.domain.FieldSource;
import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.infrastructure.engine.FieldOcrRecognizer;
import com.eddie.ocr.infrastructure.engine.FieldOcrText;
import com.eddie.ocr.infrastructure.extraction.CccdFieldExtractor;
import com.eddie.ocr.infrastructure.extraction.FieldExtractionService;
import com.eddie.ocr.infrastructure.extraction.FieldValidator;
import com.eddie.ocr.infrastructure.extraction.VietnameseTextNormalizer;
import com.eddie.ocr.infrastructure.extraction.template.DocumentTemplateRegistry;
import com.eddie.ocr.infrastructure.extraction.template.FieldOcrProfile;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TemplateFieldExtractionServiceTest {

    private final VietnameseTextNormalizer normalizer = new VietnameseTextNormalizer();
    private final DocumentTemplateRegistry registry = new DocumentTemplateRegistry();
    private final FieldRegionLocator locator = new FieldRegionLocator(normalizer);
    private final FieldCropService cropService = new FieldCropService();
    private final FieldValidator validator = new FieldValidator(normalizer);
    private final CccdFieldExtractor cccdFieldExtractor = new CccdFieldExtractor(normalizer);
    private final FieldExtractionService legacy = new FieldExtractionService(List.of(cccdFieldExtractor));

    @TempDir
    Path outputDir;

    private TemplateFieldExtractionService service(FieldOcrRecognizer recognizer) {
        return new TemplateFieldExtractionService(
                registry, locator, cropService, recognizer, validator, cccdFieldExtractor, legacy);
    }

    /** Field OCR returns plausible per-field text keyed by the field's recognition profile. */
    private final FieldOcrRecognizer profileBasedRecognizer = (crop, profile) -> switch (profile) {
        case NUMERIC -> new FieldOcrText("012345678901", 0.9);
        case DATE -> new FieldOcrText("01/01/1990", 0.9);
        case VIETNAMESE_TEXT -> new FieldOcrText("NGUYEN VAN A", 0.9);
        case SHORT_TEXT -> new FieldOcrText("Nam", 0.9);
        case VIETNAMESE_TEXT_PUNCT -> new FieldOcrText("123 Tran Phu, Ha Noi", 0.9);
    };

    @Test
    void extractsFieldsFromCropsWithoutAnyFullTextRegex() {
        BufferedImage image = new BufferedImage(800, 500, BufferedImage.TYPE_INT_RGB);

        // Empty full text => the regex fallback has nothing to map. Anything extracted must be FIELD_OCR.
        Map<String, FieldExtraction> fields = service(profileBasedRecognizer).extract(
                OcrDocumentType.CCCD_FRONT, image, List.of(), OcrQrResult.notFound(),
                MrzExtractionResult.notFound(), "", outputDir);

        assertThat(fields.get("idNumber").normalizedValue()).isEqualTo("012345678901");
        assertThat(fields.get("idNumber").source()).isEqualTo(FieldSource.FIELD_OCR);
        assertThat(fields.get("fullName").normalizedValue()).isEqualTo("NGUYEN VAN A");
        assertThat(fields.get("fullName").source()).isEqualTo(FieldSource.FIELD_OCR);
        assertThat(fields.get("dateOfBirth").normalizedValue()).isEqualTo("1990-01-01");
        assertThat(fields.get("dateOfBirth").source()).isEqualTo(FieldSource.FIELD_OCR);

        // Crops are saved for review / training, and field-OCR raw is kept separately.
        assertThat(fields.get("idNumber").cropImagePath()).isNotNull();
        assertThat(fields.get("idNumber").fieldOcrRaw()).isEqualTo("012345678901");

        // Proof: no field was mapped by the full-text regex fallback.
        assertThat(fields.values()).noneMatch(f -> f.source() == FieldSource.FULL_TEXT_REGEX_FALLBACK);
    }

    @Test
    void fallsBackToRegexOnlyWhenFieldCropFailsValidation() {
        BufferedImage image = new BufferedImage(800, 500, BufferedImage.TYPE_INT_RGB);
        FieldOcrRecognizer blankRecognizer = (crop, profile) -> FieldOcrText.empty();
        String fullText = """
                CĂN CƯỚC CÔNG DÂN
                Số: 012345678901
                Họ và tên: Nguyễn Văn A
                Ngày sinh: 01/01/1990
                """;

        Map<String, FieldExtraction> fields = service(blankRecognizer).extract(
                OcrDocumentType.CCCD_FRONT, image, List.of(), OcrQrResult.notFound(),
                MrzExtractionResult.notFound(), fullText, outputDir);

        assertThat(fields.get("idNumber").normalizedValue()).isEqualTo("012345678901");
        assertThat(fields.get("idNumber").source()).isEqualTo(FieldSource.FULL_TEXT_REGEX_FALLBACK);
        assertThat(fields.get("fullName").source()).isEqualTo(FieldSource.FULL_TEXT_REGEX_FALLBACK);
    }

    @Test
    void qrIsTheTrustedPrimarySourceAndConfirmedByAgreeingFieldOcr() {
        BufferedImage image = new BufferedImage(800, 500, BufferedImage.TYPE_INT_RGB);
        OcrQrResult qr = new OcrQrResult(true, "012345678901|old|NGUYEN VAN A|01011990|Nam|Ha Noi",
                Map.of("idNumber", "012345678901", "fullName", "NGUYEN VAN A", "dateOfBirth", "01011990"));

        Map<String, FieldExtraction> fields = service(profileBasedRecognizer).extract(
                OcrDocumentType.CCCD_FRONT, image, List.of(), qr,
                MrzExtractionResult.notFound(), "", outputDir);

        // QR id agrees with the field-OCR id -> QR_AND_OCR; QR remains the value source.
        assertThat(fields.get("idNumber").source()).isEqualTo(FieldSource.QR_AND_OCR);
        assertThat(fields.get("idNumber").normalizedValue()).isEqualTo("012345678901");
        assertThat(fields.get("dateOfBirth").normalizedValue()).isEqualTo("1990-01-01");
    }

    @Test
    void profileCleanupRepairsNumericOcrConfusionBeforeValidation() {
        // O/I/S misread as letters in a numeric field are repaired by the profile cleanup.
        assertThat(FieldOcrProfile.NUMERIC.cleanup("OI2345678901")).isEqualTo("012345678901");
        assertThat(FieldOcrProfile.DATE.cleanup("Ol/0I/1990")).isEqualTo("01/01/1990");
    }
}
