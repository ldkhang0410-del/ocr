package com.eddie.ocr.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "document_extracted_fields")
public class DocumentExtractedFieldEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_id", nullable = false, length = 48)
    private String jobId;

    @Column(name = "field_name", nullable = false, length = 128)
    private String fieldName;

    @Column(name = "extracted_value", columnDefinition = "text")
    private String extractedValue;

    @Column(name = "normalized_value", columnDefinition = "text")
    private String normalizedValue;

    @Column(name = "field_ocr_text", columnDefinition = "text")
    private String fieldOcrText;

    @Column(name = "crop_image_path", columnDefinition = "text")
    private String cropImagePath;

    @Column(name = "document_type", length = 64)
    private String documentType;

    @Column(name = "ocr_engine_version", length = 64)
    private String ocrEngineVersion;

    @Column(name = "source", nullable = false, length = 32)
    private String source;

    @Column(name = "confidence", nullable = false)
    private double confidence;

    @Column(name = "bbox_json")
    @JdbcTypeCode(SqlTypes.JSON)
    private String bboxJson;

    @Column(name = "needs_review", nullable = false)
    private boolean needsReview;

    @Column(name = "validation_status", length = 32)
    private String validationStatus;

    @Column(name = "validation_message", columnDefinition = "text")
    private String validationMessage;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getJobId() {
        return jobId;
    }

    public void setJobId(String jobId) {
        this.jobId = jobId;
    }

    public String getFieldName() {
        return fieldName;
    }

    public void setFieldName(String fieldName) {
        this.fieldName = fieldName;
    }

    public String getExtractedValue() {
        return extractedValue;
    }

    public void setExtractedValue(String extractedValue) {
        this.extractedValue = extractedValue;
    }

    public String getNormalizedValue() {
        return normalizedValue;
    }

    public void setNormalizedValue(String normalizedValue) {
        this.normalizedValue = normalizedValue;
    }

    public String getFieldOcrText() {
        return fieldOcrText;
    }

    public void setFieldOcrText(String fieldOcrText) {
        this.fieldOcrText = fieldOcrText;
    }

    public String getCropImagePath() {
        return cropImagePath;
    }

    public void setCropImagePath(String cropImagePath) {
        this.cropImagePath = cropImagePath;
    }

    public String getDocumentType() {
        return documentType;
    }

    public void setDocumentType(String documentType) {
        this.documentType = documentType;
    }

    public String getOcrEngineVersion() {
        return ocrEngineVersion;
    }

    public void setOcrEngineVersion(String ocrEngineVersion) {
        this.ocrEngineVersion = ocrEngineVersion;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public double getConfidence() {
        return confidence;
    }

    public void setConfidence(double confidence) {
        this.confidence = confidence;
    }

    public String getBboxJson() {
        return bboxJson;
    }

    public void setBboxJson(String bboxJson) {
        this.bboxJson = bboxJson;
    }

    public boolean isNeedsReview() {
        return needsReview;
    }

    public void setNeedsReview(boolean needsReview) {
        this.needsReview = needsReview;
    }

    public String getValidationStatus() {
        return validationStatus;
    }

    public void setValidationStatus(String validationStatus) {
        this.validationStatus = validationStatus;
    }

    public String getValidationMessage() {
        return validationMessage;
    }

    public void setValidationMessage(String validationMessage) {
        this.validationMessage = validationMessage;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
