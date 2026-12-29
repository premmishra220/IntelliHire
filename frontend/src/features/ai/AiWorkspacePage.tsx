import { useEffect, useMemo, useRef, useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery } from "@tanstack/react-query";
import {
  AlertCircle,
  Loader2,
  MessageSquare,
  Plus,
  Search,
  Send,
  Trash2,
} from "lucide-react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import { z } from "zod";
import { assistantApi } from "@/api/assistant";
import { extractApiErrorMessage } from "@/api/client";
import { useAuth } from "@/auth/AuthContext";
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
import { Separator } from "@/components/ui/separator";
import { SourceCitationsList } from "@/features/ai/SourceCitationsList";
import { cn, formatShortDate } from "@/lib/utils";
import type {
  AssistantSearchResponseDTO,
  ChatTurnMessage,
  EmbeddingSourceType,
  StoredConversationThread,
} from "@/types/assistant";
import type { Role } from "@/types/api";

const chatSchema = z.object({
  question: z
    .string()
    .trim()
    .min(1, "Please enter a question")
    .max(2000, "Question must not exceed 2000 characters"),
  topK: z.coerce.number().int().min(1).max(20).default(5),
  sourceType: z.enum(["ALL", "RESUME", "JOB"]).default("ALL"),
});

type ChatFormValues = z.infer<typeof chatSchema>;

const searchSchema = z.object({
  query: z
    .string()
    .trim()
    .min(1, "Please enter a search query")
    .max(2000, "Query must not exceed 2000 characters"),
  topK: z.coerce.number().int().min(1).max(20).default(5),
  minSimilarity: z.coerce.number().min(-1).max(1).default(0.25),
  sourceType: z.enum(["ALL", "RESUME", "JOB"]).default("ALL"),
});

type SearchFormValues = z.infer<typeof searchSchema>;

const SUGGESTED_QUESTIONS_BY_ROLE: Record<Role, string[]> = {
  RECRUITER: [
    "Find candidates suitable for Java Spring Boot jobs",
    "Which candidates have experience with microservices?",
    "Find resumes matching Spring Boot and MySQL requirements",
    "What skills are missing across candidates applying to backend roles?",
  ],
  ADMIN: [
    "Find candidates suitable for Java Spring Boot jobs",
    "Which candidates have experience with microservices?",
    "Summarize requirements across active backend job descriptions",
    "Find resumes mentioning Docker, REST APIs, and SQL",
  ],
  CANDIDATE: [
    "Summarize the technical skills demonstrated in my resume",
    "What backend projects and internships appear in my resume?",
    "Which skills are missing in my resume for Java backend jobs?",
  ],
};

function getHistoryStorageKey(userId: number | undefined): string {
  return `intellihire.ai.threads.${userId ?? "anonymous"}`;
}

