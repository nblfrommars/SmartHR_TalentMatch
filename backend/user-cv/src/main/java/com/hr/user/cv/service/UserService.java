package com.hr.user.cv.service;

import java.util.List;
import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

import com.hr.user.cv.dto.request.RegisterUserRequest;
import com.hr.user.cv.dto.response.UserContextResponse;
import com.hr.user.cv.dto.response.UserResponse;

public interface UserService {

    List<UserResponse> getAll();

    UserResponse save(RegisterUserRequest req);

    UserResponse register(RegisterUserRequest req);

    UserContextResponse getContext(Jwt jwt);

    List<UserResponse> getPendingHr();

    UserResponse approveHr(UUID userId);

    UserResponse rejectHr(UUID userId);
}
