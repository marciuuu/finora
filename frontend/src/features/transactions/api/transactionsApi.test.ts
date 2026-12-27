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
});
