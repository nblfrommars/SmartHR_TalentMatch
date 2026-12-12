package com.hr.user.cv.event;

import java.time.Instant;
import java.util.UUID;

import com.hr.user.cv.enums.InvitationStatus;

/** Dữ liệu các event job_invitation.* trên topic job.application.events. */
public record JobInvitationEventData(
        UUID invitationId,
        UUID jobId,
        String jobTitle,
        UUID hrId,
        UUID candidateId,
        String message,
        InvitationStatus status,
        Instant invitedAt) {
}
