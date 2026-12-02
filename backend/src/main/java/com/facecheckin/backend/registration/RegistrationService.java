package com.facecheckin.backend.registration;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.facecheckin.backend.account.UserResponse;
import com.facecheckin.backend.api.ApiException;
import com.facecheckin.backend.api.PageRequest;
import com.facecheckin.backend.face.FacePhoto;
import com.facecheckin.backend.face.PhotoStorage;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
class RegistrationService {

    private static final String PASSWORD_SCHEME = "pbkdf2@SpringSecurity_v5_8";

    private final RegistrationMapper mapper;
    private final TransactionTemplate transaction;
    private final PhotoStorage photos;
    private final PasswordEncoder passwordEncoder = new DelegatingPasswordEncoder(PASSWORD_SCHEME,
            Map.of(PASSWORD_SCHEME, Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8()));

    RegistrationService(RegistrationMapper mapper, TransactionTemplate transaction, PhotoStorage photos) {
        this.mapper = mapper;
        this.transaction = transaction;
        this.photos = photos;
    }

    UserResponse register(String studentNo, String name, String password, List<MultipartFile> uploads)
            throws IOException {
        String trimmedName = name.strip();
        validateFields(studentNo, trimmedName, password);
        if (mapper.studentExists(studentNo)) {
            throw duplicateStudent();
        }

        var photo = FacePhoto.read(uploads);
        String id = UUID.randomUUID().toString();
        String passwordHash = passwordEncoder.encode(password);
        var prepared = photos.prepare(photo);
        try {
            transaction.executeWithoutResult(status -> {
                try {
                    mapper.insertStudent(id, studentNo, trimmedName, passwordHash);
                } catch (DuplicateKeyException failure) {
                    throw duplicateStudent();
                }
                photos.insert(id, prepared);
            });
        } catch (RuntimeException failure) {
            photos.abandon(prepared);
            throw failure;
        }
        return new UserResponse(id, studentNo, trimmedName, "STUDENT", true);
    }

    private static void validateFields(String studentNo, String name, String password) {
        PageRequest.validateStudentNo(studentNo);
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 64) {
            throw ApiException.invalid("name", "请输入 1 至 64 个字符的姓名。");
        }
        int passwordLength = password.codePointCount(0, password.length());
        if (passwordLength < 8 || passwordLength > 64) {
            throw ApiException.invalid("password", "请输入 8 至 64 个字符的密码。");
        }
    }

    private static ApiException duplicateStudent() {
        return new ApiException(HttpStatus.CONFLICT, "STUDENT_NO_TAKEN", "该学号已注册。", "studentNo");
    }
}
