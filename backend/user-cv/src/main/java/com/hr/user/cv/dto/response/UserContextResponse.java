package com.hr.user.cv.dto.response;

import java.util.UUID;

import com.hr.user.cv.enums.UserRole;

import lombok.AllArgsConstructor;
import lombok.Data;

/** Thông tin người đang đăng nhập (frontend dùng để biết HR đã được duyệt chưa). */
@Data
@AllArgsConstructor
public class UserContextResponse {
    private UUID userId;
    private UserRole role;
    private UUID companyId;
    private boolean active;
    /** Chỉ có với HR: false = đang chờ ADMIN duyệt. */
    private Boolean hrVerified;
}
