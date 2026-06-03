package com.eddie.ocr.infrastructure.image;

import com.eddie.ocr.domain.OcrErrorCode;
import com.eddie.ocr.domain.OcrException;
import com.eddie.ocr.infrastructure.config.OcrProperties;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.stereotype.Service;

@Service
public class PdfToImageConverter {

    private final OcrProperties properties;

    public PdfToImageConverter(OcrProperties properties) {
        this.properties = properties;
    }

    public BufferedImage firstPage(Path pdfPath) {
        try (PDDocument document = Loader.loadPDF(pdfPath.toFile())) {
            if (document.getNumberOfPages() == 0) {
                throw new OcrException(OcrErrorCode.IMAGE_CONVERSION_FAILED, "PDF has no pages");
            }
            PDFRenderer renderer = new PDFRenderer(document);
            return renderer.renderImageWithDPI(0, properties.getPdf().getDpi(), ImageType.RGB);
        } catch (IOException ex) {
            throw new OcrException(OcrErrorCode.IMAGE_CONVERSION_FAILED, "Unable to convert PDF to image", ex);
        }
    }
}
