"use client";

import { useId, type KeyboardEvent } from "react";
import { Plus, X } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Field, FieldDescription, FieldLabel } from "@/components/ui/field";
import { InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput } from "@/components/ui/input-group";
import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";
import type { PresenceChange, TowerDetectionInput } from "@/types/tower";
import { isConditionComplete } from "@/lib/tower";

const PRESENCE_CHANGE_LABELS: Record<PresenceChange, string> = { APPEAR: "나타날 때", DISAPPEAR: "사라질 때" };

export function KeywordFields({
  value,
  onChange,
}: {
  readonly value: TowerDetectionInput;
  readonly onChange: (detection: TowerDetectionInput) => void;
}) {
  const id = useId();
  const { conditions, pendingCondition } = value;

  function addPendingCondition() {
    if (!isConditionComplete(pendingCondition)) return;
    onChange({
      ...value,
      conditions: [...conditions, pendingCondition],
      pendingCondition: { ...pendingCondition, keyword: "" },
    });
  }
  function addOnEnter(event: KeyboardEvent) {
    if (event.key !== "Enter" || event.nativeEvent.isComposing) return;
    event.preventDefault();
    addPendingCondition();
  }

  return (
    <Field>
      <FieldLabel htmlFor={`${id}-keyword`}>키워드</FieldLabel>
      <div className="flex gap-2">
        <InputGroup>
          <InputGroupInput
            id={`${id}-keyword`}
            value={pendingCondition.keyword}
            placeholder="예: 재입고"
            onKeyDown={addOnEnter}
            onChange={(event) => {
              onChange({ ...value, pendingCondition: { ...pendingCondition, keyword: event.target.value } });
            }}
          />
          <InputGroupAddon align="inline-end">
            <InputGroupButton size="icon-xs" aria-label="키워드 추가" onClick={addPendingCondition}>
              <Plus />
            </InputGroupButton>
          </InputGroupAddon>
        </InputGroup>
        <ToggleGroup
          aria-label="알림을 받을 때"
          variant="outline"
          spacing={0}
          value={[pendingCondition.satisfiedWhen]}
          onValueChange={([satisfiedWhen]) => {
            if (satisfiedWhen === "APPEAR" || satisfiedWhen === "DISAPPEAR")
              onChange({ ...value, pendingCondition: { ...pendingCondition, satisfiedWhen } });
          }}
        >
          <ToggleGroupItem value="APPEAR">{PRESENCE_CHANGE_LABELS.APPEAR}</ToggleGroupItem>
          <ToggleGroupItem value="DISAPPEAR">{PRESENCE_CHANGE_LABELS.DISAPPEAR}</ToggleGroupItem>
        </ToggleGroup>
      </div>
      <ul
        aria-label="추가한 키워드"
        className="flex h-20 flex-wrap content-start gap-1.5 overflow-y-auto rounded-lg border p-2"
      >
        {conditions.length === 0 && <li className="text-xs text-muted-foreground">추가한 키워드가 없어요.</li>}
        {conditions.map((condition, index) => (
          <li key={index} className="max-w-full">
            <Badge variant="secondary" className="h-7 max-w-full pr-0.5">
              <span className="truncate">{condition.keyword}</span>
              <span className="text-muted-foreground">{PRESENCE_CHANGE_LABELS[condition.satisfiedWhen]}</span>
              <Button
                variant="ghost"
                size="icon-xs"
                aria-label={`${condition.keyword} 삭제`}
                onClick={() => {
                  onChange({ ...value, conditions: conditions.filter((_, otherIndex) => otherIndex !== index) });
                }}
              >
                <X />
              </Button>
            </Badge>
          </li>
        ))}
      </ul>
      <FieldDescription>Enter 나 + 를 눌러 여러 개를 추가할 수 있어요.</FieldDescription>
    </Field>
  );
}
