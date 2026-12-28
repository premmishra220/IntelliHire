import { useEffect, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Award, Loader2, RefreshCw } from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
import { extractApiErrorMessage } from "@/api/client";
import { dashboardApi } from "@/api/dashboard";
import { recruiterApi } from "@/api/recruiter";
import { EmptyState } from "@/components/common/EmptyState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationControls } from "@/components/common/PaginationControls";
import { StatusBadge } from "@/components/common/StatusBadge";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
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
import { formatScorePercentage } from "@/lib/utils";
import type { ApplicationStatus } from "@/types/api";
import type { CandidateRankingDTO, RankingSortField } from "@/types/recruiter";

const STATUS_OPTIONS: Array<{ value: "ALL" | ApplicationStatus; label: string }> = [
  { value: "ALL", label: "All Stages" },
  { value: "APPLIED", label: "Applied" },
  { value: "SHORTLISTED", label: "Shortlisted" },
  { value: "INTERVIEW", label: "Interview" },
  { value: "SELECTED", label: "Selected" },
  { value: "REJECTED", label: "Rejected" },
];

const SORT_OPTIONS: Array<{ value: RankingSortField; label: string }> = [
  { value: "matchScore", label: "Final Match Score" },
  { value: "candidateRank", label: "Candidate Rank" },
  { value: "ruleBasedMatchScore", label: "Rule-Based Score" },
  { value: "semanticMatchScore", label: "Semantic Score" },
  { value: "appliedAt", label: "Applied Date" },
  { value: "candidateName", label: "Candidate Name" },
];

