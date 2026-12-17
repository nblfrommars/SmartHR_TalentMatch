package com.hr.user.cv.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.dto.request.RegisterUserRequest;
import com.hr.user.cv.dto.response.UserContextResponse;
import com.hr.user.cv.dto.response.UserResponse;
import com.hr.user.cv.entity.HRProfile;
import com.hr.user.cv.entity.User;
import com.hr.user.cv.enums.UserRole;
import com.hr.user.cv.event.CVProfileEventMapper;
import com.hr.user.cv.event.CVProfileEventPublisher;
import com.hr.user.cv.integration.KeycloakAdminClient;
import com.hr.user.cv.mapper.UserMapper;
import com.hr.user.cv.repository.CVProfileRepository;
import com.hr.user.cv.repository.HRProfileRepository;
import com.hr.user.cv.repository.LocationRepository;
import com.hr.user.cv.repository.UserRepository;
import com.hr.user.cv.skill.SkillService;

class UserServiceImplTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final CVProfileRepository cvProfileRepository = mock(CVProfileRepository.class);
    private final HRProfileRepository hrProfileRepository = mock(HRProfileRepository.class);
    private final LocationRepository locationRepository = mock(LocationRepository.class);
    private final SkillService skillService = mock(SkillService.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final KeycloakAdminClient keycloakAdminClient = mock(KeycloakAdminClient.class);
    private final CVProfileEventPublisher eventPublisher = mock(CVProfileEventPublisher.class);
    private final CVProfileEventMapper cvEventMapper = mock(CVProfileEventMapper.class);

    private final UserServiceImpl service = new UserServiceImpl(
            userRepository, cvProfileRepository, hrProfileRepository, locationRepository,
            skillService, userMapper, keycloakAdminClient, eventPublisher, cvEventMapper);

    private RegisterUserRequest validRegister(UserRole role) {
        RegisterUserRequest req = new RegisterUserRequest();
        req.setUserName("alice");
        req.setEmail("alice@example.com");
        req.setFullName("Alice");
        req.setPassword("Passw0rd!");
        req.setRole(role);
        return req;
    }

    @Test
    void registerUserCreatesKeycloakUserAndSavesProfile() {
        UUID createdId = UUID.randomUUID();
        RegisterUserRequest req = validRegister(UserRole.USER);
        when(keycloakAdminClient.createUser("alice", "alice@example.com", "Alice", "Passw0rd!", false, "USER"))
                .thenReturn(createdId.toString());
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userMapper.toResponse(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            UserResponse r = new UserResponse();
            r.setId(u.getId());
            r.setUserName(u.getUserName());
            r.setRole(u.getRole());
            return r;
        });

        UserResponse res = service.register(req);

        assertThat(res.getId()).isEqualTo(createdId);
        assertThat(res.getRole()).isEqualTo(UserRole.USER);
    }

    @Test
    void registerRejectsCvDataOnPublicEndpoint() {
        RegisterUserRequest req = validRegister(UserRole.USER);
        req.setSummary("My summary");

        assertThatThrownBy(() -> service.register(req))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void registerRollsBackKeycloakUserWhenDbSaveFails() {
        UUID createdId = UUID.randomUUID();
        RegisterUserRequest req = validRegister(UserRole.USER);
        when(keycloakAdminClient.createUser(any(), any(), any(), any(), eq(false), eq("USER")))
                .thenReturn(createdId.toString());
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(new RuntimeException("DB down"));

        assertThatThrownBy(() -> service.register(req))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("DB down");

        verify(keycloakAdminClient).deleteUser(createdId.toString());
    }

    @Test
    void registerMapsKeycloak409And400Errors() {
        RegisterUserRequest req = validRegister(UserRole.USER);
        when(keycloakAdminClient.createUser(any(), any(), any(), any(), eq(false), eq("USER")))
                .thenThrow(new RestClientResponseException(
                        "Conflict", 409, "Conflict", HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.register(req))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        when(keycloakAdminClient.createUser(any(), any(), any(), any(), eq(false), eq("USER")))
                .thenThrow(new RestClientResponseException(
                        "Bad Request", 400, "Bad Request", HttpHeaders.EMPTY,
                        "invalidPasswordMinLength".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.register(req))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void approveHrAssignsRoleAndMarksVerified() {
        UUID hrId = UUID.randomUUID();
        HRProfile hr = new HRProfile();
        hr.setUserId(hrId);
        hr.setVerified(false);
        User user = new User();
        user.setId(hrId);
        user.setRole(UserRole.HR);
        user.setActive(true);
        user.setDeleted(false);

        when(hrProfileRepository.findById(hrId)).thenReturn(Optional.of(hr));
        when(userRepository.findById(hrId)).thenReturn(Optional.of(user));
        when(userMapper.toResponse(user)).thenReturn(new UserResponse());

        UserResponse res = service.approveHr(hrId);

        assertThat(hr.isVerified()).isTrue();
        assertThat(res.getHrVerified()).isTrue();
        verify(keycloakAdminClient).assignRealmRole(hrId.toString(), "HR");
        verify(hrProfileRepository).save(hr);
    }

    @Test
    void approveHrRejectsAlreadyVerifiedOrDisabledAccount() {
        UUID hrId = UUID.randomUUID();
        HRProfile verified = new HRProfile();
        verified.setUserId(hrId);
        verified.setVerified(true);
        when(hrProfileRepository.findById(hrId)).thenReturn(Optional.of(verified));

        assertThatThrownBy(() -> service.approveHr(hrId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verified.setVerified(false);
        User disabled = new User();
        disabled.setId(hrId);
        disabled.setActive(false);
        when(userRepository.findById(hrId)).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> service.approveHr(hrId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void rejectHrDisablesAccountOnKeycloakAndLogsOut() {
        UUID hrId = UUID.randomUUID();
        HRProfile hr = new HRProfile();
        hr.setUserId(hrId);
        hr.setVerified(false);
        User user = new User();
        user.setId(hrId);
        user.setRole(UserRole.HR);
        user.setActive(true);
        user.setDeleted(false);

        when(hrProfileRepository.findById(hrId)).thenReturn(Optional.of(hr));
        when(userRepository.findById(hrId)).thenReturn(Optional.of(user));
        when(userMapper.toResponse(user)).thenReturn(new UserResponse());
        doThrow(new RuntimeException("logout timeout")).when(keycloakAdminClient).logout(hrId.toString());

        service.rejectHr(hrId);

        assertThat(user.isActive()).isFalse();
        verify(keycloakAdminClient).setEnabled(hrId.toString(), false);
        verify(userRepository).save(user);
    }

    @Test
    void getContextRejectsNonUuidSubjectAndProvisionsFromToken() {
        Jwt badSub = Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject("not-a-uuid")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
        assertThatThrownBy(() -> service.getContext(badSub))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        UUID id = UUID.randomUUID();
        Jwt validJwt = Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject(id.toString())
                .claim("preferred_username", "admin1")
                .claim("email", "admin1@example.com")
                .claim("realm_access", Map.of("roles", List.of("ADMIN")))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
        when(userRepository.findById(id)).thenReturn(Optional.empty());
        when(userRepository.existsByUserName("admin1")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(hrProfileRepository.findById(id)).thenReturn(Optional.empty());

        UserContextResponse ctx = service.getContext(validJwt);

        assertThat(ctx.getUserId()).isEqualTo(id);
        assertThat(ctx.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(ctx.isActive()).isTrue();
    }
}
