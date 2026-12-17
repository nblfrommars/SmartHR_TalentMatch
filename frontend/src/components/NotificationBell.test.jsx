// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import NotificationBell from "./NotificationBell";

const listMock = vi.fn();
const markReadMock = vi.fn();
const markAllReadMock = vi.fn();
const toastErrorMock = vi.fn();
const navigateMock = vi.fn();
let notifState;

vi.mock("react-router-dom", async (importOriginal) => {
  const actual = await importOriginal();
  return { ...actual, useNavigate: () => navigateMock };
});
vi.mock("../auth/useAuth", () => ({ useAuth: () => ({ getToken: async () => "tok" }) }));
vi.mock("../lib/notificationApi", async (importOriginal) => {
  const actual = await importOriginal();
  return { ...actual, notificationApi: { list: (...a) => listMock(...a) } };
});
vi.mock("../lib/notificationContext", () => ({ useNotifications: () => notifState }));
vi.mock("../lib/toastContext", () => ({ useToast: () => ({ error: toastErrorMock }) }));

beforeEach(() => {
  listMock.mockReset();
  markReadMock.mockReset().mockResolvedValue({});
  markAllReadMock.mockReset().mockResolvedValue({});
  toastErrorMock.mockReset();
  navigateMock.mockReset();
  notifState = {
    unread: 3,
    connected: true,
    changeKey: 0,
    markRead: markReadMock,
    markAllRead: markAllReadMock,
  };
});
afterEach(cleanup);

describe("NotificationBell", () => {
  it("caps unread badge at 99+", () => {
    notifState.unread = 120;
    render(
      <MemoryRouter>
        <NotificationBell />
      </MemoryRouter>,
    );
    expect(screen.getByText("99+")).toBeTruthy();
  });

  it("loads notifications on open, marks item read and navigates", async () => {
    listMock.mockResolvedValue({
      items: [
        {
          id: "n1",
          type: "APPLICATION_RECEIVED",
          title: "Đơn mới",
          body: "Ứng viên vừa nộp đơn",
          read: false,
          createdAt: new Date().toISOString(),
          data: { jobId: "j1", applicationId: "a1" },
        },
      ],
    });
    render(
      <MemoryRouter>
        <NotificationBell />
      </MemoryRouter>,
    );

    fireEvent.click(screen.getByRole("button", { name: /Thông báo/ }));
    const item = await screen.findByText("Đơn mới");
    fireEvent.click(item);

    expect(markReadMock).toHaveBeenCalledWith("n1");
    expect(navigateMock).toHaveBeenCalledWith("/hr/jobs/j1/applicants?highlight=a1");
  });

  it("renders error message when loading notifications fails", async () => {
    listMock.mockRejectedValue(new Error("Network error"));
    render(
      <MemoryRouter>
        <NotificationBell />
      </MemoryRouter>,
    );

    fireEvent.click(screen.getByRole("button", { name: /Thông báo/ }));
    expect(await screen.findByText("Không tải được thông báo.")).toBeTruthy();
  });

  it("calls markAllRead and reports error via toast on failure", async () => {
    listMock.mockResolvedValue({ items: [] });
    const err = new Error("Failed");
    markAllReadMock.mockRejectedValue(err);
    render(
      <MemoryRouter>
        <NotificationBell />
      </MemoryRouter>,
    );

    fireEvent.click(screen.getByRole("button", { name: /Thông báo/ }));
    fireEvent.click(await screen.findByText("Đánh dấu đã đọc tất cả"));

    await waitFor(() => expect(toastErrorMock).toHaveBeenCalledWith(err));
  });
});
