import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { useAuth } from "../auth/useAuth";
import AccountLayout from "../components/AccountLayout";
import Badge from "../components/Badge";
import ConfirmDialog from "../components/ConfirmDialog";
import { Button } from "../components/Form";
import { Empty, ErrorBox, Loading } from "../components/PageState";
import { aiApi, scorePercent, scoreTone } from "../lib/aiApi";
import { ApiError } from "../lib/api";
import { applicationApi } from "../lib/applicationApi";
import {
  INVITATION_MESSAGE_MAX,
  INVITATION_STATUS,
  invitationApi,
  invitationErrorText,
} from "../lib/invitationApi";
import { jobApi } from "../lib/jobApi";
import { useToast } from "../lib/toastContext";
import { inputClass } from "../lib/ui";

function errorMessage(error) {
  if (error instanceof ApiError && error.status === 404) {
    return "Tin này chưa được hệ thống AI xử lý (thường mất vài giây sau khi đăng). Thử tải lại sau.";
  }
  if (error instanceof ApiError && error.status === 403) return "Bạn không có quyền dùng chức năng này.";
  return "Không tải được danh sách ứng viên phù hợp.";
}

/**
 * Nút liên hệ dưới điểm phù hợp: mời ứng tuyển, hủy lời mời đang chờ, hoặc trạng thái hiện tại.
 * Ứng viên đã nộp đơn (tự nộp hoặc đồng ý lời mời) thì dẫn tới danh sách đơn của tin.
 */
function ContactAction({ jobId, jobOpen, application, invitation, busy, onInvite, onCancel }) {
  if (application) {
    return (
      <Link
        to={`/hr/jobs/${jobId}/applicants?highlight=${application.id}`}
        className="text-sm font-medium text-brand-600 hover:underline"
      >
        Đã ứng tuyển · Xem đơn
      </Link>
    );
  }
  if (invitation?.status === "PENDING") {
    return (
      <div className="flex flex-col items-end gap-1">
        <span className="text-xs text-zinc-500">Đã mời, chờ ứng viên trả lời</span>
        <Button tone="secondary" size="sm" busy={busy} onClick={onCancel}>
          Hủy lời mời
        </Button>
      </div>
    );
  }
  const previous = invitation ? INVITATION_STATUS[invitation.status] : null;
  return (
    <div className="flex flex-col items-end gap-1">
      {previous && <span className="text-xs text-zinc-500">Lời mời trước: {previous.label.toLowerCase()}</span>}
      <Button size="sm" busy={busy} disabled={!jobOpen} onClick={onInvite} title={jobOpen ? undefined : "Tin đã đóng"}>
        {invitation ? "Mời lại" : "Mời ứng tuyển"}
      </Button>
    </div>
  );
}

function InviteDialog({ open, busy, onConfirm, onCancel }) {
  const [message, setMessage] = useState("");
  if (!open) return null;
  return (
    <div className="fixed inset-0 z-40 grid place-items-center bg-black/40 px-4" role="dialog" aria-modal="true">
      <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-card-hover">
        <h2 className="text-lg font-bold text-zinc-900">Mời ứng viên ứng tuyển</h2>
        <p className="mt-2 text-sm text-zinc-600">
          Ứng viên nhận thông báo ngay. Nếu đồng ý, đơn ứng tuyển được tạo bằng CV trong hồ sơ của họ và bạn sẽ thấy tên,
          email ở danh sách ứng viên.
        </p>
        <label htmlFor="invite-message" className="mt-4 block text-sm font-medium text-zinc-700">
          Lời nhắn (không bắt buộc)
        </label>
        <textarea
          id="invite-message"
          rows={4}
          maxLength={INVITATION_MESSAGE_MAX}
          value={message}
          onChange={(event) => setMessage(event.target.value)}
          placeholder="Ví dụ: Hồ sơ của bạn rất phù hợp, mời bạn ứng tuyển để trao đổi thêm."
          className={`${inputClass} mt-1`}
        />
        <p className="mt-1 text-right text-xs text-zinc-400">
          {message.length}/{INVITATION_MESSAGE_MAX}
        </p>
        <div className="mt-4 flex justify-end gap-2">
          <Button tone="secondary" onClick={onCancel} disabled={busy}>
            Hủy
          </Button>
          <Button onClick={() => onConfirm(message)} busy={busy}>
            Gửi lời mời
          </Button>
        </div>
      </div>
    </div>
  );
}

