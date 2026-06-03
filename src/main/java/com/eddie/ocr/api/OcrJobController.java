package com.eddie.ocr.api;

import com.eddie.ocr.api.dto.CreateOcrJobResponse;
import com.eddie.ocr.api.dto.OcrJobResultResponse;
import com.eddie.ocr.api.dto.OcrJobStatusResponse;
import com.eddie.ocr.application.OcrJobService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/ocr/jobs")
public class OcrJobController {

    private final OcrJobService jobService;

    public OcrJobController(OcrJobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CreateOcrJobResponse createJob(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "documentType", required = false) String documentType
    ) {
        return jobService.createJob(file, documentType);
    }

    @GetMapping("/{jobId}")
    public OcrJobStatusResponse getStatus(@PathVariable String jobId) {
        return jobService.getStatus(jobId);
    }

    @GetMapping("/{jobId}/result")
    public OcrJobResultResponse getResult(@PathVariable String jobId) {
        return jobService.getResult(jobId);
    }
}
