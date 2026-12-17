import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError, apiRequest, errorText, toQuery } from "./api";

afterEach(() => {
  vi.restoreAllMocks();
});

describe("apiRequest", () => {
  it("attaches Bearer token and JSON body and parses response", async () => {
    const fetchMock = vi.spyOn(globalThis, "fetch").mockResolvedValue({
      ok: true,
      status: 200,
      text: async () => JSON.stringify({ id: "job-1" }),
    });

    const data = await apiRequest("/api/v1/jobs", {
      method: "POST",
      body: { title: "Dev" },
      getToken: async () => "jwt-123",
    });

    expect(data).toEqual({ id: "job-1" });
    const [path, init] = fetchMock.mock.calls[0];
    expect(path).toBe("/api/v1/jobs");
    expect(init.headers.get("Authorization")).toBe("Bearer jwt-123");
    expect(init.headers.get("Content-Type")).toBe("application/json");
    expect(init.body).toBe(JSON.stringify({ title: "Dev" }));
  });

  it("returns null on 204 and does not set Content-Type for FormData", async () => {
    const fetchMock = vi.spyOn(globalThis, "fetch").mockResolvedValue({
      ok: true,
      status: 204,
      text: async () => "",
    });
    const formData = new FormData();
    formData.append("file", "x");

    const res = await apiRequest("/api/v1/attachments", { method: "POST", body: formData });

    expect(res).toBeNull();
    expect(fetchMock.mock.calls[0][1].headers.has("Content-Type")).toBe(false);
  });

  it("throws ApiError with field details on HTTP error responses", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue({
      ok: false,
      status: 400,
      json: async () => ({
        message: "Validation failed",
        details: [{ field: "title", message: "must not be blank" }],
      }),
    });

    let caught;
    try {
      await apiRequest("/api/v1/jobs", { method: "POST", body: {} });
    } catch (err) {
      caught = err;
    }

    expect(caught).toBeInstanceOf(ApiError);
    expect(caught.status).toBe(400);
    expect(caught.fieldErrors()).toEqual({ title: "must not be blank" });
    expect(errorText(caught)).toContain("Validation failed");
  });

  it("throws ApiError(0) on network failure and rethrows AbortError", async () => {
    vi.spyOn(globalThis, "fetch").mockRejectedValueOnce(new TypeError("Failed to fetch"));
    await expect(apiRequest("/api/v1/jobs")).rejects.toMatchObject({ status: 0 });

    const abortErr = Object.assign(new Error("Aborted"), { name: "AbortError" });
    vi.spyOn(globalThis, "fetch").mockRejectedValueOnce(abortErr);
    await expect(apiRequest("/api/v1/jobs")).rejects.toBe(abortErr);
  });
});

describe("toQuery & errorText", () => {
  it("serializes scalars and arrays while skipping empty values", () => {
    expect(toQuery({ keyword: "java", level: "", page: 0, exclude: ["a", "", null, "b"] }))
      .toBe("?keyword=java&page=0&exclude=a&exclude=b");
    expect(toQuery({ empty: null })).toBe("");
  });

  it("formats plain errors and null safely", () => {
    expect(errorText(null)).toBe("");
    expect(errorText(new Error("boom"))).toBe("boom");
  });
});
