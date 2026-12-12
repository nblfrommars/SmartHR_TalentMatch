import { findJobSnapshot } from '../../jobs/job-snapshot-repo.js';
import { insertNotification } from '../../notifications/notification-repo.js';
import { PoisonMessageError, requireUuids } from '../envelope.js';

export const APPLICATION_EVENTS_TOPIC = 'job.application.events';

/** Chưa có snapshot của job (job.events chưa tới): lỗi tạm thời, thử lại sau. */
export class JobSnapshotMissingError extends Error {
  name = 'JobSnapshotMissingError';
}

/**
 * Topic job.application.events (user-cv):
 * - job_application.created        -> HR: APPLICATION_RECEIVED
 * - job_application.withdrawn      -> HR: APPLICATION_WITHDRAWN
 * - job_application.status_changed -> ứng viên: APPLICATION_STATUS_CHANGED
 * - job_invitation.created          -> ứng viên: INVITATION_RECEIVED
 * - job_invitation.cancelled        -> ứng viên: INVITATION_CANCELLED
 * - job_invitation.declined         -> HR: INVITATION_DECLINED
 * Ứng viên đồng ý lời mời thì user-cv phát job_application.created có invitationId (HR: APPLICATION_RECEIVED).
 * Event lời mời đã có sẵn jobTitle và hrId nên không cần snapshot job.
 */
export async function handleApplicationEvent(pool, envelope) {
  switch (envelope.type) {
    case 'job_application.created':
      return handleApplicationCreated(pool, envelope);
    case 'job_application.withdrawn':
      return handleApplicationWithdrawn(pool, envelope);
    case 'job_application.status_changed':
      return handleStatusChanged(pool, envelope);
    case 'job_invitation.created':
    case 'job_invitation.cancelled':
    case 'job_invitation.declined':
      return handleInvitationEvent(pool, envelope);
    default:
      return false;
  }
}

/** Tên hiển thị của trạng thái đơn (ApplicationStatus.java của user-cv). */
export const STATUS_LABELS = Object.freeze({
  APPLIED: 'Đã nộp',
  REVIEWING: 'Đang xem xét',
  SHORTLISTED: 'Vào vòng trong',
  REJECTED: 'Không phù hợp',
  HIRED: 'Trúng tuyển',
  WITHDRAWN: 'Đã rút',
  JOB_REMOVED: 'Tin tuyển dụng đã bị gỡ',
});

/** Event cũ có thể chưa có applicantName; khi đó ghi "Một ứng viên". */
function applicantNameOf(data) {
  if (typeof data.applicantName !== 'string') return null;
  const name = data.applicantName.trim();
  return name ? name.slice(0, 100) : null;
}

async function handleApplicationCreated(pool, envelope) {
  const { data } = envelope;
  requireUuids(data, ['applicationId', 'jobId', 'applicantId'], envelope.type);

  const job = await findJobSnapshot(pool, data.jobId);
  if (!job) {
    throw new JobSnapshotMissingError(`Chưa có snapshot cho job ${data.jobId}`);
  }

  const applicantName = applicantNameOf(data);
  const fromInvitation = typeof data.invitationId === 'string' && data.invitationId.length > 0;
  await insertNotification(pool, {
    recipientId: job.hr_user_id,
    type: 'APPLICATION_RECEIVED',
    title: fromInvitation ? 'Ứng viên nhận lời mời' : 'Có ứng viên mới',
    body: fromInvitation
      ? `${applicantName ?? 'Một ứng viên'} đã đồng ý lời mời và ứng tuyển vào "${job.title}".`
      : `${applicantName ?? 'Một ứng viên'} vừa ứng tuyển vào "${job.title}".`,
    entityType: 'APPLICATION',
    entityId: data.applicationId,
    // FE dùng jobId để mở danh sách ứng viên (GET /api/v1/applications/jobs/{jobId} của user-cv)
    // và applicationId để làm nổi bật đơn vừa nộp
    data: {
      applicationId: data.applicationId,
      jobId: data.jobId,
      jobTitle: job.title,
      applicantId: data.applicantId,
      applicantName,
      appliedAt: data.appliedAt ?? null,
      invitationId: fromInvitation ? data.invitationId : null,
    },
    sourceEventId: envelope.eventId,
  });
  return true;
}

async function requireJob(pool, jobId) {
  const job = await findJobSnapshot(pool, jobId);
  if (!job) {
    throw new JobSnapshotMissingError(`Chưa có snapshot cho job ${jobId}`);
  }
  return job;
}

