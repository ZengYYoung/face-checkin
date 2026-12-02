package com.facecheckin.backend.api;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import com.facecheckin.backend.face.FacePhoto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@RestControllerAdvice
class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Map<String, String>> apiFailure(ApiException error) {
        return error(error.status, error.code, error.getMessage(), error.field, error.retryAfter);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Map<String, String>> tooLarge() {
        return apiFailure(FacePhoto.tooLarge());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<Map<String, String>> unsupportedMedia() {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "请检查请求的数据格式。", null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> invalidBody() {
        return error(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT", "无法读取请求内容。", null);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<Map<String, String>> missingField(MissingServletRequestParameterException error) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT", "请补齐请求字段。", error.getParameterName());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    ResponseEntity<Map<String, String>> missingPart(MissingServletRequestPartException error) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT", "请补齐上传内容。", error.getRequestPartName());
    }

    @ExceptionHandler(MultipartException.class)
    ResponseEntity<Map<String, String>> invalidForm() {
        return error(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT", "无法读取上传表单。", null);
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class, IOException.class})
    ResponseEntity<Map<String, String>> storageFailure(Exception failure) {
        log.error("Could not complete request: {}", failure.getClass().getSimpleName());
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "系统异常，请稍后重试。", null);
    }

    private static ResponseEntity<Map<String, String>> error(
            HttpStatus status, String code, String message, String field) {
        return error(status, code, message, field, null);
    }

    private static ResponseEntity<Map<String, String>> error(
            HttpStatus status, String code, String message, String field, Integer retryAfter) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        if (field != null) {
            body.put("field", field);
        }
        var response = ResponseEntity.status(status).cacheControl(CacheControl.noStore());
        if (retryAfter != null) {
            response.header(HttpHeaders.RETRY_AFTER, retryAfter.toString());
        }
        return response.body(body);
    }
}
