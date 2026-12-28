import { useEffect, useMemo, useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { GitCompare, Loader2 } from "lucide-react";
import { useSearchParams } from "react-router-dom";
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
import { extractApiErrorMessage } from "@/api/client";
import { recruiterApi } from "@/api/recruiter";
import { EmptyState } from "@/components/common/EmptyState";
import { PageHeader } from "@/components/common/PageHeader";
import { Badge } from "@/components/ui/badge";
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
import { formatScorePercentage } from "@/lib/utils";
import type { ResumeJobMatchDTO, SemanticMatchDTO } from "@/types/recruiter";

export function MatchingPage() {
  const [searchParams] = useSearchParams();
  const [resumeIdInput, setResumeIdInput] = useState(searchParams.get("resumeId") ?? "");
  const [jobIdInput, setJobIdInput] = useState(searchParams.get("jobId") ?? "");

  const [ruleMatch, setRuleMatch] = useState<ResumeJobMatchDTO | null>(null);
  const [semanticMatch, setSemanticMatch] = useState<SemanticMatchDTO | null>(null);
  const [ruleError, setRuleError] = useState<string | null>(null);
  const [semanticError, setSemanticError] = useState<string | null>(null);

  const candidatesQuery = useQuery({
    queryKey: ["matching-candidates-picker"],
    queryFn: recruiterApi.listCandidates,
  });

  const jobsQuery = useQuery({
    queryKey: ["matching-jobs-picker"],
    queryFn: recruiterApi.listAllJobs,
  });

  useEffect(() => {
    const paramResume = searchParams.get("resumeId");
    const paramJob = searchParams.get("jobId");
    if (paramResume) {
      setResumeIdInput(paramResume);
    }
    if (paramJob) {
      setJobIdInput(paramJob);
    }
  }, [searchParams]);

  const ruleMutation = useMutation({
    mutationFn: ({ resumeId, jobId }: { resumeId: number; jobId: number }) =>
      recruiterApi.matchResumeRuleBased(resumeId, jobId),
  });

  const semanticMutation = useMutation({
    mutationFn: ({ resumeId, jobId }: { resumeId: number; jobId: number }) =>
      recruiterApi.matchResumeSemantic(resumeId, jobId),
  });

  const parseIds = (): { resumeId: number; jobId: number } | null => {
    const rId = Number.parseInt(resumeIdInput.trim(), 10);
    const jId = Number.parseInt(jobIdInput.trim(), 10);
    if (!Number.isFinite(rId) || rId <= 0 || !Number.isFinite(jId) || jId <= 0) {
      toast.error("Please select or enter valid positive Resume ID and Job ID");
      return null;
    }
    return { resumeId: rId, jobId: jId };
  };

  const handleRuleMatch = async () => {
    const ids = parseIds();
    if (!ids) {
      return;
    }
    setRuleError(null);
    try {
      const res = await ruleMutation.mutateAsync(ids);
      setRuleMatch(res);
    } catch (error) {
      const msg = extractApiErrorMessage(error, "Rule-based matching failed");
      setRuleError(msg);
      toast.error(msg);
    }
  };

  const handleSemanticMatch = async () => {
    const ids = parseIds();
    if (!ids) {
      return;
    }
    setSemanticError(null);
    try {
      const res = await semanticMutation.mutateAsync(ids);
      setSemanticMatch(res);
    } catch (error) {
      const msg = extractApiErrorMessage(error, "Semantic AI matching failed");
      setSemanticError(msg);
      toast.error(msg);
    }
  };

  const handleCompareBoth = async () => {
    const ids = parseIds();
    if (!ids) {
      return;
    }
    setRuleError(null);
    setSemanticError(null);

    await Promise.all([
      ruleMutation
        .mutateAsync(ids)
        .then((res) => setRuleMatch(res))
        .catch((err) => {
          const msg = extractApiErrorMessage(err, "Rule-based matching failed");
          setRuleError(msg);
          toast.error(msg);
        }),
      semanticMutation
        .mutateAsync(ids)
        .then((res) => setSemanticMatch(res))
        .catch((err) => {
          const msg = extractApiErrorMessage(err, "Semantic AI matching failed");
          setSemanticError(msg);
          toast.error(msg);
        }),
    ]);
  };

  const availableResumes = useMemo(() => {
    const list = candidatesQuery.data ?? [];
    return list.flatMap((c) =>
      (c.resumes ?? []).map((r) => ({
        resumeId: r.id,
        label: `${c.fullName} — ${r.originalFileName} (#${r.id})`,
      }))
    );
  }, [candidatesQuery.data]);

  const availableJobs = jobsQuery.data ?? [];

  const chartData = useMemo(() => {
    const items: Array<{ metric: string; score: number }> = [];
    if (ruleMatch) {
      items.push({ metric: "Rule-Based Skill Match", score: ruleMatch.matchPercentage });
    }
    if (semanticMatch && semanticMatch.semanticMatchScore !== null) {
      items.push({ metric: "Semantic AI Match", score: semanticMatch.semanticMatchScore });
    }
    return items;
  }, [ruleMatch, semanticMatch]);

  const isBusy = ruleMutation.isPending || semanticMutation.isPending;

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Recruiter Workspace"
        title="Resume & Job Matching"
        description="Compare deterministic skill-boundary scoring against evidence-grounded Ollama semantic evaluation."
      />

      {/* Selection Controls */}
      <Card>
        <CardHeader className="border-b border-border pb-4">
          <CardTitle>Match Target Selection</CardTitle>
          <CardDescription>
            Choose a stored candidate resume and job description, or enter IDs directly.
          </CardDescription>
        </CardHeader>
        <CardContent className="space-y-4 pt-5">
          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2">
              <Label htmlFor="match-resume-picker">Candidate Resume</Label>
              <select
                id="match-resume-picker"
                value={resumeIdInput}
                onChange={(e) => setResumeIdInput(e.target.value)}
                className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
              >
                <option value="">Select a linked resume</option>
                {availableResumes.map((item) => (
                  <option key={item.resumeId} value={String(item.resumeId)}>
                    {item.label}
                  </option>
                ))}
              </select>
              <div className="space-y-1">
                <Label htmlFor="match-resume-id" className="text-xs text-muted-foreground">
                  Or Resume ID
                </Label>
                <Input
                  id="match-resume-id"
                  type="number"
                  min={1}
                  placeholder="Enter resume ID"
                  value={resumeIdInput}
                  onChange={(e) => setResumeIdInput(e.target.value)}
                />
              </div>
            </div>

            <div className="space-y-2">
              <Label htmlFor="match-job-picker">Job Description</Label>
              <select
                id="match-job-picker"
                value={jobIdInput}
                onChange={(e) => setJobIdInput(e.target.value)}
                className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
              >
                <option value="">Select a job posting</option>
                {availableJobs.map((job) => (
                  <option key={job.id} value={String(job.id)}>
                    {job.jobTitle} — {job.companyName} (#{job.id})
                  </option>
                ))}
              </select>
              <div className="space-y-1">
                <Label htmlFor="match-job-id" className="text-xs text-muted-foreground">
                  Or Job ID
                </Label>
                <Input
                  id="match-job-id"
                  type="number"
                  min={1}
                  placeholder="Enter job ID"
                  value={jobIdInput}
                  onChange={(e) => setJobIdInput(e.target.value)}
                />
              </div>
            </div>
          </div>

          <div className="flex flex-wrap gap-2 pt-1">
            <Button type="button" onClick={handleCompareBoth} disabled={isBusy}>
              {isBusy && <Loader2 className="h-4 w-4 animate-spin" />}
              Compare Both
            </Button>
            <Button type="button" variant="outline" onClick={handleRuleMatch} disabled={isBusy}>
              Run Rule-Based Match
            </Button>
            <Button type="button" variant="secondary" onClick={handleSemanticMatch} disabled={isBusy}>
              Run Semantic AI Match
            </Button>
          </div>
        </CardContent>
      </Card>

      {/* Score Comparison Chart (Rendered only from real computed API responses) */}
      {chartData.length > 0 && (
        <Card>
          <CardHeader className="border-b border-border pb-4">
            <CardTitle>Score Breakdown</CardTitle>
            <CardDescription>
              Real-time comparison across deterministic and semantic evaluation engines (0–100%).
            </CardDescription>
          </CardHeader>
          <CardContent className="h-64 pt-5">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={chartData} margin={{ top: 10, right: 20, left: -12, bottom: 5 }}>
                <CartesianGrid stroke="#232734" vertical={false} />
                <XAxis
                  dataKey="metric"
                  stroke="#9aa2b1"
                  fontSize={12}
                  tickLine={false}
                  axisLine={false}
                />
                <YAxis
                  stroke="#9aa2b1"
                  fontSize={12}
                  tickLine={false}
                  axisLine={false}
                  domain={[0, 100]}
                />
                <Tooltip
                  contentStyle={{
                    backgroundColor: "#151821",
                    border: "1px solid #232734",
                    borderRadius: "6px",
                    fontSize: "12px",
                    color: "#f1f3f5",
                  }}
                />
                <Bar dataKey="score" fill="#5b5bd6" radius={[4, 4, 0, 0]} maxBarSize={72} />
              </BarChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>
      )}

      {/* Side-by-Side Result Cards */}
      {!ruleMatch && !semanticMatch && !ruleError && !semanticError ? (
        <EmptyState
          icon={GitCompare}
          title="No match evaluation run yet"
          description="Select a resume and job description above to compute deterministic skill coverage and semantic AI compatibility."
        />
      ) : (
        <div className="grid gap-6 lg:grid-cols-2">
          {/* Deterministic Rule-Based Card */}
          <Card>
            <CardHeader className="border-b border-border pb-4">
              <div className="flex items-center justify-between gap-2">
                <CardTitle>Deterministic Skill Match</CardTitle>
                {ruleMatch && (
                  <Badge variant="default" className="font-mono tabular-nums">
                    {formatScorePercentage(ruleMatch.matchPercentage)}
                  </Badge>
                )}
              </div>
              <CardDescription>
                Exact case-insensitive, word-boundary skill matching via Java engine.
              </CardDescription>
            </CardHeader>
            <CardContent className="space-y-4 pt-5">
              {ruleMutation.isPending ? (
                <div className="flex items-center gap-2 text-sm text-muted-foreground">
                  <Loader2 className="h-4 w-4 animate-spin" />
                  Evaluating skill match...
                </div>
              ) : ruleError ? (
                <div
                  role="alert"
                  className="rounded-md border border-red-900/70 bg-red-950/40 px-3 py-2.5 text-sm text-red-200"
                >
                  {ruleError}
                </div>
              ) : ruleMatch ? (
                <>
                  <div className="text-xs text-muted-foreground">
                    {ruleMatch.candidateName} &rarr; {ruleMatch.jobTitle}
                  </div>
                  <div className="space-y-2">
                    <p className="text-xs font-medium text-muted-foreground">
                      Matched Skills ({ruleMatch.matchedSkills.length})
                    </p>
                    <div className="flex flex-wrap gap-1.5">
                      {ruleMatch.matchedSkills.length === 0 ? (
                        <span className="text-xs text-muted-foreground">None matched</span>
                      ) : (
                        ruleMatch.matchedSkills.map((skill) => (
                          <Badge key={skill} variant="success">
                            {skill}
                          </Badge>
                        ))
                      )}
                    </div>
                  </div>
                  <div className="space-y-2">
                    <p className="text-xs font-medium text-muted-foreground">
                      Missing Skills ({ruleMatch.missingSkills.length})
                    </p>
                    <div className="flex flex-wrap gap-1.5">
                      {ruleMatch.missingSkills.length === 0 ? (
                        <span className="text-xs text-muted-foreground">None missing</span>
                      ) : (
                        ruleMatch.missingSkills.map((skill) => (
                          <Badge key={skill} variant="destructive">
                            {skill}
                          </Badge>
                        ))
                      )}
                    </div>
                  </div>
                  <p className="text-sm text-muted-foreground">{ruleMatch.matchExplanation}</p>
                </>
              ) : (
                <p className="text-sm text-muted-foreground">
                  Run Rule-Based Match to view deterministic skill results.
                </p>
              )}
            </CardContent>
          </Card>

          {/* Semantic AI Match Card */}
          <Card>
            <CardHeader className="border-b border-border pb-4">
              <div className="flex items-center justify-between gap-2">
                <CardTitle>Semantic AI Match</CardTitle>
                {semanticMatch && (
                  <Badge variant="default" className="font-mono tabular-nums">
                    {formatScorePercentage(semanticMatch.semanticMatchScore)}
                  </Badge>
                )}
              </div>
              <CardDescription>
                Evidence-grounded Ollama analysis of experience, strengths, and gaps.
              </CardDescription>
            </CardHeader>
            <CardContent className="space-y-4 pt-5">
              {semanticMutation.isPending ? (
                <div className="flex items-center gap-2 text-sm text-muted-foreground">
                  <Loader2 className="h-4 w-4 animate-spin" />
                  Generating semantic evaluation...
                </div>
              ) : semanticError ? (
                <div
                  role="alert"
                  className="rounded-md border border-red-900/70 bg-red-950/40 px-3 py-2.5 text-sm text-red-200"
                >
                  {semanticError}
                </div>
              ) : semanticMatch ? (
                <>
                  <div className="space-y-1.5">
                    <p className="text-xs font-medium text-muted-foreground">Matching Strengths</p>
                    <ul className="list-disc space-y-1 pl-4 text-sm text-foreground">
                      {semanticMatch.matchingStrengths.map((item) => (
                        <li key={item}>{item}</li>
                      ))}
                    </ul>
                  </div>

                  {semanticMatch.relevantExperience.length > 0 && (
                    <div className="space-y-1.5">
                      <p className="text-xs font-medium text-muted-foreground">
                        Relevant Experience
                      </p>
                      <ul className="list-disc space-y-1 pl-4 text-sm text-muted-foreground">
                        {semanticMatch.relevantExperience.map((item) => (
                          <li key={item}>{item}</li>
                        ))}
                      </ul>
                    </div>
                  )}

                  <div className="space-y-1.5">
                    <p className="text-xs font-medium text-muted-foreground">
                      Skill Gaps ({semanticMatch.skillGaps.length})
                    </p>
                    <div className="flex flex-wrap gap-1.5">
                      {semanticMatch.skillGaps.length === 0 ? (
                        <span className="text-xs text-muted-foreground">No skill gaps identified</span>
                      ) : (
                        semanticMatch.skillGaps.map((gap) => (
                          <Badge key={gap} variant="warning">
                            {gap}
                          </Badge>
                        ))
                      )}
                    </div>
                  </div>

                  <p className="text-sm text-muted-foreground">{semanticMatch.explanation}</p>
                </>
              ) : (
                <p className="text-sm text-muted-foreground">
                  Run Semantic AI Match to inspect contextual fit and gaps.
                </p>
              )}
            </CardContent>
          </Card>
        </div>
      )}
    </div>
  );
}
