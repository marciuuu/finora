import { z } from "zod";

export const AMOUNT_ERROR_MESSAGE = "Informe um valor maior que zero.";
export const CATEGORY_ERROR_MESSAGE = "Selecione uma categoria.";
export const DATE_ERROR_MESSAGE = "Verifique a data informada.";
export const DESCRIPTION_ERROR_MESSAGE =
  "A descrição deve ter no máximo 200 caracteres.";

const MIN_TRANSACTION_DATE = "2000-01-01";
const MAX_DESCRIPTION_LENGTH = 200;
const ISO_DATE_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/;
const DECIMAL_STRING_PATTERN = /^\d+(?:\.\d{1,4})?$/;
const PT_BR_GROUPED_PATTERN = /^\d{1,3}(?:\.\d{3})+,(\d*)$/;
const COMMA_DECIMAL_PATTERN = /^(\d+)(?:,(\d*))?$/;
const DOT_DECIMAL_PATTERN = /^(\d+)(?:\.(\d*))?$/;

const SAO_PAULO_DATE_FORMATTER = new Intl.DateTimeFormat("en-CA", {
  timeZone: "America/Sao_Paulo",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});

export const transactionTypeSchema = z.enum(["EXPENSE", "INCOME"]);
export type TransactionType = z.infer<typeof transactionTypeSchema>;

export const categoryTypeSchema = z.enum(["EXPENSE", "INCOME", "BOTH"]);
export type CategoryType = z.infer<typeof categoryTypeSchema>;

export const categoryItemSchema = z.object({
  id: z.string().uuid(),
  name: z.string().min(1),
  slug: z.string().min(1),
  type: categoryTypeSchema,
  iconKey: z.string().min(1),
  isSystem: z.boolean(),
});

export type CategoryItem = z.infer<typeof categoryItemSchema>;

export const categoriesResponseSchema = z.object({
  items: z.array(categoryItemSchema),
});

export const transactionCategoryRefSchema = z.object({
  id: z.string().uuid(),
  name: z.string().min(1),
  iconKey: z.string().min(1),
});

export const transactionResponseSchema = z.object({
  id: z.string().uuid(),
  type: transactionTypeSchema,
  amount: z.string().regex(DECIMAL_STRING_PATTERN, AMOUNT_ERROR_MESSAGE),
  currency: z.literal("BRL"),
  category: transactionCategoryRefSchema,
  occurredAt: z.string().regex(ISO_DATE_PATTERN, DATE_ERROR_MESSAGE),
  description: z.string().nullable().optional(),
  createdAt: z.string().min(1),
  updatedAt: z.string().min(1),
});

export type TransactionResponse = z.infer<typeof transactionResponseSchema>;

export const transactionPageResponseSchema = z.object({
  items: z.array(transactionResponseSchema),
  page: z.number().int().min(0),
  size: z.number().int().min(1),
  totalElements: z.number().int().min(0),
  totalPages: z.number().int().min(0),
});

export type TransactionPageResponse = z.infer<typeof transactionPageResponseSchema>;

export const transactionDraftSchema = z.object({
  type: transactionTypeSchema,
  amount: z.string(),
  categoryId: z.string(),
  occurredAt: z.string(),
  description: z.string(),
});

export type TransactionDraft = z.infer<typeof transactionDraftSchema>;

export interface CreateTransactionRequest {
  type: TransactionType;
  amount: string;
  categoryId: string;
  occurredAt: string;
  description?: string;
}

export interface UpdateTransactionRequest {
  type: TransactionType;
  amount: string;
  categoryId: string;
  occurredAt: string;
  description: string | null;
}

export interface ListTransactionsParams {
  from?: string;
  to?: string;
  categoryId?: string;
  type?: TransactionType;
  page?: number;
  size?: number;
}

export function getTodaySaoPauloDate(now: Date = new Date()): string {
  return SAO_PAULO_DATE_FORMATTER.format(now);
}

