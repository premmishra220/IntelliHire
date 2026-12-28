import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { AxiosError, AxiosHeaders } from "axios";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { authApi } from "@/api/auth";
import { getStoredAccessToken, setStoredSession } from "@/api/client";
import { dashboardApi } from "@/api/dashboard";
import { AuthProvider } from "@/auth/AuthContext";
import { AppRoutes } from "@/routes/AppRouter";
import type { AuthResponseDTO, UserResponseDTO } from "@/types/api";

vi.mock("@/api/auth", () => ({
  authApi: {
    register: vi.fn(),
    login: vi.fn(),
    verifyEmail: vi.fn(),
    resendOtp: vi.fn(),
    forgotPassword: vi.fn(),
    resetPassword: vi.fn(),
    getCurrentUser: vi.fn(),
    logout: vi.fn(),
  },
}));

vi.mock("@/api/dashboard", () => ({
  dashboardApi: {
    getCandidateDashboard: vi.fn(),
    createCandidateProfile: vi.fn(),
    getCandidateApplications: vi.fn(),
    getCandidateResumes: vi.fn(),
    getRecruiterDashboard: vi.fn(),
    createRecruiterProfile: vi.fn(),
    getRecruiterJobs: vi.fn(),
    updateRecruiterJobStatus: vi.fn(),
    getRecruiterApplications: vi.fn(),
    updateRecruiterApplicationStatus: vi.fn(),
    getAdminDashboard: vi.fn(),
    getAdminUsers: vi.fn(),
    updateAdminUserStatus: vi.fn(),
    getAssistantHealth: vi.fn(),
  },
}));

function makeJwt(expOffsetSec: number): string {
  const header = btoa(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const payload = btoa(JSON.stringify({ sub: "user@example.com", exp: Math.floor(Date.now() / 1000) + expOffsetSec }));
  return `${header}.${payload}.sig`;
}

function makeUser(overrides?: Partial<UserResponseDTO>): UserResponseDTO {
  return {
    id: 1,
    fullName: "Prem Mishra",
    email: "prem@example.com",
    role: "CANDIDATE",
    enabled: true,
    emailVerified: true,
    createdAt: "2026-12-12T00:00:00",
    ...overrides,
  };
}

function makeAxiosError(status: number, message: string): AxiosError {
  return new AxiosError(
    message,
    "ERR_BAD_REQUEST",
    { headers: new AxiosHeaders() },
    null,
    {
      status,
      statusText: "Error",
      headers: {},
      config: { headers: new AxiosHeaders() },
      data: { message },
    }
  );
}

function renderApp(initialEntries: string[], queryClient?: QueryClient) {
  const client =
    queryClient ??
    new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    });

  return {
    queryClient: client,
    ...render(
      <QueryClientProvider client={client}>
        <AuthProvider>
          <MemoryRouter initialEntries={initialEntries}>
            <AppRoutes />
          </MemoryRouter>
        </AuthProvider>
      </QueryClientProvider>
    ),
  };
}

