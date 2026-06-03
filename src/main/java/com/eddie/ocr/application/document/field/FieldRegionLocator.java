package com.eddie.ocr.application.document.field;

import com.eddie.ocr.application.document.OcrTextBlock;
import com.eddie.ocr.infrastructure.extraction.VietnameseTextNormalizer;
import com.eddie.ocr.infrastructure.extraction.template.FieldRegion;
import java.awt.Rectangle;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Resolves a {@link FieldRegion}'s relative rectangle into a pixel rectangle on the working image
 * (hybrid template + box-anchored strategy).
 *
 * <p>The relative coordinates are first mapped against a <em>reference frame</em> — the union of all
 * OCR text-box bounding boxes (falling back to the whole image) — which normalizes for scan margins.
 * When the field's label anchor is found among the OCR text boxes, the crop is snapped to start just
 * right of the printed label on the label's line, making extraction robust to layout/label shift.
 */
@Component
public class FieldRegionLocator {

    private static final int LABEL_PAD = 4;

    private final VietnameseTextNormalizer normalizer;

    public FieldRegionLocator(VietnameseTextNormalizer normalizer) {
        this.normalizer = normalizer;
    }

    /** Reference frame = union of text-box bboxes, or the full image when none are available. */
    public Rectangle referenceFrame(List<OcrTextBlock> blocks, int imageWidth, int imageHeight) {
        Rectangle full = new Rectangle(0, 0, imageWidth, imageHeight);
        if (blocks == null || blocks.isEmpty()) {
            return full;
        }
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        boolean any = false;
        for (OcrTextBlock block : blocks) {
            Rectangle box = toRect(block);
            if (box == null) {
                continue;
            }
            any = true;
            minX = Math.min(minX, box.x);
            minY = Math.min(minY, box.y);
            maxX = Math.max(maxX, box.x + box.width);
            maxY = Math.max(maxY, box.y + box.height);
        }
        if (!any) {
            return full;
        }
        Rectangle frame = new Rectangle(minX, minY, Math.max(1, maxX - minX), Math.max(1, maxY - minY));
        return frame.intersection(full).isEmpty() ? full : frame;
    }

    /** Resolves the pixel rectangle to crop and OCR for the given field region. */
    public Rectangle locate(FieldRegion region, Rectangle frame, List<OcrTextBlock> blocks,
                            int imageWidth, int imageHeight) {
        Rectangle base = relativeToPixels(region, frame);
        Rectangle refined = refineWithLabel(region, base, frame, blocks);
        return clamp(refined, imageWidth, imageHeight);
    }

    private Rectangle relativeToPixels(FieldRegion region, Rectangle frame) {
        int x = (int) Math.round(frame.x + region.x() * frame.width);
        int y = (int) Math.round(frame.y + region.y() * frame.height);
        int w = (int) Math.round(region.width() * frame.width);
        int h = (int) Math.round(region.height() * frame.height);
        return new Rectangle(x, y, Math.max(1, w), Math.max(1, h));
    }

    private Rectangle refineWithLabel(FieldRegion region, Rectangle base, Rectangle frame,
                                      List<OcrTextBlock> blocks) {
        if (region.labelAnchors().isEmpty() || blocks == null || blocks.isEmpty()) {
            return base;
        }
        Rectangle label = findLabelBox(region, base, blocks);
        if (label == null) {
            return base;
        }
        int left = label.x + label.width + LABEL_PAD;
        int frameRight = frame.x + frame.width;
        if (left >= frameRight) {
            return base;
        }
        int top = Math.min(label.y, base.y);
        int height = Math.max(base.height, label.height);
        return new Rectangle(left, top, frameRight - left, height);
    }

    private Rectangle findLabelBox(FieldRegion region, Rectangle base, List<OcrTextBlock> blocks) {
        int baseCenterY = base.y + base.height / 2;
        int verticalTolerance = Math.max(base.height, 24);
        Rectangle best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (OcrTextBlock block : blocks) {
            if (block.text() == null) {
                continue;
            }
            String ascii = normalizer.removeDiacritics(block.text()).toLowerCase(Locale.ROOT);
            boolean matches = region.labelAnchors().stream().anyMatch(ascii::contains);
            if (!matches) {
                continue;
            }
            Rectangle box = toRect(block);
            if (box == null) {
                continue;
            }
            int distance = Math.abs((box.y + box.height / 2) - baseCenterY);
            if (distance <= verticalTolerance && distance < bestDistance) {
                bestDistance = distance;
                best = box;
            }
        }
        return best;
    }

    private Rectangle toRect(OcrTextBlock block) {
        List<Integer> bbox = block.bbox();
        if (bbox == null || bbox.size() < 4) {
            return null;
        }
        int x1 = bbox.get(0);
        int y1 = bbox.get(1);
        int x2 = bbox.get(2);
        int y2 = bbox.get(3);
        return new Rectangle(
                Math.min(x1, x2),
                Math.min(y1, y2),
                Math.max(1, Math.abs(x2 - x1)),
                Math.max(1, Math.abs(y2 - y1))
        );
    }

    private Rectangle clamp(Rectangle rect, int imageWidth, int imageHeight) {
        int x = Math.max(0, Math.min(rect.x, imageWidth - 1));
        int y = Math.max(0, Math.min(rect.y, imageHeight - 1));
        int w = Math.max(1, Math.min(rect.width, imageWidth - x));
        int h = Math.max(1, Math.min(rect.height, imageHeight - y));
        return new Rectangle(x, y, w, h);
    }
}
