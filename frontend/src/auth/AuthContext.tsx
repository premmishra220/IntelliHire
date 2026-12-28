import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react";
import { useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import { authApi } from "@/api/auth";
import {
  decodeJwtExpirationMs,
  getStoredAccessToken,
  getStoredTokenExpiresAt,
  isStoredTokenExpired,
  registerUnauthorizedHandler,
  setStoredSession,
} from "@/api/client";
import type { AuthResponseDTO, Role, UserResponseDTO } from "@/types/api";
import type { LoginRequestDTO, RegisterRequestDTO } from "@/types/auth";

export interface AuthContextValue {
  user: UserResponseDTO | null;
  isAuthenticated: boolean;
  isInitializing: boolean;
  login: (credentials: LoginRequestDTO) => Promise<AuthResponseDTO>;
  register: (payload: RegisterRequestDTO) => Promise<AuthResponseDTO>;
  logout: (options?: { silent?: boolean }) => Promise<void>;
  refreshSession: () => Promise<UserResponseDTO | null>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function getDefaultDashboardForRole(role: Role): string {
  switch (role) {
    case "ADMIN":
      return "/admin";
    case "RECRUITER":
      return "/recruiter";
    case "CANDIDATE":
    default:
      return "/candidate";
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<UserResponseDTO | null>(null);
  const [isInitializing, setIsInitializing] = useState(true);

  const clearClientSession = useCallback(() => {
    setStoredSession(null);
    setUser(null);
    queryClient.clear();
  }, [queryClient]);

  useEffect(() => {
    registerUnauthorizedHandler(() => {
      clearClientSession();
    });
    return () => {
      registerUnauthorizedHandler(null);
    };
  }, [clearClientSession]);

  const refreshSession = useCallback(async (): Promise<UserResponseDTO | null> => {
    const token = getStoredAccessToken();
    if (!token || isStoredTokenExpired(token)) {
      clearClientSession();
      return null;
    }

    try {
      const currentUser = await authApi.getCurrentUser();
      setUser(currentUser);
      return currentUser;
    } catch {
      clearClientSession();
      return null;
    }
  }, [clearClientSession]);

  useEffect(() => {
    let active = true;
    (async () => {
      const token = getStoredAccessToken();
      if (!token || isStoredTokenExpired(token)) {
        if (token) {
          setStoredSession(null);
        }
        if (active) {
          setUser(null);
          setIsInitializing(false);
        }
        return;
      }

      try {
        const currentUser = await authApi.getCurrentUser();
        if (active) {
          setUser(currentUser);
        }
      } catch {
        setStoredSession(null);
        if (active) {
          setUser(null);
        }
      } finally {
        if (active) {
          setIsInitializing(false);
        }
      }
    })();

    return () => {
      active = false;
    };
  }, []);

  // Automatically clear session if active JWT reaches expiration while idle in browser.
  useEffect(() => {
    if (!user) {
      return;
    }
    const token = getStoredAccessToken();
    if (!token) {
      return;
    }
    const expMs = decodeJwtExpirationMs(token) ?? getStoredTokenExpiresAt();
    if (!expMs) {
      return;
    }
    const remainingMs = expMs - Date.now();
    if (remainingMs <= 0) {
      clearClientSession();
      return;
    }
    const timeoutId = window.setTimeout(() => {
      clearClientSession();
      toast.info("Your session expired. Please sign in again.");
    }, Math.min(remainingMs, 2_147_483_647));

    return () => {
      window.clearTimeout(timeoutId);
    };
  }, [user, clearClientSession]);

  const login = useCallback(
    async (credentials: LoginRequestDTO): Promise<AuthResponseDTO> => {
      const response = await authApi.login(credentials);
      queryClient.clear();
      setStoredSession(response.accessToken, response.expiresInMs);
      setUser(response.user);
      return response;
    },
    [queryClient]
  );

  const register = useCallback(async (payload: RegisterRequestDTO): Promise<AuthResponseDTO> => {
    // Do not persist token until email OTP verification and verified login complete.
    return authApi.register(payload);
  }, []);

  const logout = useCallback(
    async (options?: { silent?: boolean }) => {
      try {
        await authApi.logout();
      } catch {
        // Token may already be expired or revoked; still clear client state cleanly.
      } finally {
        clearClientSession();
        if (!options?.silent) {
          toast.success("Signed out successfully");
        }
      }
    },
    [clearClientSession]
  );

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isAuthenticated: Boolean(user),
      isInitializing,
      login,
      register,
      logout,
      refreshSession,
    }),
    [user, isInitializing, login, register, logout, refreshSession]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error("useAuth must be used inside an AuthProvider");
  }
  return ctx;
}
