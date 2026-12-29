import type { ReactNode } from "react";
import type { LucideIcon } from "lucide-react";
import { cn } from "@/lib/utils";

interface EmptyStateProps {
  icon: LucideIcon;
  title: string;
  description: string;
  action?: ReactNode;
  className?: string;
}

export function EmptyState({
  icon: Icon,
  title,
  description,
  action,
  className,
}: EmptyStateProps) {
  return (
    <div
      className={cn(
        "flex flex-col items-center justify-center rounded-lg border border-dashed border-border/90 bg-white/[0.015] px-6 py-10 text-center",
        className
      )}
    >
      <div className="mb-3 rounded-md border border-border bg-secondary/70 p-2 text-zinc-400">
        <Icon className="h-4 w-4" />
      </div>
      <h3 className="text-sm font-medium text-zinc-100">{title}</h3>
      <p className="mt-1 max-w-md text-xs leading-relaxed text-zinc-400">{description}</p>
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}
