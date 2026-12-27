import { act, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "../../../shared/api/problemDetail";
import { tokenStore } from "../../../shared/api/tokenStore";
import type { AuthApi } from "../api/authApi";
import type { AuthResponse } from "../model/authSchemas";
import { AuthProvider } from "./AuthProvider";
import { useAuth } from "./useAuth";

const SAMPLE_RESPONSE: AuthResponse = {
  accessToken: "memory-access-token",
  expiresIn: 900,
  user: {
    id: "550e8400-e29b-41d4-a716-446655440000",
    name: "Lucas Silva",
    email: "lucas@email.com",
  },
};

function createMockAuthApi(overrides: Partial<AuthApi> = {}): AuthApi {
  return {
    login: vi.fn<AuthApi["login"]>(() => Promise.resolve(SAMPLE_RESPONSE)),
    register: vi.fn<AuthApi["register"]>(() => Promise.resolve(SAMPLE_RESPONSE)),
    refresh: vi.fn<AuthApi["refresh"]>(() => Promise.resolve(SAMPLE_RESPONSE)),
    logout: vi.fn<AuthApi["logout"]>(() => Promise.resolve(undefined)),
    getMe: vi.fn<AuthApi["getMe"]>(() => Promise.resolve(SAMPLE_RESPONSE.user)),
    ...overrides,
  };
}

function AuthConsumer() {
  const { status, user, login, register, logout } = useAuth();
  return (
    <div>
      <p>status:{status}</p>
      <p>user:{user ? user.name : "none"}</p>
      <button
        type="button"
        onClick={() => {
          void login({ email: "lucas@email.com", password: "Password123" });
        }}
      >
        Do Login
      </button>
      <button
        type="button"
        onClick={() => {
          void register({
            name: "Lucas Silva",
            email: "lucas@email.com",
            password: "Password123",
          });
        }}
      >
        Do Register
      </button>
      <button
        type="button"
        onClick={() => {
          void logout();
        }}
      >
        Do Logout
      </button>
    </div>
  );
}

describe("useAuth & AuthProvider (TDD)", () => {
  beforeEach(() => {
    tokenStore.clear();
    localStorage.clear();
    sessionStorage.clear();
  });

  it("rehydrates session via refresh on boot and stores accessToken only in memory", async () => {
    const api = createMockAuthApi();

    render(
      <AuthProvider api={api}>
        <AuthConsumer />
      </AuthProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText("status:authenticated")).toBeInTheDocument();
    });

    expect(screen.getByText("user:Lucas Silva")).toBeInTheDocument();
    expect(tokenStore.getAccessToken()).toBe("memory-access-token");
    expect(localStorage.length).toBe(0);
  });

  it("transitions to unauthenticated when boot refresh fails", async () => {
    const api = createMockAuthApi({
      refresh: vi.fn<AuthApi["refresh"]>(() =>
        Promise.reject(
          new ApiError({
            status: 401,
            title: "Não autorizado",
            detail: "Sessão expirada.",
          }),
        ),
      ),
    });

    render(
      <AuthProvider api={api}>
        <AuthConsumer />
      </AuthProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText("status:unauthenticated")).toBeInTheDocument();
    });

    expect(screen.getByText("user:none")).toBeInTheDocument();
    expect(tokenStore.getAccessToken()).toBeNull();
  });

  it("logs in, keeps token in memory only, and clears token + sessionStorage on logout", async () => {
    const user = userEvent.setup();
    const logoutMock = vi.fn<AuthApi["logout"]>(() => Promise.resolve(undefined));
    const api = createMockAuthApi({
      refresh: vi.fn<AuthApi["refresh"]>(() =>
        Promise.reject(
          new ApiError({ status: 401, title: "Não autorizado", detail: "Sem sessão." }),
        ),
      ),
      logout: logoutMock,
    });

    sessionStorage.setItem("finora:tx-draft", JSON.stringify({ amount: "42.00" }));

    render(
      <AuthProvider api={api}>
        <AuthConsumer />
      </AuthProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText("status:unauthenticated")).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: "Do Login" }));

    await waitFor(() => {
      expect(screen.getByText("status:authenticated")).toBeInTheDocument();
    });
    expect(tokenStore.getAccessToken()).toBe("memory-access-token");
    expect(localStorage.length).toBe(0);

    await user.click(screen.getByRole("button", { name: "Do Logout" }));

    await waitFor(() => {
      expect(screen.getByText("status:unauthenticated")).toBeInTheDocument();
    });
    expect(logoutMock).toHaveBeenCalledTimes(1);
    expect(tokenStore.getAccessToken()).toBeNull();
    expect(sessionStorage.length).toBe(0);
    expect(localStorage.length).toBe(0);
  });

  it("clears session when tokenStore notifies session expiration", async () => {
    const api = createMockAuthApi();

    render(
      <AuthProvider api={api}>
        <AuthConsumer />
      </AuthProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText("status:authenticated")).toBeInTheDocument();
    });

    act(() => {
      tokenStore.notifySessionExpired();
    });

    await waitFor(() => {
      expect(screen.getByText("status:unauthenticated")).toBeInTheDocument();
    });
    expect(screen.getByText("user:none")).toBeInTheDocument();
  });

  it("ignores late boot refresh failure after login completes", async () => {
    const user = userEvent.setup();
    let rejectRefresh: ((reason?: unknown) => void) | undefined;
    const refreshMock = vi.fn<AuthApi["refresh"]>(
      () =>
        new Promise<AuthResponse>((_resolve, reject) => {
          rejectRefresh = reject;
        }),
    );
    const loginResponse: AuthResponse = {
      accessToken: "fresh-login-token",
      expiresIn: 900,
      user: {
        id: "550e8400-e29b-41d4-a716-446655440001",
        name: "Ana Souza",
        email: "ana@email.com",
      },
    };
    const api = createMockAuthApi({
      refresh: refreshMock,
      login: vi.fn<AuthApi["login"]>(() => Promise.resolve(loginResponse)),
    });

    render(
      <AuthProvider api={api}>
        <AuthConsumer />
      </AuthProvider>,
    );

    expect(screen.getByText("status:loading")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Do Login" }));

    await waitFor(() => {
      expect(screen.getByText("status:authenticated")).toBeInTheDocument();
    });
    expect(screen.getByText("user:Ana Souza")).toBeInTheDocument();
    expect(tokenStore.getAccessToken()).toBe("fresh-login-token");

    await act(async () => {
      rejectRefresh?.(
        new ApiError({ status: 401, title: "Não autorizado", detail: "Sem sessão." }),
      );
      await Promise.resolve();
    });

    expect(screen.getByText("status:authenticated")).toBeInTheDocument();
    expect(screen.getByText("user:Ana Souza")).toBeInTheDocument();
    expect(tokenStore.getAccessToken()).toBe("fresh-login-token");
  });

  it("ignores late boot refresh resolution after register completes", async () => {
    const user = userEvent.setup();
    let resolveRefresh: ((value: AuthResponse) => void) | undefined;
    const refreshMock = vi.fn<AuthApi["refresh"]>(
      () =>
        new Promise<AuthResponse>((resolve) => {
          resolveRefresh = resolve;
        }),
    );
    const registerResponse: AuthResponse = {
      accessToken: "fresh-register-token",
      expiresIn: 900,
      user: {
        id: "550e8400-e29b-41d4-a716-446655440002",
        name: "Carla Lima",
        email: "carla@email.com",
      },
    };
    const api = createMockAuthApi({
      refresh: refreshMock,
      register: vi.fn<AuthApi["register"]>(() => Promise.resolve(registerResponse)),
    });

    render(
      <AuthProvider api={api}>
        <AuthConsumer />
      </AuthProvider>,
    );

    await user.click(screen.getByRole("button", { name: "Do Register" }));

    await waitFor(() => {
      expect(screen.getByText("status:authenticated")).toBeInTheDocument();
    });
    expect(screen.getByText("user:Carla Lima")).toBeInTheDocument();
    expect(tokenStore.getAccessToken()).toBe("fresh-register-token");

    await act(async () => {
      resolveRefresh?.(SAMPLE_RESPONSE);
      await Promise.resolve();
    });

    expect(screen.getByText("status:authenticated")).toBeInTheDocument();
    expect(screen.getByText("user:Carla Lima")).toBeInTheDocument();
    expect(tokenStore.getAccessToken()).toBe("fresh-register-token");
  });

  it("throws descriptive error when useAuth is called outside AuthProvider", () => {
    const consoleErrorSpy = vi.spyOn(console, "error").mockImplementation(() => undefined);

    expect(() => render(<AuthConsumer />)).toThrow(
      "useAuth must be used within an AuthProvider.",
    );

    consoleErrorSpy.mockRestore();
  });

  it("clears local session and sessionStorage on logout even when remote logout fails", async () => {
    const user = userEvent.setup();
    const api = createMockAuthApi({
      logout: vi.fn<AuthApi["logout"]>(() => Promise.reject(new Error("network offline"))),
    });
    sessionStorage.setItem("finora:tx-draft", "draft-value");

    render(
      <AuthProvider api={api}>
        <AuthConsumer />
      </AuthProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText("status:authenticated")).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: "Do Logout" }));

    await waitFor(() => {
      expect(screen.getByText("status:unauthenticated")).toBeInTheDocument();
    });
    expect(tokenStore.getAccessToken()).toBeNull();
    expect(sessionStorage.length).toBe(0);
  });

  it("ignores late boot refresh resolution after logout or session expiration", async () => {
    const user = userEvent.setup();
    let resolveRefresh: ((value: AuthResponse) => void) | undefined;
    const api = createMockAuthApi({
      refresh: vi.fn<AuthApi["refresh"]>(
        () =>
          new Promise<AuthResponse>((resolve) => {
            resolveRefresh = resolve;
          }),
      ),
    });

    render(
      <AuthProvider api={api}>
        <AuthConsumer />
      </AuthProvider>,
    );

    expect(screen.getByText("status:loading")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Do Logout" }));

    await waitFor(() => {
      expect(screen.getByText("status:unauthenticated")).toBeInTheDocument();
    });

    await act(async () => {
      resolveRefresh?.(SAMPLE_RESPONSE);
      await Promise.resolve();
    });

    expect(screen.getByText("status:unauthenticated")).toBeInTheDocument();
    expect(tokenStore.getAccessToken()).toBeNull();
  });
});
