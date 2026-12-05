// 브라우저 개발자 콘솔에 API 요청/응답의 민감정보를 마스킹해 그룹핑해서 출력한다.
// 프로덕션에서도 일단 켜둔다 (백엔드가 아직 개발 서버 단계이고, 스펙 검증에 유용하기 때문).
// 필요 시 NEXT_PUBLIC_API_LOG=false 로 끌 수 있게 해둔다.

import { REDACTED, redactHeaders, redactUrl, redactValue } from "./redaction";

const LOG_ENABLED = process.env.NEXT_PUBLIC_API_LOG !== "false";
interface RequestLogInput {
  method: string;
  url: string;
  headers?: HeadersInit;
  body?: unknown;
}

interface ResponseLogInput {
  method: string;
  url: string;
  status: number;
  statusText: string;
  durationMs: number;
  headers?: Headers;
  body?: unknown;
}

interface ErrorLogInput {
  method: string;
  url: string;
  durationMs: number;
  error: unknown;
}

function safeParseForLog(text: string): unknown {
  if (!text) return undefined;
  try {
    return JSON.parse(text);
  } catch {
    return text;
  }
}

function isOAuthCallbackUrl(url: string): boolean {
  return /\/auth\/discord\/callback(?:[/?#]|$)/u.test(url);
}

export function logRequest({ method, url, headers, body }: RequestLogInput): void {
  if (!LOG_ENABLED || typeof window === "undefined") return;
  const safeUrl = redactUrl(url);

  console.groupCollapsed(
    `%c▶ API Request%c ${method} ${safeUrl}`,
    "color:#3B82C4;font-weight:700;",
    "color:inherit;font-weight:400;",
  );
  console.log("Request URL:", safeUrl);
  console.log("Method:", method);
  if (headers) console.log("Headers:", redactHeaders(headers));
  if (body !== undefined) console.log("Body:", redactValue(body));
  console.groupEnd();
}

export function logResponse({ method, url, status, statusText, durationMs, headers, body }: ResponseLogInput): void {
  if (!LOG_ENABLED || typeof window === "undefined") return;
  const safeUrl = redactUrl(url);

  const ok = status >= 200 && status < 300;
  const color = ok ? "#4ADE80" : "#F87171";

  console.groupCollapsed(
    `%c◀ API Response%c ${method} ${safeUrl} — ${String(status)} ${statusText} (${String(durationMs)}ms)`,
    `color:${color};font-weight:700;`,
    "color:inherit;font-weight:400;",
  );
  console.log("Status:", status, statusText);
  console.log("Duration:", `${String(durationMs)}ms`);
  if (headers) {
    console.log("Headers:", redactHeaders(headers));
  }
  console.log("Body:", isOAuthCallbackUrl(url) ? REDACTED : redactValue(body));
  console.groupEnd();
}

export function logError({ method, url, durationMs, error }: ErrorLogInput): void {
  if (!LOG_ENABLED || typeof window === "undefined") return;
  const safeUrl = redactUrl(url);

  console.groupCollapsed(
    `%c✖ API Error%c ${method} ${safeUrl} (${String(durationMs)}ms)`,
    "color:#F87171;font-weight:700;",
    "color:inherit;font-weight:400;",
  );
  console.error("Error:", redactValue(error));
  console.groupEnd();
}

export { safeParseForLog };
