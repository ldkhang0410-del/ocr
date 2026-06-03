package com.eddie.ocr.infrastructure.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PaddleCtcDecoderTest {

    @Test
    void decodesCtcByRemovingBlankAndCollapsedDuplicates() {
        PaddleCtcDecoder decoder = new PaddleCtcDecoder();
        List<String> dictionary = List.of("A", "B", "C");
        float[][] probabilities = {
                {0.1f, 0.9f, 0.0f, 0.0f},
                {0.1f, 0.8f, 0.1f, 0.0f},
                {0.9f, 0.05f, 0.05f, 0.0f},
                {0.1f, 0.0f, 0.85f, 0.05f},
                {0.1f, 0.0f, 0.05f, 0.88f}
        };

        PaddleCtcDecoder.DecodeResult result = decoder.decode(probabilities, dictionary);

        assertThat(result.text()).isEqualTo("ABC");
        assertThat(result.confidence()).isGreaterThan(0.8);
    }
}
