import type { ApplicationStatus, UserResponseDTO } from "@/types/api";

export interface CandidateProfileSummaryDTO {
  id: number;
  userId: number;
  fullName: string;
  email: string;
  phone: string | null;
  location: string | null;
  experience: string | null;
  currentDesignation: string | null;
  education: string | null;
  createdAt: string;
}

export interface CandidateProfileRequestDTO {
  fullName?: string;
  phone?: string;
  location?: string;
  experience?: string;
  currentDesignation?: string;
  education?: string;
}

export interface CandidateResponseDTO extends Omit<CandidateProfileSummaryDTO, "userId"> {
  userId?: number;
  resumes?: ResumeSummaryDTO[];
}

export interface CandidateApplicationStatsDTO {
  totalApplications: number;
  appliedCount: number;
  shortlistedCount: number;
  interviewCount: number;
  selectedCount: number;
  rejectedCount: number;
}

export interface JobApplicationResponseDTO {
  id: number;
  candidateId: number;
  candidateName: string;
  candidateEmail: string;
  jobId: number;
  jobTitle: string;
  companyName: string;
  resumeId: number;
  resumeFileName: string;
  status: ApplicationStatus;
  appliedAt: string;
  updatedAt: string;
}

export interface ResumeSummaryDTO {
  id: number;
  originalFileName: string;
  fileType: string;
  fileSize: number;
  uploadedAt: string;
  textExtracted: boolean;
}

export interface ResumeUploadResponseDTO {
  id: number;
  candidateName: string | null;
  email: string | null;
  originalFileName: string;
  storedFileName: string;
  fileType: string;
  fileSize: number;
  uploadedAt: string;
  extractedText: string | null;
}

export interface UploadResumePayload {
  file: File;
  candidateName?: string;
  email?: string;
  candidateId?: number;
  onUploadProgress?: (progressPercent: number) => void;
}

export interface CandidateDashboardDTO {
  profile: CandidateProfileSummaryDTO;
  applicationStats: CandidateApplicationStatsDTO;
  recentApplications: JobApplicationResponseDTO[];
  uploadedResumes: ResumeSummaryDTO[];
}

export interface RecruiterResponseDTO {
  id: number;
  userId: number;
  fullName: string;
  email: string;
  companyName: string;
  companyWebsite: string | null;
  companyDescription: string | null;
  industry: string | null;
  companyLocation: string | null;
  recruiterDesignation: string | null;
  contactInfo: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface RecruiterRequestDTO {
  companyName: string;
  companyWebsite?: string;
  companyDescription?: string;
  industry?: string;
  companyLocation?: string;
  recruiterDesignation?: string;
  contactInfo?: string;
}

export interface RecruiterDashboardStatsDTO {
  totalJobs: number;
  activeJobs: number;
  totalApplications: number;
  shortlistedCount: number;
  interviewCount: number;
  selectedCount: number;
  rejectedCount: number;
}

export interface JobDescriptionResponseDTO {
  id: number;
  recruiterId: number | null;
  jobTitle: string;
  companyName: string;
  jobDescription: string;
  requiredSkills: string;
  experienceRequired: string | null;
  location: string | null;
  employmentType: string | null;
  createdAt: string;
  active: boolean;
}

export interface RecruiterDashboardDTO {
  profile: RecruiterResponseDTO;
  statistics: RecruiterDashboardStatsDTO;
  recentJobs: JobDescriptionResponseDTO[];
  recentApplications: JobApplicationResponseDTO[];
}

export interface AdminDashboardStatsDTO {
  totalUsers: number;
  enabledUsers: number;
  adminUsers: number;
  recruiterUsers: number;
  candidateUsers: number;
  totalCandidates: number;
  totalRecruiters: number;
  totalResumes: number;
  totalJobs: number;
  activeJobs: number;
  inactiveJobs: number;
  totalApplications: number;
  appliedCount: number;
  shortlistedCount: number;
  interviewCount: number;
  selectedCount: number;
  rejectedCount: number;
}

export interface AdminDashboardDTO {
  statistics: AdminDashboardStatsDTO;
  recentUsers: UserResponseDTO[];
  recentApplications: JobApplicationResponseDTO[];
  recentJobs: JobDescriptionResponseDTO[];
}

export interface AssistantHealthResponseDTO {
  status: string;
  chatModel: string;
  embeddingModel: string;
  indexedChunksCount: number;
  indexedResumeChunksCount: number;
  indexedJobChunksCount: number;
  conversationHistoryEnabled: boolean;
}
