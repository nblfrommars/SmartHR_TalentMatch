-- Lời mời ứng tuyển (user-cv phát job_invitation.* trên job.application.events)
ALTER TABLE notifications DROP CONSTRAINT chk_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT chk_notifications_type CHECK (type IN (
    'APPLICATION_RECEIVED',        -- HR: có người apply (kể cả ứng viên đồng ý lời mời)
    'APPLICATION_WITHDRAWN',       -- HR: ứng viên rút đơn
    'APPLICATION_STATUS_CHANGED',  -- USER: HR đổi trạng thái đơn / tin bị gỡ
    'JOB_EXPIRED',                 -- HR: job hết hạn và bị đóng
    'INVITATION_RECEIVED',         -- USER: HR mời ứng tuyển
    'INVITATION_CANCELLED',        -- USER: HR hủy lời mời
    'INVITATION_DECLINED'          -- HR: ứng viên từ chối lời mời
));
