let next = 0;

/**
 * Dòng kỹ năng trong form, kèm khóa cố định. Không dùng số thứ tự làm khóa: ô kỹ năng kiểm tra tên bất đồng bộ,
 * xóa một dòng trong lúc chờ thì kết quả phải về đúng dòng đã gõ chứ không phải dòng vừa dồn lên.
 */
export const skillRow = (fields) => ({ ...fields, key: ++next });

/** Sửa / xóa dòng theo khóa; dòng đã bị xóa thì bỏ qua. */
export const patchRow = (rows, key, patch) => rows.map((row) => (row.key === key ? { ...row, ...patch } : row));
export const removeRow = (rows, key) => rows.filter((row) => row.key !== key);

const sameName = (a, b) => a.trim().toLowerCase() === b.trim().toLowerCase();

/**
 * Thay một dòng bằng nhiều dòng, mỗi kỹ năng một dòng; các trường khác (mức độ, số năm) lấy theo dòng gốc.
 * Kỹ năng đã có ở dòng khác thì không thêm lần nữa. Dòng gốc luôn còn lại: mọi kỹ năng đều đã có thì form tự báo trùng.
 */
export function splitRow(rows, key, parts) {
  const others = rows.filter((row) => row.key !== key);
  const added = parts.filter((part) => !others.some((row) => sameName(row.skill, part.skill)));
  const [first, ...rest] = added.length > 0 ? added : parts.slice(0, 1);
  return rows.flatMap((row) =>
    row.key === key ? [{ ...row, ...first }, ...rest.map((part) => skillRow({ ...row, ...part }))] : [row],
  );
}
