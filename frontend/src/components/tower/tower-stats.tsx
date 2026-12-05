"use client";

import { Bell, CircleCheck, Clock3, ScanLine } from "lucide-react";
import { formatDateTime, formatRelativeTime } from "@/lib/date-time";
import { formatFetchInterval, intervalMinutes } from "@/lib/tower";
import { useNow } from "@/hooks/use-now";
import type { Tower } from "@/types/tower";
import { Stat } from "./stat";

function nextCheckMessageOf(tower: Tower, now: number | null): string {
  if (tower.status === "RUNNING") return "지금 페이지를 확인하고 있어요";
  if (tower.status === "ERROR") return "확인에 실패해서 감시가 멈춰 있어요";
  if (tower.status !== "READY") return "감시가 멈춰 있어요";
  if (tower.lastFetchedAt === null || now === null) return "첫 확인을 기다리고 있어요";
  const elapsedMillis = now - new Date(tower.lastFetchedAt).getTime();
  const remainingMinutes = Math.ceil((intervalMinutes(tower.fetchInterval) * 60_000 - elapsedMillis) / 60_000);
  return remainingMinutes > 0 ? `다음 확인까지 약 ${String(remainingMinutes)}분` : "다음 확인을 기다리고 있어요";
}

function conditionCountLabelOf(conditionCount: number | null): string {
  if (conditionCount === null) return "-";
  return conditionCount === 0 ? "없음" : `키워드 ${String(conditionCount)}개`;
}

function RecentTime({
  value,
  now,
  emptyText,
}: {
  readonly value: string | null;
  readonly now: number | null;
  readonly emptyText: string;
}) {
  if (value === null) return <span className="text-muted-foreground">{emptyText}</span>;
  return (
    <time dateTime={value} title={formatDateTime(value)}>
      {now === null ? formatDateTime(value) : formatRelativeTime(value, now)}
    </time>
  );
}

export function TowerStats({
  tower,
  conditionCount,
}: {
  readonly tower: Tower;
  readonly conditionCount: number | null;
}) {
  const now = useNow();

  return (
    <dl className="grid w-full grid-cols-2 gap-x-6 gap-y-4 @xl:grid-cols-4">
      <Stat icon={Clock3} label="확인 주기">
        <span title={nextCheckMessageOf(tower, now)}>{formatFetchInterval(tower.fetchInterval)}마다</span>
      </Stat>
      <Stat icon={ScanLine} label="감지 조건">
        <span className="truncate">{conditionCountLabelOf(conditionCount)}</span>
      </Stat>
      <Stat icon={CircleCheck} label="최근 확인">
        <RecentTime value={tower.lastFetchedAt} now={now} emptyText="대기 중" />
      </Stat>
      <Stat icon={Bell} label="최근 알림">
        <RecentTime value={tower.lastNotifiedAt} now={now} emptyText="없음" />
      </Stat>
    </dl>
  );
}
