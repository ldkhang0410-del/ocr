package com.eddie.ocr.infrastructure.engine;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import com.eddie.ocr.domain.OcrEngineType;
import com.eddie.ocr.domain.OcrErrorCode;
import com.eddie.ocr.domain.OcrException;
import com.eddie.ocr.domain.OcrWarningCode;
import com.eddie.ocr.infrastructure.config.OcrProperties;
import com.eddie.ocr.infrastructure.image.OpenCvImagePreprocessor;
import com.eddie.ocr.infrastructure.image.PreprocessedImage;
import jakarta.annotation.PreDestroy;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class PaddleOnnxOcrEngine implements OcrEngine {

    private static final String RUNTIME = "ONNX_RUNTIME_JAVA_CPU";

    private final OcrProperties properties;
    private final OrtEnvironment environment;
    private final PaddleDbPostProcessor dbPostProcessor;
    private final PaddleCtcDecoder ctcDecoder;
    private final OpenCvImagePreprocessor preprocessor;
    private final boolean available;
    private final OrtSession detectionSession;
    private final OrtSession recognitionSession;
    private final OrtSession classifierSession;
    private final List<String> dictionary;

    public PaddleOnnxOcrEngine(
            OcrProperties properties,
            OrtEnvironment environment,
            PaddleDbPostProcessor dbPostProcessor,
            PaddleCtcDecoder ctcDecoder,
            OpenCvImagePreprocessor preprocessor
    ) {
        this.properties = properties;
        this.environment = environment;
        this.dbPostProcessor = dbPostProcessor;
        this.ctcDecoder = ctcDecoder;
        this.preprocessor = preprocessor;
        if (!properties.getPaddle().isEnabled()) {
            this.available = false;
            this.detectionSession = null;
            this.recognitionSession = null;
            this.classifierSession = null;
            this.dictionary = List.of();
            return;
        }
        try {
            Path detPath = Path.of(properties.getPaddle().getDetectionModelPath());
            Path recPath = Path.of(properties.getPaddle().getRecognitionModelPath());
            Path dictPath = Path.of(properties.getPaddle().getDictionaryPath());
            requireFile(detPath);
            requireFile(recPath);
            requireFile(dictPath);
            OrtSession.SessionOptions options = new OrtSession.SessionOptions();
            this.detectionSession = environment.createSession(detPath.toString(), options);
            this.recognitionSession = environment.createSession(recPath.toString(), options);
            Path clsPath = Path.of(properties.getPaddle().getClassifierModelPath());
            this.classifierSession = Files.isRegularFile(clsPath)
                    ? environment.createSession(clsPath.toString(), new OrtSession.SessionOptions())
                    : null;
            this.dictionary = Files.readAllLines(dictPath).stream()
                    .filter(line -> !line.isBlank())
                    .toList();
            this.available = true;
        } catch (IOException | OrtException ex) {
            throw new OcrException(OcrErrorCode.OCR_MODEL_NOT_FOUND,
                    "Unable to initialize PaddleOCR ONNX sessions", ex);
        }
    }

    @Override
    public OcrEngineType type() {
        return OcrEngineType.PADDLE_ONNX;
    }

    @Override
    public boolean isAvailable() {
        return available;
    }

    public String runtime() {
        return RUNTIME;
    }

    @Override
    public OcrEngineResult recognize(BufferedImage original, List<PreprocessedImage> variants) {
        if (!available) {
            return OcrEngineResult.empty(type(), List.of(OcrWarningCode.OCR_MODEL_NOT_FOUND));
        }
        try {
            DetInput detInput = buildDetectionInput(original);
            float[][] probabilityMap = runDetection(detInput);
            List<PaddleDbPostProcessor.DetectedBox> detectedBoxes = dbPostProcessor.process(
                    probabilityMap,
                    (double) original.getWidth() / probabilityMap[0].length,
                    (double) original.getHeight() / probabilityMap.length
            );
            List<OcrTextBox> textBoxes = new ArrayList<>();
            for (PaddleDbPostProcessor.DetectedBox box : detectedBoxes) {
                BufferedImage crop = crop(original, box);
                if (classifierSession != null && needsRotation(crop)) {
                    crop = rotate180(crop);
                }
                PaddleCtcDecoder.DecodeResult decoded = recognizeCrop(crop);
                if (!decoded.text().isBlank()) {
                    textBoxes.add(new OcrTextBox(decoded.text(), decoded.confidence(),
                            box.x(), box.y(), box.width(), box.height()));
                }
            }
            String fullText = String.join("\n", textBoxes.stream().map(OcrTextBox::text).toList());
            double confidence = textBoxes.stream().mapToDouble(OcrTextBox::confidence).average().orElse(0.0);
            List<OcrWarningCode> warnings = confidence > 0 && confidence < properties.getPaddle().getConfidenceThreshold()
                    ? List.of(OcrWarningCode.LOW_CONFIDENCE)
                    : List.of();
            return new OcrEngineResult(type(), fullText, confidence, textBoxes, warnings);
        } catch (Exception ex) {
            return OcrEngineResult.empty(type(), List.of(OcrWarningCode.OCR_PROCESSING_FAILED));
        }
    }

    private float[][] runDetection(DetInput input) throws OrtException {
        String inputName = detectionSession.getInputNames().iterator().next();
        try (OnnxTensor tensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(input.data()), input.shape());
             OrtSession.Result result = detectionSession.run(Map.of(inputName, tensor))) {
            Object value = result.get(0).getValue();
            if (value instanceof float[][][][] output) {
                return output[0][0];
            }
            if (value instanceof float[][][] output) {
                return output[0];
            }
            throw new OrtException("Unsupported Paddle detection output type: " + value.getClass());
        }
    }

    private PaddleCtcDecoder.DecodeResult recognizeCrop(BufferedImage crop) throws OrtException {
        RecInput input = buildRecognitionInput(crop);
        String inputName = recognitionSession.getInputNames().iterator().next();
        try (OnnxTensor tensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(input.data()), input.shape());
             OrtSession.Result result = recognitionSession.run(Map.of(inputName, tensor))) {
            Object value = result.get(0).getValue();
            if (value instanceof float[][][] output) {
                return ctcDecoder.decode(output[0], dictionary);
            }
            if (value instanceof float[][][][] output) {
                return ctcDecoder.decode(output[0][0], dictionary);
            }
            throw new OrtException("Unsupported Paddle recognition output type: " + value.getClass());
        }
    }

    private boolean needsRotation(BufferedImage crop) {
        return false;
    }

    private DetInput buildDetectionInput(BufferedImage image) {
        int targetWidth = align32(Math.min(1280, image.getWidth()));
        int targetHeight = align32(Math.max(32, (int) Math.round(image.getHeight() * (targetWidth / (double) image.getWidth()))));
        BufferedImage resized = preprocessor.resize(image, targetWidth, targetHeight);
        float[] data = nchwNormalize(resized);
        return new DetInput(data, new long[]{1, 3, targetHeight, targetWidth});
    }

    private RecInput buildRecognitionInput(BufferedImage crop) {
        int targetHeight = properties.getPaddle().getRecognitionImageHeight();
        int targetWidth = properties.getPaddle().getRecognitionImageWidth();
        double ratio = crop.getWidth() / (double) Math.max(1, crop.getHeight());
        int resizedWidth = Math.min(targetWidth, Math.max(1, (int) Math.round(targetHeight * ratio)));
        BufferedImage canvas = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = canvas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(crop, 0, 0, resizedWidth, targetHeight, null);
        g.dispose();
        return new RecInput(nchwNormalize(canvas), new long[]{1, 3, targetHeight, targetWidth});
    }

    private float[] nchwNormalize(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        float[] data = new float[3 * width * height];
        int channelSize = width * height;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int rgb = image.getRGB(x, y);
                int index = y * width + x;
                data[index] = ((((rgb >> 16) & 0xff) / 255.0f) - 0.5f) / 0.5f;
                data[channelSize + index] = ((((rgb >> 8) & 0xff) / 255.0f) - 0.5f) / 0.5f;
                data[(2 * channelSize) + index] = (((rgb & 0xff) / 255.0f) - 0.5f) / 0.5f;
            }
        }
        return data;
    }

    private BufferedImage crop(BufferedImage image, PaddleDbPostProcessor.DetectedBox box) {
        Rectangle rectangle = new Rectangle(
                Math.max(0, box.x()),
                Math.max(0, box.y()),
                Math.min(box.width(), image.getWidth() - Math.max(0, box.x())),
                Math.min(box.height(), image.getHeight() - Math.max(0, box.y()))
        );
        return image.getSubimage(rectangle.x, rectangle.y,
                Math.max(1, rectangle.width), Math.max(1, rectangle.height));
    }

    private BufferedImage rotate180(BufferedImage source) {
        BufferedImage out = new BufferedImage(source.getWidth(), source.getHeight(), source.getType());
        Graphics2D g = out.createGraphics();
        g.rotate(Math.PI, source.getWidth() / 2.0, source.getHeight() / 2.0);
        g.drawImage(source, 0, 0, null);
        g.dispose();
        return out;
    }

    private int align32(int value) {
        return Math.max(32, value - (value % 32));
    }

    private void requireFile(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            throw new IOException("Model file not found: " + path);
        }
    }

    @PreDestroy
    void close() throws OrtException {
        if (detectionSession != null) {
            detectionSession.close();
        }
        if (recognitionSession != null) {
            recognitionSession.close();
        }
        if (classifierSession != null) {
            classifierSession.close();
        }
    }

    private record DetInput(float[] data, long[] shape) {
    }

    private record RecInput(float[] data, long[] shape) {
    }
}
