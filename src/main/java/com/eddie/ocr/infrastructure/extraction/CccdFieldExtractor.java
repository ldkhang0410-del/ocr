package com.eddie.ocr.infrastructure.extraction;

import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.domain.OcrFieldResult;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class CccdFieldExtractor extends AbstractFieldExtractor {

    private static final String ID_LABEL = "(?:Số|So|Sé|Se|No\\.?|ID(?!VNM)|Số\\s+định\\s+danh\\s+cá\\s+nhân|So\\s+dinh\\s+danh\\s+ca\\s+nhan|Personal\\s+identification\\s*number)(?:\\s*/\\s*(?:No'?|Personal\\s+identification\\s*number))?";
    private static final String NAME_LABEL = "(?:Họ\\s+và\\s+tên|Ho\\s+va\\s+t[eéê]n|Họ\\s*,?\\s*chữ\\s*đệm\\s*và\\s*tên(?:\\s+khai\\s+sinh)?|Ho\\s*,?\\s*chu\\s*dem\\s*va\\s*ten(?:\\s+khai\\s+sinh)?)(?:\\s*/\\s*Full\\s*name)?|Full\\s*name|Ful\\s*name";
    private static final String DOB_LABEL = "(?:Ngày\\s+sinh|Ngay\\s+sinh|Ngày\\s*,?\\s*tháng\\s*,?\\s*năm\\s+sinh|Ngay\\s*,?\\s*thang\\s*,?\\s*nam\\s+sinh)(?:\\s*/\\s*Date\\s+of\\s+b(?:irth|[ií]dh|ith))?|Date\\s+of\\s+b(?:irth|[ií]dh|ith)";
    private static final String GENDER_LABEL = "(?:Giới\\s+tính|Gioi\\s+tinh|Gidi\\s+t[ií]nh)(?:\\s*/\\s*S[eo]x)?|S[eo]x";
    private static final String NATIONALITY_LABEL = "(?:Quốc\\s+t[iị]ch|Quoc\\s+tich)(?:\\s*/\\s*Nationali?t?y)?|Nationali?t?y";
    private static final String ORIGIN_LABEL = "(?:Qu[eêé]\\s+qu[aá]n|Que\\s+quan)(?:\\s*/\\s*Place\\s+of\\s+origin)?|Place\\s+of\\s+origin";
    private static final String EXPIRY_LABEL = "(?:Có\\s+giá\\s+trị\\s+đến|Co\\s+gia\\s+tri\\s+den|Date\\s+of\\s+expiry|gi[aá]\\s+v[iị]\\s+[dđ][eế]n)";
    private static final String RESIDENCE_LABEL = "(?:Nơi\\s+thường\\s+trú|Noi\\s+thuong\\s+tru|Noi\\s+thường\\s+trú|Nơi\\s+cư\\s+trú|Noi\\s+cu\\s+tru|Noi\\s+cư\\s+trú)(?:\\s*/\\s*Place\\s+of\\s+residence)?|Place\\s+of\\s+residence";
    private static final String BIRTH_PLACE_LABEL = "(?:Nơi\\s+đăng\\s+ký\\s+khai\\s+sinh|Noi\\s+dang\\s+ky\\s+khai\\s+sinh|Place\\s+of\\s+b(?:irth|inh))";
    private static final String ISSUE_LABEL = "(?:Ngày\\s*,?\\s*tháng\\s*,?\\s*năm\\s+cấp|Ngay\\s*,?\\s*thang\\s*,?\\s*nam\\s+cap|Date\\s+of\\s+issue)";
    private static final String BACK_SIDE_LABEL = "(?:Mặt\\s+sau|Mat\\s+sau)";
    private static final String NOISY_PREFIX = "(?:[0-9]{1,6}\\s+|[=~>\\-_:;,.`'\"\\\\/]+\\s*){0,4}";

    private static final Pattern OCR_DATE = Pattern.compile("([0-9OQDISBZL]{1,2}[./-][0-9OQDISBZL]{1,2}[./-][0-9OQDISBZL]{4})");
    private static final Pattern ISSUE_DATE = Pattern.compile(
            "(?:Ngay\\s*,?\\s*thang\\s*,?\\s*nam|Date\\s*,?\\s*month\\s*,?\\s*year|Ngay\\s*cap|Issue\\s*date)[^0-9OQDISBZL]{0,50}"
                    + OCR_DATE.pattern(),
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern PERSONAL_IDENTIFICATION = Pattern.compile(
            "(?:d?ac\\s+diem\\s+nhan\\s+dang|personal\\s+identification)[^\\n]{0,40}(.{4,160}?)(?=\\s*(?:Ngay\\s*,?\\s*thang|Date\\s*,?\\s*month|Ngon|Left\\s+index|Right\\s+index|IDVNM|[0-9OQDISBZL]{6}[0-9OQDISBZL]?[MF]|$))",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL
    );

    public CccdFieldExtractor(VietnameseTextNormalizer normalizer) {
        super(normalizer);
    }

    @Override
    public boolean supports(OcrDocumentType documentType) {
        return documentType == OcrDocumentType.CCCD_FRONT
                || documentType == OcrDocumentType.CCCD_BACK
                || documentType == OcrDocumentType.CITIZEN_ID
                || documentType == OcrDocumentType.UNKNOWN;
    }

    @Override
    public Map<String, OcrFieldResult> extract(String fullText, OcrQrResult qrResult) {
        Map<String, OcrFieldResult> fields = ordered();
        String text = normalizePreservingLines(fullText);
        String compactText = normalizer.normalizeSpaces(fullText);
        String asciiText = normalizer.removeDiacritics(fullText);
        Optional<CccdMrz> mrz = parseMrz(fullText);
        Optional<String> idNumber = match(compactText, ID_LABEL + "[^0-9]{0,12}([0-9]{9,12})")
                .or(() -> mrz.isPresent() ? Optional.empty() : match(compactText, "\\b([0-9]{12})\\b"));
        Optional<String> fullName = extractFieldValue(text, NAME_LABEL, DOB_LABEL + "|" + GENDER_LABEL, 90)
                .map(normalizer::normalizeName);
        Optional<String> dob = match(text, "(?:" + DOB_LABEL + ")[^0-9]{0,40}(\\d{2}[./-]\\d{2}[./-]\\d{4}|\\d{8})")
                .flatMap(normalizer::normalizeDate);
        Optional<String> gender = extractFieldValue(text, GENDER_LABEL, NATIONALITY_LABEL + "|" + ORIGIN_LABEL, 30)
                .map(this::normalizeGenderValue);
        Optional<String> nationality = extractFieldValue(text, NATIONALITY_LABEL, ORIGIN_LABEL + "|" + EXPIRY_LABEL + "|" + RESIDENCE_LABEL + "|" + BACK_SIDE_LABEL, 80)
                .map(this::cleanShortTextValue);
        Optional<String> origin = extractFieldRawValue(text, ORIGIN_LABEL, EXPIRY_LABEL + "|" + RESIDENCE_LABEL, 180)
                .map(this::cleanAddressValue);
        Optional<String> residence = extractFieldRawValue(text, RESIDENCE_LABEL, BIRTH_PLACE_LABEL + "|" + ISSUE_LABEL + "|" + ID_LABEL + "|IDVNM|$^", 220)
                .map(this::cleanAddressValue);
        Optional<String> expiry = match(text, "(?:" + EXPIRY_LABEL + ")[^0-9OQDISBZL]{0,40}(\\d{2}[./-]\\d{2}[./-]\\d{4}|\\d{8})")
                .or(() -> match(text, "Date\\s+of\\s+expiry[^0-9OQDISBZL]{0,40}(\\d{2}[./-]\\d{2}[./-]\\d{4}|\\d{8})"))
                .map(this::cleanOcrDate)
                .flatMap(normalizer::normalizeDate);
        Optional<String> issueDate = matchPattern(asciiText, ISSUE_DATE)
                .map(this::cleanOcrDate)
                .flatMap(normalizer::normalizeDate);
        Optional<String> personalIdentification = matchPattern(asciiText, PERSONAL_IDENTIFICATION)
                .map(normalizer::normalizeSpaces)
                .filter(value -> value.length() >= 4);

        if (qrResult.found()) {
            Optional<String> qrDob = Optional.ofNullable(qrResult.parsed().get("dateOfBirth"))
                    .flatMap(normalizer::normalizeDate);
            qrDob.ifPresent(value -> fields.put("dateOfBirth", new OcrFieldResult(value, 0.98, "QR_AND_OCR",
                    dob.or(() -> mrz.flatMap(CccdMrz::dateOfBirth)).orElse(qrResult.parsed().get("dateOfBirth")))));
        }
        mergeQrOcrMrz(fields, "idNumber", qrResult, "idNumber",
                idNumber.map(normalizer::normalizeId), mrz.flatMap(CccdMrz::idNumber));
        mrz.flatMap(CccdMrz::documentNumber)
                .ifPresent(value -> fields.put("documentNumber", new OcrFieldResult(value, 0.90, "MRZ", value)));
        mergeQrOcrMrz(fields, "fullName", qrResult, "fullName",
                fullName.map(normalizer::normalizeName), mrz.flatMap(CccdMrz::fullName));
        if (!fields.containsKey("dateOfBirth")) {
            putOcrOrMrz(fields, "dateOfBirth", dob, mrz.flatMap(CccdMrz::dateOfBirth), 0.88, 0.94);
        }
        mergeQrOcrMrz(fields, "gender", qrResult, "gender", gender, mrz.flatMap(CccdMrz::gender));
        putOcrOrMrz(fields, "nationality", nationality, mrz.flatMap(CccdMrz::nationality), 0.82, 0.92);
        putOcr(fields, "placeOfOrigin", origin, 0.78);
        mergeQrAndOcr(fields, "placeOfResidence", qrResult, "address", residence);
        putOcrOrMrz(fields, "expiryDate", expiry, mrz.flatMap(CccdMrz::expiryDate), 0.82, 0.94);
        putIssueDate(fields, qrResult, issueDate);
        putOcr(fields, "personalIdentification", personalIdentification, 0.62);
        mrz.ifPresent(value -> fields.put("mrz", new OcrFieldResult(value.raw(), 0.92, "MRZ", value.raw())));
        return fields;
    }

    private void putIssueDate(Map<String, OcrFieldResult> fields, OcrQrResult qrResult, Optional<String> ocrIssueDate) {
        Optional<String> qrIssueDate = qrResult.found()
                ? Optional.ofNullable(qrResult.parsed().get("issueDate")).flatMap(normalizer::normalizeDate)
                : Optional.empty();
        if (qrIssueDate.isPresent() && ocrIssueDate.isPresent()) {
            fields.put("issueDate", new OcrFieldResult(qrIssueDate.get(), 0.98, "QR_AND_OCR", ocrIssueDate.get()));
        } else if (qrIssueDate.isPresent()) {
            fields.put("issueDate", new OcrFieldResult(qrIssueDate.get(), 0.95, "QR", qrResult.parsed().get("issueDate")));
        } else {
            putOcr(fields, "issueDate", ocrIssueDate, 0.82);
        }
    }

    private void mergeQrOcrMrz(
            Map<String, OcrFieldResult> fields,
            String name,
            OcrQrResult qr,
            String qrKey,
            Optional<String> ocrValue,
            Optional<String> mrzValue
    ) {
        Optional<String> bestNonQr = ocrValue.or(() -> mrzValue);
        if (qr.found() && qr.parsed().containsKey(qrKey) && bestNonQr.isPresent()) {
            fields.put(name, new OcrFieldResult(qr.parsed().get(qrKey), 0.98, "QR_AND_OCR", bestNonQr.get()));
        } else if (qr.found() && qr.parsed().containsKey(qrKey)) {
            putQr(fields, name, qr, qrKey, 0.95);
        } else {
            putOcrOrMrz(fields, name, ocrValue, mrzValue, 0.82, 0.94);
        }
    }

    private void putOcrOrMrz(
            Map<String, OcrFieldResult> fields,
            String name,
            Optional<String> ocrValue,
            Optional<String> mrzValue,
            double ocrConfidence,
            double mrzConfidence
    ) {
        if (ocrValue.isPresent() && !ocrValue.get().isBlank()) {
            fields.put(name, new OcrFieldResult(ocrValue.get(), ocrConfidence, "OCR", ocrValue.get()));
        } else if (mrzValue.isPresent() && !mrzValue.get().isBlank()) {
            fields.put(name, new OcrFieldResult(mrzValue.get(), mrzConfidence, "MRZ", mrzValue.get()));
        }
    }

    private Optional<String> extractFieldValue(String text, String labelRegex, String stopRegex, int maxChars) {
        return extractFieldRawValue(text, labelRegex, stopRegex, maxChars)
                .map(this::cleanExtractedValue)
                .filter(value -> !value.isBlank());
    }

    private Optional<String> extractFieldRawValue(String text, String labelRegex, String stopRegex, int maxChars) {
        Pattern pattern = Pattern.compile(
                "(?is)(?:" + labelRegex + ")\\s*[:']?\\s*(.{1," + maxChars + "}?)"
                        + "(?=\\s*" + NOISY_PREFIX + "(?:" + stopRegex + ")|$)",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL
        );
        Matcher matcher = pattern.matcher(text == null ? "" : text);
        if (matcher.find()) {
            return Optional.of(matcher.group(1).trim()).filter(value -> !value.isBlank());
        }
        return Optional.empty();
    }

    private String normalizePreservingLines(String value) {
        return String.join("\n", Arrays.stream((value == null ? "" : value).split("\\R"))
                .map(normalizer::normalizeSpaces)
                .toList());
    }

    private String cleanShortTextValue(String value) {
        String cleaned = cleanExtractedValue(value);
        String ascii = normalizer.removeDiacritics(cleaned).toLowerCase(Locale.ROOT);
        if (ascii.contains("viet nam")) {
            return "Việt Nam";
        }
        if (cleaned.equalsIgnoreCase("VNM")) {
            return "VNM";
        }
        if (cleaned.length() > 12) {
            return "";
        }
        return cleaned
                .replaceAll("\\s+[A-ZĐ]$", "")
                .trim();
    }

    private String cleanAddressValue(String value) {
        List<String> lines = Arrays.stream((value == null ? "" : value).split("\\R"))
                .map(normalizer::normalizeSpaces)
                .map(this::stripLeadingFieldNoise)
                .map(this::stripLeadingAddressNoise)
                .map(this::cleanExtractedValue)
                .filter(line -> !isFieldLabelNoise(line))
                .filter(line -> !line.isBlank())
                .toList();
        return cleanExtractedValue(String.join(" ", lines));
    }

    private String cleanExtractedValue(String value) {
        if (value == null) {
            return "";
        }
        return normalizer.normalizeSpaces(value.replace('\\', ' '))
                .replaceAll("^[=~>\\-_:;,.`'\"/\\s]+", "")
                .replaceAll("[=~>\\-_:;,.`'\"/\\s]+$", "")
                .trim();
    }

    private String stripLeadingFieldNoise(String value) {
        return value == null ? "" : value.replaceAll("^[=~>\\-_:;,.`'\"/\\s]+", "").trim();
    }

    private String stripLeadingAddressNoise(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceFirst("^\\d{1,3}\\s+\\d{3,4}/\\d{1,4}\\s+", "")
                .replaceFirst("^\\d{1,3}\\s+", "")
                .trim();
    }

    private String normalizeGenderValue(String value) {
        String cleaned = cleanShortTextValue(value);
        String ascii = normalizer.removeDiacritics(cleaned).toLowerCase(Locale.ROOT);
        if (ascii.contains("female") || ascii.matches(".*\\bnu\\b.*")) {
            return "Nữ";
        }
        if (ascii.contains("male") || ascii.matches(".*\\bnam\\b.*")) {
            return "Nam";
        }
        return cleaned;
    }

    private boolean isFieldLabelNoise(String value) {
        String ascii = normalizer.removeDiacritics(value).toLowerCase(Locale.ROOT);
        return ascii.contains("gia vi den")
                || ascii.contains("gia tri den")
                || ascii.contains("date of expiry")
                || ascii.contains("noi thuong tru")
                || ascii.contains("place of residence")
                || ascii.contains("que quan")
                || ascii.contains("place of origin");
    }

    private Optional<String> matchPattern(String text, Pattern pattern) {
        Matcher matcher = pattern.matcher(text == null ? "" : text);
        if (matcher.find()) {
            return Optional.of(normalizer.normalizeSpaces(matcher.group(1)));
        }
        return Optional.empty();
    }

    private Optional<CccdMrz> parseMrz(String fullText) {
        List<String> lines = Arrays.stream((fullText == null ? "" : fullText).split("\\R"))
                .map(this::sanitizeMrzLine)
                .filter(line -> line.length() >= 18)
                .toList();

        int line1Index = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith("IDVNM") && lines.get(i).length() >= 20) {
                line1Index = i;
                break;
            }
        }
        if (line1Index < 0) {
            return Optional.empty();
        }

        String line1 = lines.get(line1Index);
        int line2Index = -1;
        for (int i = line1Index + 1; i < lines.size(); i++) {
            if (looksLikeMrzDateLine(lines.get(i))) {
                line2Index = i;
                break;
            }
        }
        if (line2Index < 0) {
            return Optional.empty();
        }

        String line2 = lines.get(line2Index);
        Optional<String> line3 = lines.stream()
                .skip(line2Index + 1L)
                .filter(line -> line.contains("<") && line.chars().anyMatch(Character::isLetter))
                .findFirst();

        String documentNumber = extractDocumentNumber(line1);
        String idNumber = extractCccdNumber(line1);
        String raw = line3.map(value -> String.join("\n", line1, line2, value))
                .orElse(String.join("\n", line1, line2));
        return Optional.of(new CccdMrz(
                raw,
                blankToOptional(idNumber),
                blankToOptional(documentNumber),
                parseMrzDate(safeSubstring(line2, 0, 6), true),
                parseMrzGender(line2),
                parseMrzDate(safeSubstring(line2, 8, 14), false),
                line2.length() >= 18 ? Optional.of(safeSubstring(line2, 15, 18)) : Optional.empty(),
                line3.flatMap(this::parseMrzName)
        ));
    }

    private String sanitizeMrzLine(String line) {
        String normalized = normalizer.removeDiacritics(line)
                .toUpperCase(Locale.ROOT)
                .replaceAll("\\s+", "")
                .replaceAll("[^A-Z0-9<]", "");
        int mrzStart = normalized.indexOf("IDVNM");
        if (mrzStart > 0) {
            return normalized.substring(mrzStart);
        }
        return normalized;
    }

    private boolean looksLikeMrzDateLine(String line) {
        if (line.length() < 18 || !line.contains("VNM")) {
            return false;
        }
        String birth = digitsFromMrz(safeSubstring(line, 0, 7));
        String expiry = digitsFromMrz(safeSubstring(line, 8, 15));
        return birth.length() >= 6
                && expiry.length() >= 6
                && (line.indexOf('M') >= 6 || line.indexOf('F') >= 6);
    }

    private String extractDocumentNumber(String line1) {
        if (line1.length() < 14) {
            return "";
        }
        String documentNumber = digitsFromMrz(safeSubstring(line1, 5, 14));
        return documentNumber.length() >= 6 ? documentNumber : "";
    }

    private String extractCccdNumber(String line1) {
        if (line1.length() <= 15) {
            return "";
        }
        String optionalData = digitsFromMrz(safeSubstring(line1, 15, Math.min(29, line1.length())));
        if (optionalData.length() >= 12) {
            return optionalData.substring(0, 12);
        }
        return "";
    }

    private Optional<String> parseMrzDate(String value, boolean birthDate) {
        String digits = digitsFromMrz(value);
        if (digits.length() < 6) {
            return Optional.empty();
        }
        int year = Integer.parseInt(digits.substring(0, 2));
        int month = Integer.parseInt(digits.substring(2, 4));
        int day = Integer.parseInt(digits.substring(4, 6));
        int fullYear = 2000 + year;
        LocalDate parsed;
        try {
            parsed = LocalDate.of(fullYear, month, day);
        } catch (RuntimeException ignored) {
            return Optional.empty();
        }
        if (birthDate && parsed.isAfter(LocalDate.now())) {
            parsed = parsed.minusYears(100);
        }
        return Optional.of(parsed.toString());
    }

    private Optional<String> parseMrzGender(String line2) {
        if (line2.length() <= 7) {
            return Optional.empty();
        }
        char value = line2.charAt(7);
        if (value == 'M') {
            return Optional.of("Nam");
        }
        if (value == 'F') {
            return Optional.of("Nữ");
        }
        return Optional.empty();
    }

    private Optional<String> parseMrzName(String line3) {
        String cleaned = line3.replaceAll("<+$", "");
        if (cleaned.isBlank()) {
            return Optional.empty();
        }
        String[] parts = cleaned.split("<<", 2);
        String name = parts.length == 2
                ? parts[0].replace('<', ' ') + " " + parts[1].replace('<', ' ')
                : cleaned.replace('<', ' ');
        return Optional.of(normalizer.normalizeName(name));
    }

    private String cleanOcrDate(String value) {
        return value.toUpperCase(Locale.ROOT)
                .replace('O', '0')
                .replace('Q', '0')
                .replace('D', '0')
                .replace('I', '1')
                .replace('L', '1')
                .replace('S', '5')
                .replace('B', '8')
                .replace('Z', '2');
    }

    private String digitsFromMrz(String value) {
        return cleanOcrDate(value).replaceAll("\\D", "");
    }

    private String safeSubstring(String value, int beginIndex, int endIndex) {
        if (value == null || beginIndex >= value.length()) {
            return "";
        }
        return value.substring(Math.max(0, beginIndex), Math.min(value.length(), endIndex));
    }

    private Optional<String> blankToOptional(String value) {
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(value);
    }

    private record CccdMrz(
            String raw,
            Optional<String> idNumber,
            Optional<String> documentNumber,
            Optional<String> dateOfBirth,
            Optional<String> gender,
            Optional<String> expiryDate,
            Optional<String> nationality,
            Optional<String> fullName
    ) {
    }
}
