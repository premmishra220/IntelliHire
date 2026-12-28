import { apiClient } from "@/api/client";
import type { PagedResponseDTO } from "@/types/api";
import type { AdminJobActivityDTO, AuditAction, AuditLogResponseDTO } from "@/types/admin";
import type {
  CandidateResponseDTO,
  JobDescriptionResponseDTO,
  RecruiterResponseDTO,
  ResumeSummaryDTO,
} from "@/types/dashboard";

export const adminApi = {
  async getCandidates(params: {
    keyword?: string;
    location?: string;
    skill?: string;
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<CandidateResponseDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<CandidateResponseDTO>>(
      "/api/admin/candidates",
      { params }
    );
    return data;
  },

  async getCandidateResumes(
    candidateId: number,
    params?: { page?: number; size?: number }
  ): Promise<PagedResponseDTO<ResumeSummaryDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<ResumeSummaryDTO>>(
      `/api/admin/candidates/${candidateId}/resumes`,
      { params }
    );
    return data;
  },

  async getRecruiters(params: {
    keyword?: string;
    industry?: string;
    location?: string;
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<RecruiterResponseDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<RecruiterResponseDTO>>(
      "/api/admin/recruiters",
      { params }
    );
    return data;
  },

  async getRecruiterJobs(
    recruiterId: number,
    params?: { keyword?: string; active?: boolean; page?: number; size?: number }
  ): Promise<PagedResponseDTO<JobDescriptionResponseDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<JobDescriptionResponseDTO>>(
      `/api/admin/recruiters/${recruiterId}/jobs`,
      { params }
    );
    return data;
  },

  async getJobActivity(params: {
    keyword?: string;
    active?: boolean;
    location?: string;
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<AdminJobActivityDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<AdminJobActivityDTO>>(
      "/api/admin/jobs/activity",
      { params }
    );
    return data;
  },

  async updateJobStatus(jobId: number, active: boolean): Promise<JobDescriptionResponseDTO> {
    const { data } = await apiClient.patch<JobDescriptionResponseDTO>(
      `/api/admin/jobs/${jobId}/status`,
      { active }
    );
    return data;
  },

  async getAuditLogs(params: {
    userId?: number;
    action?: AuditAction;
    entityType?: string;
    keyword?: string;
    startDate?: string;
    endDate?: string;
    page?: number;
    size?: number;
    sortDir?: "asc" | "desc";
  }): Promise<PagedResponseDTO<AuditLogResponseDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<AuditLogResponseDTO>>(
      "/api/admin/audit-logs",
      { params }
    );
    return data;
  },

  async getAuditLogById(id: number): Promise<AuditLogResponseDTO> {
    const { data } = await apiClient.get<AuditLogResponseDTO>(`/api/admin/audit-logs/${id}`);
    return data;
  },
};