describe("Authentication flows & role-based routing", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    setStoredSession(null);
    vi.mocked(dashboardApi.getCandidateDashboard).mockResolvedValue({
      profile: {
        id: 10,
        userId: 1,
        fullName: "Prem Mishra",
        email: "prem@example.com",
        phone: null,
        location: "Pune",
        experience: "2 years",
        currentDesignation: "Java Engineer",
        education: "B.Tech",
        createdAt: "2026-12-12T00:00:00",
      },
      applicationStats: {
        totalApplications: 3,
        appliedCount: 1,
        shortlistedCount: 1,
        interviewCount: 1,
        selectedCount: 0,
        rejectedCount: 0,
      },
      recentApplications: [],
      uploadedResumes: [],
    });
    vi.mocked(dashboardApi.getRecruiterDashboard).mockResolvedValue({
      profile: {
        id: 20,
        userId: 2,
        fullName: "Alice Recruiter",
        email: "alice@acme.com",
        companyName: "Acme Hiring",
        companyWebsite: null,
        companyDescription: null,
        industry: "Software",
        companyLocation: "Bengaluru",
        recruiterDesignation: "Lead Recruiter",
        contactInfo: null,
        createdAt: "2026-12-12T00:00:00",
        updatedAt: "2026-12-12T00:00:00",
      },
      statistics: {
        totalJobs: 2,
        activeJobs: 2,
        totalApplications: 5,
        shortlistedCount: 2,
        interviewCount: 1,
        selectedCount: 0,
        rejectedCount: 0,
      },
      recentJobs: [],
      recentApplications: [],
    });
    vi.mocked(dashboardApi.getCandidateApplications).mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });
    vi.mocked(dashboardApi.getRecruiterJobs).mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });
    vi.mocked(dashboardApi.getRecruiterApplications).mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });
  });

  it("redirects unauthenticated root / traffic straight to /login instead of a demo showcase", async () => {
    renderApp(["/"]);

    await waitFor(() => {
      expect(screen.getByText(/Sign in to IntelliHire/i)).toBeInTheDocument();
    });
    expect(screen.queryByText(/UI Architecture & Design System/i)).not.toBeInTheDocument();
  });

  it("registers a candidate, blocks ADMIN self-registration option, and routes to OTP verification without storing a session", async () => {
    const user = userEvent.setup();
    vi.mocked(authApi.register).mockResolvedValue({
      accessToken: makeJwt(3600),
      tokenType: "Bearer",
      expiresInMs: 3600_000,
      user: makeUser({ emailVerified: false }),
    });

    renderApp(["/register"]);

    expect(screen.queryByText(/^Admin$/i)).not.toBeInTheDocument();
    expect(screen.getByPlaceholderText("Enter your full name")).toBeInTheDocument();
    expect(screen.getByPlaceholderText("Enter your email address")).toBeInTheDocument();
    expect(screen.getByPlaceholderText("Create a password")).toBeInTheDocument();
    expect(screen.getByPlaceholderText("Confirm your password")).toBeInTheDocument();

    await user.type(screen.getByLabelText(/Full Name/i), "Prem Mishra");
    await user.type(screen.getByLabelText(/Email Address/i), "prem@example.com");
    await user.type(screen.getByLabelText("Password", { selector: "input" }), "StrongPass123!");
    await user.type(screen.getByLabelText("Confirm Password", { selector: "input" }), "StrongPass123!");
    await user.click(screen.getByRole("button", { name: /Create account/i }));

    await waitFor(() => {
      expect(authApi.register).toHaveBeenCalledWith({
        fullName: "Prem Mishra",
        email: "prem@example.com",
        password: "StrongPass123!",
        role: "CANDIDATE",
      });
      expect(screen.getByRole("heading", { name: /Verify your email/i })).toBeInTheDocument();
    });

    expect(getStoredAccessToken()).toBeNull();
    expect(screen.getByRole("button", { name: /Resend OTP in \d+s/i })).toBeDisabled();
  });

  it("verifies 6-digit OTP and navigates to login", async () => {
    const user = userEvent.setup();
    vi.mocked(authApi.verifyEmail).mockResolvedValue({
      message: "Email verified successfully",
    });

    renderApp(["/verify-email?email=prem%40example.com"]);

    await user.type(screen.getByLabelText(/Verification Code/i), "482910");
    await user.click(screen.getByRole("button", { name: /Verify Email/i }));

    await waitFor(() => {
      expect(authApi.verifyEmail).toHaveBeenCalledWith({
        email: "prem@example.com",
        otp: "482910",
      });
      expect(screen.getByText(/Sign in to IntelliHire/i)).toBeInTheDocument();
    });
  });

  it("logs in a verified candidate and navigates to candidate workspace", async () => {
    const user = userEvent.setup();
    const token = makeJwt(3600);
    const authPayload: AuthResponseDTO = {
      accessToken: token,
      tokenType: "Bearer",
      expiresInMs: 3600_000,
      user: makeUser({ role: "CANDIDATE" }),
    };
    vi.mocked(authApi.login).mockResolvedValue(authPayload);

    renderApp(["/login"]);

    await user.type(screen.getByLabelText(/Email address/i), "prem@example.com");
    await user.type(screen.getByLabelText("Password", { selector: "input" }), "StrongPass123!");
    await user.click(screen.getByRole("button", { name: /Sign in/i }));

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: /Prem Mishra/i })).toBeInTheDocument();
    });
    expect(dashboardApi.getCandidateDashboard).toHaveBeenCalledTimes(1);
    expect(getStoredAccessToken()).toBe(token);
  });

  it("displays API error when login credentials are invalid", async () => {
    const user = userEvent.setup();
    vi.mocked(authApi.login).mockRejectedValue(makeAxiosError(401, "Authentication failed"));

    renderApp(["/login"]);

    await user.type(screen.getByLabelText(/Email address/i), "prem@example.com");
    await user.type(screen.getByLabelText("Password", { selector: "input" }), "WrongPass!");
    await user.click(screen.getByRole("button", { name: /Sign in/i }));

    await waitFor(() => {
      expect(screen.getByRole("alert")).toHaveTextContent(/Authentication failed/i);
    });
    expect(getStoredAccessToken()).toBeNull();
  });

  it("clears expired stored JWT on startup and redirects protected routes to login", async () => {
    const expiredToken = makeJwt(-300);
    setStoredSession(expiredToken);

    renderApp(["/candidate"]);

    await waitFor(() => {
      expect(screen.getByText(/Sign in to IntelliHire/i)).toBeInTheDocument();
    });
    expect(authApi.getCurrentUser).not.toHaveBeenCalled();
    expect(getStoredAccessToken()).toBeNull();
  });

  it("restores authenticated session via /api/auth/me and enforces role-based route isolation", async () => {
    const validToken = makeJwt(3600);
    setStoredSession(validToken);
    vi.mocked(authApi.getCurrentUser).mockResolvedValue(makeUser({ role: "CANDIDATE" }));

    renderApp(["/admin"]);

    await waitFor(() => {
      expect(screen.getByText(/Permission Required/i)).toBeInTheDocument();
    });
    expect(authApi.getCurrentUser).toHaveBeenCalledTimes(1);
  });

  it("allows RECRUITER role into recruiter desk and clears TanStack Query cache on logout", async () => {
    const user = userEvent.setup();
    const validToken = makeJwt(3600);
    setStoredSession(validToken);
    vi.mocked(authApi.getCurrentUser).mockResolvedValue(
      makeUser({ fullName: "Alice Recruiter", email: "alice@acme.com", role: "RECRUITER" })
    );
    vi.mocked(authApi.logout).mockResolvedValue({ message: "Logged out successfully" });

    const queryClient = new QueryClient();
    const clearSpy = vi.spyOn(queryClient, "clear");

    renderApp(["/recruiter"], queryClient);

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: /Acme Hiring/i })).toBeInTheDocument();
    });

    await act(async () => {
      await user.click(screen.getByRole("button", { name: /Sign out/i }));
    });

    await waitFor(() => {
      expect(screen.getByText(/Sign in to IntelliHire/i)).toBeInTheDocument();
    });
    expect(authApi.logout).toHaveBeenCalledTimes(1);
    expect(clearSpy).toHaveBeenCalled();
    expect(getStoredAccessToken()).toBeNull();
  });

  it("supports forgot password and reset password token submission", async () => {
    const user = userEvent.setup();
    vi.mocked(authApi.forgotPassword).mockResolvedValue({
      message: "If an account exists for that email, password reset instructions have been processed.",
    });
    vi.mocked(authApi.resetPassword).mockResolvedValue({
      message: "Password has been reset successfully",
    });

    renderApp(["/forgot-password"]);

    await user.type(screen.getByLabelText(/Email address/i), "prem@example.com");
    await user.click(screen.getByRole("button", { name: /Send reset instructions/i }));

    await waitFor(() => {
      expect(authApi.forgotPassword).toHaveBeenCalledWith({ email: "prem@example.com" });
      expect(screen.getByText(/password reset instructions have been processed/i)).toBeInTheDocument();
    });

    await user.click(screen.getByText(/Already have your reset token/i));

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: /Set a new password/i })).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText(/Reset token/i), "single-use-reset-token");
    await user.type(screen.getByLabelText(/^New password$/i), "NewStrongPass123!");
    await user.type(screen.getByLabelText(/Confirm new password/i), "NewStrongPass123!");
    await user.click(screen.getByRole("button", { name: /Update password/i }));

    await waitFor(() => {
      expect(authApi.resetPassword).toHaveBeenCalledWith({
        token: "single-use-reset-token",
        newPassword: "NewStrongPass123!",
      });
      expect(screen.getByText(/Sign in to IntelliHire/i)).toBeInTheDocument();
    });
  });
});
