package com.eddie.ocr.infrastructure.extraction;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Field-level validation and normalization for the template/field-OCR path.
 *
 * <p>This is the <strong>only</strong> place regex is used in the new extraction path, and strictly
 * for validation, normalization, and cleanup — never to locate or map a field within full OCR text.
 * Each method returns a normalized value when the input is valid for the field, or empty otherwise,
 * so the orchestrator can fall back to other sources when field OCR produces something implausible.
 */
@Component
public class FieldValidator {

    private static final Pattern ID_9_OR_12 = Pattern.compile("\\d{9}|\\d{12}");
    private static final Pattern HAS_DIGIT = Pattern.compile("\\d");
    private static final Pattern HAS_LETTER = Pattern.compile("\\p{L}");

    private final VietnameseTextNormalizer normalizer;

    public FieldValidator(VietnameseTextNormalizer normalizer) {
        this.normalizer = normalizer;
    }

    /**
     * Validates and normalizes {@code rawValue} for the given field name, dispatching to the
     * field-specific rule. Unknown fields fall back to generic text cleanup.
     */
    public Optional<String> validateAndNormalize(String fieldName, String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return Optional.empty();
        }
        return switch (fieldName) {
            case "idNumber", "oldIdNumber", "documentNumber" -> validateIdNumber(rawValue);
            case "dateOfBirth", "issueDate", "expiryDate" -> validateDate(rawValue);
            case "gender" -> normalizeGender(rawValue);
            case "nationality" -> normalizeNationality(rawValue);
            case "fullName" -> validateName(rawValue);
            case "placeOfOrigin", "placeOfResidence", "address", "personalIdentification" ->
                    validateAddress(rawValue);
            default -> {
                String cleaned = normalizer.normalizeSpaces(rawValue);
                yield cleaned.isBlank() ? Optional.empty() : Optional.of(cleaned);
            }
        };
    }

    /** Citizen number must be exactly 9 (old CMND) or 12 (CCCD) digits after stripping non-digits. */
    public Optional<String> validateIdNumber(String rawValue) {
        String digits = normalizer.normalizeId(rawValue);
        return ID_9_OR_12.matcher(digits).matches() ? Optional.of(digits) : Optional.empty();
    }

    /** Date must parse as dd/mm/yyyy (or the 8-digit form); returns ISO {@code yyyy-MM-dd}. */
    public Optional<String> validateDate(String rawValue) {
        return normalizer.normalizeDate(rawValue);
    }

    /** Gender must resolve to Vietnamese {@code Nam}/{@code Nữ}. */
    public Optional<String> normalizeGender(String rawValue) {
        String ascii = normalizer.removeDiacritics(rawValue).toLowerCase(Locale.ROOT);
        if (ascii.contains("female") || ascii.matches(".*\\bnu\\b.*")) {
            return Optional.of("Nữ");
        }
        if (ascii.contains("male") || ascii.matches(".*\\bnam\\b.*")) {
            return Optional.of("Nam");
        }
        return Optional.empty();
    }

    /** Nationality must look like a Vietnamese nationality token. */
    public Optional<String> normalizeNationality(String rawValue) {
        String ascii = normalizer.removeDiacritics(rawValue).toLowerCase(Locale.ROOT);
        if (ascii.contains("viet nam") || ascii.contains("vietnam")) {
            return Optional.of("Việt Nam");
        }
        if (ascii.contains("vnm")) {
            return Optional.of("VNM");
        }
        return Optional.empty();
    }

    private Optional<String> validateName(String rawValue) {
        String cleaned = normalizer.normalizeSpaces(rawValue);
        if (cleaned.length() < 4 || cleaned.length() > 80) {
            return Optional.empty();
        }
        if (HAS_DIGIT.matcher(cleaned).find() || !HAS_LETTER.matcher(cleaned).find()) {
            return Optional.empty();
        }
        return Optional.of(normalizer.normalizeName(cleaned));
    }

    private Optional<String> validateAddress(String rawValue) {
        String cleaned = normalizer.normalizeSpaces(rawValue);
        // 160 chars comfortably fits a full hierarchical Vietnamese address while rejecting a
        // whole-page crop that slipped through (which would otherwise masquerade as an address).
        if (cleaned.length() < 4 || cleaned.length() > 160 || !HAS_LETTER.matcher(cleaned).find()) {
            return Optional.empty();
        }
        return Optional.of(cleaned);
    }

    /** Compares two normalized field values for QR/OCR conflict detection (digits-only for ids). */
    public boolean matches(String fieldName, String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        if (fieldName.toLowerCase(Locale.ROOT).contains("id") || "documentNumber".equals(fieldName)) {
            return normalizer.normalizeId(a).equals(normalizer.normalizeId(b));
        }
        return normalizer.removeDiacritics(a).equalsIgnoreCase(normalizer.removeDiacritics(b));
    }
}
