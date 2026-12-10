package com.hr.user.cv.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.dto.request.CreateInvitationRequest;
import com.hr.user.cv.dto.response.JobInvitationResponse;
import com.hr.user.cv.service.JobInvitationService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Lời mời ứng tuyển. Quyền (HR chủ tin / đúng ứng viên) kiểm tra trong service. */
@RestController
@RequestMapping("/api/v1/invitations")
@RequiredArgsConstructor
public class JobInvitationController {

    private final JobInvitationService invitationService;

    /** HR mời ứng viên. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobInvitationResponse invite(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateInvitationRequest request) {
        return invitationService.invite(userId(jwt), request, jwt.getTokenValue());
    }

    /** HR hủy lời mời đang chờ. */
    @DeleteMapping("/{invitationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID invitationId) {
        invitationService.cancel(userId(jwt), invitationId);
    }

    /** HR xem lời mời của một tin mình đăng. */
    @GetMapping("/jobs/{jobId}")
    public List<JobInvitationResponse> forJob(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID jobId) {
        return invitationService.getForOwnedJob(userId(jwt), jobId, jwt.getTokenValue());
    }

    /** Ứng viên xem lời mời của mình. */
    @GetMapping("/me")
    public List<JobInvitationResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return invitationService.getMine(userId(jwt));
    }

    @PostMapping("/{invitationId}/accept")
    public JobInvitationResponse accept(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID invitationId) {
        return invitationService.accept(userId(jwt), invitationId);
    }

    @PostMapping("/{invitationId}/decline")
    public JobInvitationResponse decline(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID invitationId) {
        return invitationService.decline(userId(jwt), invitationId);
    }

    private UUID userId(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "JWT subject must be a UUID", ex);
        }
    }
}
