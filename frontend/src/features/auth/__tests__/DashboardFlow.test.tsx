import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { AxiosError, AxiosHeaders } from "axios";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { authApi } from "@/api/auth";
import { setStoredSession } from "@/api/client";
import { dashboardApi } from "@/api/dashboard";
import { AuthProvider } from "@/auth/AuthContext";
import { AppRoutes } from "@/routes/AppRouter";
import type { UserResponseDTO } from "@/types/api";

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

function makeJwt(): string {
  const header = btoa(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const payload = btoa(JSON.stringify({ sub: "user@example.com", exp: Math.floor(Date.now() / 1000) + 3600 }));
  return `${header}.${payload}.sig`;
}

function makeUser(role: UserResponseDTO["role"], fullName = "Test User"): UserResponseDTO {
  return {
    id: 1,
    fullName,
    email: "user@example.com",
    role,
    enabled: true,
    emailVerified: true,
    createdAt: "2026-12-12T00:00:00",
  };
}

function renderDashboardRoute(path: string) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <MemoryRouter initialEntries={[path]}>
          <AppRoutes />
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

describe("Role dashboards connected to backend APIs", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    setStoredSession(makeJwt());
    vi.mocked(dashboardApi.getCandidateApplications).mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });
  });

  it("prompts Candidate onboarding when /api/candidates/dashboard returns 404 and creates profile", async () => {
    const user = userEvent.setup();
    vi.mocked(authApi.getCurrentUser).mockResolvedValue(makeUser("CANDIDATE", "Prem Mishra"));
    vi.mocked(dashboardApi.getCandidateDashboard)
      .mockRejectedValueOnce(
        new AxiosError("Not Found", "ERR_BAD_REQUEST", { headers: new AxiosHeaders() }, null, {
          status: 404,
          statusText: "Not Found",
          headers: {},
          config: { headers: new AxiosHeaders() },
          data: { message: "Candidate profile not found" },
        })
      )
      .mockResolvedValue({
        profile: {
          id: 1,
          userId: 1,
          fullName: "Prem Mishra",
          email: "user@example.com",
          phone: null,
          location: "Pune",
          experience: "2 years",
          currentDesignation: "Java Engineer",
          education: "B.Tech",
          createdAt: "2026-12-12T00:00:00",
        },
        applicationStats: {
          totalApplications: 1,
          appliedCount: 1,
          shortlistedCount: 0,
          interviewCount: 0,
          selectedCount: 0,
          rejectedCount: 0,
        },
        recentApplications: [],
        uploadedResumes: [],
      });

    vi.mocked(dashboardApi.createCandidateProfile).mockResolvedValue({
      id: 1,
      userId: 1,
      fullName: "Prem Mishra",
      email: "user@example.com",
      phone: null,
      location: "Pune",
      experience: "2 years",
      currentDesignation: "Java Engineer",
      education: "B.Tech",
      createdAt: "2026-12-12T00:00:00",
    });

    renderDashboardRoute("/candidate");

    await waitFor(() => {
      expect(screen.getByText(/Complete Candidate Profile/i)).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText(/Location/i), "Pune");
    await user.click(screen.getByRole("button", { name: /Create Profile/i }));

    await waitFor(() => {
      expect(dashboardApi.createCandidateProfile).toHaveBeenCalled();
      expect(screen.getByRole("heading", { name: /^Applications$/i })).toBeInTheDocument();
    });
  });

  it("renders live Admin statistics and recent registrations from /api/admin/dashboard", async () => {
    vi.mocked(authApi.getCurrentUser).mockResolvedValue(makeUser("ADMIN", "Platform Admin"));
    vi.mocked(dashboardApi.getAdminDashboard).mockResolvedValue({
      statistics: {
        totalUsers: 14,
        enabledUsers: 13,
        adminUsers: 1,
        recruiterUsers: 4,
        candidateUsers: 9,
        totalCandidates: 8,
        totalRecruiters: 4,
        totalResumes: 11,
        totalJobs: 6,
        activeJobs: 5,
        inactiveJobs: 1,
        totalApplications: 19,
        appliedCount: 10,
        shortlistedCount: 5,
        interviewCount: 3,
        selectedCount: 1,
        rejectedCount: 0,
      },
      recentUsers: [makeUser("CANDIDATE", "Recent Candidate")],
      recentApplications: [],
      recentJobs: [],
    });

    renderDashboardRoute("/admin");

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: /Platform Governance Dashboard/i })).toBeInTheDocument();
    });
    expect(screen.getByText("14")).toBeInTheDocument();
    expect(screen.getByText("Recent Candidate")).toBeInTheDocument();
  });
});
