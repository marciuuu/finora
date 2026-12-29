import { useMemo, useState, type ReactNode } from "react";
import {
  ArrowDown,
  ArrowUp,
  ChevronLeft,
  ChevronRight,
  Plus,
} from "lucide-react";
import { motion } from "motion/react";
import { AppLayout } from "../../../app/AppLayout";
import { Alert, Button } from "../../../shared/components";
import {
  formatCurrencyBrl,
  formatExpenseBrl,
  formatIncomeBrl,
  formatMonthLabelPtBr,
  shiftMonthYear,
} from "../../../shared/formatters/currency";
import { useAuth } from "../../auth/hooks/useAuth";
import type { CategoriesApi } from "../../transactions/api/categoriesApi";
import {
  transactionsApi as defaultTransactionsApi,
  type TransactionsApi,
} from "../../transactions/api/transactionsApi";
import { TransactionModal } from "../../transactions/components/TransactionModal";
import {
  useTransactionsList,
  type TransactionsListStatus,
} from "../../transactions/hooks/useTransactionsList";
import {
  getTodaySaoPauloDate,
  type TransactionResponse,
} from "../../transactions/model/transactionSchemas";
import type { DashboardApi } from "../api/dashboardApi";
import { useDashboardSummary } from "../hooks/useDashboardSummary";
import {
  isDashboardEmpty,
  type DashboardSummary,
} from "../model/dashboardSchemas";
import { CategorySummaryList } from "./CategorySummaryList";
import { RecentTransactionsCard } from "./RecentTransactionsCard";

const RECENT_TRANSACTIONS_LIMIT = 5;

export interface DashboardPageProps {
  api?: DashboardApi;
  categoriesApi?: CategoriesApi;
  transactionsApi?: Partial<TransactionsApi>;
  month?: string;
  todayDate?: string;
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
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <div className="h-44 animate-pulse rounded-xl bg-border-subtle" />
        <div className="h-44 animate-pulse rounded-xl bg-border-subtle" />
        <div className="h-44 animate-pulse rounded-xl bg-border-subtle" />
      </div>
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="h-80 animate-pulse rounded-xl bg-border-subtle" />
        <div className="h-80 animate-pulse rounded-xl bg-border-subtle" />
      </div>
    </div>
  );
}

function BalanceHeroCard({
  balance,
  action,
}: {
  balance: string;
  action?: ReactNode;
}) {
  return (
    <div className="flex flex-col justify-between gap-5 rounded-xl border border-border-hero bg-surface-hero p-6 text-text-on-hero shadow-hero">
      <div className="space-y-1.5">
        <p className="text-body-sm font-medium text-text-on-hero-muted">
          Saldo do mês
        </p>
        <p className="text-display font-bold tracking-tight tabular-nums text-text-on-hero">
          {formatCurrencyBrl(balance)}
        </p>
      </div>
      {action && <div className="flex flex-wrap items-center gap-3">{action}</div>}
    </div>
  );
}

function HeroAddExpenseButton({
  onAddExpense,
}: {
  onAddExpense?: () => void;
}) {
  return (
    <motion.button
      type="button"
      whileTap={{ scale: 0.98 }}
      transition={{ duration: 0.12 }}
      onClick={onAddExpense}
      className="inline-flex min-h-12 min-w-12 w-full cursor-pointer items-center justify-center gap-2 rounded-full bg-cta-on-hero px-5 py-3 text-body-sm font-semibold text-cta-on-hero-text transition-colors hover:bg-cta-on-hero-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring-on-hero sm:w-auto"
    >
      <Plus className="h-5 w-5 shrink-0" aria-hidden="true" />
      <span>Adicionar despesa</span>
    </motion.button>
  );
}

function SummaryKpiGrid({
  balance,
  totalIncome,
  totalExpense,
  onAddExpense,
}: {
  balance: string;
  totalIncome: string;
  totalExpense: string;
  onAddExpense?: () => void;
}) {
  return (
    <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
      <BalanceHeroCard
        balance={balance}
        action={<HeroAddExpenseButton onAddExpense={onAddExpense} />}
      />

      <div className="flex flex-col justify-between gap-4 rounded-xl border border-border-subtle bg-surface p-6 shadow-card">
        <div className="flex items-center gap-3">
          <span className="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-surface-subtle text-income">
            <ArrowDown className="h-5 w-5" aria-hidden="true" />
          </span>
          <span className="text-body-sm font-semibold text-text-secondary">
            Receitas
          </span>
        </div>
        <p className="text-h1 font-bold tracking-tight tabular-nums text-income">
          {formatIncomeBrl(totalIncome)}
        </p>
      </div>

      <div className="flex flex-col justify-between gap-4 rounded-xl border border-border-subtle bg-surface p-6 shadow-card">
        <div className="flex items-center gap-3">
          <span className="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-surface-danger text-expense">
            <ArrowUp className="h-5 w-5" aria-hidden="true" />
          </span>
          <span className="text-body-sm font-semibold text-text-secondary">
            Despesas
          </span>
        </div>
        <p className="text-h1 font-bold tracking-tight tabular-nums text-expense">
          {formatExpenseBrl(totalExpense)}
        </p>
      </div>
    </div>
  );
}