async function handleApplicationWithdrawn(pool, envelope) {
  const { data } = envelope;
  requireUuids(data, ['applicationId', 'jobId', 'applicantId'], envelope.type);
  const job = await requireJob(pool, data.jobId);
  const applicantName = applicantNameOf(data);
  await insertNotification(pool, {
    recipientId: job.hr_user_id,
    type: 'APPLICATION_WITHDRAWN',
    title: 'Ứng viên rút đơn',
    body: `${applicantName ?? 'Một ứng viên'} đã rút đơn ứng tuyển vào "${job.title}".`,
    entityType: 'APPLICATION',
    entityId: data.applicationId,
    data: {
      applicationId: data.applicationId,
      jobId: data.jobId,
      jobTitle: job.title,
      applicantId: data.applicantId,
      applicantName,
    },
    sourceEventId: envelope.eventId,
  });
  return true;
}

/**
 * HR đổi trạng thái đơn, hoặc job bị xóa (status JOB_REMOVED). Người nhận là ứng viên.
 * Snapshot job có thể đã bị đánh dấu DELETED nhưng vẫn còn tên job (giữ 30 ngày).
 */
async function handleStatusChanged(pool, envelope) {
  const { data } = envelope;
  requireUuids(data, ['applicationId', 'jobId', 'applicantId'], envelope.type);
  const status = typeof data.status === 'string' ? data.status : null;
  if (!status || !(status in STATUS_LABELS)) {
    throw new PoisonMessageError(`${envelope.type}: status không hợp lệ (${data.status})`);
  }
  const job = await requireJob(pool, data.jobId);
  const label = STATUS_LABELS[status];
  const body = status === 'JOB_REMOVED'
    ? `Tin tuyển dụng "${job.title}" đã bị gỡ, đơn ứng tuyển của bạn không còn được xét.`
    : `Đơn ứng tuyển vào "${job.title}" chuyển sang trạng thái: ${label}.`;
  await insertNotification(pool, {
    recipientId: data.applicantId,
    type: 'APPLICATION_STATUS_CHANGED',
    title: status === 'HIRED' ? 'Chúc mừng, bạn đã trúng tuyển' : 'Cập nhật đơn ứng tuyển',
    body,
    entityType: 'APPLICATION',
    entityId: data.applicationId,
    // FE dùng applicationId / jobId để mở trang "Đơn ứng tuyển của tôi"
    data: {
      applicationId: data.applicationId,
      jobId: data.jobId,
      jobTitle: job.title,
      status,
      previousStatus: typeof data.previousStatus === 'string' ? data.previousStatus : null,
    },
    sourceEventId: envelope.eventId,
  });
  return true;
}

const INVITATION_NOTIFICATIONS = Object.freeze({
  'job_invitation.created': {
    to: 'candidate',
    type: 'INVITATION_RECEIVED',
    title: 'Bạn được mời ứng tuyển',
    body: (jobTitle) => `Nhà tuyển dụng mời bạn ứng tuyển vào "${jobTitle}".`,
  },
  'job_invitation.cancelled': {
    to: 'candidate',
    type: 'INVITATION_CANCELLED',
    title: 'Lời mời đã bị hủy',
    body: (jobTitle) => `Nhà tuyển dụng đã hủy lời mời ứng tuyển vào "${jobTitle}".`,
  },
  'job_invitation.declined': {
    to: 'hr',
    type: 'INVITATION_DECLINED',
    title: 'Ứng viên từ chối lời mời',
    body: (jobTitle) => `Một ứng viên đã từ chối lời mời ứng tuyển vào "${jobTitle}".`,
  },
});

async function handleInvitationEvent(pool, envelope) {
  const { data } = envelope;
  requireUuids(data, ['invitationId', 'jobId', 'hrId', 'candidateId'], envelope.type);
  const spec = INVITATION_NOTIFICATIONS[envelope.type];
  const jobTitle = typeof data.jobTitle === 'string' && data.jobTitle.trim()
    ? data.jobTitle.trim().slice(0, 200)
    : 'tin tuyển dụng';
  // Lời nhắn của HR chỉ gửi kèm khi mời; cắt bớt để payload pg_notify không quá lớn
  const message = envelope.type === 'job_invitation.created' && typeof data.message === 'string'
    ? data.message.trim().slice(0, 500) || null
    : null;
  await insertNotification(pool, {
    recipientId: spec.to === 'hr' ? data.hrId : data.candidateId,
    type: spec.type,
    title: spec.title,
    body: spec.body(jobTitle),
    entityType: 'INVITATION',
    entityId: data.invitationId,
    // FE: ứng viên mở /me/invitations, HR mở trang gợi ý ứng viên của job
    data: { invitationId: data.invitationId, jobId: data.jobId, jobTitle, message },
    sourceEventId: envelope.eventId,
  });
  return true;
}
