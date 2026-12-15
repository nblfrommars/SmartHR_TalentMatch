// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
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
});
