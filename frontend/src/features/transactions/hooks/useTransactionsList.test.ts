import { act, renderHook, waitFor } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ApiError, NetworkError } from "../../../shared/api/problemDetail";
import type { ListTransactionsApi } from "../api/transactionsApi";
import type {
  TransactionPageResponse,
  TransactionType,
} from "../model/transactionSchemas";
import { useTransactionsList } from "./useTransactionsList";

const EXPENSE_PAGE: TransactionPageResponse = {
  items: [
    {
      id: "550e8400-e29b-41d4-a716-446655440010",
      type: "EXPENSE",
      amount: "45.90",
      currency: "BRL",
      category: {
        id: "550e8400-e29b-41d4-a716-446655440001",
        name: "Alimentação",
        iconKey: "utensils",
      },
      occurredAt: "2026-04-12",
      description: "Almoço",
      createdAt: "2026-04-12T15:30:00Z",
      updatedAt: "2026-04-12T15:30:00Z",
    },
  ],
  page: 0,
  size: 20,
  totalElements: 1,
  totalPages: 1,
};

const INCOME_PAGE: TransactionPageResponse = {
  items: [
    {
      id: "550e8400-e29b-41d4-a716-446655440011",
      type: "INCOME",
      amount: "3200.00",
      currency: "BRL",
      category: {
        id: "550e8400-e29b-41d4-a716-446655440007",
        name: "Salário/Renda",
        iconKey: "wallet",
      },
      occurredAt: "2026-04-12",
      description: "Salário",
      createdAt: "2026-04-12T09:00:00Z",
      updatedAt: "2026-04-12T09:00:00Z",
    },
  ],
  page: 0,
  size: 20,
  totalElements: 1,
  totalPages: 1,
};

