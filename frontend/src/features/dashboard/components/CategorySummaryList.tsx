import {
  BookOpen,
  Car,
  Film,
  HeartPulse,
  Home,
  Tag,
  Utensils,
  Wallet,
} from "lucide-react";
import {
  formatCurrencyBrl,
  formatPercentagePtBr,
} from "../../../shared/formatters/currency";
import {
  parsePercentageProgressValue,
  type CategoryExpenseSummary,
} from "../model/dashboardSchemas";

export interface CategorySummaryListProps {
  items: ReadonlyArray<CategoryExpenseSummary>;
}

function CategoryIcon({ iconKey }: { iconKey: string }) {
  const iconClass = "h-5 w-5 shrink-0";
  switch (iconKey) {
    case "utensils":
      return <Utensils className={iconClass} aria-hidden="true" />;
    case "car":
      return <Car className={iconClass} aria-hidden="true" />;
    case "home":
      return <Home className={iconClass} aria-hidden="true" />;
    case "heart-pulse":
      return <HeartPulse className={iconClass} aria-hidden="true" />;
    case "film":
      return <Film className={iconClass} aria-hidden="true" />;
    case "book-open":
      return <BookOpen className={iconClass} aria-hidden="true" />;
    case "wallet":
      return <Wallet className={iconClass} aria-hidden="true" />;
    default:
      return <Tag className={iconClass} aria-hidden="true" />;
  }
}

function CategorySummaryItem({ item }: { item: CategoryExpenseSummary }) {
  const formattedTotal = formatCurrencyBrl(item.total);
  const formattedPercentage = formatPercentagePtBr(item.percentage);
  const progressValue = parsePercentageProgressValue(item.percentage);

  return (
    <li className="p-4 sm:p-5 space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <span className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-surface-danger text-expense">
            <CategoryIcon iconKey={item.iconKey} />
          </span>
          <div className="flex min-w-0 flex-wrap items-center gap-2">
            <span className="truncate text-body font-semibold text-text-primary">
              {item.categoryName}
            </span>
            <span className="inline-flex items-center rounded-full bg-surface-subtle px-2.5 py-0.5 text-caption font-semibold tabular-nums text-primary">
              ({formattedPercentage})
            </span>
          </div>
        </div>

        <span className="text-body font-bold tabular-nums text-text-primary">
          {formattedTotal}
        </span>
      </div>

      <div
        role="progressbar"
        aria-valuenow={progressValue}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-label={`Participação de ${item.categoryName}: ${formattedPercentage}`}
        className="h-2 w-full overflow-hidden rounded-full bg-surface-subtle"
      >
        <div
          className="h-full rounded-full bg-primary transition-all"
          style={{ width: `${progressValue}%` }}
        />
      </div>
    </li>
  );
}

export function CategorySummaryList({ items }: CategorySummaryListProps) {
  return (
    <section aria-labelledby="category-summary-heading" className="space-y-3">
      <h2 id="category-summary-heading" className="text-h2 font-bold text-text-primary">
        Gastos por categoria
      </h2>

      {items.length === 0 ? (
        <div className="rounded-xl border border-border-subtle bg-surface p-5">
          <p className="text-body-sm text-text-secondary">
            Nenhuma despesa registrada neste mês.
          </p>
        </div>
      ) : (
        <ul className="divide-y divide-border-subtle rounded-xl border border-border-subtle bg-surface">
          {items.map((item) => (
            <CategorySummaryItem key={item.categoryId} item={item} />
          ))}
        </ul>
      )}
    </section>
  );
}
