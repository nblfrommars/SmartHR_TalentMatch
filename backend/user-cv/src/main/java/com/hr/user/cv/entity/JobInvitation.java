package com.hr.user.cv.entity;

import java.time.Instant;
import java.util.UUID;

import com.hr.user.cv.enums.InvitationStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Lời mời ứng tuyển: mỗi cặp (job, ứng viên) có một dòng, mời lại thì dùng lại dòng cũ. */
@Entity
@Table(name = "job_invitation",
        uniqueConstraints = @UniqueConstraint(name = "uk_job_invitation_job_candidate",
                columnNames = { "job_id", "candidate_id" }),
        indexes = @Index(name = "idx_job_invitation_candidate", columnList = "candidate_id"))
@Getter
@Setter
@NoArgsConstructor
public class JobInvitation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // Tham chiếu mềm tới job-service (khác database, không có FK)
    @Column(name = "job_id", nullable = false)
    private UUID jobId;

    // Tên tin lúc mời, để ứng viên xem danh sách lời mời mà không phải gọi job-service
    @Column(name = "job_title", nullable = false)
    private String jobTitle;

    @Column(name = "hr_id", nullable = false)
    private UUID hrId;

    @Column(name = "candidate_id", nullable = false)
    private UUID candidateId;

    @Column(length = 500)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InvitationStatus status = InvitationStatus.PENDING;

    // Đơn được tạo khi ứng viên đồng ý
    @Column(name = "application_id")
    private UUID applicationId;

    @Column(name = "invited_at", nullable = false)
    private Instant invitedAt;

    @Column(name = "responded_at")
    private Instant respondedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prepareForInsert() {
        Instant now = Instant.now();
        if (invitedAt == null) {
            invitedAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void prepareForUpdate() {
        updatedAt = Instant.now();
    }
}
