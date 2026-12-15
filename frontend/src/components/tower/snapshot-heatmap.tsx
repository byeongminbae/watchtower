"use client";

import { Fragment, useMemo, useState } from "react";
import Image from "next/image";
import { Bell, BellRing, History, ImageIcon, ImageOff, ScanSearch, Sparkles } from "lucide-react";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from "@/components/ui/empty";
import { Separator } from "@/components/ui/separator";
import { Skeleton } from "@/components/ui/skeleton";
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from "@/components/ui/tooltip";
import { useIsMobile } from "@/hooks/use-mobile";
import { towerApi } from "@/lib/api";
import { formatDateTime } from "@/lib/date-time";
import { useNow } from "@/hooks/use-now";
import { cn } from "@/lib/utils";
import type { TextDetection, TowerSnapshot } from "@/types/tower";
import {
  RETENTION_DAYS,
  dayLabelOf,
  dayStartOf,
  detectedTimeOf,
  isDetectedOnShownDays,
  newestFirstShownDayStartsOf,
  slotLabelOf,
  slotStartHoursOf,
  slotStartOn,
  snapshotsBySlotStartOf,
} from "./heatmap-slots";
import { Stat } from "./stat";

const HOURS_PER_SLOT_ON_MOBILE = 3;
const LABELED_HOURS = new Set([0, 6, 12, 18]);
const HEAT_LEVEL_CLASS_NAMES = ["bg-muted", "bg-heatmap-1", "bg-heatmap-2", "bg-heatmap-3", "bg-heatmap-4"] as const;
const CLOCK_TIME_FORMAT = new Intl.DateTimeFormat("ko-KR", { hour: "2-digit", minute: "2-digit", hourCycle: "h23" });
const DETAIL_TIME_FORMAT = new Intl.DateTimeFormat("ko-KR", {
  month: "long",
  day: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  hourCycle: "h23",
});

function heatLevelClassNameOf(snapshotCount: number, maxSnapshotCount: number): string {
  return (
    HEAT_LEVEL_CLASS_NAMES[Math.ceil((snapshotCount / maxSnapshotCount) * (HEAT_LEVEL_CLASS_NAMES.length - 1))] ?? ""
  );
}

function HeatCell({
  label,
  slotStart,
  snapshotCount,
  maxSnapshotCount,
  now,
  isSelected,
  onSelect,
}: {
  readonly label: string;
  readonly slotStart: number;
  readonly snapshotCount: number;
  readonly maxSnapshotCount: number;
  readonly now: number;
  readonly isSelected: boolean;
  readonly onSelect: () => void;
}) {
  if (snapshotCount === 0) {
    return (
      <span aria-hidden="true" className={cn("h-8 rounded-sm md:h-6", slotStart <= now && HEAT_LEVEL_CLASS_NAMES[0])} />
    );
  }
  return (
    <Tooltip>
      <TooltipTrigger
        render={
          <button
            type="button"
            aria-label={label}
            aria-pressed={isSelected}
            onClick={onSelect}
            className={cn(
              "h-8 cursor-pointer rounded-sm outline-none focus-visible:ring-2 focus-visible:ring-ring md:h-6",
              "animate-in transition-[background-color,box-shadow] duration-500 fade-in",
              heatLevelClassNameOf(snapshotCount, maxSnapshotCount),
              isSelected && "ring-2 ring-foreground ring-offset-1 ring-offset-background",
            )}
          />
        }
      />
      <TooltipContent>{label}</TooltipContent>
    </Tooltip>
  );
}

