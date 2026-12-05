const STORAGE_KEY = "watchtower_oauth_transaction";
const TRANSACTION_TTL_MS = 10 * 60 * 1_000;
const FALLBACK_RETURN_PATH = "/towers";
const CONTROL_CHARACTER = /[\u0000-\u001f\u007f]/u;

interface StoredOAuthTransaction {
  readonly returnPath: string;
  readonly createdAt: number;
}

function isSafeLocalPath(path: string): boolean {
  return path.startsWith("/") && !path.startsWith("//") && !path.includes("\\") && !CONTROL_CHARACTER.test(path);
}

export function sanitizeReturnPath(path: string): string {
  if (!isSafeLocalPath(path)) return FALLBACK_RETURN_PATH;

  let previous: string | undefined;
  let decoded = path;
  while (decoded !== previous) {
    previous = decoded;
    try {
      decoded = decodeURIComponent(previous);
    } catch (error) {
      if (error instanceof URIError) return FALLBACK_RETURN_PATH;
      throw error;
    }

    if (!isSafeLocalPath(decoded)) return FALLBACK_RETURN_PATH;
  }
  return path;
}

export function createOAuthTransaction(returnPath: string): void {
  const transaction: StoredOAuthTransaction = {
    returnPath: sanitizeReturnPath(returnPath),
    createdAt: Date.now(),
  };
  sessionStorage.setItem(STORAGE_KEY, JSON.stringify(transaction));
}

export function consumeOAuthTransaction(): string | null {
  const raw = sessionStorage.getItem(STORAGE_KEY);
  sessionStorage.removeItem(STORAGE_KEY);
  if (raw === null) return null;

  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch (error) {
    if (error instanceof SyntaxError) return null;
    throw error;
  }

  if (
    typeof parsed !== "object" ||
    parsed === null ||
    !("returnPath" in parsed) ||
    typeof parsed.returnPath !== "string" ||
    !("createdAt" in parsed) ||
    typeof parsed.createdAt !== "number"
  ) {
    return null;
  }

  const ageMs = Date.now() - parsed.createdAt;
  if (!Number.isFinite(ageMs) || ageMs < 0 || ageMs > TRANSACTION_TTL_MS) {
    return null;
  }

  return sanitizeReturnPath(parsed.returnPath);
}

export function clearOAuthTransaction(): void {
  sessionStorage.removeItem(STORAGE_KEY);
}
