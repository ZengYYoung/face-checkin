package com.facecheckin.backend.face;

import java.util.List;

public interface FaceRecognition {

    int countFaces(byte[] photo);

    String addFace(byte[] photo, String externalImageId);

    void removeImage(String externalImageId);

    void removeFace(String faceId);

    List<Match> search(byte[] photo, int limit, double threshold);

    record Match(String faceId, double similarity) {}
}
