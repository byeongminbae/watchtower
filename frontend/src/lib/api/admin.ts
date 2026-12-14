import { apiClient } from "./client";
import type { AdminMember, AuthStats, MemberStats, TowerStats } from "@/types/admin";
import type { MemberRole } from "@/types/member";
import type { Tower, TowerStatus } from "@/types/tower";
import type { OffsetPage, SearchCriteria } from "@/types/pagination";

function params(options?: SearchCriteria & { readonly page: number }): string {
  return new URLSearchParams(
    options === undefined
      ? {}
      : {
          query: options.query,
          page: String(options.page),
          size: String(options.size),
          sortField: options.sortField,
          sortDirection: options.sortDirection,
        },
  ).toString();
}
export const adminApi = {
  getTowers: (options?: SearchCriteria & { readonly page: number }) =>
    apiClient.get<OffsetPage<Tower>>(`/bff/admin/towers?${params(options)}`),
  updateTowerStatus: (id: number, status: TowerStatus) =>
    apiClient.put<Tower>(`/bff/admin/towers/${String(id)}`, { status }),
  getMembers: (options?: SearchCriteria & { readonly page: number }) =>
    apiClient.get<OffsetPage<AdminMember>>(`/bff/admin/members?${params(options)}`),
  updateMemberRole: (id: number, role: MemberRole) =>
    apiClient.put<AdminMember>(`/bff/admin/members/${String(id)}/roles`, { role }),
  updateMemberStatus: (id: number, body: { readonly banned: boolean; readonly banReason: string }) =>
    apiClient.put<AdminMember>(`/bff/admin/members/${String(id)}/status`, body),
  getTowerStats: () => apiClient.get<TowerStats>("/bff/admin/stats/towers"),
  getMemberStats: () => apiClient.get<MemberStats>("/bff/admin/stats/members"),
  getAuthStats: () => apiClient.get<AuthStats>("/bff/admin/stats/auth"),
};
