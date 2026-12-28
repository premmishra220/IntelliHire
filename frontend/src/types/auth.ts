import type { Role } from "@/types/api";

export type SelfRegisterRole = Extract<Role, "CANDIDATE" | "RECRUITER">;

export interface RegisterRequestDTO {
  fullName: string;
  email: string;
  password: string;
  role: SelfRegisterRole;
}

export interface LoginRequestDTO {
  email: string;
  password: string;
}

export interface VerifyEmailRequestDTO {
  email: string;
  otp: string;
}

export interface ResendOtpRequestDTO {
  email: string;
}

export interface ForgotPasswordRequestDTO {
  email: string;
}

export interface ResetPasswordRequestDTO {
  token: string;
  newPassword: string;
}