function loadStoredThreads(userId: number | undefined): StoredConversationThread[] {
  try {
    const raw = window.localStorage.getItem(getHistoryStorageKey(userId));
    if (!raw) {
      return [];
    }
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function persistStoredThreads(userId: number | undefined, threads: StoredConversationThread[]) {
  try {
    window.localStorage.setItem(getHistoryStorageKey(userId), JSON.stringify(threads.slice(0, 15)));
  } catch {
    // Storage unavailable in restricted browser contexts.
  }
}

export function AiWorkspacePage() {
  const { user } = useAuth();
  const [activeTab, setActiveTab] = useState<"chat" | "search">("chat");
  const [threads, setThreads] = useState<StoredConversationThread[]>(() =>
    loadStoredThreads(user?.id)
  );
  const [activeThreadId, setActiveThreadId] = useState<string | null>(() => {
    const initial = loadStoredThreads(user?.id);
    return initial[0]?.id ?? null;
  });
  const [searchResult, setSearchResult] = useState<AssistantSearchResponseDTO | null>(null);
  const [searchError, setSearchError] = useState<string | null>(null);
  const messagesEndRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    const loaded = loadStoredThreads(user?.id);
    setThreads(loaded);
    setActiveThreadId(loaded[0]?.id ?? null);
  }, [user?.id]);

  const activeThread = useMemo(
    () => threads.find((t) => t.id === activeThreadId) ?? null,
    [threads, activeThreadId]
  );

  const healthQuery = useQuery({
    queryKey: ["assistant-health"],
    queryFn: assistantApi.getHealth,
  });

  const chatForm = useForm<ChatFormValues>({
    resolver: zodResolver(chatSchema),
    defaultValues: {
      question: "",
      topK: 5,
      sourceType: "ALL",
    },
  });

  const searchForm = useForm<SearchFormValues>({
    resolver: zodResolver(searchSchema),
    defaultValues: {
      query: "",
      topK: 5,
      minSimilarity: 0.25,
      sourceType: "ALL",
    },
  });

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [activeThread?.messages.length]);

  const chatMutation = useMutation({
    mutationFn: (payload: Parameters<typeof assistantApi.chat>[0]) => assistantApi.chat(payload),
  });

  const searchMutation = useMutation({
    mutationFn: (payload: Parameters<typeof assistantApi.search>[0]) =>
      assistantApi.search(payload),
  });

  const startNewConversation = () => {
    setActiveThreadId(null);
    chatForm.reset({ ...chatForm.getValues(), question: "" });
  };

  const clearHistory = () => {
    setThreads([]);
    setActiveThreadId(null);
    persistStoredThreads(user?.id, []);
    toast.success("Conversation history cleared");
  };

  const sendQuestion = async (values: ChatFormValues) => {
    const trimmedQuestion = values.question.trim();
    if (!trimmedQuestion || chatMutation.isPending) {
      return;
    }

    const nowIso = new Date().toISOString();
    const targetThreadId = activeThreadId ?? `thread-${Date.now()}`;
    const existingBackendConvId = activeThread?.backendConversationId ?? undefined;

    const userMsg: ChatTurnMessage = {
      id: `u-${Date.now()}`,
      role: "user",
      content: trimmedQuestion,
      timestamp: nowIso,
    };

    const appendMessages = (
      nextMessages: ChatTurnMessage[],
      nextBackendConvId: string | null
    ) => {
      setThreads((prev) => {
        const idx = prev.findIndex((t) => t.id === targetThreadId);
        let updated: StoredConversationThread[];
        if (idx >= 0) {
          const current = prev[idx];
          const updatedThread: StoredConversationThread = {
            ...current,
            backendConversationId: nextBackendConvId ?? current.backendConversationId,
            updatedAt: new Date().toISOString(),
            messages: [...current.messages, ...nextMessages],
          };
          updated = [updatedThread, ...prev.filter((t) => t.id !== targetThreadId)];
        } else {
          const newThread: StoredConversationThread = {
            id: targetThreadId,
            title:
              trimmedQuestion.length > 48
                ? `${trimmedQuestion.slice(0, 48)}...`
                : trimmedQuestion,
            backendConversationId: nextBackendConvId,
            updatedAt: new Date().toISOString(),
            messages: nextMessages,
          };
          updated = [newThread, ...prev];
        }
        persistStoredThreads(user?.id, updated);
        return updated;
      });
    };

    setActiveThreadId(targetThreadId);
    appendMessages([userMsg], existingBackendConvId ?? null);
    chatForm.setValue("question", "");

    try {
      const response = await chatMutation.mutateAsync({
        question: trimmedQuestion,
        topK: values.topK,
        sourceType:
          values.sourceType === "ALL" ? undefined : (values.sourceType as EmbeddingSourceType),
        conversationId: existingBackendConvId,
      });

      const assistantMsg: ChatTurnMessage = {
        id: `a-${Date.now()}`,
        role: "assistant",
        content: response.answer,
        timestamp: new Date().toISOString(),
        model: response.model,
        retrievedChunks: response.retrievedChunks,
        contextSufficient: response.contextSufficient,
        sources: response.sources,
      };
      appendMessages([assistantMsg], response.conversationId);
    } catch (error) {
      const message = extractApiErrorMessage(error, "Unable to generate AI response");
      toast.error(message);
      const errorMsg: ChatTurnMessage = {
        id: `e-${Date.now()}`,
        role: "assistant",
        content: "",
        error: message,
        timestamp: new Date().toISOString(),
      };
      appendMessages([errorMsg], existingBackendConvId ?? null);
    }
  };

  const handleSuggestedClick = (promptText: string) => {
    chatForm.setValue("question", promptText, { shouldValidate: true });
    void sendQuestion({
      question: promptText,
      topK: chatForm.getValues("topK"),
      sourceType: chatForm.getValues("sourceType"),
    });
  };

  const handleSemanticSearch = async (values: SearchFormValues) => {
    setSearchError(null);
    try {
      const response = await searchMutation.mutateAsync({
        query: values.query.trim(),
        topK: values.topK,
        minSimilarity: values.minSimilarity,
        sourceType:
          values.sourceType === "ALL" ? undefined : (values.sourceType as EmbeddingSourceType),
      });
      setSearchResult(response);
    } catch (error) {
      const message = extractApiErrorMessage(error, "Semantic search failed");
      setSearchError(message);
      toast.error(message);
    }
  };

  const suggestedPrompts =
    SUGGESTED_QUESTIONS_BY_ROLE[user?.role ?? "RECRUITER"] ??
    SUGGESTED_QUESTIONS_BY_ROLE.RECRUITER;

  const roleScopeNote =
    user?.role === "CANDIDATE"
      ? "Query your uploaded resumes with source-grounded answers."
      : user?.role === "ADMIN"
      ? "Query platform-wide resumes and job postings with source citations."
      : "Query your job postings and eligible candidate resumes with source citations.";

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Recruitment Assistant"
        title="AI Assistant"
        description={roleScopeNote}
        actions={
          <div className="flex items-center gap-2">
            <Button
              variant={activeTab === "chat" ? "default" : "outline"}
              size="sm"
              onClick={() => setActiveTab("chat")}
            >
              Assistant Chat
            </Button>
            <Button
              variant={activeTab === "search" ? "default" : "outline"}
              size="sm"
              onClick={() => setActiveTab("search")}
            >
              Context Search
            </Button>
          </div>
        }
      />

      {/* Live RAG Status Strip */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-border bg-card px-4 py-2.5 text-xs text-muted-foreground">
        {healthQuery.isLoading ? (
          <span className="inline-flex items-center gap-2">
            <Loader2 className="h-3.5 w-3.5 animate-spin" />
            Checking RAG index status...
          </span>
        ) : healthQuery.data ? (
          <div className="flex flex-wrap items-center gap-4">
            <Badge variant={healthQuery.data.status === "UP" ? "success" : "warning"}>
              RAG: {healthQuery.data.status}
            </Badge>
            <span>
              Chat Model: <strong className="text-foreground">{healthQuery.data.chatModel}</strong>
            </span>
            <span>
              Embedding: <strong className="text-foreground">{healthQuery.data.embeddingModel}</strong>
            </span>
            <span className="tabular-nums">
              Indexed Vectors:{" "}
              <strong className="text-foreground">{healthQuery.data.indexedChunksCount}</strong> (
              {healthQuery.data.indexedResumeChunksCount} resume,{" "}
              {healthQuery.data.indexedJobChunksCount} job)
            </span>
          </div>
        ) : (
          <span className="inline-flex items-center gap-1.5 text-amber-300">
            <AlertCircle className="h-3.5 w-3.5" />
            Unable to load RAG status telemetry
          </span>
        )}
      </div>

      {activeTab === "chat" ? (
        <div className="grid gap-6 lg:grid-cols-12">
          {/* Conversation History Panel */}
          <Card className="lg:col-span-4 xl:col-span-3 flex flex-col">
            <CardHeader className="border-b border-border pb-3">
              <div className="flex items-center justify-between gap-2">
                <CardTitle className="text-sm">History</CardTitle>
                <Button type="button" variant="outline" size="sm" onClick={startNewConversation}>
                  <Plus className="h-3.5 w-3.5" />
                  New Chat
                </Button>
              </div>
              <CardDescription className="text-xs">
                Recent assistant threads.
              </CardDescription>
            </CardHeader>

            <CardContent className="flex-1 space-y-2 pt-4">
              {threads.length === 0 ? (
                <p className="py-6 text-center text-xs text-muted-foreground">
                  No conversations yet.
                </p>
              ) : (
                <div className="max-h-[400px] space-y-1.5 overflow-y-auto pr-1">
                  {threads.map((thread) => {
                    const isSelected = thread.id === activeThreadId;
                    return (
                      <button
                        key={thread.id}
                        type="button"
                        onClick={() => setActiveThreadId(thread.id)}
                        className={cn(
                          "w-full rounded-md border px-3 py-2 text-left transition-colors cursor-pointer",
                          isSelected
                            ? "border-border bg-secondary text-foreground"
                            : "border-transparent bg-transparent text-muted-foreground hover:bg-secondary/50 hover:text-foreground"
                        )}
                      >
                        <p className="truncate text-xs font-medium">{thread.title}</p>
                        <p className="mt-1 flex items-center justify-between text-xs text-muted-foreground">
                          <span>{thread.messages.length} messages</span>
                          <span>{formatShortDate(thread.updatedAt)}</span>
                        </p>
                      </button>
                    );
                  })}
                </div>
              )}

              {threads.length > 0 && (
                <>
                  <Separator />
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    className="w-full justify-start text-xs text-muted-foreground hover:text-red-300"
                    onClick={clearHistory}
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Clear history
                  </Button>
                </>
              )}
            </CardContent>
          </Card>

          {/* Main Chat Workspace */}
          <Card className="lg:col-span-8 xl:col-span-9 flex min-h-[560px] flex-col">
            <CardHeader className="border-b border-border pb-3.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <CardTitle className="text-base">Recruitment Query</CardTitle>
                  <CardDescription className="text-xs">
                    Responses are grounded exclusively in authorized documents.
                  </CardDescription>
                </div>
                {activeThread?.backendConversationId && (
                  <span className="font-mono text-xs text-muted-foreground">
                    Session {activeThread.backendConversationId.slice(0, 12)}
                  </span>
                )}
              </div>
            </CardHeader>

            <CardContent className="flex-1 max-h-[450px] space-y-4 overflow-y-auto p-5">
              {!activeThread || activeThread.messages.length === 0 ? (
                <div className="space-y-5">
                  <EmptyState
                    icon={MessageSquare}
                    title="Start a query"
                    description="Ask questions about candidate experience, job requirements, or skill matches."
                  />

                  <div className="space-y-2">
                    <p className="text-xs font-medium text-muted-foreground">
                      {user?.role === "CANDIDATE"
                        ? "Suggested Resume Questions"
                        : "Suggested Questions for Recruiters"}
                    </p>
                    <div className="grid gap-2 sm:grid-cols-2">
                      {suggestedPrompts.map((prompt) => (
                        <button
                          key={prompt}
                          type="button"
                          disabled={chatMutation.isPending}
                          onClick={() => handleSuggestedClick(prompt)}
                          className="rounded-md border border-border bg-field px-3 py-2.5 text-left text-xs text-zinc-200 transition-colors hover:border-zinc-500 hover:bg-secondary cursor-pointer disabled:opacity-50"
                        >
                          {prompt}
                        </button>
                      ))}
                    </div>
                  </div>
                </div>
              ) : (
                <div className="space-y-4">
                  {activeThread.messages.map((msg) => {
                    if (msg.role === "user") {
                      return (
                        <div key={msg.id} className="flex justify-end">
                          <div className="max-w-[82%] rounded-md border border-zinc-700/80 bg-zinc-800/75 px-4 py-2.5 text-sm text-zinc-100">
                            <p className="mb-1 text-xs font-medium text-muted-foreground">You</p>
                            <p className="whitespace-pre-wrap leading-relaxed">{msg.content}</p>
                          </div>
                        </div>
                      );
                    }

                    if (msg.error) {
                      return (
                        <div
                          key={msg.id}
                          role="alert"
                          className="max-w-[85%] rounded-md border border-red-900/70 bg-red-950/40 px-4 py-3 text-sm text-red-200"
                        >
                          {msg.error}
                        </div>
                      );
                    }

                    return (
                      <div
                        key={msg.id}
                        className="max-w-[90%] space-y-3 rounded-md border border-border bg-field px-4 py-3"
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <span className="text-xs font-medium text-muted-foreground">
                            Assistant
                          </span>
                          <div className="flex flex-wrap items-center gap-2">
                            {msg.model && <Badge variant="secondary">{msg.model}</Badge>}
                            {typeof msg.retrievedChunks === "number" && (
                              <span className="text-xs text-muted-foreground tabular-nums">
                                {msg.retrievedChunks} chunks
                              </span>
                            )}
                            {msg.contextSufficient === false && (
                              <Badge variant="warning">Limited context</Badge>
                            )}
                          </div>
                        </div>

                        <p className="whitespace-pre-wrap text-sm leading-relaxed text-zinc-100">
                          {msg.content}
                        </p>

                        {msg.sources && msg.sources.length > 0 && (
                          <SourceCitationsList sources={msg.sources} compact />
                        )}
                      </div>
                    );
                  })}

                  {chatMutation.isPending && (
                    <div className="flex items-center gap-2 text-xs text-muted-foreground">
                      <Loader2 className="h-4 w-4 animate-spin" />
                      <span>Searching context and generating answer...</span>
                    </div>
                  )}
                  <div ref={messagesEndRef} />
                </div>
              )}
            </CardContent>

            {activeThread && activeThread.messages.length > 0 && (
              <div className="flex items-center gap-2 overflow-x-auto border-t border-border px-5 py-2">
                <span className="shrink-0 text-xs text-muted-foreground">Suggestions:</span>
                {suggestedPrompts.slice(0, 3).map((prompt) => (
                  <button
                    key={prompt}
                    type="button"
                    disabled={chatMutation.isPending}
                    onClick={() => handleSuggestedClick(prompt)}
                    className="shrink-0 rounded-md border border-border bg-field px-2.5 py-1 text-xs text-muted-foreground hover:border-zinc-600 hover:text-foreground cursor-pointer disabled:opacity-50"
                  >
                    {prompt}
                  </button>
                ))}
              </div>
            )}

            <form
              onSubmit={chatForm.handleSubmit(sendQuestion)}
              className="space-y-3 border-t border-border bg-field p-4"
              noValidate
            >
              <div className="flex flex-wrap items-center gap-4 text-xs">
                <div className="flex items-center gap-2">
                  <Label htmlFor="chat-sourceType" className="text-xs text-muted-foreground">
                    Source Scope
                  </Label>
                  <select
                    id="chat-sourceType"
                    className="h-7 rounded-md border border-input bg-card px-2 text-xs text-foreground"
                    {...chatForm.register("sourceType")}
                  >
                    <option value="ALL">All Authorized</option>
                    <option value="RESUME">Resumes Only</option>
                    <option value="JOB">Jobs Only</option>
                  </select>
                </div>

                <div className="flex items-center gap-2">
                  <Label htmlFor="chat-topK" className="text-xs text-muted-foreground">
                    Top-K
                  </Label>
                  <Input
                    id="chat-topK"
                    type="number"
                    min={1}
                    max={20}
                    className="h-7 w-16 px-2 text-xs"
                    {...chatForm.register("topK")}
                  />
                </div>
              </div>

              <div className="flex gap-2">
                <Input
                  aria-label="Ask the AI recruitment assistant"
                  placeholder="Enter your question..."
                  disabled={chatMutation.isPending}
                  {...chatForm.register("question")}
                />
                <Button type="submit" disabled={chatMutation.isPending}>
                  {chatMutation.isPending ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <Send className="h-4 w-4" />
                  )}
                  Send
                </Button>
              </div>
              {chatForm.formState.errors.question && (
                <p className="text-xs text-red-400">
                  {chatForm.formState.errors.question.message}
                </p>
              )}
            </form>
          </Card>
        </div>
      ) : (
        <Card>
          <CardHeader className="border-b border-border pb-4">
            <CardTitle>Semantic Context Search</CardTitle>
            <CardDescription>
              Retrieve Top-K authorized resume and job chunks directly via POST /api/assistant/search.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-6 pt-5">
            <form
              onSubmit={searchForm.handleSubmit(handleSemanticSearch)}
              className="grid gap-3 sm:grid-cols-12"
              noValidate
            >
              <div className="sm:col-span-6 space-y-1.5">
                <Label htmlFor="search-query">Search Query</Label>
                <Input
                  id="search-query"
                  placeholder="Enter skills, technologies, or role keywords"
                  {...searchForm.register("query")}
                />
                {searchForm.formState.errors.query && (
                  <p className="text-xs text-red-400">
                    {searchForm.formState.errors.query.message}
                  </p>
                )}
              </div>

              <div className="sm:col-span-2 space-y-1.5">
                <Label htmlFor="search-sourceType">Source</Label>
                <select
                  id="search-sourceType"
                  className="flex h-9 w-full rounded-md border border-input bg-field px-3 text-sm text-foreground"
                  {...searchForm.register("sourceType")}
                >
                  <option value="ALL">All</option>
                  <option value="RESUME">RESUME</option>
                  <option value="JOB">JOB</option>
                </select>
              </div>

              <div className="sm:col-span-2 space-y-1.5">
                <Label htmlFor="search-topK">Top-K</Label>
                <Input
                  id="search-topK"
                  type="number"
                  min={1}
                  max={20}
                  {...searchForm.register("topK")}
                />
              </div>

              <div className="sm:col-span-2 flex items-end">
                <Button
                  type="submit"
                  className="w-full"
                  disabled={searchMutation.isPending}
                >
                  {searchMutation.isPending ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <Search className="h-4 w-4" />
                  )}
                  Search
                </Button>
              </div>
            </form>

            {searchError && (
              <div
                role="alert"
                className="rounded-md border border-red-900/70 bg-red-950/40 px-3 py-2.5 text-sm text-red-200"
              >
                {searchError}
              </div>
            )}

            {searchResult ? (
              searchResult.sources.length === 0 ? (
                <EmptyState
                  icon={Search}
                  title="No matching chunks found"
                  description="No authorized document excerpts matched your query threshold."
                />
              ) : (
                <div className="space-y-3">
                  <div className="flex items-center justify-between text-xs text-muted-foreground">
                    <span>
                      Query: <strong className="text-foreground">{searchResult.query}</strong>
                    </span>
                    <Badge variant="secondary">{searchResult.retrievedChunks} chunks</Badge>
                  </div>
                  <SourceCitationsList sources={searchResult.sources} />
                </div>
              )
            ) : (
              <EmptyState
                icon={Search}
                title="Search indexed context"
                description="Run a semantic query to inspect matching document excerpts and similarity scores."
              />
            )}
          </CardContent>
        </Card>
      )}
    </div>
  );
}
