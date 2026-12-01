package com.facecheckin.backend.registration;

import java.util.Base64;
import java.util.function.Supplier;

import com.huaweicloud.sdk.core.auth.BasicCredentials;
import com.huaweicloud.sdk.core.exception.ConnectionException;
import com.huaweicloud.sdk.core.exception.RequestTimeoutException;
import com.huaweicloud.sdk.core.exception.ServiceResponseException;
import com.huaweicloud.sdk.core.http.HttpConfig;
import com.huaweicloud.sdk.frs.v2.FrsClient;
import com.huaweicloud.sdk.frs.v2.model.AddFacesBase64Req;
import com.huaweicloud.sdk.frs.v2.model.AddFacesByBase64Request;
import com.huaweicloud.sdk.frs.v2.model.DeleteFaceByExternalImageIdRequest;
import com.huaweicloud.sdk.frs.v2.model.DetectFaceByBase64Request;
import com.huaweicloud.sdk.frs.v2.model.FaceDetectBase64Req;
import com.huaweicloud.sdk.frs.v2.region.FrsRegion;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

@Component
@ConditionalOnProperty(name = "face-checkin.frs.enabled", havingValue = "true")
class HuaweiFaceEnrollment implements FaceEnrollment {

    private final FrsClient client;
    private final String faceSetName;

    HuaweiFaceEnrollment(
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
            throw RegistrationException.faceServiceUnavailable();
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
            throw RegistrationException.faceServiceUnavailable();
        }
        return faces.get(0).getFaceId();
    }

    @Override
    public void removeImage(String externalImageId) {
        var request = new DeleteFaceByExternalImageIdRequest()
                .withFaceSetName(faceSetName)
                .withExternalImageId(externalImageId);
        call(() -> client.deleteFaceByExternalImageId(request));
    }

    private static <T> T call(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (ConnectionException | RequestTimeoutException | ServiceResponseException failure) {
            throw RegistrationException.faceServiceUnavailable();
        }
    }
}
