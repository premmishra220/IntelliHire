import { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { Database, Loader2, RefreshCw, Search } from "lucide-react";
import { toast } from "sonner";
import { aiToolsApi } from "@/api/aiTools";
import { extractApiErrorMessage } from "@/api/client";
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
import type { EmbeddingSourceType } from "@/types/assistant";
import type { EmbeddingSyncStatusDTO, VectorSearchResultDTO } from "@/types/aiTools";
import type { PagedResponseDTO } from "@/types/api";

type SearchScope = "SIMILARITY" | "RESUMES" | "JOBS";

export function VectorSearchPage() {
  const { user } = useAuth();
  const isCandidate = user?.role === "CANDIDATE";

  const [scope, setScope] = useState<SearchScope>("SIMILARITY");
  const [queryText, setQueryText] = useState("");
  const [submittedQuery, setSubmittedQuery] = useState("");
  const [topK, setTopK] = useState(10);
  const [minSimilarity, setMinSimilarity] = useState(0.25);
  const [ownJobsOnly, setOwnJobsOnly] = useState(false);
  const [page, setPage] = useState(0);

  const [syncSourceType, setSyncSourceType] = useState<EmbeddingSourceType>("RESUME");
  const [syncSourceId, setSyncSourceId] = useState("");
  const [syncStatus, setSyncStatus] = useState<EmbeddingSyncStatusDTO | null>(null);

  const searchQuery = useQuery({
    queryKey: [
      "vector-similarity-search",
      scope,
      submittedQuery,
      topK,
      minSimilarity,
      ownJobsOnly,
      page,
    ],
    queryFn: async (): Promise<PagedResponseDTO<VectorSearchResultDTO>> => {
      if (scope === "RESUMES") {
        return aiToolsApi.searchResumesVector({
          query: submittedQuery,
          topK,
          minSimilarity,
          page,
          size: 10,
        });
      }
      if (scope === "JOBS") {
        return aiToolsApi.searchJobsVector({
          query: submittedQuery,
          topK,
          minSimilarity,
          ownJobsOnly: isCandidate ? false : ownJobsOnly,
          page,
          size: 10,
        });
      }
      return aiToolsApi.searchSimilarity({
        query: submittedQuery,
        topK,
        minSimilarity,
        ownJobsOnly: isCandidate ? false : ownJobsOnly,
        page,
        size: 10,
      });
    },
    enabled: submittedQuery.trim().length > 0,
  });

  const statusMutation = useMutation({
    mutationFn: ({ type, id }: { type: EmbeddingSourceType; id: number }) =>
      aiToolsApi.getEmbeddingStatus(type, id),
    onSuccess: (status) => {
      setSyncStatus(status);
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, "Unable to retrieve embedding status"));
    },
  });

  const syncMutation = useMutation({
    mutationFn: ({ type, id }: { type: EmbeddingSourceType; id: number }) =>
      type === "RESUME" ? aiToolsApi.syncResumeEmbeddings(id) : aiToolsApi.syncJobEmbeddings(id),
    onSuccess: (status) => {
      setSyncStatus(status);
      toast.success(
        `Synchronized ${status.chunkCount} chunks (${status.modelName ?? "embedding model"})`
      );
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, "Embedding synchronization failed"));
    },
  });

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = queryText.trim();
    if (!trimmed) {
      toast.error("Please enter a natural-language search query");
      return;
    }
    setPage(0);
    setSubmittedQuery(trimmed);
  };

  const parseSyncId = (): number | null => {
    const parsed = Number.parseInt(syncSourceId.trim(), 10);
    if (!Number.isFinite(parsed) || parsed <= 0) {
      toast.error("Enter a valid positive document ID");
      return null;
    }
    return parsed;
  };

  const results = searchQuery.data?.content ?? [];

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Semantic Retrieval"
        title="Vector Similarity Search & Embeddings"
        description="Search chunked document embeddings via cosine similarity and inspect or refresh vector sync metadata."
      />

      {/* Embedding Sync & Status Panel */}
      <Card>
        <CardHeader className="border-b border-border pb-4">
          <CardTitle>Document Embedding Synchronization</CardTitle>
          <CardDescription>
            Check index status via GET /api/embeddings/status or refresh chunked vectors for a resume or job.
          </CardDescription>
        </CardHeader>
        <CardContent className="space-y-4 pt-5">
          <div className="grid gap-3 sm:grid-cols-12">
            <div className="sm:col-span-3 space-y-1.5">
              <Label htmlFor="emb-type">Document Type</Label>
              <select
                id="emb-type"
                value={syncSourceType}
                onChange={(e) => setSyncSourceType(e.target.value as EmbeddingSourceType)}
                className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
              >
                <option value="RESUME">RESUME</option>
                <option value="JOB">JOB</option>
              </select>
            </div>

            <div className="sm:col-span-4 space-y-1.5">
              <Label htmlFor="emb-id">Document ID</Label>
              <Input
                id="emb-id"
                type="number"
                min={1}
                placeholder="Enter resume or job ID"
                value={syncSourceId}
                onChange={(e) => setSyncSourceId(e.target.value)}
              />
            </div>

            <div className="sm:col-span-5 flex items-end gap-2">
              <Button
                type="button"
                variant="outline"
                disabled={statusMutation.isPending || syncMutation.isPending}
                onClick={() => {
                  const id = parseSyncId();
                  if (id) {
                    statusMutation.mutate({ type: syncSourceType, id });
                  }
                }}
              >
                {statusMutation.isPending ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <Database className="h-4 w-4" />
                )}
                Check Status
              </Button>
              <Button
                type="button"
                disabled={statusMutation.isPending || syncMutation.isPending}
                onClick={() => {
                  const id = parseSyncId();
                  if (id) {
                    syncMutation.mutate({ type: syncSourceType, id });
                  }
                }}
              >
                {syncMutation.isPending ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <RefreshCw className="h-4 w-4" />
                )}
                Sync Embeddings
              </Button>
            </div>
          </div>

          {syncStatus && (
            <div className="grid gap-3 rounded-md border border-border bg-[#0d1016] p-4 text-xs sm:grid-cols-5">
              <div>
                <p className="text-muted-foreground">Status</p>
                <div className="mt-1">
                  <Badge variant={syncStatus.embedded ? "success" : "warning"}>
                    {syncStatus.embedded ? "Embedded" : "Not Indexed"}
                  </Badge>
                </div>
              </div>
              <div>
                <p className="text-muted-foreground">Target</p>
                <p className="mt-1 font-medium text-foreground">
                  {syncStatus.sourceType} #{syncStatus.sourceId}
                </p>
              </div>
              <div>
                <p className="text-muted-foreground">Chunks / Dimensions</p>
                <p className="mt-1 font-mono text-foreground tabular-nums">
                  {syncStatus.chunkCount} chunks · {syncStatus.dimensions ?? "—"} dims
                </p>
              </div>
              <div>
                <p className="text-muted-foreground">Model</p>
                <p className="mt-1 font-mono text-foreground">{syncStatus.modelName || "—"}</p>
              </div>
              <div>
                <p className="text-muted-foreground">Last Synced</p>
                <p className="mt-1 text-foreground">{formatShortDate(syncStatus.lastSyncedAt)}</p>
              </div>
            </div>
          )}
        </CardContent>
      </Card>

      {/* Cosine Similarity Search Panel */}
      <Card>
        <CardHeader className="border-b border-border pb-4">
          <CardTitle>Cosine Similarity Search</CardTitle>
          <CardDescription>
            Query MySQL-stored vector embeddings across resumes and job descriptions.
          </CardDescription>
        </CardHeader>
        <CardContent className="space-y-5 pt-5">
          <form onSubmit={handleSearch} className="grid gap-3 sm:grid-cols-12">
            <div className="sm:col-span-5 space-y-1.5">
              <Label htmlFor="vs-query">Query</Label>
              <Input
                id="vs-query"
                placeholder="Enter skills, experience, or role query"
                value={queryText}
                onChange={(e) => setQueryText(e.target.value)}
              />
            </div>

            <div className="sm:col-span-2 space-y-1.5">
              <Label htmlFor="vs-scope">Endpoint</Label>
              <select
                id="vs-scope"
                value={scope}
                onChange={(e) => setScope(e.target.value as SearchScope)}
                className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
              >
                <option value="SIMILARITY">All Documents</option>
                <option value="RESUMES">Resumes</option>
                <option value="JOBS">Jobs</option>
              </select>
            </div>

            <div className="sm:col-span-2 space-y-1.5">
              <Label htmlFor="vs-topK">Top-K</Label>
              <Input
                id="vs-topK"
                type="number"
                min={1}
                max={100}
                value={topK}
                onChange={(e) => setTopK(Number.parseInt(e.target.value, 10) || 10)}
              />
            </div>

            <div className="sm:col-span-1 space-y-1.5">
              <Label htmlFor="vs-minSim">Min</Label>
              <Input
                id="vs-minSim"
                type="number"
                step="0.05"
                min={-1}
                max={1}
                value={minSimilarity}
                onChange={(e) => setMinSimilarity(Number.parseFloat(e.target.value) || 0)}
              />
            </div>

            <div className="sm:col-span-2 flex items-end">
              <Button type="submit" className="w-full" disabled={searchQuery.isFetching}>
                {searchQuery.isFetching ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <Search className="h-4 w-4" />
                )}
                Search
              </Button>
            </div>

            {!isCandidate && scope !== "RESUMES" && (
              <div className="sm:col-span-12">
                <label className="inline-flex cursor-pointer items-center gap-2 text-xs text-muted-foreground">
                  <input
                    type="checkbox"
                    checked={ownJobsOnly}
                    onChange={(e) => setOwnJobsOnly(e.target.checked)}
                    className="h-3.5 w-3.5 accent-primary"
                  />
                  <span>Restrict job results to my own postings (ownJobsOnly)</span>
                </label>
              </div>
            )}
          </form>

          {!submittedQuery ? (
            <EmptyState
              icon={Search}
              title="Run a vector similarity query"
              description="Results are ranked by maximum chunk cosine similarity across authorized documents."
            />
          ) : searchQuery.isLoading ? (
            <div className="flex items-center justify-center gap-2 py-8 text-sm text-muted-foreground">
              <Loader2 className="h-4 w-4 animate-spin" />
              Embedding query and ranking matching chunks...
            </div>
          ) : searchQuery.isError ? (
            <EmptyState
              icon={RefreshCw}
              title="Vector search failed"
              description={extractApiErrorMessage(searchQuery.error)}
            />
          ) : results.length === 0 ? (
            <EmptyState
              icon={Search}
              title="No matching documents found"
              description="Lower minSimilarity or broaden your query terms."
            />
          ) : (
            <div className="rounded-md border border-border">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Rank</TableHead>
                    <TableHead>Document</TableHead>
                    <TableHead>Similarity</TableHead>
                    <TableHead>Chunks</TableHead>
                    <TableHead>Snippet</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {results.map((item) => (
                    <TableRow key={`${item.sourceType}-${item.sourceId}-${item.matchedChunkIndex}`}>
                      <TableCell className="font-mono font-semibold tabular-nums">
                        #{item.rank}
                      </TableCell>
                      <TableCell>
                        <div className="font-medium text-foreground">{item.title}</div>
                        <div className="mt-0.5 flex items-center gap-1.5">
                          <Badge variant={item.sourceType === "RESUME" ? "info" : "default"}>
                            {item.sourceType} #{item.sourceId}
                          </Badge>
                          <span className="text-xs text-muted-foreground">{item.modelName}</span>
                        </div>
                      </TableCell>
                      <TableCell className="font-mono font-semibold tabular-nums">
                        {(Math.max(0, item.similarityScore) * 100).toFixed(1)}%
                      </TableCell>
                      <TableCell className="font-mono text-xs text-muted-foreground tabular-nums">
                        {item.matchingChunksCount}/{item.totalChunks}
                      </TableCell>
                      <TableCell className="max-w-md text-xs text-muted-foreground">
                        {item.matchedSnippet}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
              {searchQuery.data && (
                <PaginationControls
                  page={searchQuery.data.page}
                  totalPages={searchQuery.data.totalPages}
                  totalElements={searchQuery.data.totalElements}
                  onPageChange={setPage}
                />
              )}
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
