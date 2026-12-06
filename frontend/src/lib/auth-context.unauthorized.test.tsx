import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { apiClient } from "@/lib/api/client";
import { clearSession, commitSession, readSession } from "./session";

const isText = (data: unknown): data is string => typeof data === "string";
const problem = (status: number, detail: string) => Response.json({ status, detail }, { status });
beforeEach(() => {
  clearSession();
  commitSession({ memberId: 7, role: "ADMIN" });
});
afterEach(() => {
  vi.restoreAllMocks();
  clearSession();
});
it("인증할 수 없다는 HTTP 401 응답은 로그인 상태를 종료할 것이다", async () => {
  // given
  vi.spyOn(globalThis, "fetch").mockResolvedValue(problem(401, "정지된 계정입니다."));
  // when
  const request = apiClient.get("/bff/test", isText);
  // then
  await expect(request).rejects.toMatchObject({ status: 401 });
  expect(readSession()).toBeNull();
});
it("권한 부족 오류가 발생해도 정상 로그인한 회원의 세션은 유지할 것이다", async () => {
  // given
  vi.spyOn(globalThis, "fetch").mockResolvedValue(problem(403, "권한 부족"));
  // when
  const request = apiClient.get("/bff/test", isText);
  // then
  await expect(request).rejects.toMatchObject({ status: 403 });
  expect(readSession()?.memberId).toBe(7);
});
it("새 로그인이 완료된 뒤 이전 요청이 인증 오류로 끝나도 새 세션은 유지할 것이다", async () => {
  // given
  let resolve: (value: Response) => void = () => undefined;
  vi.spyOn(globalThis, "fetch").mockReturnValue(
    new Promise((done) => {
      resolve = done;
    }),
  );
  const request = apiClient.get("/bff/test", isText);
  // when
  commitSession({ memberId: 8, role: "NORMAL" });
  resolve(problem(401, "이전 인증 만료"));
  // then
  await expect(request).rejects.toMatchObject({ status: 401 });
  expect(readSession()?.memberId).toBe(8);
});
