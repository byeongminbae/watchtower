import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { readBackendSession, requireServerSession } from "./session";

const mocks = vi.hoisted(() => ({
  redirect: vi.fn((path: string): never => {
    throw new Error(`redirect:${path}`);
  }),
}));
vi.mock("next/headers", () => ({ headers: () => Promise.resolve(new Headers({ cookie: "SESSION=fixture" })) }));
vi.mock("next/navigation", () => ({ redirect: mocks.redirect }));
beforeEach(() => vi.stubEnv("INTERNAL_API_BASE_URL", "http://backend:8080"));
afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllEnvs();
  mocks.redirect.mockClear();
});
it("관리자 페이지의 서버 검사는 일반 회원을 관리자 화면에 진입시키지 않을 것이다", async () => {
  // given
  vi.spyOn(globalThis, "fetch").mockResolvedValue(Response.json({ memberId: 7, role: "NORMAL" }));
  // when
  const pending = requireServerSession(true);
  // then
  await expect(pending).rejects.toThrow("redirect:/towers");
});
it("위조된 쿠키라도 서버가 인증을 거부하면 로그인 화면으로 이동할 것이다", async () => {
  // given
  vi.spyOn(globalThis, "fetch").mockResolvedValue(Response.json({ status: 401, detail: "인증 필요" }, { status: 401 }));
  // when
  const pending = requireServerSession(true);
  // then
  await expect(pending).rejects.toThrow("redirect:/login?next=%2Ftowers");
});
it("서버가 관리자라고 확인한 경우에만 관리자 페이지 접근을 허용할 것이다", async () => {
  // given
  const fetch = vi.spyOn(globalThis, "fetch").mockResolvedValue(Response.json({ memberId: 7, role: "ADMIN" }));
  // when
  const session = await requireServerSession(true);
  // then
  expect(session).toEqual({ memberId: 7, role: "ADMIN" });
  const sent = fetch.mock.calls[0]?.[0];
  expect(sent instanceof Request ? sent.headers.get("cookie") : null).toBe("SESSION=fixture");
});
it("세션 서버가 응답하지 않으면 비로그인으로 잘못 분류하지 않을 것이다", async () => {
  // given
  vi.spyOn(globalThis, "fetch").mockRejectedValue(new TypeError("연결 실패"));
  // when
  const result = await readBackendSession("SESSION=fixture");
  // then
  expect(result).toEqual({ kind: "unavailable" });
  expect(mocks.redirect).not.toHaveBeenCalled();
});
