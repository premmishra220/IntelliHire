import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Loader2, RefreshCw, Search, Users } from "lucide-react";
import { extractApiErrorMessage } from "@/api/client";
import { recruiterApi } from "@/api/recruiter";
import { EmptyState } from "@/components/common/EmptyState";
import { PageHeader } from "@/components/common/PageHeader";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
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
import { ApplicantDetailDialog } from "@/features/recruiter/ApplicantDetailDialog";
import { formatShortDate } from "@/lib/utils";
import type { CandidateResponseDTO } from "@/types/dashboard";

type SearchMode = "ALL" | "NAME" | "EMAIL" | "SKILL";

export function CandidateSearchPage() {
  const [searchMode, setSearchMode] = useState<SearchMode>("ALL");
  const [searchTerm, setSearchTerm] = useState("");
  const [submittedMode, setSubmittedMode] = useState<SearchMode>("ALL");
  const [submittedTerm, setSubmittedTerm] = useState("");
  const [selectedCandidate, setSelectedCandidate] = useState<CandidateResponseDTO | null>(null);

  const candidatesQuery = useQuery({
    queryKey: ["recruiter-candidate-search", submittedMode, submittedTerm],
    queryFn: async (): Promise<CandidateResponseDTO[]> => {
      const term = submittedTerm.trim();
      if (submittedMode === "ALL" || !term) {
        return recruiterApi.listCandidates();
      }
      if (submittedMode === "NAME") {
        return recruiterApi.searchCandidatesByName(term);
      }
      if (submittedMode === "SKILL") {
        return recruiterApi.searchCandidatesBySkill(term);
      }
      const single = await recruiterApi.searchCandidatesByEmail(term);
      return [single];
    },
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    setSubmittedMode(searchMode);
    setSubmittedTerm(searchTerm);
  };

  const handleReset = () => {
    setSearchMode("ALL");
    setSearchTerm("");
    setSubmittedMode("ALL");
    setSubmittedTerm("");
  };

  const rows = candidatesQuery.data ?? [];

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Recruiter Workspace"
        title="Candidate Directory & Search"
        description="Search candidates by name, email address, or linked resume skills."
      />

      <section className="rounded-lg border border-border bg-card p-4">
        <form onSubmit={handleSubmit} className="grid gap-3 sm:grid-cols-12">
          <div className="sm:col-span-3 space-y-1.5">
            <Label htmlFor="cand-search-mode">Search By</Label>
            <select
              id="cand-search-mode"
              value={searchMode}
              onChange={(e) => setSearchMode(e.target.value as SearchMode)}
              className="flex h-9 w-full rounded-md border border-input bg-[#0d1016] px-3 text-sm text-foreground"
            >
              <option value="ALL">All Candidates</option>
              <option value="NAME">Full Name</option>
              <option value="EMAIL">Email Address</option>
              <option value="SKILL">Resume Skill</option>
            </select>
          </div>

          <div className="sm:col-span-6 space-y-1.5">
            <Label htmlFor="cand-search-input">Search Keyword</Label>
            <Input
              id="cand-search-input"
              disabled={searchMode === "ALL"}
              placeholder={
                searchMode === "ALL"
                  ? "Select a search filter to query"
                  : searchMode === "EMAIL"
                  ? "Enter candidate email address"
                  : searchMode === "SKILL"
                  ? "Enter technical skill"
                  : "Enter candidate name"
              }
              value={searchTerm}
              onChange={(e) => setSearchTerm(e.target.value)}
            />
          </div>

          <div className="sm:col-span-3 flex items-end gap-2">
            <Button type="submit" className="flex-1" disabled={candidatesQuery.isFetching}>
              <Search className="h-4 w-4" />
              Search
            </Button>
            <Button type="button" variant="outline" onClick={handleReset}>
              Reset
            </Button>
          </div>
        </form>
      </section>

      <section className="rounded-lg border border-border bg-card">
        {candidatesQuery.isLoading ? (
          <div className="flex items-center justify-center gap-2 p-10 text-sm text-muted-foreground">
            <Loader2 className="h-4 w-4 animate-spin" />
            Loading candidates...
          </div>
        ) : candidatesQuery.isError ? (
          <div className="p-6">
            <EmptyState
              icon={RefreshCw}
              title="No matching candidate found"
              description={extractApiErrorMessage(candidatesQuery.error)}
              action={
                <Button variant="outline" onClick={handleReset}>
                  View All Candidates
                </Button>
              }
            />
          </div>
        ) : rows.length === 0 ? (
          <div className="p-6">
            <EmptyState
              icon={Users}
              title="No candidates found"
              description="Try adjusting your name, email, or skill search term."
            />
          </div>
        ) : (
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Candidate</TableHead>
                <TableHead>Role &amp; Experience</TableHead>
                <TableHead>Location</TableHead>
                <TableHead>Resumes</TableHead>
                <TableHead>Joined</TableHead>
                <TableHead className="text-right">Profile</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {rows.map((cand) => (
                <TableRow key={cand.id}>
                  <TableCell>
                    <div className="font-medium text-foreground">{cand.fullName}</div>
                    <div className="text-xs text-muted-foreground">{cand.email}</div>
                  </TableCell>
                  <TableCell>
                    <div className="text-sm text-foreground">
                      {cand.currentDesignation || "Not specified"}
                    </div>
                    <div className="text-xs text-muted-foreground">
                      {cand.experience || "Experience unlisted"}
                    </div>
                  </TableCell>
                  <TableCell className="text-muted-foreground">
                    {cand.location || "Unspecified"}
                  </TableCell>
                  <TableCell>
                    <Badge variant="secondary" className="tabular-nums">
                      {cand.resumes?.length ?? 0} linked
                    </Badge>
                  </TableCell>
                  <TableCell className="text-xs text-muted-foreground">
                    {formatShortDate(cand.createdAt)}
                  </TableCell>
                  <TableCell className="text-right">
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => setSelectedCandidate(cand)}
                    >
                      View Resumes
                    </Button>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </section>

      <ApplicantDetailDialog
        open={selectedCandidate !== null}
        onOpenChange={(open) => {
          if (!open) {
            setSelectedCandidate(null);
          }
        }}
        candidate={selectedCandidate}
      />
    </div>
  );
}
