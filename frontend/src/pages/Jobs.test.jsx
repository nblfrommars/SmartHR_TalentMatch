// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import Jobs from "./Jobs";

const search = vi.fn();
vi.mock("../lib/jobApi", () => ({ jobApi: { search: (...args) => search(...args) } }));
vi.mock("../lib/useReferenceData", () => ({ useReferenceData: () => ({ industries: [], locations: [] }) }));
// Trang bọc trong layout có header (đăng nhập, chuông thông báo): không cần cho test này
vi.mock("../components/PublicLayout", () => ({ default: ({ children }) => <div>{children}</div> }));

const page = (titles) => ({
  content: titles.map((title, i) => ({ id: `job-${i}`, title, companyName: "Acme", skills: [], deadline: null })),
  totalElements: titles.length,
  totalPages: 1,
  number: 0,
});

beforeEach(() => {
  search.mockReset();
  search.mockImplementation((params) => Promise.resolve(page(params.keyword ? ["Java Dev"] : ["Java Dev", "React Dev"])));
});
afterEach(cleanup);

describe("Jobs - Xóa bộ lọc", () => {
  it("bấm Xóa bộ lọc nhiều lần không bị kẹt ở trạng thái đang tải", async () => {
    render(
      <MemoryRouter initialEntries={["/jobs?keyword=java"]}>
        <Jobs />
      </MemoryRouter>,
    );
    expect(await screen.findByText("Java Dev")).toBeTruthy();

    fireEvent.click(screen.getByText("Xóa bộ lọc"));
    expect(await screen.findByText("React Dev")).toBeTruthy();
    expect(search).toHaveBeenCalledTimes(2);

    // Lần 2: không còn bộ lọc nào, danh sách giữ nguyên, không gọi API thừa
    fireEvent.click(screen.getByText("Xóa bộ lọc"));
    expect(screen.getByText("React Dev")).toBeTruthy();
    expect(screen.queryByText("Đang tìm kiếm...")).toBeNull();
    expect(search).toHaveBeenCalledTimes(2);
  });
});
