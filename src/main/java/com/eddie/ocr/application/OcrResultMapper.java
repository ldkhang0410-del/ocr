package com.eddie.ocr.application;

import com.eddie.ocr.api.dto.OcrEngineDto;
import com.eddie.ocr.api.dto.OcrFieldDto;
import com.eddie.ocr.api.dto.OcrJobResultResponse;
import com.eddie.ocr.api.dto.OcrQrDto;
import com.eddie.ocr.api.dto.OcrQualityDto;
import com.eddie.ocr.api.dto.OcrTextDto;
import com.eddie.ocr.domain.OcrFieldResult;
import com.eddie.ocr.domain.OcrJobResult;
import com.eddie.ocr.domain.OcrJobStatus;
import com.eddie.ocr.domain.OcrWarningCode;
import com.eddie.ocr.infrastructure.persistence.OcrJobResultEntity;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class OcrResultMapper {

    private static final TypeReference<Map<String, String>> STRING_MAP = new TypeReference<>() {
    };
    private static final TypeReference<Map<String, OcrFieldDto>> FIELD_MAP = new TypeReference<>() {
    };
    private static final TypeReference<Map<String, Object>> OBJECT_MAP = new TypeReference<>() {
    };
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    public OcrResultMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public OcrJobResultEntity toEntity(OcrJobResult result) {
        OcrJobResultEntity entity = new OcrJobResultEntity();
        entity.setJobId(result.jobId());
        entity.setDocumentType(result.documentType());
        entity.setEnginePrimary(result.enginePrimary());
        entity.setEngineFallback(result.engineFallback());
        entity.setRuntime(result.runtime());
        entity.setQrFound(Boolean.TRUE.equals(result.qr().get("found")));
        entity.setQrRaw((String) result.qr().get("raw"));
        entity.setQrParsedJson(write(result.qr().getOrDefault("parsed", Map.of())));
        entity.setFullText(result.fullText());
        entity.setConfidence(result.confidence());
        entity.setFieldsJson(write(result.fields()));
        entity.setQualityJson(write(result.quality()));
        entity.setWarningsJson(write(result.warnings().stream().map(Enum::name).toList()));
        entity.setProcessingTimeMs(result.processingTimeMs());
        return entity;
    }

    public OcrJobResultResponse toResponse(OcrJobResultEntity entity) {
        Map<String, Object> quality = read(entity.getQualityJson(), OBJECT_MAP, Map.of());
        Map<String, String> qrParsed = read(entity.getQrParsedJson(), STRING_MAP, Map.of());
        Map<String, OcrFieldDto> fields = read(entity.getFieldsJson(), FIELD_MAP, Map.of());
        List<String> warnings = read(entity.getWarningsJson(), STRING_LIST, List.of());
        return new OcrJobResultResponse(
                entity.getJobId(),
                OcrJobStatus.DONE,
                entity.getDocumentType(),
                new OcrEngineDto(entity.getEnginePrimary(), entity.getEngineFallback(), entity.getRuntime()),
                new OcrQualityDto(
                        asDouble(quality.get("blurScore")),
                        asDouble(quality.get("brightness")),
                        asDouble(quality.get("skewAngle")),
                        Boolean.TRUE.equals(quality.get("acceptable"))
                ),
                new OcrQrDto(entity.isQrFound(), entity.getQrRaw(), qrParsed),
                new OcrTextDto(entity.getFullText(), entity.getConfidence()),
                fields,
                warnings,
                entity.getProcessingTimeMs()
        );
    }

    public Map<String, OcrFieldDto> toFieldDtos(Map<String, OcrFieldResult> fields) {
        return fields.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> new OcrFieldDto(
                                entry.getValue().value(),
                                entry.getValue().confidence(),
                                entry.getValue().source(),
                                entry.getValue().rawValue()
                        )
                ));
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize OCR result JSON", ex);
        }
    }

    private <T> T read(String value, TypeReference<T> type, T fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return objectMapper.readValue(value, type);
        } catch (JsonProcessingException ex) {
            return fallback;
        }
    }

    private double asDouble(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return 0.0;
    }
}
