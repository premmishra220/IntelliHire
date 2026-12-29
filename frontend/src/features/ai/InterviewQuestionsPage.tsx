import { Fragment, type ReactNode, useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  AlertCircle,
  ChevronDown,
  ChevronUp,
  ClipboardList,
  Loader2,
  MessageSquareText,
  RefreshCw,
} from "lucide-react";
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
import { aiToolsApi } from "@/api/aiTools";
import { assistantApi } from "@/api/assistant";
import { extractApiErrorMessage } from "@/api/client";
import { dashboardApi } from "@/api/dashboard";
import { useAuth } from "@/auth/AuthContext";
import { EmptyState } from "@/components/common/EmptyState";
import { PageHeader } from "@/components/common/PageHeader";
import { PaginationControls } from "@/components/common/PaginationControls";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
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
import type {
  InterviewGenerationSource,
  InterviewQuestionItemDTO,
  InterviewQuestionSetResponseDTO,
  QuestionCategory,
  QuestionDifficulty,
} from "@/types/aiTools";
import type { AssistantSourceDTO } from "@/types/assistant";

interface QuestionSampleAnswerState {
  answer: string;
  model: string;
  contextSufficient: boolean;
  sources: AssistantSourceDTO[];
}

function deduplicateSources(sources: AssistantSourceDTO[]): AssistantSourceDTO[] {
  const unique = new Map<string, AssistantSourceDTO>();
  for (const src of sources) {
    const key =
      typeof src.sourceId === "number" && src.sourceId > 0
        ? `${src.sourceType}:${src.sourceId}`
        : `${src.sourceType}:${src.title.trim().toLowerCase()}`;
    const existing = unique.get(key);
    if (!existing || src.similarityScore > existing.similarityScore) {
      unique.set(key, src);
    }
  }
  return Array.from(unique.values());
}

function buildSampleAnswerPrompt(
  questionItem: InterviewQuestionItemDTO,
  setContext: InterviewQuestionSetResponseDTO
): string {
  const sections = [
    `Respond in the FIRST PERSON ("I", "my") as the candidate speaking naturally in an interview for "${setContext.targetRoleOrTitle}" (${questionItem.category}, ${questionItem.difficulty}, focus skill: ${questionItem.relatedSkill}).`,
    `Question: ${questionItem.question}`,
  ];
  if (questionItem.expectedAnswerPoints.length > 0) {
    sections.push(
      `Expected answer points to weave in naturally: ${questionItem.expectedAnswerPoints.join("; ")}.`
    );
  }
  sections.push(
    [
      "Formatting & Tone:",
      '- Speak confidently and naturally ("I used...", "In my project..."), never in third person ("The candidate...", "The project utilized...").',
      "- Structure the response with short paragraphs and bullet points (- ) highlighting key technical decisions and impact.",
      "- Ground every technology, project, and claim strictly in the retrieved resume/job context without inventing facts.",
    ].join("\n")
  );
  const fullPrompt = sections.join("\n\n");
  return fullPrompt.length > 1950 ? `${fullPrompt.slice(0, 1947)}...` : fullPrompt;
}

