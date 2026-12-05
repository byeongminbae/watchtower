import { act, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { TowerDetailPanel } from "./tower-detail-panel";
import type { Tower } from "@/types/tower";
const api = vi.hoisted(() => ({ getTower: vi.fn(), getTowerConditions: vi.fn(), listTowerSnapshots: vi.fn() }));
vi.mock("@/lib/api", () => ({ towerApi: api }));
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
  lastFetchedAt: "2026-11-03T20:55:38",
  lastCrawlerResultCode: null,
  lastNotifiedAt: null,
  latestAiSummary: null,
};
beforeEach(() => {
  vi.useFakeTimers();
  api.getTower.mockReset();
  api.getTowerConditions.mockResolvedValue([]);
  api.listTowerSnapshots.mockResolvedValue([]);
  Object.defineProperty(document, "visibilityState", { configurable: true, value: "visible" });
});
afterEach(() => {
  vi.useRealTimers();
});
async function advance(millis: number) {
  await act(async () => {
    await vi.advanceTimersByTimeAsync(millis);
  });
}
it("크롤링 대기 중인 타워를 서버가 크롤링하기 시작하면 새로고침 없이 화면을 다시 불러올 것이다", async () => {
  // given
  const onChanged = vi.fn();
  api.getTower.mockResolvedValue({ ...tower, status: "RUNNING" });
  render(<TowerDetailPanel tower={tower} onChanged={onChanged} />);
  // when
  await advance(30_000);
  // then
  expect(api.getTower).toHaveBeenCalledWith(9);
  expect(onChanged).toHaveBeenCalledTimes(1);
});
it("크롤링 중인 타워의 확인 시각이 바뀌면 화면을 다시 불러올 것이다", async () => {
  // given
  const onChanged = vi.fn();
  api.getTower.mockResolvedValue({ ...tower, status: "READY", lastFetchedAt: "2026-11-03T21:01:02" });
  render(<TowerDetailPanel tower={{ ...tower, status: "RUNNING" }} onChanged={onChanged} />);
  // when
  await advance(5_000);
  // then
  expect(onChanged).toHaveBeenCalledTimes(1);
});
it("서버의 상태와 확인 시각이 화면과 같으면 화면을 다시 불러오지 않을 것이다", async () => {
  // given
  const onChanged = vi.fn();
  api.getTower.mockResolvedValue(tower);
  render(<TowerDetailPanel tower={tower} onChanged={onChanged} />);
  // when
  await advance(30_000);
  // then
  expect(api.getTower).toHaveBeenCalledTimes(1);
  expect(onChanged).not.toHaveBeenCalled();
});
it("탭이 보이지 않는 동안에는 서버에 다시 확인하지 않을 것이다", async () => {
  // given
  Object.defineProperty(document, "visibilityState", { configurable: true, value: "hidden" });
  render(<TowerDetailPanel tower={tower} onChanged={vi.fn()} />);
  // when
  await advance(60_000);
  // then
  expect(api.getTower).not.toHaveBeenCalled();
});
it("일시정지한 타워는 서버에 다시 확인하지 않을 것이다", async () => {
  // given
  render(<TowerDetailPanel tower={{ ...tower, status: "PAUSED" }} onChanged={vi.fn()} />);
  // when
  await advance(60_000);
  // then
  expect(api.getTower).not.toHaveBeenCalled();
});
it("감시 영역 선택자 때문에 크롤링에 실패한 타워는 선택자를 고치라고 안내할 것이다", async () => {
  // given
  const failedTower: Tower = { ...tower, status: "ERROR", lastCrawlerResultCode: "INVALID_SELECTOR" };
  // when
  render(<TowerDetailPanel tower={failedTower} onChanged={vi.fn()} />);
  await advance(0);
  // then
  expect(
    screen.getByText("감시할 영역의 CSS 선택자 형식이 올바르지 않아요. 타워 수정에서 선택자를 고쳐 주세요."),
  ).toBeInTheDocument();
});
