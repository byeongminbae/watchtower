import { apiClient } from "./client";
import { arrayOf, cursorOf, isCondition, isHotUrl, isSnapshot, isTower } from "./guards";
import type { SearchCriteria } from "@/types/pagination";
import type { TowerConditionInput, TowerDetection } from "@/types/tower";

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
    return apiClient.get(`/bff/member/${String(memberId)}/towers?${query}`, cursorOf(isTower));
  },
  createTower: (body: CreateTowerRequest) => apiClient.postEmpty(basePath, body),
  getTrendingTowers: () => apiClient.get(`${basePath}/trending`, arrayOf(isHotUrl)),
  getTower: (towerId: number) => apiClient.get(`${basePath}/${String(towerId)}`, isTower),
  updateTower: (towerId: number, body: UpdateTowerRequest) =>
    apiClient.put(`${basePath}/${String(towerId)}`, body, isTower),
  deleteTower: (towerId: number) => apiClient.deleteEmpty(`${basePath}/${String(towerId)}`),
  retryCrawl: (towerId: number) => apiClient.post(`${basePath}/${String(towerId)}/crawl-retry`, undefined, isTower),
  pauseTower: (towerId: number) => apiClient.post(`${basePath}/${String(towerId)}/pause`, undefined, isTower),
  resumeTower: (towerId: number) => apiClient.post(`${basePath}/${String(towerId)}/resume`, undefined, isTower),
  getTowerConditions: (towerId: number) =>
    apiClient.get(`${basePath}/${String(towerId)}/conditions`, arrayOf(isCondition)),
  listTowerSnapshots: (towerId: number) =>
    apiClient.get(`${basePath}/${String(towerId)}/snapshots`, arrayOf(isSnapshot)),
  highlightedScreenshotUrlOf: (towerId: number, snapshotId: number) =>
    `${basePath}/${String(towerId)}/snapshots/${String(snapshotId)}/screenshot`,
};
