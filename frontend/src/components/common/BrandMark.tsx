import { cn } from "@/lib/utils";

interface BrandMarkProps {
  className?: string;
  compact?: boolean;
}

export function BrandMark({ className, compact = false }: BrandMarkProps) {
  return (
    <div className={cn("inline-flex items-center gap-2.5", className)}>
      <div className="flex h-7 w-7 items-center justify-center rounded-md border border-border bg-secondary text-xs font-semibold tracking-tight text-foreground">
        IH
      </div>
      {!compact && (
        <span className="text-sm font-semibold tracking-tight text-foreground">
          IntelliHire
        </span>
      )}
    </div>
  );
}
