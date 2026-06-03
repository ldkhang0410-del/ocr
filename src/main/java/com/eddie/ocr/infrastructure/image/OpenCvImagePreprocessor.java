package com.eddie.ocr.infrastructure.image;

import com.eddie.ocr.infrastructure.config.OcrProperties;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.ArrayList;
import java.util.List;
import nu.pattern.OpenCV;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;
import org.springframework.stereotype.Service;

@Service
public class OpenCvImagePreprocessor {

    private final OcrProperties properties;

    static {
        try {
            OpenCV.loadLocally();
        } catch (Throwable ignored) {
            // Tests and metadata-only runs can still use the pure Java variants.
        }
    }

    public OpenCvImagePreprocessor(OcrProperties properties) {
        this.properties = properties;
    }

    public List<PreprocessedImage> createPreprocessingVariants(BufferedImage original) {
        List<PreprocessedImage> variants = new ArrayList<>();
        variants.add(new PreprocessedImage("original", ensureRgb(original)));
        tryAdd(variants, "grayscale", () -> toGray(original));
        if (properties.getPreprocessing().isEnableDenoise()) {
            tryAdd(variants, "denoise", () -> denoise(toGray(original)));
        }
        tryAdd(variants, "contrast", () -> enhanceContrast(toGray(original)));
        if (properties.getPreprocessing().isEnableThreshold()) {
            tryAdd(variants, "threshold", () -> threshold(toGray(original)));
        }
        if (properties.getPreprocessing().isEnableDeskew()) {
            tryAdd(variants, "deskew", () -> deskew(original));
        }
        return variants;
    }

    public BufferedImage toGray(BufferedImage source) {
        Mat src = toMat(ensureRgb(source));
        Mat gray = new Mat();
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);
        return fromMat(gray);
    }

    public BufferedImage denoise(BufferedImage source) {
        Mat src = toMat(ensureRgb(source));
        Mat out = new Mat();
        Imgproc.GaussianBlur(src, out, new Size(3, 3), 0);
        return fromMat(out);
    }

    public BufferedImage enhanceContrast(BufferedImage source) {
        Mat src = toMat(ensureRgb(source));
        Mat gray = new Mat();
        if (src.channels() == 1) {
            gray = src;
        } else {
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);
        }
        Mat out = new Mat();
        Imgproc.equalizeHist(gray, out);
        return fromMat(out);
    }

    public BufferedImage threshold(BufferedImage source) {
        Mat src = toMat(ensureRgb(source));
        Mat gray = new Mat();
        if (src.channels() == 1) {
            gray = src;
        } else {
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);
        }
        Mat out = new Mat();
        Imgproc.adaptiveThreshold(gray, out, 255, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY, 31, 15);
        return fromMat(out);
    }

    public BufferedImage deskew(BufferedImage source) {
        return ensureRgb(source);
    }

    public BufferedImage resize(BufferedImage source, int width, int height) {
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(source, 0, 0, width, height, null);
        g.dispose();
        return out;
    }

    private void tryAdd(List<PreprocessedImage> variants, String name, ImageSupplier supplier) {
        try {
            variants.add(new PreprocessedImage(name, supplier.get()));
        } catch (Throwable ignored) {
            // A failed variant should not stop the OCR job; original is always kept.
        }
    }

    private BufferedImage ensureRgb(BufferedImage source) {
        if (source.getType() == BufferedImage.TYPE_3BYTE_BGR) {
            return source;
        }
        BufferedImage out = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = out.createGraphics();
        g.drawImage(source, 0, 0, null);
        g.dispose();
        return out;
    }

    private Mat toMat(BufferedImage image) {
        BufferedImage converted = ensureRgb(image);
        byte[] pixels = ((DataBufferByte) converted.getRaster().getDataBuffer()).getData();
        Mat mat = new Mat(converted.getHeight(), converted.getWidth(), CvType.CV_8UC3);
        mat.put(0, 0, pixels);
        return mat;
    }

    private BufferedImage fromMat(Mat mat) {
        int type = mat.channels() == 1 ? BufferedImage.TYPE_BYTE_GRAY : BufferedImage.TYPE_3BYTE_BGR;
        BufferedImage image = new BufferedImage(mat.cols(), mat.rows(), type);
        byte[] pixels = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
        mat.get(0, 0, pixels);
        return image;
    }

    @FunctionalInterface
    private interface ImageSupplier {
        BufferedImage get();
    }
}
