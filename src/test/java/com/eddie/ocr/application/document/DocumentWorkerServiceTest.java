package com.eddie.ocr.application.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.eddie.ocr.application.DocumentJobService;
import com.eddie.ocr.domain.DocumentFileRole;
import com.eddie.ocr.domain.DocumentJobStatus;
import com.eddie.ocr.domain.OcrEngineType;
import com.eddie.ocr.infrastructure.engine.OcrEngineResult;
import com.eddie.ocr.infrastructure.engine.OcrEngineRouter;
import com.eddie.ocr.infrastructure.engine.OcrTextBox;
import com.eddie.ocr.infrastructure.persistence.DocumentExtractedFieldRepository;
import com.eddie.ocr.infrastructure.persistence.DocumentFileEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentFileRepository;
import com.eddie.ocr.infrastructure.persistence.DocumentOcrResultRepository;
import com.eddie.ocr.infrastructure.persistence.DocumentProcessingJobEntity;
import com.eddie.ocr.infrastructure.persistence.DocumentProcessingJobRepository;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = {
        "debug=false",
        "logging.level.root=WARN",
        "logging.level.org.springframework=WARN",
        "logging.level.org.hibernate.SQL=WARN",
        "ocr.document-worker.enabled=true",
        "ocr.document-worker.scan-interval-ms=60000",
        "ocr.worker.enabled=false"
})
@ActiveProfiles("test")
class DocumentWorkerServiceTest {

    @Autowired
    private DocumentJobService jobService;

    @Autowired
    private DocumentWorkerService workerService;

    @Autowired
    private DocumentProcessingJobRepository jobRepository;

    @Autowired
    private DocumentFileRepository fileRepository;

    @Autowired
    private DocumentOcrResultRepository ocrResultRepository;

    @Autowired
    private DocumentExtractedFieldRepository fieldRepository;

    @MockBean
    private OcrEngineRouter ocrEngineRouter;

    @TempDir
    Path tempDir;

    @BeforeEach
    void cleanDatabase() {
        fieldRepository.deleteAll();
        ocrResultRepository.deleteAll();
        fileRepository.deleteAll();
        jobRepository.deleteAll();
    }

    @Test
    void pendingJobIsPickedAndLockedByWorker() throws Exception {
        String jobId = createUploadJob("CCCD");

        List<String> claimed = workerService.claimPendingJobs(1);

        assertThat(claimed).containsExactly(jobId);
        DocumentProcessingJobEntity job = jobRepository.findByJobId(jobId).orElseThrow();
        assertThat(job.getStatus()).isEqualTo(DocumentJobStatus.PROCESSING);
        assertThat(job.getLockOwner()).isNotBlank();
        assertThat(job.getStartedAt()).isNotNull();
    }

    @Test
    void successfulProcessingCompletesJobAndPersistsFields() throws Exception {
        String jobId = createUploadJob("CCCD");
        mockOcrText("""
                CĂN CƯỚC CÔNG DÂN
                Số / No.: 012345678901
                Họ và tên / Full name: NGUYEN VAN A
                Ngày sinh / Date of birth: 01/01/1990
                Giới tính / Sex: Nam
                Quốc tịch / Nationality: Việt Nam
                Quê quán / Place of origin: Hà Nội
                Nơi thường trú / Place of residence: Hà Nội
                """);

        String claimed = workerService.claimPendingJobs(1).getFirst();
        workerService.processJob(claimed);

        DocumentProcessingJobEntity job = jobRepository.findByJobId(jobId).orElseThrow();
        assertThat(job.getStatus()).isEqualTo(DocumentJobStatus.COMPLETED);
        assertThat(job.isNeedsReview()).isFalse();
        assertThat(ocrResultRepository.findByJobIdOrderByCreatedAtAsc(jobId)).hasSize(1);
        assertThat(fieldRepository.findByJobIdOrderByFieldNameAsc(jobId))
                .extracting("fieldName")
                .contains("idNumber", "fullName", "dateOfBirth", "placeOfResidence");
        assertThat(fileRepository.findByJobIdOrderByCreatedAtAsc(jobId))
                .extracting("role")
                .contains(DocumentFileRole.ORIGINAL, DocumentFileRole.OCR_INPUT);
    }

    @Test
    void technicalFailureMarksJobFailed() throws Exception {
        Path unsupported = tempDir.resolve("bad.txt");
        Files.writeString(unsupported, "not an image");
        String jobId = "doc_test_failure";
        DocumentProcessingJobEntity job = new DocumentProcessingJobEntity();
        job.setJobId(jobId);
        job.setStatus(DocumentJobStatus.PENDING);
        job.setCurrentStep("PENDING");
        job.setProgress(0);
        job.setDocumentTypeHint("CCCD");
        job.setOutputDirectory(tempDir.resolve("worker-output").toString());
        jobRepository.save(job);

        DocumentFileEntity original = new DocumentFileEntity();
        original.setFileId("file_test_failure");
        original.setJobId(jobId);
        original.setRole(DocumentFileRole.ORIGINAL);
        original.setOriginalFileName("bad.txt");
        original.setStoredFilePath(unsupported.toString());
        original.setContentType("text/plain");
        original.setExtension("txt");
        original.setFileSize(Files.size(unsupported));
        fileRepository.save(original);

        String claimed = workerService.claimPendingJobs(1).getFirst();
        workerService.processJob(claimed);

        DocumentProcessingJobEntity failed = jobRepository.findByJobId(jobId).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(DocumentJobStatus.FAILED);
        assertThat(failed.getErrorCode()).isEqualTo("UNSUPPORTED_FILE_TYPE");
        assertThat(failed.getRetryCount()).isEqualTo(1);
    }

    private String createUploadJob(String documentType) throws Exception {
        return jobService.createJob(pngFile(), documentType, "test").jobId();
    }

    private void mockOcrText(String text) {
        OcrEngineResult primary = new OcrEngineResult(
                OcrEngineType.TESSERACT,
                text,
                0.91,
                List.of(new OcrTextBox("Số", 0.9, 10, 20, 40, 12)),
                List.of()
        );
        when(ocrEngineRouter.recognize(any(), any()))
                .thenReturn(new OcrEngineRouter.RoutedOcrResult(primary, null, primary, List.of()));
    }

    private MockMultipartFile pngFile() throws Exception {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return new MockMultipartFile("file", "sample.png", MediaType.IMAGE_PNG_VALUE, out.toByteArray());
    }
}
