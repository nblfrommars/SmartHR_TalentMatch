package com.hr.user.cv.service.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.hr.user.cv.enums.ApplicationStatus;
import com.hr.user.cv.repository.CVProfileRepository;
import com.hr.user.cv.repository.JobApplicationRepository;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import com.hr.user.cv.dto.response.AttachmentResponse;
import com.hr.user.cv.dto.response.AttachmentUrlResponse;
import com.hr.user.cv.entity.Attachment;
import com.hr.user.cv.repository.AttachmentRepository;
import com.hr.user.cv.service.AttachmentService;

import io.minio.BucketExistsArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.http.Method;

@Service
public class AttachmentServiceImpl implements AttachmentService {

    private static final Logger log = LoggerFactory.getLogger(AttachmentServiceImpl.class);

    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024;
    private static final int URL_EXPIRY_SECONDS = 300;

    private final MinioClient minioClient;
    private final MinioClient publicMinioClient;
    private final JobApplicationRepository applicationRepository;
    private final CVProfileRepository cvProfileRepository;
    private final AttachmentRepository attachmentRepository;

    @Value("${minio.bucket}")
    private String bucket;

    public AttachmentServiceImpl(
            @Qualifier("minioClient") MinioClient minioClient,
            @Qualifier("publicMinioClient") MinioClient publicMinioClient,
            AttachmentRepository attachmentRepository,
            JobApplicationRepository applicationRepository,
            CVProfileRepository cvProfileRepository) {
        this.minioClient = minioClient;
        this.publicMinioClient = publicMinioClient;
        this.attachmentRepository = attachmentRepository;
        this.applicationRepository = applicationRepository;
        this.cvProfileRepository = cvProfileRepository;
    }

