import { describe, expect, it } from "vitest";
import {
  createInitialTransactionFilters,
  filterTransactionsBySearch,
  formatDateGroupLabel,
  formatDecimalAmountForInput,
  groupTransactionsByDate,
  hasActiveFilters,
  isDateRangeInvalid,
} from "./transactionHistoryModel";
import {
  transactionPageResponseSchema,
  type TransactionResponse,
} from "./transactionSchemas";

const SAMPLE_TRANSACTIONS: TransactionResponse[] = [
  {
    id: "550e8400-e29b-41d4-a716-446655440010",
    type: "EXPENSE",
    amount: "45.90",
    currency: "BRL",
    category: {
      id: "550e8400-e29b-41d4-a716-446655440001",
      name: "Alimentação",
      iconKey: "utensils",
    },
    occurredAt: "2026-04-12",
    description: "Almoço executivo",
    createdAt: "2026-04-12T15:30:00Z",
    updatedAt: "2026-04-12T15:30:00Z",
  },
  {
    id: "550e8400-e29b-41d4-a716-446655440011",
    type: "INCOME",
    amount: "3200.00",
    currency: "BRL",
    category: {
      id: "550e8400-e29b-41d4-a716-446655440007",
      name: "Salário/Renda",
      iconKey: "wallet",
    },
    occurredAt: "2026-04-12",
    description: "Salário mensal",
    createdAt: "2026-04-12T09:00:00Z",
    updatedAt: "2026-04-12T09:00:00Z",
  },
  {
    id: "550e8400-e29b-41d4-a716-446655440012",
    type: "EXPENSE",
    amount: "80.00",
    currency: "BRL",
    category: {
      id: "550e8400-e29b-41d4-a716-446655440002",
      name: "Transporte",
      iconKey: "car",
    },
    occurredAt: "2026-04-11",
    description: null,
    createdAt: "2026-04-11T18:00:00Z",
    updatedAt: "2026-04-11T18:00:00Z",
  },
  {
    id: "550e8400-e29b-41d4-a716-446655440013",
    type: "EXPENSE",
    amount: "120.50",
    currency: "BRL",
    category: {
      id: "550e8400-e29b-41d4-a716-446655440004",
      name: "Saúde",
      iconKey: "heart-pulse",
    },
    occurredAt: "2026-04-05",
    description: "Farmácia",
    createdAt: "2026-04-05T10:00:00Z",
    updatedAt: "2026-04-05T10:00:00Z",
  },
];

