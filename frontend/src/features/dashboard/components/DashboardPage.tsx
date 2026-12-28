import { useState, type ReactNode } from "react";
import { ArrowDown, ArrowUp, Plus } from "lucide-react";
import { AppLayout } from "../../../app/AppLayout";
import { Alert, Button } from "../../../shared/components";
import {
  formatCurrencyBrl,
  formatExpenseBrl,
  formatIncomeBrl,
  formatMonthLabelPtBr,
} from "../../../shared/formatters/currency";
import { useAuth } from "../../auth/hooks/useAuth";
import type { CategoriesApi } from "../../transactions/api/categoriesApi";
import type { CreateTransactionApi } from "../../transactions/api/transactionsApi";
import { TransactionModal } from "../../transactions/components/TransactionModal";
import type { TransactionResponse } from "../../transactions/model/transactionSchemas";
import type { DashboardApi } from "../api/dashboardApi";
import { useDashboardSummary } from "../hooks/useDashboardSummary";
import { isDashboardEmpty, type DashboardSummary } from "../model/dashboardSchemas";
import { CategorySummaryList } from "./CategorySummaryList";

export interface DashboardPageProps {
  api?: DashboardApi;
  categoriesApi?: CategoriesApi;
  transactionsApi?: CreateTransactionApi;
  month?: string;
  onAddExpense?: () => void;
}

function DashboardSkeleton() {
  return (
    <div
      aria-busy="true"
      aria-label="Carregando painel financeiro"
      className="space-y-6"
    >
      <span className="sr-only">Carregando painel financeiro...</span>
      <div className="space-y-3 py-2">
        <div className="h-4 w-28 animate-pulse rounded-full bg-border-subtle" />
        <div className="h-10 w-52 animate-pulse rounded-lg bg-border-subtle" />
        <div className="h-12 w-48 animate-pulse rounded-full bg-border-subtle" />
      </div>
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <div className="h-28 animate-pulse rounded-xl bg-border-subtle" />
        <div className="h-28 animate-pulse rounded-xl bg-border-subtle" />
      </div>
      <div className="h-36 animate-pulse rounded-xl bg-border-subtle" />
    </div>
  );
}

function BalanceHero({
  balance,
  action,
}: {
  balance: string;
  action?: ReactNode;
}) {
  return (
    <div className="space-y-4">
      <div className="space-y-1">
        <p className="text-body-sm font-medium text-text-secondary">Saldo do mês</p>
        <p className="text-display font-bold tracking-tight tabular-nums text-text-primary">
          {formatCurrencyBrl(balance)}
        </p>
      </div>
      {action && <div className="flex flex-wrap items-center gap-3">{action}</div>}
    </div>
  );
}

function SummaryMetricCards({
  totalIncome,
  totalExpense,
}: {
  totalIncome: string;
  totalExpense: string;
}) {
  return (
    <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
      <div className="rounded-xl border border-border-subtle bg-surface p-5 space-y-3">
        <div className="flex items-center gap-3">
          <span className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-surface-subtle text-income">
            <ArrowDown className="h-5 w-5" aria-hidden="true" />
          </span>
          <span className="text-body-sm font-semibold text-text-secondary">Receitas</span>
        </div>
        <p className="text-h1 font-bold tracking-tight tabular-nums text-income">
          {formatIncomeBrl(totalIncome)}
        </p>
      </div>

      <div className="rounded-xl border border-border-subtle bg-surface p-5 space-y-3">
        <div className="flex items-center gap-3">
          <span className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-surface-danger text-expense">
            <ArrowUp className="h-5 w-5" aria-hidden="true" />
          </span>
          <span className="text-body-sm font-semibold text-text-secondary">Despesas</span>
        </div>
        <p className="text-h1 font-bold tracking-tight tabular-nums text-expense">
          {formatExpenseBrl(totalExpense)}
        </p>
      </div>
    </div>
  );
}

function AddExpenseCta({
  onAddExpense,
  compact = false,
}: {
  onAddExpense?: () => void;
  compact?: boolean;
}) {
  return (
    <Button
      variant="primary"
      fullWidth={!compact}
      className={compact ? "w-full sm:w-auto" : undefined}
      onClick={onAddExpense}
    >
      <Plus className="h-5 w-5 shrink-0" aria-hidden="true" />
      <span>Adicionar despesa</span>
    </Button>
  );
}

function DashboardContent({
  summary,
  onAddExpense,
}: {
  summary: DashboardSummary;
  onAddExpense?: () => void;
}) {
  if (isDashboardEmpty(summary)) {
    return (
      <div className="space-y-6">
        <BalanceHero balance={summary.balance} />
        <div className="rounded-xl border border-border-subtle bg-surface p-6 text-center space-y-4">
          <p className="text-body text-text-secondary">
            Você ainda não registrou movimentações neste mês.
          </p>
          <div className="flex justify-center">
            <AddExpenseCta onAddExpense={onAddExpense} compact />
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-8">
      <BalanceHero
        balance={summary.balance}
        action={<AddExpenseCta onAddExpense={onAddExpense} compact />}
      />
      <SummaryMetricCards
        totalIncome={summary.totalIncome}
        totalExpense={summary.totalExpense}
      />
      <CategorySummaryList items={summary.expensesByCategory} />
    </div>
  );
}

export function DashboardPage({
  api,
  categoriesApi,
  transactionsApi,
  month,
  onAddExpense,
}: DashboardPageProps) {
  const { user, logout } = useAuth();
  const { status, summary, errorMessage, reload } = useDashboardSummary({ api, month });
  const [isTransactionModalOpen, setIsTransactionModalOpen] = useState(false);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  function handleOpenAddExpense(): void {
    if (onAddExpense) {
      onAddExpense();
      return;
    }
    setSuccessMessage(null);
    setIsTransactionModalOpen(true);
  }

  function handleTransactionSaved(transaction: TransactionResponse): void {
    setIsTransactionModalOpen(false);
    setSuccessMessage(transaction.type === "INCOME" ? "Receita salva" : "Despesa salva");
    reload();
  }

  return (
    <AppLayout
      userName={user?.name}
      onLogout={() => {
        void logout();
      }}
    >
      <section aria-labelledby="dashboard-heading" className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h1
            id="dashboard-heading"
            className="text-h1 font-bold tracking-tight text-text-primary"
          >
            Painel financeiro
          </h1>
          {summary && (
            <p className="inline-flex items-center rounded-full border border-border-subtle bg-surface px-3.5 py-1.5 text-body-sm font-medium text-text-secondary">
              {formatMonthLabelPtBr(summary.month)}
            </p>
          )}
        </div>

        {successMessage && <Alert variant="success">{successMessage}</Alert>}

        {status === "loading" && <DashboardSkeleton />}

        {status === "error" && (
          <Alert
            variant="error"
            title={errorMessage ?? "Não foi possível carregar o painel."}
            action={
              <Button variant="secondary" onClick={reload}>
                Tentar novamente
              </Button>
            }
          >
            Verifique sua conexão e tente novamente.
          </Alert>
        )}

        {status === "success" && summary && (
          <DashboardContent summary={summary} onAddExpense={handleOpenAddExpense} />
        )}
      </section>

      <TransactionModal
        open={isTransactionModalOpen}
        categoriesApi={categoriesApi}
        transactionsApi={transactionsApi}
        onClose={() => {
          setIsTransactionModalOpen(false);
        }}
        onSuccess={handleTransactionSaved}
      />
    </AppLayout>
  );
}
