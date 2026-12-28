import type { ApplicationStatus } from "@/types/api";

export type RankingSortField =
  | "matchScore"
  | "candidateRank"
  | "ruleBasedMatchScore"
  | "semanticMatchScore"
  | "appliedAt"
  | "candidateName"
  | "status";

export interface CandidateRankingDTO {
  candidateRank: number;
  applicationId: number;
  candidateId: number;
  candidateName: string;
  resumeId: number | null;
  jobId: number;
  jobTitle: string;
  matchScore: number;
  ruleBasedMatchScore: number | null;
  semanticMatchScore: number | null;
  experienceMatchScore: number | null;
  candidateExperience: string | null;
  matchedSkills: string[];
  missingSkills: string[];
  relevantExperience: string[];
  applicationStatus: ApplicationStatus;
  appliedAt: string;
  resumeDataValid: boolean;
  scoreSource: string;
  rankingExplanation: string;
}

export interface ResumeJobMatchDTO {
  resumeId: number;
  jobId: number;
  candidateName: string;
  jobTitle: string;
  matchedSkills: string[];
  missingSkills: string[];
  matchPercentage: number;
  matchExplanation: string;
}

export interface SemanticMatchDTO {
  semanticMatchScore: number | null;
  relevantExperience: string[];
  matchingStrengths: string[];
  skillGaps: string[];
  explanation: string;
}
