import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { AxiosError, AxiosHeaders } from "axios";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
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

vi.mock("@/api/assistant", () => ({
  assistantApi: {
    chat: vi.fn(),
    search: vi.fn(),
    getHealth: vi.fn(),
  },
}));

function makeJwt(): string {
  const header = btoa(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const payload = btoa(
    JSON.stringify({ sub: "recruiter@acme.com", exp: Math.floor(Date.now() / 1000) + 3600 })
  );
  return `${header}.${payload}.sig`;
}

function makeUser(role: UserResponseDTO["role"], id = 77): UserResponseDTO {
  return {
    id,
    fullName: role === "CANDIDATE" ? "Prem Candidate" : "Alice Recruiter",
    email: role === "CANDIDATE" ? "prem@example.com" : "alice@acme.com",
    role,
    enabled: true,
    emailVerified: true,
    createdAt: "2026-12-12T00:00:00",
  };
}

function renderAiPage() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <MemoryRouter initialEntries={["/ai"]}>
          <AppRoutes />
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

describe("AI Chat Assistant UI", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    window.localStorage.clear();
    setStoredSession(makeJwt());
    vi.mocked(authApi.getCurrentUser).mockResolvedValue(makeUser("RECRUITER"));
    vi.mocked(assistantApi.getHealth).mockResolvedValue({
      status: "UP",
      chatModel: "llama3.2:3b",
      embeddingModel: "nomic-embed-text",
      indexedChunksCount: 18,
      indexedResumeChunksCount: 12,
      indexedJobChunksCount: 6,
      conversationHistoryEnabled: true,
    });
  });

  it("displays live RAG health, recruiter suggested questions, and runs multi-turn chat with source citations", async () => {
    const user = userEvent.setup();
    vi.mocked(assistantApi.chat)
      .mockResolvedValueOnce({
        answer: "Based on [RESUME #12], Prem demonstrates Java 21 and Spring Boot microservices.",
        sources: [
          {
            sourceType: "RESUME",
            sourceId: 12,
            candidateId: 5,
            title: "prem_resume.pdf",
            chunkIndex: 0,
            similarityScore: 0.892,
            excerpt: "Built Spring Boot microservices and MySQL schemas.",
          },
        ],
        model: "llama3.2:3b",
        retrievedChunks: 1,
        contextSufficient: true,
        conversationId: "conv-abc-123",
      })
      .mockResolvedValueOnce({
        answer: "Follow-up confirmed: Docker is not mentioned in [RESUME #12].",
        sources: [],
        model: "llama3.2:3b",
        retrievedChunks: 1,
        contextSufficient: true,
        conversationId: "conv-abc-123",
      });

    renderAiPage();

    await waitFor(() => {
      expect(screen.getByText(/RAG: UP/i)).toBeInTheDocument();
      expect(screen.getByText(/Suggested Questions for Recruiters/i)).toBeInTheDocument();
    });

    // Click recruiter suggested prompt
    await user.click(
      screen.getByRole("button", { name: /Find candidates suitable for Java Spring Boot jobs/i })
    );

    await waitFor(() => {
      expect(assistantApi.chat).toHaveBeenCalledWith({
        question: "Find candidates suitable for Java Spring Boot jobs",
        topK: 5,
        sourceType: undefined,
        conversationId: undefined,
      });
      expect(screen.getByText(/Based on \[RESUME #12\]/i)).toBeInTheDocument();
      expect(screen.getByText("prem_resume.pdf")).toBeInTheDocument();
      expect(screen.getByText("RESUME #12")).toBeInTheDocument();
      expect(screen.getByText("89.2%")).toBeInTheDocument();
    });

    // Send follow-up message via input + Send button; verifies conversationId continuity
    await user.type(
      screen.getByLabelText(/Ask the AI recruitment assistant/i),
      "Does the candidate list Docker?"
    );
    await user.click(screen.getByRole("button", { name: /^Send$/i }));

    await waitFor(() => {
      expect(assistantApi.chat).toHaveBeenNthCalledWith(2, {
        question: "Does the candidate list Docker?",
        topK: 5,
        sourceType: undefined,
        conversationId: "conv-abc-123",
      });
      expect(screen.getByText(/Follow-up confirmed/i)).toBeInTheDocument();
    });
  });

  it("displays error alert without fabricating AI answers when Ollama backend fails", async () => {
    const user = userEvent.setup();
    vi.mocked(assistantApi.chat).mockRejectedValue(
      new AxiosError("Server Error", "ERR_BAD_RESPONSE", { headers: new AxiosHeaders() }, null, {
        status: 500,
        statusText: "Internal Server Error",
        headers: {},
        config: { headers: new AxiosHeaders() },
        data: { message: "Ollama chat service is unavailable" },
      })
    );

    renderAiPage();

    await waitFor(() => {
      expect(screen.getByLabelText(/Ask the AI recruitment assistant/i)).toBeInTheDocument();
    });

    await user.type(
      screen.getByLabelText(/Ask the AI recruitment assistant/i),
      "Summarize active Java jobs"
    );
    await user.click(screen.getByRole("button", { name: /^Send$/i }));

    await waitFor(() => {
      expect(screen.getByRole("alert")).toHaveTextContent(
        /Ollama chat service is unavailable/i
      );
    });
  });

  it("supports semantic context search via POST /api/assistant/search", async () => {
    const user = userEvent.setup();
    vi.mocked(assistantApi.search).mockResolvedValue({
      query: "Spring Boot REST APIs",
      retrievedChunks: 1,
      sources: [
        {
          sourceType: "JOB",
          sourceId: 8,
          candidateId: null,
          title: "Senior Java Backend Engineer",
          chunkIndex: 1,
          similarityScore: 0.845,
          excerpt: "Required: Java 21, Spring Boot, MySQL, REST APIs.",
        },
      ],
    });

    renderAiPage();

    await waitFor(() => {
      expect(screen.getByRole("button", { name: /Context Search/i })).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: /Context Search/i }));
    await user.type(screen.getByLabelText(/Search Query/i), "Spring Boot REST APIs");
    await user.click(screen.getByRole("button", { name: /^Search$/i }));

    await waitFor(() => {
      expect(assistantApi.search).toHaveBeenCalledWith({
        query: "Spring Boot REST APIs",
        topK: 5,
        minSimilarity: 0.25,
        sourceType: undefined,
      });
      expect(screen.getByText("Senior Java Backend Engineer")).toBeInTheDocument();
      expect(screen.getByText("JOB #8")).toBeInTheDocument();
    });
  });

  it("shows candidate-scoped prompts when logged in as CANDIDATE", async () => {
    vi.mocked(authApi.getCurrentUser).mockResolvedValue(makeUser("CANDIDATE", 88));

    renderAiPage();

    await waitFor(() => {
      expect(screen.getByText(/Suggested Resume Questions/i)).toBeInTheDocument();
    });
    expect(screen.queryByText(/Suggested Questions for Recruiters/i)).not.toBeInTheDocument();
  });
});
