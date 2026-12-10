import { useCallback, useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../auth/useAuth";
import AccountLayout from "../components/AccountLayout";
import Badge from "../components/Badge";
import ConfirmDialog from "../components/ConfirmDialog";
import { Button } from "../components/Form";
import { Empty, ErrorBox, Loading } from "../components/PageState";
import { formatDateTime } from "../lib/format";
import { INVITATION_STATUS, invitationApi, invitationErrorText } from "../lib/invitationApi";
import { useToast } from "../lib/toastContext";

function InvitationCard({ invitation, busy, onAccept, onDecline }) {
  const status = INVITATION_STATUS[invitation.status] || { label: invitation.status, tone: "neutral" };
  const pending = invitation.status === "PENDING";
  return (
    <article className={`rounded-xl border bg-white p-5 shadow-card ${pending ? "border-brand-200" : "border-zinc-200"}`}>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <Link to={`/jobs/${invitation.jobId}`} className="font-bold text-zinc-900 hover:text-brand-600">
            {invitation.jobTitle || "Tin tuyển dụng"}
          </Link>
          <p className="text-sm text-zinc-500">Nhận lúc {formatDateTime(invitation.invitedAt)}</p>
        </div>
        <Badge tone={status.tone}>{status.label}</Badge>
      </div>
      {invitation.message && (
        <p className="mt-3 whitespace-pre-line rounded-lg bg-zinc-50 p-3 text-sm text-zinc-700">
          <span className="font-medium text-zinc-800">Lời nhắn: </span>
          {invitation.message}
        </p>
      )}
      {pending && (
        <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
          <p className="text-xs text-zinc-500">Đồng ý sẽ nộp đơn bằng file CV trong hồ sơ của bạn.</p>
          <div className="flex gap-2">
            <Button tone="secondary" size="sm" disabled={busy} onClick={() => onDecline(invitation)}>
              Từ chối
            </Button>
            <Button size="sm" busy={busy} onClick={() => onAccept(invitation)}>
              Đồng ý ứng tuyển
            </Button>
          </div>
        </div>
      )}
      {invitation.status === "ACCEPTED" && (
        <p className="mt-3 text-sm text-zinc-600">
          Đã nộp đơn.{" "}
          <Link to="/me/applications" className="font-medium text-brand-600 hover:underline">
            Xem đơn ứng tuyển
          </Link>
        </p>
      )}
    </article>
  );
}

/** Ứng viên: lời mời ứng tuyển nhận từ nhà tuyển dụng. */
export default function MyInvitations() {
  const { getToken } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const [state, setState] = useState({ loading: true, error: null, items: [] });
  const [reloadKey, setReloadKey] = useState(0);
  const [busyId, setBusyId] = useState(null);
  const [declining, setDeclining] = useState(null);

  const load = useCallback(() => {
    setState((s) => ({ ...s, loading: true, error: null }));
    setReloadKey((k) => k + 1);
  }, []);

  useEffect(() => {
    let active = true;
    invitationApi
      .mine(getToken)
      .then((items) => active && setState({ loading: false, error: null, items }))
      .catch((error) => active && setState({ loading: false, error, items: [] }));
    return () => {
      active = false;
    };
  }, [getToken, reloadKey]);

  async function accept(invitation) {
    setBusyId(invitation.id);
    try {
      await invitationApi.accept(invitation.id, getToken);
      toast.success("Đã đồng ý và nộp đơn ứng tuyển. Nhà tuyển dụng sẽ nhận được thông báo.");
      navigate("/me/applications");
    } catch (error) {
      toast.error(invitationErrorText(error));
      load();
    } finally {
      setBusyId(null);
    }
  }

  async function decline() {
    setBusyId(declining.id);
    try {
      await invitationApi.decline(declining.id, getToken);
      toast.success("Đã từ chối lời mời.");
      load();
    } catch (error) {
      toast.error(invitationErrorText(error));
    } finally {
      setBusyId(null);
      setDeclining(null);
    }
  }

  const pendingCount = state.items.filter((i) => i.status === "PENDING").length;

  return (
    <AccountLayout
      title="Lời mời ứng tuyển"
      subtitle={pendingCount > 0 ? `Bạn có ${pendingCount} lời mời đang chờ trả lời.` : "Nhà tuyển dụng mời bạn ứng tuyển dựa trên hồ sơ CV."}
    >
      {state.loading && <Loading />}
      {!state.loading && state.error && <ErrorBox message="Không tải được danh sách lời mời." onRetry={load} />}
      {!state.loading && !state.error && state.items.length === 0 && (
        <Empty
          title="Chưa có lời mời nào"
          hint="Bật “Cho phép nhà tuyển dụng tìm thấy hồ sơ” trong Hồ sơ CV để nhà tuyển dụng có thể mời bạn."
        />
      )}
      {!state.loading && state.items.length > 0 && (
        <div className="space-y-3">
          {state.items.map((invitation) => (
            <InvitationCard
              key={invitation.id}
              invitation={invitation}
              busy={busyId === invitation.id}
              onAccept={accept}
              onDecline={setDeclining}
            />
          ))}
        </div>
      )}
      <ConfirmDialog
        open={Boolean(declining)}
        title="Từ chối lời mời?"
        message="Nhà tuyển dụng sẽ được báo bạn đã từ chối (không kèm tên của bạn). Bạn vẫn có thể tự ứng tuyển vào tin này sau."
        confirmLabel="Từ chối"
        busy={Boolean(busyId)}
        onConfirm={decline}
        onCancel={() => setDeclining(null)}
      />
    </AccountLayout>
  );
}
