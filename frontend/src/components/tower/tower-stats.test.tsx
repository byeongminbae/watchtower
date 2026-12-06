import { act, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { TowerStats } from "./tower-stats";
import type { Tower } from "@/types/tower";
const tower: Tower = {
  id: 9,
  name: "굿글!",
  url: "https://google.com",
  faviconUrl: null,
  status: "READY",
  fetchInterval: "PT5M",
  includeInStat: true,
  detectTextChange: true,
  detectImageChange: false,
  ignoreDateTime: false,
  detectionAreaSelector: null,
  lastFetchedAt: "2026-11-03T21:00:00Z",
  lastCrawlerResultCode: null,
  lastNotifiedAt: null,
  latestAiSummary: null,
};
beforeEach(() => {
  vi.useFakeTimers();
  vi.setSystemTime(new Date("2026-11-03T21:01:00Z"));
});
afterEach(() => {
  vi.useRealTimers();
});
it("시간이 지나면 새로고침 없이 확인 주기에 다음 확인까지 남은 시간을 줄여 보여줄 것이다", async () => {
  // given
  render(<TowerStats tower={tower} conditionCount={0} />);
  const before = screen.getByText("5분마다").getAttribute("title");
  // when
  await act(async () => {
    await vi.advanceTimersByTimeAsync(60_000);
  });
  // then
  expect(before).toBe("다음 확인까지 약 4분");
  expect(screen.getByText("5분마다")).toHaveAttribute("title", "다음 확인까지 약 3분");
});
it("백그라운드 탭에서 타이머가 멈췄어도 탭이 다시 보이면 바로 현재 시각으로 최근 확인을 표시할 것이다", () => {
  // given
  render(<TowerStats tower={tower} conditionCount={0} />);
  vi.setSystemTime(new Date("2026-11-03T21:05:03Z"));
  // when
  act(() => {
    document.dispatchEvent(new Event("visibilitychange"));
  });
  // then
  expect(screen.getByText("5분 전")).toBeVisible();
});
it("등록한 키워드 개수를 감지 조건에 보여줄 것이다", () => {
  // when
  render(<TowerStats tower={tower} conditionCount={2} />);
  // then
  expect(screen.getByText("키워드 2개")).toBeVisible();
});
