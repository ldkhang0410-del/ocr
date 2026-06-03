package com.eddie.ocr.application;

import com.eddie.ocr.domain.OcrJobResult;
import com.eddie.ocr.domain.OcrJobStatus;
import com.eddie.ocr.infrastructure.config.OcrProperties;
import com.eddie.ocr.infrastructure.persistence.OcrJobEntity;
import com.eddie.ocr.infrastructure.persistence.OcrJobRepository;
import com.eddie.ocr.infrastructure.persistence.OcrJobResultRepository;
import java.net.InetAddress;
import java.time.OffsetDateTime;
import java.util.List;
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
@ConditionalOnProperty(prefix = "ocr.worker", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OcrWorkerService {

    private final OcrJobRepository jobRepository;
    private final OcrJobResultRepository resultRepository;
    private final OcrPipelineService pipelineService;
    private final OcrResultMapper resultMapper;
    private final OcrProperties properties;
    private final ThreadPoolTaskExecutor executor;
    private final TransactionTemplate transactionTemplate;
    private final String workerId;

    public OcrWorkerService(
            OcrJobRepository jobRepository,
            OcrJobResultRepository resultRepository,
            OcrPipelineService pipelineService,
            OcrResultMapper resultMapper,
            OcrProperties properties,
            @Qualifier("ocrTaskExecutor") ThreadPoolTaskExecutor executor,
            PlatformTransactionManager transactionManager
    ) {
        this.jobRepository = jobRepository;
        this.resultRepository = resultRepository;
        this.pipelineService = pipelineService;
        this.resultMapper = resultMapper;
        this.properties = properties;
        this.executor = executor;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.workerId = resolveWorkerId();
    }

    @Scheduled(fixedDelayString = "${ocr.worker.scan-interval-ms:3000}")
    public void scanQueuedJobs() {
        int availableThreads = Math.max(0, properties.getWorker().getMaxPoolSize() - executor.getActiveCount());
        if (availableThreads == 0) {
            return;
        }
        int limit = Math.min(properties.getWorker().getBatchSize(), availableThreads);
        List<String> jobIds = claimQueuedJobs(limit);
        for (String jobId : jobIds) {
            CompletableFuture.runAsync(() -> processJob(jobId), executor)
                    .orTimeout(properties.getWorker().getJobTimeoutSeconds(), TimeUnit.SECONDS)
                    .exceptionally(ex -> {
                        failJob(jobId, "OCR job timed out or failed: " + ex.getMessage());
                        return null;
                    });
        }
    }

    public List<String> claimQueuedJobs(int limit) {
        return transactionTemplate.execute(status -> {
            List<OcrJobEntity> jobs = jobRepository.findQueuedForUpdate(limit);
            OffsetDateTime now = OffsetDateTime.now();
            for (OcrJobEntity job : jobs) {
                job.setStatus(OcrJobStatus.PROCESSING);
                job.setProgress(1);
                job.setCurrentStep("CLAIMED");
                job.setStartedAt(now);
                job.setLockedAt(now);
                job.setLockOwner(workerId);
            }
            jobRepository.saveAll(jobs);
            return jobs.stream().map(OcrJobEntity::getJobId).toList();
        });
    }

    public void processJob(String jobId) {
        try {
            OcrJobEntity job = transactionTemplate.execute(status -> jobRepository.findByJobId(jobId)
                    .orElseThrow(() -> new IllegalStateException("OCR job not found: " + jobId)));
            if (job == null || job.getStatus() != OcrJobStatus.PROCESSING) {
                return;
            }
            OcrJobResult result = pipelineService.process(job, (progress, step) -> updateProgress(jobId, progress, step));
            completeJob(jobId, result);
        } catch (Exception ex) {
            failJob(jobId, ex.getMessage());
        }
    }

    private void updateProgress(String jobId, int progress, String step) {
        transactionTemplate.executeWithoutResult(status -> jobRepository.findByJobId(jobId).ifPresent(job -> {
            if (job.getStatus() == OcrJobStatus.PROCESSING) {
                job.setProgress(progress);
                job.setCurrentStep(step);
                jobRepository.save(job);
            }
        }));
    }

    private void completeJob(String jobId, OcrJobResult result) {
        transactionTemplate.executeWithoutResult(status -> jobRepository.findByJobId(jobId).ifPresent(job -> {
            if (job.getStatus() != OcrJobStatus.PROCESSING) {
                return;
            }
            resultRepository.save(resultMapper.toEntity(result));
            job.setDetectedDocumentType(result.documentType());
            job.setProgress(100);
            job.setCurrentStep("DONE");
            job.setStatus(OcrJobStatus.DONE);
            job.setCompletedAt(OffsetDateTime.now());
            jobRepository.save(job);
        }));
    }

    private void failJob(String jobId, String message) {
        transactionTemplate.executeWithoutResult(status -> jobRepository.findByJobId(jobId).ifPresent(job -> {
            if (job.getStatus() == OcrJobStatus.DONE) {
                return;
            }
            job.setStatus(OcrJobStatus.FAILED);
            job.setCurrentStep("FAILED");
            job.setErrorMessage(message == null ? "OCR processing failed" : message);
            job.setCompletedAt(OffsetDateTime.now());
            job.setRetryCount(job.getRetryCount() + 1);
            jobRepository.save(job);
        }));
    }

    private String resolveWorkerId() {
        try {
            return InetAddress.getLocalHost().getHostName() + "-" + System.getProperty("PID", "local");
        } catch (Exception ex) {
            return "local-worker";
        }
    }
}
