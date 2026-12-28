import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { axe } from "vitest-axe";
import type { CategoryExpenseSummary } from "../model/dashboardSchemas";
import { CategorySummaryList } from "./CategorySummaryList";

const SAMPLE_CATEGORIES: ReadonlyArray<CategoryExpenseSummary> = [
  {
    categoryId: "550e8400-e29b-41d4-a716-446655440001",
    categoryName: "Alimentação",
    iconKey: "utensils",
    total: "620.00",
    percentage: "42.74",
  },
  {
    categoryId: "550e8400-e29b-41d4-a716-446655440002",
    categoryName: "Transporte",
    iconKey: "car",
    total: "830.50",
    percentage: "57.26",
  },
];

describe("CategorySummaryList", () => {
  it("renders category names, BRL totals, textual percentages, accessible progressbars, and passes axe", async () => {
    const { container } = render(<CategorySummaryList items={SAMPLE_CATEGORIES} />);

    expect(screen.getByRole("heading", { name: "Gastos por categoria" })).toBeInTheDocument();
    expect(screen.getByText("Alimentação")).toBeInTheDocument();
    expect(screen.getByText(/R\$\s*620,00/)).toBeInTheDocument();
    expect(screen.getByText("(42,74%)")).toBeInTheDocument();
    expect(screen.getByText("Transporte")).toBeInTheDocument();
    expect(screen.getByText(/R\$\s*830,50/)).toBeInTheDocument();
    expect(screen.getByText("(57,26%)")).toBeInTheDocument();

    const progressBars = screen.getAllByRole("progressbar");
    expect(progressBars).toHaveLength(2);
    expect(progressBars[0]).toHaveAttribute("aria-valuenow", "43");
    expect(progressBars[1]).toHaveAttribute("aria-valuenow", "57");

    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders an informative empty message when there are no expense categories", async () => {
    const { container } = render(<CategorySummaryList items={[]} />);

    expect(screen.getByText("Nenhuma despesa registrada neste mês.")).toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders all supported icon keys plus fallback icon with accessible progressbar labels", async () => {
    const allIconItems: ReadonlyArray<CategoryExpenseSummary> = [
      {
        categoryId: "550e8400-e29b-41d4-a716-446655440003",
        categoryName: "Moradia",
        iconKey: "home",
        total: "1200.00",
        percentage: "40.00",
      },
      {
        categoryId: "550e8400-e29b-41d4-a716-446655440004",
        categoryName: "Saúde",
        iconKey: "heart-pulse",
        total: "300.00",
        percentage: "10.00",
      },
      {
        categoryId: "550e8400-e29b-41d4-a716-446655440005",
        categoryName: "Lazer",
        iconKey: "film",
        total: "300.00",
        percentage: "10.00",
      },
      {
        categoryId: "550e8400-e29b-41d4-a716-446655440006",
        categoryName: "Educação",
        iconKey: "book-open",
        total: "450.00",
        percentage: "15.00",
      },
      {
        categoryId: "550e8400-e29b-41d4-a716-446655440007",
        categoryName: "Salário/Renda",
        iconKey: "wallet",
        total: "450.00",
        percentage: "15.00",
      },
      {
        categoryId: "550e8400-e29b-41d4-a716-446655440008",
        categoryName: "Outros",
        iconKey: "unknown-fallback-icon",
        total: "300.00",
        percentage: "10.00",
      },
    ];

    const { container } = render(<CategorySummaryList items={allIconItems} />);

    const progressBars = screen.getAllByRole("progressbar");
    expect(progressBars).toHaveLength(6);
    expect(progressBars[0]).toHaveAttribute("aria-label", "Participação de Moradia: 40,00%");
    expect(progressBars[0]).toHaveAttribute("aria-valuemin", "0");
    expect(progressBars[0]).toHaveAttribute("aria-valuemax", "100");
    expect(progressBars[5]).toHaveAttribute("aria-label", "Participação de Outros: 10,00%");

    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders accessible SVG Donut chart and highlights matching slice on hover and focus", async () => {
    const user = userEvent.setup();
    const { container } = render(
      <CategorySummaryList items={SAMPLE_CATEGORIES} totalExpense="1450.50" />,
    );

    const chart = screen.getByRole("img", {
      name: /Gráfico de gastos por categoria: Alimentação 42,74%, Transporte 57,26%/i,
    });
    expect(chart).toBeInTheDocument();

    const foodSlice = container.querySelector(
      'circle[data-category-id="550e8400-e29b-41d4-a716-446655440001"]',
    );
    const transportSlice = container.querySelector(
      'circle[data-category-id="550e8400-e29b-41d4-a716-446655440002"]',
    );
    expect(foodSlice).toHaveAttribute("data-highlighted", "false");
    expect(transportSlice).toHaveAttribute("data-highlighted", "false");

    const foodButton = screen.getByRole("button", { name: /Alimentação/i });
    expect(foodButton.className).toContain("min-h-12");

    await user.hover(foodButton);
    expect(foodSlice).toHaveAttribute("data-highlighted", "true");
    expect(transportSlice).toHaveAttribute("data-highlighted", "false");

    await user.unhover(foodButton);
    expect(foodSlice).toHaveAttribute("data-highlighted", "false");

    const transportButton = screen.getByRole("button", { name: /Transporte/i });
    fireEvent.focus(transportButton);
    expect(transportSlice).toHaveAttribute("data-highlighted", "true");
    expect(foodSlice).toHaveAttribute("data-highlighted", "false");

    fireEvent.blur(transportButton);
    expect(transportSlice).toHaveAttribute("data-highlighted", "false");

    expect(await axe(container)).toHaveNoViolations();
  });
});
