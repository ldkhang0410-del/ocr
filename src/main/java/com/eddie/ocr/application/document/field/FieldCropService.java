package com.eddie.ocr.application.document.field;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Crops a field region from the working image and persists the crop PNG under
 * {@code <outputDir>/fields/<fieldName>.png} so it can be reviewed and exported as training data.
 *
 * <p>Crop rectangles are always clamped to the image bounds. A failed write is non-fatal: the crop
 * image is still returned for in-memory field OCR, only the path is {@code null}.
 */
@Service
public class FieldCropService {

    private static final Logger log = LoggerFactory.getLogger(FieldCropService.class);

    public FieldCrop crop(BufferedImage image, String fieldName, Rectangle rect, Path outputDir) {
        Rectangle safe = clamp(rect, image.getWidth(), image.getHeight());
        BufferedImage sub = image.getSubimage(safe.x, safe.y, safe.width, safe.height);
        List<Integer> bbox = List.of(safe.x, safe.y, safe.x + safe.width, safe.y + safe.height);
        Path path = writeCrop(sub, fieldName, outputDir);
        return new FieldCrop(fieldName, path, sub, bbox);
    }

    private Path writeCrop(BufferedImage sub, String fieldName, Path outputDir) {
        if (outputDir == null) {
            return null;
        }
        try {
            Path dir = outputDir.resolve("fields");
            Files.createDirectories(dir);
            Path target = dir.resolve(fieldName + ".png");
            ImageIO.write(sub, "png", target.toFile());
            return target.toAbsolutePath().normalize();
        } catch (IOException | RuntimeException ex) {
            log.warn("Unable to write field crop for '{}': {}", fieldName, ex.toString());
            return null;
        }
    }

    private Rectangle clamp(Rectangle rect, int imageWidth, int imageHeight) {
        int x = Math.max(0, Math.min(rect.x, imageWidth - 1));
        int y = Math.max(0, Math.min(rect.y, imageHeight - 1));
        int w = Math.max(1, Math.min(rect.width, imageWidth - x));
        int h = Math.max(1, Math.min(rect.height, imageHeight - y));
        return new Rectangle(x, y, w, h);
    }
}
