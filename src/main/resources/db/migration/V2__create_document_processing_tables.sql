CREATE SEQUENCE IF NOT EXISTS document_job_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE document_jobs (
    id BIGSERIAL PRIMARY KEY,
    job_id VARCHAR(48) NOT NULL UNIQUE,
    status VARCHAR(32) NOT NULL,
    document_type_hint VARCHAR(64),
    detected_document_type VARCHAR(64),
    needs_review BOOLEAN NOT NULL DEFAULT false,
    priority INTEGER NOT NULL DEFAULT 0,
    progress INTEGER NOT NULL DEFAULT 0,
    current_step VARCHAR(128),
    retry_count INTEGER NOT NULL DEFAULT 0,
    max_retries INTEGER NOT NULL DEFAULT 3,
    error_code VARCHAR(64),
    error_message TEXT,
    worker_name VARCHAR(128),
    worker_command TEXT,
    output_directory TEXT,
    lock_owner VARCHAR(128),
    locked_at TIMESTAMP WITH TIME ZONE,
    created_by VARCHAR(128),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    queued_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    started_at TIMESTAMP WITH TIME ZONE,
    completed_at TIMESTAMP WITH TIME ZONE,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_document_jobs_status_created_at ON document_jobs(status, created_at);
CREATE INDEX idx_document_jobs_job_id ON document_jobs(job_id);

CREATE TABLE document_files (
    id BIGSERIAL PRIMARY KEY,
    file_id VARCHAR(48) NOT NULL UNIQUE,
    job_id VARCHAR(48) NOT NULL REFERENCES document_jobs(job_id) ON DELETE CASCADE,
    role VARCHAR(32) NOT NULL,
    original_file_name VARCHAR(512),
    stored_file_path TEXT NOT NULL,
    content_type VARCHAR(255),
    extension VARCHAR(16),
    file_size BIGINT NOT NULL,
    sha256 VARCHAR(64),
    page_index INTEGER,
    page_count INTEGER,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_document_files_job_id ON document_files(job_id);
CREATE INDEX idx_document_files_role ON document_files(role);

CREATE TABLE document_ocr_results (
    id BIGSERIAL PRIMARY KEY,
    job_id VARCHAR(48) NOT NULL REFERENCES document_jobs(job_id) ON DELETE CASCADE,
    file_id VARCHAR(48) REFERENCES document_files(file_id) ON DELETE SET NULL,
    page_index INTEGER,
    engine VARCHAR(128) NOT NULL,
    worker_version VARCHAR(64),
    qr_found BOOLEAN NOT NULL DEFAULT false,
    qr_raw TEXT,
    qr_parsed_json JSONB,
    mrz_raw TEXT,
    mrz_parsed_json JSONB,
    ocr_text TEXT,
    text_boxes_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    layout_blocks_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    tables_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    raw_output_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    debug_image_path TEXT,
    confidence DOUBLE PRECISION,
    errors_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    processing_time_ms BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_document_ocr_results_job_id ON document_ocr_results(job_id);
CREATE INDEX idx_document_ocr_results_file_id ON document_ocr_results(file_id);

CREATE TABLE document_extracted_fields (
    id BIGSERIAL PRIMARY KEY,
    job_id VARCHAR(48) NOT NULL REFERENCES document_jobs(job_id) ON DELETE CASCADE,
    field_name VARCHAR(128) NOT NULL,
    extracted_value TEXT,
    normalized_value TEXT,
    source VARCHAR(32) NOT NULL,
    confidence DOUBLE PRECISION NOT NULL DEFAULT 0,
    bbox_json JSONB,
    needs_review BOOLEAN NOT NULL DEFAULT false,
    validation_status VARCHAR(32),
    validation_message TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    UNIQUE (job_id, field_name)
);

CREATE INDEX idx_document_extracted_fields_job_id ON document_extracted_fields(job_id);
CREATE INDEX idx_document_extracted_fields_needs_review ON document_extracted_fields(needs_review);

CREATE TABLE document_review_corrections (
    id BIGSERIAL PRIMARY KEY,
    job_id VARCHAR(48) NOT NULL REFERENCES document_jobs(job_id) ON DELETE CASCADE,
    field_name VARCHAR(128) NOT NULL,
    extracted_value TEXT,
    corrected_value TEXT,
    reviewer_id VARCHAR(128),
    reason TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_document_review_corrections_job_id ON document_review_corrections(job_id);

CREATE TABLE document_templates (
    id BIGSERIAL PRIMARY KEY,
    template_id VARCHAR(48) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    document_type VARCHAR(64) NOT NULL,
    template_version VARCHAR(32) NOT NULL,
    file_path TEXT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT true,
    metadata_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_document_templates_document_type ON document_templates(document_type);
CREATE INDEX idx_document_templates_active ON document_templates(active);

CREATE TABLE document_template_fields (
    id BIGSERIAL PRIMARY KEY,
    template_id VARCHAR(48) NOT NULL REFERENCES document_templates(template_id) ON DELETE CASCADE,
    field_name VARCHAR(128) NOT NULL,
    field_type VARCHAR(32) NOT NULL,
    page_index INTEGER NOT NULL DEFAULT 0,
    x DOUBLE PRECISION NOT NULL,
    y DOUBLE PRECISION NOT NULL,
    width DOUBLE PRECISION NOT NULL,
    height DOUBLE PRECISION NOT NULL,
    required BOOLEAN NOT NULL DEFAULT false,
    binding_expression TEXT NOT NULL,
    style_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    UNIQUE (template_id, field_name)
);

CREATE INDEX idx_document_template_fields_template_id ON document_template_fields(template_id);
