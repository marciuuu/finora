import { describe, expect, it } from "vitest";
import {
  AMOUNT_ERROR_MESSAGE,
  CATEGORY_ERROR_MESSAGE,
  DATE_ERROR_MESSAGE,
  DESCRIPTION_ERROR_MESSAGE,
  categoriesResponseSchema,
  createInitialDraft,
  createTransactionFormSchema,
  extractTransactionFieldErrors,
  getTodaySaoPauloDate,
  isTransactionDraftDirty,
  isValidTransactionDate,
  normalizeAmountInput,
  transactionResponseSchema,
} from "./transactionSchemas";

const VALID_CATEGORY_ID = "550e8400-e29b-41d4-a716-446655440001";
const TODAY = "2026-04-12";

describe("normalizeAmountInput", () => {
  it("normalizes Brazilian comma decimals, dot decimals, grouped thousands, and integers without float", () => {
    expect(normalizeAmountInput("45,90")).toBe("45.90");
    expect(normalizeAmountInput("45.90")).toBe("45.90");
    expect(normalizeAmountInput("1.250,50")).toBe("1250.50");
    expect(normalizeAmountInput("10")).toBe("10.00");
    expect(normalizeAmountInput("0,5")).toBe("0.50");
    expect(normalizeAmountInput("R$ 99,99")).toBe("99.99");
    expect(normalizeAmountInput("999999999999.99")).toBe("999999999999.99");
    expect(normalizeAmountInput("9007199254740993,99")).toBe("9007199254740993.99");
    expect(normalizeAmountInput("00045,90")).toBe("45.90");
    expect(normalizeAmountInput("0,01")).toBe("0.01");
  });

  it("rejects zero, negative, more than 2 decimals, empty, and non-numeric values", () => {
    expect(normalizeAmountInput("")).toBeNull();
    expect(normalizeAmountInput("   ")).toBeNull();
    expect(normalizeAmountInput("0")).toBeNull();
    expect(normalizeAmountInput("0,00")).toBeNull();
    expect(normalizeAmountInput("0.00")).toBeNull();
    expect(normalizeAmountInput("R$ 0,00")).toBeNull();
    expect(normalizeAmountInput("-10,00")).toBeNull();
    expect(normalizeAmountInput("+10,00")).toBeNull();
    expect(normalizeAmountInput("10,999")).toBeNull();
    expect(normalizeAmountInput("10.001")).toBeNull();
    expect(normalizeAmountInput("1.25,00")).toBeNull();
    expect(normalizeAmountInput("1,250.50")).toBeNull();
    expect(normalizeAmountInput("1e5")).toBeNull();
    expect(normalizeAmountInput("abc")).toBeNull();
  });
});

describe("isValidTransactionDate & getTodaySaoPauloDate", () => {
  it("formats date in America/Sao_Paulo timezone", () => {
    // 2026-04-13T01:30:00Z is still 2026-04-12 22:30 in America/Sao_Paulo (UTC-3)
    expect(getTodaySaoPauloDate(new Date("2026-04-13T01:30:00Z"))).toBe("2026-04-12");
  });

  it("accepts dates between 2000-01-01 and today, rejecting future and invalid calendar dates", () => {
    expect(isValidTransactionDate("2026-04-12", TODAY)).toBe(true);
    expect(isValidTransactionDate("2000-01-01", TODAY)).toBe(true);
    expect(isValidTransactionDate("2024-02-29", TODAY)).toBe(true);
    expect(isValidTransactionDate("2026-04-13", TODAY)).toBe(false);
    expect(isValidTransactionDate("1999-12-31", TODAY)).toBe(false);
    expect(isValidTransactionDate("2026-02-29", TODAY)).toBe(false);
    expect(isValidTransactionDate("2026-02-30", TODAY)).toBe(false);
    expect(isValidTransactionDate("2026-00-10", TODAY)).toBe(false);
    expect(isValidTransactionDate("2026-13-01", TODAY)).toBe(false);
    expect(isValidTransactionDate("", TODAY)).toBe(false);
    expect(isValidTransactionDate("invalid", TODAY)).toBe(false);
  });
});

