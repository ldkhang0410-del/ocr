package com.eddie.ocr.application.document.field;

import com.eddie.ocr.application.document.MrzExtractionResult;
import com.eddie.ocr.application.document.OcrTextBlock;
import com.eddie.ocr.domain.FieldSource;
import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.domain.OcrFieldResult;
import com.eddie.ocr.infrastructure.engine.FieldOcrRecognizer;
import com.eddie.ocr.infrastructure.engine.FieldOcrText;
import com.eddie.ocr.infrastructure.extraction.CccdFieldExtractor;
import com.eddie.ocr.infrastructure.extraction.FieldExtractionService;
import com.eddie.ocr.infrastructure.extraction.FieldValidator;
import com.eddie.ocr.infrastructure.extraction.template.DocumentTemplate;
import com.eddie.ocr.infrastructure.extraction.template.DocumentTemplateRegistry;
import com.eddie.ocr.infrastructure.extraction.template.FieldRegion;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Primary, layout-aware field extractor for the document-worker pipeline.
 *
 * <p>Resolution order per field is QR (trusted) → FIELD_OCR (template crop) → MRZ → regex fallback.
 * Regex over full OCR text ({@link CccdFieldExtractor}) is consulted <em>only</em> for fields a crop
 * could not produce or that failed validation, so it is a safety net rather than the primary mapping.
 * For document types without a template, this delegates to the existing {@link FieldExtractionService}.
 */
@Service
public class TemplateFieldExtractionService {

    private static final double LOW_CONFIDENCE = 0.75;
    private static final double QR_AND_OCR_CONFIDENCE = 0.98;
    private static final double QR_CONFIDENCE = 0.95;
    private static final double FIELD_OCR_CONFIDENCE = 0.88;
    private static final double MRZ_CONFIDENCE = 0.92;

    /** Logical field name → key in the parsed QR payload. */
    private static final Map<String, String> FIELD_TO_QR_KEY = Map.of(
            "idNumber", "idNumber",
            "oldIdNumber", "oldIdNumber",
            "fullName", "fullName",
            "dateOfBirth", "dateOfBirth",
            "gender", "gender",
            "placeOfResidence", "address",
            "issueDate", "issueDate"
    );

    /** MRZ-parsed fields, in the order they should be surfaced. */
    private static final List<String> MRZ_FIELDS = List.of(
            "idNumber", "documentNumber", "fullName", "dateOfBirth", "gender", "expiryDate", "nationality"
    );

    private final DocumentTemplateRegistry templateRegistry;
    private final FieldRegionLocator regionLocator;
    private final FieldCropService cropService;
    private final FieldOcrRecognizer fieldOcrRecognizer;
    private final FieldValidator validator;
    private final CccdFieldExtractor cccdFieldExtractor;
    private final FieldExtractionService fieldExtractionService;

    public TemplateFieldExtractionService(
            DocumentTemplateRegistry templateRegistry,
            FieldRegionLocator regionLocator,
            FieldCropService cropService,
            FieldOcrRecognizer fieldOcrRecognizer,
            FieldValidator validator,
            CccdFieldExtractor cccdFieldExtractor,
            FieldExtractionService fieldExtractionService
    ) {
        this.templateRegistry = templateRegistry;
        this.regionLocator = regionLocator;
        this.cropService = cropService;
        this.fieldOcrRecognizer = fieldOcrRecognizer;
        this.validator = validator;
        this.cccdFieldExtractor = cccdFieldExtractor;
        this.fieldExtractionService = fieldExtractionService;
    }

    public Map<String, FieldExtraction> extract(
            OcrDocumentType documentType,
            BufferedImage image,
            List<OcrTextBlock> blocks,
            OcrQrResult qr,
            MrzExtractionResult mrz,
            String fullText,
            Path outputDir
    ) {
        Optional<DocumentTemplate> template = templateRegistry.find(documentType);
        if (template.isEmpty() || image == null) {
            return wrapLegacy(fieldExtractionService.extract(documentType, fullText, qr));
        }

        Map<String, FieldExtraction> out = new LinkedHashMap<>();
        Map<String, FieldCrop> unresolvedCrops = new LinkedHashMap<>();
        Rectangle frame = regionLocator.referenceFrame(blocks, image.getWidth(), image.getHeight());

        for (FieldRegion region : template.get().regions()) {
            String name = region.fieldName();
            if (out.containsKey(name)) {
                continue;
            }
            Rectangle rect = regionLocator.locate(region, frame, blocks, image.getWidth(), image.getHeight());
            FieldCrop crop = cropService.crop(image, name, rect, outputDir);
            FieldOcrText raw = fieldOcrRecognizer.recognize(crop.image(), region.profile());
            Optional<String> fieldValue = validator.validateAndNormalize(name, region.profile().cleanup(raw.rawText()));
            String cropPath = crop.path() == null ? null : crop.path().toString();

            Optional<String> qrValue = trustedQrValue(qr, name);
            if (qrValue.isPresent()) {
                boolean ocrAgrees = fieldValue.isPresent() && validator.matches(name, fieldValue.get(), qrValue.get());
                boolean conflict = fieldValue.isPresent() && !ocrAgrees;
                out.put(name, new FieldExtraction(
                        name,
                        qrValue.get(),
                        raw.hasText() ? raw.rawText() : null,
                        cropPath,
                        ocrAgrees ? FieldSource.QR_AND_OCR : FieldSource.QR,
                        ocrAgrees ? QR_AND_OCR_CONFIDENCE : QR_CONFIDENCE,
                        conflict ? "REVIEW" : "ACCEPTED",
                        conflict,
                        crop.bbox()
                ));
            } else if (fieldValue.isPresent()) {
                double confidence = Math.max(FIELD_OCR_CONFIDENCE, raw.confidence());
                boolean review = confidence < LOW_CONFIDENCE;
                out.put(name, new FieldExtraction(
                        name, fieldValue.get(), raw.rawText(), cropPath,
                        FieldSource.FIELD_OCR, confidence,
                        review ? "REVIEW" : "ACCEPTED", review, crop.bbox()
                ));
            } else {
                unresolvedCrops.put(name, crop);
            }
        }

        applyMrz(out, mrz);
        applyRemainingQr(out, qr);
        applyRegexFallback(out, unresolvedCrops, fullText, qr);
        return out;
    }

