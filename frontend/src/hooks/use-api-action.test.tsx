import { act, renderHook } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ApiError } from "@/lib/api/errors";
import { useApiAction } from "./use-api-action";

describe("useApiAction", () => {
  it("요청이 실패하면 서버가 알려준 이유를 담고 다시 요청할 수 있을 것이다", async () => {
    // given
    const { result } = renderHook(() => useApiAction());

    // when
    await act(() => result.current.run(() => Promise.reject(new ApiError("타워를 찾을 수 없어요.", 404))));

    // then
    expect(result.current.error).toBe("타워를 찾을 수 없어요.");
    expect(result.current.busy).toBe(false);
  });

  it("서버 응답이 아닌 오류가 나면 내부 오류 내용 대신 안내 문구를 담을 것이다", async () => {
    // given
    const { result } = renderHook(() => useApiAction());

    // when
    await act(() => result.current.run(() => Promise.reject(new TypeError("Failed to fetch"))));

    // then
    expect(result.current.error).toBe("요청을 처리할 수 없어요. 다시 시도해 주세요.");
  });

  it("실패한 뒤 다시 요청하면 이전 오류를 지울 것이다", async () => {
    // given
    const { result } = renderHook(() => useApiAction());
    await act(() => result.current.run(() => Promise.reject(new ApiError("저장 실패", 500))));

    // when
    await act(() => result.current.run(() => Promise.resolve()));

    // then
    expect(result.current.error).toBeNull();
  });

  it("요청이 진행 중이면 다른 요청을 실행하지 않을 것이다", async () => {
    // given
    const { result } = renderHook(() => useApiAction());
    let finishFirstAction: (() => void) | undefined;
    const secondAction = vi.fn<() => Promise<void>>();
    let firstRun: Promise<void> | undefined;
    act(() => {
      firstRun = result.current.run(
        () =>
          new Promise((resolve) => {
            finishFirstAction = resolve;
          }),
      );
    });

    // when
    await act(() => result.current.run(secondAction));

    // then
    expect(result.current.busy).toBe(true);
    expect(secondAction).not.toHaveBeenCalled();
    await act(async () => {
      finishFirstAction?.();
      await firstRun;
    });
    expect(result.current.busy).toBe(false);
  });
});
