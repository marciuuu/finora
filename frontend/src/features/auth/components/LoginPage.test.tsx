import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import { ApiError, NetworkError } from "../../../shared/api/problemDetail";
import { tokenStore } from "../../../shared/api/tokenStore";
import type { AuthApi } from "../api/authApi";
import type { AuthResponse } from "../model/authSchemas";
import { AuthProvider } from "../hooks/AuthProvider";
import { LoginPage } from "./LoginPage";

const AUTH_RESPONSE: AuthResponse = {
  accessToken: "jwt-login-token",
  expiresIn: 900,
  user: {
    id: "550e8400-e29b-41d4-a716-446655440000",
    name: "Lucas Silva",
    email: "lucas@email.com",
  },
};

function createUnauthenticatedApi(overrides: Partial<AuthApi> = {}): AuthApi {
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
    ...overrides,
  };
}

function renderLogin(api: AuthApi, initialEntries: Array<string | { pathname: string; state?: unknown }> = ["/login"]) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider api={api}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<h1>Crie sua conta</h1>} />
          <Route path="/" element={<h1>Painel financeiro</h1>} />
          <Route path="/transactions" element={<h1>Movimentações</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe("LoginPage (TDD)", () => {
  beforeEach(() => {
    tokenStore.clear();
    localStorage.clear();
    sessionStorage.clear();
  });

  it("validates fields inline with aria-invalid/aria-describedby, preserves input, and passes axe", async () => {
    const user = userEvent.setup();
    const loginMock = vi.fn<AuthApi["login"]>(() => Promise.resolve(AUTH_RESPONSE));
    const api = createUnauthenticatedApi({ login: loginMock });
    const { container } = renderLogin(api);

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Acesse sua conta" })).toBeInTheDocument();
    });

    const closeLink = screen.getByRole("link", { name: "Voltar para a página inicial" });
    expect(closeLink).toHaveAttribute("href", "/");
    expect(closeLink.className).toContain("min-h-12");

    expect(await axe(container)).toHaveNoViolations();

    const emailInput = screen.getByLabelText("E-mail");
    await user.type(emailInput, "email-invalido");
    await user.click(screen.getByRole("button", { name: "Entrar" }));

    expect(emailInput).toHaveAttribute("aria-invalid", "true");
    expect(emailInput).toHaveAttribute("aria-describedby");
    expect(emailInput).toHaveValue("email-invalido");

    const passwordInput = screen.getByLabelText("Senha");
    expect(passwordInput).toHaveAttribute("aria-invalid", "true");
    expect(loginMock).not.toHaveBeenCalled();

    expect(await axe(container)).toHaveNoViolations();
  });

  it("toggles password visibility with accessible button", async () => {
    const user = userEvent.setup();
    const api = createUnauthenticatedApi();
    renderLogin(api);

    await waitFor(() => {
      expect(screen.getByLabelText("Senha")).toBeInTheDocument();
    });

    const passwordInput = screen.getByLabelText("Senha");
    expect(passwordInput).toHaveAttribute("type", "password");

    const toggleButton = screen.getByRole("button", { name: "Mostrar senha" });
    await user.click(toggleButton);

    expect(passwordInput).toHaveAttribute("type", "text");
    expect(screen.getByRole("button", { name: "Ocultar senha" })).toBeInTheDocument();
  });

  it("shows generic 401 error preserving typed email and passes axe", async () => {
    const user = userEvent.setup();
    const api = createUnauthenticatedApi({
      login: vi.fn<AuthApi["login"]>(() =>
        Promise.reject(
          new ApiError({
            status: 401,
            title: "Credenciais inválidas",
            detail: "E-mail ou senha inválidos.",
          }),
        ),
      ),
    });

    const { container } = renderLogin(api);

    await waitFor(() => {
      expect(screen.getByLabelText("E-mail")).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("E-mail"), "lucas@email.com");
    await user.type(screen.getByLabelText("Senha"), "WrongPass1");
    await user.click(screen.getByRole("button", { name: "Entrar" }));

    await waitFor(() => {
      expect(screen.getByRole("alert")).toHaveTextContent("E-mail ou senha inválidos.");
    });

    expect(screen.getByLabelText("E-mail")).toHaveValue("lucas@email.com");
    expect(await axe(container)).toHaveNoViolations();
  });

  it("offers retry action on network error and logs in successfully without localStorage", async () => {
    const user = userEvent.setup();
    const loginMock = vi
      .fn<AuthApi["login"]>()
      .mockRejectedValueOnce(new NetworkError())
      .mockResolvedValueOnce(AUTH_RESPONSE);

    const api = createUnauthenticatedApi({ login: loginMock });
    renderLogin(api, [{ pathname: "/login", state: { from: "/transactions" } }]);

    await waitFor(() => {
      expect(screen.getByLabelText("E-mail")).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("E-mail"), "lucas@email.com");
    await user.type(screen.getByLabelText("Senha"), "Password123");
    await user.click(screen.getByRole("button", { name: "Entrar" }));

    await waitFor(() => {
      expect(screen.getByRole("button", { name: "Tentar novamente" })).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Movimentações" })).toBeInTheDocument();
    });

    expect(loginMock).toHaveBeenCalledTimes(2);
    expect(tokenStore.getAccessToken()).toBe("jwt-login-token");
    expect(localStorage.length).toBe(0);
  });

  it("disables submit button and displays Entrando... while submitting", async () => {
    const user = userEvent.setup();
    let resolveLogin: ((value: AuthResponse) => void) | undefined;
    const loginMock = vi.fn<AuthApi["login"]>(
      () =>
        new Promise<AuthResponse>((resolve) => {
          resolveLogin = resolve;
        }),
    );

    const api = createUnauthenticatedApi({ login: loginMock });
    renderLogin(api);

    await waitFor(() => {
      expect(screen.getByLabelText("E-mail")).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("E-mail"), "lucas@email.com");
    await user.type(screen.getByLabelText("Senha"), "Password123");
    await user.click(screen.getByRole("button", { name: "Entrar" }));

    const loadingButton = screen.getByRole("button", { name: "Entrando..." });
    expect(loadingButton).toBeDisabled();
    expect(loadingButton).toHaveAttribute("aria-busy", "true");

    resolveLogin?.(AUTH_RESPONSE);
    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Painel financeiro" })).toBeInTheDocument();
    });
  });

  it("blocks open-redirect targets in location state and falls back to /", async () => {
    const user = userEvent.setup();
    const api = createUnauthenticatedApi();
    renderLogin(api, [{ pathname: "/login", state: { from: "//evil.example/phish" } }]);

    await waitFor(() => {
      expect(screen.getByLabelText("E-mail")).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("E-mail"), "lucas@email.com");
    await user.type(screen.getByLabelText("Senha"), "Password123");
    await user.click(screen.getByRole("button", { name: "Entrar" }));

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Painel financeiro" })).toBeInTheDocument();
    });
  });

  it("redirects already authenticated users away from /login", async () => {
    const api = createUnauthenticatedApi({
      refresh: vi.fn<AuthApi["refresh"]>(() => Promise.resolve(AUTH_RESPONSE)),
    });
    renderLogin(api, [{ pathname: "/login", state: { from: "/transactions" } }]);

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Movimentações" })).toBeInTheDocument();
    });
  });

  it("displays safe field errors on 400 and rate-limit alert on 429 without retry button", async () => {
    const user = userEvent.setup();
    const loginMock = vi
      .fn<AuthApi["login"]>()
      .mockRejectedValueOnce(
        new ApiError({
          status: 400,
          title: "Bad Request",
          detail: "raw detail",
          fieldErrors: { password: "raw backend msg", unknownField: "leak" },
        }),
      )
      .mockRejectedValueOnce(
        new ApiError({
          status: 429,
          title: "Too Many Requests",
          detail: "Rate limit exceeded",
          retryAfterSeconds: 45,
        }),
      );

    const api = createUnauthenticatedApi({ login: loginMock });
    const { container } = renderLogin(api);

    await waitFor(() => {
      expect(screen.getByLabelText("E-mail")).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("E-mail"), "lucas@email.com");
    await user.type(screen.getByLabelText("Senha"), "Password123");
    await user.click(screen.getByRole("button", { name: "Entrar" }));

    await waitFor(() => {
      expect(screen.getByLabelText("Senha")).toHaveAttribute("aria-invalid", "true");
    });
    expect(screen.getByLabelText("Senha")).toHaveAttribute("aria-describedby");
    expect(screen.getByText("Informe sua senha.")).toBeInTheDocument();
    expect(screen.queryByText("raw backend msg")).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Entrar" }));

    await waitFor(() => {
      expect(screen.getByRole("alert")).toHaveTextContent(
        "Muitas tentativas. Aguarde 45 segundos e tente novamente.",
      );
    });
    expect(screen.queryByRole("button", { name: "Tentar novamente" })).not.toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();
  });
});
