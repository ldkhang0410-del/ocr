package com.eddie.ocr.application.document.field;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;

/**
 * A cropped field region: the sub-image to run field OCR on, the saved PNG path for review and
 * future training data ({@code null} if writing failed), and the pixel bbox on the working image.
 */
public record FieldCrop(
        String fieldName,
        Path path,
        BufferedImage image,
        List<Integer> bbox
) {
}
