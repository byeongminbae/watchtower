import { logError, logRequest, logResponse, safeParseForLog } from "@/lib/api-logger";
import { clearSession, readSessionSnapshot } from "@/lib/session";
import { ApiError } from "./errors";
import { invalidResponse } from "./types";
import type { ApiDataGuard } from "./types";

interface RequestOptions {
  readonly method?: "GET" | "POST" | "DELETE" | "PUT";
  readonly body?: unknown;
}
type ResponseDecoder<T> = (rawText: string, status: number) => T;
interface CsrfToken {
  readonly token: string;
  readonly headerName: string;
}
function isCsrfToken(value: unknown): value is CsrfToken {
  return (
    typeof value === "object" &&
    value !== null &&
    "token" in value &&
    typeof value.token === "string" &&
    value.token.length > 0 &&
    "headerName" in value &&
    value.headerName === "X-CSRF-TOKEN"
  );
}
function decodeData<T>(guard: ApiDataGuard<T>): ResponseDecoder<T> {
  return (rawText, status) => {
    let value: unknown;
    try {
      value = JSON.parse(rawText);
    } catch (error) {
      if (!(error instanceof SyntaxError)) throw error;
      throw new ApiError(rawText.length ? "서버 응답을 처리할 수 없어요." : "서버 응답이 비어 있어요.", status);
    }
    if (!guard(value)) throw invalidResponse(status);
    return value;
  };
}
const decodeCsrfToken = decodeData(isCsrfToken);
function decodeEmpty(rawText: string, status: number): void {
  if (rawText.length) throw invalidResponse(status);
}
async function rawFetch<T>(path: string, options: RequestOptions, decode: ResponseDecoder<T>): Promise<T> {
  if (!path.startsWith("/bff/")) throw new ApiError("요청 경로가 올바르지 않아요.", 0);
  const sessionAtStart = readSessionSnapshot();
  const expireSession = () => {
    if (readSessionSnapshot() === sessionAtStart) clearSession();
  };
  const { method = "GET", body } = options;
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  if (method !== "GET") {
    const csrf = await rawFetch("/bff/auth/csrf", { method: "GET" }, decodeCsrfToken);
    headers[csrf.headerName] = csrf.token;
  }
  logRequest({ method, url: path, headers, body });
  const start = performance.now();
  let response: Response;
  try {
    response = await fetch(path, {
      method,
      headers,
      credentials: "include",
      cache: "no-store",
      signal: AbortSignal.timeout(10_000),
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch (error) {
    logError({ method, url: path, durationMs: Math.round(performance.now() - start), error });
    throw new ApiError("네트워크 요청에 실패했어요.", 0);
  }
  const rawText = await response.text();
  logResponse({
    method,
    url: path,
    status: response.status,
    statusText: response.statusText,
    durationMs: Math.round(performance.now() - start),
    headers: response.headers,
    body: safeParseForLog(rawText),
  });
  if (!response.ok) {
    if (response.status === 401) expireSession();
    const problem = safeParseForLog(rawText);
    const problemDetail =
      typeof problem === "object" && problem !== null && "detail" in problem && typeof problem.detail === "string"
        ? problem.detail
        : null;
    throw new ApiError(problemDetail ?? `요청에 실패했어요. (${String(response.status)})`, response.status);
  }
  return decode(rawText, response.status);
}
export const apiClient = {
  get: <T>(path: string, guard: ApiDataGuard<T>) => rawFetch(path, { method: "GET" }, decodeData(guard)),
  post: <T>(path: string, body: unknown, guard: ApiDataGuard<T>) =>
    rawFetch(path, { method: "POST", body }, decodeData(guard)),
  put: <T>(path: string, body: unknown, guard: ApiDataGuard<T>) =>
    rawFetch(path, { method: "PUT", body }, decodeData(guard)),
  postEmpty: (path: string, body?: unknown) => rawFetch(path, { method: "POST", body }, decodeEmpty),
  deleteEmpty: (path: string, body?: unknown) => rawFetch(path, { method: "DELETE", body }, decodeEmpty),
};
