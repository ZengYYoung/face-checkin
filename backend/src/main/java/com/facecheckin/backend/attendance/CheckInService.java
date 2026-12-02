package com.facecheckin.backend.attendance;

import java.io.IOException;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.facecheckin.backend.api.ApiException;
import com.facecheckin.backend.face.FacePhoto;
import com.facecheckin.backend.face.FaceRecognition;
import com.facecheckin.backend.face.FaceRecognitionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.Assert;
import org.springframework.web.multipart.MultipartFile;

@Service
class CheckInService {

    private static final Logger log = LoggerFactory.getLogger(CheckInService.class);

    private final CheckInMapper checkIns;
    private final FaceRecognitionService recognition;
    private final CheckInCapacity capacity;
    private final TransactionTemplate transaction;
    private final double threshold;
    private final BigDecimal ambiguityGap;
    private final int searchLimit;

    CheckInService(CheckInMapper checkIns, FaceRecognitionService recognition, CheckInCapacity capacity,
            PlatformTransactionManager transactionManager,
            @Value("${face-checkin.frs.search-threshold}") double threshold,
            @Value("${face-checkin.frs.ambiguity-gap}") BigDecimal ambiguityGap,
            @Value("${face-checkin.frs.search-limit}") int searchLimit) {
        Assert.isTrue(threshold > 0 && threshold <= 1, "FRS search threshold must be in (0, 1]");
        Assert.isTrue(ambiguityGap.signum() > 0 && ambiguityGap.compareTo(BigDecimal.ONE) <= 0,
                "FRS ambiguity gap must be in (0, 1]");
        Assert.isTrue(searchLimit >= 2 && searchLimit <= 1000, "FRS search limit must be between 2 and 1000");
        this.checkIns = checkIns;
        this.recognition = recognition;
        this.capacity = capacity;
        this.transaction = new TransactionTemplate(transactionManager);
        // The next write must see the commits of requests ahead of it on the same user's row lock.
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.threshold = threshold;
        this.ambiguityGap = ambiguityGap;
        this.searchLimit = searchLimit;
    }

    Submission submit(String rawRequestId, List<MultipartFile> uploads, Instant receivedAt) throws IOException {
        String requestId = parseRequestId(rawRequestId);
        capacity.enter();
        try {
            var photo = FacePhoto.read(uploads);
            var claim = transaction.execute(status -> claimRequest(requestId, digest(photo.original())));
            if (claim.replay() != null) {
                return new Submission(claim.replay().response(), true);
            }

            try {
                var matches = capacity.submit(() -> {
                    recognition.requireSingleFace(photo.forFrs());
                    return recognition.search(photo.forFrs(), searchLimit, threshold);
                });
                var snapshot = transaction.execute(status -> finish(requestId, claim.token(), matches, receivedAt));
                return new Submission(snapshot.response(), false);
            } catch (RuntimeException failure) {
                try {
                    checkIns.release(requestId, claim.token());
                } catch (RuntimeException releaseFailure) {
                    log.warn("Check-in {} lease release failed: {}", requestId, releaseFailure.getClass().getSimpleName());
                }
                throw failure;
            }
        } finally {
            capacity.leave();
        }
    }

    private Claim claimRequest(String requestId, byte[] digest) {
        checkIns.bindRequest(requestId, digest);
        var request = checkIns.lockRequest(requestId);
        if (!MessageDigest.isEqual(request.photoDigest(), digest)) {
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_ID_CONFLICT", "照片与请求编号不符，请重新拍摄。", "requestId");
        }

        var previous = checkIns.findSnapshot(requestId);
        if (previous != null) {
            return new Claim(null, previous);
        }
        if (request.inProgress()) {
            throw processing();
        }
        String token = UUID.randomUUID().toString();
        checkIns.claim(requestId, token);
        return new Claim(token, null);
    }

