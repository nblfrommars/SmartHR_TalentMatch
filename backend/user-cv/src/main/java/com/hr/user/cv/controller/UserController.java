package com.hr.user.cv.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hr.user.cv.dto.request.RegisterUserRequest;
import com.hr.user.cv.dto.response.UserContextResponse;
import com.hr.user.cv.dto.response.UserResponse;
import com.hr.user.cv.service.UserService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> getAll() {
        return userService.getAll();
    }

    /** ADMIN tạo tài khoản; {@code password} là mật khẩu tạm, người dùng phải đổi ở lần đăng nhập đầu. */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody RegisterUserRequest request) {
        return userService.save(request);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterUserRequest request) {
        return userService.register(request);
    }

    @GetMapping("/me/context")
    public UserContextResponse getMyContext(@AuthenticationPrincipal Jwt jwt) {
        return userService.getContext(jwt);
    }

    /** HR tự đăng ký, đang chờ ADMIN duyệt. */
    @GetMapping("/hr/pending")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> pendingHr() {
        return userService.getPendingHr();
    }

    @PostMapping("/{userId}/hr/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse approveHr(@PathVariable UUID userId) {
        return userService.approveHr(userId);
    }

    @PostMapping("/{userId}/hr/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse rejectHr(@PathVariable UUID userId) {
        return userService.rejectHr(userId);
    }
}
