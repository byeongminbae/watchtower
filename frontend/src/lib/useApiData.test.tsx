import { act, renderHook, waitFor } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { ApiError } from "@/lib/api/errors";
import { useApiData } from "@/lib/useApiData";

describe("useApiData failure state", () => {
  it("Given a failing API, when fetched, then surfaces the API error message", async () => {
    // Given
    const fetcher = () => Promise.reject(new ApiError("타워를 찾을 수 없어요.", 404));

    // When
    const { result } = renderHook(() => useApiData(fetcher));

    // Then
    await waitFor(() => {
      expect(result.current.loading).toBe(false);
    });
    expect(result.current.data).toBeNull();
    expect(result.current.error).toBe("타워를 찾을 수 없어요.");
  });

  it("Given stale fake UI data and a failing refetch, when refetched, then clears stale data", async () => {
    // Given
    let available = true;
    const fetcher = () =>
      available
        ? Promise.resolve(["fixture"])
        : Promise.reject(new ApiError("타워를 찾을 수 없어요.", 404));
    const { result } = renderHook(() => useApiData(fetcher));
    await waitFor(() => {
      expect(result.current.data).toEqual(["fixture"]);
    });

    // When
    available = false;
    act(() => result.current.refetch());

    // Then
    await waitFor(() => {
      expect(result.current.loading).toBe(false);
    });
    expect(result.current.data).toBeNull();
    expect(result.current.error).toBe("타워를 찾을 수 없어요.");
  });

  it("Given an untrusted backend message, when fetching fails, then returns it as a text value for React to escape", async () => {
    // Given
    const externalMessage = "<script>fixture backend message</script>";
    const fetcher = () =>
      Promise.reject(
        new ApiError(externalMessage, 500),
      );

    // When
    const { result } = renderHook(() => useApiData(fetcher));

    // Then
    await waitFor(() => {
      expect(result.current.loading).toBe(false);
    });
    expect(result.current.error).toBe(externalMessage);
  });
});
