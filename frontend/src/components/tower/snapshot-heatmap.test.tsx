import { fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { SnapshotHeatmap } from "./snapshot-heatmap";
import type { TowerSnapshot } from "@/types/tower";
vi.mock("@/hooks/use-mobile", () => ({ useIsMobile: () => false }));
const now = new Date(2026, 10, 28, 12);
function snapshotDetectedDaysAgo(
  id: number,
  days: number,
  minute = 0,
  changes: Partial<TowerSnapshot> = {},
): TowerSnapshot {
  return {
    id,
    detectedAt: new Date(now.getFullYear(), now.getMonth(), now.getDate() - days, 12, minute).toISOString(),
    hasHighlightedScreenshot: false,
    hasPreviousHighlightedScreenshot: false,
    hasChangeOutsideScreenshot: false,
    hasDifferentText: true,
    hasDifferentImage: false,
    aiDiffSummary: `변화 요약 ${String(id)}`,
    notifiedAt: null,
    ...changes,
  };
}
beforeEach(() => {
  vi.useFakeTimers();
  vi.setSystemTime(now);
});
afterEach(() => {
  vi.useRealTimers();
});
it("7일보다 오래된 변화 기록이 남아 있어도 히트맵은 오늘부터 7일 전까지만 보여줄 것이다", () => {
  // given
  const snapshots = [snapshotDetectedDaysAgo(1, 1), snapshotDetectedDaysAgo(2, 30)];
  // when
  render(<SnapshotHeatmap towerId={9} textDetection="ALL" snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // then
  expect(screen.getByText("오늘")).toBeVisible();
  expect(screen.getByText("11/21 (토)")).toBeVisible();
  expect(screen.queryByText("11/20 (금)")).not.toBeInTheDocument();
  expect(screen.queryByText("10/29 (목)")).not.toBeInTheDocument();
  expect(screen.getAllByRole("button", { name: /변화 \d+건$/ })).toHaveLength(1);
  expect(screen.queryByText("변화 요약 2")).not.toBeInTheDocument();
});
it("한 시간대에 감지한 스냅샷이 여럿이면 최신 스냅샷부터 보여줄 것이다", () => {
  // given
  const snapshots = [
    snapshotDetectedDaysAgo(1, 1, 10),
    snapshotDetectedDaysAgo(2, 1, 50),
    snapshotDetectedDaysAgo(3, 1, 30),
  ];
  // when
  render(<SnapshotHeatmap towerId={9} textDetection="ALL" snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // then
  const shownSummaries = screen.getAllByText(/^변화 요약 \d+$/).map((summary) => summary.textContent);
  expect(shownSummaries).toEqual(["변화 요약 2", "변화 요약 3", "변화 요약 1"]);
});
it("변화 기록이 모두 7일보다 오래됐으면 최근 7일간 감지한 변화가 없다고 보여줄 것이다", () => {
  // given
  const snapshots = [snapshotDetectedDaysAgo(1, 30)];
  // when
  render(<SnapshotHeatmap towerId={9} textDetection="ALL" snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // then
  expect(screen.getByText("최근 7일간 감지한 변화가 없어요")).toBeVisible();
  expect(screen.queryByText("변화 요약 1")).not.toBeInTheDocument();
});
it("이미지가 바뀐 스냅샷만 타임라인에 이미지 아이콘을 보여줄 것이다", () => {
  // given
  const snapshots = [snapshotDetectedDaysAgo(1, 1, 10, { hasDifferentImage: true }), snapshotDetectedDaysAgo(2, 1, 50)];
  // when
  render(<SnapshotHeatmap towerId={9} textDetection="ALL" snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // then
  expect(screen.getAllByRole("img", { name: "이미지가 바뀌었어요" })).toHaveLength(1);
});
it("AI 요약이 없으면 텍스트가 그대로였는지에 따라 요약이 없는 이유를 타임라인에 보여줄 것이다", () => {
  // given
  const snapshots = [
    snapshotDetectedDaysAgo(1, 1, 10, { hasDifferentText: false, aiDiffSummary: null }),
    snapshotDetectedDaysAgo(2, 1, 50, { hasDifferentText: true, aiDiffSummary: null }),
  ];
  // when
  render(<SnapshotHeatmap towerId={9} textDetection="ALL" snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // then
  expect(screen.getByText("텍스트가 바뀌지 않아 요약하지 않았어요.")).toBeVisible();
  expect(screen.getByText("AI 요약을 만들지 못했어요.")).toBeVisible();
});
it("텍스트 변화와 키워드를 감지하지 않는 타워는 텍스트가 바뀌어도 요약하지 않은 이유를 타임라인에 보여줄 것이다", () => {
  // given
  const snapshots = [
    snapshotDetectedDaysAgo(1, 1, 10, { hasDifferentText: true, hasDifferentImage: true, aiDiffSummary: null }),
  ];
  // when
  render(<SnapshotHeatmap towerId={9} textDetection="NONE" snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // then
  expect(screen.getByText("텍스트 변화와 키워드를 감지하지 않아 요약하지 않았어요.")).toBeVisible();
  expect(screen.queryByText("AI 요약을 만들지 못했어요.")).not.toBeInTheDocument();
});
it("키워드만 감지하는 타워는 AI 요약이 없으면 키워드가 포함된 변화가 없었을 수 있다고 보여줄 것이다", () => {
  // given
  const snapshots = [
    snapshotDetectedDaysAgo(1, 1, 10, { hasDifferentText: true, hasDifferentImage: true, aiDiffSummary: null }),
  ];
  // when
  render(<SnapshotHeatmap towerId={9} textDetection="KEYWORD" snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // then
  expect(screen.getByText("키워드가 포함된 변화가 없거나 AI 요약을 만들지 못했어요.")).toBeVisible();
});
it("바뀐 곳이 스크린샷보다 아래에 있는 변화를 열면 감시할 영역을 좁히라고 안내할 것이다", () => {
  // given
  const snapshots = [snapshotDetectedDaysAgo(1, 1, 0, { hasChangeOutsideScreenshot: true })];
  render(<SnapshotHeatmap towerId={9} textDetection="ALL" snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // when
  fireEvent.click(screen.getByRole("button", { name: /변화 요약 1/ }));
  // then
  expect(screen.getByText("바뀐 곳이 스크린샷 범위보다 아래에 있어요")).toBeVisible();
  expect(screen.getByText(/감시할 영역을 바뀌는 곳으로 좁히면/)).toBeVisible();
});
it("다른 이유로 스크린샷이 없는 변화를 열면 사이트를 직접 확인하라고 안내할 것이다", () => {
  // given
  const snapshots = [snapshotDetectedDaysAgo(1, 1, 0, { hasChangeOutsideScreenshot: false })];
  render(<SnapshotHeatmap towerId={9} textDetection="ALL" snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // when
  fireEvent.click(screen.getByRole("button", { name: /변화 요약 1/ }));
  // then
  expect(screen.getByText("이 변화는 스크린샷이 없어요")).toBeVisible();
  expect(screen.getByText(/사이트를 직접 열어 확인해 주세요/)).toBeVisible();
});
it("키워드가 사라지기만 한 변화를 열면 사라진 곳의 스크린샷만 보여줄 것이다", () => {
  // given
  const snapshots = [snapshotDetectedDaysAgo(1, 1, 0, { hasPreviousHighlightedScreenshot: true })];
  render(<SnapshotHeatmap towerId={9} textDetection="KEYWORD" snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // when
  fireEvent.click(screen.getByRole("button", { name: /변화 요약 1/ }));
  // then
  expect(screen.getByRole("img", { name: "사라진 곳을 표시한 스크린샷 원본" })).toHaveAttribute(
    "src",
    "/bff/towers/9/snapshots/1/previous-screenshot",
  );
  expect(screen.queryByRole("img", { name: /새로 생기거나 바뀐 곳/ })).not.toBeInTheDocument();
  expect(screen.queryByText("이 변화는 스크린샷이 없어요")).not.toBeInTheDocument();
});
it("사라진 곳과 바뀐 곳이 모두 있는 변화를 열면 사라진 곳을 먼저 보여줄 것이다", () => {
  // given
  const snapshots = [
    snapshotDetectedDaysAgo(1, 1, 0, { hasHighlightedScreenshot: true, hasPreviousHighlightedScreenshot: true }),
  ];
  render(<SnapshotHeatmap towerId={9} textDetection="KEYWORD" snapshots={snapshots} error={null} onRetry={vi.fn()} />);
  // when
  fireEvent.click(screen.getByRole("button", { name: /변화 요약 1/ }));
  // then
  const screenshotNames = screen
    .getAllByRole("img", { name: /스크린샷 원본$/ })
    .map((image) => image.getAttribute("alt"));
  expect(screenshotNames).toEqual(["사라진 곳을 표시한 스크린샷 원본", "새로 생기거나 바뀐 곳을 표시한 스크린샷 원본"]);
});
