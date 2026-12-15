// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { useState } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import SkillInput from "./SkillInput";

const search = vi.fn();
const check = vi.fn();
vi.mock("../lib/skillApi", () => ({
  skillApi: { search: (...args) => search(...args), check: (...args) => check(...args) },
}));
const getToken = () => Promise.resolve("token");
vi.mock("../auth/useAuth", () => ({ useAuth: () => ({ getToken }) }));

const REACT = { id: 1, title: "React", titleEn: "React", group: "Công nghệ thông tin" };
const BARISTA = { id: 2, title: "Pha chế cà phê", titleEn: "Coffee making", group: "Nhà hàng - Khách sạn" };

let changes;
function Host({ initial = "", onSplit }) {
  const [value, setValue] = useState(initial);
  return (
    <SkillInput
      label="Kỹ năng 1"
      value={value}
      onSplit={onSplit}
      onChange={(patch) => {
        changes.push(patch);
        setValue(patch.skill);
      }}
    />
  );
}
const input = () => screen.getByLabelText("Kỹ năng 1");
const type = (text) => fireEvent.change(input(), { target: { value: text } });
const wait = (ms = 300) => act(() => vi.advanceTimersByTimeAsync(ms));

beforeEach(() => {
  vi.useFakeTimers();
  changes = [];
  search.mockReset().mockResolvedValue([]);
  check.mockReset().mockResolvedValue({ match: null, similar: [] });
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

describe("SkillInput", () => {
  it("gõ thì gợi ý, chọn bằng chuột thì nhận tên chuẩn và id", async () => {
    search.mockResolvedValue([BARISTA]);
    render(<Host />);
    type("pha");
    type("pha che");
    await wait();
    expect(search).toHaveBeenCalledTimes(1); // gộp các lần gõ liền nhau
    expect(search.mock.calls[0][0]).toBe("pha che");
    fireEvent.mouseDown(screen.getByRole("option"));
    expect(changes.at(-1)).toEqual({ skill: "Pha chế cà phê", skillId: 2 });
    expect(screen.queryByRole("listbox")).toBeNull();
    fireEvent.blur(input());
    await wait();
    expect(check).not.toHaveBeenCalled();
  });

  it("chọn bằng bàn phím: mũi tên và Enter", async () => {
    search.mockResolvedValue([BARISTA, REACT]);
    render(<Host />);
    type("a");
    await wait();
    fireEvent.keyDown(input(), { key: "ArrowUp" });
    expect(screen.getAllByRole("option")[1].getAttribute("aria-selected")).toBe("true");
    fireEvent.keyDown(input(), { key: "ArrowDown" });
    expect(screen.getAllByRole("option")[0].getAttribute("aria-selected")).toBe("true");
    fireEvent.keyDown(input(), { key: "Enter" });
    expect(changes.at(-1)).toEqual({ skill: "Pha chế cà phê", skillId: 2 });
  });

  it("rời ô: cách viết khác được đổi sang tên chuẩn và báo cho người dùng", async () => {
    check.mockResolvedValue({ match: REACT, similar: [] });
    render(<Host />);
    type("reactjs");
    fireEvent.blur(input());
    await wait();
    expect(changes.at(-1)).toEqual({ skill: "React", skillId: 1 });
    expect(screen.getByText(/Đã đổi/).textContent).toContain("reactjs");
  });

  it("rời ô: nhiều kỹ năng trong một ô thì báo form tách ra", async () => {
    check.mockResolvedValue({ match: null, parts: [REACT, BARISTA], similar: [] });
    const onSplit = vi.fn();
    render(<Host onSplit={onSplit} />);
    type("reactjs/pha chế");
    fireEvent.blur(input());
    await wait();
    expect(onSplit).toHaveBeenCalledWith([
      { skill: "React", skillId: 1 },
      { skill: "Pha chế cà phê", skillId: 2 },
    ]);
    expect(screen.getByText(/Đã tách/).textContent).toContain("React, Pha chế cà phê");
  });

  it("tên gần giống thì chỉ hỏi lại, không tự đổi", async () => {
    check.mockResolvedValue({ match: null, similar: [REACT] });
    render(<Host />);
    type("Raect");
    fireEvent.blur(input());
    await wait();
    expect(input().value).toBe("Raect");
    fireEvent.click(screen.getByText("Giữ nguyên"));
    expect(screen.queryByText(/Có phải/)).toBeNull();
    expect(input().value).toBe("Raect");
  });

  it("bấm tên gợi ý trong câu hỏi lại thì dùng tên đó", async () => {
    check.mockResolvedValue({ match: null, similar: [REACT] });
    render(<Host />);
    type("Raect");
    fireEvent.blur(input());
    await wait();
    fireEvent.click(screen.getByText("React"));
    expect(changes.at(-1)).toEqual({ skill: "React", skillId: 1 });
  });

  it("chưa sửa gì thì rời ô không gọi API", async () => {
    render(<Host initial="React" />);
    fireEvent.blur(input());
    await wait();
    expect(check).not.toHaveBeenCalled();
  });

  it("API lỗi vẫn gõ tự do được", async () => {
    search.mockRejectedValue(new Error("503"));
    check.mockRejectedValue(new Error("503"));
    render(<Host />);
    type("Kỹ năng lạ");
    await wait();
    fireEvent.blur(input());
    await wait();
    expect(changes.at(-1)).toEqual({ skill: "Kỹ năng lạ", skillId: null });
  });

  it("kết quả trả về sau khi đã rời ô không mở lại danh sách", async () => {
    let finish;
    search.mockReturnValue(new Promise((resolve) => (finish = resolve)));
    render(<Host />);
    type("rea");
    await wait();
    fireEvent.blur(input());
    await act(async () => finish([REACT]));
    expect(screen.queryByRole("listbox")).toBeNull();
  });
});
