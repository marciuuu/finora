import { describe, expect, it, vi, beforeEach } from "vitest";
import { z } from "zod";
import { createHttpClient } from "./httpClient";
import {
  ApiError,
  NetworkError,
  buildFieldErrorMap,
  parseRetryAfterHeader,
} from "./problemDetail";
import { tokenStore } from "./tokenStore";

function jsonResponse(
  body: unknown,
  status = 200,
  headers: Record<string, string> = {},
): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      ...headers,
    },
  });
}

function extractUrl(input: RequestInfo | URL): string {
  if (typeof input === "string") {
    return input;
  }
  if (input instanceof URL) {
    return input.href;
  }
  return input.url;
}

describe("httpClient", () => {
  beforeEach(() => {
    tokenStore.clear();
  });

  it("sends credentials include, X-Requested-With header, and in-memory Bearer token", async () => {
    tokenStore.setAccessToken("initial-jwt");
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(
      jsonResponse({ id: "user-1", name: "Lucas" }),
    );
    const client = createHttpClient({ fetchImpl: fetchMock });

    const schema = z.object({ id: z.string(), name: z.string() });
    const data = await client.request("/api/v1/auth/me", { schema });

    expect(data).toEqual({ id: "user-1", name: "Lucas" });
    expect(fetchMock).toHaveBeenCalledTimes(1);

    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe("/api/v1/auth/me");
    expect(init?.credentials).toBe("include");
    const headers = new Headers(init?.headers);
    expect(headers.get("X-Requested-With")).toBe("finora-web");
    expect(headers.get("Authorization")).toBe("Bearer initial-jwt");
  });

  it("deduplicates concurrent 401 refreshes into a single refresh request and retries all callers", async () => {
    tokenStore.setAccessToken("expired-jwt");

    let refreshCallCount = 0;
    const fetchMock = vi.fn<typeof fetch>((input, init) => {
      const url = extractUrl(input);
      const headers = new Headers(init?.headers);

      if (url === "/api/v1/auth/refresh") {
        refreshCallCount += 1;
        expect(init?.credentials).toBe("include");
        expect(headers.get("X-Requested-With")).toBe("finora-web");
        expect(headers.get("Authorization")).toBeNull();
        return Promise.resolve(jsonResponse({ accessToken: "fresh-jwt" }, 200));
      }

      if (headers.get("Authorization") === "Bearer expired-jwt") {
        return Promise.resolve(jsonResponse({ status: 401, title: "Não autorizado" }, 401));
      }

      if (headers.get("Authorization") === "Bearer fresh-jwt") {
        return Promise.resolve(jsonResponse({ ok: true, endpoint: url }, 200));
      }

      return Promise.resolve(jsonResponse({ status: 401 }, 401));
    });

    const client = createHttpClient({ fetchImpl: fetchMock });
    const responseSchema = z.object({ ok: z.boolean(), endpoint: z.string() });

    const [first, second, third] = await Promise.all([
      client.request("/api/v1/dashboard/summary", { schema: responseSchema }),
      client.request("/api/v1/transactions", { schema: responseSchema }),
      client.request("/api/v1/categories", { schema: responseSchema }),
    ]);

    expect(refreshCallCount).toBe(1);
    expect(tokenStore.getAccessToken()).toBe("fresh-jwt");
    expect(first.endpoint).toBe("/api/v1/dashboard/summary");
    expect(second.endpoint).toBe("/api/v1/transactions");
    expect(third.endpoint).toBe("/api/v1/categories");
  });

  it("clears token and notifies listeners when refresh fails after 401", async () => {
    tokenStore.setAccessToken("expired-jwt");
    const onExpired = vi.fn();
    const unsubscribe = tokenStore.subscribeSessionExpired(onExpired);

    const fetchMock = vi.fn<typeof fetch>((input) => {
      const url = extractUrl(input);
      if (url === "/api/v1/auth/refresh") {
        return Promise.resolve(jsonResponse({ status: 401, detail: "Refresh inválido" }, 401));
      }
      return Promise.resolve(
        jsonResponse(
          { status: 401, title: "Não autorizado", detail: "Sessão expirada." },
          401,
        ),
      );
    });

    const client = createHttpClient({ fetchImpl: fetchMock });

    await expect(client.request("/api/v1/dashboard/summary")).rejects.toBeInstanceOf(
      ApiError,
    );
    expect(tokenStore.getAccessToken()).toBeNull();
    expect(onExpired).toHaveBeenCalledTimes(1);

    unsubscribe();
  });

  it("does not trigger refresh on 401 from /api/v1/auth/login", async () => {
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(
      jsonResponse(
        { status: 401, title: "Credenciais inválidas", detail: "E-mail ou senha inválidos." },
        401,
      ),
    );
    const client = createHttpClient({ fetchImpl: fetchMock });

    await expect(
      client.request("/api/v1/auth/login", {
        method: "POST",
        body: { email: "a@b.com", password: "wrong" },
        skipAuth: true,
      }),
    ).rejects.toMatchObject({
      status: 401,
      detail: "E-mail ou senha inválidos.",
    });

    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("parses RFC 7807 ProblemDetail with field errors and Retry-After header", async () => {
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(
      jsonResponse(
        {
          title: "Dados inválidos",
          status: 400,
          detail: "Verifique os campos destacados.",
          code: "VALIDATION_ERROR",
          correlationId: "corr-123",
          errors: [{ field: "amount", message: "Informe um valor maior que zero." }],
        },
        400,
        { "Retry-After": "30" },
      ),
    );
    const client = createHttpClient({ fetchImpl: fetchMock });

    try {
      await client.request("/api/v1/transactions", { method: "POST", body: {} });
      expect.unreachable("Expected ApiError to be thrown");
    } catch (error) {
      expect(error).toBeInstanceOf(ApiError);
      const apiError = error as ApiError;
      expect(apiError.status).toBe(400);
      expect(apiError.code).toBe("VALIDATION_ERROR");
      expect(apiError.correlationId).toBe("corr-123");
      expect(apiError.fieldErrors).toEqual({
        amount: "Informe um valor maior que zero.",
      });
      expect(apiError.retryAfterSeconds).toBe(30);
    }
  });

  it("throws NetworkError when fetch rejects", async () => {
    const fetchMock = vi.fn<typeof fetch>().mockRejectedValue(new TypeError("Failed to fetch"));
    const client = createHttpClient({ fetchImpl: fetchMock });

    await expect(client.request("/api/v1/categories")).rejects.toBeInstanceOf(NetworkError);
  });

  it("throws ApiError when response violates Zod schema", async () => {
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(
      jsonResponse({ unexpected: true }, 200),
    );
    const client = createHttpClient({ fetchImpl: fetchMock });

    await expect(
      client.request("/api/v1/categories", {
        schema: z.object({ items: z.array(z.string()) }),
      }),
    ).rejects.toMatchObject({
      code: "INVALID_RESPONSE_CONTRACT",
    });
  });

  it("reuses the newly refreshed token when a delayed 401 arrives after refresh already finished", async () => {
    tokenStore.setAccessToken("expired-jwt");

    let refreshCallCount = 0;
    let releaseDelayed401: () => void = () => undefined;
    const delayed401Gate = new Promise<void>((resolve) => {
      releaseDelayed401 = resolve;
    });

    const fetchMock = vi.fn<typeof fetch>((input, init) => {
      const url = extractUrl(input);
      const headers = new Headers(init?.headers);
      const authHeader = headers.get("Authorization");

      if (url === "/api/v1/auth/refresh") {
        refreshCallCount += 1;
        return Promise.resolve(jsonResponse({ accessToken: "fresh-jwt" }, 200));
      }

      if (url === "/api/v1/transactions" && authHeader === "Bearer expired-jwt") {
        return delayed401Gate.then(() =>
          jsonResponse({ status: 401, title: "Não autorizado" }, 401),
        );
      }

      if (authHeader === "Bearer expired-jwt") {
        return Promise.resolve(jsonResponse({ status: 401, title: "Não autorizado" }, 401));
      }

      if (authHeader === "Bearer fresh-jwt") {
        return Promise.resolve(jsonResponse({ ok: true, endpoint: url }, 200));
      }

      return Promise.resolve(jsonResponse({ status: 401 }, 401));
    });

    const client = createHttpClient({ fetchImpl: fetchMock });
    const responseSchema = z.object({ ok: z.boolean(), endpoint: z.string() });

    const fastRequest = client.request("/api/v1/dashboard/summary", {
      schema: responseSchema,
    });
    const slowRequest = client.request("/api/v1/transactions", {
      schema: responseSchema,
    });

    const fastResult = await fastRequest;
    expect(fastResult.endpoint).toBe("/api/v1/dashboard/summary");
    expect(tokenStore.getAccessToken()).toBe("fresh-jwt");

    // First refresh has completely finished and inFlightRefresh is cleared; now release delayed 401
    releaseDelayed401();
    const slowResult = await slowRequest;

    expect(slowResult.endpoint).toBe("/api/v1/transactions");
    expect(refreshCallCount).toBe(1);
  });

  it("does not trigger a second refresh when a delayed 401 arrives after a previous refresh failed and cleared the token", async () => {
    tokenStore.setAccessToken("expired-jwt");
    const onExpired = vi.fn();
    const unsubscribe = tokenStore.subscribeSessionExpired(onExpired);

    let refreshCallCount = 0;
    let releaseDelayed401: () => void = () => undefined;
    const delayed401Gate = new Promise<void>((resolve) => {
      releaseDelayed401 = resolve;
    });

    const fetchMock = vi.fn<typeof fetch>((input) => {
      const url = extractUrl(input);

      if (url === "/api/v1/auth/refresh") {
        refreshCallCount += 1;
        return Promise.resolve(
          jsonResponse({ status: 401, title: "Não autorizado", detail: "Refresh revogado." }, 401),
        );
      }

      if (url === "/api/v1/transactions") {
        return delayed401Gate.then(() =>
          jsonResponse({ status: 401, title: "Não autorizado", detail: "Token expirado." }, 401),
        );
      }

      return Promise.resolve(
        jsonResponse({ status: 401, title: "Não autorizado", detail: "Token expirado." }, 401),
      );
    });

    const client = createHttpClient({ fetchImpl: fetchMock });

    const fastRequest = client.request("/api/v1/dashboard/summary");
    const slowRequest = client.request("/api/v1/transactions");

    await expect(fastRequest).rejects.toMatchObject({ status: 401 });
    expect(tokenStore.getAccessToken()).toBeNull();
    expect(refreshCallCount).toBe(1);
    expect(onExpired).toHaveBeenCalledTimes(1);

    // Previous refresh failed and cleared tokenStore; now release the delayed 401
    releaseDelayed401();
    await expect(slowRequest).rejects.toMatchObject({
      status: 401,
      detail: "Token expirado.",
    });

    expect(refreshCallCount).toBe(1);
    expect(onExpired).toHaveBeenCalledTimes(1);

    unsubscribe();
  });

  it("retries only once when the post-refresh response still returns 401", async () => {
    tokenStore.setAccessToken("expired-jwt");
    let refreshCallCount = 0;

    const fetchMock = vi.fn<typeof fetch>((input) => {
      const url = extractUrl(input);
      if (url === "/api/v1/auth/refresh") {
        refreshCallCount += 1;
        return Promise.resolve(jsonResponse({ accessToken: "fresh-jwt" }, 200));
      }
      return Promise.resolve(
        jsonResponse({ status: 401, title: "Não autorizado", detail: "Acesso negado." }, 401),
      );
    });

    const client = createHttpClient({ fetchImpl: fetchMock });

    await expect(client.request("/api/v1/transactions")).rejects.toMatchObject({
      status: 401,
      detail: "Acesso negado.",
    });
    expect(refreshCallCount).toBe(1);
    expect(fetchMock).toHaveBeenCalledTimes(3);
  });

  it("never stores access tokens in localStorage or sessionStorage and does not log them", async () => {
    const storageSetItemSpy = vi.spyOn(Storage.prototype, "setItem");
    const logSpy = vi.spyOn(console, "log").mockImplementation(() => undefined);
    const infoSpy = vi.spyOn(console, "info").mockImplementation(() => undefined);
    const warnSpy = vi.spyOn(console, "warn").mockImplementation(() => undefined);
    const errorSpy = vi.spyOn(console, "error").mockImplementation(() => undefined);

    tokenStore.setAccessToken("secret-access-token-xyz");
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(
      jsonResponse({ ok: true }, 200),
    );
    const client = createHttpClient({ fetchImpl: fetchMock });

    await client.request("/api/v1/categories", {
      schema: z.object({ ok: z.boolean() }),
    });

    expect(storageSetItemSpy).not.toHaveBeenCalled();
    expect(window.sessionStorage.length).toBe(0);
    for (const spy of [logSpy, infoSpy, warnSpy, errorSpy]) {
      const serialized = JSON.stringify(spy.mock.calls);
      expect(serialized).not.toContain("secret-access-token-xyz");
    }
  });

  it("parses Retry-After header in HTTP-date format and rejects past or invalid values", async () => {
    const fixedNow = Date.UTC(2026, 3, 12, 12, 0, 0);
    const futureDate = new Date(fixedNow + 45_000).toUTCString();
    const pastDate = new Date(fixedNow - 10_000).toUTCString();

    expect(parseRetryAfterHeader(futureDate, fixedNow)).toBe(45);
    expect(parseRetryAfterHeader(pastDate, fixedNow)).toBeUndefined();
    expect(parseRetryAfterHeader("not-a-date", fixedNow)).toBeUndefined();

    const headerFutureDate = new Date(Date.now() + 60_000).toUTCString();
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(
      jsonResponse(
        { status: 429, title: "Muitas requisições", detail: "Aguarde antes de tentar novamente." },
        429,
        { "Retry-After": headerFutureDate },
      ),
    );
    const client = createHttpClient({ fetchImpl: fetchMock });

    try {
      await client.request("/api/v1/auth/login", { method: "POST", body: {}, skipAuth: true });
      expect.unreachable("Expected ApiError to be thrown");
    } catch (error) {
      expect(error).toBeInstanceOf(ApiError);
      const apiError = error as ApiError;
      expect(apiError.status).toBe(429);
      expect(apiError.retryAfterSeconds).toBeGreaterThanOrEqual(55);
      expect(apiError.retryAfterSeconds).toBeLessThanOrEqual(61);
    }
  });

  it("converts response body read failure into NetworkError and invalid JSON into ApiError", async () => {
    const unreadableResponse = {
      ok: true,
      status: 200,
      headers: new Headers(),
      text: () => Promise.reject(new TypeError("Stream interrupted")),
    } as unknown as Response;

    const readFailClient = createHttpClient({
      fetchImpl: vi.fn<typeof fetch>().mockResolvedValue(unreadableResponse),
    });

    await expect(readFailClient.request("/api/v1/categories")).rejects.toBeInstanceOf(
      NetworkError,
    );

    const invalidJsonClient = createHttpClient({
      fetchImpl: vi.fn<typeof fetch>().mockResolvedValue(
        new Response("{invalid-json", {
          status: 200,
          headers: { "Content-Type": "application/json" },
        }),
      ),
    });

    await expect(invalidJsonClient.request("/api/v1/categories")).rejects.toMatchObject({
      status: 200,
      code: "INVALID_RESPONSE_CONTRACT",
    });
  });

  it("handles 204 No Content without parsing JSON", async () => {
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(
      new Response(null, { status: 204 }),
    );
    const client = createHttpClient({ fetchImpl: fetchMock });

    const result = await client.request<unknown>("/api/v1/auth/logout", { method: "POST" });
    expect(result).toBeUndefined();
  });

  it("rethrows AbortError without wrapping it in NetworkError", async () => {
    const abortError = new DOMException("The operation was aborted.", "AbortError");
    const fetchMock = vi.fn<typeof fetch>().mockRejectedValue(abortError);
    const client = createHttpClient({ fetchImpl: fetchMock });

    await expect(client.request("/api/v1/categories")).rejects.toBe(abortError);
  });

  it("skips refresh on 401 for auth endpoints and when skipAuthRefresh is true", async () => {
    const fetchMock = vi.fn<typeof fetch>().mockImplementation(() =>
      Promise.resolve(jsonResponse({ status: 401, detail: "Não autorizado" }, 401)),
    );
    const client = createHttpClient({ fetchImpl: fetchMock });

    for (const path of [
      "/api/v1/auth/register",
      "/api/v1/auth/refresh",
      "/api/v1/auth/logout",
    ]) {
      await expect(client.request(path, { method: "POST" })).rejects.toBeInstanceOf(
        ApiError,
      );
    }

    await expect(
      client.request("/api/v1/dashboard/summary", { skipAuthRefresh: true }),
    ).rejects.toBeInstanceOf(ApiError);

    expect(fetchMock).toHaveBeenCalledTimes(4);
  });

  it("falls back to generic ApiError when an error response has non-JSON body", async () => {
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(
      new Response("<html>Bad Gateway</html>", {
        status: 502,
        headers: { "Content-Type": "text/html" },
      }),
    );
    const client = createHttpClient({ fetchImpl: fetchMock });

    await expect(client.request("/api/v1/dashboard/summary")).rejects.toMatchObject({
      status: 502,
      title: "Erro na requisição",
      detail: "Não foi possível concluir a operação. Tente novamente.",
      fieldErrors: {},
    });
  });

  it("preserves custom headers like Idempotency-Key, sets Content-Type for JSON body, and omits Authorization when skipAuth is true", async () => {
    tokenStore.setAccessToken("active-jwt");
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(
      jsonResponse({ id: "tx-1" }, 201),
    );
    const client = createHttpClient({ fetchImpl: fetchMock });

    await client.request("/api/v1/transactions", {
      method: "POST",
      headers: {
        "Idempotency-Key": "550e8400-e29b-41d4-a716-446655440000",
        "X-Requested-With": "spoofed-value",
      },
      body: { amount: "45.90" },
      skipAuth: true,
    });

    const [, init] = fetchMock.mock.calls[0] ?? [];
    const headers = new Headers(init?.headers);
    expect(headers.get("Idempotency-Key")).toBe("550e8400-e29b-41d4-a716-446655440000");
    expect(headers.get("X-Requested-With")).toBe("finora-web");
    expect(headers.get("Content-Type")).toBe("application/json");
    expect(headers.get("Authorization")).toBeNull();
    expect(init?.body).toBe(JSON.stringify({ amount: "45.90" }));
  });

  it("clears token and notifies session expired when refresh throws a network error or returns invalid contract", async () => {
    const onExpired = vi.fn();
    const unsubscribe = tokenStore.subscribeSessionExpired(onExpired);

    tokenStore.setAccessToken("expired-jwt");
    const networkFailFetch = vi.fn<typeof fetch>((input) => {
      if (extractUrl(input) === "/api/v1/auth/refresh") {
        return Promise.reject(new TypeError("Network down"));
      }
      return Promise.resolve(jsonResponse({ status: 401, detail: "Expirado" }, 401));
    });
    const networkClient = createHttpClient({ fetchImpl: networkFailFetch });

    await expect(networkClient.request("/api/v1/transactions")).rejects.toBeInstanceOf(
      ApiError,
    );
    expect(tokenStore.getAccessToken()).toBeNull();
    expect(onExpired).toHaveBeenCalledTimes(1);

    tokenStore.setAccessToken("expired-jwt-2");
    const badContractFetch = vi.fn<typeof fetch>((input) => {
      if (extractUrl(input) === "/api/v1/auth/refresh") {
        return Promise.resolve(jsonResponse({ accessToken: "" }, 200));
      }
      return Promise.resolve(jsonResponse({ status: 401, detail: "Expirado" }, 401));
    });
    const badContractClient = createHttpClient({ fetchImpl: badContractFetch });

    await expect(badContractClient.request("/api/v1/transactions")).rejects.toBeInstanceOf(
      ApiError,
    );
    expect(tokenStore.getAccessToken()).toBeNull();
    expect(onExpired).toHaveBeenCalledTimes(2);

    unsubscribe();
  });

  it("validates parseRetryAfterHeader and buildFieldErrorMap boundary inputs", () => {
    expect(parseRetryAfterHeader(null)).toBeUndefined();
    expect(parseRetryAfterHeader("")).toBeUndefined();
    expect(parseRetryAfterHeader("   ")).toBeUndefined();
    expect(parseRetryAfterHeader("0")).toBeUndefined();
    expect(parseRetryAfterHeader("-10")).toBeUndefined();
    expect(parseRetryAfterHeader("  15  ")).toBe(15);

    expect(buildFieldErrorMap(undefined)).toEqual({});
    expect(buildFieldErrorMap([])).toEqual({});
    expect(
      buildFieldErrorMap([
        { field: "amount", message: "Primeira mensagem" },
        { field: "amount", message: "Segunda mensagem ignorada" },
        { field: "categoryId", message: "Selecione uma categoria." },
      ]),
    ).toEqual({
      amount: "Primeira mensagem",
      categoryId: "Selecione uma categoria.",
    });
  });
});