export function JobRankingsPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const initialJobParam = Number(searchParams.get("jobId"));
  const [selectedJobId, setSelectedJobId] = useState<number | null>(
    Number.isFinite(initialJobParam) && initialJobParam > 0 ? initialJobParam : null
  );

  const [keyword, setKeyword] = useState("");
  const [statusFilter, setStatusFilter] = useState<"ALL" | ApplicationStatus>("ALL");
  const [sortBy, setSortBy] = useState<RankingSortField>("matchScore");
  const [sortDir, setSortDir] = useState<"asc" | "desc">("desc");
  const [includeSemantic, setIncludeSemantic] = useState(false);
  const [page, setPage] = useState(0);

  const [inspectedApplicationId, setInspectedApplicationId] = useState<number | null>(null);
  const [selectedRanking, setSelectedRanking] = useState<CandidateRankingDTO | null>(null);

  const jobsQuery = useQuery({
    queryKey: ["recruiter-jobs-for-rankings"],
    queryFn: () => dashboardApi.getRecruiterJobs({ page: 0, size: 100 }),
  });

  const ownedJobs = jobsQuery.data?.content ?? [];

  useEffect(() => {
    if (!selectedJobId && ownedJobs.length > 0) {
      setSelectedJobId(ownedJobs[0].id);
    }
  }, [ownedJobs, selectedJobId]);

  const rankingsQuery = useQuery({
    queryKey: [
      "job-rankings",
      selectedJobId,
      keyword,
      statusFilter,
      sortBy,
      sortDir,
      includeSemantic,
      page,
    ],
    queryFn: () =>
      recruiterApi.getJobRankings(selectedJobId!, {
        keyword: keyword.trim() || undefined,
        status: statusFilter === "ALL" ? undefined : statusFilter,
        sortBy,
        sortDir,
        includeSemantic,
        page,
        size: 10,
      }),
    enabled: Boolean(selectedJobId),
  });

  const handleJobChange = (nextJobId: number) => {
    setSelectedJobId(nextJobId);
    setPage(0);
    setSelectedRanking(null);
    setSearchParams({ jobId: String(nextJobId) }, { replace: true });
  };

  if (jobsQuery.isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-16 w-full" />
        <Skeleton className="h-64 w-full" />
      </div>
    );
  }

  if (jobsQuery.isError) {
    return (
      <div className="space-y-6">
        <PageHeader eyebrow="Recruiter Workspace" title="Candidate Rankings" />
        <EmptyState
          icon={RefreshCw}
          title="Unable to load recruiter jobs"
          description={extractApiErrorMessage(jobsQuery.error)}
          action={
            <Button variant="outline" onClick={() => jobsQuery.refetch()}>
              <RefreshCw className="h-4 w-4" />
              Retry
            </Button>
          }
        />
      </div>
    );
  }

  if (ownedJobs.length === 0) {
    return (
      <div className="space-y-6">
        <PageHeader
          eyebrow="Recruiter Workspace"
          title="Candidate Rankings"
          description="Rank applicants by rule-based skill alignment, experience, and optional semantic AI fit."
        />
        <EmptyState
          icon={Award}
          title="No job postings found"
          description="Publish a job posting first to rank incoming candidate applications."
        />
      </div>
    );
  }

  const pagedRankings = rankingsQuery.data;
  const rows = pagedRankings?.content ?? [];

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Recruiter Workspace"
        title="Candidate Rankings"
        description="Deterministic skill and experience rankings with optional Ollama semantic scoring."
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <Label htmlFor="ranking-job-select" className="text-xs text-muted-foreground">
              Job
            </Label>
            <select
              id="ranking-job-select"
              value={selectedJobId ?? ""}
              onChange={(e) => handleJobChange(Number(e.target.value))}
              className="h-9 rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
            >
              {ownedJobs.map((job) => (
                <option key={job.id} value={job.id}>
                  {job.jobTitle} ({job.companyName})
                </option>
              ))}
            </select>
          </div>
        }
      />

      {/* Filter & Ranking Options Bar */}
      <section className="rounded-lg border border-border bg-card p-4">
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-5">
          <div className="space-y-1.5">
            <Label htmlFor="rank-keyword">Filter Candidate</Label>
            <Input
              id="rank-keyword"
              placeholder="Search name or experience"
              value={keyword}
              onChange={(e) => {
                setKeyword(e.target.value);
                setPage(0);
              }}
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="rank-status">Application Status</Label>
            <select
              id="rank-status"
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as "ALL" | ApplicationStatus);
                setPage(0);
              }}
              className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
            >
              {STATUS_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="rank-sortBy">Sort Field</Label>
            <select
              id="rank-sortBy"
              value={sortBy}
              onChange={(e) => {
                setSortBy(e.target.value as RankingSortField);
                setPage(0);
              }}
              className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
            >
              {SORT_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="rank-sortDir">Order</Label>
            <select
              id="rank-sortDir"
              value={sortDir}
              onChange={(e) => {
                setSortDir(e.target.value as "asc" | "desc");
                setPage(0);
              }}
              className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
            >
              <option value="desc">Highest First</option>
              <option value="asc">Lowest First</option>
            </select>
          </div>

          <div className="flex items-end">
            <label className="flex h-9 w-full cursor-pointer items-center gap-2 rounded-md border border-border bg-[#0d1016] px-3 text-xs font-medium text-foreground">
              <input
                type="checkbox"
                checked={includeSemantic}
                onChange={(e) => {
                  setIncludeSemantic(e.target.checked);
                  setPage(0);
                }}
                className="h-3.5 w-3.5 accent-primary"
              />
              <span>Include Semantic AI</span>
            </label>
          </div>
        </div>
      </section>

      {/* Rankings Table */}
      <section className="rounded-lg border border-border bg-card">
        {rankingsQuery.isLoading ? (
          <div className="flex items-center justify-center gap-2 p-10 text-sm text-muted-foreground">
            <Loader2 className="h-4 w-4 animate-spin" />
            {includeSemantic
              ? "Computing rule-based and semantic AI rankings..."
              : "Loading candidate rankings..."}
          </div>
        ) : rankingsQuery.isError ? (
          <div className="p-6">
            <EmptyState
              icon={RefreshCw}
              title="Unable to load candidate rankings"
              description={extractApiErrorMessage(rankingsQuery.error)}
              action={
                <Button variant="outline" onClick={() => rankingsQuery.refetch()}>
                  <RefreshCw className="h-4 w-4" />
                  Retry
                </Button>
              }
            />
          </div>
        ) : rows.length === 0 ? (
          <div className="p-6">
            <EmptyState
              icon={Award}
              title="No ranked applicants found"
              description="No applications matched the selected job or filter criteria."
            />
          </div>
        ) : (
          <>
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Rank</TableHead>
                  <TableHead>Candidate</TableHead>
                  <TableHead>Final Score</TableHead>
                  <TableHead>Rule / Semantic / Exp</TableHead>
                  <TableHead>Skills Gap</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead className="text-right">Actions</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {rows.map((item) => (
                  <TableRow key={item.applicationId}>
                    <TableCell className="font-mono text-sm font-semibold text-foreground tabular-nums">
                      #{item.candidateRank}
                    </TableCell>
                    <TableCell>
                      <div className="font-medium text-foreground">{item.candidateName}</div>
                      <div className="text-xs text-muted-foreground">
                        {item.candidateExperience || "Experience not listed"}
                        {!item.resumeDataValid && " · Missing extracted text"}
                      </div>
                    </TableCell>
                    <TableCell>
                      <div className="font-mono text-sm font-semibold text-foreground tabular-nums">
                        {formatScorePercentage(item.matchScore)}
                      </div>
                      <div className="text-xs text-muted-foreground">{item.scoreSource}</div>
                    </TableCell>
                    <TableCell className="font-mono text-xs text-muted-foreground tabular-nums">
                      {formatScorePercentage(item.ruleBasedMatchScore)} /{" "}
                      {formatScorePercentage(item.semanticMatchScore)} /{" "}
                      {formatScorePercentage(item.experienceMatchScore)}
                    </TableCell>
                    <TableCell>
                      <div className="flex flex-wrap gap-1">
                        {item.matchedSkills.slice(0, 3).map((skill) => (
                          <Badge key={skill} variant="success">
                            {skill}
                          </Badge>
                        ))}
                        {item.missingSkills.slice(0, 2).map((skill) => (
                          <Badge key={skill} variant="destructive">
                            -{skill}
                          </Badge>
                        ))}
                      </div>
                    </TableCell>
                    <TableCell>
                      <StatusBadge status={item.applicationStatus} />
                    </TableCell>
                    <TableCell className="text-right">
                      <div className="flex justify-end gap-1.5">
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => {
                            setSelectedRanking(item);
                            setInspectedApplicationId(item.applicationId);
                          }}
                        >
                          Resume
                        </Button>
                        {item.resumeId && (
                          <Button asChild variant="secondary" size="sm">
                            <Link
                              to={`/recruiter/matching?resumeId=${item.resumeId}&jobId=${item.jobId}`}
                            >
                              Match
                            </Link>
                          </Button>
                        )}
                      </div>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            {pagedRankings && (
              <PaginationControls
                page={pagedRankings.page}
                totalPages={pagedRankings.totalPages}
                totalElements={pagedRankings.totalElements}
                onPageChange={setPage}
              />
            )}
          </>
        )}
      </section>

      {selectedRanking && (
        <section className="rounded-lg border border-border bg-card p-5 space-y-2">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-foreground">
              Ranking Explanation · {selectedRanking.candidateName} (#{selectedRanking.candidateRank})
            </h3>
            <Badge variant="outline">{selectedRanking.scoreSource}</Badge>
          </div>
          <p className="text-sm text-muted-foreground">{selectedRanking.rankingExplanation}</p>
        </section>
      )}

      <ApplicantDetailDialog
        open={inspectedApplicationId !== null}
        onOpenChange={(open) => {
          if (!open) {
            setInspectedApplicationId(null);
          }
        }}
        applicationId={inspectedApplicationId}
        jobId={selectedJobId}
      />
    </div>
  );
}
