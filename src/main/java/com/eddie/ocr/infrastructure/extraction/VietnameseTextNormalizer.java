package com.eddie.ocr.infrastructure.extraction;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class VietnameseTextNormalizer {

    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("dd.MM.yyyy"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd")
    };

    public String normalizeSpaces(String value) {
        if (value == null) {
            return "";
        }
        return SPACES.matcher(value.trim()).replaceAll(" ");
    }

    public String normalizeName(String value) {
        return normalizeSpaces(value).toUpperCase(Locale.forLanguageTag("vi-VN"));
    }

    public String normalizeId(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("\\D", "");
    }

    public Optional<String> normalizeDate(String value) {
        String cleaned = normalizeSpaces(value);
        if (cleaned.matches("\\d{8}")) {
            String formatted = cleaned.substring(0, 2) + "/" + cleaned.substring(2, 4) + "/" + cleaned.substring(4);
            return parseDate(formatted);
        }
        return parseDate(cleaned);
    }

    public String removeDiacritics(String value) {
        String normalized = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{M}", "")
                .replace('Đ', 'D')
                .replace('đ', 'd');
    }

    public Optional<String> firstMatch(String text, Pattern pattern) {
        Matcher matcher = pattern.matcher(text == null ? "" : text);
        if (matcher.find()) {
            return Optional.of(normalizeSpaces(matcher.group(1)));
        }
        return Optional.empty();
    }

    private Optional<String> parseDate(String value) {
        for (DateTimeFormatter formatter : DATE_FORMATS) {
            try {
                return Optional.of(LocalDate.parse(value, formatter).format(ISO));
            } catch (DateTimeParseException ignored) {
                // Try the next supported date shape.
            }
        }
        return Optional.empty();
    }
}
