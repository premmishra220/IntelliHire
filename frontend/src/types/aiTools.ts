import type { EmbeddingSourceType } from "@/types/assistant";

export type QuestionDifficulty = "EASY" | "MEDIUM" | "HARD";

export type QuestionCategory =
  | "Technical"
  | "HR"
  | "Project-Based"
  | "Experience-Based"
  | "Problem-Solving";

export type InterviewGenerationSource = "RESUME" | "JOB" | "RESUME_AND_JOB";

export interface InterviewQuestionItemDTO {
  id: number;
  questionOrder: number;
  question: string;
  category: QuestionCategory;
  difficulty: QuestionDifficulty;
  relatedSkill: string;
  whyGenerated: string;
  expectedAnswerPoints: string[];
  evaluationCriteria: string[];
}

export interface InterviewQuestionSetResponseDTO {
  id: number;
  sourceType: InterviewGenerationSource;
  resumeId: number | null;
  jobId: number | null;
  targetRoleOrTitle: string;
  requestedDifficulty: QuestionDifficulty | null;
  requestedCount: number;
  generatedCount: number;
  createdAt: string;
  questions: InterviewQuestionItemDTO[];
}

export interface InterviewQuestionGenerateRequestDTO {
  resumeId?: number;
  jobId?: number;
  questionCount?: number;
  difficulty?: QuestionDifficulty;
  categories?: QuestionCategory[];
}

export interface ScopedQuestionGenerationRequestDTO {
  questionCount?: number;
  difficulty?: QuestionDifficulty;
  categories?: QuestionCategory[];
}

export interface VectorSearchResultDTO {
  rank: number;
  sourceType: EmbeddingSourceType;
  sourceId: number;
  candidateId: number | null;
  title: string;
  similarityScore: number;
  matchedChunkIndex: number;
  matchingChunksCount: number;
  totalChunks: number;
  matchedSnippet: string;
  modelName: string;
  indexedAt: string;
}

export interface EmbeddingSyncStatusDTO {
  sourceType: EmbeddingSourceType;
  sourceId: number;
  candidateId: number | null;
  embedded: boolean;
  chunkCount: number;
  dimensions: number | null;
  modelName: string | null;
  contentHash: string | null;
  lastSyncedAt: string | null;
}
