import { httpClient, type createHttpClient } from "../../../shared/api/httpClient";
import {
  authResponseSchema,
  authUserSchema,
  type AuthResponse,
  type AuthUser,
  type LoginFormValues,
  type RegisterFormValues,
} from "../model/authSchemas";

type HttpClientInstance = ReturnType<typeof createHttpClient>;

export function createAuthApi(client: HttpClientInstance = httpClient) {
  return {
    login(payload: LoginFormValues): Promise<AuthResponse> {
      return client.request("/api/v1/auth/login", {
        method: "POST",
        body: payload,
        schema: authResponseSchema,
        skipAuth: true,
        skipAuthRefresh: true,
      });
    },

    register(payload: RegisterFormValues): Promise<AuthResponse> {
      return client.request("/api/v1/auth/register", {
        method: "POST",
        body: payload,
        schema: authResponseSchema,
        skipAuth: true,
        skipAuthRefresh: true,
      });
    },

    refresh(): Promise<AuthResponse> {
      return client.request("/api/v1/auth/refresh", {
        method: "POST",
        schema: authResponseSchema,
        skipAuth: true,
        skipAuthRefresh: true,
      });
    },

    logout(): Promise<void> {
      return client.request("/api/v1/auth/logout", {
        method: "POST",
        skipAuthRefresh: true,
      });
    },

    getMe(): Promise<AuthUser> {
      return client.request("/api/v1/auth/me", {
        method: "GET",
        schema: authUserSchema,
      });
    },
  };
}

export type AuthApi = ReturnType<typeof createAuthApi>;

export const authApi = createAuthApi();
