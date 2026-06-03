# CPU OCR Backend

Standalone Java 21 + Spring Boot 3.5 backend for local/offline Vietnamese document processing. The current service runs OCR jobs asynchronously on CPU, stores queue/result state in PostgreSQL, reads QR/barcode data before OCR, and returns normalized JSON.

The next implementation direction is a local-first document-processing module for Vietnamese documents, especially CCCD / citizen ID cards, using a Spring Boot backend plus a local Python OCR worker based on DeepDoc and VietOCR ONNX.

## Research Anchors

- DeepDoc lives in the InfiniFlow RAGFlow repository and exposes `deepdoc/vision/t_ocr.py` for OCR plus `deepdoc/vision/t_recognizer.py` for layout recognition and table structure recognition.
- DeepDoc layout recognition covers text, title, figure, figure caption, table, table caption, header, footer, reference, and equation blocks.
- DeepDoc table structure recognition exposes table labels such as column, row, column header, projected row header, and spanning cell.
- The InfiniFlow DeepDoc Hugging Face bundle is Apache-2.0 and includes ONNX assets such as `det.onnx`, `rec.onnx`, `layout*.onnx`, and `tsr.onnx`.
- VietOCR is an Apache-2.0 Vietnamese Transformer OCR library. The ONNX runtime path should be implemented as this project worker's adapter/export target, then validated against CCCD and scanned Vietnamese documents.

Links:

- https://github.com/infiniflow/ragflow/blob/main/deepdoc/README.md
- https://huggingface.co/InfiniFlow/deepdoc/tree/main
- https://github.com/pbcquoc/vietocr

## Architecture

```mermaid
flowchart LR
  Client --> API[REST API]
  API --> Upload[DocumentUploadController]
  Upload --> Storage[Local File Storage]
  Upload --> Jobs[(document_jobs)]
  Upload --> Files[(document_files)]

  Scheduler[DocumentWorkerService] --> Jobs
  Scheduler --> QR[ZXing QR Decoder]
  Scheduler --> Py[Local Python Worker]
  Py --> DeepDoc[DeepDoc OCR + Layout + TSR]
  Py --> VietOCR[VietOCR ONNX Text Recognition]
  Py --> OcrResults[(document_ocr_results)]

  QR --> Resolve[Field Resolver: QR → FIELD_OCR → MRZ → regex fallback]
  Templates[(document_templates + document_template_fields)] --> Crop[Template Field Crops]
  OcrResults --> Crop
  Crop --> FieldOCR[Per-field OCR + FieldValidator]
  FieldOCR --> Resolve
  Resolve --> Fields[(document_extracted_fields + crop images)]
  Fields --> Review[Review / Correction API]
  Review --> Corrections[(document_review_corrections)]
  Corrections --> Training[Training Sample Export]
  Corrections --> Fill[Template Fill API]
  Templates --> Fill
```

