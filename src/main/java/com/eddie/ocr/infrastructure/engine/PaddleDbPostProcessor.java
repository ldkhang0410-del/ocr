package com.eddie.ocr.infrastructure.engine;

import com.eddie.ocr.infrastructure.config.OcrProperties;
import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class PaddleDbPostProcessor {

    private final OcrProperties properties;

    public PaddleDbPostProcessor(OcrProperties properties) {
        this.properties = properties;
    }

    public List<DetectedBox> process(float[][] probabilityMap, double scaleX, double scaleY) {
        int height = probabilityMap.length;
        int width = height == 0 ? 0 : probabilityMap[0].length;
        boolean[][] visited = new boolean[height][width];
        List<DetectedBox> boxes = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (visited[y][x] || probabilityMap[y][x] < properties.getPaddle().getDetectionThreshold()) {
                    continue;
                }
                Component component = collectComponent(probabilityMap, visited, x, y);
                if (component.score() < properties.getPaddle().getBoxThreshold() || component.area() < 8) {
                    continue;
                }
                Rectangle rectangle = unclip(component.bounds(), width, height);
                int originalX = (int) Math.max(0, Math.round(rectangle.x * scaleX));
                int originalY = (int) Math.max(0, Math.round(rectangle.y * scaleY));
                int originalWidth = (int) Math.max(1, Math.round(rectangle.width * scaleX));
                int originalHeight = (int) Math.max(1, Math.round(rectangle.height * scaleY));
                boxes.add(new DetectedBox(originalX, originalY, originalWidth, originalHeight, component.score()));
            }
        }
        boxes.sort(Comparator.comparingInt(DetectedBox::y).thenComparingInt(DetectedBox::x));
        return boxes;
    }

    private Component collectComponent(float[][] map, boolean[][] visited, int startX, int startY) {
        int height = map.length;
        int width = map[0].length;
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[]{startX, startY});
        visited[startY][startX] = true;
        int minX = startX;
        int minY = startY;
        int maxX = startX;
        int maxY = startY;
        int count = 0;
        double score = 0;
        while (!queue.isEmpty()) {
            int[] point = queue.removeFirst();
            int x = point[0];
            int y = point[1];
            count++;
            score += map[y][x];
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            int[][] offsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] offset : offsets) {
                int nx = x + offset[0];
                int ny = y + offset[1];
                if (nx < 0 || ny < 0 || nx >= width || ny >= height || visited[ny][nx]) {
                    continue;
                }
                if (map[ny][nx] >= properties.getPaddle().getDetectionThreshold()) {
                    visited[ny][nx] = true;
                    queue.addLast(new int[]{nx, ny});
                }
            }
        }
        return new Component(new Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1), count, score / count);
    }

    private Rectangle unclip(Rectangle box, int maxWidth, int maxHeight) {
        double ratio = properties.getPaddle().getUnclipRatio();
        int growX = (int) Math.round(box.width * (ratio - 1.0) / 2.0);
        int growY = (int) Math.round(box.height * (ratio - 1.0) / 2.0);
        int x = Math.max(0, box.x - growX);
        int y = Math.max(0, box.y - growY);
        int right = Math.min(maxWidth, box.x + box.width + growX);
        int bottom = Math.min(maxHeight, box.y + box.height + growY);
        return new Rectangle(x, y, Math.max(1, right - x), Math.max(1, bottom - y));
    }

    private record Component(Rectangle bounds, int area, double score) {
    }

    public record DetectedBox(int x, int y, int width, int height, double score) {
    }
}
