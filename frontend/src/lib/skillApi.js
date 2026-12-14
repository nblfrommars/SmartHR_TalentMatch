import { apiRequest } from "./api";

/** Danh mục kỹ năng chuẩn của user-service (cần đăng nhập). */
export const skillApi = {
  // Tìm theo tên và mọi cách viết khác, không phân biệt dấu
  search: (q, getToken, signal) => apiRequest(`/api/v1/skills?q=${encodeURIComponent(q)}`, { getToken, signal }),
  // { match: kỹ năng chuẩn ứng với tên vừa gõ | null, parts: các kỹ năng khi gõ nhiều kỹ năng vào một ô,
  //   similar: tên gần giống để hỏi lại }
  check: (name, getToken, signal) =>
    apiRequest(`/api/v1/skills/check?name=${encodeURIComponent(name)}`, { getToken, signal }),
};
