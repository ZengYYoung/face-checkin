package com.facecheckin.backend.account;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

import com.facecheckin.backend.api.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class FacePhotoController {

    private final SessionService sessions;
    private final AccountMapper accounts;
    private final Path photoDirectory;

    FacePhotoController(SessionService sessions, AccountMapper accounts,
            @Value("${face-checkin.photo-directory}") String photoDirectory) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.photoDirectory = Path.of(photoDirectory).toAbsolutePath().normalize();
    }

    @GetMapping("/api/v1/users/{userId}/face-photo")
    ResponseEntity<Resource> read(@PathVariable String userId, HttpServletRequest request) throws IOException {
        var viewer = sessions.requireAccount(request);
        var target = viewer;
        if (!viewer.id().equals(userId)) {
            if (!"ADMIN".equals(viewer.role())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "没有权限查看这张标准照。", null);
            }
            target = accounts.findAccount(userId);
            if (target == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "未找到这名学生。", null);
            }
        }

        String name = target.photoPath();
        if (name == null || !name.matches("[0-9a-f-]{36}\\.(jpg|png)")) {
            throw photoNotFound();
        }
        Path file;
        long size;
        try {
            Path root = photoDirectory.toRealPath();
            file = root.resolve(name).toRealPath();
            if (!file.startsWith(root) || !Files.isRegularFile(file)) {
                throw photoNotFound();
            }
            size = Files.size(file);
        } catch (NoSuchFileException missing) {
            throw photoNotFound();
        }

        MediaType type = name.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(type)
                .contentLength(size).body(new FileSystemResource(file));
    }

    private static ApiException photoNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "尚未录入标准照。", null);
    }
}
