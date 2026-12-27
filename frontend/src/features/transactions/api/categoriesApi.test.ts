import { describe, expect, it, vi } from "vitest";
import { createHttpClient } from "../../../shared/api/httpClient";
import { tokenStore } from "../../../shared/api/tokenStore";
import { createCategoriesApi } from "./categoriesApi";

describe("categoriesApi", () => {
  it("fetches categories filtered by type and validates response with Zod", async () => {
    tokenStore.setAccessToken("test-token");
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(
        new Response(
          JSON.stringify({
            items: [
              {
                id: "550e8400-e29b-41d4-a716-446655440001",
                name: "Alimentação",
                slug: "alimentacao",
                type: "EXPENSE",
                iconKey: "utensils",
                isSystem: true,
              },
              {
                id: "550e8400-e29b-41d4-a716-446655440008",
                name: "Outros",
                slug: "outros",
                type: "BOTH",
                iconKey: "tag",
                isSystem: true,
              },
            ],
          }),
          { status: 200, headers: { "Content-Type": "application/json" } },
        ),
      ),
    );

    const api = createCategoriesApi(createHttpClient({ fetchImpl: fetchMock }));
    const items = await api.listCategories("EXPENSE");

    expect(fetchMock).toHaveBeenCalledWith(
      "/api/v1/categories?type=EXPENSE",
      expect.objectContaining({ method: "GET", credentials: "include" }),
    );
    expect(items).toHaveLength(2);
    expect(items[0]?.name).toBe("Alimentação");
    tokenStore.clear();
  });

  it("rejects malformed category payloads via Zod contract", async () => {
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(
        new Response(JSON.stringify({ items: [{ id: "not-a-uuid" }] }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        }),
      ),
    );

    const api = createCategoriesApi(createHttpClient({ fetchImpl: fetchMock }));
    await expect(api.listCategories("INCOME")).rejects.toThrow(
      "Os dados retornados pelo servidor estão em um formato inválido.",
    );
  });

  it("requests /api/v1/categories without query param when type is omitted and forwards AbortSignal", async () => {
    tokenStore.setAccessToken("test-token");
    const controller = new AbortController();
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(
        new Response(JSON.stringify({ items: [] }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        }),
      ),
    );

    const api = createCategoriesApi(createHttpClient({ fetchImpl: fetchMock }));
    const items = await api.listCategories(undefined, controller.signal);

    expect(items).toEqual([]);
    const callArgs = fetchMock.mock.calls[0];
    expect(callArgs?.[0]).toBe("/api/v1/categories");
    const init = callArgs?.[1];
    expect(init?.signal).toBe(controller.signal);
    const headers = init?.headers as Headers;
    expect(headers.get("Authorization")).toBe("Bearer test-token");
    expect(headers.get("X-Requested-With")).toBe("finora-web");
    tokenStore.clear();
  });
});
