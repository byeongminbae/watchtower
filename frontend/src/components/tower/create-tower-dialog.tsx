"use client";

import React from "react";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Field, FieldDescription, FieldGroup, FieldLabel } from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { Separator } from "@/components/ui/separator";
import { Switch } from "@/components/ui/switch";
import type { CreateTowerRequest } from "@/lib/api/tower";
import type { TowerDetectionInput } from "@/types/tower";
import { ApiError } from "@/lib/api/errors";
import { EMPTY_CONDITION, isDetectionValid, MAX_TOWER_NAME_LENGTH, toDetectionRequest } from "@/lib/tower";
import { DetectionFields } from "./detection-fields";

export function CreateTowerDialog({
  open,
  onClose,
  onSubmit,
}: {
  readonly open: boolean;
  readonly onClose: () => void;
  readonly onSubmit: (payload: CreateTowerRequest) => Promise<void>;
}) {
  const id = React.useId();
  const [name, setName] = React.useState("");
  const [url, setUrl] = React.useState("");
  const [detection, setDetection] = React.useState<TowerDetectionInput>({
    textDetection: "ALL",
    detectImageChange: false,
    ignoreDateTime: false,
    detectionAreaSelector: null,
    conditions: [],
    pendingCondition: EMPTY_CONDITION,
  });
  const [minutes, setMinutes] = React.useState(5);
  const [includeInStat, setIncludeInStat] = React.useState(true);
  const [submitting, setSubmitting] = React.useState(false);
  const [error, setError] = React.useState<string | null>(null);
  const valid =
    name.trim().length > 0 &&
    name.length <= 255 &&
    /^https?:\/\//i.test(url) &&
    minutes >= 5 &&
    minutes <= 1440 &&
    minutes % 5 === 0 &&
    isDetectionValid(detection);
  const close = () => {
    if (!submitting) onClose();
  };
  async function submit(event: React.SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!valid || submitting) return;
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit({
        name,
        url,
        fetchInterval: `PT${String(minutes)}M`,
        includeInStat,
        ...toDetectionRequest(detection),
      });
      onClose();
    } catch (reason) {
      if (!(reason instanceof Error)) throw reason;
      setError(reason instanceof ApiError ? reason.message : "타워 등록에 실패했어요.");
    } finally {
      setSubmitting(false);
    }
  }
  return (
    <Dialog
      open={open}
      onOpenChange={(nextOpen) => {
        if (!nextOpen) close();
      }}
    >
      <DialogContent className="sm:max-w-lg" showCloseButton={!submitting}>
        <form
          onSubmit={(event) => {
            void submit(event);
          }}
          className="flex min-w-0 flex-col gap-6"
        >
          <DialogHeader>
            <DialogTitle>새 타워 등록</DialogTitle>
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
                onChange={(event) => {
                  setName(event.target.value);
                }}
                placeholder="예: 채용 공고"
                maxLength={MAX_TOWER_NAME_LENGTH}
              />
            </Field>
            <Field>
              <FieldLabel htmlFor={`${id}-url`}>감시할 URL</FieldLabel>
              <Input
                id={`${id}-url`}
                type="url"
                required
                value={url}
                onChange={(event) => {
                  setUrl(event.target.value);
                }}
                placeholder="https://example.com"
              />
            </Field>
            <Separator />
            <DetectionFields value={detection} onChange={setDetection} />
            <Separator />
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
              <FieldDescription>5분부터 24시간까지, 5분 단위로 설정해요.</FieldDescription>
            </Field>
          </FieldGroup>
          <DialogFooter className="flex-row items-center">
            <Field orientation="horizontal">
              <Switch id={`${id}-statistics`} checked={includeInStat} onCheckedChange={setIncludeInStat} />
              <FieldLabel htmlFor={`${id}-statistics`}>인기 URL 통계에 포함</FieldLabel>
            </Field>
            <Button variant="outline" onClick={close} disabled={submitting}>
              취소
            </Button>
            <Button type="submit" disabled={!valid || submitting}>
              {submitting ? "등록 중" : "등록"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
