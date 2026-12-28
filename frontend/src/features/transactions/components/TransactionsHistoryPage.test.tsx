import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import { NetworkError } from "../../../shared/api/problemDetail";
import type { AuthApi } from "../../auth/api/authApi";
import { AuthProvider } from "../../auth/hooks/AuthProvider";
import type { AuthResponse } from "../../auth/model/authSchemas";
import type { CategoriesApi } from "../api/categoriesApi";
import type { TransactionsApi } from "../api/transactionsApi";
import { DATE_RANGE_ERROR_MESSAGE } from "../model/transactionHistoryModel";
import type {
  CategoryItem,
  TransactionPageResponse,
  TransactionResponse,
} from "../model/transactionSchemas";
import { TransactionsHistoryPage } from "./TransactionsHistoryPage";

const TODAY = "2026-04-12";
const FOOD_CATEGORY_ID = "550e8400-e29b-41d4-a716-446655440001";
const TRANSPORT_CATEGORY_ID = "550e8400-e29b-41d4-a716-446655440002";
const SALARY_CATEGORY_ID = "550e8400-e29b-41d4-a716-446655440007";

const AUTH_RESPONSE: AuthResponse = {
  accessToken: "valid-token",
  expiresIn: 900,
  user: {
    id: "550e8400-e29b-41d4-a716-446655440000",
    name: "Lucas Silva",
    email: "lucas@email.com",
  },
};

const ALL_CATEGORIES: CategoryItem[] = [
  {
    id: FOOD_CATEGORY_ID,
    name: "Alimentação",
    slug: "alimentacao",
    type: "EXPENSE",
    iconKey: "utensils",
    isSystem: true,
  },
  {
    id: TRANSPORT_CATEGORY_ID,
    name: "Transporte",
    slug: "transporte",
    type: "EXPENSE",
    iconKey: "car",
    isSystem: true,
  },
  {
    id: SALARY_CATEGORY_ID,
    name: "Salário/Renda",
    slug: "salario-renda",
    type: "INCOME",
    iconKey: "wallet",
    isSystem: true,
  },
];

const EXPENSE_TODAY: TransactionResponse = {
  id: "550e8400-e29b-41d4-a716-446655440010",
  type: "EXPENSE",
  amount: "45.90",
  currency: "BRL",
  category: {
    id: FOOD_CATEGORY_ID,
    name: "Alimentação",
    iconKey: "utensils",
  },
  occurredAt: "2026-04-12",
  description: "Almoço executivo",
  createdAt: "2026-04-12T15:30:00Z",
  updatedAt: "2026-04-12T15:30:00Z",
};

const INCOME_YESTERDAY: TransactionResponse = {
  id: "550e8400-e29b-41d4-a716-446655440011",
  type: "INCOME",
  amount: "3200.00",
  currency: "BRL",
  category: {
    id: SALARY_CATEGORY_ID,
    name: "Salário/Renda",
    iconKey: "wallet",
  },
  occurredAt: "2026-04-11",
  description: "Salário mensal",
  createdAt: "2026-04-11T09:00:00Z",
  updatedAt: "2026-04-11T09:00:00Z",
};

const POPULATED_PAGE: TransactionPageResponse = {
  items: [EXPENSE_TODAY, INCOME_YESTERDAY],
  page: 0,
  size: 20,
  totalElements: 2,
  totalPages: 1,
};

