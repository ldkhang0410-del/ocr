package com.eddie.ocr.api;

import com.eddie.ocr.api.dto.ErrorResponse;
import com.eddie.ocr.domain.OcrErrorCode;
import com.eddie.ocr.domain.OcrException;
import java.time.OffsetDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class OcrExceptionHandler {

    @ExceptionHandler(OcrException.class)
    public ResponseEntity<ErrorResponse> handleOcrException(OcrException ex) {
        HttpStatus status = switch (ex.getCode()) {
            case JOB_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case JOB_NOT_COMPLETED -> HttpStatus.CONFLICT;
            case FILE_TOO_LARGE, UNSUPPORTED_FILE_TYPE, EMPTY_FILE -> HttpStatus.BAD_REQUEST;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status)
                .body(new ErrorResponse(ex.getCode(), ex.getMessage(), OffsetDateTime.now()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUpload(MaxUploadSizeExceededException ex) {
        return ResponseEntity.badRequest()
                .body(new ErrorResponse(OcrErrorCode.FILE_TOO_LARGE, "Multipart request exceeds configured limit", OffsetDateTime.now()));
    }
}
