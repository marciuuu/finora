import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import {
  createInitialTransactionFilters,
  DATE_RANGE_ERROR_MESSAGE,
} from "../model/transactionHistoryModel";
import type { CategoryItem } from "../model/transactionSchemas";
import { TransactionFilters } from "./TransactionFilters";

const FOOD_CATEGORY_ID = "550e8400-e29b-41d4-a716-446655440001";

const CATEGORIES: CategoryItem[] = [
  {
    id: FOOD_CATEGORY_ID,
    name: "Alimentação",
    slug: "alimentacao",
    type: "EXPENSE",
    iconKey: "utensils",
    isSystem: true,
  },
  {
    id: "550e8400-e29b-41d4-a716-446655440007",
    name: "Salário/Renda",
    slug: "salario-renda",
    type: "INCOME",
    iconKey: "wallet",
    isSystem: true,
  },
];

describe("TransactionFilters", () => {
  it("renders accessible search, type pills, date inputs, and category select passing axe", async () => {
    const user = userEvent.setup();
    const onChangeFilters = vi.fn();
    const onClearFilters = vi.fn();
    const initial = createInitialTransactionFilters();

    const { container } = render(
      <TransactionFilters
        filters={initial}
        categories={CATEGORIES}
        categoriesStatus="success"
        onRetryCategories={vi.fn()}
        onChangeFilters={onChangeFilters}
        onClearFilters={onClearFilters}
      />,
    );

    expect(screen.getByRole("button", { name: "Todas" })).toHaveAttribute(
      "aria-pressed",
      "true",
    );
    expect(
      screen.queryByRole("button", { name: /Limpar filtros/i }),
    ).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Despesas (-)" }));
    expect(onChangeFilters).toHaveBeenCalledWith({
      ...initial,
      type: "EXPENSE",
    });

    await user.selectOptions(
      screen.getByLabelText("Categoria"),
      FOOD_CATEGORY_ID,
    );
    expect(onChangeFilters).toHaveBeenCalledWith({
      ...initial,
      categoryId: FOOD_CATEGORY_ID,
    });

    expect(await axe(container)).toHaveNoViolations();
  });

  it("shows inline error when from > to and allows clearing active filters", async () => {
    const user = userEvent.setup();
    const onClearFilters = vi.fn();
    const filters = {
      ...createInitialTransactionFilters(),
      from: "2026-04-20",
      to: "2026-04-10",
    };

    const { container } = render(
      <TransactionFilters
        filters={filters}
        categories={CATEGORIES}
        categoriesStatus="success"
        onRetryCategories={vi.fn()}
        onChangeFilters={vi.fn()}
        onClearFilters={onClearFilters}
      />,
    );

    const fromInput = screen.getByLabelText("De");
    expect(fromInput).toHaveAttribute("aria-invalid", "true");
    expect(screen.getByRole("alert")).toHaveTextContent(DATE_RANGE_ERROR_MESSAGE);
    expect(screen.getByText("2 filtros ativos")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: /Limpar filtros/i }));
    expect(onClearFilters).toHaveBeenCalledTimes(1);

    expect(await axe(container)).toHaveNoViolations();
  });

  it("displays retry action when categories fail to load and passes axe", async () => {
    const user = userEvent.setup();
    const onRetryCategories = vi.fn();

    const { container } = render(
      <TransactionFilters
        filters={createInitialTransactionFilters()}
        categories={[]}
        categoriesStatus="error"
        onRetryCategories={onRetryCategories}
        onChangeFilters={vi.fn()}
        onClearFilters={vi.fn()}
      />,
    );

    expect(
      screen.getByText("Não foi possível carregar a lista de categorias para filtro."),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(onRetryCategories).toHaveBeenCalledTimes(1);
    expect(await axe(container)).toHaveNoViolations();
  });

  it("disables category select while loading, enforces >= 48dp touch targets, and passes axe", async () => {
    const { container } = render(
      <TransactionFilters
        filters={createInitialTransactionFilters()}
        categories={[]}
        categoriesStatus="loading"
        onRetryCategories={vi.fn()}
        onChangeFilters={vi.fn()}
        onClearFilters={vi.fn()}
      />,
    );

    const categorySelect = screen.getByLabelText("Categoria");
    expect(categorySelect).toBeDisabled();
    expect(
      screen.getByRole("option", { name: "Carregando categorias..." }),
    ).toBeInTheDocument();

    expect(screen.getByRole("button", { name: "Todas" }).className).toContain(
      "min-h-12",
    );
    expect(screen.getByRole("button", { name: "Receitas (+)" }).className).toContain(
      "min-h-12",
    );
    expect(screen.getByRole("button", { name: "Despesas (-)" }).className).toContain(
      "min-h-12",
    );
    expect(categorySelect.className).toContain("min-h-12");

    expect(await axe(container)).toHaveNoViolations();
  });
});
