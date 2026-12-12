package com.hr.user.cv.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RegisterUserRequest extends CreateUserRequest {

    /** Cùng chính sách với realm Keycloak (passwordPolicy): 8–128 ký tự, có cả chữ và số. */
    @NotBlank
    @Size(min = 8, max = 128, message = "Mật khẩu phải từ 8 đến 128 ký tự")
    @Pattern(regexp = "^(?=.*\\d)(?=.*[A-Za-z]).*$", message = "Mật khẩu phải có cả chữ cái (a-z) và số")
    private String password;
}
