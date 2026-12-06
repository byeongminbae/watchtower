import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { apiClient } from "./client";
import { clearSession, commitSession, readSession } from "@/lib/session";

const csrf = { token: "csrf-fixture", headerName: "X-CSRF-TOKEN" };
const isText = (data: unknown): data is string => typeof data === "string";
const problem = (status: number, detail: string) =>
  Response.json(
    { type: "about:blank", status, detail },
    { status, headers: { "content-type": "application/problem+json" } },
  );
beforeEach(clearSession);
afterEach(() => vi.restoreAllMocks());

describe("API 응답 경계", () => {
  it("성공 응답 본문을 검증한 뒤 그대로 반환할 것이다", async () => {
    // given
    vi.spyOn(globalThis, "fetch").mockResolvedValue(Response.json("완료"));
    // when
    const result = await apiClient.get("/bff/test", isText);
    // then
    expect(result).toBe("완료");
  });
  it.each([{ data: "이전 계약" }, null, 7])(
    "형식이 다른 응답 %j를 성공 데이터로 반환하지 않을 것이다",
    async (value) => {
      // given
      vi.spyOn(globalThis, "fetch").mockResolvedValue(Response.json(value));
      // when
      const request = apiClient.get("/bff/test", isText);
      // then
      await expect(request).rejects.toMatchObject({ message: "서버 응답 형식이 올바르지 않아요." });
    },
  );
  it.each([400, 404, 409])("HTTP %s 오류는 ProblemDetail 의 detail 을 메시지로 보존할 것이다", async (status) => {
    // given
    vi.spyOn(globalThis, "fetch").mockResolvedValue(problem(status, "타워 없음"));
    // when
    const request = apiClient.get("/bff/test", isText);
    // then
    await expect(request).rejects.toMatchObject({ status, message: "타워 없음" });
  });
  it("detail 이 없는 HTTP 오류는 상태 코드를 담은 기본 메시지를 사용할 것이다", async () => {
    // given
    vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("Bad Gateway", { status: 502 }));
    // when
    const request = apiClient.get("/bff/test", isText);
    // then
    await expect(request).rejects.toMatchObject({ status: 502, message: "요청에 실패했어요. (502)" });
  });
  it.each([
    ["", "서버 응답이 비어 있어요."],
    ["{broken", "서버 응답을 처리할 수 없어요."],
  ])("JSON 본문 %s가 유효하지 않으면 %s 오류가 발생할 것이다", async (body, message) => {
    // given
    vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response(body));
    // when
    const request = apiClient.get("/bff/test", isText);
    // then
    await expect(request).rejects.toMatchObject({ message });
  });
  it("본문이 없어야 하는 요청에 본문이 오면 성공으로 처리하지 않을 것이다", async () => {
    // given
    vi.spyOn(globalThis, "fetch")
      .mockResolvedValueOnce(Response.json(csrf))
      .mockResolvedValueOnce(Response.json({ id: 1 }));
    // when
    const request = apiClient.postEmpty("/bff/towers", {});
    // then
    await expect(request).rejects.toMatchObject({ message: "서버 응답 형식이 올바르지 않아요." });
  });
  it("네트워크가 실패하면 재요청 없이 네트워크 오류를 반환할 것이다", async () => {
    // given
    const fetch = vi.spyOn(globalThis, "fetch").mockRejectedValue(new TypeError("연결 실패"));
    // when
    const request = apiClient.get("/bff/test", isText);
    // then
    await expect(request).rejects.toMatchObject({ message: "네트워크 요청에 실패했어요." });
    expect(fetch).toHaveBeenCalledOnce();
  });
  it("HTTP 401은 로그인 상태를 제거할 것이다", async () => {
    // given
    commitSession({ memberId: 7, role: "NORMAL" });
    vi.spyOn(globalThis, "fetch").mockResolvedValue(problem(401, "로그인이 필요해요."));
    // when
    const request = apiClient.get("/bff/test", isText);
    // then
    await expect(request).rejects.toMatchObject({ status: 401, message: "로그인이 필요해요." });
    expect(readSession()).toBeNull();
  });
  it.each(["/api/v1/towers", "https://backend.example/api/v1/towers", "//attacker.example/bff/test"])(
    "허용하지 않는 경로 %s는 전송 전에 거부할 것이다",
    async (path) => {
      // given
      const fetch = vi.spyOn(globalThis, "fetch");
      // when
      const request = apiClient.get(path, isText);
      // then
      await expect(request).rejects.toMatchObject({ message: "요청 경로가 올바르지 않아요." });
      expect(fetch).not.toHaveBeenCalled();
    },
  );
});

it("변경 요청 전에 CSRF를 조회하고 세션 쿠키와 함께 필수 헤더를 전송할 것이다", async () => {
  // given
  const fetch = vi
    .spyOn(globalThis, "fetch")
    .mockResolvedValueOnce(Response.json(csrf))
    .mockResolvedValueOnce(new Response(null));
  // when
  await apiClient.postEmpty("/bff/towers", { name: "타워", fetchInterval: "PT5M" });
  // then
  expect(fetch).toHaveBeenNthCalledWith(
    1,
    "/bff/auth/csrf",
    expect.objectContaining({ method: "GET", credentials: "include" }),
  );
  expect(fetch).toHaveBeenNthCalledWith(
    2,
    "/bff/towers",
    expect.objectContaining({
      method: "POST",
      credentials: "include",
      headers: { "Content-Type": "application/json", "X-CSRF-TOKEN": "csrf-fixture" },
      body: JSON.stringify({ name: "타워", fetchInterval: "PT5M" }),
    }),
  );
});
it("CSRF 조회에 실패하면 변경 요청을 보내지 않을 것이다", async () => {
  // given
  const fetch = vi.spyOn(globalThis, "fetch").mockResolvedValue(problem(401, "만료"));
  // when
  const request = apiClient.deleteEmpty("/bff/towers/1");
  // then
  await expect(request).rejects.toMatchObject({ status: 401, message: "만료" });
  expect(fetch).toHaveBeenCalledOnce();
});
it("CSRF가 로그인 후 교체되면 다음 변경 요청에서 새 토큰을 사용할 것이다", async () => {
  // given
  const fetch = vi
    .spyOn(globalThis, "fetch")
    .mockResolvedValueOnce(Response.json(csrf))
    .mockResolvedValueOnce(new Response(null))
    .mockResolvedValueOnce(Response.json({ ...csrf, token: "rotated" }))
    .mockResolvedValueOnce(new Response(null));
  // when
  await apiClient.postEmpty("/bff/towers", {});
  await apiClient.deleteEmpty("/bff/auth/logout");
  // then
  expect(fetch).toHaveBeenNthCalledWith(
    4,
    "/bff/auth/logout",
    expect.objectContaining({ headers: { "Content-Type": "application/json", "X-CSRF-TOKEN": "rotated" } }),
  );
});
