import { createContext } from "react";
import type { AuthUser, LoginFormValues, RegisterFormValues } from "../model/authSchemas";

export type AuthStatus = "loading" | "authenticated" | "unauthenticated";

export interface AuthContextValue {
  status: AuthStatus;
  user: AuthUser | null;
  login: (payload: LoginFormValues) => Promise<void>;
  register: (payload: RegisterFormValues) => Promise<void>;
  logout: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | null>(null);