const EMPTY_PAGE: TransactionPageResponse = {
  items: [],
  page: 0,
  size: 20,
  totalElements: 0,
  totalPages: 0,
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

function createCategoriesApiMock(): CategoriesApi {
  return {
    listCategories: vi.fn<CategoriesApi["listCategories"]>((type) => {
      if (type === "EXPENSE") {
        return Promise.resolve(
          ALL_CATEGORIES.filter((item) => item.type !== "INCOME"),
        );
      }
      if (type === "INCOME") {
        return Promise.resolve(
          ALL_CATEGORIES.filter((item) => item.type !== "EXPENSE"),
        );
      }
      return Promise.resolve(ALL_CATEGORIES);
    }),
  };
}

function createTransactionsApiMock(
  overrides: Partial<TransactionsApi> = {},
): TransactionsApi {
  return {
    createTransaction: vi.fn<TransactionsApi["createTransaction"]>(() =>
      Promise.resolve(EXPENSE_TODAY),
    ),
    listTransactions: vi.fn<TransactionsApi["listTransactions"]>(() =>
      Promise.resolve(POPULATED_PAGE),
    ),
    updateTransaction: vi.fn<TransactionsApi["updateTransaction"]>(() =>
      Promise.resolve({
        ...EXPENSE_TODAY,
        amount: "59.90",
        description: "Almoço especial",
      }),
    ),
    deleteTransaction: vi.fn<TransactionsApi["deleteTransaction"]>(() =>
      Promise.resolve(undefined),
    ),
    ...overrides,
  };
}

describe("TransactionsHistoryPage", () => {
  beforeEach(() => {
    window.sessionStorage.clear();
  });

  it("renders loading skeleton, date-grouped transactions with BRL values and non-color indicators, and passes axe", async () => {
    let resolveList: ((value: TransactionPageResponse) => void) | undefined;
    const listTransactions = vi.fn<TransactionsApi["listTransactions"]>(
      () =>
        new Promise<TransactionPageResponse>((resolve) => {
          resolveList = resolve;
        }),
    );

    const { container } = render(
      <MemoryRouter>
        <AuthProvider api={createAuthApiMock()}>
          <TransactionsHistoryPage
            todayDate={TODAY}
            categoriesApi={createCategoriesApiMock()}
            transactionsApi={createTransactionsApiMock({ listTransactions })}
          />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByLabelText("Carregando movimentações")).toHaveAttribute(
        "aria-busy",
        "true",
      );
    });

    resolveList?.(POPULATED_PAGE);

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Hoje" })).toBeInTheDocument();
    });
    expect(screen.getByRole("heading", { name: "Ontem" })).toBeInTheDocument();
    expect(screen.getByText("Almoço executivo")).toBeInTheDocument();
    expect(screen.getByText("Salário mensal")).toBeInTheDocument();
    expect(screen.getByText(/- R\$\s*45,90/)).toBeInTheDocument();
    expect(screen.getByText(/\+ R\$\s*3\.200,00/)).toBeInTheDocument();
    expect(screen.getByText("Despesa")).toBeInTheDocument();
    expect(screen.getByText("Receita")).toBeInTheDocument();

    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders empty state and recovers from error state via Tentar novamente", async () => {
    const user = userEvent.setup();
    let shouldFail = true;
    const listTransactions = vi.fn<TransactionsApi["listTransactions"]>(() => {
      if (shouldFail) {
        return Promise.reject(new NetworkError());
      }
      return Promise.resolve(EMPTY_PAGE);
    });

    const { container } = render(
      <MemoryRouter>
        <AuthProvider api={createAuthApiMock()}>
          <TransactionsHistoryPage
            todayDate={TODAY}
            categoriesApi={createCategoriesApiMock()}
            transactionsApi={createTransactionsApiMock({ listTransactions })}
          />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByRole("alert")).toHaveTextContent(
        "Não foi possível carregar as movimentações.",
      );
    });
    expect(await axe(container)).toHaveNoViolations();

    shouldFail = false;
    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));

    await waitFor(() => {
      expect(
        screen.getByText("Você ainda não registrou movimentações."),
      ).toBeInTheDocument();
    });
    expect(await axe(container)).toHaveNoViolations();
  });

  it("filters by type/category/period, validates from > to without API call, and filters search client-side", async () => {
    const user = userEvent.setup();
    const listTransactions = vi.fn<TransactionsApi["listTransactions"]>(() =>
      Promise.resolve(POPULATED_PAGE),
    );

    render(
      <MemoryRouter>
        <AuthProvider api={createAuthApiMock()}>
          <TransactionsHistoryPage
            todayDate={TODAY}
            categoriesApi={createCategoriesApiMock()}
            transactionsApi={createTransactionsApiMock({ listTransactions })}
          />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText("Almoço executivo")).toBeInTheDocument();
    });

    const callsAfterInitialLoad = listTransactions.mock.calls.length;

    // Client-side search does not invent backend query params
    await user.type(screen.getByLabelText("Buscar movimentações"), "salário");
    expect(screen.getByText("Salário mensal")).toBeInTheDocument();
    expect(screen.queryByText("Almoço executivo")).not.toBeInTheDocument();
    expect(listTransactions).toHaveBeenCalledTimes(callsAfterInitialLoad);

    // Clear filters restores full list
    await user.click(screen.getByRole("button", { name: /Limpar filtros/i }));
    expect(screen.getByText("Almoço executivo")).toBeInTheDocument();

    // Server-side type pill filter
    await user.click(screen.getByRole("button", { name: "Despesas (-)" }));
    await waitFor(() => {
      const lastCall = listTransactions.mock.calls.at(-1)?.[0];
      expect(lastCall?.type).toBe("EXPENSE");
      expect(lastCall?.page).toBe(0);
    });

    // Invalid date range blocks API call and displays inline error
    await user.type(screen.getByLabelText("De"), "2026-04-20");
    await user.type(screen.getByLabelText("Até"), "2026-04-10");
    expect(screen.getByRole("alert")).toHaveTextContent(DATE_RANGE_ERROR_MESSAGE);
    const callsWhenInvalid = listTransactions.mock.calls.length;
    expect(listTransactions.mock.calls[callsWhenInvalid - 1]?.[0]?.to).not.toBe(
      "2026-04-10",
    );
  });

  it("paginates forward and backward with Página X de Y indicator", async () => {
    const user = userEvent.setup();
    const listTransactions = vi.fn<TransactionsApi["listTransactions"]>((params) => {
      const currentPage = params?.page ?? 0;
      return Promise.resolve({
        items: currentPage === 0 ? [EXPENSE_TODAY] : [INCOME_YESTERDAY],
        page: currentPage,
        size: 1,
        totalElements: 2,
        totalPages: 2,
      });
    });

    render(
      <MemoryRouter>
        <AuthProvider api={createAuthApiMock()}>
          <TransactionsHistoryPage
            todayDate={TODAY}
            pageSize={1}
            categoriesApi={createCategoriesApiMock()}
            transactionsApi={createTransactionsApiMock({ listTransactions })}
          />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText("Página 1 de 2")).toBeInTheDocument();
    });
    expect(screen.getByRole("button", { name: "Anterior" })).toBeDisabled();

    await user.click(screen.getByRole("button", { name: "Próxima" }));

    await waitFor(() => {
      expect(screen.getByText("Página 2 de 2")).toBeInTheDocument();
    });
    expect(screen.getByText("Salário mensal")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Próxima" })).toBeDisabled();

    await user.click(screen.getByRole("button", { name: "Anterior" }));
    await waitFor(() => {
      expect(screen.getByText("Página 1 de 2")).toBeInTheDocument();
    });
  });

  it("edits a transaction via PATCH modal and reloads list with success feedback", async () => {
    const user = userEvent.setup();
    const updateTransaction = vi.fn<TransactionsApi["updateTransaction"]>(() =>
      Promise.resolve({
        ...EXPENSE_TODAY,
        amount: "59.90",
        description: "Almoço especial",
      }),
    );
    const listTransactions = vi.fn<TransactionsApi["listTransactions"]>(() =>
      Promise.resolve(POPULATED_PAGE),
    );

    const { container } = render(
      <MemoryRouter>
        <AuthProvider api={createAuthApiMock()}>
          <TransactionsHistoryPage
            todayDate={TODAY}
            categoriesApi={createCategoriesApiMock()}
            transactionsApi={createTransactionsApiMock({
              listTransactions,
              updateTransaction,
            })}
          />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText("Almoço executivo")).toBeInTheDocument();
    });

    await user.click(
      screen.getByRole("button", { name: "Editar lançamento Almoço executivo" }),
    );

    expect(
      screen.getByRole("heading", { name: "Editar despesa" }),
    ).toBeInTheDocument();
    const amountInput = screen.getByLabelText("Valor (R$)");
    expect(amountInput).toHaveValue("45,90");

    await user.clear(amountInput);
    await user.type(amountInput, "59,90");
    const descriptionInput = screen.getByLabelText("Descrição (opcional)");
    await user.clear(descriptionInput);
    await user.type(descriptionInput, "Almoço especial");

    await user.click(screen.getByRole("button", { name: "Salvar alterações" }));

    await waitFor(() => {
      expect(updateTransaction).toHaveBeenCalledWith(EXPENSE_TODAY.id, {
        type: "EXPENSE",
        amount: "59.90",
        categoryId: FOOD_CATEGORY_ID,
        occurredAt: "2026-04-12",
        description: "Almoço especial",
      });
    });

    await waitFor(() => {
      expect(screen.getByRole("status")).toHaveTextContent(
        "Lançamento atualizado",
      );
    });
    expect(listTransactions).toHaveBeenCalledTimes(2);
    expect(await axe(container)).toHaveNoViolations();
  });

  it("requires explicit confirmation before deleting, displays Lançamento excluído, and steps back when last item on page > 0 is deleted", async () => {
    const user = userEvent.setup();
    const deleteTransaction = vi.fn<TransactionsApi["deleteTransaction"]>(() =>
      Promise.resolve(undefined),
    );
    const listTransactions = vi.fn<TransactionsApi["listTransactions"]>((params) => {
      const currentPage = params?.page ?? 0;
      return Promise.resolve({
        items: currentPage === 0 ? [EXPENSE_TODAY] : [INCOME_YESTERDAY],
        page: currentPage,
        size: 1,
        totalElements: 2,
        totalPages: 2,
      });
    });

    const { container } = render(
      <MemoryRouter>
        <AuthProvider api={createAuthApiMock()}>
          <TransactionsHistoryPage
            todayDate={TODAY}
            pageSize={1}
            categoriesApi={createCategoriesApiMock()}
            transactionsApi={createTransactionsApiMock({
              listTransactions,
              deleteTransaction,
            })}
          />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText("Página 1 de 2")).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: "Próxima" }));
    await waitFor(() => {
      expect(screen.getByText("Salário mensal")).toBeInTheDocument();
    });

    // Open delete confirmation dialog and cancel first
    await user.click(
      screen.getByRole("button", { name: "Excluir lançamento Salário mensal" }),
    );
    expect(
      screen.getByRole("heading", { name: "Excluir lançamento?" }),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Cancelar" }));
    expect(deleteTransaction).not.toHaveBeenCalled();

    // Open again and confirm delete
    await user.click(
      screen.getByRole("button", { name: "Excluir lançamento Salário mensal" }),
    );
    await user.click(screen.getByRole("button", { name: "Excluir" }));

    await waitFor(() => {
      expect(deleteTransaction).toHaveBeenCalledWith(INCOME_YESTERDAY.id);
    });
    await waitFor(() => {
      expect(screen.getByRole("status")).toHaveTextContent("Lançamento excluído");
    });
    // Automatically stepped back to page 0 after deleting sole item on page 1
    await waitFor(() => {
      expect(screen.getByText("Página 1 de 2")).toBeInTheDocument();
    });
    expect(await axe(container)).toHaveNoViolations();
  });

  it("resets page to 0 when filtering by category, renders filtered empty state with Limpar filtros, and enforces >= 48dp row action targets", async () => {
    const user = userEvent.setup();
    const expenseWithoutDescription: TransactionResponse = {
      ...EXPENSE_TODAY,
      id: "550e8400-e29b-41d4-a716-446655440014",
      category: {
        id: TRANSPORT_CATEGORY_ID,
        name: "Transporte",
        iconKey: "car",
      },
      description: null,
    };

    const listTransactions = vi.fn<TransactionsApi["listTransactions"]>((params) => {
      if (params?.categoryId === FOOD_CATEGORY_ID) {
        return Promise.resolve(EMPTY_PAGE);
      }
      const currentPage = params?.page ?? 0;
      return Promise.resolve({
        items:
          currentPage === 0 ? [expenseWithoutDescription] : [INCOME_YESTERDAY],
        page: currentPage,
        size: 1,
        totalElements: 2,
        totalPages: 2,
      });
    });

    const { container } = render(
      <MemoryRouter>
        <AuthProvider api={createAuthApiMock()}>
          <TransactionsHistoryPage
            todayDate={TODAY}
            pageSize={1}
            categoriesApi={createCategoriesApiMock()}
            transactionsApi={createTransactionsApiMock({ listTransactions })}
          />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(
        screen.getByRole("button", { name: "Editar lançamento Transporte" }),
      ).toBeInTheDocument();
    });

    // Verify >= 48x48 dp touch targets on row action buttons
    const editBtn = screen.getByRole("button", {
      name: "Editar lançamento Transporte",
    });
    const deleteBtn = screen.getByRole("button", {
      name: "Excluir lançamento Transporte",
    });
    expect(editBtn.className).toContain("min-h-12");
    expect(editBtn.className).toContain("min-w-12");
    expect(deleteBtn.className).toContain("min-h-12");
    expect(deleteBtn.className).toContain("min-w-12");

    // Go to page 2 (index 1)
    await user.click(screen.getByRole("button", { name: "Próxima" }));
    await waitFor(() => {
      expect(screen.getByText("Página 2 de 2")).toBeInTheDocument();
    });

    // Select category filter -> must reset page to 0 and render filtered empty state
    await user.selectOptions(
      screen.getByLabelText("Categoria"),
      FOOD_CATEGORY_ID,
    );

    await waitFor(() => {
      expect(
        screen.getByText(
          "Nenhuma movimentação encontrada para os filtros selecionados.",
        ),
      ).toBeInTheDocument();
    });
    const lastCall = listTransactions.mock.calls.at(-1)?.[0];
    expect(lastCall?.categoryId).toBe(FOOD_CATEGORY_ID);
    expect(lastCall?.page).toBe(0);
    expect(await axe(container)).toHaveNoViolations();

    // Clear filters restores the list
    const [clearButton] = screen.getAllByRole("button", {
      name: /Limpar filtros/i,
    });
    expect(clearButton).toBeDefined();
    if (clearButton) {
      await user.click(clearButton);
    }
    await waitFor(() => {
      expect(
        screen.getByRole("button", { name: "Editar lançamento Transporte" }),
      ).toBeInTheDocument();
    });
  });

  it("keeps delete confirmation dialog open on DELETE error, allows retry, and supports creating a new expense from history", async () => {
    const user = userEvent.setup();
    let deleteAttempt = 0;
    const deleteTransaction = vi.fn<TransactionsApi["deleteTransaction"]>(() => {
      deleteAttempt += 1;
      if (deleteAttempt === 1) {
        return Promise.reject(new NetworkError());
      }
      return Promise.resolve(undefined);
    });
    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>(() =>
      Promise.resolve(EXPENSE_TODAY),
    );
    const listTransactions = vi.fn<TransactionsApi["listTransactions"]>(() =>
      Promise.resolve(POPULATED_PAGE),
    );

    const { container } = render(
      <MemoryRouter>
        <AuthProvider api={createAuthApiMock()}>
          <TransactionsHistoryPage
            todayDate={TODAY}
            categoriesApi={createCategoriesApiMock()}
            transactionsApi={createTransactionsApiMock({
              listTransactions,
              deleteTransaction,
              createTransaction,
            })}
          />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText("Almoço executivo")).toBeInTheDocument();
    });

    // Delete failure keeps dialog open with inline alert and no success toast
    await user.click(
      screen.getByRole("button", { name: "Excluir lançamento Almoço executivo" }),
    );
    await user.click(screen.getByRole("button", { name: "Excluir" }));

    await waitFor(() => {
      expect(screen.getByRole("alert")).toHaveTextContent(
        "Não foi possível excluir o lançamento. Tente novamente.",
      );
    });
    expect(screen.getByRole("alertdialog")).toBeInTheDocument();
    expect(screen.queryByRole("status")).not.toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();

    // Retry delete succeeds and announces Lançamento excluído
    await user.click(screen.getByRole("button", { name: "Excluir" }));
    await waitFor(() => {
      expect(screen.getByRole("status")).toHaveTextContent("Lançamento excluído");
    });
    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();

    // Create a new expense from the history header CTA
    await user.click(
      screen.getByRole("button", { name: "Adicionar despesa" }),
    );
    const modal = screen.getByRole("dialog");
    await waitFor(() => {
      expect(
        within(modal).getByRole("option", { name: "Alimentação" }),
      ).toBeInTheDocument();
    });
    await user.type(within(modal).getByLabelText("Valor (R$)"), "45,90");
    await user.selectOptions(
      within(modal).getByLabelText("Categoria"),
      FOOD_CATEGORY_ID,
    );
    await user.click(
      within(modal).getByRole("button", { name: "Salvar despesa" }),
    );

    await waitFor(() => {
      expect(screen.getByRole("status")).toHaveTextContent("Despesa salva");
    });
    expect(createTransaction).toHaveBeenCalledTimes(1);
    expect(listTransactions).toHaveBeenCalledTimes(3);
  });
});
