import { act, renderHook } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ApiError, NetworkError } from "../../../shared/api/problemDetail";
import type { UpdateTransactionApi } from "../api/transactionsApi";
import type {
  TransactionResponse,
  UpdateTransactionRequest,
} from "../model/transactionSchemas";
import { SAVE_FAILURE_MESSAGE } from "./useCreateTransaction";
import { useUpdateTransaction } from "./useUpdateTransaction";

const TX_ID = "550e8400-e29b-41d4-a716-446655440099";

const PAYLOAD: UpdateTransactionRequest = {
  type: "EXPENSE",
  amount: "89.90",
  categoryId: "550e8400-e29b-41d4-a716-446655440001",
  occurredAt: "2026-04-12",
  description: "Jantar",
};

const UPDATED_RESPONSE: TransactionResponse = {
  id: TX_ID,
  type: "EXPENSE",
  amount: "89.90",
  currency: "BRL",
  category: {
    id: PAYLOAD.categoryId,
    name: "Alimentação",
    iconKey: "utensils",
  },
  occurredAt: "2026-04-12",
  description: "Jantar",
  createdAt: "2026-04-12T15:30:00Z",
  updatedAt: "2026-04-12T18:00:00Z",
};

describe("useUpdateTransaction", () => {
  it("updates transaction and prevents concurrent duplicate submissions", async () => {
    let resolveUpdate: ((value: TransactionResponse) => void) | undefined;
    const updateTransaction = vi.fn<UpdateTransactionApi["updateTransaction"]>(
      () =>
        new Promise<TransactionResponse>((resolve) => {
          resolveUpdate = resolve;
        }),
    );

    const { result } = renderHook(() =>
      useUpdateTransaction({ api: { updateTransaction } }),
    );

    let firstPromise: Promise<TransactionResponse | null> | undefined;
    let secondResult: TransactionResponse | null = UPDATED_RESPONSE;

    await act(async () => {
      firstPromise = result.current.update(TX_ID, PAYLOAD);
      secondResult = await result.current.update(TX_ID, PAYLOAD);
    });

    expect(secondResult).toBeNull();
    expect(updateTransaction).toHaveBeenCalledTimes(1);
    expect(result.current.isSubmitting).toBe(true);

    let firstResult: TransactionResponse | null = null;
    await act(async () => {
      resolveUpdate?.(UPDATED_RESPONSE);
      firstResult = (await firstPromise) ?? null;
    });

    expect(firstResult).toEqual(UPDATED_RESPONSE);
    expect(result.current.isSubmitting).toBe(false);
    expect(result.current.submitError).toBeNull();
  });

  it("maps 400/422 field errors, 404, 429, and network errors cleanly", async () => {
    const errors: Error[] = [
      new ApiError({
        status: 422,
        title: "Categoria incompatível",
        detail: "Verifique a categoria selecionada.",
        fieldErrors: { categoryId: "Selecione uma categoria." },
      }),
      new ApiError({ status: 404, title: "Não encontrado", detail: "Não encontrado" }),
      new ApiError({
        status: 429,
        title: "Limite excedido",
        detail: "Limite excedido",
        retryAfterSeconds: 15,
      }),
      new NetworkError(),
    ];

    let attempt = 0;
    const updateTransaction = vi.fn<UpdateTransactionApi["updateTransaction"]>(() =>
      Promise.reject(errors[attempt++] ?? new NetworkError()),
    );

    const { result } = renderHook(() =>
      useUpdateTransaction({ api: { updateTransaction } }),
    );

    await act(async () => {
      await result.current.update(TX_ID, PAYLOAD);
    });
    expect(result.current.submitError?.kind).toBe("validation");
    expect(result.current.submitError?.fieldErrors.categoryId).toBe(
      "Selecione uma categoria.",
    );

    await act(async () => {
      await result.current.update(TX_ID, PAYLOAD);
    });
    expect(result.current.submitError?.message).toBe(
      "Lançamento não encontrado ou já excluído.",
    );

    await act(async () => {
      await result.current.update(TX_ID, PAYLOAD);
    });
    expect(result.current.submitError?.kind).toBe("rate_limit");
    expect(result.current.submitError?.message).toContain("15s");

    await act(async () => {
      await result.current.update(TX_ID, PAYLOAD);
    });
    expect(result.current.submitError?.kind).toBe("network");
    expect(result.current.submitError?.isRetryable).toBe(true);
    expect(result.current.submitError?.message).toBe(SAVE_FAILURE_MESSAGE);
  });

  it("handles 400 fallback, 429 without retryAfterSeconds, 500 retryable, and resetError", async () => {
    const errors: Error[] = [
      new ApiError({ status: 400, title: "Bad Request", detail: "" }),
      new ApiError({ status: 429, title: "Rate limit", detail: "Rate limit" }),
      new ApiError({ status: 500, title: "Internal Error", detail: "Internal Error" }),
    ];

    let attempt = 0;
    const updateTransaction = vi.fn<UpdateTransactionApi["updateTransaction"]>(() =>
      Promise.reject(errors[attempt++] ?? new NetworkError()),
    );

    const { result } = renderHook(() =>
      useUpdateTransaction({ api: { updateTransaction } }),
    );

    await act(async () => {
      await result.current.update(TX_ID, PAYLOAD);
    });
    expect(result.current.submitError?.kind).toBe("validation");
    expect(result.current.submitError?.isRetryable).toBe(false);
    expect(result.current.submitError?.message).toBe(
      "Verifique os campos destacados.",
    );

    await act(async () => {
      await result.current.update(TX_ID, PAYLOAD);
    });
    expect(result.current.submitError?.kind).toBe("rate_limit");
    expect(result.current.submitError?.isRetryable).toBe(true);
    expect(result.current.submitError?.message).toContain(
      "Aguarde um instante e tente novamente.",
    );

    await act(async () => {
      await result.current.update(TX_ID, PAYLOAD);
    });
    expect(result.current.submitError?.kind).toBe("network");
    expect(result.current.submitError?.isRetryable).toBe(true);
    expect(result.current.submitError?.message).toBe(SAVE_FAILURE_MESSAGE);

    act(() => {
      result.current.resetError();
    });
    expect(result.current.submitError).toBeNull();
  });
});
