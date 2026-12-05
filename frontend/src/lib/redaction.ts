export const REDACTED = "[REDACTED]";
const SENSITIVE_KEYS = new Set([
  "authorization",
  "cookie",
  "setcookie",
  "accesstoken",
  "refreshtoken",
  "xcsrftoken",
  "token",
  "webhookurl",
]);
const SENSITIVE_QUERY_KEYS = new Set([...SENSITIVE_KEYS, "code", "state"]);

function normalizeKey(key: string): string {
  return key.toLowerCase().replaceAll("-", "").replaceAll("_", "");
}

export function isSensitiveKey(key: string): boolean {
  return SENSITIVE_KEYS.has(normalizeKey(key));
}

export function isSensitiveQueryKey(key: string): boolean {
  return SENSITIVE_QUERY_KEYS.has(normalizeKey(key));
}

function redactFragment(hash: string): string {
  if (!hash.startsWith("#") || !hash.includes("=")) return hash;

  const params = new URLSearchParams(hash.slice(1));
  let redacted = false;
  for (const key of Array.from(params.keys())) {
    if (isSensitiveQueryKey(key)) {
      params.set(key, REDACTED);
      redacted = true;
    }
  }
  return redacted ? `#${params.toString()}` : hash;
}

function redactMalformedUrl(url: string): string {
  return url.replace(/([?&#])([^=&#]+)=([^&#]*)/giu, (match: string, prefix: string, key: string) =>
    isSensitiveQueryKey(key) ? `${prefix}${key}=${REDACTED}` : match,
  );
}

export function redactUrl(url: string): string {
  const baseUrl = "https://watchtower.invalid";
  try {
    const parsed = new URL(url, baseUrl);
    for (const key of Array.from(parsed.searchParams.keys())) {
      if (isSensitiveQueryKey(key)) {
        parsed.searchParams.set(key, REDACTED);
      }
    }
    parsed.hash = redactFragment(parsed.hash);
    if (parsed.origin === baseUrl) {
      return `${parsed.pathname}${parsed.search}${parsed.hash}`;
    }
    return parsed.toString();
  } catch (error) {
    if (error instanceof TypeError) {
      return redactMalformedUrl(url);
    }
    throw error;
  }
}

function redactStringValue(value: string): string {
  return value.startsWith("/") || /^https?:\/\//iu.test(value) ? redactUrl(value) : value;
}

export function redactValue(value: unknown): unknown {
  if (typeof value === "string") return redactStringValue(value);
  if (Array.isArray(value)) return value.map((item) => redactValue(item));
  if (value instanceof Error) {
    return { name: value.name, message: redactStringValue(value.message) };
  }
  if (typeof value !== "object" || value === null) return value;

  const redacted: Record<string, unknown> = {};
  for (const [key, nestedValue] of Object.entries(value)) {
    redacted[key] = isSensitiveKey(key) ? REDACTED : redactValue(nestedValue);
  }
  return redacted;
}

export function redactHeaders(headers: HeadersInit): Record<string, string> {
  const redacted: Record<string, string> = {};
  if (headers instanceof Headers) {
    headers.forEach((value, key) => {
      redacted[key] = isSensitiveKey(key) ? REDACTED : value;
    });
    return redacted;
  }

  const entries = Array.isArray(headers) ? headers : Object.entries(headers);
  for (const [key, value] of entries) {
    redacted[key] = isSensitiveKey(key) ? REDACTED : value;
  }
  return redacted;
}
