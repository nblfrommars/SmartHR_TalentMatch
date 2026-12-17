// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "../lib/api";
import { jobToForm } from "../lib/jobFormModel";
import JobForm from "./JobForm";

const check = vi.fn();
vi.mock("../lib/skillApi", () => ({ skillApi: { search: () => Promise.resolve([]), check: (...a) => check(...a) } }));
const getToken = () => Promise.resolve("token");
vi.mock("../auth/useAuth", () => ({ useAuth: () => ({ getToken }) }));

const skills = (...names) => names.map((skill) => ({ skill, mustHave: false, required: true }));
const open = (...names) =>
  render(<JobForm initial={jobToForm({ skills: skills(...names) })} industries={[]} locations={[]} submitLabel="Đăng tin" onSubmit={vi.fn()} />);
const names = () => screen.getAllByRole("combobox", { name: /^Kỹ năng \d/ }).map((input) => input.value);

beforeEach(() => {
  vi.useFakeTimers();
  check.mockReset();
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

describe("JobForm - kỹ năng", () => {
  it("xóa dòng trong lúc chờ kiểm tra tên thì kết quả không ghi nhầm sang dòng khác", async () => {
    const answers = [];
    check.mockImplementation(() => new Promise((resolve) => answers.push(resolve)));
    open("Docker", "Git", "Linux");
    const second = screen.getByLabelText("Kỹ năng 2");
    fireEvent.change(second, { target: { value: "reactjs" } });
    fireEvent.blur(second);
    await act(() => vi.advanceTimersByTimeAsync(10));
    fireEvent.click(screen.getByLabelText("Xóa kỹ năng 1"));
    await act(async () => answers[0]({ match: { id: 1, title: "React" }, similar: [] }));
    expect(names()).toEqual(["React", "Linux"]);

    const first = screen.getByLabelText("Kỹ năng 1");
    fireEvent.change(first, { target: { value: "k8s" } });
    fireEvent.blur(first);
    await act(() => vi.advanceTimersByTimeAsync(10));
    fireEvent.click(screen.getByLabelText("Xóa kỹ năng 1"));
    await act(async () => answers[1]({ match: { id: 2, title: "Kubernetes" }, similar: [] }));
    expect(names()).toEqual(["Linux"]);
  });

  it("PostgreSQL/Redis được tách thành hai dòng, giữ mức độ đã chọn", async () => {
    check.mockResolvedValue({ match: null, parts: [{ id: 1, title: "PostgreSQL" }, { id: 2, title: "Redis" }], similar: [] });
    open("Java", "Git");
    fireEvent.change(screen.getByLabelText("Mức độ kỹ năng 2"), { target: { value: "MUST" } });
    const second = screen.getByLabelText("Kỹ năng 2");
    fireEvent.change(second, { target: { value: "postgresql/redis" } });
    fireEvent.blur(second);
    await act(() => vi.advanceTimersByTimeAsync(10));
    expect(names()).toEqual(["Java", "PostgreSQL", "Redis"]);
    expect(screen.getByLabelText("Mức độ kỹ năng 3").value).toBe("MUST");
  });

  it("báo lỗi khi một kỹ năng bị nhập hai lần", () => {
    open("React", "react");
    fireEvent.submit(screen.getByText("Đăng tin").closest("form"));
    expect(screen.getByText(/bị nhập hai lần/)).toBeTruthy();
  });

  it("báo lỗi khi lương tối thiểu lớn hơn tối đa, hạn nộp ở quá khứ, hoặc chỉ có kỹ năng Điểm cộng", () => {
    const onSubmit = vi.fn();
    render(
      <JobForm
        initial={{
          ...jobToForm({
            companyName: "Acme",
            title: "Dev",
            description: "Build",
            level: "SENIOR",
            jobType: "FULL_TIME",
            workMode: "REMOTE",
            industry: { id: "ind-1" },
            location: { id: "loc-1" },
            salaryMin: 40_000_000,
            salaryMax: 20_000_000,
            deadline: "2020-01-01T10:00:00Z",
            skills: [{ skill: "Kubernetes", mustHave: false, required: false }],
          }),
        }}
        industries={[{ id: "ind-1", name: "IT" }]}
        locations={[{ id: "loc-1", name: "Hà Nội" }]}
        submitLabel="Đăng tin"
        onSubmit={onSubmit}
      />,
    );

    fireEvent.submit(screen.getByText("Đăng tin").closest("form"));
    expect(screen.getByText("Lương tối đa phải lớn hơn hoặc bằng lương tối thiểu")).toBeTruthy();
    expect(screen.getByText("Hạn nộp phải ở tương lai")).toBeTruthy();
    expect(screen.getByText("Cần ít nhất một kỹ năng mức Bắt buộc hoặc Yêu cầu")).toBeTruthy();
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it("gửi payload hợp lệ quy đổi lương sang VND và hiển thị lỗi trường từ ApiError", async () => {
    const future = new Date(Date.now() + 7 * 86_400_000).toISOString();
    const onSubmit = vi.fn().mockResolvedValueOnce(undefined);
    const validInitial = jobToForm({
      companyName: " Acme ",
      title: " Senior Dev ",
      description: " Build APIs ",
      level: "SENIOR",
      jobType: "FULL_TIME",
      workMode: "REMOTE",
      industry: { id: "ind-1" },
      location: { id: "loc-1" },
      salaryMin: 20_000_000,
      salaryMax: 35_000_000,
      minYearsExp: 3,
      deadline: future,
      skills: [{ skill: "Java", mustHave: true, required: true }],
    });

    const { rerender } = render(
      <JobForm
        initial={validInitial}
        industries={[{ id: "ind-1", name: "IT" }]}
        locations={[{ id: "loc-1", name: "Hà Nội" }]}
        submitLabel="Đăng tin"
        onSubmit={onSubmit}
      />,
    );

    await act(async () => {
      fireEvent.submit(screen.getByText("Đăng tin").closest("form"));
    });
    expect(onSubmit).toHaveBeenCalledWith(
      expect.objectContaining({
        companyName: "Acme",
        title: "Senior Dev",
        salaryMin: 20_000_000,
        salaryMax: 35_000_000,
        minYearsExp: 3,
        skills: [{ skill: "Java", mustHave: true, required: true }],
      }),
    );

    const apiErr = new ApiError(400, "Bad", [{ field: "salaryRangeValid", message: "Lương không hợp lệ" }]);
    const failingSubmit = vi.fn().mockRejectedValue(apiErr);
    rerender(
      <JobForm
        initial={validInitial}
        industries={[{ id: "ind-1", name: "IT" }]}
        locations={[{ id: "loc-1", name: "Hà Nội" }]}
        submitLabel="Đăng tin"
        onSubmit={failingSubmit}
      />,
    );

    try {
      await act(async () => {
        fireEvent.submit(screen.getByText("Đăng tin").closest("form"));
      });
    } catch {
      void 0;
    }
    expect(screen.getByText("Lương không hợp lệ")).toBeTruthy();
  });
});
