package com.hr.user.cv.event;

import java.util.List;
import java.util.UUID;

import com.hr.user.cv.enums.EduLevel;

/**
 * Dữ liệu của cv_profile.created / cv_profile.updated.
 * Không gửi link tải file CV: link MinIO có chữ ký hết hạn sau vài phút, nằm vĩnh viễn trong topic.
 * Consumer cần file thì dùng {@code cvAttachmentId}.
 * {@code positionCode} / {@code positionName} / {@code locationName}: để ai-matching có cấp bậc (mã vị trí trùng
 * Level: INTERN … MANAGER), chức danh và tên địa điểm (lọc ứng viên theo địa điểm), không chỉ có id.
 * {@code locationParentId}: tỉnh/thành chứa {@code locationId}, để ai-matching chấm điểm địa điểm (cùng tỉnh khác
 * quận vẫn gần). Field mới thêm ở cuối record: consumer cũ bỏ qua field lạ nên không bị ảnh hưởng.
 */
public record CVProfileEventData(
        UUID userId,
        Long positionId,
        String positionCode,
        String positionName,
        Long workLocationId,
        UUID locationId,
        String locationName,
        UUID cvAttachmentId,
        String summary,
        EduLevel eduLevel,
        String education,
        boolean searchable,
        List<CVProfileSkillEventData> skills,
        UUID locationParentId) {
}
