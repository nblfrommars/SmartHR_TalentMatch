package com.hr.user.cv.enums;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum ApplicationStatus {
    APPLIED,
    REVIEWING,
    SHORTLISTED,
    REJECTED,
    HIRED,
    WITHDRAWN,
    /** Job đã bị HR xóa nên đơn không còn được xét. */
    JOB_REMOVED;

    /** Trạng thái HR được chuyển tới, tính từ trạng thái hiện tại. */
    private static final Map<ApplicationStatus, Set<ApplicationStatus>> HR_TRANSITIONS = Map.of(
            APPLIED, EnumSet.of(REVIEWING, SHORTLISTED, REJECTED),
            REVIEWING, EnumSet.of(SHORTLISTED, REJECTED),
            SHORTLISTED, EnumSet.of(HIRED, REJECTED));

    public boolean hrCanMoveTo(ApplicationStatus target) {
        return HR_TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }

    /** Ứng viên còn rút đơn được. */
    public boolean withdrawable() {
        return this == APPLIED || this == REVIEWING || this == SHORTLISTED;
    }

    /** Đơn đã kết thúc (không còn được xét). */
    public boolean terminal() {
        return this == REJECTED || this == HIRED || this == WITHDRAWN || this == JOB_REMOVED;
    }
}
