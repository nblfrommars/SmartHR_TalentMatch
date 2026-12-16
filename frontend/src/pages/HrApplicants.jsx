import { useEffect, useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { useAuth } from "../auth/useAuth";
import AccountLayout from "../components/AccountLayout";
import Badge from "../components/Badge";
import { Empty, ErrorBox, Loading } from "../components/PageState";
import Pagination from "../components/Pagination";
import { ApiError, toQuery } from "../lib/api";
import { APPLICATION_STATUS, HR_NEXT_STATUS, applicationApi } from "../lib/applicationApi";
import { JOB_STATUS_LABELS, formatDateTime, shortId } from "../lib/format";
import { jobApi } from "../lib/jobApi";
import {
  formatReportTime, METRIC_LABELS, periodLabel, recruitmentStatsApi, STATS_PATH, validPeriod,
} from "../lib/recruitmentStats";
import { useToast } from "../lib/toastContext";
import { userApi } from "../lib/userApi";

const STATUS_FILTERS = [["", "Tất cả"], ...Object.entries(APPLICATION_STATUS).map(([value, s]) => [value, s.label])];

function loadErrorMessage(error) {
  if (error instanceof ApiError && error.status === 404) {
    return "Không tìm thấy tin tuyển dụng (có thể tin đã bị xóa).";
  }
  if (error instanceof ApiError && error.status === 403) {
    return "Bạn chỉ xem được ứng viên của tin do chính mình đăng.";
  }
  return "Không tải được danh sách ứng viên.";
}

function initials(name) {
  const parts = (name || "").trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return "UV";
  return (parts.length > 1 ? parts[0][0] + parts[parts.length - 1][0] : parts[0].slice(0, 2)).toUpperCase();
}

function ApplicationRow({ application, highlighted, onChanged, jobTitle, reportMetric }) {
  const { getToken } = useAuth();
  const toast = useToast();
  const [open, setOpen] = useState(highlighted);
  const [busy, setBusy] = useState(false);
  const status = APPLICATION_STATUS[application.status] || { label: application.status, tone: "neutral" };
  const letter = application.coverLetter?.trim();
  const next = HR_NEXT_STATUS[application.status] || [];

  async function openCv() {
    setBusy(true);
    try {
      const { url } = await userApi.fileUrl(application.cvAttachmentId, getToken);
      window.open(url, "_blank", "noopener,noreferrer");
    } catch (error) {
      toast.error(error);
    } finally {
      setBusy(false);
    }
  }

  async function changeStatus(event) {
    const value = event.target.value;
    if (!value) return;
    setBusy(true);
    try {
      const updated = await applicationApi.setStatus(application.id, value, getToken);
      toast.success(`Đã chuyển sang "${APPLICATION_STATUS[value]?.label || value}". Ứng viên sẽ nhận được thông báo.`);
      onChanged(updated);
    } catch (error) {
      toast.error(error);
    } finally {
      setBusy(false);
    }
  }

  return (
    <li className={`p-4 ${highlighted ? "bg-brand-50/60" : ""}`}>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <span className="grid h-10 w-10 place-items-center rounded-full bg-zinc-100 text-sm font-bold text-zinc-600">
            {initials(application.applicantName)}
          </span>
          <div>
            <p className="font-semibold text-zinc-900">
              {application.applicantName || (
                <>
                  Ứng viên <span className="font-mono text-sm">#{shortId(application.applicantId)}</span>
                </>
              )}
              {highlighted && <span className="ml-2 text-xs font-medium text-brand-700">Mới</span>}
            </p>
            <p className="text-xs text-zinc-500">
              {application.applicantEmail && (
                <a href={`mailto:${application.applicantEmail}`} className="hover:text-brand-600">
                  {application.applicantEmail}
                </a>
              )}
              {application.applicantEmail && " · "}
              {reportMetric === "HIRED" ? `Tuyển lúc ${formatReportTime(application.hiredAt)}`
                : `Nộp lúc ${reportMetric ? formatReportTime(application.appliedAt) : formatDateTime(application.appliedAt)}`}
            </p>
            {jobTitle && (
              <Link to={`/hr/jobs/${application.jobId}/applicants`}
                className="text-xs font-medium text-brand-700 hover:underline">{jobTitle}</Link>
            )}
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {application.cvAttachmentId ? (
            <button
              type="button"
              onClick={openCv}
              disabled={busy}
              className="rounded-lg border border-zinc-300 px-3 py-1.5 text-sm font-medium text-zinc-700 hover:bg-zinc-50 disabled:opacity-60"
            >
              Xem CV
            </button>
          ) : (
            <Badge tone="neutral">Không có file CV</Badge>
          )}
          <Badge tone={status.tone}>{status.label}</Badge>
          {next.length > 0 && (
            <select
              aria-label="Đổi trạng thái đơn"
              value=""
              onChange={changeStatus}
              disabled={busy}
              className="rounded-lg border border-zinc-300 bg-white px-2 py-1.5 text-sm text-zinc-700"
            >
              <option value="">Chuyển trạng thái...</option>
              {next.map((value) => (
                <option key={value} value={value}>
                  {APPLICATION_STATUS[value]?.label || value}
                </option>
              ))}
            </select>
          )}
        </div>
      </div>
      {letter ? (
        <div className="mt-3">
          <button
            type="button"
            onClick={() => setOpen((v) => !v)}
            className="text-sm font-medium text-brand-600 hover:underline"
            aria-expanded={open}
          >
            {open ? "Ẩn thư giới thiệu" : "Xem thư giới thiệu"}
          </button>
          {open && (
            <p className="mt-2 whitespace-pre-line rounded-lg bg-zinc-50 p-3 text-sm leading-relaxed text-zinc-700">
              {letter}
            </p>
          )}
        </div>
      ) : (
        <p className="mt-3 text-sm text-zinc-400">Ứng viên không gửi thư giới thiệu.</p>
      )}
    </li>
  );
}

export default function HrApplicants() {
  const { id } = useParams();
  const [params, setParams] = useSearchParams();
  return <Applicants key={`${id ?? ""}?${params}`} id={id} params={params} setParams={setParams} />;
}

function Applicants({ id, params, setParams }) {
  const highlight = params.get("highlight");
  const from = params.get("from");
  const to = params.get("to");
  const metric = params.get("metric");
  const reporting = !id || params.has("metric") || params.has("from") || params.has("to");
  const validReport = validPeriod({ from, to }) && Object.hasOwn(METRIC_LABELS, metric);
  const page = Math.max(0, Number.parseInt(params.get("page"), 10) || 0);
  const backToStats = STATS_PATH + toQuery({
    from: params.get("dashboardFrom") ?? from,
    to: params.get("dashboardTo") ?? to,
    jobId: params.get("dashboardJobId"),
  });
  const { getToken } = useAuth();
  const [state, setState] = useState({ loading: true, error: null, job: null, applications: [], total: 0, jobTitles: {} });
  const [filter, setFilter] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (reporting && !validReport) return;
    let active = true;
    const applicationsRequest = reporting
      ? recruitmentStatsApi.details({ from, to, metric, jobId: id, page }, getToken)
      : applicationApi.forJob(id, getToken).then((applications) => ({ applications, total: applications.length, jobTitles: {} }));
    Promise.all([id ? jobApi.get(id, getToken) : null, applicationsRequest])
      .then(([job, details]) => active && setState({ loading: false, error: null, job, ...details }))
      .catch((error) => active && setState((previous) => ({ ...previous, loading: false, error })));
    return () => {
      active = false;
    };
  }, [id, getToken, reloadKey, reporting, validReport, from, to, metric, page]);

  function reload() {
    setState((s) => ({ ...s, loading: true, error: null }));
    setReloadKey((k) => k + 1);
  }

  const { job, applications, total, totalPages, jobTitles } = state;
  const shown = filter ? applications.filter((a) => a.status === filter) : applications;
  const jobBadge = job ? JOB_STATUS_LABELS[job.status] || { label: job.status, tone: "neutral" } : null;
  const subtitle = reporting && validReport ? `${METRIC_LABELS[metric]} · ${periodLabel({ from, to })}` : undefined;

  return (
    <AccountLayout
      title={reporting && !id ? "Hồ sơ tuyển dụng theo kỳ" : "Ứng viên"}
      subtitle={subtitle ?? (job ? `${applications.length} đơn ứng tuyển` : undefined)}
      actions={
        <Link to={reporting ? backToStats : "/hr/jobs"} className="text-sm font-medium text-brand-600 hover:underline">
          {reporting ? "‹ Về thống kê" : "‹ Về danh sách tin"}
        </Link>
      }
    >
      {reporting && !validReport && <ErrorBox message="Bộ lọc trong đường dẫn không hợp lệ." />}
      {state.loading && (!reporting || validReport) && <Loading />}
      {!state.loading && state.error && <ErrorBox message={loadErrorMessage(state.error)} onRetry={reload} />}

      {!state.loading && !state.error && (job || reporting) && (
        <>
          {job && <div className="mb-4 rounded-xl border border-zinc-200 bg-white p-4 shadow-card">
            <div className="flex flex-wrap items-center gap-2">
              <Link to={`/jobs/${job.id}`} className="text-lg font-bold text-zinc-900 hover:text-brand-600">
                {job.title}
              </Link>
              {jobBadge && <Badge tone={jobBadge.tone}>{jobBadge.label}</Badge>}
            </div>
            <p className="mt-1 text-sm text-zinc-500">{job.companyName}</p>
          </div>}
          {reporting && <p className="mb-4 text-sm font-medium text-zinc-700">{total} hồ sơ</p>}

          {!reporting && <div className="mb-4 flex flex-wrap gap-2">
            {STATUS_FILTERS.map(([value, label]) => (
              <button
                key={value || "all"}
                type="button"
                onClick={() => setFilter(value)}
                className={`rounded-full border px-3 py-1.5 text-sm ${
                  filter === value ? "border-brand-600 bg-brand-600 text-white" : "border-zinc-200 bg-white text-zinc-700 hover:bg-zinc-50"
                }`}
              >
                {label}
              </button>
            ))}
          </div>}

          {shown.length === 0 ? (
            <Empty
              title={reporting ? "Không có hồ sơ trên trang này"
                : applications.length === 0 ? "Chưa có ai ứng tuyển" : "Không có đơn ở trạng thái này"}
              hint={!reporting && applications.length === 0 ? "Khi có ứng viên nộp đơn, bạn sẽ nhận được thông báo." : undefined}
              action={reporting && page > 0 && (
                <button type="button" className="font-medium text-brand-700 hover:underline"
                  onClick={() => setParams((previous) => {
                    const next = new URLSearchParams(previous);
                    next.delete("page");
                    return next;
                  })}>Về trang đầu</button>
              )}
            />
          ) : (
            <ul className="divide-y divide-zinc-100 overflow-hidden rounded-xl border border-zinc-200 bg-white shadow-card">
              {shown.map((application) => (
                <ApplicationRow
                  key={application.id}
                  application={application}
                  highlighted={application.id === highlight}
                  jobTitle={!id && reporting ? jobTitles[application.jobId] : undefined}
                  reportMetric={reporting ? metric : undefined}
                  onChanged={(updated) =>
                    setState((s) => ({
                      ...s,
                      applications: s.applications.map((a) => (a.id === updated.id ? updated : a)),
                    }))
                  }
                />
              ))}
            </ul>
          )}
          {reporting && (
            <Pagination page={page} totalPages={totalPages}
              onChange={(nextPage) => setParams((previous) => {
                const next = new URLSearchParams(previous);
                next.set("page", String(nextPage));
                return next;
              })} />
          )}

          {!reporting && <p className="mt-4 text-xs text-zinc-400">
            Đổi trạng thái theo thứ tự: Đã nộp → Đang xem xét → Vào vòng trong → Đã tuyển (hoặc Không phù hợp).
            Ứng viên nhận thông báo mỗi lần đổi.
          </p>}
        </>
      )}
    </AccountLayout>
  );
}