    private CheckInMapper.Snapshot finish(String requestId, String token, List<FaceRecognition.Match> matches,
            Instant receivedAt) {
        var current = checkIns.lockRequest(requestId);
        if (!token.equals(current.attemptToken())) {
            throw processing();
        }
        var face = identify(matches);
        String name = checkIns.lockUser(face.userId());
        if (name == null || !face.faceId().equals(checkIns.currentFace(face.userId()))) {
            throw notRecognized();
        }

        LocalDateTime time = LocalDateTime.ofInstant(receivedAt, AttendanceDay.ZONE).truncatedTo(ChronoUnit.MICROS);
        LocalDate date = time.toLocalDate();
        var previous = checkIns.dailyTimes(face.userId(), date);
        LocalDateTime first = time;
        LocalDateTime last = null;
        if (previous != null) {
            first = time.isBefore(previous.firstAt()) ? time : previous.firstAt();
            last = time.isAfter(previous.lastAt()) ? time : previous.lastAt();
        }
        var snapshot = new CheckInMapper.Snapshot(UUID.randomUUID().toString(), mask(name), time, date, first, last);
        checkIns.insert(requestId, face.userId(), snapshot);
        checkIns.release(requestId, token);
        return snapshot;
    }

    private CheckInMapper.ActiveFace identify(List<FaceRecognition.Match> matches) {
        Map<String, Double> scores = new HashMap<>();
        for (var match : matches) {
            if (match.similarity() >= threshold) {
                scores.merge(match.faceId(), match.similarity(), Math::max);
            }
        }
        if (scores.isEmpty()) {
            throw notRecognized();
        }
        var active = checkIns.findActiveFaces(scores.keySet()).stream()
                .sorted(Comparator.comparingDouble((CheckInMapper.ActiveFace face) -> scores.get(face.faceId())).reversed())
                .toList();
        if (active.isEmpty()) {
            if (matches.size() >= searchLimit) {
                throw ApiException.faceServiceUnavailable();
            }
            throw notRecognized();
        }

        var best = active.get(0);
        double bestScore = scores.get(best.faceId());
        if (active.size() > 1 && isClose(bestScore, scores.get(active.get(1).faceId()))) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "FACE_AMBIGUOUS",
                    "无法区分相似人员，请在光线充足处正对镜头重拍。", "photo");
        }
        if (active.size() == 1 && matches.size() >= searchLimit) {
            double lastResult = matches.stream().mapToDouble(FaceRecognition.Match::similarity).min().orElseThrow();
            if (lastResult >= threshold && isClose(bestScore, lastResult)) {
                // Stale cloud records may have pushed another eligible user outside the result limit.
                throw ApiException.faceServiceUnavailable();
            }
        }
        return best;
    }

    private boolean isClose(double first, double second) {
        return BigDecimal.valueOf(first).subtract(BigDecimal.valueOf(second)).compareTo(ambiguityGap) < 0;
    }

    private static String mask(String name) {
        int length = name.codePointCount(0, name.length());
        if (length <= 1) {
            return "*";
        }
        String first = name.substring(0, name.offsetByCodePoints(0, 1));
        return length == 2 ? first + "*" : first + "*" + name.substring(name.offsetByCodePoints(0, length - 1));
    }

    private static byte[] digest(byte[] photo) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(photo);
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 must be available", failure);
        }
    }

    private static String parseRequestId(String value) {
        if (!value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) {
            throw ApiException.invalid("requestId", "打卡请求编号应为 UUID。");
        }
        return UUID.fromString(value).toString();
    }

    private static ApiException processing() {
        return new ApiException(HttpStatus.CONFLICT, "CHECK_IN_PROCESSING", "这张照片正在处理中，请稍后重试。", null, 1);
    }

    private static ApiException notRecognized() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "FACE_NOT_RECOGNIZED", "未识别到已录入人员。", "photo");
    }

    private record Claim(String token, CheckInMapper.Snapshot replay) {}

    record Submission(CheckInResult result, boolean replayed) {}
}
