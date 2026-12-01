package com.facecheckin.backend.registration;

import org.springframework.http.HttpStatus;

final class RegistrationException extends RuntimeException {

    final HttpStatus status;
    final String code;
    final String field;

    RegistrationException(HttpStatus status, String code, String message, String field) {
        super(message);
        this.status = status;
        this.code = code;
        this.field = field;
    }

    static RegistrationException faceServiceUnavailable() {
        return new RegistrationException(HttpStatus.SERVICE_UNAVAILABLE, "FACE_SERVICE_UNAVAILABLE",
                "识别服务暂不可用，请稍后重试。", null);
    }

    static RegistrationException duplicateStudent() {
        return new RegistrationException(HttpStatus.CONFLICT, "STUDENT_NO_TAKEN", "该学号已注册。", "studentNo");
    }
}
