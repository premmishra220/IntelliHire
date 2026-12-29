import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { adminApi } from "@/api/admin";
import { aiToolsApi } from "@/api/aiTools";
import { assistantApi } from "@/api/assistant";
import { authApi } from "@/api/auth";
import { setStoredSession } from "@/api/client";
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

vi.mock("@/api/aiTools", () => ({
  aiToolsApi: {
    generateQuestions: vi.fn(),
    generateResumeQuestions: vi.fn(),
    generateJobQuestions: vi.fn(),
    getQuestionSetById: vi.fn(),
    getQuestionHistory: vi.fn(),
    searchResumesVector: vi.fn(),
    searchJobsVector: vi.fn(),
    searchSimilarity: vi.fn(),
    getEmbeddingStatus: vi.fn(),
    syncResumeEmbeddings: vi.fn(),
    syncJobEmbeddings: vi.fn(),
  },
}));

vi.mock("@/api/assistant", () => ({
  assistantApi: {
    chat: vi.fn(),
    search: vi.fn(),
    getHealth: vi.fn(),
  },
}));

vi.mock("@/api/admin", () => ({
  adminApi: {
    getCandidates: vi.fn(),
    getCandidateResumes: vi.fn(),
    getRecruiters: vi.fn(),
    getRecruiterJobs: vi.fn(),
    getJobActivity: vi.fn(),
    updateJobStatus: vi.fn(),
    getAuditLogs: vi.fn(),
    getAuditLogById: vi.fn(),
  },
}));

