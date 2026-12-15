import type { TowerSnapshot } from "@/types/tower";

const MINUTE_MS = 60_000;
const HOUR_MS = 60 * MINUTE_MS;
const RETENTION_MS = 7 * 24 * HOUR_MS;
const LIVE_SPAN_MS = 4 * HOUR_MS;
const SEED_SLOT_COUNT = 10;
const MAX_CHANGES_PER_SEED_SLOT = 5;
const LIVE_CHANGE_COUNT = 10;
const AI_SUMMARIES = [
  "2027학년도 1학기 수강신청 일정이 새로 올라왔어요.",
  "조기졸업 신청 기간이 12월 5일까지로 늘었어요.",
  "겨울 계절학기 폐강 과목 목록이 추가됐어요.",
  "국가장학금 2차 신청 안내가 새로 올라왔어요.",
  "기말고사 시간표 일부가 바뀌었어요.",
  "졸업논문 제출 마감 공지가 추가됐어요.",
  "교내 근로장학생 모집 공고가 새로 올라왔어요.",
  "휴학 신청 마감일 안내가 수정됐어요.",
] as const;
export interface Preview {
  readonly seedSnapshots: TowerSnapshot[];
  readonly snapshots: TowerSnapshot[];
  readonly upcomingDetectedTimes: number[];
}

function randomTimesBetween(count: number, from: number, to: number): number[] {
  return Array.from({ length: count }, () => from + Math.random() * (to - from)).sort((left, right) => left - right);
}

function previewSnapshotOf(id: number, detectedTime: number): TowerSnapshot {
  return {
    id,
    detectedAt: new Date(detectedTime).toISOString(),
    hasHighlightedScreenshot: false,
    hasPreviousHighlightedScreenshot: false,
    hasChangeOutsideScreenshot: false,
    hasDifferentText: true,
    hasDifferentImage: id % 4 === 0,
    aiDiffSummary: AI_SUMMARIES[id % AI_SUMMARIES.length] ?? null,
    notifiedAt: id % 3 === 0 ? null : new Date(detectedTime).toISOString(),
  };
}

export function nextPreviewOf(preview: Preview, now: number): Preview {
  const current: Preview =
    preview.upcomingDetectedTimes.length > 0
      ? preview
      : {
          seedSnapshots: preview.seedSnapshots,
          snapshots: preview.seedSnapshots,
          upcomingDetectedTimes: randomTimesBetween(LIVE_CHANGE_COUNT, now - LIVE_SPAN_MS, now),
        };
  const [detectedTime, ...upcomingDetectedTimes] = current.upcomingDetectedTimes;
  if (detectedTime === undefined) {
    return current;
  }
  return {
    ...current,
    snapshots: [...current.snapshots, previewSnapshotOf(current.snapshots.length + 1, detectedTime)],
    upcomingDetectedTimes,
  };
}

export function initialPreviewOf(now: number): Preview {
  const seedSlotTimes = randomTimesBetween(SEED_SLOT_COUNT, now - RETENTION_MS + HOUR_MS, now - LIVE_SPAN_MS - HOUR_MS);
  const seedTimes = seedSlotTimes.flatMap((slotTime) => {
    const slotStartTime = new Date(slotTime).setMinutes(0, 0, 0);
    return randomTimesBetween(
      Math.ceil(Math.random() * MAX_CHANGES_PER_SEED_SLOT),
      slotStartTime,
      slotStartTime + HOUR_MS,
    );
  });
  const seedSnapshots = seedTimes.map((time, index) => previewSnapshotOf(index + 1, time));
  return nextPreviewOf({ seedSnapshots, snapshots: seedSnapshots, upcomingDetectedTimes: [] }, now);
}