function ChangeHeatmap({
  snapshotsBySlotStart,
  hoursPerSlot,
  now,
  selectedSlotStart,
  onSelectSlot,
}: {
  readonly snapshotsBySlotStart: Map<number, TowerSnapshot[]>;
  readonly hoursPerSlot: number;
  readonly now: number;
  readonly selectedSlotStart: number;
  readonly onSelectSlot: (slotStart: number) => void;
}) {
  const slotStartHours = slotStartHoursOf(hoursPerSlot);
  const maxSnapshotCount = Math.max(
    ...Array.from(snapshotsBySlotStart.values(), (slotSnapshots) => slotSnapshots.length),
  );

  return (
    <div className="flex flex-col gap-2">
      <TooltipProvider>
        <div
          className="grid gap-0.5"
          style={{ gridTemplateColumns: `auto repeat(${String(slotStartHours.length)}, minmax(0, 1fr))` }}
        >
          <span />
          {slotStartHours.map((hour) => (
            <span key={hour} aria-hidden="true" className="text-xs whitespace-nowrap text-muted-foreground">
              {LABELED_HOURS.has(hour) && `${String(hour)}시`}
            </span>
          ))}
          {newestFirstShownDayStartsOf(now).map((dayStart) => (
            <Fragment key={dayStart.getTime()}>
              <span className="pr-2 text-xs leading-8 whitespace-nowrap text-muted-foreground md:leading-6">
                {dayLabelOf(dayStart, now)}
              </span>
              {slotStartHours.map((hour) => {
                const slotStart = slotStartOn(dayStart, hour);
                const snapshotCount = snapshotsBySlotStart.get(slotStart)?.length ?? 0;
                return (
                  <HeatCell
                    key={hour}
                    label={`${slotLabelOf(slotStart, hoursPerSlot, now)} 변화 ${String(snapshotCount)}건`}
                    slotStart={slotStart}
                    snapshotCount={snapshotCount}
                    maxSnapshotCount={maxSnapshotCount}
                    now={now}
                    isSelected={slotStart === selectedSlotStart}
                    onSelect={() => {
                      onSelectSlot(slotStart);
                    }}
                  />
                );
              })}
            </Fragment>
          ))}
        </div>
      </TooltipProvider>
      <div aria-hidden="true" className="flex items-center justify-end gap-1 text-xs text-muted-foreground">
        적음
        {HEAT_LEVEL_CLASS_NAMES.map((className) => (
          <span key={className} className={cn("size-3 rounded-sm", className)} />
        ))}
        많음
      </div>
    </div>
  );
}

function NotificationMark() {
  return (
    <span className="flex size-6 items-center justify-center rounded-full bg-muted text-muted-foreground">
      <BellRing aria-hidden="true" className="size-3.5" />
      <span className="sr-only">알림을 보냈어요</span>
    </span>
  );
}

const MISSING_AI_SUMMARY_REASONS: Record<TextDetection, string> = {
  ALL: "AI 요약을 만들지 못했어요.",
  KEYWORD: "키워드가 포함된 변화가 없거나 AI 요약을 만들지 못했어요.",
  NONE: "텍스트 변화와 키워드를 감지하지 않아 요약하지 않았어요.",
};

function missingAiSummaryReasonOf(snapshot: TowerSnapshot, textDetection: TextDetection): string {
  if (!snapshot.hasDifferentText) return "텍스트가 바뀌지 않아 요약하지 않았어요.";
  return MISSING_AI_SUMMARY_REASONS[textDetection];
}

function thumbnailUrlOf(towerId: number, snapshot: TowerSnapshot): string | null {
  if (snapshot.hasHighlightedScreenshot) return towerApi.highlightedScreenshotUrlOf(towerId, snapshot.id);
  if (snapshot.hasPreviousHighlightedScreenshot)
    return towerApi.previousHighlightedScreenshotUrlOf(towerId, snapshot.id);
  return null;
}

function TimelineDot() {
  return (
    <span aria-hidden="true" className="flex size-6 items-center justify-center">
      <span className="size-2 rounded-full bg-muted-foreground/40" />
    </span>
  );
}

