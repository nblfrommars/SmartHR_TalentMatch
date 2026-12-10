package com.hr.user.cv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.dto.request.CreateInvitationRequest;
import com.hr.user.cv.dto.response.JobInvitationResponse;
import com.hr.user.cv.entity.CVProfile;
import com.hr.user.cv.entity.JobApplication;
import com.hr.user.cv.entity.JobInvitation;
import com.hr.user.cv.entity.User;
import com.hr.user.cv.enums.ApplicationStatus;
import com.hr.user.cv.enums.InvitationStatus;
import com.hr.user.cv.enums.UserRole;
import com.hr.user.cv.event.JobApplicationEventPublisher;
import com.hr.user.cv.event.JobApplicationEventType;
import com.hr.user.cv.integration.JobServiceClient;
import com.hr.user.cv.repository.CVProfileRepository;
import com.hr.user.cv.repository.JobApplicationRepository;
import com.hr.user.cv.repository.JobInvitationRepository;
import com.hr.user.cv.repository.UserRepository;

class JobInvitationServiceTest {

    private final JobInvitationRepository invitations = mock(JobInvitationRepository.class);
    private final JobApplicationRepository applications = mock(JobApplicationRepository.class);
    private final CVProfileRepository profiles = mock(CVProfileRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final JobServiceClient jobs = mock(JobServiceClient.class);
    private final JobApplicationService applicationService = mock(JobApplicationService.class);
    private final JobApplicationEventPublisher publisher = mock(JobApplicationEventPublisher.class);
    private final JobInvitationService service = new JobInvitationService(
            invitations, applications, profiles, users, jobs, applicationService, publisher);

    private final UUID hrId = UUID.randomUUID();
    private final UUID candidateId = UUID.randomUUID();
    private final UUID jobId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(users.findById(hrId)).thenReturn(Optional.of(user(hrId, UserRole.HR)));
        when(users.findById(candidateId)).thenReturn(Optional.of(user(candidateId, UserRole.USER)));
        when(profiles.findById(candidateId)).thenReturn(Optional.of(profile(true)));
        when(jobs.getJob(eq(jobId), any())).thenReturn(job(hrId, "OPEN"));
        when(invitations.findByJobIdAndCandidateId(jobId, candidateId)).thenReturn(Optional.empty());
        when(applications.findByJobIdAndApplicantId(jobId, candidateId)).thenReturn(Optional.empty());
        when(invitations.saveAndFlush(any())).thenAnswer(inv -> {
            JobInvitation saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(UUID.randomUUID());
            }
            return saved;
        });
    }

    @Test
    void inviteCreatesPendingInvitationAndPublishesEvent() {
        JobInvitationResponse response = service.invite(hrId, request("  Mời bạn phỏng vấn  "), "token");

        assertThat(response.getStatus()).isEqualTo(InvitationStatus.PENDING);
        assertThat(response.getJobTitle()).isEqualTo("Java Backend");
        assertThat(response.getMessage()).isEqualTo("Mời bạn phỏng vấn");
        verify(publisher).publish(eq(JobApplicationEventType.INVITATION_CREATED), eq(response.getId()), any());
    }

    @Test
    void cannotInviteForAJobOwnedBySomeoneElse() {
        when(jobs.getJob(eq(jobId), any())).thenReturn(job(UUID.randomUUID(), "OPEN"));
        assertStatus(() -> service.invite(hrId, request(null), "token"), 403);
    }

    @Test
    void cannotInviteForAClosedJob() {
        when(jobs.getJob(eq(jobId), any())).thenReturn(job(hrId, "CLOSED"));
        assertStatus(() -> service.invite(hrId, request(null), "token"), 409);
    }

    @Test
    void cannotInviteACandidateWhoIsNotSearchable() {
        when(profiles.findById(candidateId)).thenReturn(Optional.of(profile(false)));
        assertStatus(() -> service.invite(hrId, request(null), "token"), 404);
    }

    @Test
    void cannotInviteTwiceWhilePendingButCanAfterDecline() {
        JobInvitation existing = invitation(InvitationStatus.PENDING);
        when(invitations.findByJobIdAndCandidateId(jobId, candidateId)).thenReturn(Optional.of(existing));
        assertStatus(() -> service.invite(hrId, request(null), "token"), 409);

        existing.setStatus(InvitationStatus.DECLINED);
        JobInvitationResponse response = service.invite(hrId, request(null), "token");
        assertThat(response.getId()).isEqualTo(existing.getId());
        assertThat(response.getStatus()).isEqualTo(InvitationStatus.PENDING);
        assertThat(response.getRespondedAt()).isNull();
    }

    @Test
    void cannotInviteACandidateWhoAlreadyApplied() {
        JobApplication application = new JobApplication();
        application.setStatus(ApplicationStatus.REVIEWING);
        when(applications.findByJobIdAndApplicantId(jobId, candidateId)).thenReturn(Optional.of(application));
        assertStatus(() -> service.invite(hrId, request(null), "token"), 409);
    }

    @Test
    void hrCancelsOnlyPendingInvitations() {
        JobInvitation pending = invitation(InvitationStatus.PENDING);
        when(invitations.findByIdAndHrId(pending.getId(), hrId)).thenReturn(Optional.of(pending));
        service.cancel(hrId, pending.getId());
        assertThat(pending.getStatus()).isEqualTo(InvitationStatus.CANCELLED);
        verify(publisher).publish(eq(JobApplicationEventType.INVITATION_CANCELLED), eq(pending.getId()), any());

        assertStatus(() -> service.cancel(hrId, pending.getId()), 409);
        assertStatus(() -> service.cancel(UUID.randomUUID(), pending.getId()), 404);
    }

    @Test
    void acceptAppliesWithTheProfileCv() {
        JobInvitation pending = invitation(InvitationStatus.PENDING);
        when(invitations.findByIdAndCandidateId(pending.getId(), candidateId)).thenReturn(Optional.of(pending));
        when(invitations.findById(pending.getId())).thenReturn(Optional.of(pending));

        service.accept(candidateId, pending.getId());

        verify(applicationService).apply(candidateId, jobId, null);
    }

    @Test
    void declineNotifiesHrAndCannotBeRepeated() {
        JobInvitation pending = invitation(InvitationStatus.PENDING);
        when(invitations.findByIdAndCandidateId(pending.getId(), candidateId)).thenReturn(Optional.of(pending));

        assertThat(service.decline(candidateId, pending.getId()).getStatus()).isEqualTo(InvitationStatus.DECLINED);
        verify(publisher).publish(eq(JobApplicationEventType.INVITATION_DECLINED), eq(pending.getId()), any());
        assertStatus(() -> service.accept(candidateId, pending.getId()), 409);
        verify(applicationService, never()).apply(any(), any(), any());
    }

    @Test
    void closedJobExpiresPendingInvitations() {
        JobInvitation pending = invitation(InvitationStatus.PENDING);
        when(invitations.findByJobIdAndStatus(jobId, InvitationStatus.PENDING)).thenReturn(List.of(pending));
        assertThat(service.expireForJob(jobId)).isEqualTo(1);
        assertThat(pending.getStatus()).isEqualTo(InvitationStatus.EXPIRED);
    }

    private CreateInvitationRequest request(String message) {
        CreateInvitationRequest request = new CreateInvitationRequest();
        request.setJobId(jobId);
        request.setCandidateId(candidateId);
        request.setMessage(message);
        return request;
    }

    private JobInvitation invitation(InvitationStatus status) {
        JobInvitation invitation = new JobInvitation();
        invitation.setId(UUID.randomUUID());
        invitation.setJobId(jobId);
        invitation.setJobTitle("Java Backend");
        invitation.setHrId(hrId);
        invitation.setCandidateId(candidateId);
        invitation.setStatus(status);
        return invitation;
    }

    private static User user(UUID id, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setActive(true);
        user.setRole(role);
        return user;
    }

    private CVProfile profile(boolean searchable) {
        CVProfile profile = new CVProfile();
        profile.setUserId(candidateId);
        profile.setSearchable(searchable);
        return profile;
    }

    private JobServiceClient.JobSnapshot job(UUID createdBy, String status) {
        JobServiceClient.JobSnapshot job = new JobServiceClient.JobSnapshot();
        job.setId(jobId);
        job.setTitle("Java Backend");
        job.setStatus(status);
        job.setDeadline(OffsetDateTime.now().plusDays(10));
        job.setCreatedBy(createdBy);
        return job;
    }

    private static void assertStatus(Runnable call, int status) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode().value()).isEqualTo(status));
    }
}
