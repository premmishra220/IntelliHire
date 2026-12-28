import { apiClient, withAiTimeout } from "@/api/client";
import type { PagedResponseDTO } from "@/types/api";
import type { EmbeddingSourceType } from "@/types/assistant";
import type {
  EmbeddingSyncStatusDTO,
  InterviewGenerationSource,
  InterviewQuestionGenerateRequestDTO,
  InterviewQuestionSetResponseDTO,
  QuestionDifficulty,
  ScopedQuestionGenerationRequestDTO,
  VectorSearchResultDTO,
} from "@/types/aiTools";

export const aiToolsApi = {
  async generateQuestions(
    payload: InterviewQuestionGenerateRequestDTO
  ): Promise<InterviewQuestionSetResponseDTO> {
    const { data } = await apiClient.post<InterviewQuestionSetResponseDTO>(
      "/api/interview/questions/generate",
      payload,
      withAiTimeout()
    );
    return data;
  },

  async generateResumeQuestions(
    resumeId: number,
    options?: ScopedQuestionGenerationRequestDTO
  ): Promise<InterviewQuestionSetResponseDTO> {
    const { data } = await apiClient.post<InterviewQuestionSetResponseDTO>(
      `/api/interview/questions/generate/resume/${resumeId}`,
      options ?? {},
      withAiTimeout()
    );
    return data;
  },

  async generateJobQuestions(
    jobId: number,
    options?: ScopedQuestionGenerationRequestDTO
  ): Promise<InterviewQuestionSetResponseDTO> {
    const { data } = await apiClient.post<InterviewQuestionSetResponseDTO>(
      `/api/interview/questions/generate/job/${jobId}`,
      options ?? {},
      withAiTimeout()
    );
    return data;
  },

  async getQuestionSetById(id: number): Promise<InterviewQuestionSetResponseDTO> {
    const { data } = await apiClient.get<InterviewQuestionSetResponseDTO>(
      `/api/interview/questions/${id}`
    );
    return data;
  },

  async getQuestionHistory(params: {
    sourceType?: InterviewGenerationSource;
    resumeId?: number;
    jobId?: number;
    difficulty?: QuestionDifficulty;
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<InterviewQuestionSetResponseDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<InterviewQuestionSetResponseDTO>>(
      "/api/interview/questions",
      { params }
    );
    return data;
  },

  async searchResumesVector(params: {
    query: string;
    topK?: number;
    minSimilarity?: number;
    candidateId?: number;
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<VectorSearchResultDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<VectorSearchResultDTO>>(
      "/api/search/resumes",
      withAiTimeout({ params })
    );
    return data;
  },

  async searchJobsVector(params: {
    query: string;
    topK?: number;
    minSimilarity?: number;
    ownJobsOnly?: boolean;
    includeInactive?: boolean;
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<VectorSearchResultDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<VectorSearchResultDTO>>(
      "/api/search/jobs",
      withAiTimeout({ params })
    );
    return data;
  },

  async searchSimilarity(params: {
    query: string;
    sourceType?: EmbeddingSourceType;
    topK?: number;
    minSimilarity?: number;
    candidateId?: number;
    ownJobsOnly?: boolean;
    includeInactive?: boolean;
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<VectorSearchResultDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<VectorSearchResultDTO>>(
      "/api/search/similarity",
      withAiTimeout({ params })
    );
    return data;
  },

  async getEmbeddingStatus(
    sourceType: EmbeddingSourceType,
    sourceId: number
  ): Promise<EmbeddingSyncStatusDTO> {
    const { data } = await apiClient.get<EmbeddingSyncStatusDTO>("/api/embeddings/status", {
      params: { sourceType, sourceId },
    });
    return data;
  },

  async syncResumeEmbeddings(resumeId: number): Promise<EmbeddingSyncStatusDTO> {
    const { data } = await apiClient.post<EmbeddingSyncStatusDTO>(
      `/api/embeddings/resumes/${resumeId}/sync`,
      undefined,
      withAiTimeout()
    );
    return data;
  },

  async syncJobEmbeddings(jobId: number): Promise<EmbeddingSyncStatusDTO> {
    const { data } = await apiClient.post<EmbeddingSyncStatusDTO>(
      `/api/embeddings/jobs/${jobId}/sync`,
      undefined,
      withAiTimeout()
    );
    return data;
  },
};