    private void applyMrz(Map<String, FieldExtraction> out, MrzExtractionResult mrz) {
        if (mrz == null || !mrz.found()) {
            return;
        }
        for (String name : MRZ_FIELDS) {
            if (out.containsKey(name)) {
                continue;
            }
            String value = mrz.parsed().get(name);
            if (value == null || value.isBlank()) {
                continue;
            }
            String normalized = validator.validateAndNormalize(name, value).orElse(value);
            out.put(name, new FieldExtraction(
                    name, normalized, value, null, FieldSource.MRZ, MRZ_CONFIDENCE,
                    "ACCEPTED", false, null
            ));
        }
        if (!out.containsKey("mrz") && mrz.raw() != null && !mrz.raw().isBlank()) {
            out.put("mrz", new FieldExtraction(
                    "mrz", mrz.raw(), mrz.raw(), null, FieldSource.MRZ, MRZ_CONFIDENCE,
                    "ACCEPTED", false, null
            ));
        }
    }

    private void applyRemainingQr(Map<String, FieldExtraction> out, OcrQrResult qr) {
        if (qr == null || !qr.found()) {
            return;
        }
        FIELD_TO_QR_KEY.keySet().forEach(name -> {
            if (out.containsKey(name)) {
                return;
            }
            trustedQrValue(qr, name).ifPresent(value -> out.put(name, new FieldExtraction(
                    name, value, value, null, FieldSource.QR, QR_CONFIDENCE, "ACCEPTED", false, null
            )));
        });
    }

    private void applyRegexFallback(
            Map<String, FieldExtraction> out,
            Map<String, FieldCrop> unresolvedCrops,
            String fullText,
            OcrQrResult qr
    ) {
        Map<String, OcrFieldResult> regexFields = cccdFieldExtractor.extract(fullText, qr);
        regexFields.forEach((name, field) -> {
            if (out.containsKey(name) || field.value() == null || field.value().isBlank()) {
                return;
            }
            FieldCrop crop = unresolvedCrops.get(name);
            String cropPath = crop != null && crop.path() != null ? crop.path().toString() : null;
            List<Integer> bbox = crop != null ? crop.bbox() : null;
            boolean review = field.confidence() < LOW_CONFIDENCE;
            out.put(name, new FieldExtraction(
                    name, field.value(), field.rawValue(), cropPath,
                    FieldSource.FULL_TEXT_REGEX_FALLBACK, field.confidence(),
                    review ? "REVIEW" : "ACCEPTED", review, bbox
            ));
        });
    }

    private Optional<String> trustedQrValue(OcrQrResult qr, String fieldName) {
        if (qr == null || !qr.found()) {
            return Optional.empty();
        }
        String qrKey = FIELD_TO_QR_KEY.get(fieldName);
        if (qrKey == null) {
            return Optional.empty();
        }
        String raw = qr.parsed().get(qrKey);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        return validator.validateAndNormalize(fieldName, raw).or(() -> Optional.of(raw.trim()));
    }

    private Map<String, FieldExtraction> wrapLegacy(Map<String, OcrFieldResult> fields) {
        Map<String, FieldExtraction> out = new LinkedHashMap<>();
        fields.forEach((name, field) -> {
            boolean review = field.confidence() < LOW_CONFIDENCE;
            out.put(name, new FieldExtraction(
                    name, field.value(), field.rawValue(), null,
                    FieldSource.fromLegacy(field.source()), field.confidence(),
                    review ? "REVIEW" : "ACCEPTED", review, null
            ));
        });
        return out;
    }
}
