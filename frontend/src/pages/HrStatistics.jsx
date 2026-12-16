import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { useAuth } from "../auth/useAuth";
import AccountLayout from "../components/AccountLayout";
import Badge from "../components/Badge";
import { Empty, ErrorBox, Loading } from "../components/PageState";
import { toQuery } from "../lib/api";
import { JOB_STATUS_LABELS } from "../lib/format";
import {
  applicantReportPath, defaultPeriod, periodLabel, recruitmentStatsApi, validPeriod,
} from "../lib/recruitmentStats";

const PANEL = "rounded-xl border border-zinc-200 bg-white p-4 shadow-card sm:p-5";
const INPUT = "mt-1 w-full rounded-lg border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900";
const numberFormat = new Intl.NumberFormat("vi-VN");

function Filters({ initial, jobs, onApply }) {
  const [draft, setDraft] = useState(initial);
  const [error, setError] = useState("");

  function submit(event) {
    event.preventDefault();
    if (!validPeriod(draft)) {
      setError("Chọn ngày hợp lệ. Ngày đầu phải trước hoặc cùng ngày cuối.");
      return;
    }
    setError("");
    onApply(draft);
  }

  return (
    <form onSubmit={submit} className={PANEL}>
      <div className="grid items-end gap-3 sm:grid-cols-2 xl:grid-cols-[1fr_1fr_1.4fr_auto]">
        <label className="text-sm font-medium text-zinc-700">
          Từ ngày
          <input type="date" required value={draft.from} className={INPUT}
            onChange={(event) => setDraft({ ...draft, from: event.target.value })} />
        </label>
        <label className="text-sm font-medium text-zinc-700">
          Đến ngày
          <input type="date" required value={draft.to} className={INPUT}
            onChange={(event) => setDraft({ ...draft, to: event.target.value })} />
        </label>
        <label className="text-sm font-medium text-zinc-700">
          Tin tuyển dụng
          <select className={INPUT} value={draft.jobId}
            onChange={(event) => setDraft({ ...draft, jobId: event.target.value })}>
            <option value="">Tất cả tin của tôi</option>
            {draft.jobId && !jobs.some((job) => job.id === draft.jobId) && (
              <option value={draft.jobId}>Tin đã chọn</option>
            )}
            {jobs.map((job) => <option key={job.id} value={job.id}>{job.title}</option>)}
          </select>
        </label>
        <button className="rounded-lg bg-brand-600 px-4 py-2 text-sm font-semibold text-white hover:bg-brand-700">
          Áp dụng
        </button>
      </div>
      {error && <p role="alert" className="mt-2 text-sm text-red-700">{error}</p>}
    </form>
  );
}

function TimelineBar({ value, max, label, to, tone }) {
  if (!value) return <span className="w-9 text-center text-xs text-zinc-400" aria-label={label}>0</span>;
  return (
    <Link to={to} aria-label={label} title={label}
      className="flex w-9 flex-col items-center rounded-t-md text-xs font-semibold text-zinc-800 hover:brightness-90 focus-visible:outline-2 focus-visible:outline-offset-2">
      <span className="mb-0.5">{numberFormat.format(value)}</span>
      <span aria-hidden="true" className={`w-full rounded-t-md ${tone}`}
        style={{ height: `${Math.max(2, (value / max) * 136)}px` }} />
    </Link>
  );
}

function Timeline({ buckets, filters }) {
  const max = buckets.reduce((largest, bucket) => Math.max(largest, bucket.applied, bucket.hired), 1);
  return (
    <section className={PANEL} aria-labelledby="recruitment-timeline">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id="recruitment-timeline" className="font-bold text-zinc-900">Đơn mới và lượt tuyển theo thời gian</h2>
        <div className="flex gap-3 text-xs text-zinc-600">
          <span className="flex items-center gap-1.5"><span className="h-2.5 w-2.5 rounded-sm bg-brand-600" />Đơn mới</span>
          <span className="flex items-center gap-1.5"><span className="h-2.5 w-2.5 rounded-sm bg-emerald-700" />Đã tuyển</span>
        </div>
      </div>
      {buckets.length ? (
        <>
          <p className="mt-1 text-xs text-zinc-500">Chọn một cột để xem hồ sơ của kỳ đó. Biểu đồ hiển thị các kỳ có phát sinh.</p>
          <div className="mt-3 overflow-x-auto">
            <div className="flex min-w-max gap-2 pb-2">
              {buckets.map((bucket) => {
                const label = periodLabel(bucket);
                return (
                  <div key={bucket.from} className="w-28">
                    <div className="flex h-40 items-end justify-center gap-1 border-b border-zinc-200">
                      <TimelineBar value={bucket.applied} max={max} tone="bg-brand-600"
                        label={`${bucket.applied} đơn mới, ${label}`}
                        to={applicantReportPath(filters, "APPLIED", bucket)} />
                      <TimelineBar value={bucket.hired} max={max} tone="bg-emerald-700"
                        label={`${bucket.hired} lượt tuyển, ${label}`}
                        to={applicantReportPath(filters, "HIRED", bucket)} />
                    </div>
                    <p className="mt-2 text-center text-xs leading-4 text-zinc-600">{label}</p>
                  </div>
                );
              })}
            </div>
          </div>
        </>
      ) : <p className="mt-4 text-sm text-zinc-500">Chưa có đơn mới hoặc lượt tuyển trong khoảng ngày này.</p>}
    </section>
  );
}

