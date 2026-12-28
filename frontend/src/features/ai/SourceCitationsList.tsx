import { Briefcase, FileText } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import type { AssistantSourceDTO } from "@/types/assistant";

interface SourceCitationsListProps {
  sources: AssistantSourceDTO[];
  compact?: boolean;
}

export function SourceCitationsList({ sources, compact = false }: SourceCitationsListProps) {
  if (!sources || sources.length === 0) {
    return null;
  }

  return (
    <div className="space-y-2 border-t border-border pt-3">
      <p className="text-xs font-medium text-muted-foreground">
        Sources ({sources.length})
      </p>
      <div className={compact ? "grid gap-2 sm:grid-cols-2" : "grid gap-2.5"}>
        {sources.map((src, idx) => {
          const isResume = src.sourceType === "RESUME";
          const Icon = isResume ? FileText : Briefcase;
          const similarityPct = Math.max(0, Math.min(100, src.similarityScore * 100));

          return (
            <div
              key={`${src.sourceType}-${src.sourceId}-${src.chunkIndex}-${idx}`}
              className="rounded-md border border-border bg-[#0d1016] p-3 text-left"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex min-w-0 items-center gap-2">
                  <Icon className="h-3.5 w-3.5 shrink-0 text-muted-foreground" />
                  <span className="truncate text-xs font-medium text-foreground">
                    {src.title}
                  </span>
                </div>
                <div className="flex items-center gap-1.5">
                  <Badge variant={isResume ? "info" : "default"}>
                    {src.sourceType} #{src.sourceId}
                  </Badge>
                  <Badge variant="secondary" className="font-mono tabular-nums">
                    {similarityPct.toFixed(1)}%
                  </Badge>
                </div>
              </div>
              <p className="mt-1.5 text-xs leading-relaxed text-muted-foreground">
                {src.excerpt}
              </p>
            </div>
          );
        })}
      </div>
    </div>
  );
}
