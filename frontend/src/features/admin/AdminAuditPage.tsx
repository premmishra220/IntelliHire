import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { FileSearch, Loader2, RefreshCw } from "lucide-react";
import { adminApi } from "@/api/admin";
import { extractApiErrorMessage } from "@/api/client";
import { EmptyState } from "@/components/common/EmptyState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationControls } from "@/components/common/PaginationControls";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { formatShortDate } from "@/lib/utils";
import type { AuditAction, AuditLogResponseDTO } from "@/types/admin";

const AUDIT_ACTIONS: AuditAction[] = [
  "USER_REGISTERED",
  "USER_LOGIN_SUCCESS",
  "EMAIL_VERIFIED",
  "RESUME_UPLOADED",
  "RESUME_DELETED",
  "RESUME_AI_ANALYZED",
  "JOB_CREATED",
  "JOB_UPDATED",
  "JOB_DELETED",
  "JOB_STATUS_CHANGED",
  "APPLICATION_SUBMITTED",
  "APPLICATION_STATUS_CHANGED",
  "APPLICATION_DELETED",
  "CANDIDATE_PROFILE_UPDATED",
  "RECRUITER_PROFILE_UPDATED",
  "ADMIN_USER_STATUS_CHANGED",
  "ADMIN_USER_ROLE_CHANGED",
  "ADMIN_JOB_STATUS_CHANGED",
  "INTERVIEW_QUESTIONS_GENERATED",
];

function toIsoDateTime(value: string): string | undefined {
  if (!value) {
    return undefined;
  }
  return value.length === 16 ? `${value}:00` : value;
}

