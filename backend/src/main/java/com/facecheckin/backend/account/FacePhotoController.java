package com.facecheckin.backend.account;

import java.io.IOException;
import java.net.URI;
import java.util.List;

import com.facecheckin.backend.api.ApiException;
import com.facecheckin.backend.face.FacePhoto;
import com.facecheckin.backend.face.PhotoStorage;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/users/{userId}/face-photo")
class FacePhotoController {

    private final SessionService sessions;
    private final AccountMapper accounts;
    private final PhotoStorage photos;

    FacePhotoController(SessionService sessions, AccountMapper accounts, PhotoStorage photos) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.photos = photos;
    }

    @GetMapping
    ResponseEntity<byte[]> read(@PathVariable String userId, HttpServletRequest request) throws IOException {
        requireAccess(userId, request);
        var photo = photos.read(userId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(photo.type()).body(photo.bytes());
    }

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<Void> put(@PathVariable String userId, @RequestParam("photo") List<MultipartFile> uploads,
            HttpServletRequest request) throws IOException {
        requireAccess(userId, request);
        ApiException.requireSameOrigin(request);
        if (photos.replace(userId, FacePhoto.read(uploads))) {
            return ResponseEntity.created(URI.create("/api/v1/users/" + userId + "/face-photo"))
                    .cacheControl(CacheControl.noStore()).build();
        }
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @DeleteMapping
    ResponseEntity<Void> delete(@PathVariable String userId, HttpServletRequest request) {
        requireAccess(userId, request);
        ApiException.requireSameOrigin(request);
        photos.remove(userId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    private void requireAccess(String userId, HttpServletRequest request) {
        var viewer = sessions.requireUser(request);
        if (viewer.id().equals(userId)) {
            return;
        }
        if (!viewer.administrator()) {
            throw ApiException.forbidden("没有权限操作这张标准照。");
        }
        if (accounts.findAccount(userId) == null) {
            throw PhotoStorage.userNotFound();
        }
    }
}
