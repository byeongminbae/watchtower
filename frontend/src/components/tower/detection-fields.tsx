"use client";

import { useId, type ReactNode } from "react";
import {
  Field,
  FieldContent,
  FieldDescription,
  FieldError,
  FieldLabel,
  FieldSet,
  FieldTitle,
} from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { RadioGroup, RadioGroupItem } from "@/components/ui/radio-group";
import { Switch } from "@/components/ui/switch";
import type { TextDetection, TowerDetectionInput } from "@/types/tower";
import {
  detectsChange,
  isDetectionAreaSelectorValid,
  MAX_DETECTION_AREA_SELECTOR_LENGTH,
  toDetectionAreaSelector,
} from "@/lib/tower";
import { AiSummaryBadge } from "./ai-summary-badge";
import { KeywordFields } from "./keyword-fields";

const TEXT_DETECTION_CHOICES: readonly {
  readonly value: TextDetection;
  readonly title: string;
  readonly description: string;
}[] = [
  { value: "ALL", title: "모든 변화", description: "글자가 하나라도 바뀌면 알려 드려요." },
  { value: "KEYWORD", title: "키워드만", description: "정한 키워드가 나타나거나 사라질 때만 알려 드려요." },
];

export function DetectionFields({
  value,
  onChange,
  children,
}: {
  readonly value: TowerDetectionInput;
  readonly onChange: (detection: TowerDetectionInput) => void;
  readonly children?: ReactNode;
}) {
  const id = useId();
  const selectorValid = isDetectionAreaSelectorValid(value.detectionAreaSelector);
  const detecting = detectsChange(value);
  return (
    <>
      <Field data-invalid={!selectorValid}>
        <FieldLabel htmlFor={`${id}-area`}>감시할 영역 (선택)</FieldLabel>
        <Input
          id={`${id}-area`}
          maxLength={MAX_DETECTION_AREA_SELECTOR_LENGTH}
          value={value.detectionAreaSelector ?? ""}
          placeholder="예: .price, #stock"
          aria-invalid={!selectorValid}
          onChange={(event) => {
            onChange({ ...value, detectionAreaSelector: toDetectionAreaSelector(event.target.value) });
          }}
        />
        <FieldDescription>
          CSS 선택자로 고른 영역 안에서만 변화를 확인해요. 비워 두면 페이지 전체를 확인해요.
        </FieldDescription>
        {!selectorValid && <FieldError>CSS 선택자 형식이 올바르지 않아요. 예시처럼 입력해 주세요.</FieldError>}
      </Field>
      <FieldSet>
        <Field orientation="horizontal">
          <FieldContent>
            <FieldLabel id={`${id}-text-label`} htmlFor={`${id}-text`}>
              알림을 받을 텍스트 변화
              <AiSummaryBadge />
            </FieldLabel>
            <FieldDescription>모든 변화나 키워드 중 하나만 골라 AI 요약과 함께 받아요.</FieldDescription>
          </FieldContent>
          <Switch
            id={`${id}-text`}
            checked={value.textDetection !== "NONE"}
            onCheckedChange={(checked) => {
              onChange({ ...value, textDetection: checked ? "ALL" : "NONE" });
            }}
          />
        </Field>
        {value.textDetection !== "NONE" && (
          <RadioGroup
            aria-labelledby={`${id}-text-label`}
            className="sm:grid-cols-2"
            value={value.textDetection}
            onValueChange={(textDetection: TextDetection) => {
              onChange({ ...value, textDetection });
            }}
          >
            {TEXT_DETECTION_CHOICES.map((choice) => (
              <FieldLabel key={choice.value} htmlFor={`${id}-${choice.value}`}>
                <Field orientation="horizontal">
                  <FieldContent>
                    <FieldTitle>{choice.title}</FieldTitle>
                    <FieldDescription>{choice.description}</FieldDescription>
                  </FieldContent>
                  <RadioGroupItem id={`${id}-${choice.value}`} value={choice.value} />
                </Field>
              </FieldLabel>
            ))}
          </RadioGroup>
        )}
      </FieldSet>
      {value.textDetection === "KEYWORD" && <KeywordFields value={value} onChange={onChange} />}
      {children}
      <Field orientation="horizontal">
        <FieldContent>
          <FieldLabel htmlFor={`${id}-image`}>이미지 변화</FieldLabel>
          <FieldDescription>
            페이지의 이미지가 바뀌면 알려 드려요. 이미지 변화는 AI 가 요약하지 않고, 광고처럼 자주 바뀌는 이미지 때문에
            알림이 갈 수도 있어요.
          </FieldDescription>
        </FieldContent>
        <Switch
          id={`${id}-image`}
          checked={value.detectImageChange}
          onCheckedChange={(checked) => {
            onChange({ ...value, detectImageChange: checked });
          }}
        />
      </Field>
      <Field orientation="horizontal">
        <FieldContent>
          <FieldLabel htmlFor={`${id}-date-time`}>날짜와 시간 표기 무시</FieldLabel>
          <FieldDescription>방문 시각처럼 날짜와 시간만 바뀐 변화는 알리지 않아요.</FieldDescription>
        </FieldContent>
        <Switch
          id={`${id}-date-time`}
          checked={value.ignoreDateTime}
          onCheckedChange={(checked) => {
            onChange({ ...value, ignoreDateTime: checked });
          }}
        />
      </Field>
      {!detecting && <FieldError>텍스트나 이미지 변화 중 하나 이상을 켜 주세요.</FieldError>}
    </>
  );
}