function parseIntegerAndFraction(cleaned: string): { integerPart: string; fractionPart: string } | null {
  if (PT_BR_GROUPED_PATTERN.test(cleaned)) {
    const [rawInt = "", rawFrac = ""] = cleaned.split(",");
    return { integerPart: rawInt.replace(/\./g, ""), fractionPart: rawFrac };
  }

  const commaMatch = COMMA_DECIMAL_PATTERN.exec(cleaned);
  if (commaMatch) {
    return { integerPart: commaMatch[1] ?? "", fractionPart: commaMatch[2] ?? "" };
  }

  const dotMatch = DOT_DECIMAL_PATTERN.exec(cleaned);
  if (dotMatch) {
    return { integerPart: dotMatch[1] ?? "", fractionPart: dotMatch[2] ?? "" };
  }

  return null;
}

export function normalizeAmountInput(rawValue: string): string | null {
  const cleaned = rawValue
    .trim()
    .replace(/^R\$\s*/i, "")
    .replace(/\s+/g, "");

  if (cleaned.length === 0 || cleaned.startsWith("-") || cleaned.startsWith("+")) {
    return null;
  }

  const parts = parseIntegerAndFraction(cleaned);
  if (!parts || parts.fractionPart.length > 2) {
    return null;
  }

  const paddedFraction = parts.fractionPart.padEnd(2, "0");
  const cents = BigInt(`${parts.integerPart}${paddedFraction}`);
  if (cents <= 0n) {
    return null;
  }

  const normalizedInt = (cents / 100n).toString();
  const normalizedFrac = (cents % 100n).toString().padStart(2, "0");
  return `${normalizedInt}.${normalizedFrac}`;
}

export function isValidTransactionDate(dateValue: string, todayDate: string): boolean {
  const match = ISO_DATE_PATTERN.exec(dateValue.trim());
  if (!match) {
    return false;
  }

  const year = Number.parseInt(match[1] ?? "0", 10);
  const month = Number.parseInt(match[2] ?? "0", 10);
  const day = Number.parseInt(match[3] ?? "0", 10);
  const candidate = new Date(Date.UTC(year, month - 1, day));

  const isRealCalendarDate =
    candidate.getUTCFullYear() === year &&
    candidate.getUTCMonth() === month - 1 &&
    candidate.getUTCDate() === day;

  if (!isRealCalendarDate) {
    return false;
  }

  return dateValue >= MIN_TRANSACTION_DATE && dateValue <= todayDate;
}

export function createTransactionFormSchema(todayDate: string = getTodaySaoPauloDate()) {
  return z
    .object({
      type: transactionTypeSchema,
      amount: z.string().transform((value, ctx) => {
        const normalized = normalizeAmountInput(value);
        if (!normalized) {
          ctx.addIssue({
            code: z.ZodIssueCode.custom,
            message: AMOUNT_ERROR_MESSAGE,
          });
          return z.NEVER;
        }
        return normalized;
      }),
      categoryId: z.string().trim().uuid(CATEGORY_ERROR_MESSAGE),
      occurredAt: z
        .string()
        .trim()
        .refine(
          (value) => isValidTransactionDate(value, todayDate),
          DATE_ERROR_MESSAGE,
        ),
      description: z
        .string()
        .transform((value) => value.trim())
        .refine((value) => value.length <= MAX_DESCRIPTION_LENGTH, DESCRIPTION_ERROR_MESSAGE)
        .transform((value) => (value.length > 0 ? value : undefined)),
    })
    .transform((data): CreateTransactionRequest => ({
      type: data.type,
      amount: data.amount,
      categoryId: data.categoryId,
      occurredAt: data.occurredAt,
      ...(data.description !== undefined ? { description: data.description } : {}),
    }));
}

export function extractTransactionFieldErrors(error: z.ZodError): Record<string, string> {
  const errors: Record<string, string> = {};
  for (const issue of error.issues) {
    const field = issue.path[0];
    if (typeof field === "string" && !(field in errors)) {
      errors[field] = issue.message;
    }
  }
  return errors;
}

export function createInitialDraft(
  initialType: TransactionType = "EXPENSE",
  todayDate: string = getTodaySaoPauloDate(),
): TransactionDraft {
  return {
    type: initialType,
    amount: "",
    categoryId: "",
    occurredAt: todayDate,
    description: "",
  };
}

export function isTransactionDraftDirty(
  draft: TransactionDraft,
  initialType: TransactionType,
  todayDate: string,
): boolean {
  return (
    draft.type !== initialType ||
    draft.amount.trim().length > 0 ||
    draft.categoryId.trim().length > 0 ||
    draft.occurredAt !== todayDate ||
    draft.description.trim().length > 0
  );
}
