import { useState } from "react";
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
  totalExpense?: string;
}

const CHART_COLOR_VARS = [
  "var(--color-chart-1)",
  "var(--color-chart-2)",
  "var(--color-chart-3)",
  "var(--color-chart-4)",
  "var(--color-chart-5)",
  "var(--color-chart-6)",
  "var(--color-chart-7)",
  "var(--color-chart-8)",
] as const;

const DONUT_SIZE = 184;
const DONUT_CENTER = DONUT_SIZE / 2;
const DONUT_RADIUS = 68;
const DONUT_CIRCUMFERENCE = 2 * Math.PI * DONUT_RADIUS;
const DONUT_STROKE_DEFAULT = 20;
const DONUT_STROKE_ACTIVE = 25;

function getCategoryColorVar(index: number): string {
  return (
    CHART_COLOR_VARS[index % CHART_COLOR_VARS.length] ?? "var(--color-chart-1)"
  );
}

interface DonutSlice {
  item: CategoryExpenseSummary;
  colorVar: string;
  dashLength: number;
  offset: number;
}

function buildDonutSlices(
  items: ReadonlyArray<CategoryExpenseSummary>,
): DonutSlice[] {
  const weights = items.map((item) => {
    const parsed = Number.parseFloat(item.percentage);
    return Number.isFinite(parsed) && parsed > 0 ? parsed : 0;
  });
  const totalWeight = weights.reduce((acc, value) => acc + value, 0);
  const denominator = totalWeight > 0 ? totalWeight : 100;

  let cumulativeOffset = 0;

  return items.map((item, index) => {
    const weight = weights[index] ?? 0;
    const arcLength = (weight / denominator) * DONUT_CIRCUMFERENCE;
    const gap = items.length > 1 && arcLength > 3 ? 2 : 0;
    const dashLength = Math.max(0, arcLength - gap);
    const slice: DonutSlice = {
      item,
      colorVar: getCategoryColorVar(index),
      dashLength,
      offset: cumulativeOffset,
    };
    cumulativeOffset += arcLength;
    return slice;
  });
}

