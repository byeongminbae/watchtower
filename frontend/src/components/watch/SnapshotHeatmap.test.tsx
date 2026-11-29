import { render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import SnapshotHeatmap from "./SnapshotHeatmap";
import type { WatchSnapshot } from "@/types/tower";
vi.mock("@/hooks/use-mobile", () => ({ useIsMobile: () => false }));
const now = new Date(2026, 10, 28, 12);
function snapshotDetectedDaysAgo(id: number, days: number): WatchSnapshot {
  return { id, detectedAt: new Date(now.getFullYear(), now.getMonth(), now.getDate() - days, 12).toISOString(), hasHighlightedScreenshot: false, aiDiffSummary: `변화 요약 ${id}`, notifiedAt: null };
}
beforeEach(() => { vi.useFakeTimers(); vi.setSystemTime(now); });
afterEach(() => { vi.useRealTimers(); });
it("7일보다 오래된 변화 기록이 남아 있어도 히트맵은 오늘부터 7일 전까지만 보여줄 것이다", () => {
  // given
  const snapshots = [snapshotDetectedDaysAgo(1, 1), snapshotDetectedDaysAgo(2, 30)];
  // when
  render(<SnapshotHeatmap watchId={9} snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // then
  expect(screen.getByText("오늘")).toBeVisible();
  expect(screen.getByText("11/21 (토)")).toBeVisible();
  expect(screen.queryByText("11/20 (금)")).toBeNull();
  expect(screen.queryByText("10/29 (목)")).toBeNull();
  expect(screen.getAllByRole("button", { name: /변화 \d+건$/ })).toHaveLength(1);
  expect(screen.queryByText("변화 요약 2")).toBeNull();
});
it("변화 기록이 모두 7일보다 오래됐으면 최근 7일간 감지한 변화가 없다고 보여줄 것이다", () => {
  // given
  const snapshots = [snapshotDetectedDaysAgo(1, 30)];
  // when
  render(<SnapshotHeatmap watchId={9} snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // then
  expect(screen.getByText("최근 7일간 감지한 변화가 없어요")).toBeVisible();
  expect(screen.queryByText("변화 요약 1")).toBeNull();
});
