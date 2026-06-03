package com.eddie.ocr.application.document.field;

import static org.assertj.core.api.Assertions.assertThat;

import com.eddie.ocr.application.document.OcrTextBlock;
import com.eddie.ocr.infrastructure.extraction.VietnameseTextNormalizer;
import com.eddie.ocr.infrastructure.extraction.template.FieldOcrProfile;
import com.eddie.ocr.infrastructure.extraction.template.FieldRegion;
import java.awt.Rectangle;
import java.util.List;
import org.junit.jupiter.api.Test;

class FieldRegionLocatorTest {

    private final FieldRegionLocator locator = new FieldRegionLocator(new VietnameseTextNormalizer());

    @Test
    void referenceFrameIsUnionOfTextBoxes() {
        List<OcrTextBlock> blocks = List.of(
                new OcrTextBlock("a", 0.9, List.of(100, 200, 300, 240)),
                new OcrTextBlock("b", 0.9, List.of(50, 150, 400, 500))
        );

        Rectangle frame = locator.referenceFrame(blocks, 1000, 1000);

        assertThat(frame.x).isEqualTo(50);
        assertThat(frame.y).isEqualTo(150);
        assertThat(frame.x + frame.width).isEqualTo(400);
        assertThat(frame.y + frame.height).isEqualTo(500);
    }

    @Test
    void referenceFrameFallsBackToWholeImageWhenNoBoxes() {
        Rectangle frame = locator.referenceFrame(List.of(), 800, 600);

        assertThat(frame).isEqualTo(new Rectangle(0, 0, 800, 600));
    }

    @Test
    void mapsRelativeRegionToPixelsAgainstFrame() {
        FieldRegion region = new FieldRegion("dateOfBirth", 0.5, 0.5, 0.5, 0.5,
                FieldOcrProfile.DATE, true, List.of());
        Rectangle frame = new Rectangle(0, 0, 100, 100);

        Rectangle rect = locator.locate(region, frame, List.of(), 100, 100);

        assertThat(rect).isEqualTo(new Rectangle(50, 50, 50, 50));
    }

    @Test
    void refinesRegionToTheRightOfTheMatchingLabelBox() {
        FieldRegion region = new FieldRegion("fullName", 0.3, 0.4, 0.6, 0.1,
                FieldOcrProfile.VIETNAMESE_TEXT, true, List.of("ho va ten", "full name"));
        Rectangle frame = new Rectangle(0, 0, 1000, 1000);
        // Label box sits on the field's line, to the left.
        List<OcrTextBlock> blocks = List.of(
                new OcrTextBlock("Họ và tên", 0.95, List.of(100, 410, 250, 450))
        );

        Rectangle rect = locator.locate(region, frame, blocks, 1000, 1000);

        // Crop should start just right of the label (250 + 4 padding), not at the static x (300).
        assertThat(rect.x).isEqualTo(254);
        assertThat(rect.x + rect.width).isEqualTo(1000);
    }

    @Test
    void usesStaticRegionWhenNoLabelBoxMatches() {
        FieldRegion region = new FieldRegion("fullName", 0.3, 0.4, 0.6, 0.1,
                FieldOcrProfile.VIETNAMESE_TEXT, true, List.of("ho va ten"));
        Rectangle frame = new Rectangle(0, 0, 1000, 1000);
        List<OcrTextBlock> blocks = List.of(
                new OcrTextBlock("unrelated text", 0.9, List.of(10, 10, 80, 30))
        );

        Rectangle rect = locator.locate(region, frame, blocks, 1000, 1000);

        assertThat(rect.x).isEqualTo(300);
    }
}
