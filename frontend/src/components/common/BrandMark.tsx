import { cn } from "@/lib/utils";

interface BrandMarkProps {
  className?: string;
  compact?: boolean;
}

export function BrandMark({ className, compact = false }: BrandMarkProps) {
  return (
    <div className={cn("inline-flex items-center gap-2.5", className)}>
      <div className="flex h-7 w-7 items-center justify-center rounded-md border border-white/12 bg-zinc-900 shadow-[inset_0_1px_0_0_rgba(255,255,255,0.08)]">
        <svg
          width="15"
          height="15"
          viewBox="0 0 16 16"
          fill="none"
          aria-hidden="true"
          className="text-zinc-100"
        >
          <rect x="2" y="2.5" width="4" height="11" rx="1" fill="currentColor" />
          <rect x="10" y="2.5" width="4" height="4.5" rx="1" fill="currentColor" fillOpacity="0.65" />
          <rect x="10" y="9" width="4" height="4.5" rx="1" fill="currentColor" />
          <rect x="7" y="6.75" width="2" height="2.5" rx="0.5" fill="currentColor" fillOpacity="0.4" />
        </svg>
      </div>
      {!compact && (
        <span className="text-[15px] font-semibold tracking-[-0.02em] text-zinc-100">
          IntelliHire
        </span>
      )}
    </div>
  );
}
