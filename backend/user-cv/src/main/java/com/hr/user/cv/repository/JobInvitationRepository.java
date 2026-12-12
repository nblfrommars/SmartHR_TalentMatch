package com.hr.user.cv.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.hr.user.cv.entity.JobInvitation;
import com.hr.user.cv.enums.InvitationStatus;

public interface JobInvitationRepository extends JpaRepository<JobInvitation, UUID> {

    Optional<JobInvitation> findByJobIdAndCandidateId(UUID jobId, UUID candidateId);

    Optional<JobInvitation> findByIdAndCandidateId(UUID id, UUID candidateId);

    Optional<JobInvitation> findByIdAndHrId(UUID id, UUID hrId);

    List<JobInvitation> findByCandidateIdOrderByInvitedAtDesc(UUID candidateId);

    List<JobInvitation> findByJobIdOrderByInvitedAtDesc(UUID jobId);

    List<JobInvitation> findByJobIdAndStatus(UUID jobId, InvitationStatus status);
}