describe("createTransactionFormSchema", () => {
  const schema = createTransactionFormSchema(TODAY);

  it("validates a complete expense payload and trims optional description", () => {
    const result = schema.safeParse({
      type: "EXPENSE",
      amount: "45,90",
      categoryId: VALID_CATEGORY_ID,
      occurredAt: TODAY,
      description: "  Almoço no trabalho  ",
    });

    expect(result.success).toBe(true);
    if (result.success) {
      expect(result.data).toEqual({
        type: "EXPENSE",
        amount: "45.90",
        categoryId: VALID_CATEGORY_ID,
        occurredAt: TODAY,
        description: "Almoço no trabalho",
      });
    }
  });

  it("omits description when empty or whitespace-only", () => {
    const result = schema.safeParse({
      type: "INCOME",
      amount: "3200",
      categoryId: VALID_CATEGORY_ID,
      occurredAt: TODAY,
      description: "   ",
    });

    expect(result.success).toBe(true);
    if (result.success) {
      expect(result.data).toEqual({
        type: "INCOME",
        amount: "3200.00",
        categoryId: VALID_CATEGORY_ID,
        occurredAt: TODAY,
      });
      expect("description" in result.data).toBe(false);
    }
  });

  it("returns exact SPEC section 8.7 validation messages for all invalid fields", () => {
    const result = schema.safeParse({
      type: "EXPENSE",
      amount: "0",
      categoryId: "",
      occurredAt: "2026-04-13",
      description: "a".repeat(201),
    });

    expect(result.success).toBe(false);
    if (!result.success) {
      const errors = extractTransactionFieldErrors(result.error);
      expect(errors).toEqual({
        amount: AMOUNT_ERROR_MESSAGE,
        categoryId: CATEGORY_ERROR_MESSAGE,
        occurredAt: DATE_ERROR_MESSAGE,
        description: DESCRIPTION_ERROR_MESSAGE,
      });
    }
  });

  it("accepts description at the exact 200-char boundary after trimming and rejects non-UUID categoryId", () => {
    const exactBoundary = schema.safeParse({
      type: "EXPENSE",
      amount: "10,00",
      categoryId: VALID_CATEGORY_ID,
      occurredAt: TODAY,
      description: `  ${"a".repeat(200)}  `,
    });
    expect(exactBoundary.success).toBe(true);
    if (exactBoundary.success) {
      expect(exactBoundary.data.description).toHaveLength(200);
    }

    const badCategory = schema.safeParse({
      type: "EXPENSE",
      amount: "10,00",
      categoryId: "not-a-uuid",
      occurredAt: TODAY,
      description: "",
    });
    expect(badCategory.success).toBe(false);
    if (!badCategory.success) {
      expect(extractTransactionFieldErrors(badCategory.error)).toEqual({
        categoryId: CATEGORY_ERROR_MESSAGE,
      });
    }
  });
});

describe("isTransactionDraftDirty", () => {
  it("detects clean vs dirty drafts accurately", () => {
    const clean = createInitialDraft("EXPENSE", TODAY);
    expect(isTransactionDraftDirty(clean, "EXPENSE", TODAY)).toBe(false);
    expect(isTransactionDraftDirty({ ...clean, amount: "10" }, "EXPENSE", TODAY)).toBe(true);
    expect(isTransactionDraftDirty({ ...clean, categoryId: VALID_CATEGORY_ID }, "EXPENSE", TODAY)).toBe(true);
    expect(isTransactionDraftDirty({ ...clean, description: "Café" }, "EXPENSE", TODAY)).toBe(true);
    expect(isTransactionDraftDirty({ ...clean, occurredAt: "2026-04-11" }, "EXPENSE", TODAY)).toBe(true);
    expect(isTransactionDraftDirty({ ...clean, type: "INCOME" }, "EXPENSE", TODAY)).toBe(true);
  });
});

describe("API response schemas", () => {
  it("validates categoriesResponseSchema and transactionResponseSchema", () => {
    expect(
      categoriesResponseSchema.safeParse({
        items: [
          {
            id: VALID_CATEGORY_ID,
            name: "Alimentação",
            slug: "alimentacao",
            type: "EXPENSE",
            iconKey: "utensils",
            isSystem: true,
          },
        ],
      }).success,
    ).toBe(true);

    expect(
      transactionResponseSchema.safeParse({
        id: "550e8400-e29b-41d4-a716-446655440099",
        type: "EXPENSE",
        amount: "45.90",
        currency: "BRL",
        category: {
          id: VALID_CATEGORY_ID,
          name: "Alimentação",
          iconKey: "utensils",
        },
        occurredAt: TODAY,
        description: null,
        createdAt: "2026-04-12T15:30:00Z",
        updatedAt: "2026-04-12T15:30:00Z",
      }).success,
    ).toBe(true);

    // Rejects non-BRL currency and numeric float amount
    expect(
      transactionResponseSchema.safeParse({
        id: "550e8400-e29b-41d4-a716-446655440099",
        type: "EXPENSE",
        amount: 45.9,
        currency: "BRL",
        category: { id: VALID_CATEGORY_ID, name: "Alimentação", iconKey: "utensils" },
        occurredAt: TODAY,
        createdAt: "2026-04-12T15:30:00Z",
        updatedAt: "2026-04-12T15:30:00Z",
      }).success,
    ).toBe(false);

    expect(
      transactionResponseSchema.safeParse({
        id: "550e8400-e29b-41d4-a716-446655440099",
        type: "EXPENSE",
        amount: "45.90",
        currency: "USD",
        category: { id: VALID_CATEGORY_ID, name: "Alimentação", iconKey: "utensils" },
        occurredAt: TODAY,
        createdAt: "2026-04-12T15:30:00Z",
        updatedAt: "2026-04-12T15:30:00Z",
      }).success,
    ).toBe(false);
  });
});
