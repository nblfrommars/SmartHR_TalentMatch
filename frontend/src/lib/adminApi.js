import { apiRequest } from "./api";

const SKILLS = "/api/v1/skills/admin";

// Chỉ role ADMIN. Không có tạo user và cấu hình địa điểm (đã bỏ theo quyết định của nhóm).
export const adminApi = {
  skills: (q, page, getToken) =>
    apiRequest(`${SKILLS}?${new URLSearchParams({ q, page })}`, { getToken }),
  saveSkill: (id, body, getToken) =>
    apiRequest(id ? `${SKILLS}/${id}` : SKILLS, { method: id ? "PUT" : "POST", body, getToken }),
  hideSkill: (id, getToken) => apiRequest(`${SKILLS}/${id}`, { method: "DELETE", getToken }),
  skillAliases: (id, getToken) => apiRequest(`${SKILLS}/${id}/aliases`, { getToken }),
  saveSkillAlias: (id, aliasId, body, getToken) =>
    apiRequest(`${SKILLS}/${id}/aliases${aliasId ? `/${aliasId}` : ""}`,
      { method: aliasId ? "PUT" : "POST", body, getToken }),
  deleteSkillAlias: (id, aliasId, getToken) =>
    apiRequest(`${SKILLS}/${id}/aliases/${aliasId}`, { method: "DELETE", getToken }),
  users: (getToken) => apiRequest("/api/v1/users", { getToken }),
  // HR tự đăng ký phải được duyệt mới có role HR trên Keycloak
  approveHr: (id, getToken) => apiRequest(`/api/v1/users/${id}/hr/approve`, { method: "POST", getToken }),
  rejectHr: (id, getToken) => apiRequest(`/api/v1/users/${id}/hr/reject`, { method: "POST", getToken }),
  positions: (getToken) => apiRequest("/api/v1/positions", { getToken }),
  createPosition: (body, getToken) => apiRequest("/api/v1/positions", { method: "POST", body, getToken }),
  updatePosition: (id, body, getToken) =>
    apiRequest(`/api/v1/positions/${id}`, { method: "PUT", body, getToken }),
  deactivatePosition: (id, getToken) =>
    apiRequest(`/api/v1/positions/${id}`, { method: "DELETE", getToken }),
};
