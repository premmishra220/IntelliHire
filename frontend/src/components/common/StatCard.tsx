import type { LucideIcon } from "lucide-react";
import { cn } from "@/lib/utils";

interface StatCardProps {
  label: string;
  value: string | number;
  hint?: string;
  icon?: LucideIcon;
  className?: string;
}

export function StatCard({ label, value, hint, icon: Icon, className }: StatCardProps) {
  return (
    <div
      className={cn(
        "surface-card rounded-lg border border-border bg-card px-4 py-3.5 transition-colors hover:border-zinc-700/80",
        className
      )}
    >
      <div className="flex items-center justify-between gap-2">
        <p className="text-xs font-medium text-zinc-400">{label}</p>
        {Icon && <Icon className="h-3.5 w-3.5 text-zinc-500" />}
      </div>
      <p className="mt-2 text-2xl font-semibold tracking-[-0.025em] tabular-nums text-zinc-100">
        {value}
      </p>
      {hint && <p className="mt-1 text-xs text-zinc-500">{hint}</p>}
    </div>
  );
}
