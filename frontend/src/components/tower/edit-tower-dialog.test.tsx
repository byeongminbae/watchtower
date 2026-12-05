import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { beforeEach, expect, it, vi } from "vitest";
import { EditTowerDialog } from "./edit-tower-dialog";
import type { Tower, TowerCondition } from "@/types/tower";
const api = vi.hoisted(() => ({ updateTower: vi.fn() }));
vi.mock("@/lib/api", () => ({ towerApi: api }));
const tower: Tower = {
  id: 9,
  name: "채용 공고",
  url: "https://example.com",
  faviconUrl: null,
  status: "READY",
  fetchInterval: "PT5M",
  includeInStat: true,
  detectTextChange: true,
  detectImageChange: false,
  ignoreDateTime: false,
  detectionAreaSelector: null,
  lastFetchedAt: null,
  lastCrawlerResultCode: null,
  lastNotifiedAt: null,
  latestAiSummary: null,
};
const keywordTower: Tower = { ...tower, detectTextChange: false };
const condition: TowerCondition = { id: 3, type: "KEYWORD", keyword: "채용", satisfiedWhen: "APPEAR" };
const onSaved = vi.fn();
beforeEach(() => {
  vi.resetAllMocks();
  api.updateTower.mockResolvedValue(tower);
});
function renderDialog(target: Tower, conditions: readonly TowerCondition[]) {
  render(<EditTowerDialog tower={target} conditions={conditions} onClose={vi.fn()} onSaved={onSaved} />);
}
function typeKeyword(keyword: string) {
  fireEvent.change(screen.getByRole("textbox", { name: "키워드" }), { target: { value: keyword } });
}
function save() {
  fireEvent.click(screen.getByRole("button", { name: "저장" }));
}
it("키워드를 추가하고 삭제한 뒤 저장하면 남은 키워드를 타워 설정과 한 번에 보낼 것이다", async () => {
  // given
  renderDialog(keywordTower, [condition]);
  fireEvent.click(screen.getByRole("button", { name: "사라질 때" }));
  typeKeyword("모집 마감");
  fireEvent.click(screen.getByRole("button", { name: "키워드 추가" }));
  fireEvent.click(screen.getByRole("button", { name: "채용 삭제" }));
  // when
  save();
  // then
  await waitFor(() => {
    expect(onSaved).toHaveBeenCalledTimes(1);
  });
  expect(api.updateTower).toHaveBeenCalledTimes(1);
  expect(api.updateTower).toHaveBeenCalledWith(
    9,
    expect.objectContaining({
      detectTextChange: false,
      conditions: [{ type: "KEYWORD", keyword: "모집 마감", satisfiedWhen: "DISAPPEAR" }],
    }),
  );
});
it("Enter 를 누르면 저장하지 않고 키워드를 추가하지만 한글을 조합하는 중에는 추가하지 않을 것이다", () => {
  // given
  renderDialog(keywordTower, [condition]);
  typeKeyword("재입고");
  const input = screen.getByRole("textbox", { name: "키워드" });
  // when
  fireEvent.keyDown(input, { key: "Enter", isComposing: true });
  // then
  expect(screen.queryByRole("button", { name: "재입고 삭제" })).not.toBeInTheDocument();
  // when
  fireEvent.keyDown(input, { key: "Enter" });
  // then
  expect(screen.getByRole("button", { name: "재입고 삭제" })).toBeInTheDocument();
  expect(input).toHaveValue("");
  expect(api.updateTower).not.toHaveBeenCalled();
});
it("키워드만 감지하는 타워의 키워드를 모두 지우면 저장할 수 없을 것이다", () => {
  // given
  renderDialog(keywordTower, [condition]);
  // when
  fireEvent.click(screen.getByRole("button", { name: "채용 삭제" }));
  // then
  expect(screen.getByRole("button", { name: "저장" })).toBeDisabled();
});
it("키워드만 감지하던 타워를 모든 변화로 바꾸면 키워드가 삭제된다고 미리 알리고 키워드 없이 저장할 것이다", async () => {
  // given
  renderDialog(keywordTower, [condition]);
  // when
  fireEvent.click(screen.getByRole("radio", { name: /모든 변화/ }));
  // then
  expect(screen.getByText("저장하면 등록한 키워드 1개가 삭제돼요.")).toBeInTheDocument();
  // when
  save();
  // then
  await waitFor(() => {
    expect(api.updateTower).toHaveBeenCalledWith(
      9,
      expect.objectContaining({ detectTextChange: true, conditions: [] }),
    );
  });
});
