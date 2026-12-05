"use client";

import React from "react";
import { TriangleAlert } from "lucide-react";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Field, FieldGroup, FieldLabel } from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { Switch } from "@/components/ui/switch";
import type { Tower, TowerCondition, TowerDetectionInput } from "@/types/tower";
import { towerApi } from "@/lib/api";
import {
  EMPTY_CONDITION,
  intervalMinutes,
  isDetectionValid,
  MAX_TOWER_NAME_LENGTH,
  textDetectionOf,
  toDetectionRequest,
} from "@/lib/tower";
import { DetectionFields } from "./detection-fields";

export function EditTowerDialog({
  tower,
  conditions,
  onClose,
  onSaved,
}: {
  readonly tower: Tower;
  readonly conditions: readonly TowerCondition[];
  readonly onClose: () => void;
  readonly onSaved: () => void;
}) {
  const id = React.useId();
  const [name, setName] = React.useState(tower.name);
  const [minutes, setMinutes] = React.useState(intervalMinutes(tower.fetchInterval));
  const [included, setIncluded] = React.useState(tower.includeInStat);
  const [detection, setDetection] = React.useState<TowerDetectionInput>({
    textDetection: textDetectionOf(tower, conditions.length),
    detectImageChange: tower.detectImageChange,
    ignoreDateTime: tower.ignoreDateTime,
    detectionAreaSelector: tower.detectionAreaSelector,
    conditions: conditions.map(({ type, keyword, satisfiedWhen }) => ({ type, keyword, satisfiedWhen })),
    pendingCondition: EMPTY_CONDITION,
  });
  const [busy, setBusy] = React.useState(false);
  const [error, setError] = React.useState<string | null>(null);
  const deletesConditions = detection.textDetection !== "KEYWORD" && conditions.length > 0;
  const valid =
    name.trim().length > 0 &&
    name.length <= 60 &&
    minutes >= 5 &&
    minutes <= 1440 &&
    minutes % 5 === 0 &&
    isDetectionValid(detection);
  async function submit(event: React.SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!valid || busy) return;
    setBusy(true);
    setError(null);
    try {
      await towerApi.updateTower(tower.id, {
        name,
        fetchInterval: `PT${String(minutes)}M`,
        includeInStat: included,
        ...toDetectionRequest(detection),
      });
      onSaved();
    } catch (reason) {
      if (!(reason instanceof Error)) throw reason;
      setError(reason.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <Dialog
      open
      onOpenChange={(nextOpen) => {
        if (!nextOpen && !busy) onClose();
      }}
    >
      <DialogContent className="sm:max-w-lg" showCloseButton={!busy}>
        <form
          onSubmit={(event) => {
            void submit(event);
          }}
          className="flex min-w-0 flex-col gap-6"
        >
          <DialogHeader>
            <DialogTitle>타워 수정</DialogTitle>
          </DialogHeader>
          {error && (
            <Alert variant="destructive">
              <AlertDescription>{error}</AlertDescription>
            </Alert>
          )}
          <FieldGroup>
            <Field>
              <FieldLabel htmlFor={`${id}-name`}>사이트 이름</FieldLabel>
              <Input
                id={`${id}-name`}
                required
                value={name}
                maxLength={MAX_TOWER_NAME_LENGTH}
                onChange={(event) => {
                  setName(event.target.value);
                }}
              />
            </Field>
            <Field>
              <FieldLabel htmlFor={`${id}-interval`}>확인 주기 (분)</FieldLabel>
              <Input
                id={`${id}-interval`}
                type="number"
                required
                min={5}
                max={1440}
                step={5}
                value={minutes}
                onChange={(event) => {
                  setMinutes(Number(event.target.value));
                }}
              />
            </Field>
            <DetectionFields value={detection} onChange={setDetection}>
              {deletesConditions && (
                <Alert variant="destructive">
                  <TriangleAlert />
                  <AlertDescription>저장하면 등록한 키워드 {conditions.length}개가 삭제돼요.</AlertDescription>
                </Alert>
              )}
            </DetectionFields>
          </FieldGroup>
          <DialogFooter className="flex-row items-center">
            <Field orientation="horizontal">
              <Switch id={`${id}-statistics`} checked={included} onCheckedChange={setIncluded} />
              <FieldLabel htmlFor={`${id}-statistics`}>인기 URL 통계에 포함</FieldLabel>
            </Field>
            <Button variant="outline" onClick={onClose} disabled={busy}>
              취소
            </Button>
            <Button type="submit" disabled={!valid || busy}>
              {busy ? "저장 중" : "저장"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
