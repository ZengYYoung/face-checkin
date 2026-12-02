package com.facecheckin.backend.face;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

import com.facecheckin.backend.api.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PhotoStorage {

    private static final Logger log = LoggerFactory.getLogger(PhotoStorage.class);

    private final PhotoMapper photos;
    private final FaceRecognitionService recognition;
    private final TransactionTemplate transaction;
    private final Path directory;

    PhotoStorage(PhotoMapper photos, FaceRecognitionService recognition, TransactionTemplate transaction,
            @Value("${face-checkin.photo-directory}") String directory) {
        this.photos = photos;
        this.recognition = recognition;
        this.transaction = transaction;
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    public StoredPhoto read(String userId) throws IOException {
        var mapping = photos.find(userId);
        if (mapping == null) {
            throw photoNotFound();
        }
        String name = mapping.photoPath();
        Path path = path(name);
        try {
            Path realPath = path.toRealPath();
            if (!realPath.startsWith(directory.toRealPath()) || !Files.isRegularFile(realPath)) {
                throw photoNotFound();
            }
            MediaType type = name.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
            return new StoredPhoto(Files.readAllBytes(realPath), type);
        } catch (NoSuchFileException failure) {
            throw photoNotFound();
        }
    }

    public PreparedPhoto prepare(FacePhoto photo) throws IOException {
        recognition.requireSingleFace(photo.forFrs());
        String id = UUID.randomUUID().toString();
        String filename = id + "." + photo.extension();
        photos.trackUpload(id, filename);
        try {
            String faceId = recognition.client().addFace(photo.forFrs(), id);
            Files.createDirectories(directory);
            Files.write(path(filename), photo.original(), StandardOpenOption.CREATE_NEW);
            return new PreparedPhoto(id, faceId, filename);
        } catch (IOException | RuntimeException failure) {
            expedite(id);
            throw failure;
        }
    }

    // The caller activates the upload and inserts its mapping in the same database transaction.
    public void insert(String userId, PreparedPhoto photo) {
        activate(photo);
        photos.insert(userId, photo.faceId(), photo.filename());
    }

    public boolean replace(String userId, FacePhoto photo) throws IOException {
        PreparedPhoto prepared = prepare(photo);
        try {
            return transaction.execute(status -> {
                lockUser(userId);
                var old = photos.find(userId);
                if (old == null) {
                    insert(userId, prepared);
                    return true;
                }
                activate(prepared);
                photos.update(userId, prepared.faceId(), prepared.filename());
                retire(old);
                return false;
            });
        } catch (RuntimeException failure) {
            abandon(prepared);
            throw failure;
        }
    }

    public void remove(String userId) {
        transaction.executeWithoutResult(status -> {
            lockUser(userId);
            var old = photos.find(userId);
            if (old != null) {
                photos.delete(userId);
                retire(old);
            }
        });
    }

    public void abandon(PreparedPhoto photo) {
        expedite(photo.id());
    }

    private void activate(PreparedPhoto photo) {
        if (photos.activate(photo.id()) != 1) {
            throw ApiException.faceServiceUnavailable();
        }
    }

    private void lockUser(String userId) {
        if (photos.lockUser(userId) == null) {
            throw userNotFound();
        }
    }

    private void retire(PhotoMapper.Mapping photo) {
        photos.retire(UUID.randomUUID().toString(), photo.photoPath(), photo.faceId());
    }

    private void expedite(String id) {
        try {
            photos.expedite(id);
        } catch (RuntimeException failure) {
            log.warn("Could not expedite photo cleanup {}", id);
        }
    }

    @Scheduled(fixedDelayString = "${face-checkin.photo-cleanup-interval:5000}")
    void cleanRetiredPhotos() {
        for (var task : photos.due()) {
            if (photos.claim(task.id()) == 1) {
                clean(task);
            }
        }
    }

    private void clean(PhotoMapper.Cleanup task) {
        try {
            Files.deleteIfExists(path(task.photoPath()));
            FaceRecognition frs = recognition.client();
            if (task.faceId() == null) {
                frs.removeImage(task.id());
            } else {
                frs.removeFace(task.faceId());
            }
            photos.clear(task.id());
        } catch (IOException | RuntimeException failure) {
            log.warn("Photo cleanup {} will retry: {}", task.id(), failure.getClass().getSimpleName());
        }
    }

    private Path path(String name) {
        if (!name.matches("[0-9a-f-]{36}\\.(jpg|png)")) {
            throw photoNotFound();
        }
        return directory.resolve(name);
    }

    public static ApiException userNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "未找到这名学生。", null);
    }

    private static ApiException photoNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "尚未录入标准照。", null);
    }

    public record PreparedPhoto(String id, String faceId, String filename) {}

    public record StoredPhoto(byte[] bytes, MediaType type) {}
}
