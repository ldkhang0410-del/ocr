package com.eddie.ocr.infrastructure.engine;

import com.eddie.ocr.domain.OcrEngineType;
import com.eddie.ocr.domain.OcrWarningCode;
import java.util.List;

public record OcrEngineResult(
        OcrEngineType engineType,
        String fullText,
        double confidence,
        List<OcrTextBox> boxes,
        List<OcrWarningCode> warnings
) {
    public static OcrEngineResult empty(OcrEngineType engineType, List<OcrWarningCode> warnings) {
        return new OcrEngineResult(engineType, "", 0.0, List.of(), warnings);
    }

    public boolean hasUsableText() {
        return fullText != null && !fullText.isBlank();
    }
}
