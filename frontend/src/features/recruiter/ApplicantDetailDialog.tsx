import { useQuery } from "@tanstack/react-query";
import { FileText, Loader2 } from "lucide-react";
import { Link } from "react-router-dom";
import { extractApiErrorMessage } from "@/api/client";
import { recruiterApi } from "@/api/recruiter";
import { EmptyState } from "@/components/common/EmptyState";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Separator } from "@/components/ui/separator";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { formatShortDate } from "@/lib/utils";
import type { CandidateResponseDTO } from "@/types/dashboard";

interface ApplicantDetailDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  applicationId?: number | null;
  candidate?: CandidateResponseDTO | null;
  jobId?: number | null;
}

function formatBytes(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) {
    return "0 B";
  }
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`;
  }
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export function ApplicantDetailDialog({
  open,
  onOpenChange,
  applicationId,
  candidate: directCandidate,
  jobId,
}: ApplicantDetailDialogProps) {
  const applicantQuery = useQuery({
    queryKey: ["applicant-candidate-details", applicationId],
    queryFn: () => recruiterApi.getApplicantCandidateDetails(applicationId!),
    enabled: open && Boolean(applicationId) && !directCandidate,
  });

  const candidateResumesQuery = useQuery({
    queryKey: ["candidate-resumes", directCandidate?.id],
    queryFn: () => recruiterApi.getCandidateResumes(directCandidate!.id),
    enabled: open && Boolean(directCandidate?.id) && !directCandidate?.resumes,
  });

  const candidate = directCandidate ?? applicantQuery.data ?? null;
  const resumes = candidate?.resumes ?? candidateResumesQuery.data ?? [];
  const isLoading = applicantQuery.isLoading || candidateResumesQuery.isLoading;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-2xl">
        <DialogHeader>
          <DialogTitle>
            {candidate ? candidate.fullName : "Applicant Profile & Resumes"}
          </DialogTitle>
          <DialogDescription>
            {candidate
              ? `${candidate.email}${candidate.currentDesignation ? ` · ${candidate.currentDesignation}` : ""}`
              : "Inspect candidate background and linked resume documents."}
          </DialogDescription>
        </DialogHeader>

        {isLoading ? (
          <div className="flex items-center justify-center gap-2 py-10 text-sm text-muted-foreground">
            <Loader2 className="h-4 w-4 animate-spin" />
            Loading candidate profile...
          </div>
        ) : applicantQuery.isError ? (
          <div
            role="alert"
            className="rounded-md border border-red-900/70 bg-red-950/40 px-3 py-2.5 text-sm text-red-200"
          >
            {extractApiErrorMessage(applicantQuery.error, "Unable to load applicant details")}
          </div>
        ) : candidate ? (
          <div className="space-y-5">
            <div className="grid gap-3 rounded-md border border-border bg-[#0d1016] p-4 text-sm sm:grid-cols-2">
              <div>
                <p className="text-xs text-muted-foreground">Phone</p>
                <p className="mt-0.5 font-medium text-foreground">
                  {candidate.phone || "Not provided"}
                </p>
              </div>
              <div>
                <p className="text-xs text-muted-foreground">Location</p>
                <p className="mt-0.5 font-medium text-foreground">
                  {candidate.location || "Not provided"}
                </p>
              </div>
              <div>
                <p className="text-xs text-muted-foreground">Experience</p>
                <p className="mt-0.5 font-medium text-foreground">
                  {candidate.experience || "Not provided"}
                </p>
              </div>
              <div>
                <p className="text-xs text-muted-foreground">Education</p>
                <p className="mt-0.5 font-medium text-foreground">
                  {candidate.education || "Not provided"}
                </p>
              </div>
            </div>

            <Separator />

            <div className="space-y-2.5">
              <div className="flex items-center justify-between">
                <h4 className="text-sm font-semibold text-foreground">
                  Linked Resumes ({resumes.length})
                </h4>
                <span className="text-xs text-muted-foreground">
                  Member since {formatShortDate(candidate.createdAt)}
                </span>
              </div>

              {resumes.length === 0 ? (
                <EmptyState
                  icon={FileText}
                  title="No resumes linked"
                  description="This candidate has not linked any resume files yet."
                />
              ) : (
                <div className="rounded-md border border-border">
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>File Name</TableHead>
                        <TableHead>Size</TableHead>
                        <TableHead>Status</TableHead>
                        <TableHead className="text-right">Matching</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {resumes.map((resume) => {
                        const matchUrl = jobId
                          ? `/recruiter/matching?resumeId=${resume.id}&jobId=${jobId}`
                          : `/recruiter/matching?resumeId=${resume.id}`;
                        return (
                          <TableRow key={resume.id}>
                            <TableCell>
                              <div className="font-medium text-foreground">
                                {resume.originalFileName}
                              </div>
                              <div className="text-xs text-muted-foreground">
                                Resume #{resume.id} · {formatShortDate(resume.uploadedAt)}
                              </div>
                            </TableCell>
                            <TableCell className="text-xs text-muted-foreground tabular-nums">
                              {formatBytes(resume.fileSize)}
                            </TableCell>
                            <TableCell>
                              <Badge variant={resume.textExtracted ? "success" : "secondary"}>
                                {resume.textExtracted ? "Parsed" : "Raw"}
                              </Badge>
                            </TableCell>
                            <TableCell className="text-right">
                              <Button asChild variant="outline" size="sm">
                                <Link to={matchUrl} onClick={() => onOpenChange(false)}>
                                  Evaluate
                                </Link>
                              </Button>
                            </TableCell>
                          </TableRow>
                        );
                      })}
                    </TableBody>
                  </Table>
                </div>
              )}
            </div>
          </div>
        ) : null}
      </DialogContent>
    </Dialog>
  );
}
