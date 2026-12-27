import { describe, expect, it } from "vitest";
import {
  dashboardSummarySchema,
  isDashboardEmpty,
  parsePercentageProgressValue,
} from "./dashboardSchemas";

const VALID_SUMMARY = {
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

describe("dashboardSummarySchema", () => {
  it("accepts a valid dashboard summary payload including negative balance", () => {
    const result = dashboardSummarySchema.safeParse({
      ...VALID_SUMMARY,
      balance: "-120.25",
    });

    expect(result.success).toBe(true);
    if (result.success) {
      expect(result.data.month).toBe("2026-04");
      expect(result.data.balance).toBe("-120.25");
      expect(result.data.expensesByCategory).toHaveLength(1);
    }
  });

  it("rejects numeric float values instead of decimal strings", () => {
    const result = dashboardSummarySchema.safeParse({
      ...VALID_SUMMARY,
      totalIncome: 3200,
    });

    expect(result.success).toBe(false);
  });

  it("rejects invalid month format or non-BRL currency", () => {
    expect(
      dashboardSummarySchema.safeParse({ ...VALID_SUMMARY, month: "2026-13" }).success,
    ).toBe(false);
    expect(
      dashboardSummarySchema.safeParse({ ...VALID_SUMMARY, month: "2026-00" }).success,
    ).toBe(false);
    expect(
      dashboardSummarySchema.safeParse({ ...VALID_SUMMARY, month: "2026-4" }).success,
    ).toBe(false);
    expect(
      dashboardSummarySchema.safeParse({ ...VALID_SUMMARY, currency: "USD" }).success,
    ).toBe(false);
  });

  it("accepts up to 4 decimal places and rejects 5 decimal places or invalid category metadata", () => {
    expect(
      dashboardSummarySchema.safeParse({
        ...VALID_SUMMARY,
        totalIncome: "3200.1234",
        balance: "-0.0001",
      }).success,
    ).toBe(true);
    expect(
      dashboardSummarySchema.safeParse({
        ...VALID_SUMMARY,
        totalIncome: "3200.12345",
      }).success,
    ).toBe(false);
    expect(
      dashboardSummarySchema.safeParse({
        ...VALID_SUMMARY,
        expensesByCategory: [
          {
            ...VALID_SUMMARY.expensesByCategory[0],
            categoryId: "not-a-uuid",
          },
        ],
      }).success,
    ).toBe(false);
    expect(
      dashboardSummarySchema.safeParse({
        ...VALID_SUMMARY,
        expensesByCategory: [
          {
            ...VALID_SUMMARY.expensesByCategory[0],
            categoryName: "",
          },
        ],
      }).success,
    ).toBe(false);
  });

  it("rejects negative totalIncome, totalExpense, category total, or percentage", () => {
    expect(
      dashboardSummarySchema.safeParse({ ...VALID_SUMMARY, totalIncome: "-10.00" }).success,
    ).toBe(false);
    expect(
      dashboardSummarySchema.safeParse({ ...VALID_SUMMARY, totalExpense: "-10.00" }).success,
    ).toBe(false);
    expect(
      dashboardSummarySchema.safeParse({
        ...VALID_SUMMARY,
        expensesByCategory: [
          {
            ...VALID_SUMMARY.expensesByCategory[0],
            total: "-5.00",
          },
        ],
      }).success,
    ).toBe(false);
    expect(
      dashboardSummarySchema.safeParse({
        ...VALID_SUMMARY,
        expensesByCategory: [
          {
            ...VALID_SUMMARY.expensesByCategory[0],
            percentage: "-1.00",
          },
        ],
      }).success,
    ).toBe(false);
  });

  it("detects empty dashboard summary accurately including income-only and expense-only months", () => {
    const empty = dashboardSummarySchema.parse({
      month: "2026-04",
      currency: "BRL",
      totalIncome: "0.00",
      totalExpense: "0.00",
      balance: "0.00",
      expensesByCategory: [],
    });
    const incomeOnly = dashboardSummarySchema.parse({
      month: "2026-04",
      currency: "BRL",
      totalIncome: "1500.00",
      totalExpense: "0.00",
      balance: "1500.00",
      expensesByCategory: [],
    });
    const nonEmpty = dashboardSummarySchema.parse(VALID_SUMMARY);

    expect(isDashboardEmpty(empty)).toBe(true);
    expect(isDashboardEmpty(incomeOnly)).toBe(false);
    expect(isDashboardEmpty(nonEmpty)).toBe(false);
  });

  it("clamps and rounds progress percentage value between 0 and 100", () => {
    expect(parsePercentageProgressValue("42.49")).toBe(42);
    expect(parsePercentageProgressValue("42.50")).toBe(43);
    expect(parsePercentageProgressValue("42.74")).toBe(43);
    expect(parsePercentageProgressValue("0.00")).toBe(0);
    expect(parsePercentageProgressValue("100.00")).toBe(100);
    expect(parsePercentageProgressValue("150.00")).toBe(100);
    expect(parsePercentageProgressValue("-10.00")).toBe(0);
    expect(parsePercentageProgressValue("invalid")).toBe(0);
  });
});
