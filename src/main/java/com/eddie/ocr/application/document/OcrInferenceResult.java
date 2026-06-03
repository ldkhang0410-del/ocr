package com.eddie.ocr.application.document;

import java.util.List;

public record OcrInferenceResult(
        String engineName,
        String modelVersion,
        String runtime,
        String fullText,
        Double confidence,
        List<OcrTextBlock> textBlocks,
        List<String> warnings
) {
}
