package com.eddie.ocr.api.dto;

public record OcrQualityDto(
        double blurScore,
        double brightness,
        double skewAngle,
        boolean acceptable
) {
}
