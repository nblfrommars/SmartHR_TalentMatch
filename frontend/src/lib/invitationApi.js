import { ApiError, apiRequest, errorText } from "./api";

const BASE = "/api/v1/invitations";

// Lời mời ứng tuyển (user-cv): HR mời ứng viên từ trang "Gợi ý ứng viên", ứng viên đồng ý / từ chối.
export const invitationApi = {
  /** HR: { jobId, candidateId, message? } — candidateId là cvId trong kết quả gợi ý ứng viên. */
  invite: (body, getToken) => apiRequest(BASE, { method: "POST", body, getToken }),
  cancel: (id, getToken) => apiRequest(`${BASE}/${id}`, { method: "DELETE", getToken }),
  /** HR: lời mời của một tin do mình đăng. */
  forJob: (jobId, getToken) => apiRequest(`${BASE}/jobs/${jobId}`, { getToken }),
  /** Ứng viên: lời mời của mình. */
  mine: (getToken) => apiRequest(`${BASE}/me`, { getToken }),
  accept: (id, getToken) => apiRequest(`${BASE}/${id}/accept`, { method: "POST", getToken }),
  decline: (id, getToken) => apiRequest(`${BASE}/${id}/decline`, { method: "POST", getToken }),
};

export const INVITATION_STATUS = {
  PENDING: { label: "Chờ trả lời", tone: "accent" },
  ACCEPTED: { label: "Đã đồng ý", tone: "success" },
  DECLINED: { label: "Đã từ chối", tone: "neutral" },
  CANCELLED: { label: "Đã hủy", tone: "neutral" },
  EXPIRED: { label: "Hết hiệu lực", tone: "neutral" },
};

export const INVITATION_MESSAGE_MAX = 500;

/** Thông điệp tiếng Việt cho các lỗi thường gặp khi mời / trả lời lời mời. */
export function invitationErrorText(error) {
  if (error instanceof ApiError) {
    const server = error.serverMessage || "";
    if (error.status === 409 && /already applied/i.test(server)) return "Ứng viên đã ứng tuyển vào tin này.";
    if (error.status === 409 && /already been invited/i.test(server)) return "Ứng viên này đã được mời.";
    if (error.status === 409 && /not open/i.test(server)) return "Tin tuyển dụng đã đóng hoặc hết hạn.";
    if (error.status === 409 && /no longer pending/i.test(server)) return "Lời mời không còn ở trạng thái chờ trả lời.";
    if (error.status === 400 && /cvAttachmentId/i.test(server)) {
      return "Bạn cần tải file CV lên trong Hồ sơ CV trước khi đồng ý lời mời.";
    }
    if (error.status === 404) return "Không tìm thấy lời mời hoặc ứng viên (có thể ứng viên đã tắt cho phép tìm thấy).";
  }
  return errorText(error);
}
