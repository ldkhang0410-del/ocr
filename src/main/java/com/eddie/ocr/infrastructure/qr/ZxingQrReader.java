package com.eddie.ocr.infrastructure.qr;

import com.eddie.ocr.infrastructure.image.PreprocessedImage;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class ZxingQrReader {

    public OcrQrResult read(List<PreprocessedImage> variants) {
        for (PreprocessedImage variant : variants) {
            try {
                Result result = decode(variant.image());
                if (result != null && result.getText() != null && !result.getText().isBlank()) {
                    return new OcrQrResult(true, result.getText(), parse(result.getText()));
                }
            } catch (NotFoundException ignored) {
                // Try the next image variant.
            } catch (RuntimeException ignored) {
                // QR failures must not block OCR.
            }
        }
        return OcrQrResult.notFound();
    }

    private Result decode(BufferedImage image) throws NotFoundException {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = new int[width * height];
        image.getRGB(0, 0, width, height, pixels, 0, width);
        RGBLuminanceSource source = new RGBLuminanceSource(width, height, pixels);
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        return new MultiFormatReader().decode(bitmap, hints);
    }

    private Map<String, String> parse(String raw) {
        Map<String, String> parsed = new LinkedHashMap<>();
        String[] parts = raw.split("\\|", -1);
        if (parts.length >= 6 && parts[0].matches("\\d{9,12}")) {
            parsed.put("idNumber", parts[0].trim());
            if (!parts[1].isBlank()) {
                parsed.put("oldIdNumber", parts[1].trim());
            }
            parsed.put("fullName", parts[2].trim());
            parsed.put("dateOfBirth", parts[3].trim());
            parsed.put("gender", parts[4].trim());
            parsed.put("address", parts[5].trim());
            if (parts.length > 6 && !parts[6].isBlank()) {
                parsed.put("issueDate", parts[6].trim());
            }
        }
        return parsed;
    }
}