    @Override
    @Transactional
    public AttachmentResponse upload(UUID userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is required");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File size must not exceed 5 MB");
        }

        UUID attachmentId = UUID.randomUUID();
        String filename = file.getOriginalFilename() == null ? "attachment" : file.getOriginalFilename();
        // Content-Type do server quyết định theo nội dung file, không tin giá trị client gửi
        FileKind kind = FileKind.detect(filename, readHeader(file));
        if (kind == null) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "Only PDF, DOCX, PNG, JPEG or WEBP files are allowed");
        }
        String objectKey = userId + "/" + attachmentId + "/" + sanitize(filename);
        ensureBucket();
        try {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .stream(file.getInputStream(), file.getSize(), -1)
                    .contentType(kind.contentType)
                    .build());

            Attachment attachment = new Attachment();
            attachment.setId(attachmentId);
            attachment.setBucket(bucket);
            attachment.setObjectKey(objectKey);
            attachment.setOriginalFilename(filename);
            attachment.setContentType(kind.contentType);
            attachment.setFileSize(file.getSize());
            attachment.setCreatedBy(userId);
            return toResponse(attachmentRepository.save(attachment));
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to store attachment", ex);
        }
    }

    @Override
    public AttachmentUrlResponse createDownloadUrl(UUID userId, boolean admin, UUID attachmentId) {
        Attachment attachment = findAuthorized(userId, admin, attachmentId);
        return createUrl(publicMinioClient, attachment);
    }

    @Override
    public boolean isOwner(UUID userId, UUID attachmentId) {
        return attachmentRepository.findById(attachmentId)
                .map(attachment -> userId.equals(attachment.getCreatedBy()))
                .orElse(false);
    }

    private AttachmentUrlResponse createUrl(MinioClient client, Attachment attachment) {
        try {
            // MinIO trả đúng các header này khi tải file. File cũ (trước khi kiểm tra loại) có thể mang
            // content-type bất kỳ: chỉ cho xem trực tiếp PDF / ảnh, còn lại luôn tải về
            String contentType = attachment.getContentType();
            boolean inline = FileKind.INLINE_TYPES.contains(contentType);
            String disposition = (inline ? "inline" : "attachment") + "; filename=\""
                    + sanitize(attachment.getOriginalFilename()) + "\"";
            String url = client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(attachment.getBucket())
                    .object(attachment.getObjectKey())
                    .expiry(URL_EXPIRY_SECONDS, TimeUnit.SECONDS)
                    .extraQueryParams(Map.of(
                            "response-content-disposition", disposition,
                            "response-content-type", inline ? contentType : "application/octet-stream"))
                    .build());
            return new AttachmentUrlResponse(attachment.getId(), url, URL_EXPIRY_SECONDS);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to create attachment URL", ex);
        }
    }

    @Override
    @Transactional
    public void delete(UUID userId, boolean admin, UUID attachmentId) {
        Attachment attachment = findAuthorized(userId, admin, attachmentId);
        // File đã nộp kèm đơn: HR vẫn cần xem, xóa thì nút "Xem CV" của HR báo 404
        if (applicationRepository.existsByCvAttachmentIdAndStatusNot(attachmentId, ApplicationStatus.WITHDRAWN)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Attachment is used by a job application and cannot be deleted");
        }
        if (cvProfileRepository.existsByCvAttachmentIdOrImageAttachmentId(attachmentId, attachmentId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Attachment is used by the CV profile; remove it from the profile first");
        }
        remove(attachment);
    }

    @Override
    @Transactional
    public void deleteIfUnused(UUID attachmentId) {
        if (attachmentId == null
                || applicationRepository.existsByCvAttachmentIdAndStatusNot(attachmentId, ApplicationStatus.WITHDRAWN)
                || cvProfileRepository.existsByCvAttachmentIdOrImageAttachmentId(attachmentId, attachmentId)) {
            return;
        }
        attachmentRepository.findById(attachmentId).ifPresent(attachment -> {
            try {
                remove(attachment);
            } catch (ResponseStatusException ex) {
                // Dọn file chỉ là phụ: lỗi MinIO không làm hỏng thao tác chính của người dùng
                log.warn("Không dọn được file {}: {}", attachmentId, ex.getMessage());
            }
        });
    }

    private void remove(Attachment attachment) {
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(attachment.getBucket())
                    .object(attachment.getObjectKey())
                    .build());
            attachmentRepository.delete(attachment);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to delete attachment", ex);
        }
    }

    private Attachment findAuthorized(UUID userId, boolean admin, UUID attachmentId) {
        Attachment attachment = attachmentRepository.findById(attachmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found"));
        if (!admin && !userId.equals(attachment.getCreatedBy())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Attachment does not belong to the user");
        }
        return attachment;
    }

    private void ensureBucket() {
        try {
            if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to initialize MinIO bucket", ex);
        }
    }

    private AttachmentResponse toResponse(Attachment attachment) {
        return new AttachmentResponse(attachment.getId(), attachment.getOriginalFilename(),
                attachment.getContentType(), attachment.getFileSize(), attachment.getCreatedBy(),
                attachment.getCreatedAt());
    }

    private String sanitize(String filename) {
        return (filename == null ? "attachment" : filename).replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private static byte[] readHeader(MultipartFile file) {
        try (var in = file.getInputStream()) {
            return in.readNBytes(16);
        } catch (java.io.IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to read file", ex);
        }
    }

    /** Loại file được phép, nhận diện bằng đuôi file và các byte đầu (magic bytes). */
    enum FileKind {
        PDF("application/pdf", ".pdf"),
        DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document", ".docx"),
        PNG("image/png", ".png"),
        JPEG("image/jpeg", ".jpg", ".jpeg"),
        WEBP("image/webp", ".webp");

        static final java.util.Set<String> INLINE_TYPES = java.util.Set.of(
                PDF.contentType, PNG.contentType, JPEG.contentType, WEBP.contentType);

        final String contentType;
        final java.util.List<String> extensions;

        FileKind(String contentType, String... extensions) {
            this.contentType = contentType;
            this.extensions = java.util.List.of(extensions);
        }

        static FileKind detect(String filename, byte[] head) {
            String lower = filename.toLowerCase(java.util.Locale.ROOT);
            for (FileKind kind : values()) {
                if (kind.extensions.stream().anyMatch(lower::endsWith) && kind.matches(head)) {
                    return kind;
                }
            }
            return null;
        }

        boolean matches(byte[] h) {
            return switch (this) {
                case PDF -> startsWith(h, '%', 'P', 'D', 'F', '-');
                // DOCX là file ZIP
                case DOCX -> startsWith(h, 'P', 'K', 3, 4);
                case PNG -> startsWith(h, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A);
                case JPEG -> startsWith(h, 0xFF, 0xD8, 0xFF);
                case WEBP -> startsWith(h, 'R', 'I', 'F', 'F') && h.length >= 12
                        && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P';
            };
        }

        private static boolean startsWith(byte[] h, int... expected) {
            if (h.length < expected.length) {
                return false;
            }
            for (int i = 0; i < expected.length; i++) {
                if ((h[i] & 0xFF) != expected[i]) {
                    return false;
                }
            }
            return true;
        }
    }
}
