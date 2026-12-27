import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { tokenStore } from "../../../shared/api/tokenStore";
import { authApi as defaultAuthApi, type AuthApi } from "../api/authApi";
import type {
  AuthResponse,
  AuthUser,
  LoginFormValues,
  RegisterFormValues,
} from "../model/authSchemas";
import { AuthContext, type AuthContextValue, type AuthStatus } from "./authContext";

export interface AuthProviderProps {
  children: ReactNode;
  api?: AuthApi;
}

function clearSessionStorageSafely(): void {
  try {
    window.sessionStorage.clear();
  } catch {
    // Ignore storage access restrictions in hardened browser environments.
  }
}

export function AuthProvider({ children, api = defaultAuthApi }: AuthProviderProps) {
  const [status, setStatus] = useState<AuthStatus>("loading");
  const [user, setUser] = useState<AuthUser | null>(null);
  const sessionVersionRef = useRef(0);

  const applyAuthenticatedSession = useCallback((response: AuthResponse) => {
    tokenStore.setAccessToken(response.accessToken);
    setUser(response.user);
    setStatus("authenticated");
  }, []);

  const clearAuthenticatedSession = useCallback(() => {
    tokenStore.clear();
    setUser(null);
    setStatus("unauthenticated");
  }, []);

  useEffect(() => {
    let active = true;
    const bootVersion = sessionVersionRef.current;

    async function rehydrateSession() {
      try {
        const response = await api.refresh();
        if (active && sessionVersionRef.current === bootVersion) {
          applyAuthenticatedSession(response);
        }
      } catch {
        if (active && sessionVersionRef.current === bootVersion) {
          clearAuthenticatedSession();
        }
      }
    }

    void rehydrateSession();

    const unsubscribe = tokenStore.subscribeSessionExpired(() => {
      if (active) {
        sessionVersionRef.current += 1;
        setUser(null);
        setStatus("unauthenticated");
      }
    });

    return () => {
      active = false;
      unsubscribe();
    };
  }, [api, applyAuthenticatedSession, clearAuthenticatedSession]);

  const login = useCallback(
    async (payload: LoginFormValues) => {
      const requestVersion = ++sessionVersionRef.current;
      const response = await api.login(payload);
      if (sessionVersionRef.current === requestVersion) {
        applyAuthenticatedSession(response);
      }
    },
    [api, applyAuthenticatedSession],
  );

  const register = useCallback(
    async (payload: RegisterFormValues) => {
      const requestVersion = ++sessionVersionRef.current;
      const response = await api.register(payload);
      if (sessionVersionRef.current === requestVersion) {
        applyAuthenticatedSession(response);
      }
    },
    [api, applyAuthenticatedSession],
  );

  const logout = useCallback(async () => {
    sessionVersionRef.current += 1;
    try {
      await api.logout();
    } catch {
      // Even if remote revocation fails due to network loss, clear local session state.
    } finally {
      clearAuthenticatedSession();
      clearSessionStorageSafely();
    }
  }, [api, clearAuthenticatedSession]);

  const value = useMemo<AuthContextValue>(
    () => ({ status, user, login, register, logout }),
    [status, user, login, register, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
