package com.eddie.ocr.infrastructure.engine;

import com.eddie.ocr.infrastructure.extraction.template.FieldOcrProfile;
import java.awt.image.BufferedImage;

/**
 * Runs OCR on a single cropped field region using field-specific recognition configuration.
 *
 * <p>Implementations must never throw — recognition failure should return {@link FieldOcrText#empty()}
 * so the orchestrator can fall back to other sources.
 */
public interface FieldOcrRecognizer {

    FieldOcrText recognize(BufferedImage crop, FieldOcrProfile profile);
}
