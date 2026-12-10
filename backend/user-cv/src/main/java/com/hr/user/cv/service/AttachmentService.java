package com.hr.user.cv.service;

import java.util.UUID;

import org.springframework.web.multipart.MultipartFile;

import com.hr.user.cv.dto.response.AttachmentResponse;
import com.hr.user.cv.dto.response.AttachmentUrlResponse;

public interface AttachmentService {
    AttachmentResponse upload(UUID userId, MultipartFile file);

    AttachmentUrlResponse createDownloadUrl(UUID userId, boolean admin, UUID attachmentId);

    /** File có tồn tại và thuộc về userId. */
    boolean isOwner(UUID userId, UUID attachmentId);

    void delete(UUID userId, boolean admin, UUID attachmentId);

    /**
     * Xóa file (MinIO + DB) nếu không còn hồ sơ CV hay đơn ứng tuyển chưa rút nào dùng tới.
     * Gọi khi ứng viên đổi / bỏ file trong hồ sơ CV hoặc xóa CV, để không còn file mồ côi.
     */
    void deleteIfUnused(UUID attachmentId);
}
