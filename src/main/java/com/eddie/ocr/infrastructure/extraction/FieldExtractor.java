package com.eddie.ocr.infrastructure.extraction;

import com.eddie.ocr.domain.OcrDocumentType;
import com.eddie.ocr.domain.OcrFieldResult;
import com.eddie.ocr.infrastructure.qr.OcrQrResult;
import java.util.Map;

public interface FieldExtractor {

    boolean supports(OcrDocumentType documentType);

    Map<String, OcrFieldResult> extract(String fullText, OcrQrResult qrResult);
}
