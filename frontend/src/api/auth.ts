import { apiClient, getStoredAccessToken } from "@/api/client";
import type { AuthResponseDTO, MessageResponseDTO, UserResponseDTO } from "@/types/api";
import type {
  ForgotPasswordRequestDTO,
  LoginRequestDTO,
  RegisterRequestDTO,
  ResendOtpRequestDTO,
  ResetPasswordRequestDTO,
  VerifyEmailRequestDTO,
} from "@/types/auth";

export const authApi = {
  async register(payload: RegisterRequestDTO): Promise<AuthResponseDTO> {
    const { data } = await apiClient.post<AuthResponseDTO>("/api/auth/register", payload);
    return data;
  },

  async login(payload: LoginRequestDTO): Promise<AuthResponseDTO> {
    const { data } = await apiClient.post<AuthResponseDTO>("/api/auth/login", payload);
    return data;
  },

  async verifyEmail(payload: VerifyEmailRequestDTO): Promise<MessageResponseDTO> {
    const { data } = await apiClient.post<MessageResponseDTO>("/api/auth/verify-email", payload);
    return data;
  },

  async resendOtp(payload: ResendOtpRequestDTO): Promise<MessageResponseDTO> {
    const { data } = await apiClient.post<MessageResponseDTO>("/api/auth/resend-otp", payload);
    return data;
  },

  async forgotPassword(payload: ForgotPasswordRequestDTO): Promise<MessageResponseDTO> {
    const { data } = await apiClient.post<MessageResponseDTO>("/api/auth/forgot-password", payload);
    return data;
  },

  async resetPassword(payload: ResetPasswordRequestDTO): Promise<MessageResponseDTO> {
    const { data } = await apiClient.post<MessageResponseDTO>("/api/auth/reset-password", payload);
    return data;
  },

  async getCurrentUser(): Promise<UserResponseDTO> {
    const { data } = await apiClient.get<UserResponseDTO>("/api/auth/me");
    return data;
  },

  async logout(): Promise<MessageResponseDTO | null> {
    const token = getStoredAccessToken();
    if (!token) {
      return null;
    }
    const { data } = await apiClient.post<MessageResponseDTO>("/api/auth/logout");
    return data;
  },
};
