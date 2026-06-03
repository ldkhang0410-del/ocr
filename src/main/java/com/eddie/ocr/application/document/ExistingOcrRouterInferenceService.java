package com.eddie.ocr.application.document;

import com.eddie.ocr.infrastructure.engine.OcrEngineResult;
import com.eddie.ocr.infrastructure.engine.OcrEngineRouter;
import com.eddie.ocr.infrastructure.engine.OcrTextBox;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ExistingOcrRouterInferenceService implements DocumentOcrInferenceService {

    private final OcrEngineRouter engineRouter;

    public ExistingOcrRouterInferenceService(OcrEngineRouter engineRouter) {
        this.engineRouter = engineRouter;
    }

    @Override
    public OcrInferenceResult recognize(PreprocessingResult preprocessingResult) {
        OcrEngineRouter.RoutedOcrResult routed = engineRouter.recognize(
                preprocessingResult.image(),
                preprocessingResult.variants()
        );
        OcrEngineResult best = routed.best();
        Double confidence = best.hasUsableText() ? best.confidence() : null;
        return new OcrInferenceResult(
                "CURRENT_JAVA_OCR_ROUTER",
                best.engineType().name(),
                routed.runtime(),
                best.fullText(),
                confidence,
                best.boxes().stream().map(this::toBlock).toList(),
                routed.warnings().stream().map(Enum::name).distinct().toList()
        );
    }

    private OcrTextBlock toBlock(OcrTextBox box) {
        return new OcrTextBlock(
                box.text(),
                box.confidence(),
                List.of(box.x(), box.y(), box.x() + box.width(), box.y() + box.height())
        );
    }
}
