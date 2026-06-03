package com.eddie.ocr.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "document_ocr_results")
public class DocumentOcrResultEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_id", nullable = false, length = 48)
    private String jobId;

    @Column(name = "file_id", length = 48)
    private String fileId;

    @Column(name = "page_index")
    private Integer pageIndex;

    @Column(name = "engine", nullable = false, length = 128)
    private String engine = "DeepDoc + VietOCR ONNX";

    @Column(name = "worker_version", length = 64)
    private String workerVersion;

    @Column(name = "qr_found", nullable = false)
    private boolean qrFound;

    @Column(name = "qr_raw", columnDefinition = "text")
    private String qrRaw;

    @Column(name = "qr_parsed_json")
    @JdbcTypeCode(SqlTypes.JSON)
    private String qrParsedJson;

    @Column(name = "mrz_raw", columnDefinition = "text")
    private String mrzRaw;

    @Column(name = "mrz_parsed_json")
    @JdbcTypeCode(SqlTypes.JSON)
    private String mrzParsedJson;

    @Column(name = "ocr_text", columnDefinition = "text")
    private String ocrText;

    @Column(name = "text_boxes_json", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String textBoxesJson = "[]";

    @Column(name = "layout_blocks_json", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String layoutBlocksJson = "[]";

    @Column(name = "tables_json", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String tablesJson = "[]";

    @Column(name = "raw_output_json", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String rawOutputJson = "{}";

    @Column(name = "debug_image_path", columnDefinition = "text")
    private String debugImagePath;

    @Column(name = "confidence")
    private Double confidence;

    @Column(name = "errors_json", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String errorsJson = "[]";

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

    public String getFileId() {
        return fileId;
    }

    public void setFileId(String fileId) {
        this.fileId = fileId;
    }

    public Integer getPageIndex() {
        return pageIndex;
    }

    public void setPageIndex(Integer pageIndex) {
        this.pageIndex = pageIndex;
    }

    public String getEngine() {
        return engine;
    }

    public void setEngine(String engine) {
        this.engine = engine;
    }

    public String getWorkerVersion() {
        return workerVersion;
    }

    public void setWorkerVersion(String workerVersion) {
        this.workerVersion = workerVersion;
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

    public String getMrzRaw() {
        return mrzRaw;
    }

    public void setMrzRaw(String mrzRaw) {
        this.mrzRaw = mrzRaw;
    }

    public String getMrzParsedJson() {
        return mrzParsedJson;
    }

    public void setMrzParsedJson(String mrzParsedJson) {
        this.mrzParsedJson = mrzParsedJson;
    }

    public String getOcrText() {
        return ocrText;
    }

    public void setOcrText(String ocrText) {
        this.ocrText = ocrText;
    }

    public String getTextBoxesJson() {
        return textBoxesJson;
    }

    public void setTextBoxesJson(String textBoxesJson) {
        this.textBoxesJson = textBoxesJson;
    }

    public String getLayoutBlocksJson() {
        return layoutBlocksJson;
    }

    public void setLayoutBlocksJson(String layoutBlocksJson) {
        this.layoutBlocksJson = layoutBlocksJson;
    }

    public String getTablesJson() {
        return tablesJson;
    }

    public void setTablesJson(String tablesJson) {
        this.tablesJson = tablesJson;
    }

    public String getRawOutputJson() {
        return rawOutputJson;
    }

    public void setRawOutputJson(String rawOutputJson) {
        this.rawOutputJson = rawOutputJson;
    }

    public String getDebugImagePath() {
        return debugImagePath;
    }

    public void setDebugImagePath(String debugImagePath) {
        this.debugImagePath = debugImagePath;
    }

    public Double getConfidence() {
        return confidence;
    }

    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }

    public String getErrorsJson() {
        return errorsJson;
    }

    public void setErrorsJson(String errorsJson) {
        this.errorsJson = errorsJson;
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
