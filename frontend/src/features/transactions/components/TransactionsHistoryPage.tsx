import { useMemo, useState } from "react";
import { ChevronLeft, ChevronRight, Plus } from "lucide-react";
import { AppLayout } from "../../../app/AppLayout";
import { Alert, Button } from "../../../shared/components";
import { useAuth } from "../../auth/hooks/useAuth";
import type { CategoriesApi } from "../api/categoriesApi";
import {
  transactionsApi as defaultTransactionsApi,
  type TransactionsApi,
} from "../api/transactionsApi";
import { useCategories } from "../hooks/useCategories";
import { useDeleteTransaction } from "../hooks/useDeleteTransaction";
import { useTransactionsList } from "../hooks/useTransactionsList";
import {
  createInitialTransactionFilters,
  DEFAULT_TRANSACTIONS_PAGE_SIZE,
  filterTransactionsBySearch,
  groupTransactionsByDate,
  hasActiveFilters,
  isDateRangeInvalid,
  type TransactionFiltersState,
} from "../model/transactionHistoryModel";
import {
  getTodaySaoPauloDate,
  type TransactionResponse,
} from "../model/transactionSchemas";
import { DeleteConfirmDialog } from "./DeleteConfirmDialog";
import { TransactionDateGroupCard } from "./TransactionDateGroupCard";
import { TransactionFilters } from "./TransactionFilters";
import { TransactionModal } from "./TransactionModal";

export interface TransactionsHistoryPageProps {
  transactionsApi?: Partial<TransactionsApi>;
  categoriesApi?: CategoriesApi;
  todayDate?: string;
  pageSize?: number;
}

function TransactionsListSkeleton() {
  return (
    <div
      aria-busy="true"
      aria-label="Carregando movimentações"
      className="space-y-5"
    >
      <span className="sr-only">Carregando movimentações...</span>
      <div className="space-y-2">
        <div className="h-4 w-24 animate-pulse rounded-full bg-border-subtle" />
        <div className="h-24 animate-pulse rounded-xl bg-border-subtle" />
      </div>
      <div className="space-y-2">
        <div className="h-4 w-28 animate-pulse rounded-full bg-border-subtle" />
        <div className="h-24 animate-pulse rounded-xl bg-border-subtle" />
      </div>
    </div>
  );
}

function PaginationBar({
  page,
  totalPages,
  onPageChange,
}: {
  page: number;
  totalPages: number;
  onPageChange: (nextPage: number) => void;
}) {
  if (totalPages <= 1) {
    return null;
  }

  return (
    <nav
      aria-label="Paginação de movimentações"
      className="flex flex-wrap items-center justify-between gap-3 pt-2"
    >
      <Button
        variant="secondary"
        disabled={page <= 0}
        onClick={() => {
          onPageChange(page - 1);
        }}
      >
        <ChevronLeft className="h-4 w-4 shrink-0" aria-hidden="true" />
        <span>Anterior</span>
      </Button>

      <p className="text-body-sm font-medium tabular-nums text-text-secondary">
        Página {page + 1} de {totalPages}
      </p>

      <Button
        variant="secondary"
        disabled={page + 1 >= totalPages}
        onClick={() => {
          onPageChange(page + 1);
        }}
      >
        <span>Próxima</span>
        <ChevronRight className="h-4 w-4 shrink-0" aria-hidden="true" />
      </Button>
    </nav>
  );
}

