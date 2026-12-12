import { apiRequest, toQuery } from "./api";

/** ai-matching qua gateway (/api/v1/ai/** -> /ai/**). Service tự verify token của người gọi. */
export const aiApi = {
  /** USER: gợi ý việc làm theo CV của chính mình (cvId = userId). */
  recommendJobs: (cvId, getToken, params = {}) =>
    apiRequest(`/api/v1/ai/recommendations/jobs${toQuery({ cvId, ...params })}`, { getToken }),
  /** HR: CV phù hợp với một tin của mình (chỉ CV ứng viên cho phép tìm thấy). */
  searchCandidates: (jobId, getToken, params = {}) =>
    apiRequest(`/api/v1/ai/search/candidates${toQuery({ jobId, ...params })}`, { getToken }),
  /** Mức độ phù hợp giữa một CV và một job. */
  matchScore: (cvId, jobId, getToken) =>
    apiRequest(`/api/v1/ai/match-score${toQuery({ cvId, jobId })}`, { getToken }),
};

/** Điểm 0..1 -> phần trăm làm tròn. */
export function scorePercent(score) {
  if (typeof score !== "number" || Number.isNaN(score)) return null;
  return Math.round(Math.max(0, Math.min(1, score)) * 100);
}

export function scoreTone(score) {
  const percent = scorePercent(score) ?? 0;
  if (percent >= 70) return "success";
  if (percent >= 45) return "accent";
  return "neutral";
}
