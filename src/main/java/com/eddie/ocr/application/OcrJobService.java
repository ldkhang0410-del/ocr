package com.eddie.ocr.application;

import com.eddie.ocr.api.dto.CreateOcrJobResponse;
import com.eddie.ocr.api.dto.OcrJobResultResponse;
import com.eddie.ocr.api.dto.OcrJobStatusResponse;
import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.domain.OcrErrorCode;
import com.eddie.ocr.domain.OcrException;
import com.eddie.ocr.domain.OcrJobStatus;
import com.eddie.ocr.infrastructure.persistence.OcrJobEntity;
import com.eddie.ocr.infrastructure.persistence.OcrJobRepository;
import com.eddie.ocr.infrastructure.persistence.OcrJobResultEntity;
import com.eddie.ocr.infrastructure.persistence.OcrJobResultRepository;
import com.eddie.ocr.infrastructure.storage.OcrFileStorageService;
import com.eddie.ocr.infrastructure.storage.OcrFileStorageService.StoredOcrFile;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class OcrJobService {

    private final OcrJobRepository jobRepository;
    private final OcrJobResultRepository resultRepository;
    private final OcrFileStorageService storageService;
    private final OcrResultMapper resultMapper;

    public OcrJobService(
            OcrJobRepository jobRepository,
            OcrJobResultRepository resultRepository,
            OcrFileStorageService storageService,
            OcrResultMapper resultMapper
    ) {
        this.jobRepository = jobRepository;
        this.resultRepository = resultRepository;
        this.storageService = storageService;
        this.resultMapper = resultMapper;
    }

    @Transactional
    public CreateOcrJobResponse createJob(MultipartFile file, String documentTypeHint) {
        String jobId = nextJobId();
        StoredOcrFile storedFile = storageService.store(jobId, file);
        OcrJobEntity entity = new OcrJobEntity();
        entity.setJobId(jobId);
        entity.setOriginalFileName(storedFile.originalFileName());
        entity.setStoredFilePath(storedFile.storedPath().toString());
        entity.setContentType(storedFile.contentType());
        entity.setFileSize(storedFile.fileSize());
        entity.setStatus(OcrJobStatus.QUEUED);
        entity.setProgress(0);
        entity.setCurrentStep("QUEUED");
        entity.setDocumentTypeHint(parseDocumentType(documentTypeHint));
        jobRepository.save(entity);
        return new CreateOcrJobResponse(jobId, OcrJobStatus.QUEUED);
    }

    @Transactional(readOnly = true)
    public OcrJobStatusResponse getStatus(String jobId) {
        OcrJobEntity job = getJob(jobId);
        return new OcrJobStatusResponse(
                job.getJobId(),
                job.getStatus(),
                job.getProgress(),
                job.getCurrentStep(),
                job.getCreatedAt(),
                job.getStartedAt(),
                job.getCompletedAt(),
                job.getErrorMessage()
        );
    }

    @Transactional(readOnly = true)
    public OcrJobResultResponse getResult(String jobId) {
        OcrJobEntity job = getJob(jobId);
        if (job.getStatus() != OcrJobStatus.DONE) {
            throw new OcrException(OcrErrorCode.JOB_NOT_COMPLETED, "OCR job is not completed: " + jobId);
        }
        OcrJobResultEntity result = resultRepository.findByJobId(jobId)
                .orElseThrow(() -> new OcrException(OcrErrorCode.OCR_PROCESSING_FAILED,
                        "OCR job is done but result is missing: " + jobId));
        return resultMapper.toResponse(result);
    }

    private OcrJobEntity getJob(String jobId) {
        return jobRepository.findByJobId(jobId)
                .orElseThrow(() -> new OcrException(OcrErrorCode.JOB_NOT_FOUND, "OCR job not found: " + jobId));
    }

    private OcrDocumentType parseDocumentType(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return OcrDocumentType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return OcrDocumentType.UNKNOWN;
        }
    }

    private String nextJobId() {
        long sequence;
        try {
            sequence = jobRepository.nextJobSequence();
        } catch (RuntimeException ex) {
            sequence = Math.abs(System.nanoTime() % 1_000_000);
        }
        return "ocr_%s_%06d".formatted(LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE), sequence);
    }
}
