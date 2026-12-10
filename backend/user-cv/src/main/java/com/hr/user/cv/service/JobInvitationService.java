package com.hr.user.cv.service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.dto.request.CreateInvitationRequest;
import com.hr.user.cv.dto.response.JobInvitationResponse;
import com.hr.user.cv.entity.CVProfile;
import com.hr.user.cv.entity.JobApplication;
import com.hr.user.cv.entity.JobInvitation;
import com.hr.user.cv.enums.ApplicationStatus;
import com.hr.user.cv.enums.InvitationStatus;
import com.hr.user.cv.enums.UserRole;
import com.hr.user.cv.event.JobApplicationEventPublisher;
import com.hr.user.cv.event.JobApplicationEventType;
import com.hr.user.cv.event.JobInvitationEventData;
import com.hr.user.cv.integration.JobServiceClient;
import com.hr.user.cv.repository.CVProfileRepository;
import com.hr.user.cv.repository.JobApplicationRepository;
import com.hr.user.cv.repository.JobInvitationRepository;
import com.hr.user.cv.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * Lời mời ứng tuyển: HR mời ứng viên tìm thấy ở trang "Gợi ý ứng viên". Ứng viên đồng ý thì đơn ứng tuyển
 * được tạo bằng file CV trong hồ sơ, lúc đó HR mới thấy tên / email (danh sách đơn của tin).
 * Mọi thay đổi phát event qua outbox lên job.application.events để notification-service báo realtime.
 */
@Service
@RequiredArgsConstructor
public class JobInvitationService {

    private static final Logger log = LoggerFactory.getLogger(JobInvitationService.class);

    private final JobInvitationRepository invitationRepository;
    private final JobApplicationRepository applicationRepository;
    private final CVProfileRepository cvProfileRepository;
    private final UserRepository userRepository;
    private final JobServiceClient jobServiceClient;
    private final JobApplicationService applicationService;
    private final JobApplicationEventPublisher eventPublisher;

    @Transactional
    public JobInvitationResponse invite(UUID hrId, CreateInvitationRequest request, String bearerToken) {
        requireActive(hrId, UserRole.HR, "Only active HR accounts can invite candidates");
        JobServiceClient.JobSnapshot job = jobServiceClient.getJob(request.getJobId(), bearerToken);
        if (!hrId.equals(job.getCreatedBy())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the HR who created the job can invite");
        }
        if (!"OPEN".equalsIgnoreCase(job.getStatus())
                || job.getDeadline() == null || !job.getDeadline().isAfter(OffsetDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Job is not open for applications");
        }

        UUID candidateId = request.getCandidateId();
        // Chỉ mời được ứng viên đang cho phép nhà tuyển dụng tìm thấy (giống điều kiện của gợi ý ứng viên);
        // trả 404 chung để không lộ ai có tài khoản
        boolean candidateFindable = userRepository.findById(candidateId)
                .filter(user -> user.isActive() && !user.isDeleted() && user.getRole() == UserRole.USER)
                .isPresent()
                && cvProfileRepository.findById(candidateId).map(CVProfile::isSearchable).orElse(false);
        if (!candidateFindable) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Candidate not found");
        }

        Optional<JobApplication> application = applicationRepository.findByJobIdAndApplicantId(job.getId(), candidateId);
        if (application.isPresent() && application.get().getStatus() != ApplicationStatus.WITHDRAWN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Candidate has already applied to this job");
        }

        Optional<JobInvitation> existing = invitationRepository.findByJobIdAndCandidateId(job.getId(), candidateId);
        if (existing.isPresent() && !existing.get().getStatus().reinvitable()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Candidate has already been invited to this job");
        }

        JobInvitation invitation = existing.orElseGet(JobInvitation::new);
        invitation.setJobId(job.getId());
        invitation.setJobTitle(job.getTitle() == null ? "" : job.getTitle());
        invitation.setHrId(hrId);
        invitation.setCandidateId(candidateId);
        invitation.setMessage(blankToNull(request.getMessage()));
        invitation.setStatus(InvitationStatus.PENDING);
        invitation.setApplicationId(null);
        invitation.setRespondedAt(null);
        invitation.setInvitedAt(Instant.now());
        try {
            JobInvitation saved = invitationRepository.saveAndFlush(invitation);
            publish(JobApplicationEventType.INVITATION_CREATED, saved);
            log.info("HR {} mời ứng viên {} ứng tuyển job {}", hrId, candidateId, job.getId());
            return toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Candidate has already been invited to this job", ex);
        }
    }

