import { act, renderHook, waitFor } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { NetworkError } from "../../../shared/api/problemDetail";
import type { CategoriesApi } from "../api/categoriesApi";
import type { CategoryItem, TransactionType } from "../model/transactionSchemas";
import { useCategories } from "./useCategories";

const EXPENSE_CATEGORIES: CategoryItem[] = [
  {
    id: "550e8400-e29b-41d4-a716-446655440001",
    name: "Alimentação",
    slug: "alimentacao",
    type: "EXPENSE",
    iconKey: "utensils",
    isSystem: true,
  },
];

const INCOME_CATEGORIES: CategoryItem[] = [
  {
    id: "550e8400-e29b-41d4-a716-446655440007",
    name: "Salário/Renda",
    slug: "salario-renda",
    type: "INCOME",
    iconKey: "wallet",
    isSystem: true,
  },
];

describe("useCategories", () => {
  it("stays idle and does not call API when disabled", () => {
    const listCategories = vi.fn<CategoriesApi["listCategories"]>();
    const api: CategoriesApi = { listCategories };

    const { result } = renderHook(() =>
      useCategories({ type: "EXPENSE", enabled: false, api }),
    );

    expect(result.current.status).toBe("idle");
    expect(result.current.items).toEqual([]);
    expect(listCategories).not.toHaveBeenCalled();
  });

  it("loads categories when enabled and recovers from error on reload", async () => {
    let shouldFail = true;
    const listCategories = vi.fn<CategoriesApi["listCategories"]>(() => {
      if (shouldFail) {
        return Promise.reject(new NetworkError());
      }
      return Promise.resolve(EXPENSE_CATEGORIES);
    });
    const api: CategoriesApi = { listCategories };

    const { result } = renderHook(() =>
      useCategories({ type: "EXPENSE", enabled: true, api }),
    );

    await waitFor(() => {
      expect(result.current.status).toBe("error");
    });
    expect(result.current.items).toEqual([]);

    shouldFail = false;
    act(() => {
      result.current.reload();
    });

    await waitFor(() => {
      expect(result.current.status).toBe("success");
    });
    expect(result.current.items).toEqual(EXPENSE_CATEGORIES);
    expect(listCategories).toHaveBeenCalledTimes(2);
  });

  it("resets to loading immediately on type switch, aborts previous request, and ignores out-of-order responses", async () => {
    let resolveExpense: ((items: CategoryItem[]) => void) | undefined;
    let resolveIncome: ((items: CategoryItem[]) => void) | undefined;
    const signals: Array<AbortSignal | undefined> = [];

    const listCategories = vi.fn<CategoriesApi["listCategories"]>((type, signal) => {
      signals.push(signal);
      if (type === "EXPENSE") {
        return new Promise<CategoryItem[]>((resolve) => {
          resolveExpense = resolve;
        });
      }
      return new Promise<CategoryItem[]>((resolve) => {
        resolveIncome = resolve;
      });
    });

    const api: CategoriesApi = { listCategories };

    const { result, rerender } = renderHook(
      ({ type }: { type: TransactionType }) =>
        useCategories({ type, enabled: true, api }),
      { initialProps: { type: "EXPENSE" as TransactionType } },
    );

    expect(result.current.status).toBe("loading");

    rerender({ type: "INCOME" });
    expect(result.current.status).toBe("loading");
    expect(result.current.items).toEqual([]);
    expect(signals[0]?.aborted).toBe(true);

    // Late response from previous EXPENSE request is ignored
    await act(async () => {
      resolveExpense?.(EXPENSE_CATEGORIES);
      await Promise.resolve();
    });
    expect(result.current.status).toBe("loading");
    expect(result.current.items).toEqual([]);

    // Active INCOME response resolves cleanly
    await act(async () => {
      resolveIncome?.(INCOME_CATEGORIES);
      await Promise.resolve();
    });
    expect(result.current.status).toBe("success");
    expect(result.current.items).toEqual(INCOME_CATEGORIES);
  });

  it("aborts in-flight request on unmount without transitioning to error", async () => {
    let capturedSignal: AbortSignal | undefined;
    let rejectRequest: ((reason?: unknown) => void) | undefined;

    const listCategories = vi.fn<CategoriesApi["listCategories"]>((_type, signal) => {
      capturedSignal = signal;
      return new Promise<CategoryItem[]>((_resolve, reject) => {
        rejectRequest = reject;
      });
    });

    const api: CategoriesApi = { listCategories };

    const { unmount } = renderHook(() =>
      useCategories({ type: "EXPENSE", enabled: true, api }),
    );

    unmount();
    expect(capturedSignal?.aborted).toBe(true);

    await act(async () => {
      rejectRequest?.(new DOMException("Aborted", "AbortError"));
      await Promise.resolve();
    });
  });
});
