package com.facecheckin.backend.api;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.cors.CorsUtils;

public class ApiException extends RuntimeException {

    public final HttpStatus status;
    public final String code;
    public final String field;
    final Integer retryAfter;

    public ApiException(HttpStatus status, String code, String message, String field) {
        this(status, code, message, field, null);
    }

    public ApiException(HttpStatus status, String code, String message, String field, Integer retryAfter) {
        super(message);
        this.status = status;
        this.code = code;
        this.field = field;
        this.retryAfter = retryAfter;
    }

    public static ApiException invalid(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT", message, field);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", message, null);
    }

    public static void requireSameOrigin(HttpServletRequest request) {
        if (CorsUtils.isCorsRequest(request)) {
            throw forbidden("请从本站提交操作。");
        }
    }

    public static ApiException rateLimited() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "请求过于频繁，请稍后重试。", null, 1);
    }

    public static ApiException faceServiceUnavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "FACE_SERVICE_UNAVAILABLE",
                "识别服务暂不可用，请稍后重试。", null);
    }

    public static ApiException noFace() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "NO_FACE", "没有检测到人脸，请正对镜头重拍。", "photo");
    }
}
