package com.eddie.ocr.application.document;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.Map;

public record DocumentWorkerCommand(
        String command,
        Path inputs,
        Path outputDir,
        String engine,
        String documentTypeHint
) {
    private static final TypeReference<Map<String, String>> STRING_MAP = new TypeReference<>() {
    };

    public static DocumentWorkerCommand from(
            String persistedCommand,
            Path fallbackInput,
            Path fallbackOutputDir,
            String fallbackDocumentTypeHint,
            ObjectMapper objectMapper
    ) {
        if (persistedCommand != null && persistedCommand.trim().startsWith("{")) {
            try {
                Map<String, String> value = objectMapper.readValue(persistedCommand, STRING_MAP);
                return new DocumentWorkerCommand(
                        value.getOrDefault("command", "python t_ocr.py"),
                        Path.of(value.getOrDefault("inputs", fallbackInput.toString())),
                        Path.of(value.getOrDefault("outputDir", fallbackOutputDir.toString())),
                        value.getOrDefault("engine", "DeepDoc + VietOCR ONNX"),
                        blankToFallback(value.get("documentTypeHint"), fallbackDocumentTypeHint)
                );
            } catch (JsonProcessingException ignored) {
                // Fall through to the legacy string command parser.
            }
        }
        return new DocumentWorkerCommand(
                "python t_ocr.py",
                fallbackInput,
                fallbackOutputDir,
                "DeepDoc + VietOCR ONNX",
                fallbackDocumentTypeHint
        );
    }

    private static String blankToFallback(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
