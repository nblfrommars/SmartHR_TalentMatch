import { useEffect, useState } from "react";
import { useAuth } from "../auth/useAuth";
import AccountLayout from "../components/AccountLayout";
import ConfirmDialog from "../components/ConfirmDialog";
import { Button, Card, Field } from "../components/Form";
import { Empty, ErrorBox, Loading } from "../components/PageState";
import { adminApi } from "../lib/adminApi";
import { useToast } from "../lib/toastContext";
import { inputClass } from "../lib/ui";

const EMPTY = { title: "", nameEn: "", groupName: "", description: "", hidden: false };
const FIELDS = [
  { key: "title", label: "Tên kỹ năng", maxLength: 255 },
  { key: "nameEn", label: "Tên tiếng Anh", maxLength: 255 },
  { key: "groupName", label: "Nhóm kỹ năng", maxLength: 100 },
  { key: "description", label: "Mô tả", maxLength: 4000 },
];

function SkillForm({ item, busy, onSave, onCancel }) {
  const [form, setForm] = useState({ ...EMPTY, ...item });
  return (
    <form
      className="grid gap-3 sm:grid-cols-2"
      onSubmit={(event) => {
        event.preventDefault();
        onSave(form);
      }}
    >
      {FIELDS.map(({ key, label, maxLength }) => (
        <Field key={key} htmlFor={`admin-skill-${key}`} label={label}>
          <input
            id={`admin-skill-${key}`}
            className={inputClass}
            value={form[key] ?? ""}
            maxLength={maxLength}
            required={key === "title"}
            onChange={(event) => setForm({ ...form, [key]: event.target.value })}
          />
        </Field>
      ))}
      {item.id && (
        <label className="flex items-center gap-2 sm:col-span-2">
          <input type="checkbox" checked={form.hidden} onChange={(event) => setForm({ ...form, hidden: event.target.checked })} />
          Ẩn khỏi gợi ý
        </label>
      )}
      <div className="flex gap-2 sm:col-span-2">
        <Button type="submit" busy={busy}>Lưu</Button>
        <Button tone="secondary" onClick={onCancel} disabled={busy}>Hủy</Button>
      </div>
    </form>
  );
}

