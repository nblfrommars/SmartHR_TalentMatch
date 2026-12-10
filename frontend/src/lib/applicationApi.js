import { apiRequest } from "./api";

export const applicationApi = {
  /** body: { coverLetter, cvAttachmentId? } — bỏ trống cvAttachmentId thì backend dùng CV trong hồ sơ. */
  apply: (jobId, body, getToken) =>
    apiRequest(`/api/v1/applications/jobs/${jobId}`, { method: "POST", body, getToken }),
  mine: (getToken) => apiRequest("/api/v1/applications/me", { getToken }),
  withdraw: (id, getToken) => apiRequest(`/api/v1/applications/${id}`, { method: "DELETE", getToken }),
  /** HR: danh sách đơn của một tin do chính mình đăng (user-cv kiểm tra quyền sở hữu qua job-service). */
  forJob: (jobId, getToken) => apiRequest(`/api/v1/applications/jobs/${jobId}`, { getToken }),
  /** HR: đổi trạng thái đơn (ứng viên nhận thông báo). */
  setStatus: (id, status, getToken) =>
    apiRequest(`/api/v1/applications/${id}/status`, { method: "PATCH", body: { status }, getToken }),
};

export const APPLICATION_STATUS = {
  APPLIED: { label: "Đã nộp", tone: "brand" },
  REVIEWING: { label: "Đang xem xét", tone: "accent" },
  SHORTLISTED: { label: "Vào vòng trong", tone: "success" },
  REJECTED: { label: "Không phù hợp", tone: "neutral" },
  HIRED: { label: "Đã tuyển", tone: "success" },
  WITHDRAWN: { label: "Đã rút", tone: "neutral" },
  JOB_REMOVED: { label: "Tin đã bị gỡ", tone: "neutral" },
};

export const WITHDRAWABLE = ["APPLIED", "REVIEWING", "SHORTLISTED"];

/** Trạng thái HR được chuyển tới (giống ApplicationStatus.java của user-cv). */
export const HR_NEXT_STATUS = {
  APPLIED: ["REVIEWING", "SHORTLISTED", "REJECTED"],
  REVIEWING: ["SHORTLISTED", "REJECTED"],
  SHORTLISTED: ["HIRED", "REJECTED"],
};