function makeJwt(): string {
  const header = btoa(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const payload = btoa(
    JSON.stringify({ sub: "admin@intellihire.com", exp: Math.floor(Date.now() / 1000) + 3600 })
  );
  return `${header}.${payload}.sig`;
}

function makeAdminUser(): UserResponseDTO {
  return {
    id: 1,
    fullName: "Platform Admin",
    email: "admin@intellihire.com",
    role: "ADMIN",
    enabled: true,
    emailVerified: true,
    createdAt: "2026-12-28T00:00:00",
  };
}

function renderAdminRoute(initialPath: string) {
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

describe("AI tools, Admin moderation, and Audit trail views", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    setStoredSession(makeJwt());
    vi.mocked(authApi.getCurrentUser).mockResolvedValue(makeAdminUser());
  });

  it("generates AI interview questions with rubric details and category chart", async () => {
    const user = userEvent.setup();
    vi.mocked(aiToolsApi.getQuestionHistory).mockResolvedValue({
      content: [],
      page: 0,
      size: 8,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });
    vi.mocked(aiToolsApi.generateJobQuestions).mockResolvedValue({
      id: 15,
      sourceType: "JOB",
      resumeId: null,
      jobId: 5,
      targetRoleOrTitle: "Java Backend Engineer",
      requestedDifficulty: "MEDIUM",
      requestedCount: 5,
      generatedCount: 1,
      createdAt: "2026-12-28T00:00:00",
      questions: [
        {
          id: 101,
          questionOrder: 1,
          question: "How do you manage transaction boundaries in Spring Boot?",
          category: "Technical",
          difficulty: "MEDIUM",
          relatedSkill: "Spring Boot",
          whyGenerated: "Required skill listed on job #5.",
          expectedAnswerPoints: ["@Transactional proxy semantics", "Rollback behavior"],
          evaluationCriteria: ["Accuracy on checked vs unchecked exceptions"],
        },
      ],
    });

    renderAdminRoute("/ai/interview");

    await waitFor(() => {
      expect(screen.getByLabelText(/Job Description/i)).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText(/Job Description/i), "5");
    await user.click(screen.getByRole("button", { name: /Generate Interview Questions/i }));

    await waitFor(() => {
      expect(aiToolsApi.generateJobQuestions).toHaveBeenCalledWith(
        5,
        expect.objectContaining({ questionCount: 5 })
      );
      expect(
        screen.getByText(/How do you manage transaction boundaries in Spring Boot/i)
      ).toBeInTheDocument();
      expect(screen.getByText("Category Breakdown")).toBeInTheDocument();
    });

    let resolveChat!: (value: Awaited<ReturnType<typeof assistantApi.chat>>) => void;
    vi.mocked(assistantApi.chat).mockImplementation(
      () =>
        new Promise((resolve) => {
          resolveChat = resolve;
        })
    );

    await user.click(screen.getByRole("button", { name: /Generate Answer/i }));

    await waitFor(() => {
      expect(screen.getByRole("button", { name: /Generating Answer/i })).toBeDisabled();
    });

    resolveChat({
      answer:
        "In my project, I used **@Transactional** at the service layer.\n\n- **Proxy semantics:** External calls enter the Spring AOP proxy cleanly.\n- I avoided self-invocation so rollback rules applied reliably.",
      sources: [
        {
          sourceType: "JOB",
          sourceId: 5,
          candidateId: null,
          title: "Java Backend Engineer",
          chunkIndex: 0,
          similarityScore: 0.88,
          excerpt: "Spring Boot transactions",
        },
        {
          sourceType: "JOB",
          sourceId: 5,
          candidateId: null,
          title: "Java Backend Engineer",
          chunkIndex: 1,
          similarityScore: 0.79,
          excerpt: "Database isolation and rollbacks",
        },
      ],
      model: "llama3.2:3b",
      retrievedChunks: 2,
      contextSufficient: true,
      conversationId: null,
    });

    await waitFor(() => {
      expect(screen.getByText(/@Transactional/i, { selector: "strong" })).toBeInTheDocument();
      expect(screen.getByText(/External calls enter the Spring AOP proxy cleanly/i)).toBeInTheDocument();
      expect(screen.getAllByText(/JOB #5 · Java Backend Engineer/i)).toHaveLength(1);
      expect(screen.getByRole("button", { name: /Hide Sample Answer/i })).toBeInTheDocument();
    });

    expect(assistantApi.chat).toHaveBeenCalledWith(
      expect.objectContaining({
        jobId: 5,
        question: expect.stringMatching(/FIRST PERSON[\s\S]*@Transactional proxy semantics/i),
      })
    );

    await user.click(screen.getByRole("button", { name: /Hide Sample Answer/i }));
    expect(
      screen.queryByText(/External calls enter the Spring AOP proxy cleanly/i)
    ).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: /Show Sample Answer/i }));
    expect(
      screen.getByText(/External calls enter the Spring AOP proxy cleanly/i)
    ).toBeInTheDocument();
    expect(assistantApi.chat).toHaveBeenCalledTimes(1);
  });

  it("syncs embeddings and executes vector similarity search", async () => {
    const user = userEvent.setup();
    vi.mocked(aiToolsApi.syncResumeEmbeddings).mockResolvedValue({
      sourceType: "RESUME",
      sourceId: 12,
      candidateId: 7,
      embedded: true,
      chunkCount: 3,
      dimensions: 768,
      modelName: "nomic-embed-text",
      contentHash: "abc123",
      lastSyncedAt: "2026-12-28T00:00:00",
    });
    vi.mocked(aiToolsApi.searchSimilarity).mockResolvedValue({
      content: [
        {
          rank: 1,
          sourceType: "RESUME",
          sourceId: 12,
          candidateId: 7,
          title: "java_candidate.pdf",
          similarityScore: 0.89,
          matchedChunkIndex: 0,
          matchingChunksCount: 2,
          totalChunks: 3,
          matchedSnippet: "Spring Boot microservices and MySQL.",
          modelName: "nomic-embed-text",
          indexedAt: "2026-12-28T00:00:00",
        },
      ],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    renderAdminRoute("/ai/search");

    await waitFor(() => {
      expect(screen.getByLabelText(/Document ID/i)).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText(/Document ID/i), "12");
    await user.click(screen.getByRole("button", { name: /Sync Embeddings/i }));

    await waitFor(() => {
      expect(aiToolsApi.syncResumeEmbeddings).toHaveBeenCalledWith(12);
      expect(screen.getByText("Embedded")).toBeInTheDocument();
      expect(screen.getByText(/3 chunks · 768 dims/i)).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText(/^Query$/i), "Spring Boot microservices");
    await user.click(screen.getByRole("button", { name: /^Search$/i }));

    await waitFor(() => {
      expect(aiToolsApi.searchSimilarity).toHaveBeenCalled();
      expect(screen.getByText("java_candidate.pdf")).toBeInTheDocument();
      expect(screen.getByText("89.0%")).toBeInTheDocument();
    });
  });

  it("renders Admin Moderation job activity, funnel chart modal, and Audit Trail viewer", async () => {
    const user = userEvent.setup();
    vi.mocked(adminApi.getJobActivity).mockResolvedValue({
      content: [
        {
          jobId: 10,
          jobTitle: "Platform Backend Role",
          companyName: "TechCorp",
          recruiterId: 2,
          recruiterEmail: "recruiter@techcorp.com",
          location: "Pune",
          active: true,
          createdAt: "2026-12-28T00:00:00",
          totalApplications: 4,
          appliedCount: 2,
          shortlistedCount: 1,
          interviewCount: 1,
          selectedCount: 0,
          rejectedCount: 0,
        },
      ],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    vi.mocked(adminApi.getAuditLogs).mockResolvedValue({
      content: [
        {
          id: 501,
          userId: 1,
          userEmail: "admin@intellihire.com",
          userRole: "ADMIN",
          action: "ADMIN_JOB_STATUS_CHANGED",
          entityType: "JobDescription",
          entityId: 10,
          description: "Job deactivated by admin",
          ipAddress: "127.0.0.1",
          createdAt: "2026-12-28T00:00:00",
        },
      ],
      page: 0,
      size: 15,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    renderAdminRoute("/admin/moderation");

    await waitFor(() => {
      expect(screen.getByText("Platform Backend Role")).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: /^Funnel$/i }));
    await waitFor(() => {
      expect(screen.getByText(/4 total applications/i)).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: /^Close$/i }));
    await user.click(screen.getByRole("link", { name: /Audit Trail/i }));

    await waitFor(() => {
      expect(screen.getAllByText("ADMIN_JOB_STATUS_CHANGED").length).toBeGreaterThanOrEqual(2);
      expect(screen.getByText("Job deactivated by admin")).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: /^Inspect$/i }));
    await waitFor(() => {
      expect(screen.getByText("Audit Event #501")).toBeInTheDocument();
      expect(screen.getByText("127.0.0.1")).toBeInTheDocument();
      expect(screen.getAllByText("Job deactivated by admin")).toHaveLength(2);
    });
  });
});
