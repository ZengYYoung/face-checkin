package com.facecheckin.backend.face;

import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import com.facecheckin.backend.api.ApiException;
import com.huaweicloud.sdk.core.auth.BasicCredentials;
import com.huaweicloud.sdk.core.exception.ConnectionException;
import com.huaweicloud.sdk.core.exception.RequestTimeoutException;
import com.huaweicloud.sdk.core.exception.ServiceResponseException;
import com.huaweicloud.sdk.core.http.HttpConfig;
import com.huaweicloud.sdk.frs.v2.FrsClient;
import com.huaweicloud.sdk.frs.v2.model.AddFacesBase64Req;
import com.huaweicloud.sdk.frs.v2.model.AddFacesByBase64Request;
import com.huaweicloud.sdk.frs.v2.model.DeleteFaceByExternalImageIdRequest;
import com.huaweicloud.sdk.frs.v2.model.DeleteFaceByFaceIdRequest;
import com.huaweicloud.sdk.frs.v2.model.DetectFaceByBase64Request;
import com.huaweicloud.sdk.frs.v2.model.FaceDetectBase64Req;
import com.huaweicloud.sdk.frs.v2.model.FaceSearchBase64Req;
import com.huaweicloud.sdk.frs.v2.model.SearchFaceByBase64Request;
import com.huaweicloud.sdk.frs.v2.region.FrsRegion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

@Component
@ConditionalOnProperty(name = "face-checkin.frs.enabled", havingValue = "true")
class HuaweiFaceRecognition implements FaceRecognition {

    private static final Logger log = LoggerFactory.getLogger(HuaweiFaceRecognition.class);
    private static final Set<String> FACE_ALREADY_REMOVED = Set.of("FRS.0401", "FRS.0403");

    private final FrsClient client;
    private final String faceSetName;

    HuaweiFaceRecognition(
            @Value("${face-checkin.frs.region}") String region,
            @Value("${face-checkin.frs.project-id}") String projectId,
            @Value("${face-checkin.frs.face-set-name}") String faceSetName,
            @Value("${face-checkin.frs.ak}") String accessKey,
            @Value("${face-checkin.frs.sk}") String secretKey) {
        Assert.hasText(region, "FRS_REGION is required");
        Assert.hasText(projectId, "FRS_PROJECT_ID is required");
        Assert.hasText(faceSetName, "FRS_FACE_SET_NAME is required");
        Assert.hasText(accessKey, "HUAWEICLOUD_SDK_AK is required");
        Assert.hasText(secretKey, "HUAWEICLOUD_SDK_SK is required");
        this.faceSetName = faceSetName;
        this.client = FrsClient.newBuilder()
                .withRegion(FrsRegion.valueOf(region))
                .withCredential(new BasicCredentials().withProjectId(projectId).withAk(accessKey).withSk(secretKey))
                .withHttpConfig(HttpConfig.getDefaultHttpConfig().withConnectionTimeout(3).withReadTimeout(6))
                .build();
    }

    @Override
    public int countFaces(byte[] photo) {
        var body = new FaceDetectBase64Req().withImageBase64(Base64.getEncoder().encodeToString(photo));
        var response = call(() -> client.detectFaceByBase64(new DetectFaceByBase64Request().withBody(body)));
        if (response.getFaces() == null) {
            throw ApiException.faceServiceUnavailable();
        }
        return response.getFaces().size();
    }

    @Override
    public String addFace(byte[] photo, String externalImageId) {
        var body = new AddFacesBase64Req()
                .withImageBase64(Base64.getEncoder().encodeToString(photo))
                .withExternalImageId(externalImageId);
        var request = new AddFacesByBase64Request().withFaceSetName(faceSetName).withBody(body);
        var faces = call(() -> client.addFacesByBase64(request)).getFaces();
        if (faces == null || faces.size() != 1 || faces.get(0).getFaceId() == null
                || faces.get(0).getFaceId().isBlank()) {
            throw ApiException.faceServiceUnavailable();
        }
        return faces.get(0).getFaceId();
    }

    @Override
    public void removeImage(String externalImageId) {
        var request = new DeleteFaceByExternalImageIdRequest()
                .withFaceSetName(faceSetName)
                .withExternalImageId(externalImageId);
        delete(() -> client.deleteFaceByExternalImageId(request));
    }

    @Override
    public void removeFace(String faceId) {
        var request = new DeleteFaceByFaceIdRequest().withFaceSetName(faceSetName).withFaceId(faceId);
        delete(() -> client.deleteFaceByFaceId(request));
    }

    @Override
    public List<Match> search(byte[] photo, int limit, double threshold) {
        var body = new FaceSearchBase64Req()
                .withImageBase64(Base64.getEncoder().encodeToString(photo))
                .withTopN(limit).withThreshold(threshold);
        var request = new SearchFaceByBase64Request().withFaceSetName(faceSetName).withBody(body);
        var faces = call(() -> client.searchFaceByBase64(request)).getFaces();
        if (faces == null) {
            throw ApiException.faceServiceUnavailable();
        }
        return faces.stream().map(face -> {
            Double similarity = face.getSimilarity();
            if (face.getFaceId() == null || face.getFaceId().isBlank() || similarity == null
                    || !Double.isFinite(similarity) || similarity < 0 || similarity > 1) {
                throw ApiException.faceServiceUnavailable();
            }
            return new Match(face.getFaceId(), similarity);
        }).toList();
    }

    private static void delete(Supplier<?> operation) {
        call(() -> {
            try {
                return operation.get();
            } catch (ServiceResponseException failure) {
                if (failure.getErrorCode() != null && FACE_ALREADY_REMOVED.contains(failure.getErrorCode())) {
                    return null;
                }
                throw failure;
            }
        });
    }

    private static <T> T call(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (ServiceResponseException failure) {
            String code = failure.getErrorCode();
            if (failure.getHttpStatusCode() == 429 || "FRS.0033".equals(code)) {
                throw ApiException.rateLimited();
            }
            if ("FRS.0304".equals(code) || "FRS.0404".equals(code)) {
                throw ApiException.noFace();
            }
            log.warn("FRS returned HTTP {} with code {}", failure.getHttpStatusCode(), code);
            throw ApiException.faceServiceUnavailable();
        } catch (ConnectionException | RequestTimeoutException failure) {
            log.warn("FRS request failed: {}", failure.getClass().getSimpleName());
            throw ApiException.faceServiceUnavailable();
        }
    }
}
