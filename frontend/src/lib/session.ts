import type { MemberRole } from "@/types/member";

export interface SessionPrincipal {
  readonly memberId: number;
  readonly role: MemberRole;
}

let principal: SessionPrincipal | null | undefined;
const listeners = new Set<() => void>();

export function isSessionPrincipal(value: unknown): value is SessionPrincipal {
  return (
    typeof value === "object" &&
    value !== null &&
    "memberId" in value &&
    typeof value.memberId === "number" &&
    Number.isSafeInteger(value.memberId) &&
    value.memberId > 0 &&
    "role" in value &&
    (value.role === "NORMAL" || value.role === "ADMIN")
  );
}

export function commitSession(session: SessionPrincipal): void {
  principal = session;
  listeners.forEach((listener) => {
    listener();
  });
}

export function readSession(): SessionPrincipal | null {
  return principal ?? null;
}

export function readSessionSnapshot(): SessionPrincipal | null | undefined {
  return principal;
}

export function subscribeToSessionChanges(listener: () => void): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

export function clearSession(): void {
  principal = null;
  listeners.forEach((listener) => {
    listener();
  });
}