export function AdminAuditPage() {
  const [keyword, setKeyword] = useState("");
  const [actionFilter, setActionFilter] = useState<"ALL" | AuditAction>("ALL");
  const [entityType, setEntityType] = useState("");
  const [startDate, setStartDate] = useState("");
  const [endDate, setEndDate] = useState("");
  const [sortDir, setSortDir] = useState<"desc" | "asc">("desc");
  const [page, setPage] = useState(0);
  const [selectedLog, setSelectedLog] = useState<AuditLogResponseDTO | null>(null);

  const auditQuery = useQuery({
    queryKey: [
      "admin-audit-logs",
      keyword,
      actionFilter,
      entityType,
      startDate,
      endDate,
      sortDir,
      page,
    ],
    queryFn: () =>
      adminApi.getAuditLogs({
        keyword: keyword.trim() || undefined,
        action: actionFilter === "ALL" ? undefined : actionFilter,
        entityType: entityType.trim() || undefined,
        startDate: toIsoDateTime(startDate),
        endDate: toIsoDateTime(endDate),
        sortDir,
        page,
        size: 15,
      }),
  });

  const handleReset = () => {
    setKeyword("");
    setActionFilter("ALL");
    setEntityType("");
    setStartDate("");
    setEndDate("");
    setSortDir("desc");
    setPage(0);
  };

  const rows = auditQuery.data?.content ?? [];

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Security & Compliance"
        title="Audit Trail"
        description="Read-only activity log across authentication, resumes, jobs, applications, and admin actions."
      />

      {/* Audit Filter Bar */}
      <section className="rounded-lg border border-border bg-card p-4">
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-6">
          <div className="space-y-1.5">
            <Label htmlFor="audit-keyword">Keyword</Label>
            <Input
              id="audit-keyword"
              placeholder="Search email or description"
              value={keyword}
              onChange={(e) => {
                setKeyword(e.target.value);
                setPage(0);
              }}
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="audit-action">Action</Label>
            <select
              id="audit-action"
              value={actionFilter}
              onChange={(e) => {
                setActionFilter(e.target.value as "ALL" | AuditAction);
                setPage(0);
              }}
              className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-2.5 text-xs text-foreground"
            >
              <option value="ALL">All Actions</option>
              {AUDIT_ACTIONS.map((action) => (
                <option key={action} value={action}>
                  {action}
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="audit-entity">Entity Type</Label>
            <Input
              id="audit-entity"
              placeholder="e.g. User, JobDescription"
              value={entityType}
              onChange={(e) => {
                setEntityType(e.target.value);
                setPage(0);
              }}
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="audit-start">From</Label>
            <Input
              id="audit-start"
              type="datetime-local"
              value={startDate}
              onChange={(e) => {
                setStartDate(e.target.value);
                setPage(0);
              }}
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="audit-end">To</Label>
            <Input
              id="audit-end"
              type="datetime-local"
              value={endDate}
              onChange={(e) => {
                setEndDate(e.target.value);
                setPage(0);
              }}
            />
          </div>

          <div className="flex items-end gap-2">
            <select
              aria-label="Audit sort order"
              value={sortDir}
              onChange={(e) => {
                setSortDir(e.target.value as "desc" | "asc");
                setPage(0);
              }}
              className="h-9 flex-1 rounded-md border border-input bg-[#0d1016] px-2 text-xs text-foreground"
            >
              <option value="desc">Newest First</option>
              <option value="asc">Oldest First</option>
            </select>
            <Button type="button" variant="outline" size="sm" onClick={handleReset}>
              Reset
            </Button>
          </div>
        </div>
      </section>

      {/* Immutable Audit Table */}
      <section className="rounded-lg border border-border bg-card">
        {auditQuery.isLoading ? (
          <div className="flex items-center justify-center gap-2 p-8 text-sm text-muted-foreground">
            <Loader2 className="h-4 w-4 animate-spin" />
            Loading audit trail...
          </div>
        ) : auditQuery.isError ? (
          <div className="p-6">
            <EmptyState
              icon={RefreshCw}
              title="Unable to load audit logs"
              description={extractApiErrorMessage(auditQuery.error)}
              action={
                <Button variant="outline" onClick={() => auditQuery.refetch()}>
                  <RefreshCw className="h-4 w-4" />
                  Retry
                </Button>
              }
            />
          </div>
        ) : rows.length === 0 ? (
          <div className="p-6">
            <EmptyState
              icon={FileSearch}
              title="No audit events found"
              description="No recorded platform audit entries match your current filter criteria."
            />
          </div>
        ) : (
          <>
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Timestamp</TableHead>
                  <TableHead>Actor</TableHead>
                  <TableHead>Action</TableHead>
                  <TableHead>Entity</TableHead>
                  <TableHead>Description</TableHead>
                  <TableHead className="text-right">Details</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {rows.map((log) => (
                  <TableRow key={log.id}>
                    <TableCell className="text-xs text-muted-foreground tabular-nums">
                      {formatShortDate(log.createdAt)}
                    </TableCell>
                    <TableCell>
                      <div className="text-sm font-medium text-foreground">
                        {log.userEmail || "System"}
                      </div>
                      <div className="text-xs text-muted-foreground">{log.userRole || "—"}</div>
                    </TableCell>
                    <TableCell>
                      <Badge variant="outline" className="font-mono text-xs">
                        {log.action}
                      </Badge>
                    </TableCell>
                    <TableCell className="text-xs text-muted-foreground">
                      {log.entityType || "—"}
                      {log.entityId ? ` #${log.entityId}` : ""}
                    </TableCell>
                    <TableCell className="max-w-md truncate text-xs text-muted-foreground">
                      {log.description}
                    </TableCell>
                    <TableCell className="text-right">
                      <Button
                        variant="outline"
                        size="sm"
                        onClick={() => setSelectedLog(log)}
                      >
                        Inspect
                      </Button>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            {auditQuery.data && (
              <PaginationControls
                page={auditQuery.data.page}
                totalPages={auditQuery.data.totalPages}
                totalElements={auditQuery.data.totalElements}
                onPageChange={setPage}
              />
            )}
          </>
        )}
      </section>

      <Dialog open={selectedLog !== null} onOpenChange={(o) => !o && setSelectedLog(null)}>
        <DialogContent className="max-w-lg">
          <DialogHeader>
            <DialogTitle>Audit Event #{selectedLog?.id}</DialogTitle>
            <DialogDescription>{selectedLog?.action}</DialogDescription>
          </DialogHeader>
          {selectedLog && (
            <div className="space-y-3 text-sm">
              <div className="grid gap-3 rounded-md border border-border bg-[#0d1016] p-4 sm:grid-cols-2">
                <div>
                  <p className="text-xs text-muted-foreground">Actor Email</p>
                  <p className="mt-0.5 font-medium text-foreground">
                    {selectedLog.userEmail || "System"}
                  </p>
                </div>
                <div>
                  <p className="text-xs text-muted-foreground">Actor Role</p>
                  <p className="mt-0.5 font-medium text-foreground">
                    {selectedLog.userRole || "—"}
                  </p>
                </div>
                <div>
                  <p className="text-xs text-muted-foreground">Target Entity</p>
                  <p className="mt-0.5 font-mono text-xs text-foreground">
                    {selectedLog.entityType || "—"}
                    {selectedLog.entityId ? ` #${selectedLog.entityId}` : ""}
                  </p>
                </div>
                <div>
                  <p className="text-xs text-muted-foreground">IP Address</p>
                  <p className="mt-0.5 font-mono text-xs text-foreground">
                    {selectedLog.ipAddress || "Unavailable"}
                  </p>
                </div>
              </div>
              <div>
                <p className="text-xs text-muted-foreground">Description</p>
                <p className="mt-1 rounded-md border border-border bg-[#0d1016] p-3 text-sm text-foreground">
                  {selectedLog.description}
                </p>
              </div>
            </div>
          )}
        </DialogContent>
      </Dialog>
    </div>
  );
}
