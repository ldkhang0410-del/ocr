package com.eddie.ocr.application.document;

import com.eddie.ocr.domain.DocumentFileRole;
import java.nio.file.Path;

public record PreprocessingArtifact(
        DocumentFileRole role,
        Path path,
        String contentType,
        String extension,
        long fileSize,
        Integer pageIndex,
        Integer pageCount
) {
}
