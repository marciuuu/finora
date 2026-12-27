import { z } from "zod";
import { isZeroDecimal } from "../../../shared/formatters/currency";

export const decimalStringSchema = z
  .string()
  .regex(/^-?\d+(?:\.\d{1,4})?$/, "Valor decimal inválido.");

export const nonNegativeDecimalStringSchema = z
  .string()
  .regex(/^\d+(?:\.\d{1,4})?$/, "Valor decimal não negativo inválido.");

export const monthYearSchema = z
  .string()
  .regex(/^\d{4}-(0[1-9]|1[0-2])$/, "Mês de referência inválido.");

export const categoryExpenseSummarySchema = z.object({
  categoryId: z.string().uuid(),
  categoryName: z.string().min(1),
  iconKey: z.string().min(1),
  total: nonNegativeDecimalStringSchema,
  percentage: nonNegativeDecimalStringSchema,
});

export const dashboardSummarySchema = z.object({
  month: monthYearSchema,
  currency: z.literal("BRL"),
  totalIncome: nonNegativeDecimalStringSchema,
  totalExpense: nonNegativeDecimalStringSchema,
  balance: decimalStringSchema,
  expensesByCategory: z.array(categoryExpenseSummarySchema),
});

export type CategoryExpenseSummary = z.infer<typeof categoryExpenseSummarySchema>;
export type DashboardSummary = z.infer<typeof dashboardSummarySchema>;

export function isDashboardEmpty(summary: DashboardSummary): boolean {
  return (
    isZeroDecimal(summary.totalIncome) &&
    isZeroDecimal(summary.totalExpense) &&
    isZeroDecimal(summary.balance) &&
    summary.expensesByCategory.length === 0
  );
}

export function parsePercentageProgressValue(percentage: string): number {
  const parts = percentage.split(".");
  const whole = Number.parseInt(parts[0] ?? "0", 10);
  const firstFractionDigit = Number.parseInt((parts[1] ?? "0").charAt(0) || "0", 10);

  if (Number.isNaN(whole)) {
    return 0;
  }

  const rounded = firstFractionDigit >= 5 ? whole + 1 : whole;
  return Math.min(100, Math.max(0, rounded));
}
