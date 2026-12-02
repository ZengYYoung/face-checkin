package com.facecheckin.backend.face;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;

import com.facecheckin.backend.api.ApiException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

@Service
public class FaceRecognitionService {

    private final ObjectProvider<FaceRecognition> provider;
    private final CallLimit detection;
    private final CallLimit search;

    FaceRecognitionService(ObjectProvider<FaceRecognition> provider,
            @Value("${face-checkin.frs.detect-qps}") int detectQps,
            @Value("${face-checkin.frs.search-qps}") int searchQps) {
        this.provider = provider;
        this.detection = new CallLimit(detectQps);
        this.search = new CallLimit(searchQps);
    }

    public void requireSingleFace(byte[] photo) {
        FaceRecognition recognition = client();
        detection.take();
        int count = recognition.countFaces(photo);
        if (count == 0) {
            throw ApiException.noFace();
        }
        if (count != 1) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "MULTIPLE_FACES",
                    "检测到多张人脸，请拍摄单人照。", "photo");
        }
    }

    public List<FaceRecognition.Match> search(byte[] photo, int limit, double threshold) {
        FaceRecognition recognition = client();
        search.take();
        return recognition.search(photo, limit, threshold);
    }

    FaceRecognition client() {
        FaceRecognition recognition = provider.getIfAvailable();
        if (recognition == null) {
            throw ApiException.faceServiceUnavailable();
        }
        return recognition;
    }

    private static final class CallLimit {

        private static final long WINDOW = Duration.ofSeconds(1).toNanos();

        private final int quota;
        private final ArrayDeque<Long> starts = new ArrayDeque<>();

        CallLimit(int quota) {
            Assert.isTrue(quota > 0, "FRS call quotas must be positive");
            this.quota = quota;
        }

        synchronized void take() {
            long now = System.nanoTime();
            while (!starts.isEmpty() && now - starts.getFirst() >= WINDOW) {
                starts.removeFirst();
            }
            if (starts.size() == quota) {
                throw ApiException.rateLimited();
            }
            starts.addLast(now);
        }
    }
}
