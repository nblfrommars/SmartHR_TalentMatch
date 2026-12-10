package com.hr.user.cv.dto.request;

import com.hr.user.cv.enums.ApplicationStatus;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UpdateApplicationStatusRequest {

    /** REVIEWING, SHORTLISTED, REJECTED hoặc HIRED (theo thứ tự hợp lệ, xem ApplicationStatus). */
    @NotNull
    private ApplicationStatus status;
}
