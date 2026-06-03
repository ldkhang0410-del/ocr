package com.eddie.ocr.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.eddie.ocr.domain.OcrErrorCode;
import com.eddie.ocr.domain.OcrException;
import com.eddie.ocr.infrastructure.config.OcrProperties;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class OcrFileStorageServiceTest {

    @TempDir
    java.nio.file.Path tempDir;

    @Test
    void rejectsUnsupportedFileType() {
        OcrFileStorageService service = new OcrFileStorageService(properties());
        MockMultipartFile file = new MockMultipartFile("file", "bad.txt", "text/plain", "x".getBytes());

        assertThatThrownBy(() -> service.validate(file))
                .isInstanceOf(OcrException.class)
                .extracting("code")
                .isEqualTo(OcrErrorCode.UNSUPPORTED_FILE_TYPE);
    }

    @Test
    void storesFileUnderJobDirectory() {
        OcrFileStorageService service = new OcrFileStorageService(properties());
        MockMultipartFile file = new MockMultipartFile("file", "image.png", "image/png", new byte[]{1, 2, 3});

        OcrFileStorageService.StoredOcrFile stored = service.store("ocr_test_000001", file);

        assertThat(Files.exists(stored.storedPath())).isTrue();
        assertThat(stored.storedPath().toString()).contains("ocr_test_000001");
        assertThat(stored.extension()).isEqualTo("png");
    }

    private OcrProperties properties() {
        OcrProperties properties = new OcrProperties();
        properties.setStorageDir(tempDir.toString());
        return properties;
    }
}
