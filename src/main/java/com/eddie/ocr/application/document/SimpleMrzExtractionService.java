package com.eddie.ocr.application.document;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class SimpleMrzExtractionService implements MrzExtractionService {

    @Override
    public MrzExtractionResult extract(String ocrText) {
        List<String> lines = Arrays.stream((ocrText == null ? "" : ocrText).split("\\R"))
                .map(this::sanitize)
                .filter(line -> line.length() >= 18)
                .toList();
        int firstLine = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith("IDVNM")) {
                firstLine = i;
                break;
            }
        }
        if (firstLine < 0) {
            return MrzExtractionResult.notFound();
        }
        String line1 = lines.get(firstLine);
        Optional<String> line2 = lines.stream().skip(firstLine + 1L).filter(this::looksLikeDateLine).findFirst();
        Optional<String> line3 = line2.flatMap(value -> lines.stream()
                .skip(lines.indexOf(value) + 1L)
                .filter(line -> line.contains("<") && line.chars().anyMatch(Character::isLetter))
                .findFirst());
        Map<String, String> parsed = new LinkedHashMap<>();
        String documentNumber = documentNumber(line1);
        if (!documentNumber.isBlank()) {
            parsed.put("documentNumber", documentNumber);
        }
        String idNumber = idNumber(line1);
        if (!idNumber.isBlank()) {
            parsed.put("idNumber", idNumber);
        }
        line2.ifPresent(value -> {
            parseDate(value.substring(0, Math.min(6, value.length())), true)
                    .ifPresent(date -> parsed.put("dateOfBirth", date));
            parseGender(value).ifPresent(gender -> parsed.put("gender", gender));
            if (value.length() >= 14) {
                parseDate(value.substring(8, Math.min(14, value.length())), false)
                        .ifPresent(date -> parsed.put("expiryDate", date));
            }
            if (value.contains("VNM")) {
                parsed.put("nationality", "VNM");
            }
        });
        line3.flatMap(this::parseName).ifPresent(name -> parsed.put("fullName", name));
        String raw = line2.map(value -> line3.map(name -> String.join("\n", line1, value, name))
                        .orElse(String.join("\n", line1, value)))
                .orElse(line1);
        return new MrzExtractionResult(true, raw, parsed);
    }

    private String sanitize(String value) {
        String normalized = (value == null ? "" : value)
                .toUpperCase(Locale.ROOT)
                .replaceAll("\\s+", "")
                .replaceAll("[^A-Z0-9<]", "");
        int start = normalized.indexOf("IDVNM");
        return start > 0 ? normalized.substring(start) : normalized;
    }

    private boolean looksLikeDateLine(String value) {
        return value.length() >= 18
                && value.contains("VNM")
                && digits(value.substring(0, Math.min(7, value.length()))).length() >= 6
                && digits(value.substring(8, Math.min(15, value.length()))).length() >= 6;
    }

    private String documentNumber(String line1) {
        if (line1.length() < 14) {
            return "";
        }
        String value = digits(line1.substring(5, 14));
        return value.length() >= 6 ? value : "";
    }

    private String idNumber(String line1) {
        if (line1.length() <= 15) {
            return "";
        }
        String value = digits(line1.substring(15, Math.min(29, line1.length())));
        return value.length() >= 12 ? value.substring(0, 12) : "";
    }

    private Optional<String> parseDate(String value, boolean birthDate) {
        String digits = digits(value);
        if (digits.length() < 6) {
            return Optional.empty();
        }
        try {
            int year = Integer.parseInt(digits.substring(0, 2));
            int month = Integer.parseInt(digits.substring(2, 4));
            int day = Integer.parseInt(digits.substring(4, 6));
            LocalDate date = LocalDate.of(2000 + year, month, day);
            if (birthDate && date.isAfter(LocalDate.now())) {
                date = date.minusYears(100);
            }
            return Optional.of(date.toString());
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    private Optional<String> parseGender(String value) {
        int m = value.indexOf('M');
        int f = value.indexOf('F');
        if (m >= 6 && (f < 0 || m < f)) {
            return Optional.of("Nam");
        }
        if (f >= 6) {
            return Optional.of("Nữ");
        }
        return Optional.empty();
    }

    private Optional<String> parseName(String value) {
        String cleaned = value.replace('<', ' ').replaceAll("\\s+", " ").trim();
        return cleaned.isBlank() ? Optional.empty() : Optional.of(cleaned);
    }

    private String digits(String value) {
        return (value == null ? "" : value)
                .replace('O', '0')
                .replace('Q', '0')
                .replace('I', '1')
                .replace('L', '1')
                .replace('S', '5')
                .replace('B', '8')
                .replaceAll("\\D", "");
    }
}
