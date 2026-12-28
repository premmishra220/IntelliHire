import { type ChangeEvent, type FormEvent, useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import axios from "axios";
import {
  AlertCircle,
  Briefcase,
  FileText,
  Loader2,
  RefreshCw,
  Trash2,
  Upload,
} from "lucide-react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import { z } from "zod";
import { extractApiErrorMessage } from "@/api/client";
import { dashboardApi } from "@/api/dashboard";
import { EmptyState } from "@/components/common/EmptyState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationControls } from "@/components/common/PaginationControls";
import { StatCard } from "@/components/common/StatCard";
import { StatusBadge } from "@/components/common/StatusBadge";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Skeleton } from "@/components/ui/skeleton";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { formatShortDate } from "@/lib/utils";
import type { ApplicationStatus } from "@/types/api";
import type { ResumeSummaryDTO } from "@/types/dashboard";

const candidateProfileSchema = z.object({
  fullName: z.string().trim().max(150, "Full name must not exceed 150 characters").optional(),
  phone: z
    .string()
    .trim()
    .regex(/^$|^[+0-9()\s-]{7,30}$/, "Phone number format is invalid")
    .optional(),
  location: z.string().trim().max(150, "Location must not exceed 150 characters").optional(),
  experience: z.string().trim().max(100, "Experience must not exceed 100 characters").optional(),
  currentDesignation: z
    .string()
    .trim()
    .max(150, "Current designation must not exceed 150 characters")
    .optional(),
  education: z.string().trim().max(255, "Education must not exceed 255 characters").optional(),
});

type CandidateProfileFormValues = z.infer<typeof candidateProfileSchema>;

const APPLICATION_STATUSES: Array<{ value: "ALL" | ApplicationStatus; label: string }> = [
  { value: "ALL", label: "All Statuses" },
  { value: "APPLIED", label: "Applied" },
  { value: "SHORTLISTED", label: "Shortlisted" },
  { value: "INTERVIEW", label: "Interview" },
  { value: "SELECTED", label: "Selected" },
  { value: "REJECTED", label: "Rejected" },
];

const MAX_RESUME_FILE_SIZE_BYTES = 5 * 1024 * 1024;
const ALLOWED_RESUME_MIME_TYPES = new Set([
  "application/pdf",
  "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
]);

