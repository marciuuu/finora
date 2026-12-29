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
import { RegisterPage } from "./RegisterPage";

const AUTH_RESPONSE: AuthResponse = {
  accessToken: "jwt-register-token",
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

function renderRegister(api: AuthApi) {
  return render(
    <MemoryRouter initialEntries={["/register"]}>
      <AuthProvider api={api}>
        <Routes>
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/login" element={<h1>Acesse sua conta</h1>} />
          <Route path="/" element={<h1>Landing Finora</h1>} />
          <Route path="/dashboard" element={<h1>Painel financeiro</h1>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe("RegisterPage (TDD)", () => {
  beforeEach(() => {
    tokenStore.clear();
    localStorage.clear();
    sessionStorage.clear();
  });

  it("validates name, email, and password inline preserving fields and passes axe", async () => {
    const user = userEvent.setup();
    const registerMock = vi.fn<AuthApi["register"]>(() => Promise.resolve(AUTH_RESPONSE));
    const api = createUnauthenticatedApi({ register: registerMock });
    const { container } = renderRegister(api);

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Crie sua conta" })).toBeInTheDocument();
    });

    expect(
      screen.getByText("Mínimo de 8 caracteres, com letra e número."),
    ).toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();

    await user.type(screen.getByLabelText("Nome completo"), "A");
    await user.type(screen.getByLabelText("E-mail"), "lucas@email.com");
    await user.type(screen.getByLabelText("Senha"), "apenasletras");
    await user.click(screen.getByRole("button", { name: "Criar conta" }));

    expect(screen.getByLabelText("Nome completo")).toHaveAttribute("aria-invalid", "true");
    expect(screen.getByLabelText("Senha")).toHaveAttribute("aria-invalid", "true");
    expect(screen.getByLabelText("E-mail")).toHaveValue("lucas@email.com");
    expect(registerMock).not.toHaveBeenCalled();

    expect(await axe(container)).toHaveNoViolations();
  });

  it("displays conflict message on 409 preserving email and name", async () => {
    const user = userEvent.setup();
    const api = createUnauthenticatedApi({
      register: vi.fn<AuthApi["register"]>(() =>
        Promise.reject(
          new ApiError({
            status: 409,
            title: "Conflito",
            detail: "Este e-mail já está cadastrado.",
          }),
        ),
      ),
    });

    const { container } = renderRegister(api);

    await waitFor(() => {
      expect(screen.getByLabelText("Nome completo")).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("Nome completo"), "Lucas Silva");
    await user.type(screen.getByLabelText("E-mail"), "lucas@email.com");
    await user.type(screen.getByLabelText("Senha"), "Password123");
    await user.click(screen.getByRole("button", { name: "Criar conta" }));

    await waitFor(() => {
      expect(screen.getByRole("alert")).toHaveTextContent("Este e-mail já está cadastrado.");
    });

    expect(screen.getByLabelText("Nome completo")).toHaveValue("Lucas Silva");
    expect(screen.getByLabelText("E-mail")).toHaveValue("lucas@email.com");
    expect(await axe(container)).toHaveNoViolations();
  });

  it("registers user, keeps token in memory only, and handles network retry", async () => {
    const user = userEvent.setup();
    const registerMock = vi
      .fn<AuthApi["register"]>()
      .mockRejectedValueOnce(new NetworkError())
      .mockResolvedValueOnce(AUTH_RESPONSE);

    const api = createUnauthenticatedApi({ register: registerMock });
    renderRegister(api);

    await waitFor(() => {
      expect(screen.getByLabelText("Nome completo")).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("Nome completo"), "Lucas Silva");
    await user.type(screen.getByLabelText("E-mail"), "lucas@email.com");
    await user.type(screen.getByLabelText("Senha"), "Password123");
    await user.click(screen.getByRole("button", { name: "Criar conta" }));

    await waitFor(() => {
      expect(screen.getByRole("button", { name: "Tentar novamente" })).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));

    await waitFor(() => {
      expect(
        screen.getByRole("heading", { name: "Conta criada com sucesso" }),
      ).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: /Ir para o painel/i }));

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Painel financeiro" })).toBeInTheDocument();
    });

    expect(registerMock).toHaveBeenCalledTimes(2);
    expect(tokenStore.getAccessToken()).toBe("jwt-register-token");
    expect(localStorage.length).toBe(0);
  });

  it("disables submit button with Criando conta... while submitting and redirects authenticated users", async () => {
    const user = userEvent.setup();
    let resolveRegister: ((value: AuthResponse) => void) | undefined;
    const registerMock = vi.fn<AuthApi["register"]>(
      () =>
        new Promise<AuthResponse>((resolve) => {
          resolveRegister = resolve;
        }),
    );

    const api = createUnauthenticatedApi({ register: registerMock });
    renderRegister(api);

    await waitFor(() => {
      expect(screen.getByLabelText("Nome completo")).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("Nome completo"), "Lucas Silva");
    await user.type(screen.getByLabelText("E-mail"), "lucas@email.com");
    await user.type(screen.getByLabelText("Senha"), "Password123");
    await user.click(screen.getByRole("button", { name: "Criar conta" }));

    const loadingButton = screen.getByRole("button", { name: "Criando conta..." });
    expect(loadingButton).toBeDisabled();
    expect(loadingButton).toHaveAttribute("aria-busy", "true");

    resolveRegister?.(AUTH_RESPONSE);
    await waitFor(() => {
      expect(
        screen.getByRole("heading", { name: "Conta criada com sucesso" }),
      ).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: /Ir para o painel/i }));

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Painel financeiro" })).toBeInTheDocument();
    });
  });

  it("displays safe inline field errors on 422 without leaking raw messages and passes axe", async () => {
    const user = userEvent.setup();
    const api = createUnauthenticatedApi({
      register: vi.fn<AuthApi["register"]>(() =>
        Promise.reject(
          new ApiError({
            status: 422,
            title: "Unprocessable Entity",
            detail: "SQL error detail",
            fieldErrors: {
              email: "raw server email msg",
              secretColumn: "leak",
            },
          }),
        ),
      ),
    });

    const { container } = renderRegister(api);

    await waitFor(() => {
      expect(screen.getByLabelText("Nome completo")).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("Nome completo"), "Lucas Silva");
    await user.type(screen.getByLabelText("E-mail"), "lucas@email.com");
    await user.type(screen.getByLabelText("Senha"), "Password123");
    await user.click(screen.getByRole("button", { name: "Criar conta" }));

    await waitFor(() => {
      expect(screen.getByLabelText("E-mail")).toHaveAttribute("aria-invalid", "true");
    });
    expect(screen.getByLabelText("E-mail")).toHaveAttribute("aria-describedby");
    expect(screen.getByText("Informe um e-mail válido.")).toBeInTheDocument();
    expect(screen.queryByText("raw server email msg")).not.toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();
  });

  it("redirects already authenticated users away from /register", async () => {
    const api = createUnauthenticatedApi({
      refresh: vi.fn<AuthApi["refresh"]>(() => Promise.resolve(AUTH_RESPONSE)),
    });
    renderRegister(api);

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Painel financeiro" })).toBeInTheDocument();
    });
  });
});
