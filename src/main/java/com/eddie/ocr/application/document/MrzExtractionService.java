package com.eddie.ocr.application.document;

public interface MrzExtractionService {

    MrzExtractionResult extract(String ocrText);
}
