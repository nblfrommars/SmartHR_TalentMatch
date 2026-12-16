package com.hr.user.cv.service.impl;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.dto.request.ApplyJobRequest;
import com.hr.user.cv.dto.response.JobApplicationResponse;
import com.hr.user.cv.dto.response.RecruitmentStats;
import com.hr.user.cv.entity.Attachment;
import com.hr.user.cv.entity.CVProfile;
import com.hr.user.cv.entity.JobApplication;
import com.hr.user.cv.entity.JobInvitation;
import com.hr.user.cv.entity.User;
import com.hr.user.cv.enums.ApplicationStatus;
import com.hr.user.cv.enums.InvitationStatus;
import com.hr.user.cv.enums.UserRole;
import com.hr.user.cv.event.JobApplicationEventData;
import com.hr.user.cv.event.JobApplicationEventPublisher;
import com.hr.user.cv.event.JobApplicationEventType;
import com.hr.user.cv.integration.JobServiceClient;
import com.hr.user.cv.integration.JobServiceClient.JobSnapshot;
import com.hr.user.cv.repository.AttachmentRepository;
import com.hr.user.cv.repository.CVProfileRepository;
import com.hr.user.cv.repository.JobApplicationRepository;
import com.hr.user.cv.repository.JobInvitationRepository;
import com.hr.user.cv.repository.UserRepository;
import com.hr.user.cv.service.JobApplicationService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class JobApplicationServiceImpl implements JobApplicationService {

    private static final Logger log = LoggerFactory.getLogger(JobApplicationServiceImpl.class);

    private final JobApplicationRepository applicationRepository;
    private final UserRepository userRepository;
    private final JobServiceClient jobServiceClient;
    private final AttachmentRepository attachmentRepository;
    private final CVProfileRepository cvProfileRepository;
    private final JobApplicationEventPublisher eventPublisher;
    private final JobInvitationRepository invitationRepository;

    @Override
    @Transactional
    public JobApplicationResponse apply(UUID applicantId, UUID jobId, ApplyJobRequest request) {
        User applicant = userRepository.findById(applicantId)
                .filter(user -> user.isActive() && !user.isDeleted() && user.getRole() == UserRole.USER)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Only active USER accounts can apply to jobs"));

        // Đã rút đơn thì được nộp lại: dùng lại đúng đơn cũ (một ứng viên chỉ có một đơn cho mỗi job)
        Optional<JobApplication> existing = applicationRepository.findByJobIdAndApplicantId(jobId, applicantId);
        if (existing.isPresent() && existing.get().getStatus() != ApplicationStatus.WITHDRAWN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already applied to this job");
        }

        jobServiceClient.getOpenJob(jobId);

        UUID cvAttachmentId = resolveCvAttachmentId(applicantId, request);

        JobApplication application = existing.orElseGet(JobApplication::new);
        application.setJobId(jobId);
        application.setApplicantId(applicantId);
        application.setCvAttachmentId(cvAttachmentId);
        application.setCoverLetter(request == null ? null : request.getCoverLetter());
        application.setStatus(ApplicationStatus.APPLIED);
        application.setAppliedAt(Instant.now());

        try {
            JobApplication saved = applicationRepository.saveAndFlush(application);
            // Đang có lời mời của HR cho job này: nộp đơn (từ nút "Đồng ý" hay tự nộp) tức là nhận lời mời
            UUID invitationId = invitationRepository.findByJobIdAndCandidateId(jobId, applicantId)
                    .filter(invitation -> invitation.getStatus() == InvitationStatus.PENDING)
                    .map(invitation -> acceptInvitation(invitation, saved.getId()))
                    .orElse(null);
            eventPublisher.publish(JobApplicationEventType.CREATED, saved.getId(),
                    eventData(saved, applicant, null, invitationId));
            return toResponse(saved, applicant);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already applied to this job", ex);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<JobApplicationResponse> getMyApplications(UUID applicantId) {
        User applicant = userRepository.findById(applicantId).orElse(null);
        return applicationRepository.findByApplicantIdOrderByAppliedAtDesc(applicantId)
                .stream().map(application -> toResponse(application, applicant)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<JobApplicationResponse> getApplicationsForOwnedJob(UUID hrId, UUID jobId, String bearerToken) {
        requireOwnedJob(hrId, jobId, bearerToken);
        return toHrResponses(applicationRepository.findByJobIdOrderByAppliedAtDesc(jobId));
    }

    @Override
    @Transactional(readOnly = true)
    public RecruitmentStats getRecruitmentStats(UUID hrId, UUID jobId, String bearerToken,
            RecruitmentStats.Period period) {
        requireActiveHr(hrId);
        List<JobSnapshot> owned = ownedJobs(hrId, bearerToken);
        List<JobSnapshot> selected = filterJobs(owned, jobId);
        List<UUID> ids = selected.stream().map(JobSnapshot::getId).toList();
        var events = ids.isEmpty() ? List.<JobApplicationRepository.RecruitmentEvent>of()
                : applicationRepository.findRecruitmentEvents(ids, period.start(), period.end(), ApplicationStatus.HIRED);
        return RecruitmentStats.summarize(owned, selected, events, period);
    }

    @Override
    @Transactional(readOnly = true)
    public RecruitmentStats.Detail getRecruitmentDetails(UUID hrId, UUID jobId, String bearerToken,
            RecruitmentStats.Period period, RecruitmentStats.Metric metric, int page) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be non-negative");
        }
        List<JobSnapshot> jobs;
        if (jobId == null) {
            requireActiveHr(hrId);
            jobs = ownedJobs(hrId, bearerToken);
        } else {
            jobs = List.of(requireOwnedJob(hrId, jobId, bearerToken));
        }
        List<UUID> ids = jobs.stream().map(JobSnapshot::getId).toList();
        if (ids.isEmpty()) {
            return new RecruitmentStats.Detail(List.of(), Map.of(), 0, 0);
        }
        boolean hired = metric == RecruitmentStats.Metric.HIRED;
        var pageable = PageRequest.of(page, 25, Sort.by(Sort.Direction.DESC, hired ? "hiredAt" : "appliedAt", "id"));
        Page<JobApplication> applications = hired
                ? applicationRepository.findByJobIdInAndStatusAndHiredAtGreaterThanEqualAndHiredAtLessThan(
                        ids, ApplicationStatus.HIRED, period.start(), period.end(), pageable)
                : applicationRepository.findByJobIdInAndAppliedAtGreaterThanEqualAndAppliedAtLessThan(
                        ids, period.start(), period.end(), pageable);
        Map<UUID, String> titles = jobs.stream().collect(Collectors.toMap(JobSnapshot::getId, JobSnapshot::getTitle));
        return new RecruitmentStats.Detail(toHrResponses(applications.getContent()), titles,
                applications.getTotalElements(), applications.getTotalPages());
    }

    private List<JobSnapshot> ownedJobs(UUID hrId, String bearerToken) {
        return jobServiceClient.getOwnedJobs(bearerToken).stream()
                .filter(job -> hrId.equals(job.getCreatedBy())).toList();
    }

    private static List<JobSnapshot> filterJobs(List<JobSnapshot> jobs, UUID jobId) {
        if (jobId == null) {
            return jobs;
        }
        return List.of(jobs.stream().filter(job -> jobId.equals(job.getId())).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Owned job not found")));
    }

    private List<JobApplicationResponse> toHrResponses(List<JobApplication> applications) {
        Map<UUID, User> applicants = userRepository
                .findAllById(applications.stream().map(JobApplication::getApplicantId).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return applications.stream()
                .map(application -> toResponse(application, applicants.get(application.getApplicantId())))
                .map(JobApplicationServiceImpl::hideWithdrawnDetails)
                .toList();
    }

    @Override
    @Transactional
    public void withdraw(UUID applicantId, UUID applicationId) {
        JobApplication application = applicationRepository.findByIdAndApplicantId(applicationId, applicantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
        ApplicationStatus previous = application.getStatus();
        if (!previous.withdrawable()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Application cannot be withdrawn in its current status");
        }
        application.setStatus(ApplicationStatus.WITHDRAWN);
        JobApplication saved = applicationRepository.saveAndFlush(application);
        eventPublisher.publish(JobApplicationEventType.WITHDRAWN, saved.getId(),
                eventData(saved, userRepository.findById(applicantId).orElse(null), previous, null));
    }

    @Override
    @Transactional
    public JobApplicationResponse updateStatus(UUID hrId, UUID applicationId, ApplicationStatus status,
            String bearerToken) {
        JobApplication application = applicationRepository.findForStatusUpdate(applicationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
        requireOwnedJob(hrId, application.getJobId(), bearerToken);

        ApplicationStatus previous = application.getStatus();
        if (previous == status) {
            return toResponse(application, userRepository.findById(application.getApplicantId()).orElse(null));
        }
        if (!previous.hrCanMoveTo(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot change application status from " + previous + " to " + status);
        }
        application.setStatus(status);
        if (status == ApplicationStatus.HIRED) {
            application.setHiredAt(Instant.now());
        }
        JobApplication saved = applicationRepository.saveAndFlush(application);
        User applicant = userRepository.findById(saved.getApplicantId()).orElse(null);
        eventPublisher.publish(JobApplicationEventType.STATUS_CHANGED, saved.getId(),
                eventData(saved, applicant, previous, null));
        log.info("HR {} chuyển đơn {} từ {} sang {}", hrId, applicationId, previous, status);
        return toResponse(saved, applicant);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hrCanViewAttachment(UUID hrId, UUID attachmentId, String bearerToken) {
        // Đơn đã rút không còn cho HR xem file CV
        for (UUID jobId : applicationRepository.findByCvAttachmentId(attachmentId).stream()
                .filter(application -> application.getStatus() != ApplicationStatus.WITHDRAWN)
                .map(JobApplication::getJobId).distinct().toList()) {
            try {
                JobServiceClient.JobSnapshot job = jobServiceClient.getJob(jobId, bearerToken);
                if (hrId.equals(job.getCreatedBy())) {
                    return true;
                }
            } catch (ResponseStatusException ex) {
                if (ex.getStatusCode().value() != 404) {
                    throw ex;
                }
            }
        }
        return false;
    }

    @Override
    @Transactional
    public int onJobDeleted(UUID jobId) {
        int changed = 0;
        for (JobApplication application : applicationRepository.findByJobIdOrderById(jobId)) {
            ApplicationStatus previous = application.getStatus();
            if (previous.terminal()) {
                continue;
            }
            application.setStatus(ApplicationStatus.JOB_REMOVED);
            JobApplication saved = applicationRepository.saveAndFlush(application);
            eventPublisher.publish(JobApplicationEventType.STATUS_CHANGED, saved.getId(),
                    eventData(saved, userRepository.findById(saved.getApplicantId()).orElse(null), previous, null));
            changed++;
        }
        if (changed > 0) {
            log.info("Job {} đã bị xóa: chuyển {} đơn sang JOB_REMOVED", jobId, changed);
        }
        return changed;
    }

    private UUID acceptInvitation(JobInvitation invitation, UUID applicationId) {
        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setApplicationId(applicationId);
        invitation.setRespondedAt(Instant.now());
        invitationRepository.save(invitation);
        return invitation.getId();
    }

    /** Người gọi phải là HR đang hoạt động và là người tạo job (kiểm tra qua job-service bằng token của HR). */
    private JobSnapshot requireOwnedJob(UUID hrId, UUID jobId, String bearerToken) {
        requireActiveHr(hrId);
        JobSnapshot job = jobServiceClient.getJob(jobId, bearerToken);
        if (!hrId.equals(job.getCreatedBy())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the HR who created the job can manage its applicants");
        }
        return job;
    }

    private void requireActiveHr(UUID hrId) {
        userRepository.findById(hrId)
                .filter(user -> user.isActive() && !user.isDeleted() && user.getRole() == UserRole.HR)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Only active HR accounts can manage job applicants"));

    }

    private static JobApplicationEventData eventData(JobApplication application, User applicant,
            ApplicationStatus previousStatus, UUID invitationId) {
        return new JobApplicationEventData(
                application.getId(), application.getJobId(), application.getApplicantId(),
                applicantName(applicant), application.getCvAttachmentId(), application.getCoverLetter(),
                application.getStatus(), previousStatus, application.getAppliedAt(), application.getUpdatedAt(),
                invitationId);
    }

    /**
     * Ứng viên đã rút đơn: HR chỉ còn thấy tên và trạng thái, không còn email, thư giới thiệu và file CV.
     * Ứng viên nộp lại thì thấy lại như thường.
     */
    private static JobApplicationResponse hideWithdrawnDetails(JobApplicationResponse response) {
        if (response.getStatus() == ApplicationStatus.WITHDRAWN) {
            response.setApplicantEmail(null);
            response.setCoverLetter(null);
            response.setCvAttachmentId(null);
        }
        return response;
    }

    private static String applicantName(User applicant) {
        if (applicant == null) {
            return null;
        }
        String fullName = applicant.getFullName();
        return fullName == null || fullName.isBlank() ? applicant.getUserName() : fullName.trim();
    }

    private JobApplicationResponse toResponse(JobApplication application, User applicant) {
        JobApplicationResponse response = new JobApplicationResponse();
        response.setId(application.getId());
        response.setJobId(application.getJobId());
        response.setApplicantId(application.getApplicantId());
        response.setApplicantName(applicantName(applicant));
        response.setApplicantEmail(applicant == null ? null : applicant.getEmail());
        response.setCvAttachmentId(application.getCvAttachmentId());
        response.setCoverLetter(application.getCoverLetter());
        response.setStatus(application.getStatus());
        response.setAppliedAt(application.getAppliedAt());
        response.setHiredAt(application.getHiredAt());
        response.setUpdatedAt(application.getUpdatedAt());
        return response;
    }

    private UUID resolveCvAttachmentId(UUID applicantId, ApplyJobRequest request) {
        UUID cvAttachmentId = request == null ? null : request.getCvAttachmentId();

        if (cvAttachmentId == null) {
            cvAttachmentId = cvProfileRepository.findById(applicantId)
                    .map(CVProfile::getCvAttachmentId)
                    .orElse(null);
        }

        if (cvAttachmentId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "cvAttachmentId is required or must be configured in your CV profile");
        }

        Attachment attachment = attachmentRepository.findById(cvAttachmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "CV attachment not found"));
        if (!applicantId.equals(attachment.getCreatedBy())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "CV attachment does not belong to the applicant");
        }
        return cvAttachmentId;
    }
}
