package com.eddie.ocr.infrastructure.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "ocr")
public class OcrProperties {

    @NotBlank
    private String storageDir = "./data/ocr/uploads";

    @Min(1)
    private long maxFileSizeMb = 20;

    private List<String> allowedExtensions = List.of("jpg", "jpeg", "png", "bmp", "tif", "tiff", "pdf");

    @Valid
    private Worker worker = new Worker();

    @Valid
    private Paddle paddle = new Paddle();

    @Valid
    private Tesseract tesseract = new Tesseract();

    @Valid
    private Pdf pdf = new Pdf();

    @Valid
    private Preprocessing preprocessing = new Preprocessing();

    public Path storagePath() {
        return Path.of(storageDir);
    }

    public long maxFileSizeBytes() {
        return maxFileSizeMb * 1024L * 1024L;
    }

    public String getStorageDir() {
        return storageDir;
    }

    public void setStorageDir(String storageDir) {
        this.storageDir = storageDir;
    }

    public long getMaxFileSizeMb() {
        return maxFileSizeMb;
    }

    public void setMaxFileSizeMb(long maxFileSizeMb) {
        this.maxFileSizeMb = maxFileSizeMb;
    }

    public List<String> getAllowedExtensions() {
        return allowedExtensions;
    }

    public void setAllowedExtensions(List<String> allowedExtensions) {
        this.allowedExtensions = allowedExtensions;
    }

    public Worker getWorker() {
        return worker;
    }

    public void setWorker(Worker worker) {
        this.worker = worker;
    }

    public Paddle getPaddle() {
        return paddle;
    }

    public void setPaddle(Paddle paddle) {
        this.paddle = paddle;
    }

    public Tesseract getTesseract() {
        return tesseract;
    }

    public void setTesseract(Tesseract tesseract) {
        this.tesseract = tesseract;
    }

    public Pdf getPdf() {
        return pdf;
    }

    public void setPdf(Pdf pdf) {
        this.pdf = pdf;
    }

    public Preprocessing getPreprocessing() {
        return preprocessing;
    }

    public void setPreprocessing(Preprocessing preprocessing) {
        this.preprocessing = preprocessing;
    }

    public static class Worker {
        private boolean enabled = true;
        private int corePoolSize = 4;
        private int maxPoolSize = 8;
        private int queueCapacity = 100;
        private long scanIntervalMs = 3000;
        private long jobTimeoutSeconds = 90;
        private int batchSize = 8;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getCorePoolSize() {
            return corePoolSize;
        }

        public void setCorePoolSize(int corePoolSize) {
            this.corePoolSize = corePoolSize;
        }

        public int getMaxPoolSize() {
            return maxPoolSize;
        }

        public void setMaxPoolSize(int maxPoolSize) {
            this.maxPoolSize = maxPoolSize;
        }

        public int getQueueCapacity() {
            return queueCapacity;
        }

        public void setQueueCapacity(int queueCapacity) {
            this.queueCapacity = queueCapacity;
        }

        public long getScanIntervalMs() {
            return scanIntervalMs;
        }

        public void setScanIntervalMs(long scanIntervalMs) {
            this.scanIntervalMs = scanIntervalMs;
        }

        public long getJobTimeoutSeconds() {
            return jobTimeoutSeconds;
        }

        public void setJobTimeoutSeconds(long jobTimeoutSeconds) {
            this.jobTimeoutSeconds = jobTimeoutSeconds;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }
    }

    public static class Paddle {
        private boolean enabled = false;
        private String detectionModelPath = "./models/paddle/det.onnx";
        private String recognitionModelPath = "./models/paddle/rec.onnx";
        private String classifierModelPath = "./models/paddle/cls.onnx";
        private String dictionaryPath = "./models/paddle/ppocr_keys_vietnamese.txt";
        private double detectionThreshold = 0.3;
        private double boxThreshold = 0.6;
        private double unclipRatio = 1.6;
        private int recognitionImageHeight = 48;
        private int recognitionImageWidth = 320;
        private double confidenceThreshold = 0.8;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getDetectionModelPath() {
            return detectionModelPath;
        }

