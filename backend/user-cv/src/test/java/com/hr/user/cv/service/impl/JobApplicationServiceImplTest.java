package com.hr.user.cv.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.dto.request.ApplyJobRequest;
import com.hr.user.cv.dto.response.JobApplicationResponse;
import com.hr.user.cv.entity.Attachment;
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
import com.hr.user.cv.integration.JobServiceClient.JobSnapshot;
import com.hr.user.cv.repository.AttachmentRepository;
import com.hr.user.cv.repository.CVProfileRepository;
import com.hr.user.cv.repository.JobApplicationRepository;
import com.hr.user.cv.repository.JobInvitationRepository;
import com.hr.user.cv.repository.UserRepository;

class JobApplicationServiceImplTest {

    private final JobApplicationRepository applicationRepository = mock(JobApplicationRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final JobServiceClient jobServiceClient = mock(JobServiceClient.class);
    private final AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
    private final CVProfileRepository cvProfileRepository = mock(CVProfileRepository.class);
    private final JobApplicationEventPublisher eventPublisher = mock(JobApplicationEventPublisher.class);
    private final JobInvitationRepository invitationRepository = mock(JobInvitationRepository.class);

    private final JobApplicationServiceImpl service = new JobApplicationServiceImpl(
            applicationRepository, userRepository, jobServiceClient, attachmentRepository,
            cvProfileRepository, eventPublisher, invitationRepository);

    private final UUID applicantId = UUID.randomUUID();
    private final UUID hrId = UUID.randomUUID();
    private final UUID jobId = UUID.randomUUID();

    private User activeUser(UUID id, UserRole role) {
        User u = new User();
        u.setId(id);
        u.setUserName("user_" + id.toString().substring(0, 4));
        u.setEmail("u@example.com");
        u.setRole(role);
        u.setActive(true);
        u.setDeleted(false);
        return u;
    }

    private JobSnapshot jobOwnedBy(UUID ownerId) {
        JobSnapshot snap = new JobSnapshot();
        snap.setId(jobId);
        snap.setCreatedBy(ownerId);
        snap.setTitle("Backend Dev");
        snap.setStatus("OPEN");
        return snap;
    }

    @Test
    void applyCreatesApplicationPublishesEventAndAcceptsPendingInvitation() {
        User applicant = activeUser(applicantId, UserRole.USER);
        UUID attachmentId = UUID.randomUUID();
        Attachment attachment = new Attachment();
        attachment.setId(attachmentId);
        attachment.setCreatedBy(applicantId);

        JobInvitation invitation = new JobInvitation();
        invitation.setId(UUID.randomUUID());
        invitation.setJobId(jobId);
        invitation.setCandidateId(applicantId);
        invitation.setStatus(InvitationStatus.PENDING);

        when(userRepository.findById(applicantId)).thenReturn(Optional.of(applicant));
        when(applicationRepository.findByJobIdAndApplicantId(jobId, applicantId)).thenReturn(Optional.empty());
        when(attachmentRepository.findById(attachmentId)).thenReturn(Optional.of(attachment));
        when(applicationRepository.saveAndFlush(any(JobApplication.class))).thenAnswer(inv -> {
            JobApplication app = inv.getArgument(0);
            if (app.getId() == null) {
                app.setId(UUID.randomUUID());
            }
            return app;
        });
        when(invitationRepository.findByJobIdAndCandidateId(jobId, applicantId)).thenReturn(Optional.of(invitation));

        ApplyJobRequest req = new ApplyJobRequest();
        req.setCvAttachmentId(attachmentId);
        req.setCoverLetter("Excited to join");

        JobApplicationResponse res = service.apply(applicantId, jobId, req);

        assertThat(res.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(res.getCvAttachmentId()).isEqualTo(attachmentId);
        assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
        verify(jobServiceClient).getOpenJob(jobId);
        verify(eventPublisher).publish(eq(JobApplicationEventType.CREATED), eq(res.getId()), any());
    }

    @Test
    void applyReusesWithdrawnApplication() {
        User applicant = activeUser(applicantId, UserRole.USER);
        UUID profileAttachmentId = UUID.randomUUID();
        CVProfile profile = new CVProfile();
        profile.setUserId(applicantId);
        profile.setCvAttachmentId(profileAttachmentId);
        Attachment attachment = new Attachment();
        attachment.setId(profileAttachmentId);
        attachment.setCreatedBy(applicantId);

        JobApplication withdrawn = new JobApplication();
        withdrawn.setId(UUID.randomUUID());
        withdrawn.setJobId(jobId);
        withdrawn.setApplicantId(applicantId);
        withdrawn.setStatus(ApplicationStatus.WITHDRAWN);

        when(userRepository.findById(applicantId)).thenReturn(Optional.of(applicant));
        when(applicationRepository.findByJobIdAndApplicantId(jobId, applicantId)).thenReturn(Optional.of(withdrawn));
        when(cvProfileRepository.findById(applicantId)).thenReturn(Optional.of(profile));
        when(attachmentRepository.findById(profileAttachmentId)).thenReturn(Optional.of(attachment));
        when(applicationRepository.saveAndFlush(withdrawn)).thenReturn(withdrawn);
        when(invitationRepository.findByJobIdAndCandidateId(jobId, applicantId)).thenReturn(Optional.empty());

        JobApplicationResponse res = service.apply(applicantId, jobId, new ApplyJobRequest());

        assertThat(res.getId()).isEqualTo(withdrawn.getId());
        assertThat(res.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(res.getCvAttachmentId()).isEqualTo(profileAttachmentId);
    }

    @Test
    void applyRejectsDuplicateActiveApplication() {
        User applicant = activeUser(applicantId, UserRole.USER);
        JobApplication existing = new JobApplication();
        existing.setStatus(ApplicationStatus.APPLIED);
        when(userRepository.findById(applicantId)).thenReturn(Optional.of(applicant));
        when(applicationRepository.findByJobIdAndApplicantId(jobId, applicantId)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.apply(applicantId, jobId, new ApplyJobRequest()))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void applyRejectsInactiveOrNonUserApplicant() {
        User hr = activeUser(hrId, UserRole.HR);
        when(userRepository.findById(hrId)).thenReturn(Optional.of(hr));

        assertThatThrownBy(() -> service.apply(hrId, jobId, new ApplyJobRequest()))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void withdrawTransitionsStatusAndPublishesEvent() {
        UUID appId = UUID.randomUUID();
        JobApplication app = new JobApplication();
        app.setId(appId);
        app.setJobId(jobId);
        app.setApplicantId(applicantId);
        app.setStatus(ApplicationStatus.APPLIED);

        when(applicationRepository.findByIdAndApplicantId(appId, applicantId)).thenReturn(Optional.of(app));
        when(applicationRepository.saveAndFlush(app)).thenReturn(app);
        when(userRepository.findById(applicantId)).thenReturn(Optional.of(activeUser(applicantId, UserRole.USER)));

        service.withdraw(applicantId, appId);

        assertThat(app.getStatus()).isEqualTo(ApplicationStatus.WITHDRAWN);
        verify(eventPublisher).publish(eq(JobApplicationEventType.WITHDRAWN), eq(appId), any());
    }

    @Test
    void withdrawRejectsNonWithdrawableStatusAndMissingApplication() {
        UUID appId = UUID.randomUUID();
        JobApplication hired = new JobApplication();
        hired.setId(appId);
        hired.setStatus(ApplicationStatus.HIRED);
        when(applicationRepository.findByIdAndApplicantId(appId, applicantId)).thenReturn(Optional.of(hired));

        assertThatThrownBy(() -> service.withdraw(applicantId, appId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        UUID missingId = UUID.randomUUID();
        when(applicationRepository.findByIdAndApplicantId(missingId, applicantId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.withdraw(applicantId, missingId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void updateStatusTransitionsAndSetsHiredAt() {
        UUID appId = UUID.randomUUID();
        JobApplication app = new JobApplication();
        app.setId(appId);
        app.setJobId(jobId);
        app.setApplicantId(applicantId);
        app.setStatus(ApplicationStatus.SHORTLISTED);

        when(applicationRepository.findForStatusUpdate(appId)).thenReturn(Optional.of(app));
        when(userRepository.findById(hrId)).thenReturn(Optional.of(activeUser(hrId, UserRole.HR)));
        when(jobServiceClient.getJob(jobId, "Bearer tok")).thenReturn(jobOwnedBy(hrId));
        when(applicationRepository.saveAndFlush(app)).thenReturn(app);
        when(userRepository.findById(applicantId)).thenReturn(Optional.of(activeUser(applicantId, UserRole.USER)));

        JobApplicationResponse res = service.updateStatus(hrId, appId, ApplicationStatus.HIRED, "Bearer tok");

        assertThat(res.getStatus()).isEqualTo(ApplicationStatus.HIRED);
        assertThat(app.getHiredAt()).isNotNull();
        verify(eventPublisher).publish(eq(JobApplicationEventType.STATUS_CHANGED), eq(appId), any());
    }

    @Test
    void updateStatusRejectsInvalidTransition() {
        UUID appId = UUID.randomUUID();
        JobApplication app = new JobApplication();
        app.setId(appId);
        app.setJobId(jobId);
        app.setApplicantId(applicantId);
        app.setStatus(ApplicationStatus.WITHDRAWN);

        when(applicationRepository.findForStatusUpdate(appId)).thenReturn(Optional.of(app));
        when(userRepository.findById(hrId)).thenReturn(Optional.of(activeUser(hrId, UserRole.HR)));
        when(jobServiceClient.getJob(jobId, "Bearer tok")).thenReturn(jobOwnedBy(hrId));

        assertThatThrownBy(() -> service.updateStatus(hrId, appId, ApplicationStatus.SHORTLISTED, "Bearer tok"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void updateStatusRejectsNonOwnerHr() {
        UUID appId = UUID.randomUUID();
        JobApplication app = new JobApplication();
        app.setId(appId);
        app.setJobId(jobId);
        app.setStatus(ApplicationStatus.APPLIED);

        when(applicationRepository.findForStatusUpdate(appId)).thenReturn(Optional.of(app));
        when(userRepository.findById(hrId)).thenReturn(Optional.of(activeUser(hrId, UserRole.HR)));
        when(jobServiceClient.getJob(jobId, "Bearer tok")).thenReturn(jobOwnedBy(UUID.randomUUID()));

        assertThatThrownBy(() -> service.updateStatus(hrId, appId, ApplicationStatus.REVIEWING, "Bearer tok"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void hrCanViewAttachmentReturnsFalseForWithdrawnApplications() {
        UUID attachmentId = UUID.randomUUID();
        JobApplication withdrawn = new JobApplication();
        withdrawn.setJobId(jobId);
        withdrawn.setStatus(ApplicationStatus.WITHDRAWN);

        when(applicationRepository.findByCvAttachmentId(attachmentId)).thenReturn(List.of(withdrawn));

        assertThat(service.hrCanViewAttachment(hrId, attachmentId, "Bearer tok")).isFalse();
    }
}
