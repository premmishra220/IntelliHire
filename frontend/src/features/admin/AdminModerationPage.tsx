import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Briefcase, Building2, Loader2, RefreshCw, Users } from "lucide-react";
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { toast } from "sonner";
import { adminApi } from "@/api/admin";
import { extractApiErrorMessage } from "@/api/client";
import { EmptyState } from "@/components/common/EmptyState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationControls } from "@/components/common/PaginationControls";
import { StatusBadge } from "@/components/common/StatusBadge";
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
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { formatShortDate } from "@/lib/utils";
import type { AdminJobActivityDTO } from "@/types/admin";
import type { CandidateResponseDTO, RecruiterResponseDTO } from "@/types/dashboard";

export function AdminModerationPage() {
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState<"jobs" | "candidates" | "recruiters">("jobs");

  // Jobs filter state
  const [jobKeyword, setJobKeyword] = useState("");
  const [jobActiveFilter, setJobActiveFilter] = useState<"ALL" | "ACTIVE" | "PAUSED">("ALL");
  const [jobPage, setJobPage] = useState(0);

  // Candidates filter state
  const [candKeyword, setCandKeyword] = useState("");
  const [candSkill, setCandSkill] = useState("");
  const [candPage, setCandPage] = useState(0);

  // Recruiters filter state
  const [recKeyword, setRecKeyword] = useState("");
  const [recIndustry, setRecIndustry] = useState("");
  const [recPage, setRecPage] = useState(0);

  // Dialog inspection states
  const [inspectedJob, setInspectedJob] = useState<AdminJobActivityDTO | null>(null);
  const [inspectedCandidate, setInspectedCandidate] = useState<CandidateResponseDTO | null>(null);
  const [inspectedRecruiter, setInspectedRecruiter] = useState<RecruiterResponseDTO | null>(null);

  const jobsQuery = useQuery({
    queryKey: ["admin-mod-jobs", jobKeyword, jobActiveFilter, jobPage],
    queryFn: () =>
      adminApi.getJobActivity({
        keyword: jobKeyword.trim() || undefined,
        active: jobActiveFilter === "ALL" ? undefined : jobActiveFilter === "ACTIVE",
        page: jobPage,
        size: 10,
      }),
    enabled: activeTab === "jobs",
  });

  const candidatesQuery = useQuery({
    queryKey: ["admin-mod-candidates", candKeyword, candSkill, candPage],
    queryFn: () =>
      adminApi.getCandidates({
        keyword: candKeyword.trim() || undefined,
        skill: candSkill.trim() || undefined,
        page: candPage,
        size: 10,
      }),
    enabled: activeTab === "candidates",
  });

  const recruitersQuery = useQuery({
    queryKey: ["admin-mod-recruiters", recKeyword, recIndustry, recPage],
    queryFn: () =>
      adminApi.getRecruiters({
        keyword: recKeyword.trim() || undefined,
        industry: recIndustry.trim() || undefined,
        page: recPage,
        size: 10,
      }),
    enabled: activeTab === "recruiters",
  });

  const candResumesQuery = useQuery({
    queryKey: ["admin-cand-resumes", inspectedCandidate?.id],
    queryFn: () => adminApi.getCandidateResumes(inspectedCandidate!.id, { page: 0, size: 50 }),
    enabled: Boolean(inspectedCandidate),
  });

  const recJobsQuery = useQuery({
    queryKey: ["admin-rec-jobs", inspectedRecruiter?.id],
    queryFn: () => adminApi.getRecruiterJobs(inspectedRecruiter!.id, { page: 0, size: 50 }),
    enabled: Boolean(inspectedRecruiter),
  });

  const toggleJobStatusMutation = useMutation({
    mutationFn: ({ jobId, active }: { jobId: number; active: boolean }) =>
      adminApi.updateJobStatus(jobId, active),
    onSuccess: () => {
      toast.success("Job status updated");
      queryClient.invalidateQueries({ queryKey: ["admin-mod-jobs"] });
      queryClient.invalidateQueries({ queryKey: ["admin-dashboard"] });
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, "Unable to update job status"));
    },
  });

  const funnelChartData = useMemo(() => {
    if (!inspectedJob) {
      return [];
    }
    return [
      { stage: "Applied", count: inspectedJob.appliedCount },
      { stage: "Shortlisted", count: inspectedJob.shortlistedCount },
      { stage: "Interview", count: inspectedJob.interviewCount },
      { stage: "Selected", count: inspectedJob.selectedCount },
      { stage: "Rejected", count: inspectedJob.rejectedCount },
    ];
  }, [inspectedJob]);

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Administration"
        title="Platform Moderation"
        description="Oversee all job postings, candidate profiles, and recruiter organizations across IntelliHire."
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <Button
              variant={activeTab === "jobs" ? "default" : "outline"}
              size="sm"
              onClick={() => setActiveTab("jobs")}
            >
              Jobs &amp; Activity
            </Button>
            <Button
              variant={activeTab === "candidates" ? "default" : "outline"}
              size="sm"
              onClick={() => setActiveTab("candidates")}
            >
              Candidates
            </Button>
            <Button
              variant={activeTab === "recruiters" ? "default" : "outline"}
              size="sm"
              onClick={() => setActiveTab("recruiters")}
            >
              Recruiters
            </Button>
          </div>
        }
      />

      {activeTab === "jobs" && (
        <section className="rounded-lg border border-border bg-card">
          <div className="flex flex-col gap-3 border-b border-border px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="text-base font-semibold text-foreground">Job Postings &amp; Activity</h2>
              <p className="text-sm text-muted-foreground">
                Monitor application funnel counts and activate or pause any job posting.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <Input
                aria-label="Filter jobs by keyword"
                placeholder="Search title, company, or skill..."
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

          {jobsQuery.isLoading ? (
            <div className="flex items-center justify-center gap-2 p-8 text-sm text-muted-foreground">
              <Loader2 className="h-4 w-4 animate-spin" />
              Loading jobs activity...
            </div>
          ) : jobsQuery.isError ? (
            <div className="p-6">
              <EmptyState
                icon={RefreshCw}
                title="Unable to load job activity"
                description={extractApiErrorMessage(jobsQuery.error)}
              />
            </div>
          ) : !jobsQuery.data || jobsQuery.data.content.length === 0 ? (
            <div className="p-6">
              <EmptyState
                icon={Briefcase}
                title="No jobs found"
                description="No job postings matched your filter criteria."
              />
            </div>
          ) : (
            <>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Job Title</TableHead>
                    <TableHead>Recruiter</TableHead>
                    <TableHead>Applications</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead className="text-right">Actions</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {jobsQuery.data.content.map((job) => (
                    <TableRow key={job.jobId}>
                      <TableCell>
                        <div className="font-medium text-foreground">{job.jobTitle}</div>
                        <div className="text-xs text-muted-foreground">
                          {job.companyName} · {job.location || "Unspecified"}
                        </div>
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">
                        {job.recruiterEmail || "Platform"}
                      </TableCell>
                      <TableCell className="font-mono text-xs tabular-nums">
                        {job.totalApplications} total ({job.shortlistedCount} shortlisted)
                      </TableCell>
                      <TableCell>
                        <StatusBadge status={job.active ? "ACTIVE" : "PAUSED"} />
                      </TableCell>
                      <TableCell className="text-right">
                        <div className="flex justify-end gap-1.5">
                          <Button
                            variant="secondary"
                            size="sm"
                            onClick={() => setInspectedJob(job)}
                          >
                            Funnel
                          </Button>
                          <Button
                            variant="outline"
                            size="sm"
                            disabled={toggleJobStatusMutation.isPending}
                            onClick={() =>
                              toggleJobStatusMutation.mutate({
                                jobId: job.jobId,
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
              <PaginationControls
                page={jobsQuery.data.page}
                totalPages={jobsQuery.data.totalPages}
                totalElements={jobsQuery.data.totalElements}
                onPageChange={setJobPage}
              />
            </>
          )}
        </section>
      )}

      {activeTab === "candidates" && (
        <section className="rounded-lg border border-border bg-card">
          <div className="flex flex-col gap-3 border-b border-border px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="text-base font-semibold text-foreground">Candidate Directory</h2>
              <p className="text-sm text-muted-foreground">
                Search registered candidate profiles and linked resumes.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <Input
                aria-label="Search candidates keyword"
                placeholder="Name, email, or designation..."
                value={candKeyword}
                onChange={(e) => {
                  setCandKeyword(e.target.value);
                  setCandPage(0);
                }}
                className="h-8 w-48 text-xs"
              />
              <Input
                aria-label="Filter candidates by skill"
                placeholder="Filter skill..."
                value={candSkill}
                onChange={(e) => {
                  setCandSkill(e.target.value);
                  setCandPage(0);
                }}
                className="h-8 w-36 text-xs"
              />
            </div>
          </div>

          {candidatesQuery.isLoading ? (
            <div className="flex items-center justify-center gap-2 p-8 text-sm text-muted-foreground">
              <Loader2 className="h-4 w-4 animate-spin" />
              Loading candidates...
            </div>
          ) : !candidatesQuery.data || candidatesQuery.data.content.length === 0 ? (
            <div className="p-6">
              <EmptyState
                icon={Users}
                title="No candidates found"
                description="No candidate profiles matched your current filters."
              />
            </div>
          ) : (
            <>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Candidate</TableHead>
                    <TableHead>Designation &amp; Exp</TableHead>
                    <TableHead>Location</TableHead>
                    <TableHead>Joined</TableHead>
                    <TableHead className="text-right">Resumes</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {candidatesQuery.data.content.map((cand) => (
                    <TableRow key={cand.id}>
                      <TableCell>
                        <div className="font-medium text-foreground">{cand.fullName}</div>
                        <div className="text-xs text-muted-foreground">{cand.email}</div>
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">
                        {cand.currentDesignation || "Not specified"} ·{" "}
                        {cand.experience || "Unlisted"}
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">
                        {cand.location || "Unspecified"}
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">
                        {formatShortDate(cand.createdAt)}
                      </TableCell>
                      <TableCell className="text-right">
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => setInspectedCandidate(cand)}
                        >
                          View Resumes
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
              <PaginationControls
                page={candidatesQuery.data.page}
                totalPages={candidatesQuery.data.totalPages}
                totalElements={candidatesQuery.data.totalElements}
                onPageChange={setCandPage}
              />
            </>
          )}
        </section>
      )}

      {activeTab === "recruiters" && (
        <section className="rounded-lg border border-border bg-card">
          <div className="flex flex-col gap-3 border-b border-border px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="text-base font-semibold text-foreground">Recruiter Directory</h2>
              <p className="text-sm text-muted-foreground">
                Inspect registered companies and view their posted jobs.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <Input
                aria-label="Search recruiters keyword"
                placeholder="Company, name, or email..."
                value={recKeyword}
                onChange={(e) => {
                  setRecKeyword(e.target.value);
                  setRecPage(0);
                }}
                className="h-8 w-48 text-xs"
              />
              <Input
                aria-label="Filter recruiters by industry"
                placeholder="Industry..."
                value={recIndustry}
                onChange={(e) => {
                  setRecIndustry(e.target.value);
                  setRecPage(0);
                }}
                className="h-8 w-36 text-xs"
              />
            </div>
          </div>

          {recruitersQuery.isLoading ? (
            <div className="flex items-center justify-center gap-2 p-8 text-sm text-muted-foreground">
              <Loader2 className="h-4 w-4 animate-spin" />
              Loading recruiters...
            </div>
          ) : !recruitersQuery.data || recruitersQuery.data.content.length === 0 ? (
            <div className="p-6">
              <EmptyState
                icon={Building2}
                title="No recruiters found"
                description="No recruiter profiles matched your search criteria."
              />
            </div>
          ) : (
            <>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Company</TableHead>
                    <TableHead>Recruiter</TableHead>
                    <TableHead>Industry</TableHead>
                    <TableHead>Location</TableHead>
                    <TableHead className="text-right">Jobs</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {recruitersQuery.data.content.map((rec) => (
                    <TableRow key={rec.id}>
                      <TableCell className="font-medium text-foreground">
                        {rec.companyName}
                      </TableCell>
                      <TableCell>
                        <div className="text-sm text-foreground">{rec.fullName}</div>
                        <div className="text-xs text-muted-foreground">{rec.email}</div>
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">
                        {rec.industry || "Unspecified"}
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">
                        {rec.companyLocation || "Unspecified"}
                      </TableCell>
                      <TableCell className="text-right">
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => setInspectedRecruiter(rec)}
                        >
                          View Jobs
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
              <PaginationControls
                page={recruitersQuery.data.page}
                totalPages={recruitersQuery.data.totalPages}
                totalElements={recruitersQuery.data.totalElements}
                onPageChange={setRecPage}
              />
            </>
          )}
        </section>
      )}

      {/* Job Activity Funnel Dialog (recharts + dialog.tsx) */}
      <Dialog open={inspectedJob !== null} onOpenChange={(o) => !o && setInspectedJob(null)}>
        <DialogContent className="max-w-xl">
          <DialogHeader>
            <DialogTitle>{inspectedJob?.jobTitle ?? "Job Activity Funnel"}</DialogTitle>
            <DialogDescription>
              {inspectedJob
                ? `${inspectedJob.companyName} · ${inspectedJob.totalApplications} total applications`
                : ""}
            </DialogDescription>
          </DialogHeader>
          <div className="h-60 pt-2">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={funnelChartData} margin={{ top: 8, right: 12, left: -20, bottom: 0 }}>
                <CartesianGrid stroke="#232734" vertical={false} />
                <XAxis dataKey="stage" stroke="#9aa2b1" fontSize={12} tickLine={false} axisLine={false} />
                <YAxis stroke="#9aa2b1" fontSize={12} tickLine={false} axisLine={false} allowDecimals={false} />
                <Tooltip
                  contentStyle={{
                    backgroundColor: "#151821",
                    border: "1px solid #232734",
                    borderRadius: "6px",
                    fontSize: "12px",
                    color: "#f1f3f5",
                  }}
                />
                <Bar dataKey="count" fill="#5b5bd6" radius={[4, 4, 0, 0]} maxBarSize={48} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </DialogContent>
      </Dialog>

      {/* Candidate Resumes Dialog */}
      <Dialog
        open={inspectedCandidate !== null}
        onOpenChange={(o) => !o && setInspectedCandidate(null)}
      >
        <DialogContent className="max-w-xl">
          <DialogHeader>
            <DialogTitle>{inspectedCandidate?.fullName ?? "Candidate Resumes"}</DialogTitle>
            <DialogDescription>{inspectedCandidate?.email}</DialogDescription>
          </DialogHeader>
          {candResumesQuery.isLoading ? (
            <div className="flex items-center justify-center gap-2 py-8 text-sm text-muted-foreground">
              <Loader2 className="h-4 w-4 animate-spin" />
              Loading resumes...
            </div>
          ) : !candResumesQuery.data || candResumesQuery.data.content.length === 0 ? (
            <p className="py-4 text-sm text-muted-foreground">No resumes uploaded.</p>
          ) : (
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>File Name</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead>Uploaded</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {candResumesQuery.data.content.map((res) => (
                  <TableRow key={res.id}>
                    <TableCell className="font-medium text-foreground">
                      {res.originalFileName}
                    </TableCell>
                    <TableCell>
                      <Badge variant={res.textExtracted ? "success" : "secondary"}>
                        {res.textExtracted ? "Parsed" : "Raw"}
                      </Badge>
                    </TableCell>
                    <TableCell className="text-xs text-muted-foreground">
                      {formatShortDate(res.uploadedAt)}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
        </DialogContent>
      </Dialog>

      {/* Recruiter Jobs Dialog */}
      <Dialog
        open={inspectedRecruiter !== null}
        onOpenChange={(o) => !o && setInspectedRecruiter(null)}
      >
        <DialogContent className="max-w-xl">
          <DialogHeader>
            <DialogTitle>{inspectedRecruiter?.companyName ?? "Recruiter Jobs"}</DialogTitle>
            <DialogDescription>
              {inspectedRecruiter?.fullName} · {inspectedRecruiter?.email}
            </DialogDescription>
          </DialogHeader>
          {recJobsQuery.isLoading ? (
            <div className="flex items-center justify-center gap-2 py-8 text-sm text-muted-foreground">
              <Loader2 className="h-4 w-4 animate-spin" />
              Loading recruiter jobs...
            </div>
          ) : !recJobsQuery.data || recJobsQuery.data.content.length === 0 ? (
            <p className="py-4 text-sm text-muted-foreground">No jobs posted by this recruiter.</p>
          ) : (
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Title</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead>Posted</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {recJobsQuery.data.content.map((job) => (
                  <TableRow key={job.id}>
                    <TableCell className="font-medium text-foreground">{job.jobTitle}</TableCell>
                    <TableCell>
                      <StatusBadge status={job.active ? "ACTIVE" : "PAUSED"} />
                    </TableCell>
                    <TableCell className="text-xs text-muted-foreground">
                      {formatShortDate(job.createdAt)}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
        </DialogContent>
      </Dialog>
    </div>
  );
}
