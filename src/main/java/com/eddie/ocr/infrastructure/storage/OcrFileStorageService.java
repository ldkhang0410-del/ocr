package com.eddie.ocr.infrastructure.storage;

import com.eddie.ocr.domain.OcrErrorCode;
import com.eddie.ocr.domain.OcrException;
import com.eddie.ocr.infrastructure.config.OcrProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
public class OcrFileStorageService {

    private final OcrProperties properties;

    public OcrFileStorageService(OcrProperties properties) {
        this.properties = properties;
    }

    public StoredOcrFile store(String jobId, MultipartFile file) {
        validate(file);
        String extension = extension(file.getOriginalFilename());
        LocalDate today = LocalDate.now();
        Path directory = properties.storagePath()
                .resolve(String.valueOf(today.getYear()))
                .resolve("%02d".formatted(today.getMonthValue()))
                .resolve("%02d".formatted(today.getDayOfMonth()))
                .resolve(jobId);
        Path target = directory.resolve("original." + extension);
        try {
            Files.createDirectories(directory);
            file.transferTo(target);
            return new StoredOcrFile(
                    safeOriginalName(file.getOriginalFilename()),
                    target.toAbsolutePath().normalize(),
                    file.getContentType(),
                    file.getSize(),
                    extension
            );
        } catch (IOException ex) {
            throw new OcrException(OcrErrorCode.STORAGE_FAILED, "Unable to store OCR input file", ex);
        }
    }

    public void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new OcrException(OcrErrorCode.EMPTY_FILE, "OCR input file is empty");
        }
        if (file.getSize() > properties.maxFileSizeBytes()) {
            throw new OcrException(OcrErrorCode.FILE_TOO_LARGE,
                    "OCR input file exceeds " + properties.getMaxFileSizeMb() + "MB");
        }
        String extension = extension(file.getOriginalFilename());
        Set<String> allowed = properties.getAllowedExtensions().stream()
                .map(value -> value.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        if (!allowed.contains(extension)) {
            throw new OcrException(OcrErrorCode.UNSUPPORTED_FILE_TYPE,
                    "Unsupported OCR file type: " + extension);
        }
    }

    private String extension(String originalName) {
        String filename = StringUtils.cleanPath(originalName == null ? "upload" : originalName);
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            throw new OcrException(OcrErrorCode.UNSUPPORTED_FILE_TYPE, "OCR input file has no extension");
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String safeOriginalName(String originalName) {
        String cleaned = StringUtils.cleanPath(originalName == null ? "upload" : originalName);
        String normalized = Normalizer.normalize(cleaned, Normalizer.Form.NFKC);
        return normalized.replaceAll("[\\r\\n\\t]", "_");
    }

    public record StoredOcrFile(
            String originalFileName,
            Path storedPath,
            String contentType,
            long fileSize,
            String extension
    ) {
        public boolean isPdf() {
            return "pdf".equalsIgnoreCase(extension);
        }
    }
}
