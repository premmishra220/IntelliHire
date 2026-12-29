import * as React from "react";
import { cva, type VariantProps } from "class-variance-authority";
import { cn } from "@/lib/utils";

const badgeVariants = cva(
  "inline-flex items-center gap-1 rounded-md border px-2 py-0.5 text-[11px] font-medium transition-colors",
  {
    variants: {
      variant: {
        default: "border-zinc-700/80 bg-zinc-800/80 text-zinc-100",
        secondary: "border-border bg-secondary text-zinc-300",
        outline: "border-border text-zinc-400",
        success: "border-emerald-800/60 bg-emerald-950/50 text-emerald-300",
        warning: "border-amber-800/60 bg-amber-950/50 text-amber-300",
        destructive: "border-red-800/60 bg-red-950/50 text-red-300",
        info: "border-sky-800/60 bg-sky-950/50 text-sky-300",
      },
    },
    defaultVariants: {
      variant: "secondary",
    },
  }
);

export interface BadgeProps
  extends React.HTMLAttributes<HTMLSpanElement>,
    VariantProps<typeof badgeVariants> {}

function Badge({ className, variant, ...props }: BadgeProps) {
  return <span className={cn(badgeVariants({ variant }), className)} {...props} />;
}

export { Badge, badgeVariants };
