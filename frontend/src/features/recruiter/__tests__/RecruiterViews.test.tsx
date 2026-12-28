import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { authApi } from "@/api/auth";
import { setStoredSession } from "@/api/client";
import { dashboardApi } from "@/api/dashboard";
import { recruiterApi } from "@/api/recruiter";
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

vi.mock("@/api/recruiter", () => ({
  recruiterApi: {
    getJobRankings: vi.fn(),
    getCandidateRankingForJob: vi.fn(),
    matchResumeRuleBased: vi.fn(),
    matchResumeSemantic: vi.fn(),
    getApplicantCandidateDetails: vi.fn(),
    listCandidates: vi.fn(),
    searchCandidatesByName: vi.fn(),
    searchCandidatesByEmail: vi.fn(),
    searchCandidatesBySkill: vi.fn(),
    getCandidateResumes: vi.fn(),
    listAllJobs: vi.fn(),
  },
}));

function makeJwt(): string {
  const header = btoa(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const payload = btoa(
    JSON.stringify({ sub: "recruiter@company.com", exp: Math.floor(Date.now() / 1000) + 3600 })
  );
  return `${header}.${payload}.sig`;
}

function makeRecruiterUser(): UserResponseDTO {
  return {
    id: 2,
    fullName: "Hiring Lead",
    email: "recruiter@company.com",
    role: "RECRUITER",
    enabled: true,
    emailVerified: true,
    createdAt: "2026-12-28T00:00:00",
  };
}

function renderRecruiterRoute(initialPath: string) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <MemoryRouter initialEntries={[initialPath]}>
          <AppRoutes />
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

describe("Recruiter rankings, matching, and candidate search views", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    setStoredSession(makeJwt());
    vi.mocked(authApi.getCurrentUser).mockResolvedValue(makeRecruiterUser());
  });

  it("renders job candidate rankings, toggles semantic AI, and opens Applicant Resume modal", async () => {
    const user = userEvent.setup();
    vi.mocked(dashboardApi.getRecruiterJobs).mockResolvedValue({
      content: [
        {
          id: 10,
          recruiterId: 2,
          jobTitle: "Backend Engineer",
          companyName: "TechCorp",
          jobDescription: "Spring Boot REST APIs",
          requiredSkills: "Java, Spring Boot",
          experienceRequired: "2 years",
          location: "Pune",
          employmentType: "Full Time",
          createdAt: "2026-12-28T00:00:00",
          active: true,
        },
      ],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    vi.mocked(recruiterApi.getJobRankings).mockResolvedValue({
      content: [
        {
          candidateRank: 1,
          applicationId: 42,
          candidateId: 15,
          candidateName: "Candidate One",
          resumeId: 27,
          jobId: 10,
          jobTitle: "Backend Engineer",
          matchScore: 85.0,
          ruleBasedMatchScore: 80.0,
          semanticMatchScore: null,
          experienceMatchScore: 100.0,
          candidateExperience: "3 years",
          matchedSkills: ["Java", "Spring Boot"],
          missingSkills: ["Docker"],
          relevantExperience: [],
          applicationStatus: "SHORTLISTED",
          appliedAt: "2026-12-28T00:00:00",
          resumeDataValid: true,
          scoreSource: "RULE_BASED_AND_EXPERIENCE",
          rankingExplanation: "Matched 2/2 core requirements.",
        },
      ],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    vi.mocked(recruiterApi.getApplicantCandidateDetails).mockResolvedValue({
      id: 15,
      fullName: "Candidate One",
      email: "cand1@example.com",
      phone: "+91 9000000000",
      location: "Pune",
      experience: "3 years",
      currentDesignation: "Java Developer",
      education: "B.Tech CSE",
      createdAt: "2026-12-28T00:00:00",
      resumes: [
        {
          id: 27,
          originalFileName: "candidate_one_cv.pdf",
          fileType: "application/pdf",
          fileSize: 20480,
          uploadedAt: "2026-12-28T00:00:00",
          textExtracted: true,
        },
      ],
    });

    renderRecruiterRoute("/recruiter/rankings");

    await waitFor(() => {
      expect(screen.getByText("Candidate One")).toBeInTheDocument();
      expect(screen.getByText("#1")).toBeInTheDocument();
      expect(screen.getByText("85.0%")).toBeInTheDocument();
    });

    await user.click(screen.getByRole("checkbox", { name: /Include Semantic AI/i }));
    await waitFor(() => {
      expect(recruiterApi.getJobRankings).toHaveBeenCalledWith(
        10,
        expect.objectContaining({ includeSemantic: true })
      );
    });

    await user.click(screen.getByRole("button", { name: /^Resume$/i }));
    await waitFor(() => {
      expect(screen.getByText("candidate_one_cv.pdf")).toBeInTheDocument();
      expect(screen.getByText(/cand1@example\.com/i)).toBeInTheDocument();
    });
  });

  it("evaluates rule-based and semantic matching and renders Score Breakdown chart", async () => {
    const user = userEvent.setup();
    vi.mocked(recruiterApi.listCandidates).mockResolvedValue([
      {
        id: 15,
        fullName: "Candidate One",
        email: "cand1@example.com",
        phone: null,
        location: "Pune",
        experience: "3 years",
        currentDesignation: "Java Developer",
        education: "B.Tech",
        createdAt: "2026-12-28T00:00:00",
        resumes: [
          {
            id: 27,
            originalFileName: "candidate_one_cv.pdf",
            fileType: "application/pdf",
            fileSize: 1024,
            uploadedAt: "2026-12-28T00:00:00",
            textExtracted: true,
          },
        ],
      },
    ]);
    vi.mocked(recruiterApi.listAllJobs).mockResolvedValue([
      {
        id: 10,
        recruiterId: 2,
        jobTitle: "Backend Engineer",
        companyName: "TechCorp",
        jobDescription: "Spring Boot REST APIs",
        requiredSkills: "Java, Spring Boot",
        experienceRequired: "2 years",
        location: "Pune",
        employmentType: "Full Time",
        createdAt: "2026-12-28T00:00:00",
        active: true,
      },
    ]);
    vi.mocked(recruiterApi.matchResumeRuleBased).mockResolvedValue({
      resumeId: 27,
      jobId: 10,
      candidateName: "Candidate One",
      jobTitle: "Backend Engineer",
      matchedSkills: ["Java", "Spring Boot"],
      missingSkills: [],
      matchPercentage: 100.0,
      matchExplanation: "All required skills verified.",
    });
    vi.mocked(recruiterApi.matchResumeSemantic).mockResolvedValue({
      semanticMatchScore: 91.5,
      relevantExperience: ["3 years building Spring Boot APIs"],
      matchingStrengths: ["Strong Java and Spring Boot alignment"],
      skillGaps: [],
      explanation: "Strong backend compatibility.",
    });

    renderRecruiterRoute("/recruiter/matching?resumeId=27&jobId=10");

    await waitFor(() => {
      expect(screen.getByRole("button", { name: /Compare Both/i })).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: /Compare Both/i }));

    await waitFor(() => {
      expect(recruiterApi.matchResumeRuleBased).toHaveBeenCalledWith(27, 10);
      expect(recruiterApi.matchResumeSemantic).toHaveBeenCalledWith(27, 10);
      expect(screen.getByText("Score Breakdown")).toBeInTheDocument();
      expect(screen.getByText("100.0%")).toBeInTheDocument();
      expect(screen.getByText("91.5%")).toBeInTheDocument();
      expect(screen.getByText("All required skills verified.")).toBeInTheDocument();
      expect(screen.getByText("Strong backend compatibility.")).toBeInTheDocument();
    });
  });

  it("searches candidates by resume skill and opens candidate resume dialog", async () => {
    const user = userEvent.setup();
    vi.mocked(recruiterApi.listCandidates).mockResolvedValue([]);
    vi.mocked(recruiterApi.searchCandidatesBySkill).mockResolvedValue([
      {
        id: 18,
        fullName: "Skill Candidate",
        email: "skill@example.com",
        phone: null,
        location: "Bengaluru",
        experience: "4 years",
        currentDesignation: "Senior Engineer",
        education: "M.Tech",
        createdAt: "2026-12-28T00:00:00",
        resumes: [
          {
            id: 31,
            originalFileName: "spring_cv.pdf",
            fileType: "application/pdf",
            fileSize: 4096,
            uploadedAt: "2026-12-28T00:00:00",
            textExtracted: true,
          },
        ],
      },
    ]);

    renderRecruiterRoute("/recruiter/candidates");

    await waitFor(() => {
      expect(screen.getByLabelText(/Search By/i)).toBeInTheDocument();
    });

    await user.selectOptions(screen.getByLabelText(/Search By/i), "SKILL");
    await user.type(screen.getByLabelText(/Search Keyword/i), "Spring Boot");
    await user.click(screen.getByRole("button", { name: /^Search$/i }));

    await waitFor(() => {
      expect(recruiterApi.searchCandidatesBySkill).toHaveBeenCalledWith("Spring Boot");
      expect(screen.getByText("Skill Candidate")).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: /View Resumes/i }));
    await waitFor(() => {
      expect(screen.getByText("spring_cv.pdf")).toBeInTheDocument();
    });
  });
});
