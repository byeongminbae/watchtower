import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { consumeOAuthTransaction, createOAuthTransaction, sanitizeReturnPath } from "./oauth-transaction";

describe("OAuth transaction", () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  afterEach(() => {
    sessionStorage.clear();
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  it("Given a stored transaction, when consumed, then returns its safe path once", () => {
    // given
    createOAuthTransaction("/towers?tab=mine");

    // when
    const first = consumeOAuthTransaction();
    const replay = consumeOAuthTransaction();

    // then
    expect(first).toBe("/towers?tab=mine");
    expect(replay).toBeNull();
  });

  it("Given an unsafe return path, when the transaction is created, then stores the safe fallback", () => {
    // given
    createOAuthTransaction("https://attacker.example");

    // when
    const result = consumeOAuthTransaction();

    // then
    expect(result).toBe("/towers");
  });

  it("Given an expired transaction, when consumed, then rejects it", () => {
    // given
    vi.useFakeTimers();
    vi.setSystemTime(new Date("2026-07-29T00:00:00Z"));
    createOAuthTransaction("/mypage");
    vi.setSystemTime(new Date("2026-07-29T00:11:00Z"));

    // when
    const result = consumeOAuthTransaction();

    // then
    expect(result).toBeNull();
  });
});

describe("sanitizeReturnPath", () => {
  it("Given a local path with a query, when sanitized, then preserves it", () => {
    // when & then
    expect(sanitizeReturnPath("/towers?tab=mine&sort=recent")).toBe("/towers?tab=mine&sort=recent");
  });

  it.each([
    "https://attacker.example",
    "javascript:alert(1)",
    "//attacker.example/path",
    "\\attacker.example",
    "/safe\\redirect",
    "/%5c%5cattacker.example",
    "/%255c%255cattacker.example",
    "/%2f%2fattacker.example",
    "/towers%00",
    "/towers%250d%250aLocation%253aevil",
    "/towers%ZZ",
    "/towers\nnext",
  ])("Given unsafe return path %j, when sanitized, then falls back to towers", (unsafePath) => {
    // when & then
    expect(sanitizeReturnPath(unsafePath)).toBe("/towers");
  });
});
