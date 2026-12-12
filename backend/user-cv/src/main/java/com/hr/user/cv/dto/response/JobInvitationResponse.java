package com.hr.user.cv.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.hr.user.cv.enums.InvitationStatus;

import lombok.Data;

/** Không có tên / email ứng viên: HR chỉ thấy khi ứng viên đồng ý (qua danh sách đơn ứng tuyển). */
@Data
public class JobInvitationResponse {
    private UUID id;
    private UUID jobId;
    private String jobTitle;
    private UUID candidateId;
    private String message;
    private InvitationStatus status;
    private UUID applicationId;
    private Instant invitedAt;
    private Instant respondedAt;
}