describe("transactionHistoryModel", () => {
  it("formats Hoje, Ontem (including month, leap-year, and year boundaries), dd/MM/yyyy, and malformed fallback", () => {
    expect(formatDateGroupLabel("2026-04-12", "2026-04-12")).toBe("Hoje");
    expect(formatDateGroupLabel("2026-04-11", "2026-04-12")).toBe("Ontem");
    expect(formatDateGroupLabel("2026-02-28", "2026-03-01")).toBe("Ontem");
    expect(formatDateGroupLabel("2024-02-29", "2024-03-01")).toBe("Ontem");
    expect(formatDateGroupLabel("2025-12-31", "2026-01-01")).toBe("Ontem");
    expect(formatDateGroupLabel("2026-04-05", "2026-04-12")).toBe("05/04/2026");
    expect(formatDateGroupLabel("invalid-date", "2026-04-12")).toBe("invalid-date");
    expect(formatDateGroupLabel("2026-04-05", "invalid-today")).toBe("05/04/2026");
  });

  it("groups transactions by occurredAt preserving API order and handles empty collections", () => {
    expect(groupTransactionsByDate([], "2026-04-12")).toEqual([]);

    const groups = groupTransactionsByDate(SAMPLE_TRANSACTIONS, "2026-04-12");

    expect(groups).toHaveLength(3);
    expect(groups[0]?.label).toBe("Hoje");
    expect(groups[0]?.items.map((item) => item.id)).toEqual([
      "550e8400-e29b-41d4-a716-446655440010",
      "550e8400-e29b-41d4-a716-446655440011",
    ]);
    expect(groups[1]?.label).toBe("Ontem");
    expect(groups[2]?.label).toBe("05/04/2026");
  });

  it("filters transactions by description or category name ignoring case, accents, and surrounding spaces", () => {
    expect(filterTransactionsBySearch(SAMPLE_TRANSACTIONS, "")).toHaveLength(4);
    expect(filterTransactionsBySearch(SAMPLE_TRANSACTIONS, "   ")).toHaveLength(4);
    expect(
      filterTransactionsBySearch(SAMPLE_TRANSACTIONS, "  almoco  ").map(
        (item) => item.id,
      ),
    ).toEqual(["550e8400-e29b-41d4-a716-446655440010"]);
    expect(
      filterTransactionsBySearch(SAMPLE_TRANSACTIONS, "SALARIO").map((item) => item.id),
    ).toEqual(["550e8400-e29b-41d4-a716-446655440011"]);
    expect(
      filterTransactionsBySearch(SAMPLE_TRANSACTIONS, "transporte").map(
        (item) => item.id,
      ),
    ).toEqual(["550e8400-e29b-41d4-a716-446655440012"]);
    expect(
      filterTransactionsBySearch(SAMPLE_TRANSACTIONS, "saude").map((item) => item.id),
    ).toEqual(["550e8400-e29b-41d4-a716-446655440013"]);
    expect(
      filterTransactionsBySearch(SAMPLE_TRANSACTIONS, "inexistente"),
    ).toEqual([]);
  });

  it("validates date range and active filter state across all fields", () => {
    expect(isDateRangeInvalid("2026-04-15", "2026-04-10")).toBe(true);
    expect(isDateRangeInvalid("2026-04-10", "2026-04-10")).toBe(false);
    expect(isDateRangeInvalid("2026-04-01", "2026-04-10")).toBe(false);
    expect(isDateRangeInvalid("2026-04-01", "")).toBe(false);
    expect(isDateRangeInvalid("", "2026-04-10")).toBe(false);
    expect(isDateRangeInvalid("", "")).toBe(false);

    const initial = createInitialTransactionFilters();
    expect(hasActiveFilters(initial)).toBe(false);
    expect(hasActiveFilters({ ...initial, search: "   " })).toBe(false);
    expect(hasActiveFilters({ ...initial, type: "EXPENSE" })).toBe(true);
    expect(hasActiveFilters({ ...initial, search: "café" })).toBe(true);
    expect(hasActiveFilters({ ...initial, from: "2026-04-01" })).toBe(true);
    expect(hasActiveFilters({ ...initial, to: "2026-04-30" })).toBe(true);
    expect(
      hasActiveFilters({
        ...initial,
        categoryId: "550e8400-e29b-41d4-a716-446655440001",
      }),
    ).toBe(true);
  });

  it("formats decimal string amounts to pt-BR comma input format without float precision loss", () => {
    expect(formatDecimalAmountForInput("45.90")).toBe("45,90");
    expect(formatDecimalAmountForInput("1200.5")).toBe("1200,50");
    expect(formatDecimalAmountForInput("100.0000")).toBe("100,00");
    expect(formatDecimalAmountForInput("100")).toBe("100,00");
    expect(formatDecimalAmountForInput("  45.9  ")).toBe("45,90");
    expect(formatDecimalAmountForInput("9007199254740993.99")).toBe(
      "9007199254740993,99",
    );
  });

  it("validates paginated transaction response contract via Zod", () => {
    const valid = transactionPageResponseSchema.safeParse({
      items: SAMPLE_TRANSACTIONS,
      page: 0,
      size: 20,
      totalElements: 4,
      totalPages: 1,
    });
    expect(valid.success).toBe(true);

    const invalid = transactionPageResponseSchema.safeParse({
      items: [],
      page: -1,
      size: 0,
      totalElements: 0,
      totalPages: 0,
    });
    expect(invalid.success).toBe(false);
  });
});
