// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import AdminSkills from "./AdminSkills";

const { getToken, skills, skillAliases, deleteSkillAlias } = vi.hoisted(() => ({
  getToken: vi.fn(),
  skills: vi.fn(),
  skillAliases: vi.fn(),
  deleteSkillAlias: vi.fn(),
}));

vi.mock("../auth/useAuth", () => ({ useAuth: () => ({ getToken }) }));
vi.mock("../components/AccountLayout", () => ({ default: ({ children }) => <main>{children}</main> }));
vi.mock("../lib/adminApi", () => ({ adminApi: { skills, skillAliases, deleteSkillAlias } }));
vi.mock("../lib/toastContext", () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }));

beforeEach(() => {
  skills.mockReset().mockImplementation(async (query, page) => ({
    items: query || page ? [{ id: 1, title: "React" }] : [{ id: 2, title: ".NET" }],
    totalPages: 2,
  }));
  skillAliases.mockReset().mockResolvedValue([{ id: 9, name: "reactjs", canonical: false }]);
  deleteSkillAlias.mockReset().mockResolvedValue(null);
});

afterEach(cleanup);

async function openFilteredAliases() {
  render(<AdminSkills />);
  await screen.findByText(".NET");
  const input = screen.getByRole("searchbox");
  fireEvent.change(input, { target: { value: "reactjs" } });
  fireEvent.click(screen.getByRole("button", { name: "Tìm" }));
  await screen.findByText("React");
  fireEvent.click(screen.getByRole("button", { name: "Sau" }));
  fireEvent.click(screen.getByRole("button", { name: "Cách viết" }));
  await screen.findByText("Cách viết của React");
  return input;
}

it("trở về trang đầu và đóng khung cách viết khi xóa từ khóa", async () => {
  const input = await openFilteredAliases();
  fireEvent.change(input, { target: { value: "" } });

  expect(await screen.findByText(".NET")).toBeTruthy();
  expect(skills).toHaveBeenLastCalledWith("", 0, getToken);
  expect(screen.queryByText("Cách viết của React")).toBeNull();
});

it("xóa bộ lọc sau khi xóa alias thành công", async () => {
  const input = await openFilteredAliases();
  fireEvent.click(await screen.findByRole("button", { name: "Xóa", exact: true }));
  fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Xóa" }));

  expect(await screen.findByText(".NET")).toBeTruthy();
  expect(deleteSkillAlias).toHaveBeenCalledWith(1, 9, getToken);
  expect(skills).toHaveBeenLastCalledWith("", 0, getToken);
  expect(input.value).toBe("");
  expect(screen.queryByText("Cách viết của React")).toBeNull();
});
