package com.hr.user.cv.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateInvitationRequest {

    @NotNull
    private UUID jobId;

    /** Id ứng viên = cvId trong kết quả gợi ý ứng viên của ai-matching (cũng là id người dùng). */
    @NotNull
    private UUID candidateId;

    @Size(max = 500)
    private String message;
}
