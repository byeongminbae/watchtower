"use client";

import { useEffect, useState } from "react";
import { TowerDetailView } from "@/components/tower/tower-detail-panel";
import type { UseApiDataResult } from "@/hooks/use-api-data";
import type { Tower, TowerCondition } from "@/types/tower";
import { initialPreviewOf, nextPreviewOf, type Preview } from "./preview-timeline";

const NEW_CHANGE_INTERVAL_MILLIS = 2_000;
const PREVIEW_TOWER: Tower = {
  id: 0,
  name: "서울대학교 학사 공지",
  url: "https://snu.ac.kr",
  faviconUrl: null,
  status: "READY",
  fetchInterval: "PT5M",
  includeInStat: true,
  detectTextChange: true,
  detectImageChange: false,
  ignoreDateTime: true,
  detectionAreaSelector: null,
  lastFetchedAt: null,
  lastCrawlerResultCode: "FETCHED",
  lastNotifiedAt: null,
  latestAiSummary: null,
};
const PREVIEW_CONDITIONS: TowerCondition[] = [];

function towerOf(preview: Preview): Tower {
  const latestSnapshot = preview.snapshots.reduce((latest, snapshot) =>
    snapshot.detectedAt > latest.detectedAt ? snapshot : latest,
  );
  const latestNotifiedAt = preview.snapshots.reduce<string | null>(
    (latest, { notifiedAt }) => (notifiedAt !== null && (latest === null || notifiedAt > latest) ? notifiedAt : latest),
    null,
  );
  return {
    ...PREVIEW_TOWER,
    lastFetchedAt: latestSnapshot.detectedAt,
    lastNotifiedAt: latestNotifiedAt,
    latestAiSummary: latestSnapshot.aiDiffSummary,
  };
}

function loadedResultOf<T>(data: T): UseApiDataResult<T> {
  return { data, loading: false, error: null, refetch: () => undefined };
}

export function TowerDetailPreview() {
  const [preview, setPreview] = useState(() => initialPreviewOf(Date.now()));

  useEffect(() => {
    const timer = window.setInterval(() => {
      setPreview((current) => nextPreviewOf(current, Date.now()));
    }, NEW_CHANGE_INTERVAL_MILLIS);
    return () => {
      window.clearInterval(timer);
    };
  }, []);

  return (
    <div className="flex min-w-0 flex-col gap-2">
      <div
        inert
        className="h-[80rem] overflow-hidden rounded-2xl bg-muted/40 p-3 ring-1 ring-foreground/10 mask-b-from-92% md:h-[59rem] [&_ol>li:nth-child(4)]:mask-b-from-0% [&_ol>li:nth-child(n+5)]:hidden"
      >
        <TowerDetailView
          tower={towerOf(preview)}
          conditions={loadedResultOf(PREVIEW_CONDITIONS)}
          snapshots={loadedResultOf(preview.snapshots)}
          headingLevel={2}
        />
      </div>
    </div>
  );
}
