import { act, renderHook } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ApiError, NetworkError } from "../../../shared/api/problemDetail";
import type { DeleteTransactionApi } from "../api/transactionsApi";
import {
  DELETE_FAILURE_MESSAGE,
  useDeleteTransaction,
} from "./useDeleteTransaction";

const TX_ID = "550e8400-e29b-41d4-a716-446655440099";

describe("useDeleteTransaction", () => {
  it("deletes transaction and blocks concurrent duplicate calls", async () => {
    let resolveDelete: (() => void) | undefined;
    const deleteTransaction = vi.fn<DeleteTransactionApi["deleteTransaction"]>(
      () =>
        new Promise<void>((resolve) => {
          resolveDelete = resolve;
        }),
    );

    const { result } = renderHook(() =>
      useDeleteTransaction({ api: { deleteTransaction } }),
    );

    let firstPromise: Promise<boolean> | undefined;
    let secondResult = true;

    await act(async () => {
      firstPromise = result.current.remove(TX_ID);
      secondResult = await result.current.remove(TX_ID);
    });

    expect(secondResult).toBe(false);
    expect(deleteTransaction).toHaveBeenCalledTimes(1);
    expect(result.current.isDeleting).toBe(true);

    let firstResult = false;
    await act(async () => {
      resolveDelete?.();
      firstResult = (await firstPromise) ?? false;
    });

    expect(firstResult).toBe(true);
    expect(result.current.isDeleting).toBe(false);
    expect(result.current.deleteError).toBeNull();
  });

  it("maps 404, 429, and network errors cleanly", async () => {
    const errors: Error[] = [
      new ApiError({ status: 404, title: "Not found", detail: "Not found" }),
      new ApiError({
        status: 429,
        title: "Rate limit",
        detail: "Rate limit",
        retryAfterSeconds: 20,
      }),
      new NetworkError(),
    ];

    let attempt = 0;
    const deleteTransaction = vi.fn<DeleteTransactionApi["deleteTransaction"]>(() =>
      Promise.reject(errors[attempt++] ?? new NetworkError()),
    );

    const { result } = renderHook(() =>
      useDeleteTransaction({ api: { deleteTransaction } }),
    );

    await act(async () => {
      expect(await result.current.remove(TX_ID)).toBe(false);
    });
    expect(result.current.deleteError).toBe(
      "Lançamento não encontrado ou já excluído.",
    );

    await act(async () => {
      expect(await result.current.remove(TX_ID)).toBe(false);
    });
    expect(result.current.deleteError).toContain("20s");

    await act(async () => {
      expect(await result.current.remove(TX_ID)).toBe(false);
    });
    expect(result.current.deleteError).toBe(DELETE_FAILURE_MESSAGE);
  });

  it("handles 429 without retryAfterSeconds, 500 fallback, and resetError", async () => {
    const errors: Error[] = [
      new ApiError({ status: 429, title: "Rate limit", detail: "Rate limit" }),
      new ApiError({ status: 500, title: "Server error", detail: "Server error" }),
    ];

    let attempt = 0;
    const deleteTransaction = vi.fn<DeleteTransactionApi["deleteTransaction"]>(() =>
      Promise.reject(errors[attempt++] ?? new NetworkError()),
    );

    const { result } = renderHook(() =>
      useDeleteTransaction({ api: { deleteTransaction } }),
    );

    await act(async () => {
      expect(await result.current.remove(TX_ID)).toBe(false);
    });
    expect(result.current.deleteError).toContain(
      "Aguarde um instante e tente novamente.",
    );

    await act(async () => {
      expect(await result.current.remove(TX_ID)).toBe(false);
    });
    expect(result.current.deleteError).toBe(DELETE_FAILURE_MESSAGE);

    act(() => {
      result.current.resetError();
    });
    expect(result.current.deleteError).toBeNull();
  });
});
