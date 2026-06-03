package com.eddie.ocr.application.document;

import com.eddie.ocr.application.document.field.FieldExtraction;
import com.eddie.ocr.domain.DocumentFileRole;
import com.eddie.ocr.domain.DocumentJobStatus;
import com.eddie.ocr.domain.OcrException;
import com.eddie.ocr.infrastructure.config.OcrProperties;
import com.eddie.ocr.infrastructure.persistence.DocumentExtractedFieldEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentExtractedFieldRepository;
import com.eddie.ocr.infrastructure.persistence.DocumentFileEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentFileRepository;
import com.eddie.ocr.infrastructure.persistence.DocumentOcrResultEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentOcrResultRepository;
import com.eddie.ocr.infrastructure.persistence.DocumentProcessingJobEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentProcessingJobRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.InetAddress;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@ConditionalOnProperty(prefix = "ocr.document-worker", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DocumentWorkerService {

    private final DocumentProcessingJobRepository jobRepository;
    private final DocumentFileRepository fileRepository;
    private final DocumentOcrResultRepository ocrResultRepository;
    private final DocumentExtractedFieldRepository fieldRepository;
    private final DocumentProcessingPipelineService pipelineService;
    private final OcrProperties properties;
    private final ThreadPoolTaskExecutor executor;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final String workerId;

    public DocumentWorkerService(
            DocumentProcessingJobRepository jobRepository,
            DocumentFileRepository fileRepository,
            DocumentOcrResultRepository ocrResultRepository,
            DocumentExtractedFieldRepository fieldRepository,
            DocumentProcessingPipelineService pipelineService,
            OcrProperties properties,
            @Qualifier("ocrTaskExecutor") ThreadPoolTaskExecutor executor,
            PlatformTransactionManager transactionManager,
            ObjectMapper objectMapper
    ) {
        this.jobRepository = jobRepository;
        this.fileRepository = fileRepository;
        this.ocrResultRepository = ocrResultRepository;
        this.fieldRepository = fieldRepository;
        this.pipelineService = pipelineService;
        this.properties = properties;
        this.executor = executor;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.objectMapper = objectMapper;
        this.workerId = resolveWorkerId();
    }

    @Scheduled(fixedDelayString = "${ocr.document-worker.scan-interval-ms:${ocr.worker.scan-interval-ms:3000}}")
    public void scanPendingJobs() {
        int availableThreads = Math.max(0, properties.getWorker().getMaxPoolSize() - executor.getActiveCount());
        if (availableThreads == 0) {
            return;
        }
        int limit = Math.min(properties.getWorker().getBatchSize(), availableThreads);
        List<String> jobIds = claimPendingJobs(limit);
        for (String jobId : jobIds) {
            CompletableFuture.runAsync(() -> processJob(jobId), executor)
                    .orTimeout(properties.getWorker().getJobTimeoutSeconds(), TimeUnit.SECONDS)
                    .exceptionally(ex -> {
                        failJob(jobId, "WORKER_TIMEOUT", "Document job timed out or failed: " + ex.getMessage());
                        return null;
                    });
        }
    }

    public List<String> claimPendingJobs(int limit) {
        return transactionTemplate.execute(status -> {
            List<DocumentProcessingJobEntity> jobs = jobRepository.findPendingForUpdate(limit);
            OffsetDateTime now = OffsetDateTime.now();
            for (DocumentProcessingJobEntity job : jobs) {
                job.setStatus(DocumentJobStatus.PROCESSING);
                job.setProgress(1);
                job.setCurrentStep("CLAIMED");
                job.setStartedAt(now);
                job.setLockedAt(now);
                job.setLockOwner(workerId);
                job.setErrorCode(null);
                job.setErrorMessage(null);
            }
            jobRepository.saveAll(jobs);
            return jobs.stream().map(DocumentProcessingJobEntity::getJobId).toList();
        });
    }

    public void processJob(String jobId) {
        try {
            JobContext context = loadContext(jobId);
            if (context == null || context.job().getStatus() != DocumentJobStatus.PROCESSING) {
                return;
            }
            DocumentWorkerCommand command = resolveCommand(context.job(), context.originalFile());
            DocumentProcessingOutcome outcome = pipelineService.process(
                    command,
                    (progress, step) -> updateProgress(jobId, progress, step)
            );
            completeJob(jobId, outcome);
        } catch (Exception ex) {
            failJob(jobId, errorCode(ex), errorMessage(ex));
        }
    }

    private JobContext loadContext(String jobId) {
        return transactionTemplate.execute(status -> {
            DocumentProcessingJobEntity job = jobRepository.findByJobId(jobId)
                    .orElseThrow(() -> new IllegalStateException("Document job not found: " + jobId));
            DocumentFileEntity originalFile = fileRepository
                    .findFirstByJobIdAndRoleOrderByCreatedAtAsc(jobId, DocumentFileRole.ORIGINAL)
                    .orElseThrow(() -> new IllegalStateException("Document job has no original file: " + jobId));
            return new JobContext(job, originalFile);
        });
    }

    private DocumentWorkerCommand resolveCommand(DocumentProcessingJobEntity job, DocumentFileEntity originalFile) {
        Path input = Path.of(originalFile.getStoredFilePath());
        Path output = job.getOutputDirectory() == null || job.getOutputDirectory().isBlank()
                ? input.getParent().resolve("worker-output")
                : Path.of(job.getOutputDirectory());
        return DocumentWorkerCommand.from(
                job.getWorkerCommand(),
                input,
                output,
                job.getDocumentTypeHint(),
                objectMapper
        );
    }

    private void updateProgress(String jobId, int progress, String step) {
        transactionTemplate.executeWithoutResult(status -> jobRepository.findByJobId(jobId).ifPresent(job -> {
            if (job.getStatus() == DocumentJobStatus.PROCESSING) {
                job.setProgress(progress);
                job.setCurrentStep(step);
                jobRepository.save(job);
            }
        }));
    }

    private void completeJob(String jobId, DocumentProcessingOutcome outcome) {
        transactionTemplate.executeWithoutResult(status -> jobRepository.findByJobId(jobId).ifPresent(job -> {
            if (job.getStatus() != DocumentJobStatus.PROCESSING) {
                return;
            }
            for (PreprocessingArtifact artifact : outcome.artifacts()) {
                fileRepository.save(toFileEntity(jobId, artifact));
            }
            ocrResultRepository.save(toOcrResultEntity(jobId, outcome));
            fieldRepository.deleteByJobId(jobId);
            String engineVersion = engineVersion(outcome);
            String documentType = outcome.documentType().name();
            outcome.fields().forEach((name, field) -> {
                fieldRepository.save(toExtractedFieldEntity(
                        jobId, name, field, documentType, engineVersion, outcome.reviewReasons()));
                if (field.cropImagePath() != null && !field.cropImagePath().isBlank()) {
                    fileRepository.save(toCropFileEntity(jobId, name, field.cropImagePath()));
                }
            });

            job.setDetectedDocumentType(outcome.documentType().name());
            job.setNeedsReview(outcome.needsReview());
            job.setProgress(100);
            job.setCurrentStep(outcome.needsReview() ? "NEEDS_REVIEW" : "COMPLETED");
            job.setStatus(outcome.finalStatus());
            job.setCompletedAt(OffsetDateTime.now());
            job.setLockOwner(null);
            job.setLockedAt(null);
            jobRepository.save(job);
        }));
    }

    private DocumentFileEntity toFileEntity(String jobId, PreprocessingArtifact artifact) {
        DocumentFileEntity entity = new DocumentFileEntity();
        entity.setFileId("file_" + UUID.randomUUID().toString().replace("-", ""));
        entity.setJobId(jobId);
        entity.setRole(artifact.role());
        entity.setOriginalFileName(artifact.path().getFileName().toString());
        entity.setStoredFilePath(artifact.path().toString());
        entity.setContentType(artifact.contentType());
        entity.setExtension(artifact.extension());
        entity.setFileSize(artifact.fileSize());
        entity.setPageIndex(artifact.pageIndex());
        entity.setPageCount(artifact.pageCount());
        return entity;
    }

    private DocumentOcrResultEntity toOcrResultEntity(String jobId, DocumentProcessingOutcome outcome) {
        DocumentOcrResultEntity entity = new DocumentOcrResultEntity();
        entity.setJobId(jobId);
        entity.setEngine(outcome.ocr().engineName());
        entity.setWorkerVersion(outcome.ocr().modelVersion());
        entity.setQrFound(outcome.qr().found());
        entity.setQrRaw(outcome.qr().raw());
        entity.setQrParsedJson(write(outcome.qr().parsed()));
        entity.setMrzRaw(outcome.mrz().raw());
        entity.setMrzParsedJson(write(outcome.mrz().parsed()));
        entity.setOcrText(outcome.ocr().fullText());
        entity.setTextBoxesJson(write(outcome.ocr().textBlocks()));
        entity.setLayoutBlocksJson("[]");
        entity.setTablesJson("[]");
        entity.setRawOutputJson(write(rawOutput(outcome)));
        entity.setConfidence(outcome.ocr().confidence());
        entity.setErrorsJson(write(outcome.reviewReasons()));
        entity.setProcessingTimeMs(outcome.processingTimeMs());
        return entity;
    }

    private Map<String, Object> rawOutput(DocumentProcessingOutcome outcome) {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("engine", outcome.ocr().engineName());
        raw.put("runtime", outcome.ocr().runtime());
        raw.put("warnings", outcome.ocr().warnings());
        raw.put("qr", Map.of(
                "read", outcome.qr().found(),
                "raw", outcome.qr().raw() == null ? "" : outcome.qr().raw(),
                "parsed", outcome.qr().parsed()
        ));
        raw.put("mrz", Map.of(
                "read", outcome.mrz().found(),
                "raw", outcome.mrz().raw() == null ? "" : outcome.mrz().raw(),
                "parsed", outcome.mrz().parsed()
        ));
        raw.put("reviewReasons", outcome.reviewReasons());
        return raw;
    }

    private DocumentExtractedFieldEntity toExtractedFieldEntity(
            String jobId,
            String name,
            FieldExtraction field,
            String documentType,
            String engineVersion,
            List<String> reviewReasons
    ) {
        DocumentExtractedFieldEntity entity = new DocumentExtractedFieldEntity();
        entity.setJobId(jobId);
        entity.setFieldName(name);
        entity.setExtractedValue(field.fieldOcrRaw() != null ? field.fieldOcrRaw() : field.normalizedValue());
        entity.setNormalizedValue(field.normalizedValue());
        entity.setFieldOcrText(field.fieldOcrRaw());
        entity.setCropImagePath(field.cropImagePath());
        entity.setDocumentType(documentType);
        entity.setOcrEngineVersion(engineVersion);
        entity.setSource(field.source().name());
        entity.setConfidence(field.confidence());
        boolean lowConfidence = field.confidence() < 0.75;
        boolean requiredMissing = reviewReasons.stream().anyMatch(reason -> reason.equals("MISSING_" + name));
        boolean needsReview = field.needsReview() || lowConfidence || requiredMissing;
        entity.setNeedsReview(needsReview);
        entity.setValidationStatus(needsReview ? "REVIEW" : "ACCEPTED");
        entity.setValidationMessage(lowConfidence ? "Field confidence is below threshold" : null);
        if (field.bbox() != null) {
            entity.setBboxJson(write(field.bbox()));
        }
        return entity;
    }

    private DocumentFileEntity toCropFileEntity(String jobId, String fieldName, String cropPath) {
        DocumentFileEntity entity = new DocumentFileEntity();
        entity.setFileId("file_" + UUID.randomUUID().toString().replace("-", ""));
        entity.setJobId(jobId);
        entity.setRole(DocumentFileRole.CROP);
        entity.setOriginalFileName(fieldName + ".png");
        entity.setStoredFilePath(cropPath);
        entity.setContentType("image/png");
        entity.setExtension("png");
        entity.setFileSize(cropFileSize(cropPath));
        return entity;
    }

    private long cropFileSize(String cropPath) {
        try {
            return java.nio.file.Files.size(Path.of(cropPath));
        } catch (Exception ex) {
            return 0L;
        }
    }

    private String engineVersion(DocumentProcessingOutcome outcome) {
        String engine = outcome.ocr().engineName();
        String model = outcome.ocr().modelVersion();
        if (engine == null) {
            return model;
        }
        return model == null ? engine : engine + "/" + model;
    }

    private void failJob(String jobId, String code, String message) {
        transactionTemplate.executeWithoutResult(status -> jobRepository.findByJobId(jobId).ifPresent(job -> {
            if (job.getStatus() == DocumentJobStatus.COMPLETED || job.getStatus() == DocumentJobStatus.NEEDS_REVIEW) {
                return;
            }
            job.setStatus(DocumentJobStatus.FAILED);
            job.setCurrentStep("FAILED");
            job.setProgress(Math.max(job.getProgress(), 1));
            job.setErrorCode(code);
            job.setErrorMessage(message == null ? "Document processing failed" : message);
            job.setRetryCount(job.getRetryCount() + 1);
            job.setCompletedAt(OffsetDateTime.now());
            job.setLockOwner(null);
            job.setLockedAt(null);
            jobRepository.save(job);
        }));
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize document worker JSON", ex);
        }
    }

    private String errorCode(Exception ex) {
        if (ex instanceof OcrException ocrException) {
            return ocrException.getCode().name();
        }
        return "DOCUMENT_PROCESSING_FAILED";
    }

    private String errorMessage(Exception ex) {
        return ex.getMessage() == null ? "Document processing failed" : ex.getMessage();
    }

    private String resolveWorkerId() {
        try {
            return InetAddress.getLocalHost().getHostName() + "-" + System.getProperty("PID", "local");
        } catch (Exception ex) {
            return "local-document-worker";
        }
    }

    private record JobContext(DocumentProcessingJobEntity job, DocumentFileEntity originalFile) {
    }
}
