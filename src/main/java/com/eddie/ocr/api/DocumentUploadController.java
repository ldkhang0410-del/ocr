package com.eddie.ocr.api;

import com.eddie.ocr.api.dto.CreateDocumentJobResponse;
import com.eddie.ocr.api.dto.DocumentFileResponse;
import com.eddie.ocr.api.dto.DocumentJobStatusResponse;
import com.eddie.ocr.application.DocumentJobService;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/documents/jobs")
public class DocumentUploadController {

    private final DocumentJobService jobService;

    public DocumentUploadController(DocumentJobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CreateDocumentJobResponse createJob(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "documentType", required = false) String documentType,
            @RequestParam(value = "createdBy", required = false) String createdBy
    ) {
        return jobService.createJob(file, documentType, createdBy);
    }

    @GetMapping("/{jobId}")
    public DocumentJobStatusResponse getStatus(@PathVariable String jobId) {
        return jobService.getStatus(jobId);
    }

    @GetMapping("/{jobId}/files")
    public List<DocumentFileResponse> getFiles(@PathVariable String jobId) {
        return jobService.getFiles(jobId);
    }
}
