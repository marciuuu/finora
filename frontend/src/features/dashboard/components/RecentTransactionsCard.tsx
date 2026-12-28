import {
  ArrowRight,
  BookOpen,
  Car,
  Film,
  HeartPulse,
  Home,
  Plus,
  Tag,
  Utensils,
  Wallet,
} from "lucide-react";
import { Link } from "react-router-dom";
import { Alert, Button } from "../../../shared/components";
import {
  formatExpenseBrl,
  formatIncomeBrl,
} from "../../../shared/formatters/currency";
import type { TransactionsListStatus } from "../../transactions/hooks/useTransactionsList";
import { formatDateGroupLabel } from "../../transactions/model/transactionHistoryModel";
import type { TransactionResponse } from "../../transactions/model/transactionSchemas";

export interface RecentTransactionsCardProps {
  status: TransactionsListStatus;
  items: ReadonlyArray<TransactionResponse>;
  errorMessage: string | null;
  todayDate: string;
  onRetry: () => void;
  onAddExpense?: () => void;
}

function RecentCategoryIcon({ iconKey }: { iconKey: string }) {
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

function RecentTransactionsSkeleton() {
  return (
    <div
      aria-busy="true"
      aria-label="Carregando últimas movimentações"
      className="space-y-3"
    >
      <span className="sr-only">Carregando últimas movimentações...</span>
      {[0, 1, 2, 3].map((index) => (
        <div
          key={index}
          className="flex items-center justify-between gap-3 rounded-lg py-2"
        >
          <div className="flex items-center gap-3">
            <div className="h-10 w-10 animate-pulse rounded-full bg-border-subtle" />
            <div className="space-y-2">
              <div className="h-3.5 w-32 animate-pulse rounded-full bg-border-subtle" />
              <div className="h-3 w-20 animate-pulse rounded-full bg-border-subtle" />
            </div>
          </div>
          <div className="h-4 w-20 animate-pulse rounded-full bg-border-subtle" />
        </div>
      ))}
    </div>
  );
}

export function RecentTransactionsCard({
  status,
  items,
  errorMessage,
  todayDate,
  onRetry,
  onAddExpense,
}: RecentTransactionsCardProps) {
  return (
    <section
      aria-labelledby="recent-transactions-heading"
      className="rounded-xl border border-border-subtle bg-surface p-5 shadow-card sm:p-6"
    >
      <div className="mb-4 flex items-center justify-between gap-3">
        <h2
          id="recent-transactions-heading"
          className="text-h2 font-bold text-text-primary"
        >
          Últimas movimentações
        </h2>

        <Link
          to="/transactions"
          className="inline-flex min-h-12 items-center gap-1.5 rounded-full px-3 text-body-sm font-semibold text-primary-strong transition-colors hover:bg-surface-subtle focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
        >
          <span>Ver todas</span>
          <ArrowRight className="h-4 w-4 shrink-0" aria-hidden="true" />
        </Link>
      </div>

      {status === "loading" && <RecentTransactionsSkeleton />}

      {status === "error" && (
        <Alert
          variant="error"
          title={errorMessage ?? "Não foi possível carregar as movimentações."}
          action={
            <Button variant="secondary" onClick={onRetry}>
              Tentar novamente
            </Button>
          }
        >
          Tente atualizar para ver seus lançamentos recentes.
        </Alert>
      )}

      {status === "success" && items.length === 0 && (
        <div className="space-y-4 rounded-lg bg-surface-hover px-4 py-6 text-center">
          <p className="text-body-sm text-text-secondary">
            Você ainda não possui lançamentos recentes. Registre sua primeira movimentação para acompanhar o histórico aqui.
          </p>
          {onAddExpense && (
            <div className="flex justify-center">
              <Button variant="secondary" onClick={onAddExpense}>
                <Plus className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>Novo lançamento</span>
              </Button>
            </div>
          )}
        </div>
      )}

      {status === "success" && items.length > 0 && (
        <ul className="divide-y divide-border-subtle">
          {items.map((transaction) => {
            const isIncome = transaction.type === "INCOME";
            const displayTitle =
              transaction.description?.trim() || transaction.category.name;
            const formattedAmount = isIncome
              ? formatIncomeBrl(transaction.amount)
              : formatExpenseBrl(transaction.amount);
            const dateLabel = formatDateGroupLabel(
              transaction.occurredAt,
              todayDate,
            );

            return (
              <li
                key={transaction.id}
                className="flex items-center justify-between gap-3 py-3.5 first:pt-1 last:pb-1"
              >
                <div className="flex min-w-0 flex-1 items-center gap-3">
                  <span
                    className={[
                      "inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full",
                      isIncome
                        ? "bg-surface-subtle text-income"
                        : "bg-surface-danger text-expense",
                    ].join(" ")}
                  >
                    <RecentCategoryIcon iconKey={transaction.category.iconKey} />
                  </span>

                  <div className="min-w-0 flex-1">
                    <p className="truncate text-body-sm font-semibold text-text-primary">
                      {displayTitle}
                    </p>
                    <p className="text-caption text-text-secondary">
                      <span>{transaction.category.name}</span>
                      <span aria-hidden="true"> · </span>
                      <span>{dateLabel}</span>
                    </p>
                  </div>
                </div>

                <p
                  className={[
                    "shrink-0 text-right text-body-sm font-bold tabular-nums",
                    isIncome ? "text-income" : "text-expense",
                  ].join(" ")}
                >
                  <span className="sr-only">
                    {isIncome ? "Receita " : "Despesa "}
                  </span>
                  {formattedAmount}
                </p>
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
