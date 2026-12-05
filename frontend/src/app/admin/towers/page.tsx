"use client";

import React from "react";
import { CircleAlert, Radar } from "lucide-react";
import { Alert, AlertAction, AlertDescription } from "@/components/ui/alert";
import { Card } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from "@/components/ui/empty";
import { Field, FieldGroup, FieldLabel } from "@/components/ui/field";
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Skeleton } from "@/components/ui/skeleton";
import { TableCell, TableRow } from "@/components/ui/table";
import { adminApi } from "@/lib/api";
import { useApiData } from "@/hooks/use-api-data";
import { formatFetchInterval } from "@/lib/tower";
import type { Tower, TowerStatus } from "@/types/tower";
import { defaultSearch, type SearchCriteria } from "@/types/pagination";
import { ListControls } from "@/components/common/list-controls";
import { ResponsiveTable } from "@/components/common/responsive-table";
import { TowerStatusDot } from "@/components/tower/tower-status-dot";

const statuses = [
  { value: "READY", label: "감시중" },
  { value: "ERROR", label: "확인 실패" },
  { value: "PAUSED", label: "일시정지" },
  { value: "SUSPENDED", label: "관리자 정지" },
];

export default function AdminTowersPage() {
  const [criteria, setCriteria] = React.useState<SearchCriteria>(defaultSearch);
  const [page, setPage] = React.useState(0);
  const [target, setTarget] = React.useState<Tower | null>(null);
  const [status, setStatus] = React.useState<TowerStatus>("READY");
  const [busy, setBusy] = React.useState(false);
  const [actionError, setActionError] = React.useState<string | null>(null);
  const { data, loading, error, refetch } = useApiData(
    () => adminApi.getTowers({ ...criteria, page }),
    [criteria, page],
  );

  async function update() {
    if (target === null || busy) return;
    setBusy(true);
    setActionError(null);
    try {
      await adminApi.updateTowerStatus(target.id, status);
      setTarget(null);
      refetch();
    } catch (failure) {
      if (!(failure instanceof Error)) throw failure;
      setActionError(failure.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="flex flex-col gap-6 py-6">
      <div className="flex flex-col gap-1">
        <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">타워 관리</h1>
        <p className="text-sm text-muted-foreground">등록된 타워를 확인하고 감시 상태를 관리해요.</p>
      </div>
      <Card className="gap-0 py-0">
        <div className="flex flex-col gap-3 border-b p-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="min-w-0 flex-1 sm:max-w-md">
            <ListControls
              value={criteria}
              label="타워 이름 접두사 검색"
              onChange={(next) => {
                setCriteria(next);
                setPage(0);
              }}
            />
          </div>
          {data && (
            <Badge variant="secondary" className="shrink-0">
              전체 {data.totalElements.toLocaleString("ko-KR")}개
            </Badge>
          )}
        </div>
        {loading && data === null && (
          <div role="status" aria-label="타워 불러오는 중" className="flex flex-col gap-3 p-4">
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
          </div>
        )}
        {error && (
          <Alert variant="destructive" className="m-4 w-auto">
            <CircleAlert />
            <AlertDescription>{error}</AlertDescription>
            <AlertAction>
              <Button variant="outline" size="sm" onClick={refetch}>
                재시도
              </Button>
            </AlertAction>
          </Alert>
        )}
        {!error && data && (
          <>
            {data.data.length > 0 ? (
              <ResponsiveTable headings={["이름", "URL", "상태", "확인 주기", "관리"]}>
                {data.data.map((tower) => (
                  <TableRow key={tower.id}>
                    <TableCell data-label="이름">
                      <p className="font-medium">{tower.name}</p>
                    </TableCell>
                    <TableCell data-label="URL">
                      <p className="text-xs text-muted-foreground">{tower.url}</p>
                    </TableCell>
                    <TableCell data-label="상태">
                      <TowerStatusDot status={tower.status} />
                    </TableCell>
                    <TableCell data-label="확인 주기">{formatFetchInterval(tower.fetchInterval)}</TableCell>
                    <TableCell data-label="관리">
                      <Button
                        variant="outline"
                        size="sm"
                        onClick={() => {
                          setStatus(tower.status);
                          setActionError(null);
                          setTarget(tower);
                        }}
                      >
                        상태 변경
                      </Button>
                    </TableCell>
                  </TableRow>
                ))}
              </ResponsiveTable>
            ) : (
              <Empty className="m-4 rounded-xl border border-dashed">
                <EmptyHeader>
                  <EmptyMedia variant="icon">
                    <Radar />
                  </EmptyMedia>
                  <EmptyTitle>조회된 타워가 없어요.</EmptyTitle>
                  <EmptyDescription>다른 이름으로 검색해 보세요.</EmptyDescription>
                </EmptyHeader>
              </Empty>
            )}
            <div className="flex items-center justify-between gap-3 border-t p-4">
              <p className="text-sm tabular-nums text-muted-foreground">
                {data.totalPages === 0 ? 0 : page + 1} / {data.totalPages} 페이지
              </p>
              <div className="flex gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  disabled={page === 0}
                  onClick={() => {
                    setPage(page - 1);
                  }}
                >
                  이전
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={page + 1 >= data.totalPages}
                  onClick={() => {
                    setPage(page + 1);
                  }}
                >
                  다음
                </Button>
              </div>
            </div>
          </>
        )}
      </Card>
      <Dialog
        open={target !== null}
        onOpenChange={(open) => {
          if (!open && !busy) setTarget(null);
        }}
      >
        <DialogContent showCloseButton={!busy}>
          <DialogHeader>
            <DialogTitle>타워 상태 변경</DialogTitle>
            <DialogDescription>{target?.name} 타워의 감시 상태를 변경해요.</DialogDescription>
          </DialogHeader>
          {actionError && (
            <Alert variant="destructive">
              <CircleAlert />
              <AlertDescription>{actionError}</AlertDescription>
            </Alert>
          )}
          <FieldGroup>
            <Field data-disabled={busy}>
              <FieldLabel htmlFor="tower-status">상태</FieldLabel>
              <Select
                items={statuses}
                value={status}
                disabled={busy}
                onValueChange={(value) => {
                  if (value === "READY" || value === "ERROR" || value === "PAUSED" || value === "SUSPENDED")
                    setStatus(value);
                }}
              >
                <SelectTrigger id="tower-status" className="w-full">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectGroup>
                    {statuses.map((item) => (
                      <SelectItem key={item.value} value={item.value}>
                        {item.label}
                      </SelectItem>
                    ))}
                  </SelectGroup>
                </SelectContent>
              </Select>
            </Field>
          </FieldGroup>
          <DialogFooter>
            <Button
              variant="outline"
              disabled={busy}
              onClick={() => {
                setTarget(null);
              }}
            >
              취소
            </Button>
            <Button
              variant={status === "SUSPENDED" ? "destructive" : "default"}
              disabled={busy || status === "RUNNING"}
              onClick={() => void update()}
            >
              {busy ? "변경 중" : "변경"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </main>
  );
}
