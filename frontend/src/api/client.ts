import axios, { AxiosError, type AxiosRequestConfig, type InternalAxiosRequestConfig } from "axios";
import { env } from "@/lib/env";
import type { ApiErrorResponse } from "@/types/api";

const TOKEN_STORAGE_KEY = "intellihire.accessToken";
const EXPIRES_AT_STORAGE_KEY = "intellihire.tokenExpiresAt";

type UnauthorizedHandler = () => void;
let onUnauthorizedCallback: UnauthorizedHandler | null = null;

export function registerUnauthorizedHandler(handler: UnauthorizedHandler | null) {
  onUnauthorizedCallback = handler;
}

export function getStoredAccessToken(): string | null {
  try {
    return window.localStorage.getItem(TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

export function getStoredTokenExpiresAt(): number | null {
  try {
    const raw = window.localStorage.getItem(EXPIRES_AT_STORAGE_KEY);
    if (!raw) {
      return null;
    }
    const parsed = Number.parseInt(raw, 10);
    return Number.isFinite(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

export function setStoredSession(token: string | null, expiresInMs?: number) {
  try {
    if (token) {
      window.localStorage.setItem(TOKEN_STORAGE_KEY, token);
      if (typeof expiresInMs === "number" && expiresInMs > 0) {
        window.localStorage.setItem(EXPIRES_AT_STORAGE_KEY, String(Date.now() + expiresInMs));
      } else {
        const jwtExpMs = decodeJwtExpirationMs(token);
        if (jwtExpMs) {
          window.localStorage.setItem(EXPIRES_AT_STORAGE_KEY, String(jwtExpMs));
        } else {
          window.localStorage.removeItem(EXPIRES_AT_STORAGE_KEY);
        }
      }
    } else {
      window.localStorage.removeItem(TOKEN_STORAGE_KEY);
      window.localStorage.removeItem(EXPIRES_AT_STORAGE_KEY);
    }
  } catch {
    // Storage may be unavailable in restricted contexts.
  }
}

export function setStoredAccessToken(token: string | null) {
  setStoredSession(token);
}

/**
 * Decodes only the unencrypted `exp` claim from a JWT payload (never reads or validates secrets client-side).
 */
export function decodeJwtExpirationMs(token: string): number | null {
  try {
    const parts = token.split(".");
    if (parts.length !== 3) {
      return null;
    }
    const base64Url = parts[1].replace(/-/g, "+").replace(/_/g, "/");
    const padded = base64Url.padEnd(base64Url.length + ((4 - (base64Url.length % 4)) % 4), "=");
    const payload = JSON.parse(window.atob(padded)) as { exp?: unknown };
    return typeof payload.exp === "number" ? payload.exp * 1000 : null;
  } catch {
    return null;
  }
}

export function isStoredTokenExpired(token: string): boolean {
  const jwtExpMs = decodeJwtExpirationMs(token);
  if (jwtExpMs !== null) {
    return Date.now() >= jwtExpMs;
  }
  const storedExp = getStoredTokenExpiresAt();
  return storedExp !== null && Date.now() >= storedExp;
}

export const apiClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: env.apiTimeoutMs,
  headers: {
    Accept: "application/json",
  },
});

const PUBLIC_AUTH_ROUTES = [
  "/api/auth/login",
  "/api/auth/register",
  "/api/auth/verify-email",
  "/api/auth/resend-otp",
  "/api/auth/forgot-password",
  "/api/auth/reset-password",
];

apiClient.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const url = config.url ?? "";
  const isPublicAuth = PUBLIC_AUTH_ROUTES.some((route) => url.startsWith(route));

  if (!isPublicAuth) {
    const token = getStoredAccessToken();
    if (token) {
      if (isStoredTokenExpired(token)) {
        setStoredSession(null);
        onUnauthorizedCallback?.();
        return Promise.reject(
          new AxiosError("Your session has expired. Please sign in again.", "ERR_TOKEN_EXPIRED", config)
        );
      }
      config.headers.Authorization = `Bearer ${token}`;
    }
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiErrorResponse>) => {
    const status = error.response?.status;
    const url = error.config?.url ?? "";
    const isPublicAuth = PUBLIC_AUTH_ROUTES.some((route) => url.startsWith(route));

    if (status === 401 && !isPublicAuth) {
      setStoredSession(null);
      onUnauthorizedCallback?.();
    }
    return Promise.reject(error);
  }
);

export function withAiTimeout(config?: AxiosRequestConfig): AxiosRequestConfig {
  return {
    ...config,
    timeout: env.aiTimeoutMs,
  };
}

export function extractApiErrorMessage(error: unknown, fallback = "An unexpected error occurred"): string {
  if (axios.isAxiosError<ApiErrorResponse>(error)) {
    const apiMessage = error.response?.data?.message;
    if (apiMessage && apiMessage.trim().length > 0) {
      return apiMessage;
    }
    if (error.code === "ERR_TOKEN_EXPIRED") {
      return error.message;
    }
    if (error.code === "ECONNABORTED") {
      return "Request timed out while waiting for the server";
    }
    if (!error.response) {
      return "Unable to reach the IntelliHire API server";
    }
    return error.message || fallback;
  }
  if (error instanceof Error && error.message) {
    return error.message;
  }
  return fallback;
}
