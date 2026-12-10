package com.hr.user.cv.enums;

/** Trạng thái lời mời ứng tuyển HR gửi cho ứng viên (từ trang Gợi ý ứng viên). */
public enum InvitationStatus {
    /** Chờ ứng viên trả lời. */
    PENDING,
    /** Ứng viên đồng ý: đơn ứng tuyển đã được tạo ({@code applicationId}). */
    ACCEPTED,
    DECLINED,
    /** HR hủy khi ứng viên chưa trả lời. */
    CANCELLED,
    /** Tin đã đóng, hết hạn hoặc bị xóa trước khi ứng viên trả lời. */
    EXPIRED;

    /** Đã kết thúc: HR được mời lại (dùng lại đúng dòng cũ). */
    public boolean reinvitable() {
        return this == DECLINED || this == CANCELLED || this == EXPIRED;
    }
}
