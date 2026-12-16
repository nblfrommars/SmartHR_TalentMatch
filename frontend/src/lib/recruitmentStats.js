import { apiRequest, toQuery } from "./api";

const API = "/api/v1/applications/recruitment-stats";
export const STATS_PATH = "/hr/statistics";
export const METRIC_LABELS = { APPLIED: "Đơn mới", HIRED: "Đã tuyển" };

const localDate = new Intl.DateTimeFormat("en-CA", {
  timeZone: "Asia/Ho_Chi_Minh", year: "numeric", month: "2-digit", day: "2-digit",
});
const localTimestamp = new Intl.DateTimeFormat("vi-VN", {
  timeZone: "Asia/Ho_Chi_Minh", dateStyle: "short", timeStyle: "short",
});

export function defaultPeriod(now = new Date()) {
  const parts = Object.fromEntries(localDate.formatToParts(now).map(({ type, value }) => [type, value]));
  const to = new Date(`${parts.year}-${parts.month}-${parts.day}T00:00:00Z`);
  const from = new Date(to);
  from.setUTCDate(from.getUTCDate() - 29);
  return { from: from.toISOString().slice(0, 10), to: to.toISOString().slice(0, 10) };
}

function isCalendarDate(value) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value) || value.startsWith("0000")) return false;
  const date = new Date(value);
  return !Number.isNaN(date.getTime()) && date.toISOString().slice(0, 10) === value;
}

export function validPeriod({ from, to }) {
  return isCalendarDate(from) && isCalendarDate(to) && from <= to;
}

export function periodLabel({ from, to }) {
  const display = (date) => date.split("-").reverse().join("/");
  return from === to ? display(from) : `${display(from)} – ${display(to)}`;
}

export function formatReportTime(value) {
  return value ? localTimestamp.format(new Date(value)) : "";
}

export function applicantReportPath(filters, metric, period = filters, jobId = filters.jobId) {
  const path = jobId ? `/hr/jobs/${encodeURIComponent(jobId)}/applicants` : `${STATS_PATH}/applicants`;
  return path + toQuery({
    from: period.from,
    to: period.to,
    metric,
    dashboardFrom: filters.from,
    dashboardTo: filters.to,
    dashboardJobId: filters.jobId,
  });
}

export const recruitmentStatsApi = {
  summary: (filters, getToken) => apiRequest(API + toQuery(filters), { getToken }),
  details: (filters, getToken) => apiRequest(`${API}/details${toQuery(filters)}`, { getToken }),
};
