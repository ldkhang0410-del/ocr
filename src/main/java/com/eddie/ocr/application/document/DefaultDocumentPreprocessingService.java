package com.eddie.ocr.application.document;

import com.eddie.ocr.domain.DocumentFileRole;
import com.eddie.ocr.domain.OcrErrorCode;
import com.eddie.ocr.domain.OcrException;
import com.eddie.ocr.infrastructure.image.OpenCvImagePreprocessor;
import com.eddie.ocr.infrastructure.image.PdfToImageConverter;
import com.eddie.ocr.infrastructure.image.PreprocessedImage;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Service;

@Service
public class DefaultDocumentPreprocessingService implements DocumentPreprocessingService {

    private final PdfToImageConverter pdfToImageConverter;
    private final OpenCvImagePreprocessor imagePreprocessor;

    public DefaultDocumentPreprocessingService(
            PdfToImageConverter pdfToImageConverter,
            OpenCvImagePreprocessor imagePreprocessor
    ) {
        this.pdfToImageConverter = pdfToImageConverter;
        this.imagePreprocessor = imagePreprocessor;
    }

    @Override
    public PreprocessingResult preprocess(Path inputPath, Path outputDir) {
        String extension = extension(inputPath);
        if (!isSupported(extension)) {
            throw new OcrException(OcrErrorCode.UNSUPPORTED_FILE_TYPE,
                    "Unsupported document file type for worker: " + extension);
        }
        BufferedImage image = readImage(inputPath, extension);
        Path workingImagePath = outputDir.resolve("ocr-input-page-0.png").toAbsolutePath().normalize();
        try {
            Files.createDirectories(outputDir);
            ImageIO.write(ensureRgb(image), "png", workingImagePath.toFile());
        } catch (IOException ex) {
            throw new OcrException(OcrErrorCode.IMAGE_CONVERSION_FAILED, "Unable to write OCR input image", ex);
        }
        List<PreprocessedImage> variants = imagePreprocessor.createPreprocessingVariants(image);
        PreprocessingArtifact artifact = new PreprocessingArtifact(
                DocumentFileRole.OCR_INPUT,
                workingImagePath,
                "image/png",
                "png",
                fileSize(workingImagePath),
                0,
                "pdf".equals(extension) ? 1 : null
        );
        return new PreprocessingResult(inputPath, workingImagePath, image, variants, List.of(artifact));
    }

    private BufferedImage readImage(Path inputPath, String extension) {
        if ("pdf".equals(extension)) {
            return pdfToImageConverter.firstPage(inputPath);
        }
        try {
            BufferedImage image = ImageIO.read(inputPath.toFile());
            if (image == null) {
                throw new OcrException(OcrErrorCode.IMAGE_CONVERSION_FAILED,
                        "Unsupported or unreadable image content: " + inputPath);
            }
            return image;
        } catch (IOException ex) {
            throw new OcrException(OcrErrorCode.IMAGE_CONVERSION_FAILED,
                    "Unable to read document image input: " + inputPath,
                    ex
            );
        }
    }

    private String extension(Path inputPath) {
        String name = inputPath.getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            throw new OcrException(OcrErrorCode.UNSUPPORTED_FILE_TYPE, "Document input has no extension: " + inputPath);
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private boolean isSupported(String extension) {
        return List.of("jpg", "jpeg", "png", "bmp", "tif", "tiff", "pdf").contains(extension);
    }

    private BufferedImage ensureRgb(BufferedImage image) {
        if (image.getType() == BufferedImage.TYPE_3BYTE_BGR) {
            return image;
        }
        BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D graphics = out.createGraphics();
        graphics.drawImage(image, 0, 0, null);
        graphics.dispose();
        return out;
    }

    private long fileSize(Path path) {
        try {
            return Files.size(path);
        } catch (IOException ex) {
            return 0;
        }
    }
}