export function TransactionsHistoryPage({
  transactionsApi,
  categoriesApi,
  todayDate: explicitTodayDate,
  pageSize = DEFAULT_TRANSACTIONS_PAGE_SIZE,
}: TransactionsHistoryPageProps) {
  const { user, logout } = useAuth();
  const todayDate = explicitTodayDate ?? getTodaySaoPauloDate();

  const [filters, setFilters] = useState<TransactionFiltersState>(() =>
    createInitialTransactionFilters(),
  );
  const [page, setPage] = useState(0);
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingTransaction, setEditingTransaction] =
    useState<TransactionResponse | null>(null);
  const [deletingTransaction, setDeletingTransaction] =
    useState<TransactionResponse | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);

  const dateRangeInvalid = isDateRangeInvalid(filters.from, filters.to);

  const listTransactionsFn = transactionsApi?.listTransactions;
  const listApi = useMemo(
    () =>
      listTransactionsFn
        ? { listTransactions: listTransactionsFn }
        : defaultTransactionsApi,
    [listTransactionsFn],
  );
  const deleteTransactionFn = transactionsApi?.deleteTransaction;
  const deleteApi = useMemo(
    () =>
      deleteTransactionFn
        ? { deleteTransaction: deleteTransactionFn }
        : defaultTransactionsApi,
    [deleteTransactionFn],
  );

  const {
    status: categoriesStatus,
    items: categories,
    reload: reloadCategories,
  } = useCategories({
    enabled: true,
    api: categoriesApi,
  });

  const { status, data, errorMessage, reload } = useTransactionsList({
    from: filters.from || undefined,
    to: filters.to || undefined,
    categoryId: filters.categoryId || undefined,
    type: filters.type === "ALL" ? undefined : filters.type,
    page,
    size: pageSize,
    enabled: !dateRangeInvalid,
    api: listApi,
  });

  const {
    isDeleting,
    deleteError,
    remove,
    resetError: resetDeleteError,
  } = useDeleteTransaction({ api: deleteApi });

  function handleFiltersChange(next: TransactionFiltersState): void {
    const serverFilterChanged =
      next.from !== filters.from ||
      next.to !== filters.to ||
      next.categoryId !== filters.categoryId ||
      next.type !== filters.type;
    setFilters(next);
    if (serverFilterChanged) {
      setPage(0);
    }
  }

  function handleClearFilters(): void {
    setFilters(createInitialTransactionFilters());
    setPage(0);
  }

  function handleOpenCreateModal(): void {
    setStatusMessage(null);
    setEditingTransaction(null);
    setIsModalOpen(true);
  }

  function handleOpenEditModal(transaction: TransactionResponse): void {
    setStatusMessage(null);
    setEditingTransaction(transaction);
    setIsModalOpen(true);
  }

  function handleCloseModal(): void {
    setIsModalOpen(false);
    setEditingTransaction(null);
  }

  function handleModalSuccess(saved: TransactionResponse): void {
    const wasEditing = editingTransaction !== null;
    setIsModalOpen(false);
    setEditingTransaction(null);
    setStatusMessage(
      wasEditing
        ? "Lançamento atualizado"
        : saved.type === "INCOME"
          ? "Receita salva"
          : "Despesa salva",
    );
    reload();
  }

  function handleRequestDelete(transaction: TransactionResponse): void {
    setStatusMessage(null);
    resetDeleteError();
    setDeletingTransaction(transaction);
  }

  function handleCancelDelete(): void {
    if (isDeleting) {
      return;
    }
    resetDeleteError();
    setDeletingTransaction(null);
  }

  async function handleConfirmDelete(): Promise<void> {
    if (!deletingTransaction) {
      return;
    }
    const deleted = await remove(deletingTransaction.id);
    if (!deleted) {
      return;
    }

    const isLastItemOnNonFirstPage =
      data !== null && data.items.length === 1 && page > 0;
    setDeletingTransaction(null);
    setStatusMessage("Lançamento excluído");
    if (isLastItemOnNonFirstPage) {
      setPage((current) => Math.max(0, current - 1));
    } else {
      reload();
    }
  }

  const visibleItems = data
    ? filterTransactionsBySearch(data.items, filters.search)
    : [];
  const groupedTransactions = groupTransactionsByDate(visibleItems, todayDate);
  const filtersActive = hasActiveFilters(filters);

  return (
    <AppLayout
      userName={user?.name}
      onLogout={() => {
        void logout();
      }}
    >
      <section aria-labelledby="transactions-heading" className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h1
            id="transactions-heading"
            className="text-h1 font-bold tracking-tight text-text-primary"
          >
            Movimentações
          </h1>

          <Button
            variant="primary"
            className="w-full sm:w-auto"
            onClick={handleOpenCreateModal}
          >
            <Plus className="h-5 w-5 shrink-0" aria-hidden="true" />
            <span>Adicionar despesa</span>
          </Button>
        </div>

        {statusMessage && <Alert variant="success">{statusMessage}</Alert>}

        <TransactionFilters
          filters={filters}
          categories={categories}
          categoriesStatus={categoriesStatus}
          onRetryCategories={reloadCategories}
          onChangeFilters={handleFiltersChange}
          onClearFilters={handleClearFilters}
        />

        {status === "loading" && <TransactionsListSkeleton />}

        {status === "error" && (
          <Alert
            variant="error"
            title={errorMessage ?? "Não foi possível carregar as movimentações."}
            action={
              <Button variant="secondary" onClick={reload}>
                Tentar novamente
              </Button>
            }
          >
            Verifique sua conexão e tente novamente.
          </Alert>
        )}

        {status === "success" && groupedTransactions.length === 0 && (
          <div className="space-y-4 rounded-xl border border-border-subtle bg-surface p-8 text-center shadow-card">
            <p className="text-body text-text-secondary">
              {filtersActive
                ? "Nenhuma movimentação encontrada para os filtros selecionados."
                : "Você ainda não registrou movimentações."}
            </p>
            <div className="flex flex-wrap justify-center gap-2">
              {filtersActive && (
                <Button variant="secondary" onClick={handleClearFilters}>
                  Limpar filtros
                </Button>
              )}
              <Button variant="primary" onClick={handleOpenCreateModal}>
                <Plus className="h-5 w-5 shrink-0" aria-hidden="true" />
                <span>Adicionar despesa</span>
              </Button>
            </div>
          </div>
        )}

        {status === "success" && groupedTransactions.length > 0 && data && (
          <div className="space-y-6">
            {groupedTransactions.map((group) => (
              <TransactionDateGroupCard
                key={group.date}
                group={group}
                onEdit={handleOpenEditModal}
                onDelete={handleRequestDelete}
              />
            ))}

            <PaginationBar
              page={data.page}
              totalPages={data.totalPages}
              onPageChange={setPage}
            />
          </div>
        )}
      </section>

      <TransactionModal
        open={isModalOpen}
        transactionToEdit={editingTransaction}
        todayDate={todayDate}
        categoriesApi={categoriesApi}
        transactionsApi={transactionsApi}
        onClose={handleCloseModal}
        onSuccess={handleModalSuccess}
      />

      <DeleteConfirmDialog
        open={deletingTransaction !== null}
        transaction={deletingTransaction}
        isDeleting={isDeleting}
        errorMessage={deleteError}
        onCancel={handleCancelDelete}
        onConfirm={() => {
          void handleConfirmDelete();
        }}
      />
    </AppLayout>
  );
}
