package com.camerachain.service;

import com.camerachain.entity.ReviewMediaType;
import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.Map;
import java.util.UUID;

/** Upload lên Cloudinary; nếu chưa cấu hình thì lưu vào thư mục trên máy. */
@Service
public class FileStorageService {
    public record StoredFile(String url, ReviewMediaType type) {}

    private static final Map<String, String> IMAGES = Map.of(
            "image/jpeg", ".jpg", "image/png", ".png", "image/webp", ".webp", "image/gif", ".gif");
    private static final Map<String, String> VIDEOS = Map.of("video/mp4", ".mp4", "video/webm", ".webm");
    private static final long MAX_IMAGE = 5L * 1024 * 1024;
    private static final long MAX_VIDEO = 20L * 1024 * 1024;

    private final Cloudinary cloudinary;
    private final boolean useCloudinary;
    private final Path uploadDir;

    public FileStorageService(Cloudinary cloudinary,
                              @Value("${app.cloudinary.cloud-name}") String cloudName,
                              @Value("${app.upload.dir}") String uploadDir) {
        this.cloudinary = cloudinary;
        this.useCloudinary = !cloudName.isBlank();
        this.uploadDir = Path.of(uploadDir);
    }

    public StoredFile upload(MultipartFile file, String folder, boolean allowVideo) {
        String type = file.getContentType() == null ? "" : file.getContentType();
        boolean image = IMAGES.containsKey(type);
        boolean video = allowVideo && VIDEOS.containsKey(type);
        if (!image && !video) {
            throw new BusinessException("Chỉ nhận ảnh JPG/PNG/WEBP/GIF" + (allowVideo ? " hoặc video MP4/WEBM." : "."));
        }
        if (file.getSize() > (image ? MAX_IMAGE : MAX_VIDEO)) {
            throw new BusinessException("File quá lớn (ảnh tối đa 5MB, video tối đa 20MB).");
        }
        ReviewMediaType mediaType = image ? ReviewMediaType.IMAGE : ReviewMediaType.VIDEO;
        try {
            if (useCloudinary) {
                Map<?, ?> result = cloudinary.uploader().upload(file.getBytes(),
                        ObjectUtils.asMap("folder", "camera-chain/" + folder,
                                "resource_type", image ? "image" : "video"));
                return new StoredFile((String) result.get("secure_url"), mediaType);
            }
            Path dir = uploadDir.resolve(folder);
            Files.createDirectories(dir);
            String name = UUID.randomUUID() + (image ? IMAGES.get(type) : VIDEOS.get(type));
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, dir.resolve(name));
            }
            return new StoredFile("/uploads/" + folder + "/" + name, mediaType);
        } catch (IOException | RuntimeException e) {
            throw new BusinessException("Tải file lên thất bại, vui lòng thử lại.");
        }
    }
}
