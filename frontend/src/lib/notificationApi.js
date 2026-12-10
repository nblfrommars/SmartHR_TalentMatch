import { apiRequest, toQuery } from "./api";

const BASE = "/api/v1/notifications";

// notification-service (qua api-gateway). Mọi API chỉ thao tác trên thông báo của người đang đăng nhập.
export const notificationApi = {
  /** { items: NotificationDto[], nextCursor: string | null } */
  list: ({ limit = 20, cursor } = {}, getToken) => apiRequest(`${BASE}${toQuery({ limit, cursor })}`, { getToken }),
  /** { count } */
  unreadCount: (getToken) => apiRequest(`${BASE}/unread-count`, { getToken }),
  markRead: (id, getToken) => apiRequest(`${BASE}/${id}/read`, { method: "PATCH", getToken }),
  /** { updated } */
  markAllRead: (getToken) => apiRequest(`${BASE}/read-all`, { method: "PATCH", getToken }),
};

/** Trang cần mở khi bấm vào thông báo (xem notification-service/EVENTS.md). */
export function notificationLink(notification) {
  const data = notification?.data || {};
  switch (notification?.type) {
    case "APPLICATION_RECEIVED":
    case "APPLICATION_WITHDRAWN":
      return data.jobId
        ? `/hr/jobs/${data.jobId}/applicants${data.applicationId ? `?highlight=${data.applicationId}` : ""}`
        : null;
    case "JOB_EXPIRED":
      // HR mở danh sách ứng viên của tin vừa hết hạn (user-cv nay xem được cả tin đã đóng)
      return data.jobId ? `/hr/jobs/${data.jobId}/applicants` : null;
    case "APPLICATION_STATUS_CHANGED":
      return "/me/applications";
    case "INVITATION_RECEIVED":
    case "INVITATION_CANCELLED":
      return "/me/invitations";
    case "INVITATION_DECLINED":
      return data.jobId ? `/hr/jobs/${data.jobId}/matches` : null;
    default:
      if (notification?.entityType === "JOB" && notification.entityId) return `/jobs/${notification.entityId}`;
      return null;
  }
}
