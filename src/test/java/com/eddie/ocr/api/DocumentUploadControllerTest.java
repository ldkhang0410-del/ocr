package com.eddie.ocr.api;

import static org.hamcrest.Matchers.startsWith;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
        "debug=false",
        "logging.level.root=WARN",
        "logging.level.org.springframework=WARN",
        "logging.level.org.hibernate.SQL=WARN"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DocumentUploadControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void createDocumentJobReturnsPendingStatus() throws Exception {
        mockMvc.perform(multipart("/api/documents/jobs")
                        .file(pngFile())
                        .param("documentType", "CCCD")
                        .param("createdBy", "operator-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId", startsWith("doc_")))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.documentTypeHint").value("CCCD"));
    }

    @Test
    void statusReturnsCreatedDocumentJobWithOriginalFile() throws Exception {
        String jobId = createDocumentJob();

        mockMvc.perform(get("/api/documents/jobs/{jobId}", jobId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value(jobId))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.currentStep").value("PENDING"))
                .andExpect(jsonPath("$.workerName").value("deepdoc-vietocr-worker"))
                .andExpect(jsonPath("$.workerCommand", containsString("python t_ocr.py")))
                .andExpect(jsonPath("$.files[0].role").value("ORIGINAL"))
                .andExpect(jsonPath("$.files[0].originalFileName").value("sample.png"))
                .andExpect(jsonPath("$.files[0].sha256").exists());
    }

    @Test
    void filesEndpointReturnsJobFiles() throws Exception {
        String jobId = createDocumentJob();

        mockMvc.perform(get("/api/documents/jobs/{jobId}/files", jobId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].role").value("ORIGINAL"))
                .andExpect(jsonPath("$[0].storedFilePath").exists());
    }

    @Test
    void missingDocumentJobReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/documents/jobs/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("JOB_NOT_FOUND"));
    }

    private String createDocumentJob() throws Exception {
        MvcResult result = mockMvc.perform(multipart("/api/documents/jobs")
                        .file(pngFile())
                        .param("documentType", "cccd"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("jobId").asText();
    }

    private MockMultipartFile pngFile() throws Exception {
        BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return new MockMultipartFile("file", "sample.png", MediaType.IMAGE_PNG_VALUE, out.toByteArray());
    }
}
