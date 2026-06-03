package com.eddie.ocr.domain;

public enum DocumentJobStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    NEEDS_REVIEW,
    QUEUED,
    QR_READING,
    OCR_RUNNING,
    EXTRACTING_FIELDS,
    WAITING_REVIEW,
    READY_FOR_TEMPLATE,
    DONE,
    FAILED,
    CANCELLED
}
