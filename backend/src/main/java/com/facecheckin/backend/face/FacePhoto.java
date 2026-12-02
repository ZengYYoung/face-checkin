package com.facecheckin.backend.face;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

import com.facecheckin.backend.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

public record FacePhoto(byte[] original, byte[] forFrs, String extension) {

    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final int MAX_FRS_DIMENSION = 4095;

    public static FacePhoto read(List<MultipartFile> photos) throws IOException {
        if (photos.size() != 1) {
            throw ApiException.invalid("photo", "请上传一张照片。");
        }
        MultipartFile upload = photos.get(0);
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
                    return new FacePhoto(original, original, extension);
                }

                var resized = new ByteArrayOutputStream();
                if (!ImageIO.write(decoded, extension, resized)) {
                    throw invalidImage();
                }
                if (resized.size() > MAX_BYTES) {
                    throw tooLarge();
                }
                return new FacePhoto(original, resized.toByteArray(), extension);
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException failure) {
            throw invalidImage();
        }
    }

    static ApiException invalidImage() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_IMAGE",
                "无法读取照片，请重新拍摄或选择。", "photo");
    }

    public static ApiException tooLarge() {
        return new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "PHOTO_TOO_LARGE",
                "照片超过 5 MiB，请压缩后重试。", "photo");
    }

    static ApiException unsupportedFormat() {
        return new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "请选择 JPEG 或 PNG 照片。", "photo");
    }
}
