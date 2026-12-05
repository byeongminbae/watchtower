import { act, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { HotUrlSection } from "./hot-url-section";
const api = vi.hoisted(() => ({ getTrendingTowers: vi.fn() }));
vi.mock("@/lib/api", () => ({ towerApi: api }));
const hotUrls = ["first", "second"].map((name) => ({
  domain: `${name}.com`,
  url: `https://${name}.com`,
  detectionCount: 3,
}));
beforeEach(() => {
  vi.useFakeTimers();
  vi.stubGlobal("matchMedia", () => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() }));
  api.getTrendingTowers.mockResolvedValue(hotUrls);
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});
async function advance(millis: number) {
  await act(async () => {
    await vi.advanceTimersByTimeAsync(millis);
  });
}
it("운영체제에서 동작 줄이기를 켜도 변화가 많은 페이지를 1초마다 돌아가며 보여줄 것이다", async () => {
  // given
  render(<HotUrlSection />);
  await advance(0);
  expect(screen.getByText("https://first.com")).toBeInTheDocument();
  // when
  await advance(1_000);
  // then
  expect(screen.getByText("https://second.com")).toBeInTheDocument();
  // when
  await advance(1_000);
  // then
  expect(screen.getByText("https://first.com")).toBeInTheDocument();
});
