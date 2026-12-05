import { CircleAlert, LoaderCircle, ShieldBan, type LucideIcon } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { cn } from "@/lib/utils";
import type { TowerStatus } from "@/types/tower";

interface StatusMeta {
  readonly label: string;
  readonly description: string;
  readonly variant: "secondary" | "outline" | "destructive";
  readonly dot: string;
  readonly icon: LucideIcon | null;
  readonly spinning: boolean;
  readonly labelVisible: boolean;
}

export const TOWER_STATUS_META: Record<TowerStatus, StatusMeta> = {
  READY: {
    label: "감시중",
    description: "다음 확인을 기다리고 있어요.",
    variant: "secondary",
    dot: "bg-status-active",
    icon: null,
    spinning: false,
    labelVisible: false,
  },
  RUNNING: {
    label: "확인 중",
    description: "지금 페이지를 확인하고 있어요.",
    variant: "secondary",
    dot: "bg-status-active animate-pulse",
    icon: LoaderCircle,
    spinning: true,
    labelVisible: true,
  },
  ERROR: {
    label: "확인 실패",
    description: "페이지를 확인하지 못했어요. 다시 시도해 주세요.",
    variant: "destructive",
    dot: "bg-destructive",
    icon: CircleAlert,
    spinning: false,
    labelVisible: true,
  },
  PAUSED: {
    label: "일시정지",
    description: "감시를 잠시 멈췄어요.",
    variant: "outline",
    dot: "bg-status-paused",
    icon: null,
    spinning: false,
    labelVisible: true,
  },
  SUSPENDED: {
    label: "관리자 정지",
    description: "정책 위반 등으로 관리자가 감시를 정지했어요.",
    variant: "destructive",
    dot: "bg-destructive",
    icon: ShieldBan,
    spinning: false,
    labelVisible: true,
  },
};

export function TowerStatusDot({ status, showLabel }: { readonly status: TowerStatus; readonly showLabel?: boolean }) {
  const meta = TOWER_STATUS_META[status];
  if (!(showLabel ?? meta.labelVisible))
    return (
      <span
        role="img"
        title={`${meta.label}: ${meta.description}`}
        aria-label={meta.label}
        className={cn("size-2 shrink-0 rounded-full", meta.dot)}
      />
    );
  const Icon = meta.icon;
  return (
    <Badge variant={meta.variant} title={meta.description}>
      {Icon ? (
        <Icon data-icon="inline-start" aria-hidden="true" className={cn(meta.spinning && "animate-spin")} />
      ) : (
        <span aria-hidden="true" className={cn("size-2 shrink-0 rounded-full", meta.dot)} />
      )}
      {meta.label}
    </Badge>
  );
}
