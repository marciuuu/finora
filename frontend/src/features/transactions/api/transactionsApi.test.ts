import { describe, expect, it, vi } from "vitest";
import { createHttpClient } from "../../../shared/api/httpClient";
import { tokenStore } from "../../../shared/api/tokenStore";
import { createTransactionsApi } from "./transactionsApi";

const CATEGORY_ID = "550e8400-e29b-41d4-a716-446655440001";
const IDEMPOTENCY_KEY = "550e8400-e29b-41d4-a716-446655440123";

describe("transactionsApi", () => {
  it("sends POST /api/v1/transactions with Idempotency-Key header and validates response", async () => {
    tokenStore.setAccessToken("access-jwt");
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(
        new Response(
          JSON.stringify({
            id: "550e8400-e29b-41d4-a716-446655440099",
            type: "EXPENSE",
            amount: "45.90",
            currency: "BRL",
            category: {
              id: CATEGORY_ID,
              name: "Alimentação",
              iconKey: "utensils",
            },
            occurredAt: "2026-04-12",
            description: "Almoço",
            createdAt: "2026-04-12T15:30:00Z",
            updatedAt: "2026-04-12T15:30:00Z",
          }),
          { status: 201, headers: { "Content-Type": "application/json" } },
        ),
      ),
    );

    const api = createTransactionsApi(createHttpClient({ fetchImpl: fetchMock }));
    const created = await api.createTransaction(
      {
        type: "EXPENSE",
        amount: "45.90",
        categoryId: CATEGORY_ID,
        occurredAt: "2026-04-12",
        description: "Almoço",
      },
      IDEMPOTENCY_KEY,
    );

    expect(created.id).toBe("550e8400-e29b-41d4-a716-446655440099");
    expect(created.amount).toBe("45.90");

    const callArgs = fetchMock.mock.calls[0];
    expect(callArgs?.[0]).toBe("/api/v1/transactions");
    const init = callArgs?.[1];
    expect(init?.method).toBe("POST");
    const headers = init?.headers as Headers;
    expect(headers.get("Idempotency-Key")).toBe(IDEMPOTENCY_KEY);
    expect(headers.get("Authorization")).toBe("Bearer access-jwt");
    expect(headers.get("X-Requested-With")).toBe("finora-web");
    expect(init?.credentials).toBe("include");
    tokenStore.clear();
  });

  it("forwards AbortSignal and rejects malformed server responses via Zod contract", async () => {
    const controller = new AbortController();
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(
        new Response(JSON.stringify({ id: "not-a-uuid", amount: 45.9 }), {
          status: 201,
          headers: { "Content-Type": "application/json" },
        }),
      ),
    );

    const api = createTransactionsApi(createHttpClient({ fetchImpl: fetchMock }));
    await expect(
      api.createTransaction(
        {
          type: "EXPENSE",
          amount: "45.90",
          categoryId: CATEGORY_ID,
          occurredAt: "2026-04-12",
        },
        IDEMPOTENCY_KEY,
        controller.signal,
      ),
    ).rejects.toThrow("Os dados retornados pelo servidor estão em um formato inválido.");

    expect(fetchMock.mock.calls[0]?.[1]?.signal).toBe(controller.signal);
  });

  it("lists transactions with only provided query params and validates page contract", async () => {
    tokenStore.setAccessToken("access-jwt");
    const controller = new AbortController();
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(
        new Response(
          JSON.stringify({
            items: [
              {
                id: "550e8400-e29b-41d4-a716-446655440099",
                type: "EXPENSE",
                amount: "45.90",
                currency: "BRL",
                category: {
                  id: CATEGORY_ID,
                  name: "Alimentação",
                  iconKey: "utensils",
                },
                occurredAt: "2026-04-12",
                description: "Almoço",
                createdAt: "2026-04-12T15:30:00Z",
                updatedAt: "2026-04-12T15:30:00Z",
              },
            ],
            page: 1,
            size: 20,
            totalElements: 21,
            totalPages: 2,
          }),
          { status: 200, headers: { "Content-Type": "application/json" } },
        ),
      ),
    );

    const api = createTransactionsApi(createHttpClient({ fetchImpl: fetchMock }));
    const result = await api.listTransactions(
      {
        from: "2026-04-01",
        to: "2026-04-30",
        categoryId: CATEGORY_ID,
        type: "EXPENSE",
        page: 1,
        size: 20,
      },
      controller.signal,
    );

    expect(result.totalElements).toBe(21);
    expect(result.items).toHaveLength(1);
    expect(fetchMock.mock.calls[0]?.[0]).toBe(
      `/api/v1/transactions?from=2026-04-01&to=2026-04-30&categoryId=${CATEGORY_ID}&type=EXPENSE&page=1&size=20`,
    );
    expect(fetchMock.mock.calls[0]?.[1]?.method).toBe("GET");
    expect(fetchMock.mock.calls[0]?.[1]?.signal).toBe(controller.signal);
    tokenStore.clear();
  });

  it("sends PATCH /api/v1/transactions/{id} with explicit null description when cleared", async () => {
    const txId = "550e8400-e29b-41d4-a716-446655440099";
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(
        new Response(
          JSON.stringify({
            id: txId,
            type: "EXPENSE",
            amount: "60.00",
            currency: "BRL",
            category: {
              id: CATEGORY_ID,
              name: "Alimentação",
              iconKey: "utensils",
            },
            occurredAt: "2026-04-12",
            description: null,
            createdAt: "2026-04-12T15:30:00Z",
            updatedAt: "2026-04-12T16:00:00Z",
          }),
          { status: 200, headers: { "Content-Type": "application/json" } },
        ),
      ),
    );

    const api = createTransactionsApi(createHttpClient({ fetchImpl: fetchMock }));
    const updated = await api.updateTransaction(txId, {
      type: "EXPENSE",
      amount: "60.00",
      categoryId: CATEGORY_ID,
      occurredAt: "2026-04-12",
      description: null,
    });

    expect(updated.amount).toBe("60.00");
    expect(fetchMock.mock.calls[0]?.[0]).toBe(`/api/v1/transactions/${txId}`);
    expect(fetchMock.mock.calls[0]?.[1]?.method).toBe("PATCH");
    expect(fetchMock.mock.calls[0]?.[1]?.body).toBe(
      JSON.stringify({
        type: "EXPENSE",
        amount: "60.00",
        categoryId: CATEGORY_ID,
        occurredAt: "2026-04-12",
        description: null,
      }),
    );
  });

  it("sends DELETE /api/v1/transactions/{id} and resolves on 204 No Content", async () => {
    tokenStore.setAccessToken("access-jwt");
    const controller = new AbortController();
    const txId = "550e8400-e29b-41d4-a716-446655440099";
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(new Response(null, { status: 204 })),
    );

    const api = createTransactionsApi(createHttpClient({ fetchImpl: fetchMock }));
    await expect(api.deleteTransaction(txId, controller.signal)).resolves.toBeUndefined();
    expect(fetchMock.mock.calls[0]?.[0]).toBe(`/api/v1/transactions/${txId}`);
    const init = fetchMock.mock.calls[0]?.[1];
    expect(init?.method).toBe("DELETE");
    expect(init?.signal).toBe(controller.signal);
    expect(init?.credentials).toBe("include");
    const headers = init?.headers as Headers;
    expect(headers.get("Authorization")).toBe("Bearer access-jwt");
    expect(headers.get("X-Requested-With")).toBe("finora-web");
    tokenStore.clear();
  });

  it("calls /api/v1/transactions without query string when params are omitted and validates auth headers", async () => {
    tokenStore.setAccessToken("access-jwt");
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(
        new Response(
          JSON.stringify({
            items: [],
            page: 0,
            size: 20,
            totalElements: 0,
            totalPages: 0,
          }),
          { status: 200, headers: { "Content-Type": "application/json" } },
        ),
      ),
    );

    const api = createTransactionsApi(createHttpClient({ fetchImpl: fetchMock }));
    const emptyPage = await api.listTransactions();
    expect(emptyPage.items).toEqual([]);
    expect(fetchMock.mock.calls[0]?.[0]).toBe("/api/v1/transactions");
    const init = fetchMock.mock.calls[0]?.[1];
    expect(init?.credentials).toBe("include");
    const headers = init?.headers as Headers;
    expect(headers.get("Authorization")).toBe("Bearer access-jwt");
    expect(headers.get("X-Requested-With")).toBe("finora-web");

    await api.listTransactions({});
    expect(fetchMock.mock.calls[1]?.[0]).toBe("/api/v1/transactions");
    tokenStore.clear();
  });

  it("rejects malformed paginated responses and malformed PATCH responses via Zod contract", async () => {
    const controller = new AbortController();
    const txId = "550e8400-e29b-41d4-a716-446655440099";
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            items: [],
            page: -1,
            size: 0,
            totalElements: 0,
            totalPages: 0,
          }),
          { status: 200, headers: { "Content-Type": "application/json" } },
        ),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ id: txId, amount: 60.0 }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        }),
      );

    const api = createTransactionsApi(createHttpClient({ fetchImpl: fetchMock }));
    await expect(api.listTransactions({ page: 0, size: 20 })).rejects.toThrow(
      "Os dados retornados pelo servidor estão em um formato inválido.",
    );

    await expect(
      api.updateTransaction(
        txId,
        {
          type: "EXPENSE",
          amount: "60.00",
          categoryId: CATEGORY_ID,
          occurredAt: "2026-04-12",
          description: null,
        },
        controller.signal,
      ),
    ).rejects.toThrow("Os dados retornados pelo servidor estão em um formato inválido.");

    expect(fetchMock.mock.calls[1]?.[1]?.signal).toBe(controller.signal);
  });
});
