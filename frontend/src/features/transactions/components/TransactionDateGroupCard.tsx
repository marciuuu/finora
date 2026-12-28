import {
  BookOpen,
  Car,
  Film,
  HeartPulse,
  Home,
  Pencil,
  Tag,
  Trash2,
  Utensils,
  Wallet,
} from "lucide-react";
import {
  formatExpenseBrl,
  formatIncomeBrl,
} from "../../../shared/formatters/currency";
import type { TransactionDateGroup } from "../model/transactionHistoryModel";
import type { TransactionResponse } from "../model/transactionSchemas";

export interface TransactionDateGroupCardProps {
  group: TransactionDateGroup;
  onEdit: (transaction: TransactionResponse) => void;
  onDelete: (transaction: TransactionResponse) => void;
}

function TransactionCategoryIcon({ iconKey }: { iconKey: string }) {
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

function TransactionRow({
  transaction,
  onEdit,
  onDelete,
}: {
  transaction: TransactionResponse;
  onEdit: (transaction: TransactionResponse) => void;
  onDelete: (transaction: TransactionResponse) => void;
}) {
  const isIncome = transaction.type === "INCOME";
  const displayTitle = transaction.description?.trim() || transaction.category.name;
  const formattedAmount = isIncome
    ? formatIncomeBrl(transaction.amount)
    : formatExpenseBrl(transaction.amount);
  const typeLabel = isIncome ? "Receita" : "Despesa";

  const iconContainerClass = isIncome
    ? "bg-surface-subtle text-income"
    : "bg-surface-danger text-expense";
  const amountColorClass = isIncome ? "text-income" : "text-expense";

  return (
    <li className="flex flex-wrap items-center justify-between gap-3 p-4 sm:p-5">
      <div className="flex min-w-0 flex-1 items-center gap-3">
        <span
          className={`inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full ${iconContainerClass}`}
        >
          <TransactionCategoryIcon iconKey={transaction.category.iconKey} />
        </span>

        <div className="min-w-0 flex-1 space-y-1">
          <p className="truncate text-body font-semibold text-text-primary">
            {displayTitle}
          </p>
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex items-center rounded-full bg-surface-subtle px-2.5 py-0.5 text-caption font-semibold text-primary">
              {transaction.category.name}
            </span>
          </div>
        </div>
      </div>

      <div className="flex flex-wrap items-center justify-end gap-2">
        <p className={`text-body font-bold tabular-nums ${amountColorClass}`}>
          <span className="sr-only">{typeLabel} </span>
          {formattedAmount}
        </p>

        <div className="flex items-center gap-2">
          <button
            type="button"
            aria-label={`Editar lançamento ${displayTitle}`}
            onClick={() => {
              onEdit(transaction);
            }}
            className="inline-flex min-h-12 min-w-12 items-center justify-center rounded-full text-text-secondary transition-colors hover:bg-surface-subtle hover:text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring scroll-mt-20 scroll-mb-24 cursor-pointer"
          >
            <Pencil className="h-4 w-4 shrink-0" aria-hidden="true" />
          </button>

          <button
            type="button"
            aria-label={`Excluir lançamento ${displayTitle}`}
            onClick={() => {
              onDelete(transaction);
            }}
            className="inline-flex min-h-12 min-w-12 items-center justify-center rounded-full text-text-secondary transition-colors hover:bg-surface-danger hover:text-expense focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring scroll-mt-20 scroll-mb-24 cursor-pointer"
          >
            <Trash2 className="h-4 w-4 shrink-0" aria-hidden="true" />
          </button>
        </div>
      </div>
    </li>
  );
}

export function TransactionDateGroupCard({
  group,
  onEdit,
  onDelete,
}: TransactionDateGroupCardProps) {
  return (
    <div className="space-y-2">
      <h2 className="text-body-sm font-semibold text-text-secondary">
        {group.label}
      </h2>

      <ul className="divide-y divide-border-subtle rounded-xl border border-border-subtle bg-surface">
        {group.items.map((transaction) => (
          <TransactionRow
            key={transaction.id}
            transaction={transaction}
            onEdit={onEdit}
            onDelete={onDelete}
          />
        ))}
      </ul>
    </div>
  );
}
