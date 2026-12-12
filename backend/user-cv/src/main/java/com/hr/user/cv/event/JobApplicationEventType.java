package com.hr.user.cv.event;

public enum JobApplicationEventType {
    CREATED("job_application.created"),
    /** HR đổi trạng thái đơn, hoặc job bị xóa (JOB_REMOVED). notification-service báo cho ứng viên. */
    STATUS_CHANGED("job_application.status_changed"),
    /** Ứng viên rút đơn. notification-service báo cho HR. */
    WITHDRAWN("job_application.withdrawn"),
    /** HR mời ứng viên ứng tuyển. notification-service báo cho ứng viên. */
    INVITATION_CREATED("job_invitation.created"),
    /** HR hủy lời mời đang chờ. notification-service báo cho ứng viên. */
    INVITATION_CANCELLED("job_invitation.cancelled"),
    /** Ứng viên từ chối lời mời. notification-service báo cho HR. Đồng ý thì phát job_application.created có invitationId. */
    INVITATION_DECLINED("job_invitation.declined");

    public static final String TOPIC = "job.application.events";

    private final String value;

    JobApplicationEventType(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
