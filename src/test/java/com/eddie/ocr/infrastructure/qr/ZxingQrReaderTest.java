package com.eddie.ocr.infrastructure.qr;

import static org.assertj.core.api.Assertions.assertThat;

import com.eddie.ocr.infrastructure.image.PreprocessedImage;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

class ZxingQrReaderTest {

    @Test
    void noQrImageReturnsNotFoundSafely() {
        BufferedImage image = new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB);
        ZxingQrReader reader = new ZxingQrReader();

        OcrQrResult result = reader.read(List.of(new PreprocessedImage("original", image)));

        assertThat(result.found()).isFalse();
        assertThat(result.parsed()).isEmpty();
    }
}
