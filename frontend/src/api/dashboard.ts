import { apiClient, withAiTimeout } from "@/api/client";
import type { ApplicationStatus, PagedResponseDTO, Role, UserResponseDTO } from "@/types/api";
import type {
  AdminDashboardDTO,
  AssistantHealthResponseDTO,
  CandidateDashboardDTO,
  CandidateProfileRequestDTO,
  CandidateResponseDTO,
  JobApplicationResponseDTO,
  JobDescriptionResponseDTO,
  RecruiterDashboardDTO,
  RecruiterRequestDTO,
  RecruiterResponseDTO,
  ResumeSummaryDTO,
  ResumeUploadResponseDTO,
  UploadResumePayload,
} from "@/types/dashboard";

export const dashboardApi = {
  async getCandidateDashboard(): Promise<CandidateDashboardDTO> {
    const { data } = await apiClient.get<CandidateDashboardDTO>("/api/candidates/dashboard");
    return data;
  },

  async createCandidateProfile(payload: CandidateProfileRequestDTO): Promise<CandidateResponseDTO> {
    const { data } = await apiClient.post<CandidateResponseDTO>("/api/candidates/profile", payload);
    return data;
  },

  async getCandidateApplications(params: {
    status?: ApplicationStatus;
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<JobApplicationResponseDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<JobApplicationResponseDTO>>(
      "/api/candidates/dashboard/applications",
      { params }
    );
    return data;
  },

  async getCandidateResumes(params: {
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<ResumeSummaryDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<ResumeSummaryDTO>>(
      "/api/candidates/dashboard/resumes",
      { params }
    );
    return data;
  },

  async uploadResume(payload: UploadResumePayload): Promise<ResumeUploadResponseDTO> {
    const formData = new FormData();
    formData.append("file", payload.file);
    if (payload.candidateName?.trim()) {
      formData.append("candidateName", payload.candidateName.trim());
    }
    if (payload.email?.trim()) {
      formData.append("email", payload.email.trim());
    }
    if (typeof payload.candidateId === "number" && payload.candidateId > 0) {
      formData.append("candidateId", String(payload.candidateId));
    }

    const { data } = await apiClient.post<ResumeUploadResponseDTO>(
      "/api/resumes/upload",
      formData,
      withAiTimeout({
        onUploadProgress: (progressEvent) => {
          if (!payload.onUploadProgress) {
            return;
          }
          if (typeof progressEvent.total === "number" && progressEvent.total > 0) {
            const percent = Math.min(100, Math.round((progressEvent.loaded * 100) / progressEvent.total));
            payload.onUploadProgress(percent);
          }
        },
      })
    );
    return data;
  },

  async deleteResume(resumeId: number): Promise<void> {
    await apiClient.delete(`/api/resumes/${resumeId}`);
  },

  async getRecruiterDashboard(): Promise<RecruiterDashboardDTO> {
    const { data } = await apiClient.get<RecruiterDashboardDTO>("/api/recruiters/dashboard");
    return data;
  },

  async createRecruiterProfile(payload: RecruiterRequestDTO): Promise<RecruiterResponseDTO> {
    const { data } = await apiClient.post<RecruiterResponseDTO>("/api/recruiters/profile", payload);
    return data;
  },

  async getRecruiterJobs(params: {
    keyword?: string;
    active?: boolean;
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<JobDescriptionResponseDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<JobDescriptionResponseDTO>>(
      "/api/recruiters/dashboard/jobs",
      { params }
    );
    return data;
  },

  async updateRecruiterJobStatus(
    jobId: number,
    active: boolean
  ): Promise<JobDescriptionResponseDTO> {
    const { data } = await apiClient.patch<JobDescriptionResponseDTO>(
      `/api/recruiters/jobs/${jobId}/status`,
      { active }
    );
    return data;
  },

  async getRecruiterApplications(params: {
    status?: ApplicationStatus;
    jobId?: number;
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<JobApplicationResponseDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<JobApplicationResponseDTO>>(
      "/api/recruiters/dashboard/applications",
      { params }
    );
    return data;
  },

  async updateRecruiterApplicationStatus(
    applicationId: number,
    status: ApplicationStatus
  ): Promise<JobApplicationResponseDTO> {
    const { data } = await apiClient.patch<JobApplicationResponseDTO>(
      `/api/recruiters/applications/${applicationId}/status`,
      { status }
    );
    return data;
  },

  async getAdminDashboard(): Promise<AdminDashboardDTO> {
    const { data } = await apiClient.get<AdminDashboardDTO>("/api/admin/dashboard");
    return data;
  },

  async getAdminUsers(params: {
    keyword?: string;
    role?: Role;
    enabled?: boolean;
    page?: number;
    size?: number;
  }): Promise<PagedResponseDTO<UserResponseDTO>> {
    const { data } = await apiClient.get<PagedResponseDTO<UserResponseDTO>>("/api/admin/users", {
      params,
    });
    return data;
  },

  async updateAdminUserStatus(userId: number, enabled: boolean): Promise<UserResponseDTO> {
    const { data } = await apiClient.put<UserResponseDTO>(`/api/admin/users/${userId}/status`, {
      enabled,
    });
    return data;
  },

  async getAssistantHealth(): Promise<AssistantHealthResponseDTO> {
    const { data } = await apiClient.get<AssistantHealthResponseDTO>("/api/assistant/health");
    return data;
  },
};