function validateResumeFile(file: File | null): string | null {
  if (!file) {
    return "Please select a PDF or DOCX resume file to upload.";
  }
  if (file.size <= 0) {
    return "The selected file is empty.";
  }
  if (file.size > MAX_RESUME_FILE_SIZE_BYTES) {
    return "File size exceeds the 5 MB maximum limit.";
  }
  const lowerName = file.name.trim().toLowerCase();
  const hasAllowedExtension = lowerName.endsWith(".pdf") || lowerName.endsWith(".docx");
  if (!hasAllowedExtension) {
    return "Only PDF and DOCX files are supported.";
  }
  if (file.type && !ALLOWED_RESUME_MIME_TYPES.has(file.type.toLowerCase())) {
    return "Only PDF and DOCX files are supported.";
  }
  return null;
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

export function CandidateDashboardPage() {
  const queryClient = useQueryClient();
  const [statusFilter, setStatusFilter] = useState<"ALL" | ApplicationStatus>("ALL");
  const [appPage, setAppPage] = useState(0);
  const [uploadDialogOpen, setUploadDialogOpen] = useState(false);
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [fileInputKey, setFileInputKey] = useState(0);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [uploadProgress, setUploadProgress] = useState(0);
  const [resumeToDelete, setResumeToDelete] = useState<ResumeSummaryDTO | null>(null);
  const [deleteError, setDeleteError] = useState<string | null>(null);

  const dashboardQuery = useQuery({
    queryKey: ["candidate-dashboard"],
    queryFn: dashboardApi.getCandidateDashboard,
    retry: (failureCount, error) => {
      if (axios.isAxiosError(error) && error.response?.status === 404) {
        return false;
      }
      return failureCount < 1;
    },
  });

  const applicationsQuery = useQuery({
    queryKey: ["candidate-applications", statusFilter, appPage],
    queryFn: () =>
      dashboardApi.getCandidateApplications({
        status: statusFilter === "ALL" ? undefined : statusFilter,
        page: appPage,
        size: 10,
      }),
    enabled: Boolean(dashboardQuery.data),
  });

  const createProfileMutation = useMutation({
    mutationFn: (payload: CandidateProfileFormValues) => dashboardApi.createCandidateProfile(payload),
    onSuccess: () => {
      toast.success("Candidate profile saved");
      queryClient.invalidateQueries({ queryKey: ["candidate-dashboard"] });
    },
    onError: (error) => {
      toast.error(extractApiErrorMessage(error, "Unable to create candidate profile"));
    },
  });

  const resetUploadDialogState = () => {
    setSelectedFile(null);
    setUploadError(null);
    setUploadProgress(0);
    setFileInputKey((prev) => prev + 1);
  };

  const uploadResumeMutation = useMutation({
    mutationFn: (vars: {
      file: File;
      candidateId: number;
      candidateName: string;
      email: string;
    }) =>
      dashboardApi.uploadResume({
        file: vars.file,
        candidateId: vars.candidateId,
        candidateName: vars.candidateName,
        email: vars.email,
        onUploadProgress: setUploadProgress,
      }),
    onSuccess: async (uploaded) => {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["candidate-dashboard"] }),
        queryClient.invalidateQueries({ queryKey: ["candidate-resumes"] }),
        queryClient.invalidateQueries({ queryKey: ["vector-search"] }),
      ]);
      if (uploaded.extractedText && uploaded.extractedText.trim().length > 0) {
        toast.success(`Uploaded ${uploaded.originalFileName}`);
      } else {
        toast.success(`Uploaded ${uploaded.originalFileName} (stored without extracted text)`);
      }
      setUploadDialogOpen(false);
      resetUploadDialogState();
    },
    onError: (error) => {
      const message = extractApiErrorMessage(error, "Unable to upload resume");
      setUploadError(message);
      setUploadProgress(0);
      toast.error(message);
    },
  });

  const deleteResumeMutation = useMutation({
    mutationFn: (resumeId: number) => dashboardApi.deleteResume(resumeId),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["candidate-dashboard"] }),
        queryClient.invalidateQueries({ queryKey: ["candidate-resumes"] }),
        queryClient.invalidateQueries({ queryKey: ["vector-search"] }),
      ]);
      toast.success("Resume deleted");
      setResumeToDelete(null);
      setDeleteError(null);
    },
    onError: (error) => {
      const message = extractApiErrorMessage(error, "Unable to delete resume");
      setDeleteError(message);
      toast.error(message);
    },
  });

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<CandidateProfileFormValues>({
    resolver: zodResolver(candidateProfileSchema),
    defaultValues: {
      fullName: "",
      phone: "",
      location: "",
      experience: "",
      currentDesignation: "",
      education: "",
    },
  });

  if (dashboardQuery.isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-16 w-full" />
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-24 w-full" />
        </div>
        <Skeleton className="h-64 w-full" />
      </div>
    );
  }

  const isProfileMissing =
    axios.isAxiosError(dashboardQuery.error) && dashboardQuery.error.response?.status === 404;

  if (isProfileMissing) {
    return (
      <div className="space-y-6">
        <PageHeader
          eyebrow="Candidate Onboarding"
          title="Complete Candidate Profile"
          description="Set up your candidate profile before tracking applications and resumes."
        />

        <Card className="max-w-2xl">
          <CardHeader>
            <CardTitle>Profile Details</CardTitle>
            <CardDescription>
              Provide your background details to activate your candidate workspace.
            </CardDescription>
          </CardHeader>
          <CardContent>
            <form
              onSubmit={handleSubmit((values) => createProfileMutation.mutate(values))}
              className="grid gap-4 sm:grid-cols-2"
            >
              <div className="space-y-1.5 sm:col-span-2">
                <Label htmlFor="cand-fullName">Full Name</Label>
                <Input
                  id="cand-fullName"
                  placeholder="Enter your full name"
                  {...register("fullName")}
                />
                {errors.fullName && (
                  <p className="text-xs text-red-400">{errors.fullName.message}</p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="cand-phone">Phone Number</Label>
                <Input
                  id="cand-phone"
                  placeholder="Enter phone number"
                  {...register("phone")}
                />
                {errors.phone && <p className="text-xs text-red-400">{errors.phone.message}</p>}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="cand-location">Location</Label>
                <Input
                  id="cand-location"
                  placeholder="Enter city and country"
                  {...register("location")}
                />
                {errors.location && (
                  <p className="text-xs text-red-400">{errors.location.message}</p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="cand-designation">Current Role</Label>
                <Input
                  id="cand-designation"
                  placeholder="Enter current job title"
                  {...register("currentDesignation")}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="cand-experience">Experience</Label>
                <Input
                  id="cand-experience"
                  placeholder="Enter years of experience"
                  {...register("experience")}
                />
              </div>

              <div className="space-y-1.5 sm:col-span-2">
                <Label htmlFor="cand-education">Education</Label>
                <Input
                  id="cand-education"
                  placeholder="Enter degree or institution"
                  {...register("education")}
                />
              </div>

              <div className="sm:col-span-2 pt-2">
                <Button type="submit" disabled={createProfileMutation.isPending}>
                  {createProfileMutation.isPending && (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  )}
                  Create Profile
                </Button>
              </div>
            </form>
          </CardContent>
        </Card>
      </div>
    );
  }

  if (dashboardQuery.isError || !dashboardQuery.data) {
    return (
      <div className="space-y-6">
        <PageHeader title="Candidate Dashboard" />
        <EmptyState
          icon={RefreshCw}
          title="Unable to load candidate dashboard"
          description={extractApiErrorMessage(dashboardQuery.error)}
          action={
            <Button variant="outline" onClick={() => dashboardQuery.refetch()}>
              <RefreshCw className="h-4 w-4" />
              Retry
            </Button>
          }
        />
      </div>
    );
  }

  const { profile, applicationStats, recentApplications, uploadedResumes } = dashboardQuery.data;
  const pagedApps = applicationsQuery.data;
  const applicationRows = pagedApps?.content ?? recentApplications;

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Candidate Workspace"
        title={profile.fullName}
        description={
          [profile.currentDesignation, profile.location, profile.experience]
            .filter(Boolean)
            .join(" · ") || profile.email
        }
      />

      <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          label="Total Applications"
          value={applicationStats.totalApplications}
          hint={`${applicationStats.appliedCount} awaiting review`}
        />
        <StatCard
          label="Shortlisted"
          value={applicationStats.shortlistedCount}
          hint="Progressed by hiring teams"
        />
        <StatCard
          label="Interviews"
          value={applicationStats.interviewCount}
          hint="Active interview rounds"
        />
        <StatCard
          label="Offers / Selected"
          value={applicationStats.selectedCount}
          hint={`${applicationStats.rejectedCount} closed`}
        />
      </section>

      <section className="rounded-lg border border-border bg-card">
        <div className="flex flex-col gap-3 border-b border-border px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="text-base font-semibold text-foreground">Applications</h2>
            <p className="text-sm text-muted-foreground">
              Track your submitted roles and current hiring stage.
            </p>
          </div>
          <div className="flex items-center gap-2">
            <Label htmlFor="cand-app-status-filter" className="text-xs text-muted-foreground">
              Status
            </Label>
            <select
              id="cand-app-status-filter"
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as "ALL" | ApplicationStatus);
                setAppPage(0);
              }}
              className="h-8 rounded-md border border-input bg-[#0d1016] px-2.5 text-xs text-foreground"
            >
              {APPLICATION_STATUSES.map((item) => (
                <option key={item.value} value={item.value}>
                  {item.label}
                </option>
              ))}
            </select>
          </div>
        </div>

        {applicationRows.length === 0 ? (
          <div className="p-6">
            <EmptyState
              icon={Briefcase}
              title="No applications found"
              description="Submitted applications will appear here once you apply to an open position."
            />
          </div>
        ) : (
          <>
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Position</TableHead>
                  <TableHead>Company</TableHead>
                  <TableHead>Resume</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead>Applied</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {applicationRows.map((app) => (
                  <TableRow key={app.id}>
                    <TableCell className="font-medium text-foreground">{app.jobTitle}</TableCell>
                    <TableCell className="text-muted-foreground">{app.companyName}</TableCell>
                    <TableCell className="text-xs text-muted-foreground">
                      {app.resumeFileName}
                    </TableCell>
                    <TableCell>
                      <StatusBadge status={app.status} />
                    </TableCell>
                    <TableCell className="text-xs text-muted-foreground">
                      {formatShortDate(app.appliedAt)}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            {pagedApps && (
              <PaginationControls
                page={pagedApps.page}
                totalPages={pagedApps.totalPages}
                totalElements={pagedApps.totalElements}
                onPageChange={setAppPage}
              />
            )}
          </>
        )}
      </section>

      <section className="rounded-lg border border-border bg-card">
        <div className="flex flex-col gap-3 border-b border-border px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="text-base font-semibold text-foreground">Resumes</h2>
            <p className="text-sm text-muted-foreground">
              Documents linked to your candidate profile ({uploadedResumes.length}).
            </p>
          </div>
          <Button
            type="button"
            size="sm"
            onClick={() => {
              resetUploadDialogState();
              setUploadDialogOpen(true);
            }}
          >
            <Upload className="h-4 w-4" />
            Upload Resume
          </Button>
        </div>

        {uploadedResumes.length === 0 ? (
          <div className="p-6">
            <EmptyState
              icon={FileText}
              title="No resumes uploaded"
              description="Upload a PDF or DOCX resume to apply to roles and generate interview prep."
            />
          </div>
        ) : (
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>File Name</TableHead>
                <TableHead>Format</TableHead>
                <TableHead>Size</TableHead>
                <TableHead>Extraction</TableHead>
                <TableHead>Uploaded</TableHead>
                <TableHead className="text-right">Actions</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {uploadedResumes.map((resume) => (
                <TableRow key={resume.id}>
                  <TableCell className="font-medium text-foreground">
                    {resume.originalFileName}
                  </TableCell>
                  <TableCell className="text-xs text-muted-foreground">{resume.fileType}</TableCell>
                  <TableCell className="text-xs text-muted-foreground tabular-nums">
                    {formatBytes(resume.fileSize)}
                  </TableCell>
                  <TableCell>
                    <Badge variant={resume.textExtracted ? "success" : "secondary"}>
                      {resume.textExtracted ? "Parsed" : "Stored"}
                    </Badge>
                  </TableCell>
                  <TableCell className="text-xs text-muted-foreground">
                    {formatShortDate(resume.uploadedAt)}
                  </TableCell>
                  <TableCell className="text-right">
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      aria-label={`Delete ${resume.originalFileName}`}
                      onClick={() => {
                        setDeleteError(null);
                        setResumeToDelete(resume);
                      }}
                      className="text-muted-foreground hover:text-red-400"
                    >
                      <Trash2 className="h-4 w-4" />
                      Delete
                    </Button>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </section>

      <Dialog
        open={uploadDialogOpen}
        onOpenChange={(open) => {
          if (uploadResumeMutation.isPending) {
            return;
          }
          setUploadDialogOpen(open);
          if (!open) {
            resetUploadDialogState();
          }
        }}
      >
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>Upload Resume</DialogTitle>
            <DialogDescription>
              Select a PDF or DOCX file (max 5 MB). Extracted text powers role matching and interview prep.
            </DialogDescription>
          </DialogHeader>

          <form
            onSubmit={(event: FormEvent<HTMLFormElement>) => {
              event.preventDefault();
              const validationError = validateResumeFile(selectedFile);
              if (validationError || !selectedFile) {
                setUploadError(validationError ?? "Please select a file to upload.");
                return;
              }
              setUploadError(null);
              setUploadProgress(0);
              uploadResumeMutation.mutate({
                file: selectedFile,
                candidateId: profile.id,
                candidateName: profile.fullName,
                email: profile.email,
              });
            }}
            className="space-y-4"
          >
            <div className="space-y-2">
              <Label htmlFor="candidate-resume-file">Resume File (PDF or DOCX)</Label>
              <Input
                key={fileInputKey}
                id="candidate-resume-file"
                type="file"
                accept=".pdf,.docx,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                disabled={uploadResumeMutation.isPending}
                onChange={(event: ChangeEvent<HTMLInputElement>) => {
                  const nextFile = event.target.files?.[0] ?? null;
                  setSelectedFile(nextFile);
                  if (nextFile) {
                    setUploadError(validateResumeFile(nextFile));
                  } else {
                    setUploadError(null);
                  }
                }}
                className="cursor-pointer file:mr-3 file:rounded-md file:border-0 file:bg-secondary file:px-3 file:py-1 file:text-xs file:font-medium file:text-foreground"
              />
              {selectedFile && (
                <div className="flex items-center justify-between rounded-md border border-border bg-secondary/40 px-3 py-2 text-xs">
                  <span className="truncate font-medium text-foreground">{selectedFile.name}</span>
                  <span className="ml-2 shrink-0 text-muted-foreground tabular-nums">
                    {formatBytes(selectedFile.size)}
                  </span>
                </div>
              )}
            </div>

            {uploadResumeMutation.isPending && (
              <div className="space-y-1.5" aria-live="polite">
                <div className="flex items-center justify-between text-xs text-muted-foreground">
                  <span>
                    {uploadProgress >= 100
                      ? "Processing and indexing resume..."
                      : `Uploading resume (${uploadProgress}%)...`}
                  </span>
                  <span className="tabular-nums">{uploadProgress}%</span>
                </div>
                <div
                  role="progressbar"
                  aria-label="Resume upload progress"
                  aria-valuemin={0}
                  aria-valuemax={100}
                  aria-valuenow={uploadProgress}
                  className="h-2 w-full overflow-hidden rounded-full bg-secondary"
                >
                  <div
                    className="h-full bg-primary transition-all duration-150"
                    style={{ width: `${Math.max(uploadProgress, 8)}%` }}
                  />
                </div>
              </div>
            )}

            {uploadError && (
              <div
                role="alert"
                className="flex items-start gap-2 rounded-md border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-300"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                <span>{uploadError}</span>
              </div>
            )}

            <div className="flex justify-end gap-2 pt-1">
              <Button
                type="button"
                variant="outline"
                disabled={uploadResumeMutation.isPending}
                onClick={() => {
                  setUploadDialogOpen(false);
                  resetUploadDialogState();
                }}
              >
                Cancel
              </Button>
              <Button type="submit" disabled={uploadResumeMutation.isPending || !selectedFile}>
                {uploadResumeMutation.isPending ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" />
                    Uploading...
                  </>
                ) : (
                  <>
                    <Upload className="h-4 w-4" />
                    Upload
                  </>
                )}
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>

      <Dialog
        open={Boolean(resumeToDelete)}
        onOpenChange={(open) => {
          if (deleteResumeMutation.isPending) {
            return;
          }
          if (!open) {
            setResumeToDelete(null);
            setDeleteError(null);
          }
        }}
      >
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>Delete Resume</DialogTitle>
            <DialogDescription>
              Are you sure you want to delete{" "}
              <span className="font-medium text-foreground">
                {resumeToDelete?.originalFileName}
              </span>
              ? Resumes attached to existing job applications cannot be deleted.
            </DialogDescription>
          </DialogHeader>

          {deleteError && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-md border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-300"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{deleteError}</span>
            </div>
          )}

          <div className="flex justify-end gap-2 pt-1">
            <Button
              type="button"
              variant="outline"
              disabled={deleteResumeMutation.isPending}
              onClick={() => {
                setResumeToDelete(null);
                setDeleteError(null);
              }}
            >
              Cancel
            </Button>
            <Button
              type="button"
              variant="destructive"
              disabled={deleteResumeMutation.isPending}
              onClick={() => {
                if (resumeToDelete) {
                  setDeleteError(null);
                  deleteResumeMutation.mutate(resumeToDelete.id);
                }
              }}
            >
              {deleteResumeMutation.isPending ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" />
                  Deleting...
                </>
              ) : (
                <>
                  <Trash2 className="h-4 w-4" />
                  Confirm Delete
                </>
              )}
            </Button>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  );
}
