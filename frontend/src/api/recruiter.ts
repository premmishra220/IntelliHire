import { apiClient, withAiTimeout } from "@/api/client";
import type { ApplicationStatus, PagedResponseDTO } from "@/types/api";
import type {
  CandidateResponseDTO,
  JobDescriptionResponseDTO,
  ResumeSummaryDTO,
} from "@/types/dashboard";
import type {
  CandidateRankingDTO,
  RankingSortField,
  ResumeJobMatchDTO,
  SemanticMatchDTO,
} from "@/types/recruiter";

export const recruiterApi = {
  async getJobRankings(
    jobId: number,
    params: {
      status?: ApplicationStatus;
      candidateId?: number;
      keyword?: string;
      includeSemantic?: boolean;
      page?: number;
      size?: number;
      sortBy?: RankingSortField;
      sortDir?: "asc" | "desc";
    }
  ): Promise<PagedResponseDTO<CandidateRankingDTO>> {
    const config = params.includeSemantic ? withAiTimeout({ params }) : { params };
    const { data } = await apiClient.get<PagedResponseDTO<CandidateRankingDTO>>(
      `/api/recruiters/jobs/${jobId}/rankings`,
      config
    );
    return data;
  },

  async getCandidateRankingForJob(
    jobId: number,
    candidateId: number,
    includeSemantic = false
  ): Promise<CandidateRankingDTO> {
    const config = includeSemantic
      ? withAiTimeout({ params: { includeSemantic } })
      : { params: { includeSemantic } };
    const { data } = await apiClient.get<CandidateRankingDTO>(
      `/api/recruiters/jobs/${jobId}/rankings/${candidateId}`,
      config
    );
    return data;
  },

  async matchResumeRuleBased(resumeId: number, jobId: number): Promise<ResumeJobMatchDTO> {
    const { data } = await apiClient.post<ResumeJobMatchDTO>(
      `/api/matching/resume/${resumeId}/job/${jobId}`
    );
    return data;
  },

  async matchResumeSemantic(resumeId: number, jobId: number): Promise<SemanticMatchDTO> {
    const { data } = await apiClient.post<SemanticMatchDTO>(
      `/api/matching/semantic/resume/${resumeId}/job/${jobId}`,
      undefined,
      withAiTimeout()
    );
    return data;
  },

  async getApplicantCandidateDetails(applicationId: number): Promise<CandidateResponseDTO> {
    const { data } = await apiClient.get<CandidateResponseDTO>(
      `/api/recruiters/applications/${applicationId}/candidate`
    );
    return data;
  },

  async listCandidates(): Promise<CandidateResponseDTO[]> {
    const { data } = await apiClient.get<CandidateResponseDTO[]>("/api/candidates");
    return data;
  },

  async searchCandidatesByName(keyword: string): Promise<CandidateResponseDTO[]> {
    const { data } = await apiClient.get<CandidateResponseDTO[]>("/api/candidates/search/name", {
      params: { keyword },
    });
    return data;
  },

  async searchCandidatesByEmail(email: string): Promise<CandidateResponseDTO> {
    const { data } = await apiClient.get<CandidateResponseDTO>("/api/candidates/search/email", {
      params: { email },
    });
    return data;
  },

  async searchCandidatesBySkill(keyword: string): Promise<CandidateResponseDTO[]> {
    const { data } = await apiClient.get<CandidateResponseDTO[]>("/api/candidates/search/skill", {
      params: { keyword },
    });
    return data;
  },

  async getCandidateResumes(candidateId: number): Promise<ResumeSummaryDTO[]> {
    const { data } = await apiClient.get<ResumeSummaryDTO[]>(
      `/api/candidates/${candidateId}/resumes`
    );
    return data;
  },

  async listAllJobs(): Promise<JobDescriptionResponseDTO[]> {
    const { data } = await apiClient.get<JobDescriptionResponseDTO[]>("/api/jobs");
    return data;
  },
};
