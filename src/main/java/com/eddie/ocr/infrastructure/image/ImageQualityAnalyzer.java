package com.eddie.ocr.infrastructure.image;

import com.eddie.ocr.domain.OcrWarningCode;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class ImageQualityAnalyzer {

    public ImageQuality analyze(BufferedImage image) {
        double brightness = brightness(image);
        double blurScore = blurScore(image);
        double skewAngle = 0.0;
        boolean acceptable = blurScore >= 0.06 && brightness >= 0.25 && brightness <= 0.92;
        List<OcrWarningCode> warnings = new ArrayList<>();
        if (blurScore < 0.06) {
            warnings.add(OcrWarningCode.BLURRY_IMAGE);
        }
        if (brightness < 0.25) {
            warnings.add(OcrWarningCode.DARK_IMAGE);
        }
        return new ImageQuality(blurScore, brightness, skewAngle, acceptable, warnings);
    }

    private double brightness(BufferedImage image) {
        long total = 0;
        int samples = 0;
        int stepX = Math.max(1, image.getWidth() / 200);
        int stepY = Math.max(1, image.getHeight() / 200);
        for (int y = 0; y < image.getHeight(); y += stepY) {
            for (int x = 0; x < image.getWidth(); x += stepX) {
                Color color = new Color(image.getRGB(x, y));
                total += (color.getRed() + color.getGreen() + color.getBlue()) / 3;
                samples++;
            }
        }
        return samples == 0 ? 0 : total / (samples * 255.0);
    }

    private double blurScore(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        if (width < 3 || height < 3) {
            return 0;
        }
        double totalGradient = 0;
        int samples = 0;
        int step = Math.max(1, Math.min(width, height) / 300);
        for (int y = 1; y < height - 1; y += step) {
            for (int x = 1; x < width - 1; x += step) {
                int center = gray(image.getRGB(x, y));
                int dx = Math.abs(gray(image.getRGB(x + 1, y)) - gray(image.getRGB(x - 1, y)));
                int dy = Math.abs(gray(image.getRGB(x, y + 1)) - gray(image.getRGB(x, y - 1)));
                totalGradient += Math.abs(center - ((dx + dy) / 2.0));
                samples++;
            }
        }
        return Math.min(1.0, (totalGradient / Math.max(1, samples)) / 128.0);
    }

    private int gray(int rgb) {
        Color color = new Color(rgb);
        return (color.getRed() + color.getGreen() + color.getBlue()) / 3;
    }

    public record ImageQuality(
            double blurScore,
            double brightness,
            double skewAngle,
            boolean acceptable,
            List<OcrWarningCode> warnings
    ) {
        public Map<String, Object> toMap() {
            Map<String, Object> values = new LinkedHashMap<>();
            values.put("blurScore", blurScore);
            values.put("brightness", brightness);
            values.put("skewAngle", skewAngle);
            values.put("acceptable", acceptable);
            return values;
        }
    }
}