function SnapshotTimelineEntry({
  towerId,
  textDetection,
  snapshot,
  onSelect,
}: {
  readonly towerId: number;
  readonly textDetection: TextDetection;
  readonly snapshot: TowerSnapshot;
  readonly onSelect: (snapshot: TowerSnapshot) => void;
}) {
  const thumbnailUrl = thumbnailUrlOf(towerId, snapshot);
  return (
    <li className="group flex animate-in gap-2 duration-500 fade-in motion-safe:slide-in-from-top-1">
      <time
        dateTime={snapshot.detectedAt}
        title={formatDateTime(snapshot.detectedAt)}
        className="w-10 shrink-0 py-1 text-xs leading-6 text-muted-foreground tabular-nums"
      >
        {CLOCK_TIME_FORMAT.format(detectedTimeOf(snapshot))}
      </time>
      <div className="flex flex-col items-center pt-1">
        {snapshot.notifiedAt ? <NotificationMark /> : <TimelineDot />}
        <Separator orientation="vertical" className="mt-1 flex-1 group-last:hidden data-vertical:self-center" />
      </div>
      <button
        type="button"
        onClick={() => {
          onSelect(snapshot);
        }}
        className="mb-3 flex min-w-0 flex-1 cursor-pointer items-start gap-3 rounded-md px-2 py-1 text-left outline-none group-last:mb-0 hover:bg-muted focus-visible:ring-2 focus-visible:ring-ring"
      >
        {snapshot.hasDifferentImage && (
          <ImageIcon
            role="img"
            aria-label="이미지가 바뀌었어요"
            className="mt-1 size-4 shrink-0 text-muted-foreground"
          />
        )}
        <span className="line-clamp-3 min-w-0 flex-1 text-sm leading-6 whitespace-pre-line">
          {snapshot.aiDiffSummary ? (
            <>
              <Sparkles aria-hidden="true" className="mr-1 inline size-3.5 align-[-2px] text-muted-foreground" />
              {snapshot.aiDiffSummary}
            </>
          ) : (
            <span className="text-muted-foreground">{missingAiSummaryReasonOf(snapshot, textDetection)}</span>
          )}
        </span>
        {thumbnailUrl !== null && (
          <Image
            src={thumbnailUrl}
            alt=""
            width={1280}
            height={720}
            unoptimized
            className="aspect-video w-20 shrink-0 rounded-sm border object-cover object-top"
          />
        )}
      </button>
    </li>
  );
}

function SlotSnapshotTimeline({
  towerId,
  textDetection,
  title,
  snapshots,
  onSelectSnapshot,
}: {
  readonly towerId: number;
  readonly textDetection: TextDetection;
  readonly title: string;
  readonly snapshots: readonly TowerSnapshot[];
  readonly onSelectSnapshot: (snapshot: TowerSnapshot) => void;
}) {
  return (
    <section className="flex flex-col gap-3">
      <h3 className="text-sm font-medium">{title}</h3>
      <ol className="flex flex-col">
        {snapshots.map((snapshot) => (
          <SnapshotTimelineEntry
            key={snapshot.id}
            towerId={towerId}
            textDetection={textDetection}
            snapshot={snapshot}
            onSelect={onSelectSnapshot}
          />
        ))}
      </ol>
    </section>
  );
}

function ChangeHistory({
  towerId,
  textDetection,
  snapshots,
  now,
  onSelectSnapshot,
}: {
  readonly towerId: number;
  readonly textDetection: TextDetection;
  readonly snapshots: readonly TowerSnapshot[];
  readonly now: number;
  readonly onSelectSnapshot: (snapshot: TowerSnapshot) => void;
}) {
  const hoursPerSlot = useIsMobile() ? HOURS_PER_SLOT_ON_MOBILE : 1;
  const [selectedSlotStart, setSelectedSlotStart] = useState<number | null>(null);
  const snapshotsBySlotStart = useMemo(
    () => snapshotsBySlotStartOf(snapshots, hoursPerSlot),
    [snapshots, hoursPerSlot],
  );
  const shownSlotStart =
    selectedSlotStart !== null && snapshotsBySlotStart.has(selectedSlotStart)
      ? selectedSlotStart
      : Math.max(...snapshotsBySlotStart.keys());
  const shownSlotSnapshots = snapshotsBySlotStart.get(shownSlotStart) ?? [];

  return (
    <div className="flex flex-col gap-4">
      <ChangeHeatmap
        snapshotsBySlotStart={snapshotsBySlotStart}
        hoursPerSlot={hoursPerSlot}
        now={now}
        selectedSlotStart={shownSlotStart}
        onSelectSlot={setSelectedSlotStart}
      />
      <Separator />
      <SlotSnapshotTimeline
        towerId={towerId}
        textDetection={textDetection}
        title={`${slotLabelOf(shownSlotStart, hoursPerSlot, now)} 변화 ${String(shownSlotSnapshots.length)}건`}
        snapshots={shownSlotSnapshots}
        onSelectSnapshot={onSelectSnapshot}
      />
    </div>
  );
}

