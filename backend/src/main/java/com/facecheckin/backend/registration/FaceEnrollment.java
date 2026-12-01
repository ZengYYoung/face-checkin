package com.facecheckin.backend.registration;

interface FaceEnrollment {

    int countFaces(byte[] photo);

    String addFace(byte[] photo, String externalImageId);

    void removeImage(String externalImageId);
}
