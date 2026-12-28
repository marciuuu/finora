import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import { NetworkError } from "../../../shared/api/problemDetail";
import type { AuthApi } from "../../auth/api/authApi";
import { AuthProvider } from "../../auth/hooks/AuthProvider";
import type { AuthResponse } from "../../auth/model/authSchemas";
import type { CategoriesApi } from "../../transactions/api/categoriesApi";
import type { CreateTransactionApi } from "../../transactions/api/transactionsApi";
import type { DashboardApi } from "../api/dashboardApi";
import type { DashboardSummary } from "../model/dashboardSchemas";
import { DashboardPage } from "./DashboardPage";

const AUTH_RESPONSE: AuthResponse = {
  accessToken: "valid-token",
  expiresIn: 900,
  user: {
    id: "550e8400-e29b-41d4-a716-446655440000",
    name: "Lucas Silva",
    email: "lucas@email.com",
  },
};

const POPULATED_SUMMARY: DashboardSummary = {
  month: "2026-04",
  currency: "BRL",
  totalIncome: "3200.00",
  totalExpense: "1450.50",
  balance: "1749.50",
  expensesByCategory: [
    {
      categoryId: "550e8400-e29b-41d4-a716-446655440001",
      categoryName: "Alimentação",
      iconKey: "utensils",
      total: "620.00",
      percentage: "42.74",
    },
  ],
};

const EMPTY_SUMMARY: DashboardSummary = {
  month: "2026-04",
  currency: "BRL",
  totalIncome: "0.00",
  totalExpense: "0.00",
  balance: "0.00",
  expensesByCategory: [],
};

function createAuthApiMock(): AuthApi {
  return {
    login: vi.fn<AuthApi["login"]>(() => Promise.resolve(AUTH_RESPONSE)),
    register: vi.fn<AuthApi["register"]>(() => Promise.resolve(AUTH_RESPONSE)),
    refresh: vi.fn<AuthApi["refresh"]>(() => Promise.resolve(AUTH_RESPONSE)),
    logout: vi.fn<AuthApi["logout"]>(() => Promise.resolve(undefined)),
    getMe: vi.fn<AuthApi["getMe"]>(() => Promise.resolve(AUTH_RESPONSE.user)),
  };
}

