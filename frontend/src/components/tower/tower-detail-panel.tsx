"use client";

import React from "react";
import {
  CalendarOff,
  ChartNoAxesCombined,
  CircleAlert,
  Edit3,
  ExternalLink,
  Globe,
  Image as ImageIcon,
  Pause,
  Play,
  RotateCw,
  ShieldBan,
  Sparkles,
  SquareDashedMousePointer,
  Trash2,
  Type,
  X,
} from "lucide-react";
import { Alert, AlertAction, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { Card, CardDescription, CardFooter, CardHeader, CardTitle } from "@/components/ui/card";
import {
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialog,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { Spinner } from "@/components/ui/spinner";
import type { Tower, TowerCondition, TowerSnapshot } from "@/types/tower";
import { towerApi } from "@/lib/api";
import { describeCrawlFailure, textDetectionOf } from "@/lib/tower";
import { useApiData, type UseApiDataResult } from "@/hooks/use-api-data";
import { SnapshotHeatmap } from "./snapshot-heatmap";
import { TowerStats } from "./tower-stats";
import { EditTowerDialog } from "./edit-tower-dialog";
import { TowerStatusDot } from "./tower-status-dot";

/** 크롤링 중인 타워의 결과가 반영됐는지 다시 확인하는 간격 */
const RUNNING_POLL_MILLIS = 5_000;
/** 크롤링 대기 중인 타워를 서버 스케줄러가 크롤링하기 시작했는지 다시 확인하는 간격 */
const READY_POLL_MILLIS = 30_000;

interface TowerDetailProps {
  readonly tower: Tower;
  readonly onChanged?: () => void;
  readonly onDeleted?: () => void;
  readonly headingLevel?: 1 | 2;
}

export function TowerDetailPanel({ tower, onChanged, onDeleted, headingLevel = 1 }: TowerDetailProps) {
  const conditions = useApiData(() => towerApi.getTowerConditions(tower.id), [tower.id]);
  const snapshots = useApiData(() => towerApi.listTowerSnapshots(tower.id), [tower.id, tower.lastFetchedAt]);
  const pollMillis =
    tower.status === "RUNNING" ? RUNNING_POLL_MILLIS : tower.status === "READY" ? READY_POLL_MILLIS : null;

  // 서버가 상태나 확인 시각을 바꿨는지 이 타워만 조용히 다시 조회하고, 바뀌었을 때만 화면 전체를 새로 불러옴. 탭이 보이지 않으면 조회하지 않음
  React.useEffect(() => {
    if (pollMillis === null || onChanged === undefined) return;
    const timer = window.setInterval(() => {
      if (document.visibilityState !== "visible") return;
      towerApi
        .getTower(tower.id)
        .then((response) => {
          if (response.status !== tower.status || response.lastFetchedAt !== tower.lastFetchedAt) onChanged();
        })
        .catch(() => undefined);
    }, pollMillis);
    return () => {
      window.clearInterval(timer);
    };
  }, [pollMillis, tower.id, tower.status, tower.lastFetchedAt, onChanged]);

  return (
    <TowerDetailView
      tower={tower}
      conditions={conditions}
      snapshots={snapshots}
      onChanged={onChanged}
      onDeleted={onDeleted}
      headingLevel={headingLevel}
    />
  );
}

export function TowerDetailView({
  tower,
  conditions,
  snapshots,
  onChanged,
  onDeleted,
  headingLevel = 1,
}: TowerDetailProps & {
  readonly conditions: UseApiDataResult<TowerCondition[]>;
  readonly snapshots: UseApiDataResult<TowerSnapshot[]>;
}) {
  const [editOpen, setEditOpen] = React.useState(false);
  const [deleteOpen, setDeleteOpen] = React.useState(false);
  const [busy, setBusy] = React.useState(false);
  const [error, setError] = React.useState<string | null>(null);
  const suspended = tower.status === "SUSPENDED";
  const paused = tower.status === "PAUSED";
  const crawlFailed = tower.status === "ERROR";
  const crawling = tower.status === "RUNNING";
  const textDetection = conditions.data === null ? "ALL" : textDetectionOf(tower, conditions.data.length);
  const Heading = headingLevel === 1 ? "h1" : "h2";

  async function toggleStatus() {
    if (suspended || busy) return;
    setBusy(true);
    setError(null);
    try {
      if (paused) await towerApi.resumeTower(tower.id);
      else await towerApi.pauseTower(tower.id);
      onChanged?.();
    } catch (reason) {
      if (!(reason instanceof Error)) throw reason;
      setError(reason.message);
    } finally {
      setBusy(false);
    }
  }
  async function retryCrawl() {
    if (busy) return;
    setBusy(true);
    setError(null);
    try {
      await towerApi.retryCrawl(tower.id);
      onChanged?.();
    } catch (reason) {
      if (!(reason instanceof Error)) throw reason;
      setError(reason.message);
    } finally {
      setBusy(false);
    }
  }
  async function deleteTower() {
    setBusy(true);
    setError(null);
    try {
      await towerApi.deleteTower(tower.id);
      setDeleteOpen(false);
      onDeleted?.();
    } catch (reason) {
      if (!(reason instanceof Error)) throw reason;
      setError(reason.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <div className="flex min-w-0 flex-col gap-4">
      <Card>
        <CardHeader className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div className="flex min-w-0 flex-1 items-start gap-4">
            <Avatar className="size-12">
              <AvatarImage src={tower.faviconUrl || undefined} alt="" />
              <AvatarFallback>
                <Globe aria-hidden="true" />
              </AvatarFallback>
            </Avatar>
            <div className="flex min-w-0 flex-1 flex-col gap-1.5">
              <div className="flex flex-wrap items-center gap-2">
                <CardTitle>
                  <Heading className="text-xl font-semibold tracking-tight wrap-anywhere">{tower.name}</Heading>
                </CardTitle>
                <TowerStatusDot status={tower.status} />
              </div>
              <CardDescription>
                <a
                  href={tower.url}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex max-w-full items-center gap-1 hover:text-foreground"
                >
                  <span className="truncate">{tower.url}</span>
                  <ExternalLink aria-hidden="true" className="size-3 shrink-0" />
                </a>
              </CardDescription>
              <div className="flex flex-wrap gap-1.5 pt-1">
                {tower.detectTextChange && (
                  <Badge variant="outline">
                    <Type data-icon="inline-start" />
                    텍스트 변화 감지
                  </Badge>
                )}
                {tower.detectImageChange && (
                  <Badge variant="outline">
                    <ImageIcon data-icon="inline-start" />
                    이미지 변화 감지
                  </Badge>
                )}
                {tower.ignoreDateTime && (
                  <Badge variant="outline">
                    <CalendarOff data-icon="inline-start" />
                    날짜와 시간 무시
                  </Badge>
                )}
                {tower.detectionAreaSelector && (
                  <Badge variant="outline" className="max-w-full">
                    <SquareDashedMousePointer data-icon="inline-start" />
                    <span className="truncate">영역: {tower.detectionAreaSelector}</span>
                  </Badge>
                )}
                <Badge variant="outline">
                  <ChartNoAxesCombined data-icon="inline-start" />
                  {tower.includeInStat ? "인기 집계 참여" : "인기 집계 제외"}
                </Badge>
              </div>
            </div>
          </div>
          <div className="flex shrink-0 flex-wrap gap-2 sm:justify-end">
            <Button variant="outline" size="sm" disabled={suspended || busy} onClick={() => void toggleStatus()}>
              {busy ? (
                <Spinner data-icon="inline-start" />
              ) : suspended ? (
                <ShieldBan data-icon="inline-start" />
              ) : paused ? (
                <Play data-icon="inline-start" />
              ) : (
                <Pause data-icon="inline-start" />
              )}
              {paused ? "감시 시작" : "감시 일시정지"}
            </Button>
            <Button
              variant="outline"
              size="sm"
              disabled={suspended || busy || conditions.data === null}
              onClick={() => {
                setEditOpen(true);
              }}
            >
              <Edit3 data-icon="inline-start" />
              타워 수정
            </Button>
            <Button
              variant="ghost"
              size="icon-sm"
              aria-label="타워 삭제"
              disabled={busy}
              onClick={() => {
                setDeleteOpen(true);
              }}
              className="text-destructive hover:text-destructive"
            >
              <Trash2 />
            </Button>
          </div>
        </CardHeader>
        <CardFooter className="@container">
          <TowerStats tower={tower} conditionCount={conditions.data?.length ?? null} />
        </CardFooter>
      </Card>

      {error && !deleteOpen && (
        <Alert variant="destructive">
          <CircleAlert />
          <AlertDescription>{error}</AlertDescription>
          <AlertAction>
            <Button
              variant="ghost"
              size="icon-sm"
              aria-label="오류 닫기"
              onClick={() => {
                setError(null);
              }}
            >
              <X />
            </Button>
          </AlertAction>
        </Alert>
      )}
      {conditions.error && (
        <Alert variant="destructive">
          <CircleAlert />
          <AlertDescription>{conditions.error}</AlertDescription>
          <AlertAction>
            <Button variant="outline" size="sm" onClick={conditions.refetch}>
              재시도
            </Button>
          </AlertAction>
        </Alert>
      )}
      {suspended && (
        <Alert variant="destructive">
          <ShieldBan />
          <AlertTitle>관리자가 감시를 정지했어요</AlertTitle>
          <AlertDescription>정책 위반 등으로 정지된 타워라 설정을 바꾸거나 다시 시작할 수 없어요.</AlertDescription>
        </Alert>
      )}
      {crawling && (
        <Alert>
          <Spinner />
          <AlertTitle>페이지를 확인하고 있어요</AlertTitle>
          <AlertDescription>보통 1분 안에 끝나요. 결과가 나오면 이 화면이 자동으로 바뀌어요.</AlertDescription>
        </Alert>
      )}
      {crawlFailed && (
        <Alert variant="destructive">
          <CircleAlert />
          <AlertTitle>페이지를 확인하지 못했어요</AlertTitle>
          <AlertDescription>{describeCrawlFailure(tower.lastCrawlerResultCode)}</AlertDescription>
          <div className="col-start-2 mt-2 flex flex-wrap gap-2">
            <Button size="sm" disabled={busy} onClick={() => void retryCrawl()}>
              {busy ? <Spinner data-icon="inline-start" /> : <RotateCw data-icon="inline-start" />}
              {busy ? "확인 요청 중" : "다시 확인"}
            </Button>
            <a
              href={tower.url}
              target="_blank"
              rel="noopener noreferrer"
              className={buttonVariants({ variant: "outline", size: "sm" })}
            >
              <ExternalLink data-icon="inline-start" />
              사이트 열기
            </a>
          </div>
        </Alert>
      )}

      <Card size="sm" className="bg-primary/[0.03]">
        <CardHeader>
          <CardDescription className="flex items-center gap-1.5">
            <Sparkles aria-hidden="true" className="size-3.5" />
            최근 AI 요약
          </CardDescription>
          <CardTitle className="text-base leading-relaxed font-normal whitespace-pre-line">
            {tower.latestAiSummary || (
              <span className="text-muted-foreground">
                {textDetection === "NONE"
                  ? "텍스트 변화나 키워드 조건을 켜면 바뀐 내용을 AI 가 요약해 드려요."
                  : "아직 AI 요약이 없어요."}
              </span>
            )}
          </CardTitle>
        </CardHeader>
      </Card>

      <SnapshotHeatmap
        towerId={tower.id}
        textDetection={textDetection}
        snapshots={snapshots.data}
        error={snapshots.error}
        onRetry={snapshots.refetch}
      />

      {editOpen && conditions.data !== null && (
        <EditTowerDialog
          tower={tower}
          conditions={conditions.data}
          onClose={() => {
            setEditOpen(false);
          }}
          onSaved={() => {
            setEditOpen(false);
            conditions.refetch();
            onChanged?.();
          }}
        />
      )}
      <AlertDialog
        open={deleteOpen}
        onOpenChange={(open) => {
          if (!busy) setDeleteOpen(open);
        }}
      >
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>타워를 삭제할까요?</AlertDialogTitle>
            <AlertDialogDescription>
              이 타워의 감시를 종료하고 목록에서 삭제해요. 삭제한 타워는 되돌릴 수 없어요.
            </AlertDialogDescription>
          </AlertDialogHeader>
          {error && (
            <Alert variant="destructive">
              <AlertDescription>{error}</AlertDescription>
            </Alert>
          )}
          <AlertDialogFooter>
            <AlertDialogCancel disabled={busy}>취소</AlertDialogCancel>
            <AlertDialogAction variant="destructive" disabled={busy} onClick={() => void deleteTower()}>
              {busy ? "삭제 중" : "삭제"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </div>
  );
}
