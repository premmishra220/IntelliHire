import { Badge, type BadgeProps } from "@/components/ui/badge";
import type { ApplicationStatus, Role } from "@/types/api";

type StatusValue = ApplicationStatus | Role | "ACTIVE" | "PAUSED";

const STATUS_VARIANT_MAP: Record<StatusValue, BadgeProps["variant"]> = {
  APPLIED: "info",
  SHORTLISTED: "default",
  INTERVIEW: "warning",
  SELECTED: "success",
  REJECTED: "destructive",
  ADMIN: "destructive",
  RECRUITER: "default",
  CANDIDATE: "info",
  ACTIVE: "success",
  PAUSED: "secondary",
};

interface StatusBadgeProps {
  status: StatusValue;
}

export function StatusBadge({ status }: StatusBadgeProps) {
  return <Badge variant={STATUS_VARIANT_MAP[status] ?? "secondary"}>{status}</Badge>;
}