function SkillAliases({ item, getToken, onDeleted }) {
  const toast = useToast();
  const [state, setState] = useState({ loading: true, error: false, items: [] });
  const [revision, setRevision] = useState(0);
  const [editing, setEditing] = useState(null);
  const [name, setName] = useState("");
  const [busy, setBusy] = useState(false);
  const [pending, setPending] = useState(null);

  useEffect(() => {
    let active = true;
    adminApi.skillAliases(item.id, getToken)
      .then((items) => active && setState({ loading: false, error: false, items }))
      .catch(() => active && setState({ loading: false, error: true, items: [] }));
    return () => { active = false; };
  }, [item.id, getToken, revision]);

  async function changeAlias(action, message, onSuccess = () => setRevision((value) => value + 1)) {
    setBusy(true);
    try {
      await action();
      setEditing(null);
      setPending(null);
      setName("");
      toast.success(message);
      onSuccess();
    } catch (error) {
      toast.error(error);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card title={`Cách viết của ${item.title}`}>
      <form
        className="mb-4 flex flex-wrap items-end gap-2"
        onSubmit={(event) => {
          event.preventDefault();
          changeAlias(() => adminApi.saveSkillAlias(item.id, editing, { name: name.trim() }, getToken), "Đã lưu cách viết.");
        }}
      >
        <Field htmlFor="admin-alias-name" label={editing ? "Sửa cách viết" : "Thêm cách viết"}>
          <input id="admin-alias-name" className={inputClass} value={name} required maxLength={255}
            onChange={(event) => setName(event.target.value)} />
        </Field>
        <Button type="submit" busy={busy}>{editing ? "Lưu" : "Thêm"}</Button>
        {editing && (
          <Button tone="secondary" disabled={busy} onClick={() => { setEditing(null); setName(""); }}>Hủy</Button>
        )}
      </form>
      {state.loading && <Loading />}
      {state.error && <ErrorBox message="Không tải được các cách viết." onRetry={() => setRevision((value) => value + 1)} />}
      <ul className="divide-y divide-zinc-100">
        {state.items.map((alias) => (
          <li key={alias.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
            <span>{alias.name}{alias.canonical && <span className="ml-2 text-sm text-zinc-500">Tên chính</span>}</span>
            {!alias.canonical && (
              <div className="flex gap-2">
                <Button size="sm" tone="secondary" disabled={busy}
                  onClick={() => { setEditing(alias.id); setName(alias.name); }}>Sửa</Button>
                <Button size="sm" tone="danger" disabled={busy} onClick={() => setPending(alias)}>Xóa</Button>
              </div>
            )}
          </li>
        ))}
      </ul>
      <ConfirmDialog
        open={Boolean(pending)}
        title="Xóa cách viết?"
        message={pending ? `Xóa “${pending.name}” khỏi kỹ năng này.` : ""}
        confirmLabel="Xóa"
        busy={busy}
        onCancel={() => setPending(null)}
        onConfirm={() => changeAlias(
          () => adminApi.deleteSkillAlias(item.id, pending.id, getToken),
          "Đã xóa cách viết.",
          onDeleted,
        )}
      />
    </Card>
  );
}

export default function AdminSkills() {
  const { getToken } = useAuth();
  const toast = useToast();
  const [search, setSearch] = useState("");
  const [query, setQuery] = useState("");
  const [page, setPage] = useState(0);
  const [revision, setRevision] = useState(0);
  const [state, setState] = useState({ loading: true, error: false, items: [], totalPages: 0 });
  const [editing, setEditing] = useState(null);
  const [aliasesFor, setAliasesFor] = useState(null);
  const [pending, setPending] = useState(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let active = true;
    adminApi.skills(query, page, getToken)
      .then((result) => active && setState({ ...result, loading: false, error: false }))
      .catch(() => active && setState({ loading: false, error: true, items: [], totalPages: 0 }));
    return () => { active = false; };
  }, [query, page, getToken, revision]);

  function resetSearch() {
    setSearch("");
    setQuery("");
    setPage(0);
    setEditing(null);
    setAliasesFor(null);
    setRevision((value) => value + 1);
  }

  async function changeSkill(action, message) {
    setBusy(true);
    try {
      await action();
      setEditing(null);
      setPending(null);
      setAliasesFor(null);
      setRevision((value) => value + 1);
      toast.success(message);
    } catch (error) {
      toast.error(error);
    } finally {
      setBusy(false);
    }
  }

  return (
    <AccountLayout title="Kỹ năng">
      <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
        <form className="flex items-end gap-2" onSubmit={(event) => {
          event.preventDefault();
          const keyword = search.trim();
          if (!keyword) {
            resetSearch();
            return;
          }
          setQuery(keyword);
          setPage(0);
        }}>
          <Field htmlFor="admin-skill-search" label="Tên kỹ năng hoặc cách viết">
            <input id="admin-skill-search" type="search" className={inputClass} maxLength={255} value={search}
              onChange={(event) => {
                const value = event.target.value;
                if (value === "") resetSearch();
                else setSearch(value);
              }} />
          </Field>
          <Button type="submit" tone="secondary">Tìm</Button>
        </form>
        <Button onClick={() => { setEditing(EMPTY); setAliasesFor(null); }}>Thêm kỹ năng</Button>
      </div>

      {editing && (
        <Card title={editing.id ? "Sửa kỹ năng" : "Thêm kỹ năng"} className="mb-4">
          <SkillForm key={editing.id ?? "new"} item={editing} busy={busy} onCancel={() => setEditing(null)}
            onSave={(body) => changeSkill(() => adminApi.saveSkill(editing.id, body, getToken), "Đã lưu kỹ năng.")} />
        </Card>
      )}
      {aliasesFor && (
        <SkillAliases key={aliasesFor.id} item={aliasesFor} getToken={getToken} onDeleted={resetSearch} />
      )}

      {state.loading && <Loading />}
      {state.error && <ErrorBox message="Không tải được kỹ năng." onRetry={() => setRevision((value) => value + 1)} />}
      {!state.loading && !state.error && state.items.length === 0 && <Empty title="Không tìm thấy kỹ năng" />}
      {state.items.length > 0 && (
        <ul className="mt-4 divide-y divide-zinc-100 rounded-xl border border-zinc-200 bg-white">
          {state.items.map((item) => (
            <li key={item.id} className="flex flex-wrap items-center justify-between gap-3 p-4">
              <div>
                <p className="font-semibold">{item.title}{item.hidden && <span className="ml-2 text-sm text-zinc-500">Đã ẩn</span>}</p>
                {item.groupName && <p className="text-sm text-zinc-500">{item.groupName}</p>}
              </div>
              <div className="flex flex-wrap gap-2">
                <Button tone="secondary" size="sm" onClick={() => { setAliasesFor(item); setEditing(null); }}>Cách viết</Button>
                <Button tone="secondary" size="sm" onClick={() => { setEditing(item); setAliasesFor(null); }}>Sửa</Button>
                {!item.hidden && <Button tone="danger" size="sm" onClick={() => setPending(item)}>Ẩn</Button>}
              </div>
            </li>
          ))}
        </ul>
      )}
      {state.totalPages > 1 && (
        <div className="mt-4 flex items-center justify-end gap-3">
          <Button size="sm" tone="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>Trước</Button>
          <span>Trang {page + 1}/{state.totalPages}</span>
          <Button size="sm" tone="secondary" disabled={page + 1 >= state.totalPages} onClick={() => setPage(page + 1)}>Sau</Button>
        </div>
      )}
      <ConfirmDialog open={Boolean(pending)} title="Ẩn kỹ năng?"
        message={pending ? `“${pending.title}” sẽ được ẩn khỏi gợi ý. CV đã lưu vẫn giữ kỹ năng này.` : ""}
        confirmLabel="Ẩn" busy={busy} onCancel={() => setPending(null)}
        onConfirm={() => changeSkill(() => adminApi.hideSkill(pending.id, getToken), "Đã ẩn kỹ năng.")} />
    </AccountLayout>
  );
}