    @Transactional
    public void cancel(UUID hrId, UUID invitationId) {
        JobInvitation invitation = invitationRepository.findByIdAndHrId(invitationId, hrId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invitation not found"));
        requirePending(invitation);
        invitation.setStatus(InvitationStatus.CANCELLED);
        invitation.setRespondedAt(Instant.now());
        publish(JobApplicationEventType.INVITATION_CANCELLED, invitationRepository.saveAndFlush(invitation));
    }

    /** Ứng viên đồng ý: tạo đơn ứng tuyển (luồng apply tự chuyển lời mời sang ACCEPTED và phát event). */
    @Transactional
    public JobInvitationResponse accept(UUID candidateId, UUID invitationId) {
        JobInvitation invitation = findForCandidate(candidateId, invitationId);
        requirePending(invitation);
        applicationService.apply(candidateId, invitation.getJobId(), null);
        return toResponse(invitationRepository.findById(invitationId).orElseThrow());
    }

    @Transactional
    public JobInvitationResponse decline(UUID candidateId, UUID invitationId) {
        JobInvitation invitation = findForCandidate(candidateId, invitationId);
        requirePending(invitation);
        invitation.setStatus(InvitationStatus.DECLINED);
        invitation.setRespondedAt(Instant.now());
        JobInvitation saved = invitationRepository.saveAndFlush(invitation);
        publish(JobApplicationEventType.INVITATION_DECLINED, saved);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<JobInvitationResponse> getMine(UUID candidateId) {
        return invitationRepository.findByCandidateIdOrderByInvitedAtDesc(candidateId)
                .stream().map(JobInvitationService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<JobInvitationResponse> getForOwnedJob(UUID hrId, UUID jobId, String bearerToken) {
        requireActive(hrId, UserRole.HR, "Only active HR accounts can view invitations");
        JobServiceClient.JobSnapshot job = jobServiceClient.getJob(jobId, bearerToken);
        if (!hrId.equals(job.getCreatedBy())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the HR who created the job can view invitations");
        }
        return invitationRepository.findByJobIdOrderByInvitedAtDesc(jobId)
                .stream().map(JobInvitationService::toResponse).toList();
    }

    /** Tin đã đóng / hết hạn / bị xóa: lời mời đang chờ hết hiệu lực (không gửi thông báo). */
    @Transactional
    public int expireForJob(UUID jobId) {
        List<JobInvitation> pending = invitationRepository.findByJobIdAndStatus(jobId, InvitationStatus.PENDING);
        Instant now = Instant.now();
        pending.forEach(invitation -> {
            invitation.setStatus(InvitationStatus.EXPIRED);
            invitation.setRespondedAt(now);
        });
        invitationRepository.saveAll(pending);
        if (!pending.isEmpty()) {
            log.info("Job {} không còn nhận đơn: {} lời mời hết hiệu lực", jobId, pending.size());
        }
        return pending.size();
    }

    private JobInvitation findForCandidate(UUID candidateId, UUID invitationId) {
        return invitationRepository.findByIdAndCandidateId(invitationId, candidateId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invitation not found"));
    }

    private static void requirePending(JobInvitation invitation) {
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Invitation is no longer pending (" + invitation.getStatus() + ")");
        }
    }

    private void requireActive(UUID userId, UserRole role, String message) {
        userRepository.findById(userId)
                .filter(user -> user.isActive() && !user.isDeleted() && user.getRole() == role)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, message));
    }

    private void publish(JobApplicationEventType type, JobInvitation invitation) {
        eventPublisher.publish(type, invitation.getId(), new JobInvitationEventData(
                invitation.getId(), invitation.getJobId(), invitation.getJobTitle(), invitation.getHrId(),
                invitation.getCandidateId(), invitation.getMessage(), invitation.getStatus(),
                invitation.getInvitedAt()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    static JobInvitationResponse toResponse(JobInvitation invitation) {
        JobInvitationResponse response = new JobInvitationResponse();
        response.setId(invitation.getId());
        response.setJobId(invitation.getJobId());
        response.setJobTitle(invitation.getJobTitle());
        response.setCandidateId(invitation.getCandidateId());
        response.setMessage(invitation.getMessage());
        response.setStatus(invitation.getStatus());
        response.setApplicationId(invitation.getApplicationId());
        response.setInvitedAt(invitation.getInvitedAt());
        response.setRespondedAt(invitation.getRespondedAt());
        return response;
    }
}
