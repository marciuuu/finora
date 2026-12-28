import { describe, expect, it } from "vitest";
import {
  formatCurrencyBrl,
  formatExpenseBrl,
  formatIncomeBrl,
  formatMonthLabelPtBr,
  formatPercentagePtBr,
  isNegativeDecimal,
  isZeroDecimal,
  shiftMonthYear,
} from "./currency";

function normalizeSpaces(value: string): string {
  return value.replace(/\u00a0/g, " ");
}

describe("currency formatters (BRL without float arithmetic)", () => {
  it("formats positive, zero, and negative decimal strings into BRL", () => {
    expect(normalizeSpaces(formatCurrencyBrl("1749.50"))).toBe("R$ 1.749,50");
    expect(normalizeSpaces(formatCurrencyBrl("0.00"))).toBe("R$ 0,00");
    expect(normalizeSpaces(formatCurrencyBrl("0"))).toBe("R$ 0,00");
    expect(normalizeSpaces(formatCurrencyBrl("-0.00"))).toBe("R$ 0,00");
    expect(normalizeSpaces(formatCurrencyBrl("-250.75"))).toBe("-R$ 250,75");
    expect(normalizeSpaces(formatCurrencyBrl("  +12.5  "))).toBe("R$ 12,50");
  });

  it("preserves exact precision for large decimal strings beyond IEEE-754 safe integer range", () => {
    expect(normalizeSpaces(formatCurrencyBrl("9007199254740993.99"))).toBe(
      "R$ 9.007.199.254.740.993,99",
    );
  });

  it("rounds 4-decimal backend values using HALF_EVEN without float conversion", () => {
    expect(normalizeSpaces(formatCurrencyBrl("10.0050"))).toBe("R$ 10,00");
    expect(normalizeSpaces(formatCurrencyBrl("10.0150"))).toBe("R$ 10,02");
    expect(normalizeSpaces(formatCurrencyBrl("10.0251"))).toBe("R$ 10,03");
    expect(normalizeSpaces(formatCurrencyBrl("99.9960"))).toBe("R$ 100,00");
    expect(normalizeSpaces(formatCurrencyBrl("-0.0049"))).toBe("R$ 0,00");
    expect(normalizeSpaces(formatCurrencyBrl("-0.0051"))).toBe("-R$ 0,01");
  });

  it("formats income with explicit + sign and expense with explicit - sign", () => {
    expect(normalizeSpaces(formatIncomeBrl("3200.00"))).toBe("+ R$ 3.200,00");
    expect(normalizeSpaces(formatIncomeBrl("0.00"))).toBe("+ R$ 0,00");
    expect(normalizeSpaces(formatExpenseBrl("1450.50"))).toBe("- R$ 1.450,50");
    expect(normalizeSpaces(formatExpenseBrl("0.00"))).toBe("- R$ 0,00");
  });

  it("rejects invalid decimal strings", () => {
    expect(() => formatCurrencyBrl("")).toThrow();
    expect(() => formatCurrencyBrl("   ")).toThrow();
    expect(() => formatCurrencyBrl("abc")).toThrow();
    expect(() => formatCurrencyBrl("10,50")).toThrow();
    expect(() => formatCurrencyBrl("1e5")).toThrow();
    expect(() => formatCurrencyBrl("NaN")).toThrow();
    expect(() => formatCurrencyBrl("10.")).toThrow();
    expect(() => formatCurrencyBrl(".50")).toThrow();
  });

  it("formats percentage strings in pt-BR without float loss", () => {
    expect(formatPercentagePtBr("42.74")).toBe("42,74%");
    expect(formatPercentagePtBr("100.00")).toBe("100,00%");
    expect(formatPercentagePtBr("0")).toBe("0,00%");
    expect(formatPercentagePtBr("-12.34")).toBe("-12,34%");
    expect(formatPercentagePtBr("33.3250")).toBe("33,32%");
    expect(formatPercentagePtBr("33.3350")).toBe("33,34%");
    expect(() => formatPercentagePtBr("invalid")).toThrow();
  });

  it("detects zero and negative decimal strings without float conversion", () => {
    expect(isZeroDecimal("0")).toBe(true);
    expect(isZeroDecimal("0.00")).toBe(true);
    expect(isZeroDecimal("-0.0000")).toBe(true);
    expect(isZeroDecimal("0.0049")).toBe(true);
    expect(isZeroDecimal("0.01")).toBe(false);
    expect(isNegativeDecimal("-0.01")).toBe(true);
    expect(isNegativeDecimal("-0.0051")).toBe(true);
    expect(isNegativeDecimal("-0.0049")).toBe(false);
    expect(isNegativeDecimal("-0.00")).toBe(false);
    expect(isNegativeDecimal("10.00")).toBe(false);
  });

  it("formats YYYY-MM month strings into capitalized pt-BR month labels and falls back safely", () => {
    expect(formatMonthLabelPtBr("2026-04")).toBe("Abril de 2026");
    expect(formatMonthLabelPtBr(" 2026-01 ")).toBe("Janeiro de 2026");
    expect(formatMonthLabelPtBr("2026-12")).toBe("Dezembro de 2026");
    expect(formatMonthLabelPtBr("2026-13")).toBe("2026-13");
    expect(formatMonthLabelPtBr("invalid")).toBe("invalid");
  });

  it("shifts YYYY-MM month strings backward and forward across year boundaries", () => {
    expect(shiftMonthYear("2026-04", -1)).toBe("2026-03");
    expect(shiftMonthYear("2026-04", 1)).toBe("2026-05");
    expect(shiftMonthYear("2026-01", -1)).toBe("2025-12");
    expect(shiftMonthYear("2026-12", 1)).toBe("2027-01");
    expect(shiftMonthYear("invalid", 1)).toBe("invalid");
  });
});
