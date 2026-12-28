import type { TransactionResponse, TransactionType } from "./transactionSchemas";

export const DATE_RANGE_ERROR_MESSAGE =
  "A data inicial não pode ser posterior à data final.";
export const DEFAULT_TRANSACTIONS_PAGE_SIZE = 20;

const ISO_DATE_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/;

export interface TransactionFiltersState {
  search: string;
  type: TransactionType | "ALL";
  from: string;
  to: string;
  categoryId: string;
}

export interface TransactionDateGroup {
  date: string;
  label: string;
  items: TransactionResponse[];
}

export function createInitialTransactionFilters(): TransactionFiltersState {
  return {
    search: "",
    type: "ALL",
    from: "",
    to: "",
    categoryId: "",
  };
}

export function hasActiveFilters(filters: TransactionFiltersState): boolean {
  return (
    filters.search.trim().length > 0 ||
    filters.type !== "ALL" ||
    filters.from.length > 0 ||
    filters.to.length > 0 ||
    filters.categoryId.length > 0
  );
}

export function isDateRangeInvalid(from: string, to: string): boolean {
  return from.length > 0 && to.length > 0 && from > to;
}

function getYesterdayIsoDate(todayDate: string): string | null {
  const match = ISO_DATE_PATTERN.exec(todayDate);
  if (!match) {
    return null;
  }
  const year = Number.parseInt(match[1] ?? "0", 10);
  const month = Number.parseInt(match[2] ?? "0", 10);
  const day = Number.parseInt(match[3] ?? "0", 10);
  const yesterday = new Date(Date.UTC(year, month - 1, day - 1));

  const y = String(yesterday.getUTCFullYear()).padStart(4, "0");
  const m = String(yesterday.getUTCMonth() + 1).padStart(2, "0");
  const d = String(yesterday.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function formatDateGroupLabel(occurredAt: string, todayDate: string): string {
  if (occurredAt === todayDate) {
    return "Hoje";
  }

  const yesterday = getYesterdayIsoDate(todayDate);
  if (yesterday && occurredAt === yesterday) {
    return "Ontem";
  }

  const match = ISO_DATE_PATTERN.exec(occurredAt);
  if (!match) {
    return occurredAt;
  }

  return `${match[3]}/${match[2]}/${match[1]}`;
}

export function groupTransactionsByDate(
  items: ReadonlyArray<TransactionResponse>,
  todayDate: string,
): TransactionDateGroup[] {
  const groups: TransactionDateGroup[] = [];
  const groupsByDate = new Map<string, TransactionDateGroup>();

  for (const item of items) {
    const existing = groupsByDate.get(item.occurredAt);
    if (existing) {
      existing.items.push(item);
      continue;
    }

    const nextGroup: TransactionDateGroup = {
      date: item.occurredAt,
      label: formatDateGroupLabel(item.occurredAt, todayDate),
      items: [item],
    };
    groupsByDate.set(item.occurredAt, nextGroup);
    groups.push(nextGroup);
  }

  return groups;
}

function normalizeSearchText(value: string): string {
  return value
    .trim()
    .toLocaleLowerCase("pt-BR")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "");
}

export function filterTransactionsBySearch(
  items: ReadonlyArray<TransactionResponse>,
  searchQuery: string,
): TransactionResponse[] {
  const normalizedQuery = normalizeSearchText(searchQuery);
  if (normalizedQuery.length === 0) {
    return [...items];
  }

  return items.filter((item) => {
    const descriptionText = item.description ? normalizeSearchText(item.description) : "";
    const categoryText = normalizeSearchText(item.category.name);
    return (
      descriptionText.includes(normalizedQuery) || categoryText.includes(normalizedQuery)
    );
  });
}

export function formatDecimalAmountForInput(decimalValue: string): string {
  const trimmed = decimalValue.trim();
  const [integerPart = "0", rawFraction = ""] = trimmed.split(".");
  const fractionPart = rawFraction.slice(0, 2).padEnd(2, "0");
  return `${integerPart},${fractionPart}`;
}
