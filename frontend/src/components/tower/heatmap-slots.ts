import type { TowerSnapshot } from "@/types/tower";

export const RETENTION_DAYS = 7;
const HOURS_PER_DAY = 24;
const WEEKDAY_FORMAT = new Intl.DateTimeFormat("ko-KR", { weekday: "short" });

export function detectedTimeOf(snapshot: TowerSnapshot): number {
  return new Date(snapshot.detectedAt).getTime();
}

export function dayStartOf(time: number): Date {
  const date = new Date(time);
  return new Date(date.getFullYear(), date.getMonth(), date.getDate());
}

export function slotStartOn(dayStart: Date, hour: number): number {
  return new Date(dayStart.getFullYear(), dayStart.getMonth(), dayStart.getDate(), hour).getTime();
}

export function slotStartOf(time: number, hoursPerSlot: number): number {
  const hour = new Date(time).getHours();
  return slotStartOn(dayStartOf(time), hour - (hour % hoursPerSlot));
}

export function slotStartHoursOf(hoursPerSlot: number): number[] {
  return Array.from({ length: HOURS_PER_DAY / hoursPerSlot }, (_, slotIndex) => slotIndex * hoursPerSlot);
}

export function dayStartBefore(dayStart: Date, days: number): Date {
  return new Date(dayStart.getFullYear(), dayStart.getMonth(), dayStart.getDate() - days);
}

export function newestFirstShownDayStartsOf(now: number): Date[] {
  return Array.from({ length: RETENTION_DAYS + 1 }, (_, daysAgo) => dayStartBefore(dayStartOf(now), daysAgo));
}

export function isDetectedOnShownDays(snapshot: TowerSnapshot, todayStartTime: number): boolean {
  const detectedDayStartTime = dayStartOf(detectedTimeOf(snapshot)).getTime();
  const oldestShownDayStartTime = dayStartBefore(new Date(todayStartTime), RETENTION_DAYS).getTime();
  return detectedDayStartTime >= oldestShownDayStartTime && detectedDayStartTime <= todayStartTime;
}

export function dayLabelOf(dayStart: Date, now: number): string {
  if (dayStart.getTime() === dayStartOf(now).getTime()) {
    return "오늘";
  }
  return `${String(dayStart.getMonth() + 1)}/${String(dayStart.getDate())} (${WEEKDAY_FORMAT.format(dayStart)})`;
}

export function slotLabelOf(slotStart: number, hoursPerSlot: number, now: number): string {
  const startHour = new Date(slotStart).getHours();
  const hourRange =
    hoursPerSlot === 1 ? `${String(startHour)}시` : `${String(startHour)}~${String(startHour + hoursPerSlot)}시`;
  return `${dayLabelOf(dayStartOf(slotStart), now)} ${hourRange}`;
}

export function snapshotsBySlotStartOf(
  snapshots: readonly TowerSnapshot[],
  hoursPerSlot: number,
): Map<number, TowerSnapshot[]> {
  const snapshotsBySlotStart = new Map<number, TowerSnapshot[]>();
  const newestFirstSnapshots = [...snapshots].sort((left, right) => detectedTimeOf(right) - detectedTimeOf(left));
  for (const snapshot of newestFirstSnapshots) {
    const slotStart = slotStartOf(detectedTimeOf(snapshot), hoursPerSlot);
    snapshotsBySlotStart.set(slotStart, [...(snapshotsBySlotStart.get(slotStart) ?? []), snapshot]);
  }
  return snapshotsBySlotStart;
}
