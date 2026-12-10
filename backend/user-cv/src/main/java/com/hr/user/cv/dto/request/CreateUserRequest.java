package com.hr.user.cv.dto.request;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import com.hr.user.cv.enums.EduLevel;
import com.hr.user.cv.enums.UserRole;
import com.hr.user.cv.enums.Gender;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateUserRequest {

    // --- User ---
    // Keycloak giới hạn username 255 ký tự; giữ ngắn và không khoảng trắng như form đăng ký
    @NotBlank
    @Size(min = 3, max = 50, message = "Username phải từ 3 đến 50 ký tự")
    @Pattern(regexp = "^[A-Za-z0-9._@-]+$", message = "Username chỉ gồm chữ, số và . _ @ -")
    private String userName;
    @Size(max = 100, message = "Họ tên tối đa 100 ký tự")
    private String fullName;
    @Email(message = "Email không đúng định dạng")
    @Size(max = 254, message = "Email tối đa 254 ký tự")
    private String email;
    private Date dob;
    private Gender gender = Gender.NOINFO;
    @NotNull
    private UserRole role;

    // --- HR only ---
    private UUID companyId;

    // --- USER only ---
    private Long positionId;
    private Long workLocationId;
    private UUID imageAttachmentId;
    private UUID cvAttachmentId;
    @Size(max = 5000, message = "Tóm tắt tối đa 5000 ký tự")
    private String summary;
    private EduLevel eduLevel;
    private String education;

    @Valid
    @Size(max = 50, message = "Tối đa 50 kỹ năng")
    private List<CVSkillRequest> skills = new ArrayList<>();
}
