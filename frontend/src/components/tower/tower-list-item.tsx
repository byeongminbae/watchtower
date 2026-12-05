"use client";

import { Globe, Sparkles } from "lucide-react";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { Item, ItemActions, ItemContent, ItemDescription, ItemMedia, ItemTitle } from "@/components/ui/item";
import { cn } from "@/lib/utils";
import type { Tower } from "@/types/tower";
import { TowerStatusDot } from "./tower-status-dot";

const URL_SCHEME_PATTERN = /^https?:\/\//;

function AiSummary({ summary }: { readonly summary: string }) {
  const [firstLine, ...restLines] = summary.split("\n");
  return (
    <p className="mt-1 flex gap-1.5 rounded-md bg-muted px-2 py-1.5 text-xs leading-relaxed">
      <Sparkles aria-hidden="true" className="mt-0.5 size-3 shrink-0 text-muted-foreground" />
      <span className="line-clamp-2 min-w-0">
        <span className="sr-only">최근 AI 요약: </span>
        {firstLine}
        {restLines.length > 0 && " …"}
      </span>
    </p>
  );
}

export function TowerListItem({
  tower,
  selected,
  onClick,
}: {
  readonly tower: Tower;
  readonly selected: boolean;
  readonly onClick: () => void;
}) {
  return (
    <Item
      render={<button type="button" aria-pressed={selected} onClick={onClick} />}
      variant={selected ? "outline" : "default"}
      className={cn(
        "cursor-pointer items-start text-left hover:bg-muted/60",
        selected && "bg-background shadow-sm hover:bg-background",
      )}
    >
      <ItemMedia>
        <Avatar size="lg">
          <AvatarImage src={tower.faviconUrl || undefined} alt="" />
          <AvatarFallback>
            <Globe aria-hidden="true" />
          </AvatarFallback>
        </Avatar>
      </ItemMedia>
      <ItemContent className="min-w-0">
        <ItemTitle className="w-full">
          <span className="min-w-0 flex-1 truncate">{tower.name}</span>
        </ItemTitle>
        <ItemDescription className="truncate text-xs" title={tower.url}>
          {tower.url.replace(URL_SCHEME_PATTERN, "")}
        </ItemDescription>
        {tower.latestAiSummary && <AiSummary summary={tower.latestAiSummary} />}
      </ItemContent>
      <ItemActions>
        <TowerStatusDot status={tower.status} />
      </ItemActions>
    </Item>
  );
}