function JobHiringChart({ jobs, filters }) {
  const hired = jobs.filter((job) => job.hired > 0).sort((left, right) => right.hired - left.hired);
  return (
    <section className={PANEL} aria-labelledby="recruitment-hired">
      <h2 id="recruitment-hired" className="font-bold text-zinc-900">Lượt tuyển theo tin</h2>
      {hired.length ? (
        <ul className="mt-3 max-h-80 space-y-2 overflow-y-auto">
          {hired.map((job) => (
            <li key={job.id}>
              <Link to={applicantReportPath(filters, "HIRED", filters, job.id)}
                className="block rounded-lg p-2 hover:bg-zinc-50 focus-visible:outline-2 focus-visible:outline-offset-2">
                <div className="mb-1 flex justify-between gap-3 text-sm font-medium text-zinc-800">
                  <span>{job.title}</span><span>{numberFormat.format(job.hired)} lượt</span>
                </div>
                <div className="h-2.5 overflow-hidden rounded-full bg-zinc-100" aria-hidden="true">
                  <div className="h-full rounded-full bg-emerald-700"
                    style={{ width: `${(job.hired / hired[0].hired) * 100}%` }} />
                </div>
              </Link>
            </li>
          ))}
        </ul>
      ) : <p className="mt-4 text-sm text-zinc-500">Chưa có lượt tuyển nào được ghi nhận trong kỳ.</p>}
    </section>
  );
}

function JobTable({ jobs, filters }) {
  return (
    <section className={PANEL} aria-labelledby="recruitment-jobs">
      <h2 id="recruitment-jobs" className="font-bold text-zinc-900">Chi tiết theo tin</h2>
      <div className="mt-3 overflow-x-auto">
        <table className="w-full min-w-[26rem] text-left text-sm">
          <thead className="border-b border-zinc-200 text-zinc-600">
            <tr><th scope="col" className="py-2 pr-3">Tin tuyển dụng</th><th scope="col">Trạng thái</th>
              <th scope="col" className="text-right">Đơn mới</th><th scope="col" className="text-right">Đã tuyển</th></tr>
          </thead>
          <tbody className="divide-y divide-zinc-100">
            {jobs.map((job) => {
              const status = JOB_STATUS_LABELS[job.status];
              return (
                <tr key={job.id}>
                  <th scope="row" className="py-2 pr-3 text-left font-medium">
                    <Link to={applicantReportPath(filters, "APPLIED", filters, job.id)}
                      className="text-brand-700 hover:underline">{job.title}</Link>
                  </th>
                  <td className="py-2">{status && <Badge tone={status.tone}>{status.label}</Badge>}</td>
                  <td className="text-right">{numberFormat.format(job.applied)}</td>
                  <td className="text-right">{job.hired ? (
                    <Link to={applicantReportPath(filters, "HIRED", filters, job.id)}
                      aria-label={`${job.hired} lượt tuyển của ${job.title}`}
                      className="font-medium text-brand-700 hover:underline">{numberFormat.format(job.hired)}</Link>
                  ) : "0"}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </section>
  );
}

export default function HrStatistics() {
  const { getToken } = useAuth();
  const [params, setParams] = useSearchParams();
  const [reload, setReload] = useState(0);
  const [result, setResult] = useState(null);
  const defaults = defaultPeriod();
  const from = params.get("from") ?? defaults.from;
  const to = params.get("to") ?? defaults.to;
  const jobId = params.get("jobId") ?? "";
  const filters = { from, to, jobId };
  const key = toQuery(filters);
  const valid = validPeriod(filters);

  useEffect(() => {
    if (!valid) return;
    let active = true;
    recruitmentStatsApi.summary({ from, to, jobId }, getToken)
      .then((data) => active && setResult({ key, reload, data }))
      .catch(() => active && setResult((previous) => ({ key, reload, error: true, data: previous?.data })));
    return () => { active = false; };
  }, [from, to, jobId, getToken, key, reload, valid]);

  const current = result?.key === key && result.reload === reload ? result : null;
  const stats = current && !current.error ? current.data : null;
  return (
    <AccountLayout title="Thống kê tuyển dụng">
      <div className="space-y-4">
        <Filters key={key} initial={filters} jobs={result?.data?.jobs ?? []}
          onApply={(next) => setParams(toQuery(next))} />
        {!valid && <ErrorBox message="Khoảng ngày trong đường dẫn không hợp lệ. Hãy chọn lại ngày." />}
        {valid && !current && <Loading label="Đang tải thống kê..." />}
        {valid && current?.error && (
          <ErrorBox message="Không tải được thống kê tuyển dụng." onRetry={() => setReload((value) => value + 1)} />
        )}
        {valid && stats && (
          <>
            <div className="grid gap-3 sm:grid-cols-3">
              {[["Tin đã đăng", stats.published], ["Đơn mới", stats.applied], ["Lượt tuyển thành công", stats.hired]]
                .map(([label, value]) => (
                  <div key={label} className={PANEL}>
                    <p className="text-sm font-medium text-zinc-600">{label}</p>
                    <p className="mt-1 text-3xl font-bold text-zinc-900">{numberFormat.format(value)}</p>
                  </div>
                ))}
            </div>
            {stats.jobs.length === 0 ? <Empty title="Bạn chưa có tin tuyển dụng" /> : (
              <>
                <Timeline buckets={stats.timeline} filters={filters} />
                <JobHiringChart jobs={stats.byJob} filters={filters} />
                <JobTable jobs={stats.byJob} filters={filters} />
                <p className="text-xs text-zinc-500">Lượt tuyển theo kỳ chỉ tính hồ sơ đã có ngày tuyển được ghi nhận.</p>
              </>
            )}
          </>
        )}
      </div>
    </AccountLayout>
  );
}
