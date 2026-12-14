"use client";

import React from "react";
import { ApiError } from "@/lib/api/errors";

export interface UseApiActionResult {
  readonly busy: boolean;
  readonly error: string | null;
  readonly clearError: () => void;
  readonly run: (action: () => Promise<void>) => Promise<void>;
}

export function useApiAction(): UseApiActionResult {
  const [busy, setBusy] = React.useState(false);
  const [error, setError] = React.useState<string | null>(null);

  const clearError = () => {
    setError(null);
  };
  const run = async (action: () => Promise<void>) => {
    if (busy) return;
    setBusy(true);
    setError(null);
    try {
      await action();
    } catch (reason) {
      setError(reason instanceof ApiError ? reason.message : "요청을 처리할 수 없어요. 다시 시도해 주세요.");
    } finally {
      setBusy(false);
    }
  };

  return { busy, error, clearError, run };
}