function MonthSelector({
  month,
  isLoading,
  onSelectMonth,
}: {
  month: string;
  isLoading: boolean;
  onSelectMonth: (nextMonth: string) => void;
}) {
  return (
    <div
      role="group"
      aria-label="Selecionar mês de referência"
      className="inline-flex items-center gap-1 rounded-full border border-border-subtle bg-surface p-1 shadow-card"
    >
      <button
        type="button"
        aria-label="Mês anterior"
        disabled={isLoading}
        onClick={() => {
          onSelectMonth(shiftMonthYear(month, -1));
        }}
        className="inline-flex min-h-12 min-w-12 cursor-pointer items-center justify-center rounded-full text-text-secondary transition-colors hover:bg-surface-subtle hover:text-primary-strong focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring disabled:cursor-not-allowed disabled:opacity-50"
      >
        <ChevronLeft className="h-5 w-5 shrink-0" aria-hidden="true" />
      </button>

      <span className="min-w-36 px-2 text-center text-body-sm font-semibold text-text-primary">
        {formatMonthLabelPtBr(month)}
      </span>

      <button
        type="button"
        aria-label="Próximo mês"
        disabled={isLoading}
        onClick={() => {
          onSelectMonth(shiftMonthYear(month, 1));
        }}
        className="inline-flex min-h-12 min-w-12 cursor-pointer items-center justify-center rounded-full text-text-secondary transition-colors hover:bg-surface-subtle hover:text-primary-strong focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring disabled:cursor-not-allowed disabled:opacity-50"
      >
        <ChevronRight className="h-5 w-5 shrink-0" aria-hidden="true" />
      </button>
    </div>
  );
}

function DashboardContent({
  summary,
  recentStatus,
  recentItems,
  recentErrorMessage,
  todayDate,
  onRetryRecent,
  onAddExpense,
}: {
  summary: DashboardSummary;
  recentStatus: TransactionsListStatus;
  recentItems: ReadonlyArray<TransactionResponse>;
  recentErrorMessage: string | null;
  todayDate: string;
  onRetryRecent: () => void;
  onAddExpense?: () => void;
}) {
  if (isDashboardEmpty(summary)) {
    return (
      <div className="space-y-6">
        <BalanceHeroCard balance={summary.balance} />
        <div className="space-y-4 rounded-xl border border-border-subtle bg-surface p-8 text-center shadow-card">
          <p className="text-body text-text-secondary">
            Você ainda não registrou movimentações neste mês.
          </p>
          <div className="flex justify-center">
            <Button
              variant="primary"
              className="w-full sm:w-auto"
              onClick={onAddExpense}
            >
              <Plus className="h-5 w-5 shrink-0" aria-hidden="true" />
              <span>Adicionar despesa</span>
            </Button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <motion.div
        initial={{ opacity: 0.92, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.24, ease: "easeOut" }}
      >
        <SummaryKpiGrid
          balance={summary.balance}
          totalIncome={summary.totalIncome}
          totalExpense={summary.totalExpense}
          onAddExpense={onAddExpense}
        />
      </motion.div>

      <motion.div
        initial={{ opacity: 0.92, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.26, delay: 0.05, ease: "easeOut" }}
        className="grid grid-cols-1 gap-6 lg:grid-cols-2 lg:items-start"
      >
        <CategorySummaryList
          items={summary.expensesByCategory}
          totalExpense={summary.totalExpense}
        />

        <RecentTransactionsCard
          status={recentStatus}
          items={recentItems}
          errorMessage={recentErrorMessage}
          todayDate={todayDate}
          onRetry={onRetryRecent}
          onAddExpense={onAddExpense}
        />
      </motion.div>
    </div>
  );
}

export function DashboardPage({
  api,
  categoriesApi,
  transactionsApi,
  month,
  todayDate: explicitTodayDate,
  onAddExpense,
}: DashboardPageProps) {
  const { user, logout } = useAuth();
  const todayDate = explicitTodayDate ?? getTodaySaoPauloDate();

  const [selectedMonth, setSelectedMonth] = useState<string | undefined>(month);
  const effectiveMonth = selectedMonth ?? month;

  const { status, summary, errorMessage, reload } = useDashboardSummary({
    api,
    month: effectiveMonth,
  });

  const listTransactionsFn = transactionsApi?.listTransactions;
  const listApi = useMemo(
    () =>
      listTransactionsFn
        ? { listTransactions: listTransactionsFn }
        : defaultTransactionsApi,
    [listTransactionsFn],
  );

  const shouldLoadRecent =
    status === "success" && summary !== null && !isDashboardEmpty(summary);

  const {
    status: recentStatus,
    data: recentData,
    errorMessage: recentErrorMessage,
    reload: reloadRecent,
  } = useTransactionsList({
    page: 0,
    size: RECENT_TRANSACTIONS_LIMIT,
    enabled: shouldLoadRecent,
    api: listApi,
  });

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
    setSuccessMessage(
      transaction.type === "INCOME" ? "Receita salva" : "Despesa salva",
    );
    reload();
    reloadRecent();
  }

  const displayedMonth = summary?.month ?? effectiveMonth;

  return (
    <AppLayout
      userName={user?.name}
      onLogout={() => {
        void logout();
      }}
    >
      <section aria-labelledby="dashboard-heading" className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <h1
            id="dashboard-heading"
            className="text-h1 font-bold tracking-tight text-text-primary"
          >
            Painel financeiro
          </h1>

          {displayedMonth && (
            <MonthSelector
              month={displayedMonth}
              isLoading={status === "loading"}
              onSelectMonth={setSelectedMonth}
            />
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
          <DashboardContent
            summary={summary}
            recentStatus={recentStatus}
            recentItems={recentData?.items ?? []}
            recentErrorMessage={recentErrorMessage}
            todayDate={todayDate}
            onRetryRecent={reloadRecent}
            onAddExpense={handleOpenAddExpense}
          />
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
