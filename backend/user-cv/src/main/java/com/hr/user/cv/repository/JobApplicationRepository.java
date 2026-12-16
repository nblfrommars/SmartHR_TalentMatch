package com.hr.user.cv.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.hr.user.cv.entity.JobApplication;
import com.hr.user.cv.enums.ApplicationStatus;

import jakarta.persistence.LockModeType;

public interface JobApplicationRepository extends JpaRepository<JobApplication, UUID> {

    boolean existsByJobIdAndApplicantId(UUID jobId, UUID applicantId);

    List<JobApplication> findByApplicantIdOrderByAppliedAtDesc(UUID applicantId);

    List<JobApplication> findByJobIdOrderByAppliedAtDesc(UUID jobId);

    @Query("""
            select a.jobId as jobId, a.appliedAt as appliedAt, a.hiredAt as hiredAt, a.status as status
            from JobApplication a
            where a.jobId in :jobIds and (
                (a.appliedAt >= :start and a.appliedAt < :end)
                or (a.status = :hiredStatus and a.hiredAt >= :start and a.hiredAt < :end))
            """)
    List<RecruitmentEvent> findRecruitmentEvents(@Param("jobIds") Collection<UUID> jobIds,
            @Param("start") Instant start, @Param("end") Instant end,
            @Param("hiredStatus") ApplicationStatus hiredStatus);

    Page<JobApplication> findByJobIdInAndAppliedAtGreaterThanEqualAndAppliedAtLessThan(
            Collection<UUID> jobIds, Instant start, Instant end, Pageable pageable);

    Page<JobApplication> findByJobIdInAndStatusAndHiredAtGreaterThanEqualAndHiredAtLessThan(
            Collection<UUID> jobIds, ApplicationStatus status, Instant start, Instant end, Pageable pageable);

    interface RecruitmentEvent {
        UUID getJobId();

        Instant getAppliedAt();

        Instant getHiredAt();

        ApplicationStatus getStatus();
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<JobApplication> findByIdAndApplicantId(UUID id, UUID applicantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from JobApplication a where a.id = :id")
    Optional<JobApplication> findForStatusUpdate(@Param("id") UUID id);

    Optional<JobApplication> findByJobIdAndApplicantId(UUID jobId, UUID applicantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<JobApplication> findByJobIdOrderById(UUID jobId);

    List<JobApplication> findByCvAttachmentId(UUID cvAttachmentId);

    /** File CV còn được dùng trong một đơn chưa rút (HR vẫn cần xem). */
    boolean existsByCvAttachmentIdAndStatusNot(UUID cvAttachmentId, ApplicationStatus status);
}
