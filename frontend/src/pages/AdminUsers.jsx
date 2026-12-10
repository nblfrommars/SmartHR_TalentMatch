import { useCallback, useEffect, useMemo, useState } from "react";
import { useAuth } from "../auth/useAuth";
import AccountLayout from "../components/AccountLayout";
import Badge from "../components/Badge";
import { Empty, ErrorBox, Loading } from "../components/PageState";
import { adminApi } from "../lib/adminApi";
import { GENDER_LABELS, ROLE_LABELS, formatDate } from "../lib/format";
import { useToast } from "../lib/toastContext";
import { inputClass } from "../lib/ui";

// Tài khoản tạo trước khi form đăng ký có trường giới tính đều là NOINFO
// Không lọc theo "Quản trị viên": chỉ có tài khoản admin seed sẵn, lựa chọn đó thừa
const FILTER_ROLES = ["USER", "HR"];

const genderText =(gender) => (gender === "MALE" || gender === "FEMALE" ? GENDER_LABELS[gender] : "Chưa khai báo");

/** Danh sách user và duyệt nhà tuyển dụng tự đăng ký. Không có tạo user ở giao diện (quyết định của nhóm). */
export default function AdminUsers() {
  const { getToken } = useAuth();
  const toast = useToast();
  const [busyId, setBusyId] = useState(null);
  const [state, setState] = useState({ loading: true, error: null, users: [] });
  const [query, setQuery] = useState("");
  const [role, setRole] = useState("");

  const [reloadKey, setReloadKey] = useState(0);
  const load = useCallback(() => {
    setState((s) => ({ ...s, loading: true, error: null }));
    setReloadKey((k) => k + 1);
  }, []);

  useEffect(() => {
    let active = true;
    adminApi
      .users(getToken)
      .then((users) => active && setState({ loading: false, error: null, users }))
      .catch((error) => active && setState({ loading: false, error, users: [] }));
    return () => {
      active = false;
    };
  }, [getToken, reloadKey]);

  async function decide(user, approve) {
    setBusyId(user.id);
    try {
      const updated = approve ? await adminApi.approveHr(user.id, getToken) : await adminApi.rejectHr(user.id, getToken);
      setState((s) => ({ ...s, users: s.users.map((u) => (u.id === updated.id ? updated : u)) }));
      toast.success(approve ? `Đã duyệt ${user.userName}` : `Đã từ chối và khóa ${user.userName}`);
    } catch (error) {
      toast.error(error);
    } finally {
      setBusyId(null);
    }
  }

  const pending = state.users.filter((u) => u.role === "HR" && u.hrVerified === false && u.active);

  const users = useMemo(() => {
    const text = query.trim().toLowerCase();
    return state.users.filter(
      (u) =>
        (!role || u.role === role) &&
        (!text || `${u.userName} ${u.fullName || ""}`.toLowerCase().includes(text)),
    );
  }, [state.users, query, role]);

  return (
    <AccountLayout title="Người dùng" subtitle={`${state.users.length} tài khoản`}>
      <div className="mb-4 flex flex-col gap-2 sm:flex-row">
        <input
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Tìm theo username hoặc họ tên"
          aria-label="Tìm người dùng"
          className={inputClass}
        />
        <select value={role} onChange={(e) => setRole(e.target.value)} aria-label="Lọc vai trò" className={`${inputClass} sm:w-52`}>
          <option value="">Tất cả vai trò</option>
          {FILTER_ROLES.map((value) => (
            <option key={value} value={value}>
              {ROLE_LABELS[value]}
            </option>
          ))}
        </select>
      </div>

      {!state.loading && pending.length > 0 && (
        <div className="mb-6 rounded-xl border border-amber-200 bg-amber-50 p-4">
          <h2 className="font-bold text-amber-900">Nhà tuyển dụng chờ duyệt ({pending.length})</h2>
          <p className="mt-1 text-xs text-amber-800">
            Duyệt xong, tài khoản được gán quyền HR và đăng tin được sau khi đăng nhập lại.
          </p>
          <ul className="mt-3 divide-y divide-amber-200">
            {pending.map((u) => (
              <li key={u.id} className="flex flex-wrap items-center justify-between gap-2 py-2 text-sm">
                <span>
                  <span className="font-semibold text-zinc-900">{u.userName}</span>
                  <span className="text-zinc-600"> · {u.fullName || "Chưa có họ tên"} · {u.email}</span>
                </span>
                <span className="flex gap-2">
                  <button
                    type="button"
                    disabled={busyId === u.id}
                    onClick={() => decide(u, true)}
                    className="rounded-lg bg-brand-600 px-3 py-1.5 font-semibold text-white hover:bg-brand-700 disabled:opacity-60"
                  >
                    Duyệt
                  </button>
                  <button
                    type="button"
                    disabled={busyId === u.id}
                    onClick={() => decide(u, false)}
                    className="rounded-lg border border-zinc-300 bg-white px-3 py-1.5 font-semibold text-zinc-700 hover:bg-zinc-50 disabled:opacity-60"
                  >
                    Từ chối
                  </button>
                </span>
              </li>
            ))}
          </ul>
        </div>
      )}

      {state.loading && <Loading />}
      {!state.loading && state.error && <ErrorBox message="Không tải được danh sách người dùng." onRetry={load} />}
      {!state.loading && !state.error && users.length === 0 && <Empty title="Không có người dùng phù hợp" />}
      {!state.loading && users.length > 0 && (
        <div className="overflow-x-auto rounded-xl border border-zinc-200 bg-white shadow-card">
          <table className="w-full text-left text-sm">
            <thead className="bg-zinc-50 text-xs uppercase tracking-wide text-zinc-500">
              <tr>
                <th className="px-4 py-3">Username</th>
                <th className="px-4 py-3">Họ tên</th>
                <th className="px-4 py-3">Vai trò</th>
                <th className="px-4 py-3">Giới tính</th>
                <th className="px-4 py-3">Ngày sinh</th>
                <th className="px-4 py-3">Trạng thái</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-zinc-100">
              {users.map((u) => (
                <tr key={u.id}>
                  <td className="px-4 py-3 font-medium text-zinc-900">{u.userName}</td>
                  <td className="px-4 py-3 text-zinc-700">{u.fullName || "—"}</td>
                  <td className="px-4 py-3">
                    <Badge tone={u.role === "ADMIN" ? "danger" : u.role === "HR" ? "accent" : "brand"}>
                      {ROLE_LABELS[u.role] || u.role}
                    </Badge>
                  </td>
                  <td className="px-4 py-3 text-zinc-700">{genderText(u.gender)}</td>
                  <td className="px-4 py-3 text-zinc-700">{formatDate(u.dob) || "Chưa khai báo"}</td>
                  <td className="px-4 py-3">
                    {!u.active ? (
                      <Badge>Bị khóa</Badge>
                    ) : u.role === "HR" && u.hrVerified === false ? (
                      <Badge tone="accent">Chờ duyệt</Badge>
                    ) : (
                      <Badge tone="success">Hoạt động</Badge>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </AccountLayout>
  );
}
