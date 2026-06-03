package com.eddie.ocr.application.document;

import com.eddie.ocr.infrastructure.image.PreprocessedImage;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;

public record PreprocessingResult(
        Path inputPath,
        Path workingImagePath,
        BufferedImage image,
        List<PreprocessedImage> variants,
        List<PreprocessingArtifact> artifacts
) {
}
