package com.eddie.ocr.infrastructure.extraction;

import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.domain.OcrFieldResult;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class FieldExtractionService {

    private final List<FieldExtractor> extractors;

    public FieldExtractionService(List<FieldExtractor> extractors) {
        this.extractors = extractors;
    }

    public Map<String, OcrFieldResult> extract(OcrDocumentType documentType, String fullText, OcrQrResult qrResult) {
        return extractors.stream()
                .filter(extractor -> extractor.supports(documentType))
                .findFirst()
                .map(extractor -> extractor.extract(fullText, qrResult))
                .orElse(Map.of());
    }
}
