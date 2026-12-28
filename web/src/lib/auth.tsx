"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useState,
  type ReactNode,
} from "react";
import { useRouter } from "next/navigation";
import {
  authApi,
  clearActivePortfolioId,
  clearSession,
  getRefreshToken,
  refreshSession,
  setOnUnauthorized,
  storeSession,
  type AuthResponse,
} from "./api";

export interface SessionUser {
  username: string;
  email: string;
  roles: string[];
  emailVerified?: boolean;
}

interface AuthState {
  user: SessionUser | null;
  loading: boolean;
  login: (username: string, password: string) => Promise<SessionUser>;
  /** Returns the user when register also signs in, otherwise null. */
  register: (input: {
    username: string;
    email: string;
    password: string;
    displayName: string;
  }) => Promise<SessionUser | null>;
  logout: () => Promise<void>;
  /** Keep the session in sync after an Account-tab username change. */
  updateUsername: (username: string) => void;
}

const AuthContext = createContext<AuthState | null>(null);

function toUser(auth: AuthResponse): SessionUser {
  return {
    username: auth.username,
    email: auth.email,
    roles: auth.roles ?? [],
    emailVerified: auth.emailVerified,
  };
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<SessionUser | null>(null);
  const [loading, setLoading] = useState(true);
  const router = useRouter();

  // Restore a session on reload by rotating the stored refresh token
  // (the access token itself lives only in memory).
  useEffect(() => {
    let cancelled = false;
    (async () => {
      if (getRefreshToken()) {
        const auth = await refreshSession();
        if (!cancelled && auth?.accessToken) setUser(toUser(auth));
      }
      if (!cancelled) setLoading(false);
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    setOnUnauthorized(() => {
      setUser(null);
      router.replace("/login");
    });
    return () => setOnUnauthorized(null);
  }, [router]);

  const login = useCallback(async (username: string, password: string) => {
    const auth = await authApi.login({ username, password });
    // A stored active-portfolio id may belong to a previous account on
    // this browser; start every sign-in on the default portfolio.
    clearActivePortfolioId();
    storeSession(auth);
    const u = toUser(auth);
    setUser(u);
    return u;
  }, []);

  const register = useCallback<AuthState["register"]>(async (input) => {
    const result = await authApi.register(input);
    if (result && "accessToken" in result && result.accessToken) {
      clearActivePortfolioId();
      storeSession(result);
      const u = toUser(result);
      setUser(u);
      return u;
    }
    return null; // registered, but must verify email / log in next
  }, []);

  const logout = useCallback(async () => {
    const refreshToken = getRefreshToken();
    clearActivePortfolioId();
    clearSession();
    setUser(null);
    await authApi.logout(refreshToken);
    router.replace("/");
  }, [router]);

  const updateUsername = useCallback((username: string) => {
    setUser((prev) => (prev ? { ...prev, username } : prev));
  }, []);

  return (
    <AuthContext.Provider value={{ user, loading, login, register, logout, updateUsername }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used inside <AuthProvider>");
  return ctx;
}
