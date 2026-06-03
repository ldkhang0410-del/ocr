package com.eddie.ocr.infrastructure.engine;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class PaddleCtcDecoder {

    public DecodeResult decode(float[][] timestepProbabilities, List<String> dictionary) {
        StringBuilder text = new StringBuilder();
        List<Double> confidences = new ArrayList<>();
        int previousIndex = -1;
        for (float[] probabilities : timestepProbabilities) {
            int bestIndex = argmax(probabilities);
            float bestProbability = probabilities[bestIndex];
            if (bestIndex > 0 && bestIndex != previousIndex) {
                int dictionaryIndex = bestIndex - 1;
                if (dictionaryIndex >= 0 && dictionaryIndex < dictionary.size()) {
                    text.append(dictionary.get(dictionaryIndex));
                    confidences.add((double) bestProbability);
                }
            }
            previousIndex = bestIndex;
        }
        double confidence = confidences.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        return new DecodeResult(text.toString(), confidence);
    }

    private int argmax(float[] values) {
        int bestIndex = 0;
        float bestValue = values[0];
        for (int i = 1; i < values.length; i++) {
            if (values[i] > bestValue) {
                bestValue = values[i];
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    public record DecodeResult(String text, double confidence) {
    }
}
