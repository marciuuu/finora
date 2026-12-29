import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import type { AuthApi } from "../features/auth/api/authApi";
import { AuthProvider } from "../features/auth/hooks/AuthProvider";
import type { AuthResponse } from "../features/auth/model/authSchemas";
import { ApiError } from "../shared/api/problemDetail";
import { AppLayout } from "./AppLayout";
import { AppRoutes } from "./AppRouter";
import { ErrorBoundary } from "./ErrorBoundary";

const AUTH_RESPONSE: AuthResponse = {
  accessToken: "test-access-token",
  expiresIn: 900,
  user: {
    id: "550e8400-e29b-41d4-a716-446655440000",
    name: "Lucas Silva",
    email: "lucas@email.com",
  },
};

function createAuthenticatedApi(): AuthApi {
  return {
    login: vi.fn<AuthApi["login"]>(() => Promise.resolve(AUTH_RESPONSE)),
    register: vi.fn<AuthApi["register"]>(() => Promise.resolve(AUTH_RESPONSE)),
    refresh: vi.fn<AuthApi["refresh"]>(() => Promise.resolve(AUTH_RESPONSE)),
    logout: vi.fn<AuthApi["logout"]>(() => Promise.resolve(undefined)),
    getMe: vi.fn<AuthApi["getMe"]>(() => Promise.resolve(AUTH_RESPONSE.user)),
  };
}

function createUnauthenticatedApi(): AuthApi {
  return {
    login: vi.fn<AuthApi["login"]>(() => Promise.resolve(AUTH_RESPONSE)),
    register: vi.fn<AuthApi["register"]>(() => Promise.resolve(AUTH_RESPONSE)),
    refresh: vi.fn<AuthApi["refresh"]>(() =>
      Promise.reject(
        new ApiError({ status: 401, title: "Não autorizado", detail: "Sem sessão." }),
      ),
    ),
    logout: vi.fn<AuthApi["logout"]>(() => Promise.resolve(undefined)),
    getMe: vi.fn<AuthApi["getMe"]>(() => Promise.resolve(AUTH_RESPONSE.user)),
  };
}

function CrashComponent(): never {
  throw new Error("Simulated render crash");
}

describe("App shell, layout, routing, and ErrorBoundary", () => {
  it("navigates between Início and Movimentações when authenticated and passes axe", async () => {
    const user = userEvent.setup();
    const api = createAuthenticatedApi();
    const { container } = render(
      <MemoryRouter initialEntries={["/"]}>
        <AuthProvider api={api}>
          <AppRoutes />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Painel financeiro" })).toBeInTheDocument();
    });
    expect(await axe(container)).toHaveNoViolations();

    const transactionsLinks = screen.getAllByRole("link", { name: "Movimentações" });
    const firstLink = transactionsLinks[0];
    expect(firstLink).toBeDefined();
    if (firstLink) {
      await user.click(firstLink);
    }

    expect(screen.getByRole("heading", { name: "Movimentações" })).toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders user greeting and accessible logout button in AppLayout", async () => {
    const onLogout = vi.fn();
    const user = userEvent.setup();

    const { container } = render(
      <MemoryRouter>
        <AppLayout userName="Lucas" onLogout={onLogout}>
          <h1>Conteúdo</h1>
        </AppLayout>
      </MemoryRouter>,
    );

    expect(screen.getByText("Olá, Lucas")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Sair" }));
    expect(onLogout).toHaveBeenCalledTimes(1);
    expect(await axe(container)).toHaveNoViolations();
  });

  it("catches render errors in ErrorBoundary without exposing stack traces, passes axe, and recovers on retry", async () => {
    const consoleErrorSpy = vi.spyOn(console, "error").mockImplementation(() => undefined);
    const onReset = vi.fn();
    const user = userEvent.setup();

    let shouldCrash = true;
    function FlakyComponent() {
      if (shouldCrash) {
        return <CrashComponent />;
      }
      return <h1>Tela recuperada</h1>;
    }

    const { container } = render(
      <ErrorBoundary onReset={onReset}>
        <FlakyComponent />
      </ErrorBoundary>,
    );

    expect(screen.getByRole("alert")).toHaveTextContent("Algo deu errado");
    expect(screen.queryByText(/Simulated render crash/)).not.toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();

    shouldCrash = false;
    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));

    expect(onReset).toHaveBeenCalledTimes(1);
    expect(screen.getByRole("heading", { name: "Tela recuperada" })).toBeInTheDocument();

    consoleErrorSpy.mockRestore();
  });

  it("redirects unknown routes to / and exposes accessible skip link and navigation landmarks", async () => {
    const api = createAuthenticatedApi();
    const { container } = render(
      <MemoryRouter initialEntries={["/rota-desconhecida"]}>
        <AuthProvider api={api}>
          <AppRoutes />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Painel financeiro" })).toBeInTheDocument();
    });

    const skipLink = screen.getByRole("link", { name: "Pular para o conteúdo principal" });
    expect(skipLink).toHaveAttribute("href", "#main-content");
    expect(screen.getByRole("main")).toHaveAttribute("id", "main-content");
    expect(screen.getByRole("navigation", { name: "Navegação principal" })).toBeInTheDocument();
    expect(screen.getByRole("navigation", { name: "Navegação inferior" })).toBeInTheDocument();

    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders LandingPage at / when unauthenticated and passes axe", async () => {
    const api = createUnauthenticatedApi();
    const { container } = render(
      <MemoryRouter initialEntries={["/"]}>
        <AuthProvider api={api}>
          <AppRoutes />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(
        screen.getByRole("heading", { name: "Seu dinheiro, finalmente organizado." }),
      ).toBeInTheDocument();
    });
    expect(screen.getByRole("link", { name: "Entrar" })).toHaveAttribute("href", "/login");
    expect(screen.getByRole("link", { name: /Começar agora/i })).toHaveAttribute(
      "href",
      "/register",
    );
    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders Dashboard at /dashboard when authenticated and passes axe", async () => {
    const api = createAuthenticatedApi();
    const { container } = render(
      <MemoryRouter initialEntries={["/dashboard"]}>
        <AuthProvider api={api}>
          <AppRoutes />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Painel financeiro" })).toBeInTheDocument();
    });
    expect(await axe(container)).toHaveNoViolations();
  });
});
