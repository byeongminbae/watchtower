import { render, screen } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { TowerListItem } from "./tower-list-item";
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
it("AI 요약이 여러 줄이면 목록에는 첫 줄만 보여주고 나머지는 말줄임으로 표시할 것이다", () => {
  // when
  render(
    <TowerListItem
      tower={{ ...tower, latestAiSummary: "가격이 내려갔어요\n신상품이 등록됐어요" }}
      selected={false}
      onClick={vi.fn()}
    />,
  );
  // then
  expect(screen.getByText(/가격이 내려갔어요 …/)).toBeVisible();
  expect(screen.queryByText(/신상품이 등록됐어요/)).not.toBeInTheDocument();
});
