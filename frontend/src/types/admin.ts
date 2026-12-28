export type AuditAction =
  | "USER_REGISTERED"
  | "USER_LOGIN_SUCCESS"
  | "EMAIL_VERIFIED"
  | "RESUME_UPLOADED"
  | "RESUME_DELETED"
  | "RESUME_AI_ANALYZED"
  | "JOB_CREATED"
  | "JOB_UPDATED"
  | "JOB_DELETED"
  | "JOB_STATUS_CHANGED"
  | "APPLICATION_SUBMITTED"
  | "APPLICATION_STATUS_CHANGED"
  | "APPLICATION_DELETED"
  | "CANDIDATE_PROFILE_UPDATED"
  | "RECRUITER_PROFILE_UPDATED"
  | "ADMIN_USER_STATUS_CHANGED"
  | "ADMIN_USER_ROLE_CHANGED"
  | "ADMIN_JOB_STATUS_CHANGED"
  | "INTERVIEW_QUESTIONS_GENERATED";

export interface AuditLogResponseDTO {
  id: number;
  userId: number | null;
  userEmail: string | null;
  userRole: string | null;
  action: AuditAction;
  entityType: string | null;
  entityId: number | null;
  description: string;
  ipAddress: string | null;
  createdAt: string;
}

export interface AdminJobActivityDTO {
  jobId: number;
  jobTitle: string;
  companyName: string;
  recruiterId: number | null;
  recruiterEmail: string | null;
  location: string | null;
  active: boolean;
  createdAt: string;
  totalApplications: number;
  appliedCount: number;
  shortlistedCount: number;
  interviewCount: number;
  selectedCount: number;
  rejectedCount: number;
}
