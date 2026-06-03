package com.eddie.ocr.application.document.training;

import com.eddie.ocr.infrastructure.persistence.DocumentExtractedFieldEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentExtractedFieldRepository;
import com.eddie.ocr.infrastructure.persistence.DocumentReviewCorrectionEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentReviewCorrectionRepository;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Assembles field-level training samples from persisted extraction results and human corrections.
 *
 * <p>Read-only: it joins each extracted field that has a saved crop image with its latest review
 * correction (falling back to the normalized extracted value when no correction exists), producing
 * {@link TrainingSample}s for a future field-OCR training/export pipeline.
 */
@Service
public class TrainingSampleExportService {

    private final DocumentExtractedFieldRepository fieldRepository;
    private final DocumentReviewCorrectionRepository correctionRepository;

    public TrainingSampleExportService(
            DocumentExtractedFieldRepository fieldRepository,
            DocumentReviewCorrectionRepository correctionRepository
    ) {
        this.fieldRepository = fieldRepository;
        this.correctionRepository = correctionRepository;
    }

    public List<TrainingSample> exportForJob(String jobId) {
        return fieldRepository.findByJobIdOrderByFieldNameAsc(jobId).stream()
                .filter(field -> field.getCropImagePath() != null && !field.getCropImagePath().isBlank())
                .map(field -> new TrainingSample(
                        field.getCropImagePath(),
                        correctedValue(jobId, field),
                        field.getDocumentType(),
                        field.getFieldName(),
                        field.getOcrEngineVersion()
                ))
                .toList();
    }

    private String correctedValue(String jobId, DocumentExtractedFieldEntity field) {
        return correctionRepository
                .findFirstByJobIdAndFieldNameOrderByCreatedAtDesc(jobId, field.getFieldName())
                .map(DocumentReviewCorrectionEntity::getCorrectedValue)
                .filter(value -> value != null && !value.isBlank())
                .orElse(field.getNormalizedValue());
    }
}
