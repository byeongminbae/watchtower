"use client";

import React from "react";
import { ArrowLeft, ArrowRight, Plus, Radar } from "lucide-react";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardFooter, CardHeader, CardTitle } from "@/components/ui/card";
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from "@/components/ui/empty";
import { Skeleton } from "@/components/ui/skeleton";
import { TowerListItem } from "@/components/tower/tower-list-item";
import { TowerDetailPanel } from "@/components/tower/tower-detail-panel";
import { CreateTowerDialog } from "@/components/tower/create-tower-dialog";
import { defaultSearch, type Cursor, type SearchCriteria } from "@/types/pagination";
import { ListControls } from "@/components/common/list-controls";
import { towerApi } from "@/lib/api";
import { useAuth } from "@/lib/auth-context";
import { useApiData } from "@/hooks/use-api-data";

export default function TowersPage() {
  const { principal } = useAuth();
  const [selectedId, setSelectedId] = React.useState<number | null>(null);
  const [dialogOpen, setDialogOpen] = React.useState(false);
  const [criteria, setCriteria] = React.useState<SearchCriteria>(defaultSearch);
  const [cursor, setCursor] = React.useState<Cursor | undefined>();
  const [history, setHistory] = React.useState<(Cursor | undefined)[]>([]);
  const { data, loading, error, refetch } = useApiData(
    () =>
      principal === null
        ? Promise.resolve(null)
        : towerApi.listMemberTowers(principal.memberId, {
            ...criteria,
            cursorId: cursor?.id,
            cursorValue: cursor?.value ?? undefined,
          }),
    [principal?.memberId, cursor, criteria],
  );
  const selected = data?.data.find((tower) => tower.id === selectedId) ?? data?.data[0];
  const nextCursor: Cursor | null =
    data?.hasNext && data.nextCursorId !== null ? { id: data.nextCursorId, value: data.nextCursorValue } : null;

  function previousPage() {
    setCursor(history[history.length - 1]);
    setHistory(history.slice(0, -1));
    setSelectedId(null);
  }

  const initialLoading = loading && data === null;
  return (
    <main className="flex flex-col gap-6 py-6">
      <div className="flex flex-col items-start justify-between gap-4 sm:flex-row sm:items-end">
        <div className="flex flex-col gap-1">
          <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">내 타워</h1>
          <p className="text-sm text-muted-foreground">기다리는 페이지의 변화를 한곳에서 확인해요.</p>
        </div>
        <Button
          onClick={() => {
            setDialogOpen(true);
          }}
        >
          <Plus data-icon="inline-start" />
          타워 등록
        </Button>
      </div>
      <div className="grid min-w-0 items-start gap-6 @7xl/main:grid-cols-[360px_minmax(0,1fr)]">
        <Card className="@7xl/main:sticky @7xl/main:top-[calc(var(--header-height)+4rem)]">
          <CardHeader className="gap-4">
            <div className="flex items-center justify-between gap-2">
              <CardTitle>타워 목록</CardTitle>
              {data && <Badge variant="secondary">{data.data.length}개</Badge>}
            </div>
            <ListControls
              value={criteria}
              label="타워 이름 접두사 검색"
              onChange={(next) => {
                setCriteria(next);
                setCursor(undefined);
                setHistory([]);
                setSelectedId(null);
              }}
            />
          </CardHeader>
          <CardContent className="flex min-w-0 flex-col gap-1 px-3">
            {initialLoading && (
              <div role="status" className="flex flex-col gap-3 px-1">
                <p className="sr-only">타워 불러오는 중</p>
                <Skeleton className="h-16 w-full" />
                <Skeleton className="h-16 w-full" />
                <Skeleton className="h-16 w-full" />
              </div>
            )}
            {error && (
              <Alert variant="destructive">
                <AlertDescription>
                  {error}
                  <Button variant="outline" size="sm" onClick={refetch}>
                    재시도
                  </Button>
                </AlertDescription>
              </Alert>
            )}
            {!error &&
              data &&
              (data.data.length === 0 ? (
                <Empty className="min-h-48 px-2">
                  <EmptyHeader>
                    <EmptyMedia variant="icon">
                      <Radar />
                    </EmptyMedia>
                    <EmptyTitle>{criteria.query ? "검색 결과가 없어요" : "첫 번째 타워를 만들어보세요"}</EmptyTitle>
                    <EmptyDescription>
                      {criteria.query
                        ? "다른 이름으로 검색해 보세요."
                        : "변화를 기다리는 페이지를 등록하면 대신 지켜볼게요."}
                    </EmptyDescription>
                  </EmptyHeader>
                  {!criteria.query && (
                    <Button
                      size="sm"
                      onClick={() => {
                        setDialogOpen(true);
                      }}
                    >
                      <Plus data-icon="inline-start" />
                      타워 등록
                    </Button>
                  )}
                </Empty>
              ) : (
                data.data.map((tower) => (
                  <TowerListItem
                    key={tower.id}
                    tower={tower}
                    selected={selected?.id === tower.id}
                    onClick={() => {
                      setSelectedId(tower.id);
                    }}
                  />
                ))
              ))}
          </CardContent>
          <CardFooter>
            <nav aria-label="타워 목록 페이지" className="flex w-full items-center justify-between gap-2">
              <p className="text-xs text-muted-foreground tabular-nums">{history.length + 1} 페이지</p>
              <div className="flex items-center gap-1">
                {history.length > 0 && (
                  <Button variant="outline" size="icon-sm" aria-label="이전" disabled={loading} onClick={previousPage}>
                    <ArrowLeft />
                  </Button>
                )}
                {nextCursor !== null && (
                  <Button
                    variant="outline"
                    size="icon-sm"
                    aria-label="다음"
                    disabled={loading || Boolean(error)}
                    onClick={() => {
                      setHistory([...history, cursor]);
                      setCursor(nextCursor);
                      setSelectedId(null);
                    }}
                  >
                    <ArrowRight />
                  </Button>
                )}
              </div>
            </nav>
          </CardFooter>
        </Card>
        <div className="min-w-0">
          {initialLoading && <Skeleton className="h-96 w-full" />}
          {!error && selected && (
            <TowerDetailPanel
              key={selected.id}
              tower={selected}
              headingLevel={2}
              onChanged={refetch}
              onDeleted={() => {
                setSelectedId(null);
                refetch();
              }}
            />
          )}
        </div>
      </div>
      {dialogOpen && (
        <CreateTowerDialog
          open
          onClose={() => {
            setDialogOpen(false);
          }}
          onSubmit={async (payload) => {
            await towerApi.createTower(payload);
            setCursor(undefined);
            setHistory([]);
            refetch();
          }}
        />
      )}
    </main>
  );
}
