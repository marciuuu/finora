import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import { ApiError, NetworkError } from "../../../shared/api/problemDetail";
import type { CategoriesApi } from "../api/categoriesApi";
import type { TransactionsApi } from "../api/transactionsApi";
import { TRANSACTION_DRAFT_STORAGE_KEY } from "../hooks/useTransactionDraft";
import type { CategoryItem, TransactionResponse } from "../model/transactionSchemas";
import { TransactionModal } from "./TransactionModal";

const TODAY = "2026-04-12";
const FOOD_CATEGORY_ID = "550e8400-e29b-41d4-a716-446655440001";
const SALARY_CATEGORY_ID = "550e8400-e29b-41d4-a716-446655440007";

const EXPENSE_CATEGORIES: CategoryItem[] = [
  {
    id: FOOD_CATEGORY_ID,
    name: "Alimentação",
    slug: "alimentacao",
    type: "EXPENSE",
    iconKey: "utensils",
    isSystem: true,
  },
];

const INCOME_CATEGORIES: CategoryItem[] = [
  {
    id: SALARY_CATEGORY_ID,
    name: "Salário/Renda",
    slug: "salario-renda",
    type: "INCOME",
    iconKey: "wallet",
    isSystem: true,
  },
];

const CREATED_EXPENSE: TransactionResponse = {
  id: "550e8400-e29b-41d4-a716-446655440099",
  type: "EXPENSE",
  amount: "45.90",
  currency: "BRL",
  category: {
    id: FOOD_CATEGORY_ID,
    name: "Alimentação",
    iconKey: "utensils",
  },
  occurredAt: TODAY,
  description: "Almoço",
  createdAt: "2026-04-12T15:30:00Z",
  updatedAt: "2026-04-12T15:30:00Z",
};

function createCategoriesApiMock(): CategoriesApi {
  return {
    listCategories: vi.fn<CategoriesApi["listCategories"]>((type) =>
      Promise.resolve(type === "INCOME" ? INCOME_CATEGORIES : EXPENSE_CATEGORIES),
    ),
  };
}

