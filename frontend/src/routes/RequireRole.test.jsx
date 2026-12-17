// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import RequireRole from "./RequireRole";

const mockAuth = vi.fn();
vi.mock("../auth/useAuth", () => ({ useAuth: () => mockAuth() }));
vi.mock("../components/PublicLayout", () => ({ default: ({ children }) => <div>{children}</div> }));

afterEach(() => {
  cleanup();
  mockAuth.mockReset();
});

const renderGate = (roles = ["HR"]) =>
  render(
    <MemoryRouter>
      <RequireRole roles={roles}>
        <div>Protected Content</div>
      </RequireRole>
    </MemoryRouter>,
  );

describe("RequireRole", () => {
  it("shows loading indicator while auth is initializing", () => {
    mockAuth.mockReturnValue({ ready: false, authenticated: false, unavailable: false, hasRole: () => false });
    renderGate();
    expect(screen.getByText("Đang kiểm tra đăng nhập...")).toBeTruthy();
    expect(screen.queryByText("Protected Content")).toBeNull();
  });

  it("prompts login when unauthenticated and calls login on click", () => {
    const login = vi.fn();
    mockAuth.mockReturnValue({ ready: true, authenticated: false, unavailable: false, hasRole: () => false, login });
    renderGate();
    expect(screen.getByText("Bạn cần đăng nhập")).toBeTruthy();
    fireEvent.click(screen.getByText("Đăng nhập"));
    expect(login).toHaveBeenCalledOnce();
  });

  it("shows Keycloak unavailable message when auth server is unreachable", () => {
    mockAuth.mockReturnValue({ ready: true, authenticated: false, unavailable: true, hasRole: () => false });
    renderGate();
    expect(screen.getByText(/Không kết nối được tới máy chủ đăng nhập/)).toBeTruthy();
  });

  it("shows pending approval gate when authenticated user has no assigned role", () => {
    const logout = vi.fn();
    mockAuth.mockReturnValue({ ready: true, authenticated: true, unavailable: false, hasRole: () => false, logout });
    renderGate(["HR"]);
    expect(screen.getByText("Tài khoản đang chờ duyệt")).toBeTruthy();
    fireEvent.click(screen.getByText("Đăng xuất"));
    expect(logout).toHaveBeenCalledOnce();
  });

  it("shows access denied when authenticated user has wrong role", () => {
    mockAuth.mockReturnValue({
      ready: true,
      authenticated: true,
      unavailable: false,
      hasRole: (r) => r === "USER",
    });
    renderGate(["HR", "ADMIN"]);
    expect(screen.getByText("Không có quyền truy cập")).toBeTruthy();
    expect(screen.queryByText("Protected Content")).toBeNull();
  });

  it("renders children when user has an allowed role", () => {
    mockAuth.mockReturnValue({
      ready: true,
      authenticated: true,
      unavailable: false,
      hasRole: (r) => r === "HR",
    });
    renderGate(["HR", "ADMIN"]);
    expect(screen.getByText("Protected Content")).toBeTruthy();
  });
});
