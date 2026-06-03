package com.eddie.ocr.infrastructure.engine;

import com.eddie.ocr.domain.OcrEngineType;
import com.eddie.ocr.infrastructure.image.PreprocessedImage;
import java.awt.image.BufferedImage;
import java.util.List;

public interface OcrEngine {

    OcrEngineType type();

    boolean isAvailable();

    OcrEngineResult recognize(BufferedImage original, List<PreprocessedImage> variants);
}
