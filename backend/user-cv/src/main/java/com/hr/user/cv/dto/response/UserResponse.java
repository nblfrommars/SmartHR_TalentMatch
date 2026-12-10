package com.hr.user.cv.dto.response;

import java.util.Date;
import java.util.UUID;

import com.hr.user.cv.enums.UserRole;
import com.hr.user.cv.enums.Gender;

import lombok.Data;

@Data
public class UserResponse {
    private UUID id;
    private String userName;
    private String email;
    private String fullName;
    private Date dob;
    private Gender gender;
    private UserRole role;
    private UUID companyId;
    /** Chỉ có với HR: false = đang chờ ADMIN duyệt (chưa có role HR trên Keycloak). */
    private Boolean hrVerified;
    private boolean active;
}
