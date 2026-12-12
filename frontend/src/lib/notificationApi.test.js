import { describe, expect, it } from "vitest";
import { scorePercent, scoreTone } from "./aiApi";
import { notificationLink } from "./notificationApi";

describe("notificationLink", () => {
  it("HR: đơn mới và rút đơn mở danh sách ứng viên, làm nổi bật đơn", () => {
    const data = { jobId: "j1", applicationId: "a1" };
    expect(notificationLink({ type: "APPLICATION_RECEIVED", data })).toBe("/hr/jobs/j1/applicants?highlight=a1");
    expect(notificationLink({ type: "APPLICATION_WITHDRAWN", data })).toBe("/hr/jobs/j1/applicants?highlight=a1");
    expect(notificationLink({ type: "JOB_EXPIRED", data: { jobId: "j1" } })).toBe("/hr/jobs/j1/applicants");
  });

  it("ứng viên: đổi trạng thái mở trang đơn ứng tuyển", () => {
    expect(notificationLink({ type: "APPLICATION_STATUS_CHANGED", data: { jobId: "j1" } })).toBe("/me/applications");
    expect(notificationLink({ type: "INVITATION_RECEIVED", data: { jobId: "j1" } })).toBe("/me/invitations");
    expect(notificationLink({ type: "INVITATION_CANCELLED", data: { jobId: "j1" } })).toBe("/me/invitations");
    expect(notificationLink({ type: "INVITATION_DECLINED", data: { jobId: "j1" } })).toBe("/hr/jobs/j1/matches");
  });
});

describe("điểm phù hợp", () => {
  it("đổi 0..1 sang phần trăm và chọn màu", () => {
    expect(scorePercent(0.734)).toBe(73);
    expect(scorePercent(1.2)).toBe(100);
    expect(scorePercent(undefined)).toBeNull();
    expect(scoreTone(0.8)).toBe("success");
    expect(scoreTone(0.5)).toBe("accent");
    expect(scoreTone(0.1)).toBe("neutral");
  });
});
