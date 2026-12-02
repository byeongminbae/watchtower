"use client";

import { useId } from "react";
import { Field, FieldDescription, FieldGroup, FieldLabel } from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { Switch } from "@/components/ui/switch";
import type { WatchConditionInput } from "@/types/tower";

export default function ConditionFields({ value, onChange }: {
  readonly value: WatchConditionInput;
  readonly onChange: (condition: WatchConditionInput) => void;
}) {
  const id = useId();
  return <FieldGroup>
    <Field><FieldLabel htmlFor={`${id}-keyword`}>키워드</FieldLabel><Input id={`${id}-keyword`} required value={value.keyword} onChange={event => onChange({ ...value, keyword: event.target.value })} />
      <FieldDescription>키워드가 나타나거나 사라져서 알릴 때 바뀐 내용을 AI 가 한 문장으로 요약해 함께 보내 드려요.</FieldDescription></Field>
    <Field orientation="horizontal">
      <Switch id={`${id}-appearance`} checked={value.satisfiedWhen === "APPEAR"} onCheckedChange={checked => onChange({ ...value, satisfiedWhen: checked ? "APPEAR" : "DISAPPEAR" })} />
      <FieldLabel htmlFor={`${id}-appearance`}>{value.satisfiedWhen === "APPEAR" ? "등장할 때 알림" : "사라질 때 알림"}</FieldLabel>
    </Field>
  </FieldGroup>;
}
