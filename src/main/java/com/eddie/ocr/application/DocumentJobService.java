package com.eddie.ocr.application;

import com.eddie.ocr.api.dto.CreateDocumentJobResponse;
import com.eddie.ocr.api.dto.DocumentExtractedFieldResponse;
import com.eddie.ocr.api.dto.DocumentFileResponse;
import com.eddie.ocr.api.dto.DocumentJobStatusResponse;
import com.eddie.ocr.api.dto.DocumentOcrSummaryResponse;
import com.eddie.ocr.domain.DocumentFileRole;
import com.eddie.ocr.domain.DocumentJobStatus;
import com.eddie.ocr.domain.OcrErrorCode;
import com.eddie.ocr.domain.OcrException;
import com.eddie.ocr.infrastructure.persistence.DocumentExtractedFieldEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentExtractedFieldRepository;
import com.eddie.ocr.infrastructure.persistence.DocumentFileEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentFileRepository;
import com.eddie.ocr.infrastructure.persistence.DocumentOcrResultEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentOcrResultRepository;
import com.eddie.ocr.infrastructure.persistence.DocumentProcessingJobEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentProcessingJobRepository;
import com.eddie.ocr.infrastructure.storage.OcrFileStorageService;
import com.eddie.ocr.infrastructure.storage.OcrFileStorageService.StoredOcrFile;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DocumentJobService {

    private final DocumentProcessingJobRepository jobRepository;
    private final DocumentFileRepository fileRepository;
    private final DocumentOcrResultRepository ocrResultRepository;
    private final DocumentExtractedFieldRepository fieldRepository;
    private final OcrFileStorageService storageService;
    private final ObjectMapper objectMapper;

    private static final TypeReference<List<Integer>> INTEGER_LIST = new TypeReference<>() {
    };
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };
    private static final TypeReference<Map<String, String>> STRING_MAP = new TypeReference<>() {
    };
    private static final TypeReference<List<Map<String, Object>>> OBJECT_LIST = new TypeReference<>() {
    };

    public DocumentJobService(
            DocumentProcessingJobRepository jobRepository,
            DocumentFileRepository fileRepository,
            DocumentOcrResultRepository ocrResultRepository,
            DocumentExtractedFieldRepository fieldRepository,
            OcrFileStorageService storageService,
            ObjectMapper objectMapper
    ) {
        this.jobRepository = jobRepository;
        this.fileRepository = fileRepository;
        this.ocrResultRepository = ocrResultRepository;
        this.fieldRepository = fieldRepository;
        this.storageService = storageService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CreateDocumentJobResponse createJob(MultipartFile file, String documentTypeHint, String createdBy) {
        String jobId = nextJobId();
        StoredOcrFile storedFile = storageService.store(jobId, file);

        DocumentProcessingJobEntity job = new DocumentProcessingJobEntity();
        job.setJobId(jobId);
        job.setStatus(DocumentJobStatus.PENDING);
        job.setDocumentTypeHint(normalizeDocumentType(documentTypeHint));
        job.setNeedsReview(false);
        job.setProgress(0);
        job.setCurrentStep("PENDING");
        job.setMaxRetries(3);
        job.setCreatedBy(blankToNull(createdBy));
        job.setWorkerName("deepdoc-vietocr-worker");
        job.setWorkerCommand(workerCommandJson(storedFile, job.getDocumentTypeHint()));
        job.setOutputDirectory(storedFile.storedPath().getParent().resolve("worker-output").toString());
        DocumentProcessingJobEntity savedJob = jobRepository.save(job);

        DocumentFileEntity original = new DocumentFileEntity();
        original.setFileId(nextFileId());
        original.setJobId(jobId);
        original.setRole(DocumentFileRole.ORIGINAL);
        original.setOriginalFileName(storedFile.originalFileName());
        original.setStoredFilePath(storedFile.storedPath().toString());
        original.setContentType(storedFile.contentType());
        original.setExtension(storedFile.extension());
        original.setFileSize(storedFile.fileSize());
        original.setSha256(sha256(storedFile));
        fileRepository.save(original);

        return new CreateDocumentJobResponse(
                savedJob.getJobId(),
                savedJob.getStatus(),
                savedJob.getDocumentTypeHint(),
                savedJob.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public DocumentJobStatusResponse getStatus(String jobId) {
        DocumentProcessingJobEntity job = getJob(jobId);
        List<DocumentFileResponse> files = fileRepository.findByJobIdOrderByCreatedAtAsc(jobId)
                .stream()
                .map(this::toFileResponse)
                .toList();
        DocumentOcrSummaryResponse ocr = ocrResultRepository.findTopByJobIdOrderByCreatedAtDesc(jobId)
                .map(this::toOcrSummary)
                .orElse(null);
        List<DocumentExtractedFieldResponse> fields = fieldRepository.findByJobIdOrderByFieldNameAsc(jobId)
                .stream()
                .map(this::toFieldResponse)
                .toList();
        return toStatusResponse(job, files, ocr, fields);
    }

    @Transactional(readOnly = true)
    public List<DocumentFileResponse> getFiles(String jobId) {
        getJob(jobId);
        return fileRepository.findByJobIdOrderByCreatedAtAsc(jobId)
                .stream()
                .map(this::toFileResponse)
                .toList();
    }

    private DocumentProcessingJobEntity getJob(String jobId) {
        return jobRepository.findByJobId(jobId)
                .orElseThrow(() -> new OcrException(OcrErrorCode.JOB_NOT_FOUND, "Document job not found: " + jobId));
    }

    private DocumentJobStatusResponse toStatusResponse(
            DocumentProcessingJobEntity job,
            List<DocumentFileResponse> files,
            DocumentOcrSummaryResponse ocr,
            List<DocumentExtractedFieldResponse> fields
    ) {
        return new DocumentJobStatusResponse(
                job.getJobId(),
                job.getStatus(),
                job.getDocumentTypeHint(),
                job.getDetectedDocumentType(),
                job.isNeedsReview(),
                job.getPriority(),
                job.getProgress(),
                job.getCurrentStep(),
                job.getRetryCount(),
                job.getMaxRetries(),
                job.getWorkerName(),
                job.getWorkerCommand(),
                job.getOutputDirectory(),
                job.getCreatedAt(),
                job.getQueuedAt(),
                job.getStartedAt(),
                job.getCompletedAt(),
                job.getErrorCode(),
                job.getErrorMessage(),
                files,
                ocr,
                fields
        );
    }

    private DocumentFileResponse toFileResponse(DocumentFileEntity file) {
        return new DocumentFileResponse(
                file.getFileId(),
                file.getRole(),
                file.getOriginalFileName(),
                file.getStoredFilePath(),
                file.getContentType(),
                file.getExtension(),
                file.getFileSize(),
                file.getSha256(),
                file.getPageIndex(),
                file.getPageCount(),
                file.getCreatedAt()
        );
    }

    private DocumentOcrSummaryResponse toOcrSummary(DocumentOcrResultEntity entity) {
        List<Map<String, Object>> textBoxes = read(entity.getTextBoxesJson(), OBJECT_LIST, List.of());
        List<Map<String, Object>> layoutBlocks = read(entity.getLayoutBlocksJson(), OBJECT_LIST, List.of());
        List<Map<String, Object>> tables = read(entity.getTablesJson(), OBJECT_LIST, List.of());
        return new DocumentOcrSummaryResponse(
                entity.getEngine(),
                entity.getWorkerVersion(),
                preview(entity.getOcrText()),
                entity.getConfidence(),
                entity.isQrFound(),
                entity.getQrRaw(),
                read(entity.getQrParsedJson(), STRING_MAP, Map.of()),
                entity.getMrzRaw(),
                read(entity.getMrzParsedJson(), STRING_MAP, Map.of()),
                textBoxes.size(),
                layoutBlocks.size(),
                tables.size(),
                entity.getDebugImagePath(),
                read(entity.getErrorsJson(), STRING_LIST, List.of()),
                entity.getProcessingTimeMs(),
                entity.getCreatedAt()
        );
    }

    private DocumentExtractedFieldResponse toFieldResponse(DocumentExtractedFieldEntity entity) {
        return new DocumentExtractedFieldResponse(
                entity.getFieldName(),
                entity.getExtractedValue(),
                entity.getNormalizedValue(),
                entity.getSource(),
                entity.getConfidence(),
                read(entity.getBboxJson(), INTEGER_LIST, List.of()),
                entity.isNeedsReview(),
                entity.getValidationStatus(),
                entity.getValidationMessage(),
                entity.getUpdatedAt()
        );
    }

    private String nextJobId() {
        long sequence;
        try {
            sequence = jobRepository.nextJobSequence();
        } catch (RuntimeException ex) {
            sequence = Math.abs(System.nanoTime() % 1_000_000);
        }
        return "doc_%s_%06d".formatted(LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE), sequence);
    }

    private String nextFileId() {
        return "file_" + UUID.randomUUID().toString().replace("-", "");
    }

    private String normalizeDocumentType(String value) {
        String normalized = blankToNull(value);
        if (normalized == null) {
            return null;
        }
        return normalized.trim().replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String workerCommandJson(StoredOcrFile storedFile, String documentTypeHint) {
        Map<String, Object> command = Map.of(
                "command", "python t_ocr.py",
                "inputs", storedFile.storedPath().toString(),
                "outputDir", storedFile.storedPath().getParent().resolve("worker-output").toString(),
                "engine", "DeepDoc + VietOCR ONNX",
                "documentTypeHint", documentTypeHint == null ? "" : documentTypeHint
        );
        try {
            return objectMapper.writeValueAsString(command);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize document worker command", ex);
        }
    }

    private String sha256(StoredOcrFile storedFile) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(storedFile.storedPath());
                 DigestInputStream digestInput = new DigestInputStream(input, digest)) {
                byte[] buffer = new byte[8192];
                while (digestInput.read(buffer) != -1) {
                    // DigestInputStream updates the message digest as bytes are read.
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException ex) {
            return null;
        }
    }

    private String preview(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String singleLine = value.replaceAll("\\s+", " ").trim();
        return singleLine.length() <= 240 ? singleLine : singleLine.substring(0, 240);
    }

    private <T> T read(String value, TypeReference<T> type, T fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return objectMapper.readValue(value, type);
        } catch (JsonProcessingException ex) {
            return fallback;
        }
    }
}
