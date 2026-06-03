CREATE SEQUENCE IF NOT EXISTS ocr_job_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE ocr_jobs (
    id BIGSERIAL PRIMARY KEY,
    job_id VARCHAR(40) NOT NULL UNIQUE,
    original_file_name VARCHAR(512) NOT NULL,
    stored_file_path TEXT NOT NULL,
    content_type VARCHAR(255),
    file_size BIGINT NOT NULL,
    status VARCHAR(32) NOT NULL,
    document_type_hint VARCHAR(64),
    detected_document_type VARCHAR(64),
    progress INTEGER NOT NULL DEFAULT 0,
    current_step VARCHAR(128),
    retry_count INTEGER NOT NULL DEFAULT 0,
    error_message TEXT,
    lock_owner VARCHAR(128),
    locked_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    started_at TIMESTAMP WITH TIME ZONE,
    completed_at TIMESTAMP WITH TIME ZONE,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_ocr_jobs_status_created_at ON ocr_jobs(status, created_at);
CREATE INDEX idx_ocr_jobs_job_id ON ocr_jobs(job_id);

CREATE TABLE ocr_job_results (
    id BIGSERIAL PRIMARY KEY,
    job_id VARCHAR(40) NOT NULL UNIQUE REFERENCES ocr_jobs(job_id) ON DELETE CASCADE,
    document_type VARCHAR(64) NOT NULL,
    engine_primary VARCHAR(64) NOT NULL,
    engine_fallback VARCHAR(64),
    runtime VARCHAR(128) NOT NULL,
    qr_found BOOLEAN NOT NULL DEFAULT false,
    qr_raw TEXT,
    qr_parsed_json JSONB,
    full_text TEXT,
    confidence DOUBLE PRECISION NOT NULL DEFAULT 0,
    fields_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    quality_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    warnings_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    processing_time_ms BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_ocr_job_results_job_id ON ocr_job_results(job_id);
