import { useId } from "react";
import { ArrowDown, ArrowUp, RotateCcw } from "lucide-react";
import { Alert, Button, Input } from "../../../shared/components";
import type { CategoriesLoadStatus } from "../hooks/useCategories";
import {
  DATE_RANGE_ERROR_MESSAGE,
  hasActiveFilters,
  isDateRangeInvalid,
  type TransactionFiltersState,
} from "../model/transactionHistoryModel";
import type { CategoryItem, TransactionType } from "../model/transactionSchemas";

export interface TransactionFiltersProps {
  filters: TransactionFiltersState;
  categories: ReadonlyArray<CategoryItem>;
  categoriesStatus: CategoriesLoadStatus;
  onRetryCategories: () => void;
  onChangeFilters: (next: TransactionFiltersState) => void;
  onClearFilters: () => void;
}

const TYPE_FILTER_OPTIONS: ReadonlyArray<{
  value: TransactionType | "ALL";
  label: string;
}> = [
  { value: "ALL", label: "Todas" },
  { value: "INCOME", label: "Receitas (+)" },
  { value: "EXPENSE", label: "Despesas (-)" },
];

function TypeFilterIcon({ value }: { value: TransactionType | "ALL" }) {
  if (value === "INCOME") {
    return <ArrowDown className="h-4 w-4 shrink-0" aria-hidden="true" />;
  }
  if (value === "EXPENSE") {
    return <ArrowUp className="h-4 w-4 shrink-0" aria-hidden="true" />;
  }
  return null;
}

export function TransactionFilters({
  filters,
  categories,
  categoriesStatus,
  onRetryCategories,
  onChangeFilters,
  onClearFilters,
}: TransactionFiltersProps) {
  const categorySelectId = useId();
  const dateRangeInvalid = isDateRangeInvalid(filters.from, filters.to);
  const canClear = hasActiveFilters(filters);

  function updateFilter<K extends keyof TransactionFiltersState>(
    field: K,
    value: TransactionFiltersState[K],
  ): void {
    onChangeFilters({
      ...filters,
      [field]: value,
    });
  }

  return (
    <section
      aria-label="Filtros de movimentações"
      className="space-y-4 rounded-xl border border-border-subtle bg-surface p-4 sm:p-5"
    >
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end">
        <div className="min-w-0 flex-1">
          <Input
            label="Buscar movimentações"
            name="search"
            type="search"
            placeholder="Busque por descrição ou categoria"
            value={filters.search}
            onChange={(event) => {
              updateFilter("search", event.target.value);
            }}
          />
        </div>

        {canClear && (
          <Button
            variant="ghost"
            className="w-full sm:w-auto"
            onClick={onClearFilters}
          >
            <RotateCcw className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>Limpar filtros</span>
          </Button>
        )}
      </div>

      <div
        role="group"
        aria-label="Filtrar por tipo"
        className="flex flex-wrap items-center gap-2"
      >
        {TYPE_FILTER_OPTIONS.map((option) => {
          const isSelected = filters.type === option.value;
          const styleClass = isSelected
            ? "bg-primary text-text-on-primary border border-primary"
            : "bg-surface border border-border-subtle text-text-secondary hover:bg-surface-subtle hover:text-primary";

          return (
            <button
              key={option.value}
              type="button"
              aria-pressed={isSelected}
              onClick={() => {
                updateFilter("type", option.value);
              }}
              className={[
                "inline-flex min-h-12 min-w-12 items-center justify-center gap-1.5 rounded-full px-4 py-2 text-body-sm font-semibold transition-colors",
                "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring",
                "scroll-mt-20 scroll-mb-24 cursor-pointer",
                styleClass,
              ].join(" ")}
            >
              <TypeFilterIcon value={option.value} />
              <span>{option.label}</span>
            </button>
          );
        })}
      </div>

      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <Input
          label="De"
          name="from"
          type="date"
          value={filters.from}
          error={dateRangeInvalid ? DATE_RANGE_ERROR_MESSAGE : undefined}
          onChange={(event) => {
            updateFilter("from", event.target.value);
          }}
        />

        <Input
          label="Até"
          name="to"
          type="date"
          value={filters.to}
          onChange={(event) => {
            updateFilter("to", event.target.value);
          }}
        />

        <div className="flex flex-col gap-1.5">
          <label
            htmlFor={categorySelectId}
            className="text-body-sm font-medium text-text-primary"
          >
            Categoria
          </label>
          <select
            id={categorySelectId}
            name="categoryId"
            value={filters.categoryId}
            disabled={categoriesStatus === "loading"}
            onChange={(event) => {
              updateFilter("categoryId", event.target.value);
            }}
            className={[
              "min-h-12 w-full rounded-md border border-border-control bg-surface px-4 py-3 text-body text-text-primary transition-colors",
              "hover:border-text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring",
              "scroll-mt-20 scroll-mb-24 disabled:opacity-60",
            ].join(" ")}
          >
            <option value="">
              {categoriesStatus === "loading"
                ? "Carregando categorias..."
                : "Todas as categorias"}
            </option>
            {categories.map((category) => (
              <option key={category.id} value={category.id}>
                {category.name}
              </option>
            ))}
          </select>
        </div>
      </div>

      {categoriesStatus === "error" && (
        <Alert
          variant="warning"
          action={
            <Button variant="secondary" onClick={onRetryCategories}>
              Tentar novamente
            </Button>
          }
        >
          Não foi possível carregar a lista de categorias para filtro.
        </Alert>
      )}
    </section>
  );
}
