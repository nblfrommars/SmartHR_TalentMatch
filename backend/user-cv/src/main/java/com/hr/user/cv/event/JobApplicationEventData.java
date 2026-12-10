package com.hr.user.cv.event;

import java.time.Instant;
import java.util.UUID;

import com.hr.user.cv.enums.ApplicationStatus;

/**
 * Dữ liệu chung cho mọi event trên job.application.events.
 * {@code previousStatus} chỉ có với status_changed / withdrawn.
 */
public record JobApplicationEventData(
        UUID applicationId,
        UUID jobId,
        UUID applicantId,
        String applicantName,
        UUID cvAttachmentId,
        String coverLetter,
        ApplicationStatus status,
        ApplicationStatus previousStatus,
        Instant appliedAt,
        Instant updatedAt) {
}
