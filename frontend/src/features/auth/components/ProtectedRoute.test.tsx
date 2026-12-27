import { render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import { ApiError } from "../../../shared/api/problemDetail";
import { tokenStore } from "../../../shared/api/tokenStore";
import type { AuthApi } from "../api/authApi";
import type { AuthResponse } from "../model/authSchemas";
import { AuthProvider } from "../hooks/AuthProvider";
import { ProtectedRoute } from "./ProtectedRoute";

const AUTH_RESPONSE: AuthResponse = {
  accessToken: "valid-token",
  expiresIn: 900,
  user: {
    id: "550e8400-e29b-41d4-a716-446655440000",
    name: "Lucas Silva",
    email: "lucas@email.com",
  },
};

function createApi(overrides: Partial<AuthApi> = {}): AuthApi {
  return {
    login: vi.fn<AuthApi["login"]>(() => Promise.resolve(AUTH_RESPONSE)),
    register: vi.fn<AuthApi["register"]>(() => Promise.resolve(AUTH_RESPONSE)),
    refresh: vi.fn<AuthApi["refresh"]>(() => Promise.resolve(AUTH_RESPONSE)),
    logout: vi.fn<AuthApi["logout"]>(() => Promise.resolve(undefined)),
    getMe: vi.fn<AuthApi["getMe"]>(() => Promise.resolve(AUTH_RESPONSE.user)),
    ...overrides,
  };
}

describe("ProtectedRoute (TDD)", () => {
  beforeEach(() => {
    tokenStore.clear();
  });

  it("renders accessible loading indicator while checking session", async () => {
    const neverResolvingRefresh = vi.fn<AuthApi["refresh"]>(
      () => new Promise<AuthResponse>(() => undefined),
    );
    const api = createApi({ refresh: neverResolvingRefresh });

    const { container } = render(
      <MemoryRouter initialEntries={["/"]}>
        <AuthProvider api={api}>
          <Routes>
            <Route element={<ProtectedRoute />}>
              <Route path="/" element={<h1>Área Protegida</h1>} />
            </Route>
            <Route path="/login" element={<h1>Tela de Login</h1>} />
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    const status = screen.getByRole("status");
    expect(status).toHaveAttribute("aria-busy", "true");
    expect(screen.queryByRole("heading", { name: "Área Protegida" })).not.toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();
  });

  it("redirects unauthenticated user to /login preserving pathname and query string in state.from", async () => {
    const api = createApi({
      refresh: vi.fn<AuthApi["refresh"]>(() =>
        Promise.reject(
          new ApiError({ status: 401, title: "Não autorizado", detail: "Sem sessão." }),
        ),
      ),
    });

    function LoginLocationProbe() {
      const location = useLocation();
      const from = (location.state as { from?: string } | null)?.from ?? "";
      return (
        <div>
          <h1>Tela de Login</h1>
          <p data-testid="redirect-from">{from}</p>
        </div>
      );
    }

    render(
      <MemoryRouter initialEntries={["/transactions?type=EXPENSE&page=1"]}>
        <AuthProvider api={api}>
          <Routes>
            <Route element={<ProtectedRoute />}>
              <Route path="/transactions" element={<h1>Movimentações</h1>} />
            </Route>
            <Route path="/login" element={<LoginLocationProbe />} />
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Tela de Login" })).toBeInTheDocument();
    });
    expect(screen.getByTestId("redirect-from")).toHaveTextContent(
      "/transactions?type=EXPENSE&page=1",
    );
  });

  it("renders child route when user is authenticated", async () => {
    const api = createApi();

    render(
      <MemoryRouter initialEntries={["/"]}>
        <AuthProvider api={api}>
          <Routes>
            <Route element={<ProtectedRoute />}>
              <Route path="/" element={<h1>Painel Protegido</h1>} />
            </Route>
            <Route path="/login" element={<h1>Tela de Login</h1>} />
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Painel Protegido" })).toBeInTheDocument();
    });
  });
});