        public void setDetectionModelPath(String detectionModelPath) {
            this.detectionModelPath = detectionModelPath;
        }

        public String getRecognitionModelPath() {
            return recognitionModelPath;
        }

        public void setRecognitionModelPath(String recognitionModelPath) {
            this.recognitionModelPath = recognitionModelPath;
        }

        public String getClassifierModelPath() {
            return classifierModelPath;
        }

        public void setClassifierModelPath(String classifierModelPath) {
            this.classifierModelPath = classifierModelPath;
        }

        public String getDictionaryPath() {
            return dictionaryPath;
        }

        public void setDictionaryPath(String dictionaryPath) {
            this.dictionaryPath = dictionaryPath;
        }

        public double getDetectionThreshold() {
            return detectionThreshold;
        }

        public void setDetectionThreshold(double detectionThreshold) {
            this.detectionThreshold = detectionThreshold;
        }

        public double getBoxThreshold() {
            return boxThreshold;
        }

        public void setBoxThreshold(double boxThreshold) {
            this.boxThreshold = boxThreshold;
        }

        public double getUnclipRatio() {
            return unclipRatio;
        }

        public void setUnclipRatio(double unclipRatio) {
            this.unclipRatio = unclipRatio;
        }

        public int getRecognitionImageHeight() {
            return recognitionImageHeight;
        }

        public void setRecognitionImageHeight(int recognitionImageHeight) {
            this.recognitionImageHeight = recognitionImageHeight;
        }

        public int getRecognitionImageWidth() {
            return recognitionImageWidth;
        }

        public void setRecognitionImageWidth(int recognitionImageWidth) {
            this.recognitionImageWidth = recognitionImageWidth;
        }

        public double getConfidenceThreshold() {
            return confidenceThreshold;
        }

        public void setConfidenceThreshold(double confidenceThreshold) {
            this.confidenceThreshold = confidenceThreshold;
        }
    }

    public static class Tesseract {
        private boolean enabled = true;
        private String tessdataPath = "./models/tesseract/tessdata";
        private String languages = "vie+eng";
        private String libraryPath = "";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getLibraryPath() {
            return libraryPath;
        }

        public void setLibraryPath(String libraryPath) {
            this.libraryPath = libraryPath;
        }

        public String getTessdataPath() {
            return tessdataPath;
        }

        public void setTessdataPath(String tessdataPath) {
            this.tessdataPath = tessdataPath;
        }

        public String getLanguages() {
            return languages;
        }

        public void setLanguages(String languages) {
            this.languages = languages;
        }
    }

    public static class Pdf {
        private int dpi = 300;
        private boolean firstPageOnly = true;

        public int getDpi() {
            return dpi;
        }

        public void setDpi(int dpi) {
            this.dpi = dpi;
        }

        public boolean isFirstPageOnly() {
            return firstPageOnly;
        }

        public void setFirstPageOnly(boolean firstPageOnly) {
            this.firstPageOnly = firstPageOnly;
        }
    }

    public static class Preprocessing {
        private boolean enableDeskew = true;
        private boolean enableDenoise = true;
        private boolean enableThreshold = true;

        public boolean isEnableDeskew() {
            return enableDeskew;
        }

        public void setEnableDeskew(boolean enableDeskew) {
            this.enableDeskew = enableDeskew;
        }

        public boolean isEnableDenoise() {
            return enableDenoise;
        }

        public void setEnableDenoise(boolean enableDenoise) {
            this.enableDenoise = enableDenoise;
        }

        public boolean isEnableThreshold() {
            return enableThreshold;
        }

        public void setEnableThreshold(boolean enableThreshold) {
            this.enableThreshold = enableThreshold;
        }
    }
}
