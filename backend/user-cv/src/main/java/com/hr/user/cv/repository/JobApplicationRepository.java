package com.hr.user.cv.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.hr.user.cv.entity.JobApplication;
import com.hr.user.cv.enums.ApplicationStatus;

public interface JobApplicationRepository extends JpaRepository<JobApplication, UUID> {

    boolean existsByJobIdAndApplicantId(UUID jobId, UUID applicantId);

    List<JobApplication> findByApplicantIdOrderByAppliedAtDesc(UUID applicantId);

    List<JobApplication> findByJobIdOrderByAppliedAtDesc(UUID jobId);

    Optional<JobApplication> findByIdAndApplicantId(UUID id, UUID applicantId);

    Optional<JobApplication> findByJobIdAndApplicantId(UUID jobId, UUID applicantId);

    List<JobApplication> findByJobId(UUID jobId);

    List<JobApplication> findByCvAttachmentId(UUID cvAttachmentId);

    /** File CV còn được dùng trong một đơn chưa rút (HR vẫn cần xem). */
    boolean existsByCvAttachmentIdAndStatusNot(UUID cvAttachmentId, ApplicationStatus status);
}
