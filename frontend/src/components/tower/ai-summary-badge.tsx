import { Sparkles } from "lucide-react";
import { Badge } from "@/components/ui/badge";

export function AiSummaryBadge() {
  return (
    <Badge>
      <Sparkles data-icon="inline-start" />
      AI 요약
    </Badge>
  );
}