> **Extraction policy:** Regex is **not** the primary field-mapping mechanism. Fields are mapped by
> trusted QR data first, then by OCR run on template-defined field crops, then by MRZ. Regex
> (`FieldValidator`) is used only for validation, normalization, cleanup, and as a last-resort
> fallback when a field crop is missing or fails validation. See [CCCD Extraction Strategy](#cccd-extraction-strategy).

## Current API

The existing OCR-only API remains available.

Create a legacy OCR job:

```bash
curl -F "file=@sample.png" \
  -F "documentType=CCCD_FRONT" \
  http://localhost:8080/api/ocr/jobs
```

Check legacy OCR status:

```bash
curl http://localhost:8080/api/ocr/jobs/{jobId}
```

Fetch legacy OCR result when `DONE`:

```bash
curl http://localhost:8080/api/ocr/jobs/{jobId}/result
```

Result requests return `409 JOB_NOT_COMPLETED` until processing finishes.

## Document Processing API

The document API now creates durable jobs and exposes status, file metadata, OCR summaries, and extracted fields.

Create a document-processing job:

```bash
curl -F "file=@cccd-front.png" \
  -F "documentType=CCCD" \
  -F "createdBy=operator-1" \
  http://localhost:8080/api/documents/jobs
```

Response:

```json
{
  "jobId": "doc_20260603_000001",
  "status": "PENDING",
  "documentTypeHint": "CCCD",
  "createdAt": "2026-06-03T10:15:30.123+07:00"
}
```

Check document job status:

```bash
curl http://localhost:8080/api/documents/jobs/{jobId}
```

List files associated with a document job:

```bash
curl http://localhost:8080/api/documents/jobs/{jobId}/files
```

Planned follow-up APIs:

- `GET /api/documents/jobs/{jobId}/ocr-result`
- `GET /api/documents/jobs/{jobId}/fields`
- `PATCH /api/documents/jobs/{jobId}/review-corrections`
- `GET /api/documents/jobs/{jobId}/final-result`
- `POST /api/documents/jobs/{jobId}/template-fills`
- `POST /api/document-templates`
- `GET /api/document-templates?documentType=CCCD`

## Data Model

Flyway migration `V2__create_document_processing_tables.sql` creates the document-processing schema. `V3__extend_document_worker_results.sql` adds explicit QR/MRZ storage to OCR results and allows OCR confidence to be null when no model confidence is available.

- `document_jobs`: durable queue/status record, lifecycle timestamps, retry state, worker command, output directory, review flag, and error fields.
- `document_files`: original uploads and generated artifacts such as preprocessed images, OCR JSON, debug images, and template outputs.
- `document_ocr_results`: DeepDoc + VietOCR output text, text boxes, layout blocks, tables, raw worker JSON, debug image path, confidence, and errors.
- `document_extracted_fields`: per-field results — raw field OCR (`field_ocr_text`, separate from full OCR text), normalized value, `source` (`QR`, `FIELD_OCR`, `MRZ`, `QR_AND_OCR`, `OCR`, `FULL_TEXT_REGEX_FALLBACK`), confidence/rule score, bounding box, the saved crop image path (`crop_image_path`), document type, OCR engine/model version, validation status, and review flag. Added by `V4__add_field_extraction_columns.sql`.
- `document_review_corrections`: human corrections that preserve both extracted and corrected values.
- `document_templates`: local PDF/image template definitions and metadata.
- `document_template_fields`: fill coordinates, field type, binding expression, page index, and style metadata.

The older `ocr_jobs` and `ocr_job_results` tables are kept for the current Java OCR path.

## Job Lifecycle

Document jobs now use these primary statuses:

1. `PENDING`: file is stored and ready to be claimed.
2. `PROCESSING`: a worker has locked the job and is running preprocessing, QR, OCR, MRZ, and field extraction.
3. `COMPLETED`: required fields were extracted with acceptable rule confidence.
4. `NEEDS_REVIEW`: the job ran successfully, but important fields are missing, low-confidence, or conflicting.
5. `FAILED`: technical failure, such as unsupported input, unreadable image/PDF, worker timeout, or persistence error.
6. `CANCELLED`: reserved for user/system cancellation.

Legacy/finer-grained enum values such as `QUEUED`, `QR_READING`, `OCR_RUNNING`, and `EXTRACTING_FIELDS` remain in code for compatibility, but new document jobs start as `PENDING`.

```mermaid
stateDiagram-v2
  [*] --> PENDING
  PENDING --> PROCESSING: claim with FOR UPDATE SKIP LOCKED
  PROCESSING --> COMPLETED: required fields pass checks
  PROCESSING --> NEEDS_REVIEW: missing/low-confidence/conflicting data
  PROCESSING --> FAILED: technical failure
  PENDING --> CANCELLED
  PROCESSING --> CANCELLED
```

Retry behavior:

- Worker failures increment `retry_count` and persist `error_code` / `error_message`.
- Failed OCR runs keep the original upload and any debug artifacts.
- Conflicting QR/OCR values do not fail the job; they set `needs_review=true`.
- Worker timeout, missing JSON output, invalid JSON, or unreadable input should record `error_code`, `error_message`, and the last worker command.

## Step 2 Worker

`DocumentWorkerService` scans for `PENDING` document jobs when `ocr.document-worker.enabled=true`, claims rows with PostgreSQL `FOR UPDATE SKIP LOCKED`, marks them `PROCESSING`, and dispatches work on the configured OCR executor. The test profile disables this worker by default to keep tests deterministic.

The worker currently uses an in-process Java adapter:

1. Load the original file from `document_files`.
2. Parse the persisted worker command JSON from `document_jobs.worker_command`.
3. Run `DocumentPreprocessingService`.
4. Run ZXing QR extraction separately from OCR.
5. Run `DocumentOcrInferenceService`, currently an adapter around the existing Java OCR router.
6. Run `MrzExtractionService` against OCR text and store MRZ separately.
7. For CCCD, run `TemplateFieldExtractionService`: crop template field regions, run per-field OCR, validate, and resolve each field QR → FIELD_OCR → MRZ → regex fallback. Non-CCCD types still use the legacy regex extractors.
8. Store OCR, QR, MRZ, artifacts, field crops, and fields in the new document tables.
9. Mark the job `COMPLETED`, `NEEDS_REVIEW`, or `FAILED`.

## Preprocessing Flow

`DefaultDocumentPreprocessingService` keeps the original upload unchanged and creates a clean PNG working image:

1. Validate supported image/PDF extension.
2. Convert the first PDF page with PDFBox when the input is PDF.
3. Read supported image files with `ImageIO`.
4. Write `worker-output/ocr-input-page-0.png`.
5. Generate OCR variants through the existing preprocessing component.
6. Store the generated OCR input in `document_files` with role `OCR_INPUT`.

OpenCV remains isolated behind the existing preprocessing component. If OpenCV/native loading fails, the original Java image path can still be used.

## OCR, QR, and MRZ Flow

- QR: ZXing runs before OCR and stores `qr_found`, `qr_raw`, and `qr_parsed_json` in `document_ocr_results`. QR data is a high-confidence extraction source only; it is not used for signing or auto-generating signed QR output.
- OCR: Step 2 stores OCR text, text boxes, engine name, model/runtime label, and confidence when the active engine provides one. If no usable OCR result exists, confidence is stored as null rather than invented.
- MRZ: MRZ is parsed from OCR text by `MrzExtractionService` and stored as `mrz_raw` plus `mrz_parsed_json`. MRZ is treated as a separate data source, not as model output.
- Fields: `document_extracted_fields` stores field name, raw field OCR (`field_ocr_text`), normalized value, source (`QR`, `FIELD_OCR`, `MRZ`, `QR_AND_OCR`, `OCR`, `FULL_TEXT_REGEX_FALLBACK`), rule confidence, crop image path, document type, OCR engine/model version, validation status, and review flag. Regex (`FULL_TEXT_REGEX_FALLBACK`) is a fallback source, not the primary one.

## Local Python Worker

Expected command shape:

```bash
python t_ocr.py --inputs=<input_file_or_folder> --output_dir=<output_dir>
```

Backend-created jobs persist JSON command metadata so the worker can resolve inputs deterministically:

```json
{
  "command": "python t_ocr.py",
  "inputs": "/path/to/original.png",
  "outputDir": "/path/to/worker-output",
  "engine": "DeepDoc + VietOCR ONNX",
  "documentTypeHint": "CCCD"
}
```

Worker requirements:

- Run locally/offline.
- Prefer CPU execution with ONNX Runtime.
- Use DeepDoc for detection, layout recognition, and table structure recognition.
- Replace or wrap the text recognition step with VietOCR ONNX for Vietnamese text when available.
- Return bounding boxes, layout blocks, table output, and debug images, not only plain text.
- Avoid making OpenCV a core backend requirement. Java preprocessing should use `BufferedImage`, `ImageIO`, and a lightweight library such as Thumbnailator if needed; the existing OpenCV path should remain optional.

Worker JSON output contract:

```json
{
  "jobId": "doc_20260603_000001",
  "inputFile": "/path/to/original.png",
  "ocrText": "CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM\nHọ và tên: NGUYỄN VĂN A",
  "textBoxes": [
    {
      "text": "Họ và tên",
      "bbox": [120, 210, 260, 238],
      "confidence": 0.95
    },
    {
      "text": "NGUYỄN VĂN A",
      "bbox": [275, 210, 520, 238],
      "confidence": 0.92
    }
  ],
  "layoutBlocks": [
    {
      "type": "text",
      "bbox": [90, 150, 700, 480],
      "confidence": 0.9
    }
  ],
  "tables": [],
  "debugImagePath": "/path/to/worker-output/original.debug.png",
  "errors": []
}
```

## CCCD Extraction Strategy

CCCD extraction is **template/field-based and layout-aware**, not regex-over-full-text. Regex is a
validation and fallback layer only. The document-worker pipeline resolves each field in this order:

1. QR-first extraction (primary)

   ZXing runs before OCR. When QR is readable, its parsed CCCD fields are the trusted primary source.
   A field crop is still OCR'd for comparison; agreement yields `source=QR_AND_OCR`, a conflict sets
   `needsReview=true`. (QR is an extraction source only — no signing happens here.)

2. Template field cropping + per-field OCR (primary for non-QR fields)

   `DocumentTemplateRegistry` defines each field as a **relative bounding box** for CCCD front/back
   (`idNumber`, `fullName`, `dateOfBirth`, `gender`, `nationality`, `placeOfOrigin`,
   `placeOfResidence`, `issueDate`/`expiryDate`, plus a QR region). `FieldRegionLocator` maps each box
   against a reference frame (the union of OCR text boxes) and **refines it using the nearby printed
   label box** when available, so it is robust to layout/label shift. `FieldCropService` crops the
   region and saves a PNG; `FieldOcrRecognizer` runs OCR on the crop with field-specific configuration
   (`FieldOcrProfile`): digits-only for `idNumber`, digits + `/ - .` for dates, Vietnamese text for
   names, Vietnamese text + punctuation for addresses. The raw per-field OCR is stored in
   `field_ocr_text`, separate from the full OCR text. `source=FIELD_OCR`.

3. MRZ (back side)

   For CCCD back, identity fields come from the machine-readable zone via `MrzExtractionService`
   (structural, positional parsing). `source=MRZ`.

4. Regex validation and fallback (not primary)

   `FieldValidator` is the only regex in this path. It validates/normalizes: CCCD number as 9 or 12
   digits, dates to ISO, gender to `Nam`/`Nữ`, nationality to `Việt Nam`/`VNM`, and cleans noise. A
   field is mapped by full-text regex (`CccdFieldExtractor`) **only** when its crop is missing or fails
   validation; such values are tagged `source=FULL_TEXT_REGEX_FALLBACK`.

5. Human review and training-data export

   Each field persists its crop image path, raw field OCR, normalized value, source, confidence, and
   review flag. `TrainingSampleExportService` joins saved crops with the latest human corrections
   (falling back to the normalized value) to produce training samples of `{crop image, corrected
   value, document type, field name, OCR engine/model version}`.

6. Template filling

   Use final reviewed data to fill text fields, portrait image, QR/signature image, and extracted document metadata.

Final CCCD extraction output shape:

```json
{
  "documentType": "CCCD",
  "needsReview": false,
  "fields": {
    "idNumber": {
      "value": "012345678901",
      "source": "MERGED",
      "confidence": 0.98
    },
    "fullName": {
      "value": "NGUYỄN VĂN A",
      "source": "OCR",
      "confidence": 0.92
    },
    "dateOfBirth": {
      "value": "01/01/1990",
      "source": "MERGED",
      "confidence": 0.95
    },
    "gender": {
      "value": "Nam",
      "source": "QR",
      "confidence": 0.9
    },
    "address": {
      "value": "Hà Nội",
      "source": "OCR",
      "confidence": 0.85
    }
  },
  "qr": {
    "read": true,
    "raw": "012345678901|...",
    "parsed": {}
  },
  "ocr": {
    "engine": "DeepDoc + VietOCR ONNX",
    "text": "Căn cước công dân...",
    "textBoxesPath": "/path/to/worker-output/text-boxes.json"
  }
}
```

## Model Layout

Current Java OCR model layout:

```text
models/
  paddle/
    det.onnx
    rec.onnx
    cls.onnx
    ppocr_keys_vietnamese.txt
  tesseract/
    tessdata/
      vie.traineddata
      eng.traineddata
```

Planned local worker model layout:

```text
models/
  deepdoc/
    det.onnx
    rec.onnx
    ocr.res
    layout.onnx
    layout.paper.onnx
    layout.manual.onnx
    layout.laws.onnx
    tsr.onnx
  vietocr/
    recognizer.onnx
    vocab.txt
    config.yml
```

## Local Setup

Start PostgreSQL:

```bash
docker compose up -d postgres
```

Run tests:

```bash
mvn test
```

Run the service:

```bash
mvn spring-boot:run
```

Default database settings:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/ocr
    username: ocr
    password: ocr
```

Important defaults in `src/main/resources/application.yml`:

```yaml
ocr:
  storage-dir: ./data/ocr/uploads
  max-file-size-mb: 20
  worker:
    enabled: true
    core-pool-size: 4
    max-pool-size: 8
    queue-capacity: 100
    scan-interval-ms: 3000
    job-timeout-seconds: 90
    batch-size: 8
  pdf:
    dpi: 300
    first-page-only: true
```

CPU tuning:

- Keep ONNX sessions loaded once; do not load models per request.
- Start worker concurrency near the number of physical CPU cores.
- Reduce concurrency if ONNX inference saturates CPU or memory bandwidth.
- Keep queue capacity large enough for bursts, while relying on database status for durability.

## Current Pipelines

The current Java OCR path still works as v1:

1. Validate file type and size.
2. Convert PDF first page to image when needed.
3. Analyze blur, brightness, skew placeholder, and quality warnings.
4. Generate preprocessing variants.
5. Read QR/barcode with ZXing before OCR.
6. Run PaddleOCR ONNX Runtime Java CPU when configured.
7. Run Tess4J fallback only when primary OCR is weak or empty.
8. Classify document type.
9. Extract fields for CCCD/Citizen ID, passport, or land certificate.
10. Compare QR/OCR fields, attach warnings, and save result JSON.

The new document-processing path works as Step 2:

1. Create `PENDING` document job and original file row.
2. Claim safely into `PROCESSING`.
3. Preprocess to a clean OCR input artifact.
4. Extract QR separately.
5. Run current Java OCR router through `DocumentOcrInferenceService`.
6. Parse MRZ separately.
7. Extract/merge fields and persist them.
8. Mark `COMPLETED`, `NEEDS_REVIEW`, or `FAILED`.

## Current Limitations

- The actual DeepDoc + VietOCR ONNX Python worker is not implemented yet; Step 2 uses a clean adapter around the existing Java OCR router.
- Layout blocks and table structure fields are stored as JSON placeholders until DeepDoc integration lands.
- PDF processing still defaults to first page.
- Review/correction and template fill APIs are not implemented yet.
- Confidence in `document_extracted_fields` is rule confidence from the extractor, not model confidence.
- CCCD field templates are built-in code defaults with approximate relative coordinates; the label-anchored locator compensates, but coordinates should be tuned against real samples, and the `document_templates` tables are not yet used to override them.
- Field-crop OCR prefers Tesseract (single-line + per-field whitelist) and falls back to the shared OCR router; per-field crops are not yet generated by the planned DeepDoc/VietOCR worker.
- OpenCV remains present and optional; removing it is deferred.

## Step 3

- Implement the local Python DeepDoc + VietOCR ONNX worker behind the persisted command contract.
- Ingest real layout blocks, table structure recognition, and debug images.
- Add review/correction APIs and final-result projection.
- Add template registration and PDF/image fill output.
- Add all-page PDF aggregation.
- Add CPU model profiles for DeepDoc and VietOCR ONNX.

## Future Improvements

- Add review/correction APIs and final-result projection.
- Add template registration and PDF/image fill output.
- Add all-page PDF aggregation.
- Add CPU model profiles for DeepDoc and VietOCR ONNX.
- Make OpenCV optional rather than a core dependency.
