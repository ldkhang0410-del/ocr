-- Field/template-based extraction: per-field crop image, raw field OCR (separate from full text),
-- document type, and the OCR engine/model version used. These support review and future training-data
-- export. Regex over full text is now a fallback, recorded via the `source` column
-- (e.g. FIELD_OCR, QR, MRZ, FULL_TEXT_REGEX_FALLBACK).

ALTER TABLE document_extracted_fields ADD COLUMN IF NOT EXISTS field_ocr_text TEXT;
ALTER TABLE document_extracted_fields ADD COLUMN IF NOT EXISTS crop_image_path TEXT;
ALTER TABLE document_extracted_fields ADD COLUMN IF NOT EXISTS document_type VARCHAR(64);
ALTER TABLE document_extracted_fields ADD COLUMN IF NOT EXISTS ocr_engine_version VARCHAR(64);
