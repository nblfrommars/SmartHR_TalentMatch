package com.hr.user.cv.event;

import java.util.List;
import java.util.UUID;

import com.hr.user.cv.enums.EduLevel;

/**
 * Dữ liệu của cv_profile.created / cv_profile.updated.
 * Không gửi link tải file CV: link MinIO có chữ ký hết hạn sau vài phút, nằm vĩnh viễn trong topic.
 * Consumer cần file thì dùng {@code cvAttachmentId}.
 */
public record CVProfileEventData(
        UUID userId,
        Long positionId,
        Long workLocationId,
        UUID locationId,
        UUID cvAttachmentId,
        String summary,
        EduLevel eduLevel,
        String education,
        boolean searchable,
        List<CVProfileSkillEventData> skills) {
}
