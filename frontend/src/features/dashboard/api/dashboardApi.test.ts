import { describe, expect, it, vi } from "vitest";
import { createHttpClient } from "../../../shared/api/httpClient";
import { tokenStore } from "../../../shared/api/tokenStore";
import { createDashboardApi } from "./dashboardApi";

const SUMMARY_PAYLOAD = {
  month: "2026-04",
  currency: "BRL",
  totalIncome: "3200.00",
  totalExpense: "1450.50",
  balance: "1749.50",
  expensesByCategory: [
    {
      categoryId: "550e8400-e29b-41d4-a716-446655440001",
      categoryName: "Alimentação",
      iconKey: "utensils",
      total: "620.00",
      percentage: "42.74",
    },
  ],
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

describe("dashboardApi", () => {
  it("requests GET /api/v1/dashboard/summary without month param and validates response via Zod", async () => {
    tokenStore.setAccessToken("valid-token");
    const fetchImpl = vi.fn<typeof fetch>(() => Promise.resolve(jsonResponse(SUMMARY_PAYLOAD)));
    const client = createHttpClient({ fetchImpl });
    const api = createDashboardApi(client);

    const summary = await api.getSummary();

    expect(summary).toEqual(SUMMARY_PAYLOAD);
    expect(fetchImpl).toHaveBeenCalledTimes(1);
    const [url, init] = fetchImpl.mock.calls[0] ?? [];
    expect(url).toBe("/api/v1/dashboard/summary");
    expect(init?.method).toBe("GET");
    expect(init?.credentials).toBe("include");
    const headers = new Headers(init?.headers);
    expect(headers.get("Authorization")).toBe("Bearer valid-token");
    expect(headers.get("X-Requested-With")).toBe("finora-web");
    tokenStore.clear();
  });

  it("appends month query parameter and forwards AbortSignal when provided", async () => {
    const controller = new AbortController();
    const fetchImpl = vi.fn<typeof fetch>(() => Promise.resolve(jsonResponse(SUMMARY_PAYLOAD)));
    const client = createHttpClient({ fetchImpl });
    const api = createDashboardApi(client);

    await api.getSummary("2026-04", controller.signal);

    const [url, init] = fetchImpl.mock.calls[0] ?? [];
    expect(url).toBe("/api/v1/dashboard/summary?month=2026-04");
    expect(init?.signal).toBe(controller.signal);
  });

  it("rejects invalid month parameters before making an HTTP request", async () => {
    const fetchImpl = vi.fn<typeof fetch>(() => Promise.resolve(jsonResponse(SUMMARY_PAYLOAD)));
    const client = createHttpClient({ fetchImpl });
    const api = createDashboardApi(client);

    for (const invalidMonth of ["2026-99", "2026-00", "2026-4", "", "2026-04-01"]) {
      await expect(api.getSummary(invalidMonth)).rejects.toThrow(/Mês de referência inválido/);
    }
    expect(fetchImpl).not.toHaveBeenCalled();
  });

  it("rejects malformed API payloads via Zod contract validation", async () => {
    const fetchImpl = vi.fn<typeof fetch>(() =>
      Promise.resolve(jsonResponse({ ...SUMMARY_PAYLOAD, balance: 1749.5 })),
    );
    const client = createHttpClient({ fetchImpl });
    const api = createDashboardApi(client);

    await expect(api.getSummary()).rejects.toThrow(/formato inválido/i);
  });
});
