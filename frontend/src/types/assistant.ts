export type EmbeddingSourceType = "RESUME" | "JOB";

export interface AssistantSourceDTO {
  sourceType: EmbeddingSourceType;
  sourceId: number;
  candidateId: number | null;
  title: string;
  chunkIndex: number;
  similarityScore: number;
  excerpt: string;
}

export interface AssistantChatRequestDTO {
  question: string;
  topK?: number;
  minSimilarity?: number;
  sourceType?: EmbeddingSourceType;
  candidateId?: number;
  resumeId?: number;
  jobId?: number;
  conversationId?: string;
}

export interface AssistantChatResponseDTO {
  answer: string;
  sources: AssistantSourceDTO[];
  model: string;
  retrievedChunks: number;
  contextSufficient: boolean;
  conversationId: string | null;
}

export interface AssistantSearchRequestDTO {
  query: string;
  topK?: number;
  minSimilarity?: number;
  sourceType?: EmbeddingSourceType;
  candidateId?: number;
  resumeId?: number;
  jobId?: number;
}

export interface AssistantSearchResponseDTO {
  query: string;
  retrievedChunks: number;
  sources: AssistantSourceDTO[];
}

export interface ChatTurnMessage {
  id: string;
  role: "user" | "assistant";
  content: string;
  timestamp: string;
  model?: string;
  retrievedChunks?: number;
  contextSufficient?: boolean;
  sources?: AssistantSourceDTO[];
  error?: string;
}

export interface StoredConversationThread {
  id: string;
  title: string;
  backendConversationId: string | null;
  updatedAt: string;
  messages: ChatTurnMessage[];
}
