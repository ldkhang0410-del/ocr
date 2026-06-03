package com.eddie.ocr.infrastructure.persistence;

import com.eddie.ocr.domain.OcrDocumentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "ocr_job_results")
public class OcrJobResultEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_id", nullable = false, unique = true, length = 40)
    private String jobId;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, length = 64)
    private OcrDocumentType documentType;

    @Column(name = "engine_primary", nullable = false, length = 64)
    private String enginePrimary;

    @Column(name = "engine_fallback", length = 64)
    private String engineFallback;

    @Column(name = "runtime", nullable = false, length = 128)
    private String runtime;

    @Column(name = "qr_found", nullable = false)
    private boolean qrFound;

    @Column(name = "qr_raw")
    private String qrRaw;

    @Column(name = "qr_parsed_json")
    @JdbcTypeCode(SqlTypes.JSON)
    private String qrParsedJson;

    @Column(name = "full_text")
    private String fullText;

    @Column(name = "confidence", nullable = false)
    private double confidence;

    @Column(name = "fields_json", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String fieldsJson = "{}";

    @Column(name = "quality_json", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String qualityJson = "{}";

    @Column(name = "warnings_json", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String warningsJson = "[]";

    @Column(name = "processing_time_ms", nullable = false)
    private long processingTimeMs;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void prePersist() {
        createdAt = OffsetDateTime.now();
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

    public OcrDocumentType getDocumentType() {
        return documentType;
    }

    public void setDocumentType(OcrDocumentType documentType) {
        this.documentType = documentType;
    }

    public String getEnginePrimary() {
        return enginePrimary;
    }

    public void setEnginePrimary(String enginePrimary) {
        this.enginePrimary = enginePrimary;
    }

    public String getEngineFallback() {
        return engineFallback;
    }

    public void setEngineFallback(String engineFallback) {
        this.engineFallback = engineFallback;
    }

    public String getRuntime() {
        return runtime;
    }

    public void setRuntime(String runtime) {
        this.runtime = runtime;
    }

    public boolean isQrFound() {
        return qrFound;
    }

    public void setQrFound(boolean qrFound) {
        this.qrFound = qrFound;
    }

    public String getQrRaw() {
        return qrRaw;
    }

    public void setQrRaw(String qrRaw) {
        this.qrRaw = qrRaw;
    }

    public String getQrParsedJson() {
        return qrParsedJson;
    }

    public void setQrParsedJson(String qrParsedJson) {
        this.qrParsedJson = qrParsedJson;
    }

    public String getFullText() {
        return fullText;
    }

    public void setFullText(String fullText) {
        this.fullText = fullText;
    }

    public double getConfidence() {
        return confidence;
    }

    public void setConfidence(double confidence) {
        this.confidence = confidence;
    }

    public String getFieldsJson() {
        return fieldsJson;
    }

    public void setFieldsJson(String fieldsJson) {
        this.fieldsJson = fieldsJson;
    }

    public String getQualityJson() {
        return qualityJson;
    }

    public void setQualityJson(String qualityJson) {
        this.qualityJson = qualityJson;
    }

    public String getWarningsJson() {
        return warningsJson;
    }

    public void setWarningsJson(String warningsJson) {
        this.warningsJson = warningsJson;
    }

    public long getProcessingTimeMs() {
        return processingTimeMs;
    }

    public void setProcessingTimeMs(long processingTimeMs) {
        this.processingTimeMs = processingTimeMs;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