describe("useTransactionsList", () => {
  it("stays idle and skips API calls when disabled", () => {
    const listTransactions = vi.fn<ListTransactionsApi["listTransactions"]>();
    const { result } = renderHook(() =>
      useTransactionsList({ enabled: false, api: { listTransactions } }),
    );

    expect(result.current.status).toBe("idle");
    expect(result.current.data).toBeNull();
    expect(listTransactions).not.toHaveBeenCalled();
  });

  it("loads transactions and recovers from error on reload", async () => {
    let shouldFail = true;
    const listTransactions = vi.fn<ListTransactionsApi["listTransactions"]>(() => {
      if (shouldFail) {
        return Promise.reject(new NetworkError());
      }
      return Promise.resolve(EXPENSE_PAGE);
    });

    const { result } = renderHook(() =>
      useTransactionsList({ api: { listTransactions } }),
    );

    await waitFor(() => {
      expect(result.current.status).toBe("error");
    });
    expect(result.current.errorMessage).toBe(
      "Não foi possível carregar as movimentações.",
    );

    shouldFail = false;
    act(() => {
      result.current.reload();
    });

    await waitFor(() => {
      expect(result.current.status).toBe("success");
    });
    expect(result.current.data).toEqual(EXPENSE_PAGE);
    expect(listTransactions).toHaveBeenCalledTimes(2);
  });

  it("surfaces API 400 validation detail when filters are rejected by server", async () => {
    const listTransactions = vi.fn<ListTransactionsApi["listTransactions"]>(() =>
      Promise.reject(
        new ApiError({
          status: 400,
          title: "Dados inválidos",
          detail: "A data inicial não pode ser posterior à data final.",
        }),
      ),
    );

    const { result } = renderHook(() =>
      useTransactionsList({ api: { listTransactions } }),
    );

    await waitFor(() => {
      expect(result.current.status).toBe("error");
    });
    expect(result.current.errorMessage).toBe(
      "A data inicial não pode ser posterior à data final.",
    );
  });

  it("prevents stale state and race conditions on rapid filter switch via AbortController", async () => {
    let resolveExpense: ((value: TransactionPageResponse) => void) | undefined;
    let resolveIncome: ((value: TransactionPageResponse) => void) | undefined;
    const signals: Array<AbortSignal | undefined> = [];

    const listTransactions = vi.fn<ListTransactionsApi["listTransactions"]>(
      (params, signal) => {
        signals.push(signal);
        if (params?.type === "EXPENSE") {
          return new Promise<TransactionPageResponse>((resolve) => {
            resolveExpense = resolve;
          });
        }
        return new Promise<TransactionPageResponse>((resolve) => {
          resolveIncome = resolve;
        });
      },
    );

    const { result, rerender } = renderHook(
      ({ type }: { type?: TransactionType }) =>
        useTransactionsList({ type, api: { listTransactions } }),
      { initialProps: { type: "EXPENSE" as TransactionType | undefined } },
    );

    expect(result.current.status).toBe("loading");

    rerender({ type: "INCOME" });
    expect(result.current.status).toBe("loading");
    expect(result.current.data).toBeNull();
    expect(signals[0]?.aborted).toBe(true);

    // Late response from aborted EXPENSE request must be ignored
    await act(async () => {
      resolveExpense?.(EXPENSE_PAGE);
      await Promise.resolve();
    });
    expect(result.current.status).toBe("loading");
    expect(result.current.data).toBeNull();

    // Active INCOME response resolves cleanly
    await act(async () => {
      resolveIncome?.(INCOME_PAGE);
      await Promise.resolve();
    });
    expect(result.current.status).toBe("success");
    expect(result.current.data).toEqual(INCOME_PAGE);
  });

  it("aborts in-flight request on unmount without transitioning to error", async () => {
    let capturedSignal: AbortSignal | undefined;
    let rejectRequest: ((reason?: unknown) => void) | undefined;

    const listTransactions = vi.fn<ListTransactionsApi["listTransactions"]>(
      (_params, signal) => {
        capturedSignal = signal;
        return new Promise<TransactionPageResponse>((_resolve, reject) => {
          rejectRequest = reject;
        });
      },
    );

    const { unmount } = renderHook(() =>
      useTransactionsList({ api: { listTransactions } }),
    );

    unmount();
    expect(capturedSignal?.aborted).toBe(true);

    await act(async () => {
      rejectRequest?.(new DOMException("Aborted", "AbortError"));
      await Promise.resolve();
    });
  });

  it("ignores late out-of-order network errors from superseded requests", async () => {
    let rejectFirst: ((reason?: unknown) => void) | undefined;
    let resolveSecond: ((value: TransactionPageResponse) => void) | undefined;

    const listTransactions = vi.fn<ListTransactionsApi["listTransactions"]>(
      (params) => {
        if (params?.page === 0) {
          return new Promise<TransactionPageResponse>((_resolve, reject) => {
            rejectFirst = reject;
          });
        }
        return new Promise<TransactionPageResponse>((resolve) => {
          resolveSecond = resolve;
        });
      },
    );

    const { result, rerender } = renderHook(
      ({ page }: { page: number }) =>
        useTransactionsList({ page, api: { listTransactions } }),
      { initialProps: { page: 0 } },
    );

    rerender({ page: 1 });
    expect(result.current.status).toBe("loading");

    // Superseded request rejects with non-AbortError (e.g. NetworkError)
    await act(async () => {
      rejectFirst?.(new NetworkError());
      await Promise.resolve();
    });
    expect(result.current.status).toBe("loading");
    expect(result.current.errorMessage).toBeNull();

    await act(async () => {
      resolveSecond?.(INCOME_PAGE);
      await Promise.resolve();
    });
    expect(result.current.status).toBe("success");
    expect(result.current.data).toEqual(INCOME_PAGE);
  });

  it("aborts in-flight request when disabled and resumes cleanly when re-enabled", async () => {
    const signals: Array<AbortSignal | undefined> = [];
    const listTransactions = vi.fn<ListTransactionsApi["listTransactions"]>(
      (_params, signal) => {
        signals.push(signal);
        if (signals.length === 1) {
          return new Promise<TransactionPageResponse>(() => undefined);
        }
        return Promise.resolve(EXPENSE_PAGE);
      },
    );

    const { result, rerender } = renderHook(
      ({ enabled }: { enabled: boolean }) =>
        useTransactionsList({ enabled, api: { listTransactions } }),
      { initialProps: { enabled: true } },
    );

    expect(result.current.status).toBe("loading");

    rerender({ enabled: false });
    expect(result.current.status).toBe("idle");
    expect(result.current.data).toBeNull();
    expect(signals[0]?.aborted).toBe(true);

    rerender({ enabled: true });
    await waitFor(() => {
      expect(result.current.status).toBe("success");
    });
    expect(result.current.data).toEqual(EXPENSE_PAGE);
  });

  it("maps 422 detail and falls back to generic message on 500 without leaking internal details", async () => {
    const errors: Error[] = [
      new ApiError({
        status: 422,
        title: "Filtro inválido",
        detail: "Categoria inválida para o filtro.",
      }),
      new ApiError({
        status: 500,
        title: "Erro interno",
        detail: "SQLState 42P01 internal detail",
      }),
    ];
    let index = 0;
    const listTransactions = vi.fn<ListTransactionsApi["listTransactions"]>(() =>
      Promise.reject(errors[index++] ?? new NetworkError()),
    );

    const { result } = renderHook(() =>
      useTransactionsList({ api: { listTransactions } }),
    );

    await waitFor(() => {
      expect(result.current.status).toBe("error");
    });
    expect(result.current.errorMessage).toBe("Categoria inválida para o filtro.");

    act(() => {
      result.current.reload();
    });

    await waitFor(() => {
      expect(result.current.errorMessage).toBe(
        "Não foi possível carregar as movimentações.",
      );
    });
  });
});