/** HR: CV phù hợp với một tin (ai-matching). Chỉ gồm CV mà ứng viên cho phép nhà tuyển dụng tìm thấy. */
export default function HrMatches() {
  const { id } = useParams();
  const { getToken } = useAuth();
  const toast = useToast();
  const [state, setState] = useState({ loading: true, error: null, job: null, items: [] });
  const [reloadKey, setReloadKey] = useState(0);
  // Lời mời và đơn của tin, theo id ứng viên (cvId của ai-matching = id người dùng)
  const [invitations, setInvitations] = useState({});
  const [applications, setApplications] = useState({});
  const [inviting, setInviting] = useState(null);
  const [cancelling, setCancelling] = useState(null);
  const [busyId, setBusyId] = useState(null);

  useEffect(() => {
    let active = true;
    Promise.all([
      jobApi.get(id, getToken),
      aiApi.searchCandidates(id, getToken),
      invitationApi.forJob(id, getToken).catch(() => []),
      applicationApi.forJob(id, getToken).catch(() => []),
    ])
      .then(([job, result, invitationList, applicationList]) => {
        if (!active) return;
        setInvitations(Object.fromEntries(invitationList.map((i) => [i.candidateId, i])));
        setApplications(
          Object.fromEntries(applicationList.filter((a) => a.status !== "WITHDRAWN").map((a) => [a.applicantId, a])),
        );
        setState({ loading: false, error: null, job, items: result.items || [] });
      })
      .catch((error) => active && setState({ loading: false, error, job: null, items: [] }));
    return () => {
      active = false;
    };
  }, [id, getToken, reloadKey]);

  async function sendInvite(message) {
    const candidateId = inviting;
    setBusyId(candidateId);
    try {
      const invitation = await invitationApi.invite({ jobId: id, candidateId, message: message.trim() || null }, getToken);
      setInvitations((all) => ({ ...all, [candidateId]: invitation }));
      toast.success("Đã gửi lời mời. Ứng viên sẽ nhận được thông báo.");
      setInviting(null);
    } catch (error) {
      toast.error(invitationErrorText(error));
    } finally {
      setBusyId(null);
    }
  }

  async function cancelInvite() {
    const invitation = cancelling;
    setBusyId(invitation.candidateId);
    try {
      await invitationApi.cancel(invitation.id, getToken);
      setInvitations((all) => ({ ...all, [invitation.candidateId]: { ...invitation, status: "CANCELLED" } }));
      toast.success("Đã hủy lời mời.");
    } catch (error) {
      toast.error(invitationErrorText(error));
    } finally {
      setBusyId(null);
      setCancelling(null);
    }
  }

  const jobOpen =
    state.job?.status === "OPEN" && (!state.job?.deadline || new Date(state.job.deadline) > new Date());

  const reload = () => {
    setState((s) => ({ ...s, loading: true, error: null }));
    setReloadKey((k) => k + 1);
  };

  return (
    <AccountLayout
      title="Ứng viên phù hợp"
      subtitle={state.job ? state.job.title : undefined}
      actions={
        <Link to="/hr/jobs" className="text-sm font-medium text-brand-600 hover:underline">
          ‹ Về danh sách tin
        </Link>
      }
    >
      {state.loading && <Loading label="Đang tìm ứng viên phù hợp..." />}
      {!state.loading && state.error && <ErrorBox message={errorMessage(state.error)} onRetry={reload} />}
      {!state.loading && !state.error && state.items.length === 0 && (
        <Empty
          title="Chưa có ứng viên phù hợp"
          hint="Chỉ hiện ứng viên đã bật “Cho phép nhà tuyển dụng tìm thấy hồ sơ”. Thử lại sau khi có thêm hồ sơ."
        />
      )}
      {!state.loading && state.items.length > 0 && (
        <ul className="space-y-3">
          {state.items.map((item) => {
            const c = item.candidate || {};
            return (
              <li key={item.cvId} className="rounded-xl border border-zinc-200 bg-white p-4 shadow-card">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <p className="font-semibold text-zinc-900">
                      Ứng viên
                    </p>
                    <p className="text-sm text-zinc-500">
                      {[
                        c.years_experience != null ? `${c.years_experience} năm kinh nghiệm` : null,
                        c.headline,
                      ]
                        .filter(Boolean)
                        .join(" · ")}
                    </p>
                  </div>
                  <div className="flex flex-col items-end gap-2">
                    <Badge tone={scoreTone(item.score)}>Phù hợp {scorePercent(item.score)}%</Badge>
                    <ContactAction
                      jobId={id}
                      jobOpen={jobOpen}
                      application={applications[item.cvId]}
                      invitation={invitations[item.cvId]}
                      busy={busyId === item.cvId}
                      onInvite={() => setInviting(item.cvId)}
                      onCancel={() => setCancelling(invitations[item.cvId])}
                    />
                  </div>
                </div>
                {item.explanation?.matchSummary && (
                  <p className="mt-2 text-sm text-zinc-700">{item.explanation.matchSummary}</p>
                )}
                {item.explanation?.matchedSkills?.length > 0 && (
                  <p className="mt-2 text-xs text-zinc-600">
                    <span className="font-medium text-zinc-700">Kỹ năng khớp: </span>
                    {item.explanation.matchedSkills.map((skill) => (
                      <Badge key={skill} tone="success" className="mr-1">
                        {skill}
                      </Badge>
                    ))}
                  </p>
                )}
                {item.explanation?.missingSkills?.length > 0 && (
                  <p className="mt-1 text-xs text-zinc-600">
                    <span className="font-medium text-zinc-700">Còn thiếu: </span>
                    {item.explanation.missingSkills.join(", ")}
                  </p>
                )}
              </li>
            );
          })}
        </ul>
      )}
      <p className="mt-4 text-xs text-zinc-400">
        Tên và thông tin liên hệ của ứng viên được ẩn. Bấm “Mời ứng tuyển” để liên hệ: khi ứng viên đồng ý, bạn sẽ thấy
        hồ sơ của họ trong danh sách ứng viên của tin.
      </p>
      <InviteDialog
        key={inviting || "closed"}
        open={Boolean(inviting)}
        busy={Boolean(busyId)}
        onConfirm={sendInvite}
        onCancel={() => setInviting(null)}
      />
      <ConfirmDialog
        open={Boolean(cancelling)}
        title="Hủy lời mời?"
        message="Ứng viên sẽ nhận được thông báo lời mời đã bị hủy. Bạn có thể mời lại sau."
        confirmLabel="Hủy lời mời"
        busy={Boolean(busyId)}
        onConfirm={cancelInvite}
        onCancel={() => setCancelling(null)}
      />
    </AccountLayout>
  );
}
