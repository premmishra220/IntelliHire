import { useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import axios from "axios";
import { Briefcase, Loader2, RefreshCw, Users } from "lucide-react";
import { useForm } from "react-hook-form";
import { Link } from "react-router-dom";
import { toast } from "sonner";
import { z } from "zod";
import { extractApiErrorMessage } from "@/api/client";
import { dashboardApi } from "@/api/dashboard";
import { EmptyState } from "@/components/common/EmptyState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationControls } from "@/components/common/PaginationControls";
import { StatCard } from "@/components/common/StatCard";
import { StatusBadge } from "@/components/common/StatusBadge";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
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
import { ApplicantDetailDialog } from "@/features/recruiter/ApplicantDetailDialog";
import { formatShortDate } from "@/lib/utils";
import type { ApplicationStatus } from "@/types/api";

const recruiterProfileSchema = z.object({
  companyName: z
    .string()
    .trim()
    .min(1, "Company name is required")
    .max(150, "Company name must not exceed 150 characters"),
  companyWebsite: z
    .string()
    .trim()
    .max(255, "Company website must not exceed 255 characters")
    .regex(/^$|^https?:\/\/[^\s/$.?#].[^\s]*$/, "Must be a valid HTTP or HTTPS URL")
    .optional(),
  industry: z.string().trim().max(120, "Industry must not exceed 120 characters").optional(),
  companyLocation: z
    .string()
    .trim()
    .max(150, "Location must not exceed 150 characters")
    .optional(),
  recruiterDesignation: z
    .string()
    .trim()
    .max(150, "Designation must not exceed 150 characters")
    .optional(),
  contactInfo: z
    .string()
    .trim()
    .max(255, "Contact info must not exceed 255 characters")
    .optional(),
  companyDescription: z.string().trim().optional(),
});

type RecruiterProfileFormValues = z.infer<typeof recruiterProfileSchema>;

const APPLICATION_STATUS_OPTIONS: ApplicationStatus[] = [
  "APPLIED",
  "SHORTLISTED",
  "INTERVIEW",
  "SELECTED",
  "REJECTED",
];

export function RecruiterDashboardPage() {
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState<"jobs" | "applications">("jobs");
  const [jobKeyword, setJobKeyword] = useState("");
  const [jobActiveFilter, setJobActiveFilter] = useState<"ALL" | "ACTIVE" | "PAUSED">("ALL");
  const [jobPage, setJobPage] = useState(0);
  const [appStatusFilter, setAppStatusFilter] = useState<"ALL" | ApplicationStatus>("ALL");
  const [appPage, setAppPage] = useState(0);
  const [inspectedApplicationId, setInspectedApplicationId] = useState<number | null>(null);
  const [inspectedJobId, setInspectedJobId] = useState<number | null>(null);

  const dashboardQuery = useQuery({
    queryKey: ["recruiter-dashboard"],
    queryFn: dashboardApi.getRecruiterDashboard,
    retry: (failureCount, error) => {
      if (axios.isAxiosError(error) && error.response?.status === 404) {
        return false;
      }
      return failureCount < 1;
    },
  });

  const jobsQuery = useQuery({
    queryKey: ["recruiter-jobs", jobKeyword, jobActiveFilter, jobPage],
    queryFn: () =>
      dashboardApi.getRecruiterJobs({
        keyword: jobKeyword.trim() || undefined,
        active:
          jobActiveFilter === "ALL" ? undefined : jobActiveFilter === "ACTIVE",
        page: jobPage,
        size: 10,
      }),
    enabled: Boolean(dashboardQuery.data),
  });

  const applicationsQuery = useQuery({
    queryKey: ["recruiter-applications", appStatusFilter, appPage],
    queryFn: () =>
      dashboardApi.getRecruiterApplications({
        status: appStatusFilter === "ALL" ? undefined : appStatusFilter,
        page: appPage,
        size: 10,
      }),
    enabled: Boolean(dashboardQuery.data),
  });

  const createProfileMutation = useMutation({
    mutationFn: (payload: RecruiterProfileFormValues) =>
      dashboardApi.createRecruiterProfile(payload),
    onSuccess: () => {
      toast.success("Company profile saved");
      queryClient.invalidateQueries({ queryKey: ["recruiter-dashboard"] });
    },
    onError: (error) => {
      toast.error(extractApiErrorMessage(error, "Unable to create recruiter profile"));
    },
  });

  const toggleJobStatusMutation = useMutation({
    mutationFn: ({ jobId, active }: { jobId: number; active: boolean }) =>
      dashboardApi.updateRecruiterJobStatus(jobId, active),
    onSuccess: () => {
      toast.success("Job status updated");
      queryClient.invalidateQueries({ queryKey: ["recruiter-dashboard"] });
      queryClient.invalidateQueries({ queryKey: ["recruiter-jobs"] });
    },
    onError: (error) => {
      toast.error(extractApiErrorMessage(error, "Unable to update job status"));
    },
  });

  const updateAppStatusMutation = useMutation({
    mutationFn: ({ applicationId, status }: { applicationId: number; status: ApplicationStatus }) =>
      dashboardApi.updateRecruiterApplicationStatus(applicationId, status),
    onSuccess: () => {
      toast.success("Application status updated");
      queryClient.invalidateQueries({ queryKey: ["recruiter-dashboard"] });
      queryClient.invalidateQueries({ queryKey: ["recruiter-applications"] });
    },
    onError: (error) => {
      toast.error(extractApiErrorMessage(error, "Unable to update application status"));
    },
  });

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<RecruiterProfileFormValues>({
    resolver: zodResolver(recruiterProfileSchema),
    defaultValues: {
      companyName: "",
      companyWebsite: "",
      industry: "",
      companyLocation: "",
      recruiterDesignation: "",
      contactInfo: "",
      companyDescription: "",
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
          eyebrow="Recruiter Onboarding"
          title="Create Company Profile"
          description="Set up your organization profile to publish roles and review applicants."
        />

        <Card className="max-w-2xl">
          <CardHeader>
            <CardTitle>Company Information</CardTitle>
            <CardDescription>
              Saved to your recruiter account so job postings display verified company details.
            </CardDescription>
          </CardHeader>
          <CardContent>
            <form
              onSubmit={handleSubmit((values) => createProfileMutation.mutate(values))}
              className="grid gap-4 sm:grid-cols-2"
            >
              <div className="space-y-1.5 sm:col-span-2">
                <Label htmlFor="rec-companyName">Company Name</Label>
                <Input
                  id="rec-companyName"
                  placeholder="Enter company name"
                  {...register("companyName")}
                />
                {errors.companyName && (
                  <p className="text-xs text-red-400">{errors.companyName.message}</p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="rec-industry">Industry</Label>
                <Input id="rec-industry" placeholder="Enter industry" {...register("industry")} />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="rec-location">Company Location</Label>
                <Input
                  id="rec-location"
                  placeholder="Enter city and country"
                  {...register("companyLocation")}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="rec-designation">Your Title</Label>
                <Input
                  id="rec-designation"
                  placeholder="Enter your job title"
                  {...register("recruiterDesignation")}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="rec-website">Company Website</Label>
                <Input
                  id="rec-website"
                  placeholder="https://company.com"
                  {...register("companyWebsite")}
                />
                {errors.companyWebsite && (
                  <p className="text-xs text-red-400">{errors.companyWebsite.message}</p>
                )}
              </div>

              <div className="space-y-1.5 sm:col-span-2">
                <Label htmlFor="rec-contact">Contact Details</Label>
                <Input
                  id="rec-contact"
                  placeholder="Enter recruiting contact email or phone"
                  {...register("contactInfo")}
                />
              </div>

              <div className="sm:col-span-2 pt-2">
                <Button type="submit" disabled={createProfileMutation.isPending}>
                  {createProfileMutation.isPending && (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  )}
                  Save Company Profile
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
        <PageHeader title="Recruiter Dashboard" />
        <EmptyState
          icon={RefreshCw}
          title="Unable to load recruiter dashboard"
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

  const { profile, statistics, recentJobs, recentApplications } = dashboardQuery.data;
  const pagedJobs = jobsQuery.data;
  const pagedApps = applicationsQuery.data;
  const jobRows = pagedJobs?.content ?? recentJobs;
  const appRows = pagedApps?.content ?? recentApplications;

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Recruiter Workspace"
        title={profile.companyName}
        description={[profile.recruiterDesignation || profile.fullName, profile.industry, profile.companyLocation]
          .filter(Boolean)
          .join(" · ")}
        actions={
          <div className="flex items-center gap-2">
            <Button
              variant={activeTab === "jobs" ? "default" : "outline"}
              size="sm"
              onClick={() => setActiveTab("jobs")}
            >
              Job Postings
            </Button>
            <Button
              variant={activeTab === "applications" ? "default" : "outline"}
              size="sm"
              onClick={() => setActiveTab("applications")}
            >
              Applications
            </Button>
          </div>
        }
      />

      <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          label="Open Postings"
          value={statistics.activeJobs}
          hint={`${statistics.totalJobs} total jobs created`}
        />
        <StatCard
          label="Total Applicants"
          value={statistics.totalApplications}
          hint={`${statistics.shortlistedCount} shortlisted`}
        />
        <StatCard
          label="Interviews"
          value={statistics.interviewCount}
          hint="Candidates in review"
        />
        <StatCard
          label="Selected"
          value={statistics.selectedCount}
          hint={`${statistics.rejectedCount} rejected`}
        />
      </section>

      {activeTab === "jobs" ? (
        <section className="rounded-lg border border-border bg-card">
          <div className="flex flex-col gap-3 border-b border-border px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="text-base font-semibold text-foreground">Job Postings</h2>
              <p className="text-sm text-muted-foreground">
                Search and manage postings owned by {profile.companyName}.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2.5">
              <Input
                aria-label="Search jobs"
                placeholder="Search job title or skill..."
                value={jobKeyword}
                onChange={(e) => {
                  setJobKeyword(e.target.value);
                  setJobPage(0);
                }}
                className="h-8 w-52 text-xs"
              />
              <select
                aria-label="Filter job status"
                value={jobActiveFilter}
                onChange={(e) => {
                  setJobActiveFilter(e.target.value as "ALL" | "ACTIVE" | "PAUSED");
                  setJobPage(0);
                }}
                className="h-8 rounded-md border border-input bg-[#0d1016] px-2.5 text-xs text-foreground"
              >
                <option value="ALL">All Statuses</option>
                <option value="ACTIVE">Active</option>
                <option value="PAUSED">Paused</option>
              </select>
            </div>
          </div>

          {jobRows.length === 0 ? (
            <div className="p-6">
              <EmptyState
                icon={Briefcase}
                title="No matching job postings"
                description="Published roles matching your filter criteria will appear here."
              />
            </div>
          ) : (
            <>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Title</TableHead>
                    <TableHead>Location</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead>Posted</TableHead>
                    <TableHead className="text-right">Action</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {jobRows.map((job) => (
                    <TableRow key={job.id}>
                      <TableCell className="font-medium text-foreground">{job.jobTitle}</TableCell>
                      <TableCell className="text-muted-foreground">
                        {job.location || "Unspecified"}
                      </TableCell>
                      <TableCell>
                        <StatusBadge status={job.active ? "ACTIVE" : "PAUSED"} />
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">
                        {formatShortDate(job.createdAt)}
                      </TableCell>
                      <TableCell className="text-right">
                        <div className="flex justify-end gap-1.5">
                          <Button asChild variant="secondary" size="sm">
                            <Link to={`/recruiter/rankings?jobId=${job.id}`}>Rankings</Link>
                          </Button>
                          <Button
                            variant="outline"
                            size="sm"
                            disabled={toggleJobStatusMutation.isPending}
                            onClick={() =>
                              toggleJobStatusMutation.mutate({
                                jobId: job.id,
                                active: !job.active,
                              })
                            }
                          >
                            {job.active ? "Pause" : "Activate"}
                          </Button>
                        </div>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
              {pagedJobs && (
                <PaginationControls
                  page={pagedJobs.page}
                  totalPages={pagedJobs.totalPages}
                  totalElements={pagedJobs.totalElements}
                  onPageChange={setJobPage}
                />
              )}
            </>
          )}
        </section>
      ) : (
        <section className="rounded-lg border border-border bg-card">
          <div className="flex flex-col gap-3 border-b border-border px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="text-base font-semibold text-foreground">Applicant Pipeline</h2>
              <p className="text-sm text-muted-foreground">
                Review candidates and advance application stages.
              </p>
            </div>
            <div className="flex items-center gap-2">
              <Label htmlFor="rec-app-filter" className="text-xs text-muted-foreground">
                Stage
              </Label>
              <select
                id="rec-app-filter"
                value={appStatusFilter}
                onChange={(e) => {
                  setAppStatusFilter(e.target.value as "ALL" | ApplicationStatus);
                  setAppPage(0);
                }}
                className="h-8 rounded-md border border-input bg-[#0d1016] px-2.5 text-xs text-foreground"
              >
                <option value="ALL">All Stages</option>
                {APPLICATION_STATUS_OPTIONS.map((status) => (
                  <option key={status} value={status}>
                    {status}
                  </option>
                ))}
              </select>
            </div>
          </div>

          {appRows.length === 0 ? (
            <div className="p-6">
              <EmptyState
                icon={Users}
                title="No applications found"
                description="Applications submitted to your job postings will appear here."
              />
            </div>
          ) : (
            <>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Candidate</TableHead>
                    <TableHead>Role</TableHead>
                    <TableHead>Current Stage</TableHead>
                    <TableHead>Applied</TableHead>
                    <TableHead className="text-right">Update Stage</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {appRows.map((app) => (
                    <TableRow key={app.id}>
                      <TableCell>
                        <div className="font-medium text-foreground">{app.candidateName}</div>
                        <div className="text-xs text-muted-foreground">{app.candidateEmail}</div>
                      </TableCell>
                      <TableCell className="text-muted-foreground">{app.jobTitle}</TableCell>
                      <TableCell>
                        <StatusBadge status={app.status} />
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">
                        {formatShortDate(app.appliedAt)}
                      </TableCell>
                      <TableCell className="text-right">
                        <div className="flex justify-end gap-2">
                          <Button
                            variant="outline"
                            size="sm"
                            onClick={() => {
                              setInspectedApplicationId(app.id);
                              setInspectedJobId(app.jobId);
                            }}
                          >
                            View Resume
                          </Button>
                          <select
                            aria-label={`Update status for ${app.candidateName}`}
                            value={app.status}
                            disabled={updateAppStatusMutation.isPending}
                            onChange={(e) =>
                              updateAppStatusMutation.mutate({
                                applicationId: app.id,
                                status: e.target.value as ApplicationStatus,
                              })
                            }
                            className="h-8 rounded-md border border-input bg-[#0d1016] px-2 text-xs text-foreground"
                          >
                            {APPLICATION_STATUS_OPTIONS.map((status) => (
                              <option key={status} value={status}>
                                {status}
                              </option>
                            ))}
                          </select>
                        </div>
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
      )}

      <ApplicantDetailDialog
        open={inspectedApplicationId !== null}
        onOpenChange={(open) => {
          if (!open) {
            setInspectedApplicationId(null);
            setInspectedJobId(null);
          }
        }}
        applicationId={inspectedApplicationId}
        jobId={inspectedJobId}
      />
    </div>
  );
}
