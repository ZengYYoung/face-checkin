package com.facecheckin.backend.registration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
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

    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);
    private static final String PASSWORD_SCHEME = "pbkdf2@SpringSecurity_v5_8";

    private final RegistrationMapper mapper;
    private final TransactionTemplate transaction;
    private final ObjectProvider<FaceEnrollment> enrollmentProvider;
    private final Path photoDirectory;
    private final PasswordEncoder passwordEncoder = new DelegatingPasswordEncoder(PASSWORD_SCHEME,
            Map.of(PASSWORD_SCHEME, Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8()));

    RegistrationService(RegistrationMapper mapper, TransactionTemplate transaction,
            ObjectProvider<FaceEnrollment> enrollmentProvider,
            @Value("${face-checkin.photo-directory}") String photoDirectory) {
        this.mapper = mapper;
        this.transaction = transaction;
        this.enrollmentProvider = enrollmentProvider;
        this.photoDirectory = Path.of(photoDirectory).toAbsolutePath().normalize();
    }

    RegistrationResult register(String studentNo, String name, String password, MultipartFile upload)
            throws IOException {
        String trimmedName = name.strip();
        validateFields(studentNo, trimmedName, password);
        if (mapper.studentExists(studentNo)) {
            throw RegistrationException.duplicateStudent();
        }

        RegistrationPhoto photo = RegistrationPhoto.read(upload);
        FaceEnrollment enrollment = enrollmentProvider.getIfAvailable();
        if (enrollment == null) {
            throw RegistrationException.faceServiceUnavailable();
        }
        int faceCount = enrollment.countFaces(photo.forFrs());
        if (faceCount == 0) {
            throw new RegistrationException(HttpStatus.UNPROCESSABLE_ENTITY, "NO_FACE",
                    "没有检测到人脸，请正对镜头重拍。", "photo");
        }
        if (faceCount > 1) {
            throw new RegistrationException(HttpStatus.UNPROCESSABLE_ENTITY, "MULTIPLE_FACES",
                    "检测到多张人脸，请拍摄单人照。", "photo");
        }

        String id = UUID.randomUUID().toString();
        String fileName = id + "." + photo.extension();
        String passwordHash = passwordEncoder.encode(password);
        Files.createDirectories(photoDirectory);
        Path file = photoDirectory.resolve(fileName);
        boolean fileCreated = false;
        try {
            String faceId = enrollment.addFace(photo.forFrs(), id);
            Files.createFile(file);
            fileCreated = true;
            Files.write(file, photo.original());
            transaction.executeWithoutResult(status -> {
                try {
                    mapper.insertStudent(id, studentNo, trimmedName, passwordHash);
                } catch (DuplicateKeyException failure) {
                    throw RegistrationException.duplicateStudent();
                }
                mapper.insertPhoto(id, faceId, fileName);
            });
        } catch (IOException | RuntimeException failure) {
            cleanUp(enrollment, id, fileCreated ? file : null);
            throw failure;
        }
        return new RegistrationResult(id, studentNo, trimmedName, "STUDENT", true);
    }

    private static void validateFields(String studentNo, String name, String password) {
        if (!studentNo.matches("[0-9]{1,32}")) {
            throw new RegistrationException(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT",
                    "请输入 1 至 32 位数字学号。", "studentNo");
        }
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 64) {
            throw new RegistrationException(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT",
                    "请输入 1 至 64 个字符的姓名。", "name");
        }
        int passwordLength = password.codePointCount(0, password.length());
        if (passwordLength < 8 || passwordLength > 64) {
            throw new RegistrationException(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT",
                    "请输入 8 至 64 个字符的密码。", "password");
        }
    }

    private static void cleanUp(FaceEnrollment enrollment, String id, Path file) {
        if (file != null) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException failure) {
                log.warn("Could not remove the standard photo for registration {}", id);
            }
        }
        try {
            enrollment.removeImage(id);
        } catch (RuntimeException failure) {
            log.warn("Could not clear FRS enrollment with external image ID {}", id);
        }
    }

    record RegistrationResult(String id, String studentNo, String name, String role, boolean hasFacePhoto) {}
}
