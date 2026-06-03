package com.eddie.ocr.application.document.training;

/**
 * One field-level training sample: a crop image paired with its (optionally human-corrected) value,
 * labelled with document type, field name, and the OCR engine/model version that produced it.
 */
public record TrainingSample(
        String cropImagePath,
        String correctedValue,
        String documentType,
        String fieldName,
        String ocrEngineVersion
) {
}
