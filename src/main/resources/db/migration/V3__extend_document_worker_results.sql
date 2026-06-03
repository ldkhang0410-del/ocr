ALTER TABLE document_ocr_results
    ADD COLUMN IF NOT EXISTS qr_found BOOLEAN NOT NULL DEFAULT false;

ALTER TABLE document_ocr_results
    ADD COLUMN IF NOT EXISTS qr_raw TEXT;

ALTER TABLE document_ocr_results
    ADD COLUMN IF NOT EXISTS qr_parsed_json JSONB;

ALTER TABLE document_ocr_results
    ADD COLUMN IF NOT EXISTS mrz_raw TEXT;

ALTER TABLE document_ocr_results
    ADD COLUMN IF NOT EXISTS mrz_parsed_json JSONB;

ALTER TABLE document_ocr_results
    ALTER COLUMN confidence DROP NOT NULL;
