package com.eddie.ocr.application.document;

public interface DocumentOcrInferenceService {

    OcrInferenceResult recognize(PreprocessingResult preprocessingResult);
}
