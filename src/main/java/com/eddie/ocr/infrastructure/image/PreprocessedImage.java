package com.eddie.ocr.infrastructure.image;

import java.awt.image.BufferedImage;

public record PreprocessedImage(String name, BufferedImage image) {
}
