import { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from "axios";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  apiClient,
  decodeJwtExpirationMs,
  getStoredAccessToken,
  isStoredTokenExpired,
  registerUnauthorizedHandler,
  setStoredSession,
} from "@/api/client";
import { dashboardApi } from "@/api/dashboard";

function makeJwtWithExp(expSeconds: number): string {
  const header = btoa(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const payload = btoa(JSON.stringify({ sub: "user@example.com", exp: expSeconds }));
  return `${header}.${payload}.signature`;
}

describe("Axios client & JWT storage", () => {
  beforeEach(() => {
    setStoredSession(null);
    registerUnauthorizedHandler(null);
  });

  it("decodes JWT exp claim and detects expired tokens accurately", () => {
    const expiredJwt = makeJwtWithExp(Math.floor(Date.now() / 1000) - 60);
    const validJwt = makeJwtWithExp(Math.floor(Date.now() / 1000) + 3600);

    expect(decodeJwtExpirationMs(expiredJwt)).toBeLessThan(Date.now());
    expect(isStoredTokenExpired(expiredJwt)).toBe(true);
    expect(isStoredTokenExpired(validJwt)).toBe(false);
  });

  it("blocks outgoing protected requests with an expired JWT and clears stored session", async () => {
    const expiredJwt = makeJwtWithExp(Math.floor(Date.now() / 1000) - 120);
    setStoredSession(expiredJwt);
    const onUnauthorized = vi.fn();
    registerUnauthorizedHandler(onUnauthorized);

    await expect(apiClient.get("/api/auth/me")).rejects.toMatchObject({
      code: "ERR_TOKEN_EXPIRED",
    });

    expect(getStoredAccessToken()).toBeNull();
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });

  it("clears session and invokes unauthorized callback when API responds with 401", async () => {
    const validJwt = makeJwtWithExp(Math.floor(Date.now() / 1000) + 3600);
    setStoredSession(validJwt);
    const onUnauthorized = vi.fn();
    registerUnauthorizedHandler(onUnauthorized);

    const adapterSpy = vi.fn().mockRejectedValue(
      new AxiosError(
        "Unauthorized",
        "ERR_BAD_REQUEST",
        { headers: new AxiosHeaders(), url: "/api/auth/me" },
        null,
        {
          status: 401,
          statusText: "Unauthorized",
          headers: {},
          config: { headers: new AxiosHeaders(), url: "/api/auth/me" },
          data: { message: "JWT expired" },
        }
      )
    );

    const originalAdapter = apiClient.defaults.adapter;
    apiClient.defaults.adapter = adapterSpy;

    try {
      await expect(apiClient.get("/api/auth/me")).rejects.toBeInstanceOf(AxiosError);
    } finally {
      apiClient.defaults.adapter = originalAdapter;
    }

    expect(getStoredAccessToken()).toBeNull();
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });

  it("posts multipart FormData with Bearer token when uploading a candidate resume", async () => {
    const validJwt = makeJwtWithExp(Math.floor(Date.now() / 1000) + 3600);
    setStoredSession(validJwt);

    const capturedConfigs: InternalAxiosRequestConfig[] = [];

    const adapterSpy = vi.fn(async (config: InternalAxiosRequestConfig) => {
      capturedConfigs.push(config);
      return {
        data: {
          id: 42,
          candidateName: "Prem Mishra",
          email: "user@example.com",
          originalFileName: "resume.pdf",
          storedFileName: "uuid.pdf",
          fileType: "application/pdf",
          fileSize: 1024,
          uploadedAt: "2026-12-28T10:00:00",
          extractedText: "Java Spring Boot",
        },
        status: 201,
        statusText: "Created",
        headers: {},
        config,
      };
    });

    const originalAdapter = apiClient.defaults.adapter;
    apiClient.defaults.adapter = adapterSpy;

    const file = new File(["pdf-bytes"], "resume.pdf", { type: "application/pdf" });
    try {
      const response = await dashboardApi.uploadResume({
        file,
        candidateId: 7,
        candidateName: "Prem Mishra",
        email: "user@example.com",
      });
      expect(response.id).toBe(42);
    } finally {
      apiClient.defaults.adapter = originalAdapter;
    }

    expect(adapterSpy).toHaveBeenCalledTimes(1);
    const capturedConfig = capturedConfigs[0];
    expect(capturedConfig).toBeDefined();
    expect(capturedConfig.url).toBe("/api/resumes/upload");
    expect(capturedConfig.method?.toLowerCase()).toBe("post");
    expect(capturedConfig.data).toBeInstanceOf(FormData);
    const sentForm = capturedConfig.data as FormData;
    expect(sentForm.get("file")).toBe(file);
    expect(sentForm.get("candidateId")).toBe("7");
    expect(sentForm.get("candidateName")).toBe("Prem Mishra");
    expect(sentForm.get("email")).toBe("user@example.com");
    const authHeader = capturedConfig.headers.get("Authorization");
    expect(authHeader).toBe(`Bearer ${validJwt}`);
  });
});
