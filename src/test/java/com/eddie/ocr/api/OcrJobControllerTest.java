package com.eddie.ocr.api;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.domain.OcrJobStatus;
import com.eddie.ocr.infrastructure.persistence.OcrJobEntity;
import com.eddie.ocr.infrastructure.persistence.OcrJobRepository;
import com.eddie.ocr.infrastructure.persistence.OcrJobResultEntity;
import com.eddie.ocr.infrastructure.persistence.OcrJobResultRepository;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "debug=false",
        "logging.level.root=WARN",
        "logging.level.org.springframework=WARN",
        "logging.level.org.hibernate.SQL=WARN"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OcrJobControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OcrJobRepository jobRepository;

    @Autowired
    private OcrJobResultRepository resultRepository;

    @Test
    void createJobReturnsQueuedStatus() throws Exception {
        mockMvc.perform(multipart("/api/ocr/jobs")
                        .file(pngFile())
                        .param("documentType", "CCCD_FRONT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId", startsWith("ocr_")))
                .andExpect(jsonPath("$.status").value("QUEUED"));
    }

    @Test
    void statusReturnsCreatedJob() throws Exception {
        String jobId = createStoredJob(OcrJobStatus.QUEUED);

        mockMvc.perform(get("/api/ocr/jobs/{jobId}", jobId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value(jobId))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.progress").value(0));
    }

    @Test
    void missingJobReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/ocr/jobs/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("JOB_NOT_FOUND"));
    }

    @Test
    void incompleteResultReturnsConflict() throws Exception {
        String jobId = createStoredJob(OcrJobStatus.PROCESSING);

        mockMvc.perform(get("/api/ocr/jobs/{jobId}/result", jobId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("JOB_NOT_COMPLETED"));
    }

    @Test
    void completedResultUsesStableJsonShape() throws Exception {
        String jobId = createStoredJob(OcrJobStatus.DONE);
        OcrJobResultEntity result = new OcrJobResultEntity();
        result.setJobId(jobId);
        result.setDocumentType(OcrDocumentType.CCCD_FRONT);
        result.setEnginePrimary("PADDLE_ONNX");
        result.setEngineFallback("TESSERACT");
        result.setRuntime("ONNX_RUNTIME_JAVA_CPU");
        result.setQrFound(true);
        result.setQrRaw("123|old|NGUYEN VAN A|01011990|Nam|Ha Noi");
        result.setQrParsedJson("{\"idNumber\":\"123\"}");
        result.setFullText("Căn cước công dân");
        result.setConfidence(0.91);
        result.setFieldsJson("{\"idNumber\":{\"value\":\"123\",\"confidence\":0.98,\"source\":\"QR_AND_OCR\",\"rawValue\":\"123\"}}");
        result.setQualityJson("{\"blurScore\":0.12,\"brightness\":0.78,\"skewAngle\":-1.4,\"acceptable\":true}");
        result.setWarningsJson("[\"ADDRESS_LOW_CONFIDENCE\"]");
        result.setProcessingTimeMs(1840);
        resultRepository.save(result);

        mockMvc.perform(get("/api/ocr/jobs/{jobId}/result", jobId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentType").value("CCCD_FRONT"))
                .andExpect(jsonPath("$.engine.primary").value("PADDLE_ONNX"))
                .andExpect(jsonPath("$.quality.acceptable").value(true))
                .andExpect(jsonPath("$.qr.found").value(true))
                .andExpect(jsonPath("$.ocr.confidence").value(0.91))
                .andExpect(jsonPath("$.fields.idNumber.source").value("QR_AND_OCR"))
                .andExpect(jsonPath("$.warnings[0]").value("ADDRESS_LOW_CONFIDENCE"));
    }

    private String createStoredJob(OcrJobStatus status) {
        OcrJobEntity job = new OcrJobEntity();
        job.setJobId("ocr_test_" + System.nanoTime());
        job.setOriginalFileName("sample.png");
        job.setStoredFilePath("/tmp/sample.png");
        job.setContentType("image/png");
        job.setFileSize(10);
        job.setStatus(status);
        job.setProgress(status == OcrJobStatus.DONE ? 100 : 0);
        job.setCurrentStep(status.name());
        return jobRepository.save(job).getJobId();
    }

    private MockMultipartFile pngFile() throws Exception {
        BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return new MockMultipartFile("file", "sample.png", MediaType.IMAGE_PNG_VALUE, out.toByteArray());
    }
}