function CategoryIcon({ iconKey }: { iconKey: string }) {
  const iconClass = "h-4 w-4 shrink-0";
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

function CategoryDonutChart({
  slices,
  activeCategoryId,
  totalExpense,
}: {
  slices: ReadonlyArray<DonutSlice>;
  activeCategoryId: string | null;
  totalExpense?: string;
}) {
  const activeSlice =
    slices.find((slice) => slice.item.categoryId === activeCategoryId) ?? null;

  const ariaSummary = slices
    .map(
      (slice) =>
        `${slice.item.categoryName} ${formatPercentagePtBr(slice.item.percentage)}`,
    )
    .join(", ");

  return (
    <div className="relative mx-auto flex h-48 w-48 shrink-0 items-center justify-center">
      <svg
        role="img"
        aria-label={`Gráfico de gastos por categoria: ${ariaSummary}`}
        viewBox={`0 0 ${DONUT_SIZE} ${DONUT_SIZE}`}
        className="h-full w-full overflow-visible"
      >
        <circle
          cx={DONUT_CENTER}
          cy={DONUT_CENTER}
          r={DONUT_RADIUS}
          fill="none"
          stroke="var(--color-chart-track)"
          strokeWidth={DONUT_STROKE_DEFAULT}
        />

        {slices.map((slice) => {
          const isHighlighted = activeCategoryId === slice.item.categoryId;
          const isDimmed = activeCategoryId !== null && !isHighlighted;
          const remaining = Math.max(0, DONUT_CIRCUMFERENCE - slice.dashLength);

          return (
            <circle
              key={slice.item.categoryId}
              cx={DONUT_CENTER}
              cy={DONUT_CENTER}
              r={DONUT_RADIUS}
              fill="none"
              stroke={slice.colorVar}
              strokeWidth={
                isHighlighted ? DONUT_STROKE_ACTIVE : DONUT_STROKE_DEFAULT
              }
              strokeDasharray={`${slice.dashLength} ${remaining}`}
              strokeDashoffset={-slice.offset}
              transform={`rotate(-90 ${DONUT_CENTER} ${DONUT_CENTER})`}
              data-category-id={slice.item.categoryId}
              data-highlighted={isHighlighted ? "true" : "false"}
              className="transition-all duration-200"
              style={{ opacity: isDimmed ? 0.35 : 1 }}
            />
          );
        })}
      </svg>

      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center px-6 text-center"
      >
        {activeSlice ? (
          <>
            <span className="max-w-full truncate text-caption font-semibold text-text-secondary">
              {activeSlice.item.categoryName}
            </span>
            <span className="text-h2 font-bold tabular-nums text-text-primary">
              {formatPercentagePtBr(activeSlice.item.percentage)}
            </span>
          </>
        ) : totalExpense ? (
          <>
            <span className="text-caption font-medium text-text-secondary">
              Total
            </span>
            <span className="text-body font-bold tabular-nums text-text-primary">
              {formatCurrencyBrl(totalExpense)}
            </span>
          </>
        ) : (
          <>
            <span className="text-h2 font-bold tabular-nums text-text-primary">
              {slices.length}
            </span>
            <span className="text-caption font-medium text-text-secondary">
              {slices.length === 1 ? "categoria" : "categorias"}
            </span>
          </>
        )}
      </div>
    </div>
  );
}

function CategorySummaryItem({
  item,
  colorVar,
  isActive,
  onActivate,
  onDeactivate,
}: {
  item: CategoryExpenseSummary;
  colorVar: string;
  isActive: boolean;
  onActivate: () => void;
  onDeactivate: () => void;
}) {
  const formattedTotal = formatCurrencyBrl(item.total);
  const formattedPercentage = formatPercentagePtBr(item.percentage);
  const progressValue = parsePercentageProgressValue(item.percentage);

  return (
    <li
      className={[
        "rounded-lg px-2 py-2.5 transition-colors",
        isActive ? "bg-surface-hover" : "hover:bg-surface-hover",
      ].join(" ")}
    >
      <button
        type="button"
        aria-pressed={isActive}
        onMouseEnter={onActivate}
        onMouseLeave={onDeactivate}
        onFocus={onActivate}
        onBlur={onDeactivate}
        onClick={() => {
          if (isActive) {
            onDeactivate();
          } else {
            onActivate();
          }
        }}
        className="flex min-h-12 w-full cursor-pointer items-center justify-between gap-3 rounded-md text-left focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
      >
        <span className="flex min-w-0 items-center gap-3">
          <span
            aria-hidden="true"
            className="h-3 w-3 shrink-0 rounded-full"
            style={{ backgroundColor: colorVar }}
          />
          <span className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-surface-subtle text-primary-strong">
            <CategoryIcon iconKey={item.iconKey} />
          </span>
          <span className="flex min-w-0 flex-wrap items-center gap-1.5">
            <span className="truncate text-body-sm font-semibold text-text-primary">
              {item.categoryName}
            </span>
            <span className="inline-flex items-center rounded-full bg-surface-subtle px-2 py-0.5 text-caption font-semibold tabular-nums text-primary-strong">
              ({formattedPercentage})
            </span>
          </span>
        </span>

        <span className="shrink-0 text-body-sm font-bold tabular-nums text-text-primary">
          {formattedTotal}
        </span>
      </button>

      <div
        role="progressbar"
        aria-valuenow={progressValue}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-label={`Participação de ${item.categoryName}: ${formattedPercentage}`}
        className="mt-2 h-2 w-full overflow-hidden rounded-full bg-surface-subtle"
      >
        <div
          className="h-full rounded-full transition-all duration-300"
          style={{ width: `${progressValue}%`, backgroundColor: colorVar }}
        />
      </div>
    </li>
  );
}

export function CategorySummaryList({
  items,
  totalExpense,
}: CategorySummaryListProps) {
  const [activeCategoryId, setActiveCategoryId] = useState<string | null>(null);
  const slices = buildDonutSlices(items);

  return (
    <section
      aria-labelledby="category-summary-heading"
      className="rounded-xl border border-border-subtle bg-surface p-5 shadow-card sm:p-6"
    >
      <div className="mb-4 flex items-center justify-between gap-3">
        <h2
          id="category-summary-heading"
          className="text-h2 font-bold text-text-primary"
        >
          Gastos por categoria
        </h2>
        {items.length > 0 && (
          <span className="text-caption font-semibold text-text-secondary">
            {items.length} {items.length === 1 ? "categoria" : "categorias"}
          </span>
        )}
      </div>

      {items.length === 0 ? (
        <div className="rounded-lg bg-surface-hover px-4 py-6 text-center">
          <p className="text-body-sm text-text-secondary">
            Nenhuma despesa registrada neste mês.
          </p>
        </div>
      ) : (
        <div className="space-y-5">
          <CategoryDonutChart
            slices={slices}
            activeCategoryId={activeCategoryId}
            totalExpense={totalExpense}
          />

          <ul className="divide-y divide-border-subtle">
            {slices.map((slice) => (
              <CategorySummaryItem
                key={slice.item.categoryId}
                item={slice.item}
                colorVar={slice.colorVar}
                isActive={activeCategoryId === slice.item.categoryId}
                onActivate={() => {
                  setActiveCategoryId(slice.item.categoryId);
                }}
                onDeactivate={() => {
                  setActiveCategoryId((current) =>
                    current === slice.item.categoryId ? null : current,
                  );
                }}
              />
            ))}
          </ul>
        </div>
      )}
    </section>
  );
}
