package com.hr.user.cv.event;

public enum JobApplicationEventType {
    CREATED("job_application.created"),
    /** HR đổi trạng thái đơn, hoặc job bị xóa (JOB_REMOVED). notification-service báo cho ứng viên. */
    STATUS_CHANGED("job_application.status_changed"),
    /** Ứng viên rút đơn. notification-service báo cho HR. */
    WITHDRAWN("job_application.withdrawn");

    public static final String TOPIC = "job.application.events";

    private final String value;

    JobApplicationEventType(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
