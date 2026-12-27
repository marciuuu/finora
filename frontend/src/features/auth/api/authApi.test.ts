import { beforeEach, describe, expect, it, vi } from "vitest";
import { createHttpClient } from "../../../shared/api/httpClient";
import { tokenStore } from "../../../shared/api/tokenStore";
import { createAuthApi } from "./authApi";

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

const VALID_AUTH_RESPONSE = {
  accessToken: "jwt-token-123",
  expiresIn: 900,
  user: {
    id: "550e8400-e29b-41d4-a716-446655440000",
    name: "Lucas Silva",
    email: "lucas@email.com",
  },
};

describe("authApi (TDD)", () => {
  beforeEach(() => {
    tokenStore.clear();
  });

  it("calls POST /api/v1/auth/login without Authorization header and parses response", async () => {
    const fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(jsonResponse(VALID_AUTH_RESPONSE, 200)));
    const client = createHttpClient({ baseUrl: "", fetchImpl: fetchMock });
    const api = createAuthApi(client);

    const result = await api.login({
      email: "lucas@email.com",
      password: "Password123",
    });

    expect(result).toEqual(VALID_AUTH_RESPONSE);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe("/api/v1/auth/login");
    expect(init?.method).toBe("POST");
    expect(init?.credentials).toBe("include");
    const headers = init?.headers as Headers;
    expect(headers.get("X-Requested-With")).toBe("finora-web");
    expect(headers.get("Authorization")).toBeNull();
  });

  it("calls POST /api/v1/auth/register and parses 201 response", async () => {
    const fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(jsonResponse(VALID_AUTH_RESPONSE, 201)));
    const client = createHttpClient({ baseUrl: "", fetchImpl: fetchMock });
    const api = createAuthApi(client);

    const result = await api.register({
      name: "Lucas Silva",
      email: "lucas@email.com",
      password: "Password123",
    });

    expect(result).toEqual(VALID_AUTH_RESPONSE);
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe("/api/v1/auth/register");
    expect(init?.method).toBe("POST");
  });

  it("calls POST /api/v1/auth/refresh with X-Requested-With and credentials include", async () => {
    const fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(jsonResponse(VALID_AUTH_RESPONSE, 200)));
    const client = createHttpClient({ baseUrl: "", fetchImpl: fetchMock });
    const api = createAuthApi(client);

    const result = await api.refresh();

    expect(result).toEqual(VALID_AUTH_RESPONSE);
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe("/api/v1/auth/refresh");
    expect(init?.method).toBe("POST");
    expect(init?.credentials).toBe("include");
    const headers = init?.headers as Headers;
    expect(headers.get("X-Requested-With")).toBe("finora-web");
  });

  it("calls POST /api/v1/auth/logout and resolves on 204", async () => {
    tokenStore.setAccessToken("jwt-token-123");
    const fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(new Response(null, { status: 204 })));
    const client = createHttpClient({ baseUrl: "", fetchImpl: fetchMock });
    const api = createAuthApi(client);

    await expect(api.logout()).resolves.toBeUndefined();
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe("/api/v1/auth/logout");
    expect(init?.method).toBe("POST");
    const headers = init?.headers as Headers;
    expect(headers.get("X-Requested-With")).toBe("finora-web");
  });

  it("calls GET /api/v1/auth/me with Bearer token and validates user schema", async () => {
    tokenStore.setAccessToken("jwt-token-123");
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(jsonResponse(VALID_AUTH_RESPONSE.user, 200)),
    );
    const client = createHttpClient({ baseUrl: "", fetchImpl: fetchMock });
    const api = createAuthApi(client);

    const user = await api.getMe();

    expect(user).toEqual(VALID_AUTH_RESPONSE.user);
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe("/api/v1/auth/me");
    expect(init?.method).toBe("GET");
    expect(init?.credentials).toBe("include");
    const headers = init?.headers as Headers;
    expect(headers.get("Authorization")).toBe("Bearer jwt-token-123");
    expect(headers.get("X-Requested-With")).toBe("finora-web");
  });

  it("omits Authorization header on register and refresh even when token exists in memory", async () => {
    tokenStore.setAccessToken("stale-token");
    const fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(jsonResponse(VALID_AUTH_RESPONSE, 200)));
    const client = createHttpClient({ baseUrl: "", fetchImpl: fetchMock });
    const api = createAuthApi(client);

    await api.register({
      name: "Lucas Silva",
      email: "lucas@email.com",
      password: "Password123",
    });
    await api.refresh();

    expect(fetchMock).toHaveBeenCalledTimes(2);
    const registerHeaders = fetchMock.mock.calls[0]?.[1]?.headers as Headers;
    const refreshHeaders = fetchMock.mock.calls[1]?.[1]?.headers as Headers;
    expect(registerHeaders.get("Authorization")).toBeNull();
    expect(refreshHeaders.get("Authorization")).toBeNull();
  });
});
