package com.facecheckin.backend.registration;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

record RegistrationPhoto(byte[] original, byte[] forFrs, String extension) {

    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final int MAX_FRS_DIMENSION = 4095;

    static RegistrationPhoto read(MultipartFile upload) throws IOException {
        if (upload.isEmpty()) {
            throw invalidImage();
        }
        if (upload.getSize() > MAX_BYTES) {
            throw tooLarge();
        }

        byte[] original = upload.getBytes();
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(original))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw invalidImage();
            }

            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName();
                String extension;
                if ("JPEG".equalsIgnoreCase(format)) {
                    extension = "jpg";
                } else if ("PNG".equalsIgnoreCase(format)) {
                    extension = "png";
                } else {
                    throw unsupportedFormat();
                }

                reader.setInput(input, true, true);
                int maxDimension = Math.max(reader.getWidth(0), reader.getHeight(0));
                if (maxDimension <= 0) {
                    throw invalidImage();
                }
                int subsampling = (maxDimension - 1) / MAX_FRS_DIMENSION + 1;
                var readParameters = reader.getDefaultReadParam();
                readParameters.setSourceSubsampling(subsampling, subsampling, 0, 0);
                var decoded = reader.read(0, readParameters);
                if (subsampling == 1) {
                    return new RegistrationPhoto(original, original, extension);
                }

                var resized = new ByteArrayOutputStream();
                if (!ImageIO.write(decoded, extension, resized)) {
                    throw invalidImage();
                }
                if (resized.size() > MAX_BYTES) {
                    throw tooLarge();
                }
                return new RegistrationPhoto(original, resized.toByteArray(), extension);
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException failure) {
            throw invalidImage();
        }
    }

    static RegistrationException invalidImage() {
        return new RegistrationException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_IMAGE",
                "无法读取照片，请重新拍摄或选择。", "photo");
    }

    static RegistrationException tooLarge() {
        return new RegistrationException(HttpStatus.PAYLOAD_TOO_LARGE, "PHOTO_TOO_LARGE",
                "照片超过 5 MiB，请压缩后重试。", "photo");
    }

    static RegistrationException unsupportedFormat() {
        return new RegistrationException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "请选择 JPEG 或 PNG 照片。", "photo");
    }
}