function DetailTime({ value }: { readonly value: string }) {
  return (
    <time dateTime={value} title={formatDateTime(value)}>
      {DETAIL_TIME_FORMAT.format(new Date(value))}
    </time>
  );
}

function SnapshotDetails({
  snapshot,
  textDetection,
}: {
  readonly snapshot: TowerSnapshot;
  readonly textDetection: TextDetection;
}) {
  return (
    <div className="flex flex-col gap-4">
      <dl className="grid grid-cols-2 gap-x-6">
        <Stat icon={ScanSearch} label="감지 시간">
          <DetailTime value={snapshot.detectedAt} />
        </Stat>
        <Stat icon={Bell} label="알림 시간">
          {snapshot.notifiedAt ? (
            <DetailTime value={snapshot.notifiedAt} />
          ) : (
            <span className="text-muted-foreground">보내지 않았어요</span>
          )}
        </Stat>
      </dl>
      <Alert>
        <Sparkles />
        <AlertTitle>AI 요약</AlertTitle>
        <AlertDescription className="wrap-anywhere whitespace-pre-line">
          {snapshot.aiDiffSummary || missingAiSummaryReasonOf(snapshot, textDetection)}
        </AlertDescription>
      </Alert>
    </div>
  );
}

function MissingScreenshotAlert({ isOutsideScreenshot }: { readonly isOutsideScreenshot: boolean }) {
  return (
    <Alert>
      <ImageOff />
      <AlertTitle>
        {isOutsideScreenshot ? "바뀐 곳이 스크린샷 범위보다 아래에 있어요" : "이 변화는 스크린샷이 없어요"}
      </AlertTitle>
      <AlertDescription className="break-keep">
        {isOutsideScreenshot
          ? "스크린샷은 감시할 영역의 맨 위부터 일정 높이까지만 찍어요. 타워 수정에서 감시할 영역을 바뀌는 곳으로 좁히면 다음 변화부터 스크린샷으로 볼 수 있어요."
          : "내용이 사라지기만 했거나 스크린샷을 찍지 못했을 수 있어요. 사이트를 직접 열어 확인해 주세요."}
      </AlertDescription>
    </Alert>
  );
}

function ScreenshotFigure({
  title,
  description,
  url,
}: {
  readonly title: string;
  readonly description: string;
  readonly url: string;
}) {
  return (
    <figure className="flex min-w-0 flex-1 flex-col gap-2">
      <figcaption className="flex flex-col gap-0.5">
        <span className="text-sm font-medium">{title}</span>
        <span className="text-xs text-muted-foreground">{description}</span>
      </figcaption>
      <Image
        src={url}
        alt={`${title}을 표시한 스크린샷 원본`}
        width={1280}
        height={720}
        unoptimized
        className="mx-auto h-auto w-auto max-w-full rounded-lg border"
      />
    </figure>
  );
}

function SnapshotScreenshots({ towerId, snapshot }: { readonly towerId: number; readonly snapshot: TowerSnapshot }) {
  if (!snapshot.hasHighlightedScreenshot && !snapshot.hasPreviousHighlightedScreenshot) {
    return <MissingScreenshotAlert isOutsideScreenshot={snapshot.hasChangeOutsideScreenshot} />;
  }
  return (
    <div className="flex flex-col gap-6 md:flex-row md:gap-4">
      {snapshot.hasPreviousHighlightedScreenshot && (
        <ScreenshotFigure
          title="사라진 곳"
          description="키워드가 사라지기 전 화면에 빨갛게 칠했어요."
          url={towerApi.previousHighlightedScreenshotUrlOf(towerId, snapshot.id)}
        />
      )}
      {snapshot.hasHighlightedScreenshot && (
        <ScreenshotFigure
          title="새로 생기거나 바뀐 곳"
          description="바뀐 뒤 화면에 빨갛게 칠했어요."
          url={towerApi.highlightedScreenshotUrlOf(towerId, snapshot.id)}
        />
      )}
    </div>
  );
}

