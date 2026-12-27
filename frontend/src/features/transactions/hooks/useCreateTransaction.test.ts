import { act, renderHook } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ApiError, NetworkError } from "../../../shared/api/problemDetail";
import type { TransactionsApi } from "../api/transactionsApi";
import type {
  CreateTransactionRequest,
  TransactionResponse,
} from "../model/transactionSchemas";
import {
  SAVE_FAILURE_MESSAGE,
  useCreateTransaction,
} from "./useCreateTransaction";

const PAYLOAD: CreateTransactionRequest = {
  type: "EXPENSE",
  amount: "45.90",
  categoryId: "550e8400-e29b-41d4-a716-446655440001",
  occurredAt: "2026-04-12",
  description: "Almoço",
};

const CREATED_RESPONSE: TransactionResponse = {
  id: "550e8400-e29b-41d4-a716-446655440099",
  type: "EXPENSE",
  amount: "45.90",
  currency: "BRL",
  category: {
    id: PAYLOAD.categoryId,
    name: "Alimentação",
    iconKey: "utensils",
  },
  occurredAt: "2026-04-12",
  description: "Almoço",
  createdAt: "2026-04-12T15:30:00Z",
  updatedAt: "2026-04-12T15:30:00Z",
};

describe("useCreateTransaction", () => {
  it("reuses the exact same Idempotency-Key across retries and generates a new key after success", async () => {
    let keyCounter = 0;
    const generateIdempotencyKey = vi.fn(() => `uuid-key-${++keyCounter}`);
    let shouldFail = true;

    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>(() => {
      if (shouldFail) {
        return Promise.reject(new NetworkError());
      }
      return Promise.resolve(CREATED_RESPONSE);
    });

    const { result } = renderHook(() =>
      useCreateTransaction({
        api: { createTransaction },
        generateIdempotencyKey,
      }),
    );

    // First attempt fails with NetworkError
    await act(async () => {
      const response = await result.current.submit(PAYLOAD);
      expect(response).toBeNull();
    });

    expect(result.current.submitError?.message).toBe(SAVE_FAILURE_MESSAGE);
    expect(result.current.submitError?.isRetryable).toBe(true);
    expect(createTransaction).toHaveBeenNthCalledWith(1, PAYLOAD, "uuid-key-1");

    // Retry reuses uuid-key-1
    shouldFail = false;
    await act(async () => {
      const response = await result.current.submit(PAYLOAD);
      expect(response?.id).toBe(CREATED_RESPONSE.id);
    });

    expect(createTransaction).toHaveBeenNthCalledWith(2, PAYLOAD, "uuid-key-1");
    expect(generateIdempotencyKey).toHaveBeenCalledTimes(1);

    // Next distinct submission generates uuid-key-2
    await act(async () => {
      await result.current.submit(PAYLOAD);
    });
    expect(createTransaction).toHaveBeenNthCalledWith(3, PAYLOAD, "uuid-key-2");
  });

  it("blocks concurrent double submit while a request is in flight", async () => {
    let resolveRequest: ((value: TransactionResponse) => void) | undefined;
    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>(
      () =>
        new Promise<TransactionResponse>((resolve) => {
          resolveRequest = resolve;
        }),
    );

    const { result } = renderHook(() =>
      useCreateTransaction({
        api: { createTransaction },
        generateIdempotencyKey: () => "uuid-single-flight",
      }),
    );

    let firstPromise: Promise<TransactionResponse | null> | undefined;
    let secondPromise: Promise<TransactionResponse | null> | undefined;

    act(() => {
      firstPromise = result.current.submit(PAYLOAD);
      secondPromise = result.current.submit(PAYLOAD);
    });

    expect(result.current.isSubmitting).toBe(true);
    expect(createTransaction).toHaveBeenCalledTimes(1);

    await act(async () => {
      resolveRequest?.(CREATED_RESPONSE);
      const [firstResult, secondResult] = await Promise.all([firstPromise, secondPromise]);
      expect(firstResult?.id).toBe(CREATED_RESPONSE.id);
      expect(secondResult).toBeNull();
    });

    expect(result.current.isSubmitting).toBe(false);
  });

  it("maps 400/422 ApiError field errors without marking them as network failure", async () => {
    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>(() =>
      Promise.reject(
        new ApiError({
          status: 422,
          title: "Categoria incompatível",
          detail: "A categoria selecionada não é compatível com este tipo.",
          fieldErrors: { categoryId: "Selecione uma categoria." },
        }),
      ),
    );

    const { result } = renderHook(() =>
      useCreateTransaction({
        api: { createTransaction },
        generateIdempotencyKey: () => "uuid-422",
      }),
    );

    await act(async () => {
      await result.current.submit(PAYLOAD);
    });

    expect(result.current.submitError?.kind).toBe("validation");
    expect(result.current.submitError?.fieldErrors.categoryId).toBe(
      "Selecione uma categoria.",
    );
  });

  it("generates a new Idempotency-Key when payload changes after a failure and reuses the new key on retry", async () => {
    let keyCounter = 0;
    const generateIdempotencyKey = vi.fn(() => `uuid-key-${++keyCounter}`);
    let attempt = 0;

    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>((payload) => {
      attempt += 1;
      if (attempt <= 2) {
        return Promise.reject(new NetworkError());
      }
      return Promise.resolve({ ...CREATED_RESPONSE, amount: payload.amount });
    });

    const { result } = renderHook(() =>
      useCreateTransaction({
        api: { createTransaction },
        generateIdempotencyKey,
      }),
    );

    // Attempt 1 fails with original payload -> uuid-key-1
    await act(async () => {
      await result.current.submit(PAYLOAD);
    });
    expect(createTransaction).toHaveBeenNthCalledWith(1, PAYLOAD, "uuid-key-1");

    // Attempt 2 edits payload -> generates new uuid-key-2 (also fails)
    const editedPayload: CreateTransactionRequest = {
      ...PAYLOAD,
      amount: "55.00",
    };
    await act(async () => {
      await result.current.submit(editedPayload);
    });
    expect(createTransaction).toHaveBeenNthCalledWith(2, editedPayload, "uuid-key-2");

    // Attempt 3 retries the edited payload -> reuses uuid-key-2 and succeeds
    await act(async () => {
      const created = await result.current.submit(editedPayload);
      expect(created?.amount).toBe("55.00");
    });
    expect(createTransaction).toHaveBeenNthCalledWith(3, editedPayload, "uuid-key-2");
    expect(generateIdempotencyKey).toHaveBeenCalledTimes(2);
  });

  it("maps 409 conflict, 429 rate limit (with and without Retry-After), and 500 server errors as retryable", async () => {
    const errors = [
      new ApiError({ status: 409, title: "Conflito", detail: "Em andamento" }),
      new ApiError({
        status: 429,
        title: "Muitas requisições",
        detail: "Limite",
        retryAfterSeconds: 30,
      }),
      new ApiError({ status: 429, title: "Muitas requisições", detail: "Limite" }),
      new ApiError({ status: 500, title: "Erro interno", detail: "DB down" }),
    ];

    let index = 0;
    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>(() => {
      const nextError = errors[index++];
      return Promise.reject(nextError ?? new NetworkError());
    });

    const { result } = renderHook(() =>
      useCreateTransaction({
        api: { createTransaction },
        generateIdempotencyKey: () => "uuid-err-key",
      }),
    );

    await act(async () => {
      await result.current.submit(PAYLOAD);
    });
    expect(result.current.submitError?.kind).toBe("conflict");
    expect(result.current.submitError?.isRetryable).toBe(true);

    await act(async () => {
      await result.current.submit(PAYLOAD);
    });
    expect(result.current.submitError?.kind).toBe("rate_limit");
    expect(result.current.submitError?.message).toContain("30s");
    expect(result.current.submitError?.isRetryable).toBe(true);

    await act(async () => {
      await result.current.submit(PAYLOAD);
    });
    expect(result.current.submitError?.kind).toBe("rate_limit");
    expect(result.current.submitError?.message).toContain("Aguarde um instante");

    await act(async () => {
      await result.current.submit(PAYLOAD);
    });
    expect(result.current.submitError?.kind).toBe("network");
    expect(result.current.submitError?.message).toBe(SAVE_FAILURE_MESSAGE);
    expect(result.current.submitError?.isRetryable).toBe(true);
  });

  it("clears pending Idempotency-Key on resetIntent while resetError preserves the key for retry", async () => {
    let keyCounter = 0;
    const generateIdempotencyKey = vi.fn(() => `uuid-key-${++keyCounter}`);
    const createTransaction = vi.fn<TransactionsApi["createTransaction"]>(() =>
      Promise.reject(new NetworkError()),
    );

    const { result } = renderHook(() =>
      useCreateTransaction({
        api: { createTransaction },
        generateIdempotencyKey,
      }),
    );

    await act(async () => {
      await result.current.submit(PAYLOAD);
    });
    expect(createTransaction).toHaveBeenNthCalledWith(1, PAYLOAD, "uuid-key-1");

    act(() => {
      result.current.resetError();
    });
    expect(result.current.submitError).toBeNull();

    // Retry after resetError still reuses uuid-key-1
    await act(async () => {
      await result.current.submit(PAYLOAD);
    });
    expect(createTransaction).toHaveBeenNthCalledWith(2, PAYLOAD, "uuid-key-1");

    // resetIntent discards the key so next submit gets uuid-key-2
    act(() => {
      result.current.resetIntent();
    });
    await act(async () => {
      await result.current.submit(PAYLOAD);
    });
    expect(createTransaction).toHaveBeenNthCalledWith(3, PAYLOAD, "uuid-key-2");
    expect(generateIdempotencyKey).toHaveBeenCalledTimes(2);
  });
});