describe("TransactionModal", () => {
  beforeEach(() => {
    window.sessionStorage.clear();
  });

  it("pre-selects EXPENSE and today date, blocks backdrop close, persists draft, and confirms discard (CA-07 & CA-09)", async () => {
    const user = userEvent.setup();
    const onClose = vi.fn();
    const onSuccess = vi.fn();
    const categoriesApi = createCategoriesApiMock();
    const transactionsApi: TransactionsApi = {
      createTransaction: vi.fn<TransactionsApi["createTransaction"]>(),
    };

    const { container } = render(
      <TransactionModal
        open
        todayDate={TODAY}
        categoriesApi={categoriesApi}
        transactionsApi={transactionsApi}
        onClose={onClose}
        onSuccess={onSuccess}
      />,
    );

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Alimentação" })).toBeInTheDocument();
    });

    expect(screen.getByRole("radio", { name: /Despesa/i })).toHaveAttribute(
      "aria-checked",
      "true",
    );
    expect(screen.getByLabelText("Data")).toHaveValue(TODAY);

    // Fill data
    await user.type(screen.getByLabelText("Valor (R$)"), "45,90");
    await user.selectOptions(screen.getByLabelText("Categoria"), FOOD_CATEGORY_ID);
    await user.type(screen.getByLabelText("Descrição (opcional)"), "Almoço");

    // Draft is saved in sessionStorage
    expect(window.sessionStorage.getItem(TRANSACTION_DRAFT_STORAGE_KEY)).toContain("45,90");

    // Backdrop click does NOT close or clear
    await user.click(screen.getByRole("presentation"));
    expect(onClose).not.toHaveBeenCalled();
    expect(screen.getByLabelText("Valor (R$)")).toHaveValue("45,90");

    // Accessibility check
    expect(await axe(container)).toHaveNoViolations();

    // Cancel opens DiscardDraftDialog
    await user.click(screen.getByRole("button", { name: "Cancelar" }));
    expect(
      screen.getByRole("alertdialog", { name: "Descartar o preenchimento?" }),
    ).toBeInTheDocument();

    // Continuing preserves data
    await user.click(screen.getByRole("button", { name: "Continuar preenchendo" }));
    expect(onClose).not.toHaveBeenCalled();
    expect(screen.getByLabelText("Valor (R$)")).toHaveValue("45,90");

    // Confirming discard clears sessionStorage and closes
    await user.click(screen.getByRole("button", { name: "Cancelar" }));
    await user.click(screen.getByRole("button", { name: "Descartar" }));
    expect(onClose).toHaveBeenCalledTimes(1);
    expect(window.sessionStorage.getItem(TRANSACTION_DRAFT_STORAGE_KEY)).toBeNull();
  });

  it("validates fields with exact SPEC 8.7 messages while preserving remaining inputs (CA-08)", async () => {
    const user = userEvent.setup();
    const categoriesApi = createCategoriesApiMock();
    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>();

    render(
      <TransactionModal
        open
        todayDate={TODAY}
        categoriesApi={categoriesApi}
        transactionsApi={{ createTransaction }}
        onClose={vi.fn()}
        onSuccess={vi.fn()}
      />,
    );

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Alimentação" })).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("Valor (R$)"), "0");
    await user.selectOptions(screen.getByLabelText("Categoria"), FOOD_CATEGORY_ID);
    await user.type(screen.getByLabelText("Descrição (opcional)"), "Café");

    await user.click(screen.getByRole("button", { name: "Salvar despesa" }));

    const amountInput = screen.getByLabelText("Valor (R$)");
    expect(amountInput).toHaveAttribute("aria-invalid", "true");
    expect(screen.getByText("Informe um valor maior que zero.")).toBeInTheDocument();

    // Other fields remain intact
    expect(screen.getByLabelText("Categoria")).toHaveValue(FOOD_CATEGORY_ID);
    expect(screen.getByLabelText("Descrição (opcional)")).toHaveValue("Café");
    expect(createTransaction).not.toHaveBeenCalled();
  });

  it("shows Salvando... disabling double submit, recovers from network failure reusing the same Idempotency-Key, and clears draft on success (CA-08)", async () => {
    const user = userEvent.setup();
    const onSuccess = vi.fn();
    const categoriesApi = createCategoriesApiMock();
    let attempt = 0;
    let resolveSecondAttempt: ((value: TransactionResponse) => void) | undefined;

    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>(() => {
      attempt += 1;
      if (attempt === 1) {
        return Promise.reject(new NetworkError());
      }
      return new Promise<TransactionResponse>((resolve) => {
        resolveSecondAttempt = resolve;
      });
    });

    const generateIdempotencyKey = vi.fn(() => "uuid-v4-fixed-key");

    render(
      <TransactionModal
        open
        todayDate={TODAY}
        categoriesApi={categoriesApi}
        transactionsApi={{ createTransaction }}
        generateIdempotencyKey={generateIdempotencyKey}
        onClose={vi.fn()}
        onSuccess={onSuccess}
      />,
    );

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Alimentação" })).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("Valor (R$)"), "45,90");
    await user.selectOptions(screen.getByLabelText("Categoria"), FOOD_CATEGORY_ID);
    await user.type(screen.getByLabelText("Descrição (opcional)"), "Almoço");

    // First attempt fails with network error
    await user.click(screen.getByRole("button", { name: "Salvar despesa" }));

    await waitFor(() => {
      expect(
        screen.getByText("Não foi possível salvar agora. Seus dados continuam preenchidos."),
      ).toBeInTheDocument();
    });

    expect(screen.getByLabelText("Valor (R$)")).toHaveValue("45,90");
    expect(screen.getByRole("button", { name: "Tentar novamente" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Revisar dados" })).toBeInTheDocument();

    // Retry reuses the exact same Idempotency-Key and shows Salvando...
    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));

    const savingButton = screen.getByRole("button", { name: "Salvando..." });
    expect(savingButton).toBeDisabled();
    expect(savingButton).toHaveAttribute("aria-busy", "true");

    resolveSecondAttempt?.(CREATED_EXPENSE);

    await waitFor(() => {
      expect(onSuccess).toHaveBeenCalledWith(CREATED_EXPENSE);
    });

    expect(createTransaction).toHaveBeenCalledTimes(2);
    expect(createTransaction).toHaveBeenNthCalledWith(
      1,
      {
        type: "EXPENSE",
        amount: "45.90",
        categoryId: FOOD_CATEGORY_ID,
        occurredAt: TODAY,
        description: "Almoço",
      },
      "uuid-v4-fixed-key",
    );
    expect(createTransaction).toHaveBeenNthCalledWith(
      2,
      {
        type: "EXPENSE",
        amount: "45.90",
        categoryId: FOOD_CATEGORY_ID,
        occurredAt: TODAY,
        description: "Almoço",
      },
      "uuid-v4-fixed-key",
    );
    expect(window.sessionStorage.getItem(TRANSACTION_DRAFT_STORAGE_KEY)).toBeNull();
  });

  it("switches to INCOME, reloads compatible categories, and updates submit CTA", async () => {
    const user = userEvent.setup();
    const categoriesApi = createCategoriesApiMock();

    render(
      <TransactionModal
        open
        todayDate={TODAY}
        categoriesApi={categoriesApi}
        transactionsApi={{ createTransaction: vi.fn() }}
        onClose={vi.fn()}
        onSuccess={vi.fn()}
      />,
    );

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Alimentação" })).toBeInTheDocument();
    });

    await user.click(screen.getByRole("radio", { name: /Receita/i }));

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Salário/Renda" })).toBeInTheDocument();
    });

    expect(screen.getByRole("heading", { name: "Nova receita" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Salvar receita" })).toBeInTheDocument();
  });

  it("generates a new Idempotency-Key when user reviews and edits fields after a submit failure", async () => {
    const user = userEvent.setup();
    const onSuccess = vi.fn();
    const categoriesApi = createCategoriesApiMock();
    let keyCounter = 0;
    const generateIdempotencyKey = vi.fn(() => `uuid-v4-key-${++keyCounter}`);
    let attempt = 0;

    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>((payload) => {
      attempt += 1;
      if (attempt === 1) {
        return Promise.reject(new NetworkError());
      }
      return Promise.resolve({
        ...CREATED_EXPENSE,
        amount: payload.amount,
        description: payload.description ?? null,
      });
    });

    render(
      <TransactionModal
        open
        todayDate={TODAY}
        categoriesApi={categoriesApi}
        transactionsApi={{ createTransaction }}
        generateIdempotencyKey={generateIdempotencyKey}
        onClose={vi.fn()}
        onSuccess={onSuccess}
      />,
    );

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Alimentação" })).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("Valor (R$)"), "45,90");
    await user.selectOptions(screen.getByLabelText("Categoria"), FOOD_CATEGORY_ID);
    await user.type(screen.getByLabelText("Descrição (opcional)"), "Almoço");

    // Attempt 1 fails with uuid-v4-key-1
    await user.click(screen.getByRole("button", { name: "Salvar despesa" }));

    await waitFor(() => {
      expect(
        screen.getByText("Não foi possível salvar agora. Seus dados continuam preenchidos."),
      ).toBeInTheDocument();
    });

    // User clicks "Revisar dados" and edits Valor
    await user.click(screen.getByRole("button", { name: "Revisar dados" }));
    const amountInput = screen.getByLabelText("Valor (R$)");
    await user.clear(amountInput);
    await user.type(amountInput, "55,00");

    // Attempt 2 sends edited payload with a brand new Idempotency-Key (uuid-v4-key-2)
    await user.click(screen.getByRole("button", { name: "Salvar despesa" }));

    await waitFor(() => {
      expect(onSuccess).toHaveBeenCalledWith(
        expect.objectContaining({ amount: "55.00", description: "Almoço" }),
      );
    });

    expect(createTransaction).toHaveBeenCalledTimes(2);
    expect(createTransaction).toHaveBeenNthCalledWith(
      1,
      {
        type: "EXPENSE",
        amount: "45.90",
        categoryId: FOOD_CATEGORY_ID,
        occurredAt: TODAY,
        description: "Almoço",
      },
      "uuid-v4-key-1",
    );
    expect(createTransaction).toHaveBeenNthCalledWith(
      2,
      {
        type: "EXPENSE",
        amount: "55.00",
        categoryId: FOOD_CATEGORY_ID,
        occurredAt: TODAY,
        description: "Almoço",
      },
      "uuid-v4-key-2",
    );
    expect(generateIdempotencyKey).toHaveBeenCalledTimes(2);
  });

  it("closes immediately without DiscardDraftDialog when form is clean", async () => {
    const user = userEvent.setup();
    const onClose = vi.fn();
    const categoriesApi = createCategoriesApiMock();

    render(
      <TransactionModal
        open
        todayDate={TODAY}
        categoriesApi={categoriesApi}
        transactionsApi={{ createTransaction: vi.fn() }}
        onClose={onClose}
        onSuccess={vi.fn()}
      />,
    );

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Alimentação" })).toBeInTheDocument();
    });

    await user.click(screen.getByRole("button", { name: "Cancelar" }));

    expect(onClose).toHaveBeenCalledTimes(1);
    expect(
      screen.queryByRole("alertdialog", { name: "Descartar o preenchimento?" }),
    ).not.toBeInTheDocument();
  });

  it("recovers from category load error via Tentar novamente and passes axe", async () => {
    const user = userEvent.setup();
    let shouldFail = true;
    const listCategories = vi.fn<CategoriesApi["listCategories"]>(() => {
      if (shouldFail) {
        return Promise.reject(new NetworkError());
      }
      return Promise.resolve(EXPENSE_CATEGORIES);
    });

    const { container } = render(
      <TransactionModal
        open
        todayDate={TODAY}
        categoriesApi={{ listCategories }}
        transactionsApi={{ createTransaction: vi.fn() }}
        onClose={vi.fn()}
        onSuccess={vi.fn()}
      />,
    );

    await waitFor(() => {
      expect(
        screen.getByText("Não foi possível carregar as categorias."),
      ).toBeInTheDocument();
    });
    expect(await axe(container)).toHaveNoViolations();

    shouldFail = false;
    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Alimentação" })).toBeInTheDocument();
    });
    expect(listCategories).toHaveBeenCalledTimes(2);
  });

  it("displays server-side 422 field errors inline preserving user inputs and passes axe", async () => {
    const user = userEvent.setup();
    const categoriesApi = createCategoriesApiMock();
    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>(() =>
      Promise.reject(
        new ApiError({
          status: 422,
          title: "Categoria incompatível",
          detail: "A categoria selecionada não é compatível com este tipo.",
          fieldErrors: { categoryId: "Selecione uma categoria." },
        }),
      ),
    );

    const { container } = render(
      <TransactionModal
        open
        todayDate={TODAY}
        categoriesApi={categoriesApi}
        transactionsApi={{ createTransaction }}
        onClose={vi.fn()}
        onSuccess={vi.fn()}
      />,
    );

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Alimentação" })).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText("Valor (R$)"), "45,90");
    await user.selectOptions(screen.getByLabelText("Categoria"), FOOD_CATEGORY_ID);
    await user.type(screen.getByLabelText("Descrição (opcional)"), "Almoço");
    await user.click(screen.getByRole("button", { name: "Salvar despesa" }));

    await waitFor(() => {
      expect(screen.getByLabelText("Categoria")).toHaveAttribute("aria-invalid", "true");
    });
    expect(
      screen.getByText("A categoria selecionada não é compatível com este tipo."),
    ).toBeInTheDocument();
    expect(screen.getByLabelText("Valor (R$)")).toHaveValue("45,90");
    expect(screen.getByLabelText("Descrição (opcional)")).toHaveValue("Almoço");
    expect(await axe(container)).toHaveNoViolations();
  });

  it("opens DiscardDraftDialog when clicking Cancelar inside the retryable error alert and enforces >= 48dp targets", async () => {
    const user = userEvent.setup();
    const categoriesApi = createCategoriesApiMock();
    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>(() =>
      Promise.reject(new NetworkError()),
    );

    render(
      <TransactionModal
        open
        todayDate={TODAY}
        categoriesApi={categoriesApi}
        transactionsApi={{ createTransaction }}
        onClose={vi.fn()}
        onSuccess={vi.fn()}
      />,
    );

    await waitFor(() => {
      expect(screen.getByRole("option", { name: "Alimentação" })).toBeInTheDocument();
    });

    expect(screen.getByRole("radio", { name: /Despesa/i }).className).toContain("min-h-12");
    expect(screen.getByRole("radio", { name: /Receita/i }).className).toContain("min-h-12");
    expect(screen.getByRole("button", { name: "Salvar despesa" }).className).toContain("min-h-12");

    await user.type(screen.getByLabelText("Valor (R$)"), "45,90");
    await user.selectOptions(screen.getByLabelText("Categoria"), FOOD_CATEGORY_ID);
    await user.click(screen.getByRole("button", { name: "Salvar despesa" }));

    await waitFor(() => {
      expect(screen.getByRole("button", { name: "Tentar novamente" })).toBeInTheDocument();
    });

    const [alertCancelButton] = screen.getAllByRole("button", { name: "Cancelar" });
    expect(alertCancelButton).toBeDefined();
    if (alertCancelButton) {
      await user.click(alertCancelButton);
    }

    expect(
      screen.getByRole("alertdialog", { name: "Descartar o preenchimento?" }),
    ).toBeInTheDocument();
  });
});
