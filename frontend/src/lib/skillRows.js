let next = 0;

/**
 * Dòng kỹ năng trong form, kèm khóa cố định. Không dùng số thứ tự làm khóa: ô kỹ năng kiểm tra tên bất đồng bộ,
 * xóa một dòng trong lúc chờ thì kết quả phải về đúng dòng đã gõ chứ không phải dòng vừa dồn lên.
 */
export const skillRow = (fields) => ({ key: ++next, ...fields });

/** Sửa / xóa dòng theo khóa; dòng đã bị xóa thì bỏ qua. */
export const patchRow = (rows, key, patch) => rows.map((row) => (row.key === key ? { ...row, ...patch } : row));
export const removeRow = (rows, key) => rows.filter((row) => row.key !== key);
