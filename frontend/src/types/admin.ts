import type { Member, MemberRole } from "./member";

export type AdminMember = Member & {
  readonly role: MemberRole;
  readonly bannedAt: string | null;
  readonly banReason: string | null;
  readonly deletedAt: string | null;
};
export interface TowerStats {
  readonly totalCount: number;
  readonly readyCount: number;
  readonly errorCount: number;
  readonly runningCount: number;
  readonly pausedCount: number;
  readonly suspendedCount: number;
}
export interface MemberStats {
  readonly totalCount: number;
  readonly activeCount: number;
  readonly bannedCount: number;
  readonly deletedCount: number;
}
export interface AuthStats {
  readonly signUps: { readonly last7Days: number; readonly last30Days: number };
  readonly signIns: { readonly last7Days: number; readonly last30Days: number };
}
