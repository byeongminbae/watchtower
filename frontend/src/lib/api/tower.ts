import { apiClient } from "./client";
import type { CursorPage, SearchCriteria } from "@/types/pagination";
import type { HotUrl, Tower, TowerCondition, TowerConditionInput, TowerDetection, TowerSnapshot } from "@/types/tower";

export interface CreateTowerRequest extends TowerDetection {
  readonly name: string;
  readonly url: string;
  readonly fetchInterval: string;
  readonly includeInStat: boolean;
  readonly conditions: readonly TowerConditionInput[];
}
export interface UpdateTowerRequest extends TowerDetection {
  readonly name: string;
  readonly fetchInterval: string;
  readonly includeInStat: boolean;
  readonly conditions: readonly TowerConditionInput[];
}
const basePath = "/bff/towers";
export const towerApi = {
  listMemberTowers: (
    memberId: number,
    options: Partial<SearchCriteria> & { readonly cursorId?: number; readonly cursorValue?: string } = {},
  ) => {
    const query = new URLSearchParams({
      size: String(options.size ?? 20),
      sortField: options.sortField ?? "ID",
      sortDirection: options.sortDirection ?? "DESC",
    });
    if (options.cursorId !== undefined) query.set("cursorId", String(options.cursorId));
    if (options.cursorValue !== undefined) query.set("cursorValue", options.cursorValue);
    if (options.query) query.set("query", options.query);
    return apiClient.get<CursorPage<Tower>>(`/bff/member/${String(memberId)}/towers?${query}`);
  },
  createTower: (body: CreateTowerRequest) => apiClient.postEmpty(basePath, body),
  getTrendingTowers: () => apiClient.get<HotUrl[]>(`${basePath}/trending`),
  getTower: (towerId: number) => apiClient.get<Tower>(`${basePath}/${String(towerId)}`),
  updateTower: (towerId: number, body: UpdateTowerRequest) =>
    apiClient.put<Tower>(`${basePath}/${String(towerId)}`, body),
  deleteTower: (towerId: number) => apiClient.deleteEmpty(`${basePath}/${String(towerId)}`),
  retryCrawl: (towerId: number) => apiClient.post<Tower>(`${basePath}/${String(towerId)}/crawl-retry`),
  pauseTower: (towerId: number) => apiClient.post<Tower>(`${basePath}/${String(towerId)}/pause`),
  resumeTower: (towerId: number) => apiClient.post<Tower>(`${basePath}/${String(towerId)}/resume`),
  getTowerConditions: (towerId: number) => apiClient.get<TowerCondition[]>(`${basePath}/${String(towerId)}/conditions`),
  listTowerSnapshots: (towerId: number) => apiClient.get<TowerSnapshot[]>(`${basePath}/${String(towerId)}/snapshots`),
  highlightedScreenshotUrlOf: (towerId: number, snapshotId: number) =>
    `${basePath}/${String(towerId)}/snapshots/${String(snapshotId)}/screenshot`,
  previousHighlightedScreenshotUrlOf: (towerId: number, snapshotId: number) =>
    `${basePath}/${String(towerId)}/snapshots/${String(snapshotId)}/previous-screenshot`,
};
