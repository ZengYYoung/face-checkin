package com.facecheckin.backend.registration;

import com.facecheckin.backend.api.ApiException;
import org.springframework.http.HttpStatus;

final class RegistrationException extends ApiException {

    RegistrationException(HttpStatus status, String code, String message, String field) {
        super(status, code, message, field);
    }

    static RegistrationException faceServiceUnavailable() {
        return new RegistrationException(HttpStatus.SERVICE_UNAVAILABLE, "FACE_SERVICE_UNAVAILABLE",
                "识别服务暂不可用，请稍后重试。", null);
    }

    static RegistrationException duplicateStudent() {
        return new RegistrationException(HttpStatus.CONFLICT, "STUDENT_NO_TAKEN", "该学号已注册。", "studentNo");
    }
}