function renderInlineFormatting(text: string): ReactNode[] {
  const tokens = text.split(/(\*\*[^*]+\*\*|`[^`]+`)/g);
  return tokens.map((token, index) => {
    if (token.startsWith("**") && token.endsWith("**") && token.length > 4) {
      return (
        <strong key={index} className="font-semibold text-foreground">
          {token.slice(2, -2)}
        </strong>
      );
    }
    if (token.startsWith("`") && token.endsWith("`") && token.length > 2) {
      return (
        <code
          key={index}
          className="rounded bg-secondary px-1 py-0.5 font-mono text-[11px] text-zinc-100"
        >
          {token.slice(1, -1)}
        </code>
      );
    }
    return <Fragment key={index}>{token}</Fragment>;
  });
}

function FormattedSampleAnswer({ content }: { content: string }) {
  const lines = content.split(/\r?\n/);
  const blocks: ReactNode[] = [];
  let paragraphLines: string[] = [];
  let bulletItems: string[] = [];
  let orderedItems: string[] = [];
  let keyCounter = 0;

  const flushParagraph = () => {
    if (paragraphLines.length === 0) {
      return;
    }
    const text = paragraphLines.join(" ").trim();
    if (text.length > 0) {
      blocks.push(
        <p key={`p-${keyCounter++}`} className="text-xs leading-relaxed text-zinc-200">
          {renderInlineFormatting(text)}
        </p>
      );
    }
    paragraphLines = [];
  };

  const flushBullets = () => {
    if (bulletItems.length === 0) {
      return;
    }
    blocks.push(
      <ul key={`ul-${keyCounter++}`} className="list-disc space-y-1 pl-4 text-xs leading-relaxed text-zinc-200">
        {bulletItems.map((item, idx) => (
          <li key={idx}>{renderInlineFormatting(item)}</li>
        ))}
      </ul>
    );
    bulletItems = [];
  };

  const flushOrdered = () => {
    if (orderedItems.length === 0) {
      return;
    }
    blocks.push(
      <ol key={`ol-${keyCounter++}`} className="list-decimal space-y-1 pl-4 text-xs leading-relaxed text-zinc-200">
        {orderedItems.map((item, idx) => (
          <li key={idx}>{renderInlineFormatting(item)}</li>
        ))}
      </ol>
    );
    orderedItems = [];
  };

  for (const rawLine of lines) {
    const trimmed = rawLine.trim();
    if (!trimmed) {
      flushParagraph();
      flushBullets();
      flushOrdered();
      continue;
    }

    const headingMatch = trimmed.match(/^#{1,4}\s+(.+)$/);
    if (headingMatch) {
      flushParagraph();
      flushBullets();
      flushOrdered();
      blocks.push(
        <p key={`h-${keyCounter++}`} className="text-xs font-semibold text-foreground pt-1">
          {renderInlineFormatting(headingMatch[1])}
        </p>
      );
      continue;
    }

    const bulletMatch = trimmed.match(/^(?:[-*]|\u2022)\s+(.+)$/);
    if (bulletMatch) {
      flushParagraph();
      flushOrdered();
      bulletItems.push(bulletMatch[1]);
      continue;
    }

    const orderedMatch = trimmed.match(/^\d+\.\s+(.+)$/);
    if (orderedMatch) {
      flushParagraph();
      flushBullets();
      orderedItems.push(orderedMatch[1]);
      continue;
    }

    flushBullets();
    flushOrdered();
    paragraphLines.push(trimmed);
  }

  flushParagraph();
  flushBullets();
  flushOrdered();

  if (blocks.length === 0) {
    return <p className="text-xs leading-relaxed text-zinc-200">{content}</p>;
  }

  return <div className="space-y-2">{blocks}</div>;
}

const ALL_CATEGORIES: QuestionCategory[] = [
  "Technical",
  "Project-Based",
  "Experience-Based",
  "Problem-Solving",
  "HR",
];

const DIFFICULTIES: Array<"MIXED" | QuestionDifficulty> = ["MIXED", "EASY", "MEDIUM", "HARD"];

export function InterviewQuestionsPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const defaultMode: InterviewGenerationSource =
    user?.role === "CANDIDATE" ? "RESUME" : "JOB";

  const [mode, setMode] = useState<InterviewGenerationSource>(defaultMode);
  const [resumeIdInput, setResumeIdInput] = useState("");
  const [jobIdInput, setJobIdInput] = useState("");
  const [questionCount, setQuestionCount] = useState(5);
  const [difficulty, setDifficulty] = useState<"MIXED" | QuestionDifficulty>("MIXED");
  const [selectedCategories, setSelectedCategories] = useState<QuestionCategory[]>([
    "Technical",
    "Problem-Solving",
  ]);
  const [historyPage, setHistoryPage] = useState(0);
  const [historyDifficulty, setHistoryDifficulty] = useState<"ALL" | QuestionDifficulty>("ALL");
  const [activeSet, setActiveSet] = useState<InterviewQuestionSetResponseDTO | null>(null);
  const [inspectedSetId, setInspectedSetId] = useState<number | null>(null);
  const [sampleAnswers, setSampleAnswers] = useState<Record<number, QuestionSampleAnswerState>>({});
  const [expandedAnswers, setExpandedAnswers] = useState<Record<number, boolean>>({});
  const [loadingAnswers, setLoadingAnswers] = useState<Record<number, boolean>>({});
  const [answerErrors, setAnswerErrors] = useState<Record<number, string>>({});

  const candidateResumesQuery = useQuery({
    queryKey: ["interview-cand-resumes"],
    queryFn: () => dashboardApi.getCandidateResumes({ page: 0, size: 50 }),
    enabled: user?.role === "CANDIDATE",
  });

  const recruiterJobsQuery = useQuery({
    queryKey: ["interview-rec-jobs"],
    queryFn: () => dashboardApi.getRecruiterJobs({ page: 0, size: 50 }),
    enabled: user?.role === "RECRUITER",
  });

  const historyQuery = useQuery({
    queryKey: ["interview-question-history", historyDifficulty, historyPage],
    queryFn: () =>
      aiToolsApi.getQuestionHistory({
        difficulty: historyDifficulty === "ALL" ? undefined : historyDifficulty,
        page: historyPage,
        size: 8,
      }),
  });

  const detailQuery = useQuery({
    queryKey: ["interview-question-detail", inspectedSetId],
    queryFn: () => aiToolsApi.getQuestionSetById(inspectedSetId!),
    enabled: Boolean(inspectedSetId),
  });

  const generateMutation = useMutation({
    mutationFn: async (): Promise<InterviewQuestionSetResponseDTO> => {
      const parsedResumeId = Number.parseInt(resumeIdInput.trim(), 10);
      const parsedJobId = Number.parseInt(jobIdInput.trim(), 10);
      const options = {
        questionCount,
        difficulty: difficulty === "MIXED" ? undefined : difficulty,
        categories: selectedCategories.length > 0 ? selectedCategories : undefined,
      };

      if (mode === "RESUME") {
        if (!Number.isFinite(parsedResumeId) || parsedResumeId <= 0) {
          throw new Error("Please select or enter a valid Resume ID");
        }
        return aiToolsApi.generateResumeQuestions(parsedResumeId, options);
      }

      if (mode === "JOB") {
        if (!Number.isFinite(parsedJobId) || parsedJobId <= 0) {
          throw new Error("Please select or enter a valid Job ID");
        }
        return aiToolsApi.generateJobQuestions(parsedJobId, options);
      }

      if (
        !Number.isFinite(parsedResumeId) ||
        parsedResumeId <= 0 ||
        !Number.isFinite(parsedJobId) ||
        parsedJobId <= 0
      ) {
        throw new Error("Combined generation requires both a valid Resume ID and Job ID");
      }

      return aiToolsApi.generateQuestions({
        resumeId: parsedResumeId,
        jobId: parsedJobId,
        ...options,
      });
    },
    onSuccess: (created) => {
      setActiveSet(created);
      toast.success(`Generated ${created.generatedCount} interview questions`);
      queryClient.invalidateQueries({ queryKey: ["interview-question-history"] });
    },
    onError: (error) => {
      toast.error(extractApiErrorMessage(error, "Unable to generate interview questions"));
    },
  });

  const toggleCategory = (cat: QuestionCategory) => {
    setSelectedCategories((prev) =>
      prev.includes(cat) ? prev.filter((item) => item !== cat) : [...prev, cat]
    );
  };

  const handleGenerateSampleAnswer = async (questionItem: InterviewQuestionItemDTO) => {
    if (!activeSet || loadingAnswers[questionItem.id]) {
      return;
    }

    setLoadingAnswers((prev) => ({ ...prev, [questionItem.id]: true }));
    setAnswerErrors((prev) => {
      const next = { ...prev };
      delete next[questionItem.id];
      return next;
    });

    try {
      const response = await assistantApi.chat({
        question: buildSampleAnswerPrompt(questionItem, activeSet),
        topK: 5,
        minSimilarity: 0,
        resumeId: activeSet.resumeId ?? undefined,
        jobId: activeSet.jobId ?? undefined,
      });

      setSampleAnswers((prev) => ({
        ...prev,
        [questionItem.id]: {
          answer: response.answer,
          model: response.model,
          contextSufficient: response.contextSufficient,
          sources: deduplicateSources(response.sources),
        },
      }));
      setExpandedAnswers((prev) => ({ ...prev, [questionItem.id]: true }));
    } catch (error) {
      const message = extractApiErrorMessage(error, "Unable to generate sample answer");
      setAnswerErrors((prev) => ({ ...prev, [questionItem.id]: message }));
      setExpandedAnswers((prev) => ({ ...prev, [questionItem.id]: true }));
      toast.error(message);
    } finally {
      setLoadingAnswers((prev) => ({ ...prev, [questionItem.id]: false }));
    }
  };

  const handleToggleSampleAnswer = (questionItem: InterviewQuestionItemDTO) => {
    if (sampleAnswers[questionItem.id]) {
      setExpandedAnswers((prev) => ({
        ...prev,
        [questionItem.id]: !prev[questionItem.id],
      }));
      return;
    }
    void handleGenerateSampleAnswer(questionItem);
  };

  const displaySet = detailQuery.data ?? activeSet;

  const categoryBreakdownData = useMemo(() => {
    if (!displaySet || displaySet.questions.length === 0) {
      return [];
    }
    const counts = new Map<string, number>();
    for (const q of displaySet.questions) {
      counts.set(q.category, (counts.get(q.category) ?? 0) + 1);
    }
    return Array.from(counts.entries()).map(([category, count]) => ({ category, count }));
  }, [displaySet]);

  const ownedResumes = candidateResumesQuery.data?.content ?? [];
  const ownedJobs = recruiterJobsQuery.data?.content ?? [];
  const historyRows = historyQuery.data?.content ?? [];

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="AI Interview Workspace"
        title="Interview Question Generator"
        description="Generate grounded technical, project, and behavioral interview rubrics via Ollama Llama 3.2."
      />

      <Card>
        <CardHeader className="border-b border-border pb-4">
          <CardTitle>Generation Parameters</CardTitle>
          <CardDescription>
            {user?.role === "CANDIDATE"
              ? "Generate interview preparation questions from your uploaded resumes."
              : "Generate questions grounded in owned job postings, candidate resumes, or both."}
          </CardDescription>
        </CardHeader>
        <CardContent className="space-y-4 pt-5">
          <div className="grid gap-4 md:grid-cols-3">
            <div className="space-y-1.5">
              <Label htmlFor="iq-mode">Generation Source</Label>
              <select
                id="iq-mode"
                value={mode}
                onChange={(e) => setMode(e.target.value as InterviewGenerationSource)}
                className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
              >
                {(user?.role === "CANDIDATE" || user?.role === "ADMIN") && (
                  <option value="RESUME">Resume Based</option>
                )}
                {user?.role !== "CANDIDATE" && <option value="JOB">Job Based</option>}
                {user?.role !== "CANDIDATE" && (
                  <option value="RESUME_AND_JOB">Resume + Job Combined</option>
                )}
              </select>
            </div>

            {(mode === "RESUME" || mode === "RESUME_AND_JOB") && (
              <div className="space-y-1.5">
                <Label htmlFor="iq-resume-id">Resume</Label>
                {ownedResumes.length > 0 ? (
                  <select
                    id="iq-resume-id"
                    value={resumeIdInput}
                    onChange={(e) => setResumeIdInput(e.target.value)}
                    className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
                  >
                    <option value="">Select resume</option>
                    {ownedResumes.map((r) => (
                      <option key={r.id} value={String(r.id)}>
                        {r.originalFileName} (#{r.id})
                      </option>
                    ))}
                  </select>
                ) : (
                  <Input
                    id="iq-resume-id"
                    type="number"
                    min={1}
                    placeholder="Enter resume ID"
                    value={resumeIdInput}
                    onChange={(e) => setResumeIdInput(e.target.value)}
                  />
                )}
              </div>
            )}

            {(mode === "JOB" || mode === "RESUME_AND_JOB") && (
              <div className="space-y-1.5">
                <Label htmlFor="iq-job-id">Job Description</Label>
                {ownedJobs.length > 0 ? (
                  <select
                    id="iq-job-id"
                    value={jobIdInput}
                    onChange={(e) => setJobIdInput(e.target.value)}
                    className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
                  >
                    <option value="">Select job posting</option>
                    {ownedJobs.map((j) => (
                      <option key={j.id} value={String(j.id)}>
                        {j.jobTitle} (#{j.id})
                      </option>
                    ))}
                  </select>
                ) : (
                  <Input
                    id="iq-job-id"
                    type="number"
                    min={1}
                    placeholder="Enter job ID"
                    value={jobIdInput}
                    onChange={(e) => setJobIdInput(e.target.value)}
                  />
                )}
              </div>
            )}
          </div>

          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-1.5">
              <Label htmlFor="iq-count">Question Count (1–20)</Label>
              <Input
                id="iq-count"
                type="number"
                min={1}
                max={20}
                value={questionCount}
                onChange={(e) => {
                  const val = Number.parseInt(e.target.value, 10);
                  setQuestionCount(Number.isFinite(val) ? Math.min(20, Math.max(1, val)) : 5);
                }}
              />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="iq-difficulty">Target Difficulty</Label>
              <select
                id="iq-difficulty"
                value={difficulty}
                onChange={(e) => setDifficulty(e.target.value as "MIXED" | QuestionDifficulty)}
                className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
              >
                {DIFFICULTIES.map((level) => (
                  <option key={level} value={level}>
                    {level}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="space-y-2">
            <Label>Categories</Label>
            <div className="flex flex-wrap gap-2">
              {ALL_CATEGORIES.map((cat) => {
                const active = selectedCategories.includes(cat);
                return (
                  <button
                    key={cat}
                    type="button"
                    onClick={() => toggleCategory(cat)}
                    className={`rounded-md border px-3 py-1.5 text-xs font-medium transition-colors cursor-pointer ${
                      active
                        ? "border-primary bg-accent text-accent-foreground"
                        : "border-border bg-[#0d1016] text-muted-foreground hover:text-foreground"
                    }`}
                  >
                    {cat}
                  </button>
                );
              })}
            </div>
          </div>

          <Button
            type="button"
            disabled={generateMutation.isPending}
            onClick={() => generateMutation.mutate()}
          >
            {generateMutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
            Generate Interview Questions
          </Button>
        </CardContent>
      </Card>

      {/* Active / Selected Question Set + Category Distribution Chart */}
      {activeSet && (
        <section className="space-y-4">
          <div className="grid gap-6 lg:grid-cols-3">
            <Card className="lg:col-span-2">
              <CardHeader className="border-b border-border pb-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <CardTitle>{activeSet.targetRoleOrTitle}</CardTitle>
                    <CardDescription>
                      Set #{activeSet.id} · {activeSet.generatedCount} generated ·{" "}
                      {formatShortDate(activeSet.createdAt)}
                    </CardDescription>
                  </div>
                  <Badge variant="default">{activeSet.sourceType}</Badge>
                </div>
              </CardHeader>
              <CardContent className="space-y-4 pt-5">
                {activeSet.questions.map((q) => {
                  const cachedAnswer = sampleAnswers[q.id];
                  const isGeneratingAnswer = Boolean(loadingAnswers[q.id]);
                  const isAnswerExpanded = Boolean(expandedAnswers[q.id]);
                  const answerError = answerErrors[q.id];

                  return (
                    <div
                      key={q.id}
                      className="rounded-md border border-border bg-[#0d1016] p-4 space-y-2.5"
                    >
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <span className="text-xs font-medium text-muted-foreground">
                          Question {q.questionOrder} · {q.relatedSkill}
                        </span>
                        <div className="flex items-center gap-1.5">
                          <Badge variant="secondary">{q.category}</Badge>
                          <Badge
                            variant={
                              q.difficulty === "HARD"
                                ? "destructive"
                                : q.difficulty === "EASY"
                                ? "success"
                                : "warning"
                            }
                          >
                            {q.difficulty}
                          </Badge>
                        </div>
                      </div>
                      <p className="text-sm font-medium text-foreground">{q.question}</p>
                      <p className="text-xs text-muted-foreground">{q.whyGenerated}</p>
                      {q.expectedAnswerPoints.length > 0 && (
                        <div className="pt-1">
                          <p className="text-xs font-medium text-muted-foreground">
                            Expected Answer Points
                          </p>
                          <ul className="mt-1 list-disc space-y-0.5 pl-4 text-xs text-zinc-200">
                            {q.expectedAnswerPoints.map((pt) => (
                              <li key={pt}>{pt}</li>
                            ))}
                          </ul>
                        </div>
                      )}
                      {q.evaluationCriteria.length > 0 && (
                        <div className="pt-1">
                          <p className="text-xs font-medium text-muted-foreground">
                            Evaluation Criteria
                          </p>
                          <ul className="mt-1 list-disc space-y-0.5 pl-4 text-xs text-muted-foreground">
                            {q.evaluationCriteria.map((cr) => (
                              <li key={cr}>{cr}</li>
                            ))}
                          </ul>
                        </div>
                      )}

                      <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/70 pt-2.5">
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          disabled={isGeneratingAnswer}
                          aria-expanded={cachedAnswer ? isAnswerExpanded : undefined}
                          onClick={() => handleToggleSampleAnswer(q)}
                        >
                          {isGeneratingAnswer ? (
                            <>
                              <Loader2 className="h-3.5 w-3.5 animate-spin" />
                              Generating Answer...
                            </>
                          ) : cachedAnswer ? (
                            isAnswerExpanded ? (
                              <>
                                <ChevronUp className="h-3.5 w-3.5" />
                                Hide Sample Answer
                              </>
                            ) : (
                              <>
                                <ChevronDown className="h-3.5 w-3.5" />
                                Show Sample Answer
                              </>
                            )
                          ) : (
                            <>
                              <MessageSquareText className="h-3.5 w-3.5" />
                              Generate Answer
                            </>
                          )}
                        </Button>

                        {cachedAnswer && !isGeneratingAnswer && (
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            onClick={() => void handleGenerateSampleAnswer(q)}
                          >
                            <RefreshCw className="h-3.5 w-3.5" />
                            Regenerate
                          </Button>
                        )}
                      </div>

                      {isAnswerExpanded && (cachedAnswer || answerError) && (
                        <div className="rounded-md border border-border bg-card/80 p-3.5 space-y-2">
                          {answerError ? (
                            <div
                              role="alert"
                              className="flex items-start gap-2 text-xs text-red-300"
                            >
                              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                              <div className="space-y-1">
                                <p>{answerError}</p>
                                <Button
                                  type="button"
                                  variant="outline"
                                  size="sm"
                                  onClick={() => void handleGenerateSampleAnswer(q)}
                                >
                                  Retry
                                </Button>
                              </div>
                            </div>
                          ) : cachedAnswer ? (
                            <>
                              <div className="flex flex-wrap items-center justify-between gap-2">
                                <span className="text-xs font-medium text-foreground">
                                  Sample Answer
                                </span>
                                <div className="flex items-center gap-1.5">
                                  <Badge variant="outline">{cachedAnswer.model}</Badge>
                                  {!cachedAnswer.contextSufficient && (
                                    <Badge variant="warning">Limited Context</Badge>
                                  )}
                                </div>
                              </div>
                              <FormattedSampleAnswer content={cachedAnswer.answer} />
                              {cachedAnswer.sources.length > 0 && (
                                <div className="flex flex-wrap items-center gap-1.5 pt-1">
                                  <span className="text-[11px] text-muted-foreground">
                                    Sources:
                                  </span>
                                  {deduplicateSources(cachedAnswer.sources).map((src) => (
                                    <Badge
                                      key={`${src.sourceType}-${src.sourceId}-${src.title}`}
                                      variant="secondary"
                                      className="text-[11px]"
                                    >
                                      {src.sourceType} #{src.sourceId} · {src.title}
                                    </Badge>
                                  ))}
                                </div>
                              )}
                            </>
                          ) : null}
                        </div>
                      )}
                    </div>
                  );
                })}
              </CardContent>
            </Card>

            {categoryBreakdownData.length > 0 && (
              <Card>
                <CardHeader className="border-b border-border pb-4">
                  <CardTitle>Category Breakdown</CardTitle>
                  <CardDescription>Question mix in set #{activeSet.id}.</CardDescription>
                </CardHeader>
                <CardContent className="h-64 pt-5">
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart
                      data={categoryBreakdownData}
                      margin={{ top: 8, right: 12, left: -20, bottom: 8 }}
                    >
                      <CartesianGrid stroke="#232734" vertical={false} />
                      <XAxis
                        dataKey="category"
                        stroke="#9aa2b1"
                        fontSize={11}
                        tickLine={false}
                        axisLine={false}
                      />
                      <YAxis
                        stroke="#9aa2b1"
                        fontSize={11}
                        tickLine={false}
                        axisLine={false}
                        allowDecimals={false}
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
                      <Bar dataKey="count" fill="#5b5bd6" radius={[4, 4, 0, 0]} maxBarSize={48} />
                    </BarChart>
                  </ResponsiveContainer>
                </CardContent>
              </Card>
            )}
          </div>
        </section>
      )}

      {/* Persisted Question History */}
      <section className="rounded-lg border border-border bg-card">
        <div className="flex flex-col gap-3 border-b border-border px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="text-base font-semibold text-foreground">Saved Question Sets</h2>
            <p className="text-sm text-muted-foreground">
              Previously generated interview rubrics scoped to your role.
            </p>
          </div>
          <select
            aria-label="Filter saved question difficulty"
            value={historyDifficulty}
            onChange={(e) => {
              setHistoryDifficulty(e.target.value as "ALL" | QuestionDifficulty);
              setHistoryPage(0);
            }}
            className="h-8 rounded-md border border-input bg-[#0d1016] px-2.5 text-xs text-foreground"
          >
            <option value="ALL">All Difficulties</option>
            <option value="EASY">EASY</option>
            <option value="MEDIUM">MEDIUM</option>
            <option value="HARD">HARD</option>
          </select>
        </div>

        {historyQuery.isLoading ? (
          <div className="flex items-center justify-center gap-2 p-8 text-sm text-muted-foreground">
            <Loader2 className="h-4 w-4 animate-spin" />
            Loading question history...
          </div>
        ) : historyQuery.isError ? (
          <div className="p-6">
            <EmptyState
              icon={RefreshCw}
              title="Unable to load question sets"
              description={extractApiErrorMessage(historyQuery.error)}
            />
          </div>
        ) : historyRows.length === 0 ? (
          <div className="p-6">
            <EmptyState
              icon={ClipboardList}
              title="No saved question sets"
              description="Generate a question set above to save and review rubrics here."
            />
          </div>
        ) : (
          <>
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Target Role / Context</TableHead>
                  <TableHead>Source</TableHead>
                  <TableHead>Questions</TableHead>
                  <TableHead>Created</TableHead>
                  <TableHead className="text-right">Action</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {historyRows.map((row) => (
                  <TableRow key={row.id}>
                    <TableCell className="font-medium text-foreground">
                      {row.targetRoleOrTitle}
                    </TableCell>
                    <TableCell>
                      <Badge variant="outline">{row.sourceType}</Badge>
                    </TableCell>
                    <TableCell className="font-mono text-xs text-muted-foreground tabular-nums">
                      {row.generatedCount} / {row.requestedCount}
                    </TableCell>
                    <TableCell className="text-xs text-muted-foreground">
                      {formatShortDate(row.createdAt)}
                    </TableCell>
                    <TableCell className="text-right">
                      <Button
                        variant="outline"
                        size="sm"
                        onClick={() => setInspectedSetId(row.id)}
                      >
                        Inspect Rubric
                      </Button>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            {historyQuery.data && (
              <PaginationControls
                page={historyQuery.data.page}
                totalPages={historyQuery.data.totalPages}
                totalElements={historyQuery.data.totalElements}
                onPageChange={setHistoryPage}
              />
            )}
          </>
        )}
      </section>

      <Dialog
        open={inspectedSetId !== null}
        onOpenChange={(open) => {
          if (!open) {
            setInspectedSetId(null);
          }
        }}
      >
        <DialogContent className="max-w-2xl max-h-[85vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>
              {detailQuery.data?.targetRoleOrTitle ?? "Interview Question Set"}
            </DialogTitle>
            <DialogDescription>
              {detailQuery.data
                ? `Set #${detailQuery.data.id} · ${detailQuery.data.sourceType}`
                : "Loading rubric details..."}
            </DialogDescription>
          </DialogHeader>
          {detailQuery.isLoading ? (
            <div className="flex items-center justify-center gap-2 py-8 text-sm text-muted-foreground">
              <Loader2 className="h-4 w-4 animate-spin" />
              Loading question set...
            </div>
          ) : detailQuery.data ? (
            <div className="space-y-3">
              {detailQuery.data.questions.map((q) => (
                <div key={q.id} className="rounded-md border border-border bg-[#0d1016] p-3.5 space-y-1.5">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-medium text-muted-foreground">
                      #{q.questionOrder} · {q.relatedSkill}
                    </span>
                    <Badge variant="secondary">{q.difficulty}</Badge>
                  </div>
                  <p className="text-sm font-medium text-foreground">{q.question}</p>
                  <p className="text-xs text-muted-foreground">{q.whyGenerated}</p>
                </div>
              ))}
            </div>
          ) : null}
        </DialogContent>
      </Dialog>
    </div>
  );
}
