package com.hr.user.cv.dto.request;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.hr.user.cv.enums.EduLevel;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateCVProfileRequest {
    private Long positionId;
    /** @deprecated dùng {@link #locationId} (danh mục địa điểm của job-service). */
    @Deprecated
    private Long workLocationId;
    private UUID locationId;
    /** null = giữ nguyên khi sửa, false khi tạo mới. */
    private Boolean searchable;
    private UUID imageAttachmentId;
    private UUID cvAttachmentId;

    @Size(max = 10000)
    private String summary;

    private EduLevel eduLevel;
    @Size(max = 500)
    private String education;

    @Valid
    @Size(max = 50, message = "Tối đa 50 kỹ năng")
    private List<CVSkillRequest> skills = new ArrayList<>();
}
