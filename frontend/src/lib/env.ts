const parsePositiveInt = (raw: string | undefined, fallback: number): number => {
  if (!raw) {
    return fallback;
  }
  const parsed = Number.parseInt(raw, 10);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback;
};

export const env = {
  appName: import.meta.env.VITE_APP_NAME?.trim() || "IntelliHire",
  apiBaseUrl: (import.meta.env.VITE_API_BASE_URL?.trim() || "http://localhost:8080").replace(/\/+$/, ""),
  apiTimeoutMs: parsePositiveInt(import.meta.env.VITE_API_TIMEOUT_MS, 15_000),
  aiTimeoutMs: parsePositiveInt(import.meta.env.VITE_AI_TIMEOUT_MS, 65_000),
} as const;
