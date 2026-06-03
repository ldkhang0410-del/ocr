package com.eddie.ocr.application.document;

import java.nio.file.Path;

public interface DocumentPreprocessingService {

    PreprocessingResult preprocess(Path inputPath, Path outputDir);
}