function renderDashboard(api: DashboardApi, onAddExpense?: () => void) {
  return render(
    <MemoryRouter>
      <AuthProvider api={createAuthApiMock()}>
        <DashboardPage api={api} onAddExpense={onAddExpense} />
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe("DashboardPage", () => {
  it("renders accessible loading state with aria-busy=true and passes axe", async () => {
    const pendingApi: DashboardApi = {
      getSummary: vi.fn<DashboardApi["getSummary"]>(() => new Promise(() => undefined)),
    };

    const { container } = renderDashboard(pendingApi);

    await waitFor(() => {
      expect(screen.getByText("Olá, Lucas Silva")).toBeInTheDocument();
    });

    const loadingRegion = screen.getByLabelText("Carregando painel financeiro");
    expect(loadingRegion).toHaveAttribute("aria-busy", "true");
    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders success state with balance, + income, - expense, categories, CTA >= 48dp, and passes axe", async () => {
    const user = userEvent.setup();
    const onAddExpense = vi.fn();
    const api: DashboardApi = {
      getSummary: vi.fn<DashboardApi["getSummary"]>(() => Promise.resolve(POPULATED_SUMMARY)),
    };

    const { container } = renderDashboard(api, onAddExpense);

    await waitFor(() => {
      expect(screen.getByText("Abril de 2026")).toBeInTheDocument();
    });

    expect(screen.getByText("Saldo do mês")).toBeInTheDocument();
    expect(screen.getByText(/R\$\s*1\.749,50/)).toBeInTheDocument();

    expect(screen.getByText("Receitas")).toBeInTheDocument();
    expect(screen.getByText(/\+\s*R\$\s*3\.200,00/)).toBeInTheDocument();

    expect(screen.getByText("Despesas")).toBeInTheDocument();
    expect(screen.getByText(/-\s*R\$\s*1\.450,50/)).toBeInTheDocument();

    expect(screen.getByText("Alimentação")).toBeInTheDocument();
    expect(screen.getByText("(42,74%)")).toBeInTheDocument();

    const ctaButton = screen.getByRole("button", { name: /Adicionar despesa/i });
    expect(ctaButton.className).toContain("min-h-12");
    await user.click(ctaButton);
    expect(onAddExpense).toHaveBeenCalledTimes(1);

    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders explicit minus sign when balance is negative and passes axe", async () => {
    const api: DashboardApi = {
      getSummary: vi.fn<DashboardApi["getSummary"]>(() =>
        Promise.resolve({
          ...POPULATED_SUMMARY,
          totalIncome: "100.00",
          totalExpense: "350.00",
          balance: "-250.00",
        }),
      ),
    };

    const { container } = renderDashboard(api);

    await waitFor(() => {
      expect(screen.getByText(/-R\$\s*250,00/)).toBeInTheDocument();
    });
    expect(screen.getByText(/\+\s*R\$\s*100,00/)).toBeInTheDocument();
    expect(screen.getByText(/-\s*R\$\s*350,00/)).toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders populated dashboard with empty expense categories message for an income-only month", async () => {
    const api: DashboardApi = {
      getSummary: vi.fn<DashboardApi["getSummary"]>(() =>
        Promise.resolve({
          month: "2026-04",
          currency: "BRL",
          totalIncome: "2500.00",
          totalExpense: "0.00",
          balance: "2500.00",
          expensesByCategory: [],
        }),
      ),
    };

    const { container } = renderDashboard(api);

    await waitFor(() => {
      expect(screen.getByText("Nenhuma despesa registrada neste mês.")).toBeInTheDocument();
    });
    expect(screen.getByText(/\+\s*R\$\s*2\.500,00/)).toBeInTheDocument();
    expect(screen.getByText(/-\s*R\$\s*0,00/)).toBeInTheDocument();
    expect(
      screen.queryByText("Você ainda não registrou movimentações neste mês."),
    ).not.toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders empty state with guidance message and Adicionar despesa CTA >= 48dp, and passes axe", async () => {
    const user = userEvent.setup();
    const onAddExpense = vi.fn();
    const api: DashboardApi = {
      getSummary: vi.fn<DashboardApi["getSummary"]>(() => Promise.resolve(EMPTY_SUMMARY)),
    };

    const { container } = renderDashboard(api, onAddExpense);

    await waitFor(() => {
      expect(
        screen.getByText("Você ainda não registrou movimentações neste mês."),
      ).toBeInTheDocument();
    });

    const ctaButton = screen.getByRole("button", { name: /Adicionar despesa/i });
    expect(ctaButton.className).toContain("min-h-12");
    await user.click(ctaButton);
    expect(onAddExpense).toHaveBeenCalledTimes(1);
    expect(await axe(container)).toHaveNoViolations();
  });

  it("forwards explicit month prop to dashboard API", async () => {
    const getSummary = vi.fn<DashboardApi["getSummary"]>(() =>
      Promise.resolve({
        ...POPULATED_SUMMARY,
        month: "2026-03",
      }),
    );
    const api: DashboardApi = { getSummary };

    render(
      <MemoryRouter>
        <AuthProvider api={createAuthApiMock()}>
          <DashboardPage api={api} month="2026-03" />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText("Março de 2026")).toBeInTheDocument();
    });
    expect(getSummary).toHaveBeenCalledWith("2026-03", expect.any(AbortSignal));
  });

  it("renders error state with retry button, recovers on retry, and passes axe", async () => {
    const user = userEvent.setup();
    let shouldFail = true;
    const getSummary = vi.fn<DashboardApi["getSummary"]>(() => {
      if (shouldFail) {
        return Promise.reject(new NetworkError());
      }
      return Promise.resolve(POPULATED_SUMMARY);
    });
    const api: DashboardApi = { getSummary };

    const { container } = renderDashboard(api);

    await waitFor(() => {
      expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível carregar o painel.");
    });
    expect(await axe(container)).toHaveNoViolations();

    shouldFail = false;
    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));

    await waitFor(() => {
      expect(screen.getByText(/R\$\s*1\.749,50/)).toBeInTheDocument();
    });
    expect(getSummary).toHaveBeenCalledTimes(2);
  });

  it("opens TransactionModal on Adicionar despesa, announces Despesa salva, and reloads summary", async () => {
    window.sessionStorage.clear();
    const user = userEvent.setup();
    const categoryId = "550e8400-e29b-41d4-a716-446655440001";
    const getSummary = vi.fn<DashboardApi["getSummary"]>(() =>
      Promise.resolve(POPULATED_SUMMARY),
    );
    const categoriesApi: CategoriesApi = {
      listCategories: vi.fn<CategoriesApi["listCategories"]>(() =>
        Promise.resolve([
          {
            id: categoryId,
            name: "Alimentação",
            slug: "alimentacao",
            type: "EXPENSE",
            iconKey: "utensils",
            isSystem: true,
          },
        ]),
      ),
    };
    const transactionsApi: CreateTransactionApi = {
      createTransaction: vi.fn<CreateTransactionApi["createTransaction"]>(() =>
        Promise.resolve({
          id: "550e8400-e29b-41d4-a716-446655440099",
          type: "EXPENSE",
          amount: "50.00",
          currency: "BRL",
          category: { id: categoryId, name: "Alimentação", iconKey: "utensils" },
          occurredAt: "2026-04-12",
          description: "Jantar",
          createdAt: "2026-04-12T20:00:00Z",
          updatedAt: "2026-04-12T20:00:00Z",
        }),
      ),
    };

    render(
      <MemoryRouter>
        <AuthProvider api={createAuthApiMock()}>
          <DashboardPage
            api={{ getSummary }}
            categoriesApi={categoriesApi}
            transactionsApi={transactionsApi}
          />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByRole("button", { name: /Adicionar despesa/i })).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: /Adicionar despesa/i }));

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Alimentação" })).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("Valor (R$)"), "50,00");
    await user.selectOptions(screen.getByLabelText("Categoria"), categoryId);
    await user.click(screen.getByRole("button", { name: "Salvar despesa" }));

    await waitFor(() => {
      expect(screen.getByRole("status")).toHaveTextContent("Despesa salva");
    });
    expect(getSummary).toHaveBeenCalledTimes(2);
  });

  it("announces Receita salva and reloads summary when saving an INCOME transaction", async () => {
    window.sessionStorage.clear();
    const user = userEvent.setup();
    const salaryCategoryId = "550e8400-e29b-41d4-a716-446655440007";
    const getSummary = vi.fn<DashboardApi["getSummary"]>(() =>
      Promise.resolve(POPULATED_SUMMARY),
    );
    const categoriesApi: CategoriesApi = {
      listCategories: vi.fn<CategoriesApi["listCategories"]>((type) =>
        Promise.resolve(
          type === "INCOME"
            ? [
                {
                  id: salaryCategoryId,
                  name: "Salário/Renda",
                  slug: "salario-renda",
                  type: "INCOME",
                  iconKey: "wallet",
                  isSystem: true,
                },
              ]
            : [
                {
                  id: "550e8400-e29b-41d4-a716-446655440001",
                  name: "Alimentação",
                  slug: "alimentacao",
                  type: "EXPENSE",
                  iconKey: "utensils",
                  isSystem: true,
                },
              ],
        ),
      ),
    };
    const transactionsApi: CreateTransactionApi = {
      createTransaction: vi.fn<CreateTransactionApi["createTransaction"]>(() =>
        Promise.resolve({
          id: "550e8400-e29b-41d4-a716-446655440100",
          type: "INCOME",
          amount: "3200.00",
          currency: "BRL",
          category: { id: salaryCategoryId, name: "Salário/Renda", iconKey: "wallet" },
          occurredAt: "2026-04-12",
          description: "Salário",
          createdAt: "2026-04-12T20:00:00Z",
          updatedAt: "2026-04-12T20:00:00Z",
        }),
      ),
    };

    render(
      <MemoryRouter>
        <AuthProvider api={createAuthApiMock()}>
          <DashboardPage
            api={{ getSummary }}
            categoriesApi={categoriesApi}
            transactionsApi={transactionsApi}
          />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByRole("button", { name: /Adicionar despesa/i })).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: /Adicionar despesa/i }));
    await user.click(screen.getByRole("radio", { name: /Receita/i }));

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Salário/Renda" })).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("Valor (R$)"), "3200,00");
    await user.selectOptions(screen.getByLabelText("Categoria"), salaryCategoryId);
    await user.click(screen.getByRole("button", { name: "Salvar receita" }));

    await waitFor(() => {
      expect(screen.getByRole("status")).toHaveTextContent("Receita salva");
    });
    expect(getSummary).toHaveBeenCalledTimes(2);
  });
});
