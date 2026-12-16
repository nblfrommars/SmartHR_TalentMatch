// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, expect, it, vi } from "vitest";
import HrApplicants from "./HrApplicants";
import HrStatistics from "./HrStatistics";
import { defaultPeriod } from "../lib/recruitmentStats";

const { request, getToken } = vi.hoisted(() => ({ request: vi.fn(), getToken: vi.fn() }));
vi.mock("../lib/api", async (load) => ({ ...await load(), apiRequest: request }));
vi.mock("../auth/useAuth", () => ({ useAuth: () => ({ getToken }) }));
vi.mock("../components/AccountLayout", () => ({
  default: ({ title, actions, children }) => <main><h1>{title}</h1>{actions}{children}</main>,
}));
vi.mock("../lib/toastContext", () => ({ useToast: () => ({}) }));

afterEach(() => {
  cleanup();
  request.mockReset();
});

it("uses the Vietnam calendar for the default 30 days", () => {
  expect(defaultPeriod(new Date("2026-11-30T17:00:00Z"))).toEqual({ from: "2026-11-02", to: "2026-12-01" });
});

it("opens the matching hires and returns to the full date range", async () => {
  request.mockImplementation((path) => {
    if (path.includes("/details?")) {
      return Promise.resolve({
        total: 1,
        totalPages: 1,
        jobTitles: { job: "Backend Developer" },
        applications: [{ id: "application", jobId: "job", applicantName: "Ứng viên A", status: "HIRED",
          appliedAt: "2026-11-28T00:00:00Z", hiredAt: "2026-12-03T00:00:00Z" }],
      });
    }
    const job = { id: "job", title: "Backend Developer", status: "OPEN" };
    return Promise.resolve({
      published: 0, applied: 0, hired: 1, jobs: [job], byJob: [{ ...job, applied: 0, hired: 1 }],
      timeline: [{ from: "2026-12-03", to: "2026-12-03", applied: 0, hired: 1 }],
    });
  });

  render(
    <MemoryRouter initialEntries={["/hr/statistics?from=2026-12-01&to=2026-12-15"]}>
      <Routes>
        <Route path="/hr/statistics" element={<HrStatistics />} />
        <Route path="/hr/statistics/applicants" element={<HrApplicants />} />
      </Routes>
    </MemoryRouter>,
  );
  await screen.findByRole("link", { name: "1 lượt tuyển, 03/12/2026" });
  fireEvent.change(screen.getByLabelText("Từ ngày"), { target: { value: "2026-12-02" } });
  fireEvent.change(screen.getByLabelText("Đến ngày"), { target: { value: "2026-12-16" } });
  fireEvent.click(screen.getByRole("button", { name: "Áp dụng" }));
  fireEvent.click(await screen.findByRole("link", { name: "1 lượt tuyển, 03/12/2026" }));
  expect(await screen.findByText("Ứng viên A")).toBeTruthy();
  expect(request).toHaveBeenCalledWith(
    "/api/v1/applications/recruitment-stats/details?from=2026-12-03&to=2026-12-03&metric=HIRED&page=0",
    { getToken },
  );
  expect(screen.getByRole("link", { name: /Về thống kê/ }).getAttribute("href"))
    .toBe("/hr/statistics?from=2026-12-02&to=2026-12-16");
});