function SnapshotDialog({
  towerId,
  textDetection,
  snapshot,
  onClose,
}: {
  readonly towerId: number;
  readonly textDetection: TextDetection;
  readonly snapshot: TowerSnapshot | null;
  readonly onClose: () => void;
}) {
  return (
    <Dialog
      open={snapshot !== null}
      onOpenChange={(open) => {
        if (!open) {
          onClose();
        }
      }}
    >
      <DialogContent className="sm:max-w-5xl">
        {snapshot && (
          <>
            <DialogHeader>
              <DialogTitle>변화 상세</DialogTitle>
            </DialogHeader>
            <SnapshotDetails snapshot={snapshot} textDetection={textDetection} />
            <Separator />
            <SnapshotScreenshots towerId={towerId} snapshot={snapshot} />
          </>
        )}
      </DialogContent>
    </Dialog>
  );
}

function SnapshotHeatmapBody({
  towerId,
  textDetection,
  snapshots,
  error,
  onRetry,
  now,
  onSelectSnapshot,
}: {
  readonly towerId: number;
  readonly textDetection: TextDetection;
  readonly snapshots: readonly TowerSnapshot[] | null;
  readonly error: string | null;
  readonly onRetry: () => void;
  readonly now: number | null;
  readonly onSelectSnapshot: (snapshot: TowerSnapshot) => void;
}) {
  if (error) {
    return (
      <Alert variant="destructive">
        <AlertDescription>
          {error}
          <Button variant="outline" size="sm" onClick={onRetry}>
            재시도
          </Button>
        </AlertDescription>
      </Alert>
    );
  }
  if (snapshots === null || now === null) {
    return (
      <div role="status">
        <p className="sr-only">변화 기록 불러오는 중</p>
        <Skeleton className="h-56 w-full" />
      </div>
    );
  }
  if (snapshots.length === 0) {
    return (
      <Empty className="border border-dashed">
        <EmptyHeader>
          <EmptyMedia variant="icon">
            <History />
          </EmptyMedia>
          <EmptyTitle>최근 {RETENTION_DAYS}일간 감지한 변화가 없어요</EmptyTitle>
          <EmptyDescription>변화가 감지되면 시간대별로 표시돼요.</EmptyDescription>
        </EmptyHeader>
      </Empty>
    );
  }
  return (
    <ChangeHistory
      towerId={towerId}
      textDetection={textDetection}
      snapshots={snapshots}
      now={now}
      onSelectSnapshot={onSelectSnapshot}
    />
  );
}

/** @param snapshots 불러오는 중이면 null */
export function SnapshotHeatmap({
  towerId,
  textDetection,
  snapshots,
  error,
  onRetry,
}: {
  readonly towerId: number;
  readonly textDetection: TextDetection;
  readonly snapshots: readonly TowerSnapshot[] | null;
  readonly error: string | null;
  readonly onRetry: () => void;
}) {
  const now = useNow();
  const todayStartTime = now === null ? null : dayStartOf(now).getTime();
  const shownSnapshots = useMemo(
    () =>
      snapshots === null || todayStartTime === null
        ? null
        : snapshots.filter((snapshot) => isDetectedOnShownDays(snapshot, todayStartTime)),
    [snapshots, todayStartTime],
  );
  const [selectedSnapshot, setSelectedSnapshot] = useState<TowerSnapshot | null>(null);

  return (
    <Card>
      <CardHeader>
        <CardTitle className="flex items-center gap-2">
          <History aria-hidden="true" className="size-4 text-primary" />
          변화 기록{shownSnapshots && <Badge variant="secondary">{shownSnapshots.length}</Badge>}
        </CardTitle>
        <CardDescription>최근 {RETENTION_DAYS}일간 감지한 변화예요.</CardDescription>
      </CardHeader>
      <CardContent>
        <SnapshotHeatmapBody
          towerId={towerId}
          textDetection={textDetection}
          snapshots={shownSnapshots}
          error={error}
          onRetry={onRetry}
          now={now}
          onSelectSnapshot={setSelectedSnapshot}
        />
      </CardContent>
      <SnapshotDialog
        towerId={towerId}
        textDetection={textDetection}
        snapshot={selectedSnapshot}
        onClose={() => {
          setSelectedSnapshot(null);
        }}
      />
    </Card>
  );
}
