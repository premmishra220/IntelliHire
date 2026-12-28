export type Role = "ADMIN" | "RECRUITER" | "CANDIDATE";

export type ApplicationStatus =
  | "APPLIED"
  | "SHORTLISTED"
  | "INTERVIEW"
  | "REJECTED"
  | "SELECTED";

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  message: string;
}

export interface PagedResponseDTO<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface UserResponseDTO {
  id: number;
  fullName: string;
  email: string;
  role: Role;
  enabled: boolean;
  emailVerified: boolean;
  createdAt: string;
}

export interface AuthResponseDTO {
  accessToken: string;
  tokenType: string;
  expiresInMs: number;
  user: UserResponseDTO;
}

export interface MessageResponseDTO {
  message: string;
}
