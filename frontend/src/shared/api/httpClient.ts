import { z } from "zod";
import {
  ApiError,
  NetworkError,
  buildFieldErrorMap,
  parseRetryAfterHeader,
  problemDetailSchema,
} from "./problemDetail";
import { tokenStore } from "./tokenStore";

const REFRESH_ENDPOINT = "/api/v1/auth/refresh";
const REQUESTED_WITH_HEADER = "X-Requested-With";
const REQUESTED_WITH_VALUE = "finora-web";

const AUTH_NO_REFRESH_PATHS = [
  "/api/v1/auth/login",
  "/api/v1/auth/register",
  "/api/v1/auth/refresh",
  "/api/v1/auth/logout",
];

const refreshResponseSchema = z.object({
  accessToken: z.string().min(1),
});

export interface HttpRequestOptions<TResponse> {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  body?: unknown;
  headers?: Record<string, string>;
  signal?: AbortSignal;
  schema?: z.ZodType<TResponse>;
  skipAuth?: boolean;
  skipAuthRefresh?: boolean;
}

export interface HttpClientConfig {
  baseUrl?: string;
  fetchImpl?: typeof fetch;
}

function resolveDefaultBaseUrl(): string {
  const configured = import.meta.env.VITE_API_BASE_URL;
  return configured ? configured.replace(/\/+$/, "") : "";
}

function shouldAttemptRefresh(path: string, skipAuthRefresh?: boolean): boolean {
  if (skipAuthRefresh) {
    return false;
  }
  return !AUTH_NO_REFRESH_PATHS.some((excluded) => path.startsWith(excluded));
}

function buildHeaders(
  options: Pick<HttpRequestOptions<unknown>, "body" | "headers" | "skipAuth">,
): Headers {
  const headers = new Headers(options.headers);
  headers.set(REQUESTED_WITH_HEADER, REQUESTED_WITH_VALUE);
  if (options.body !== undefined && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  if (!options.skipAuth) {
    const token = tokenStore.getAccessToken();
    if (token) {
      headers.set("Authorization", `Bearer ${token}`);
    }
  }
  return headers;
}

async function parseErrorResponse(response: Response): Promise<ApiError> {
  const retryAfterSeconds = parseRetryAfterHeader(response.headers.get("Retry-After"));
  const fallbackTitle = "Erro na requisição";
  const fallbackDetail = "Não foi possível concluir a operação. Tente novamente.";

  let rawBody: unknown = null;
  try {
    const text = await response.text();
    rawBody = text.length > 0 ? (JSON.parse(text) as unknown) : null;
  } catch {
    rawBody = null;
  }

  const parsed = problemDetailSchema.safeParse(rawBody);
  if (parsed.success) {
    const problem = parsed.data;
    return new ApiError({
      status: problem.status ?? response.status,
      title: problem.title ?? fallbackTitle,
      detail: problem.detail ?? fallbackDetail,
      code: problem.code,
      correlationId: problem.correlationId,
      fieldErrors: buildFieldErrorMap(problem.errors),
      retryAfterSeconds,
    });
  }

  return new ApiError({
    status: response.status,
    title: fallbackTitle,
    detail: fallbackDetail,
    retryAfterSeconds,
  });
}

async function readResponseText(response: Response): Promise<string> {
  try {
    return await response.text();
  } catch {
    throw new NetworkError("Não foi possível ler a resposta do servidor.");
  }
}

async function parseSuccessResponse<TResponse>(
  response: Response,
  schema?: z.ZodType<TResponse>,
): Promise<TResponse> {
  if (response.status === 204) {
    return undefined as TResponse;
  }

  const text = await readResponseText(response);
  let payload: unknown = undefined;
  if (text.length > 0) {
    try {
      payload = JSON.parse(text) as unknown;
    } catch {
      throw new ApiError({
        status: response.status,
        title: "Resposta inesperada",
        detail: "Os dados retornados pelo servidor estão em um formato inválido.",
        code: "INVALID_RESPONSE_CONTRACT",
      });
    }
  }

  if (!schema) {
    return payload as TResponse;
  }

  const result = schema.safeParse(payload);
  if (!result.success) {
    throw new ApiError({
      status: response.status,
      title: "Resposta inesperada",
      detail: "Os dados retornados pelo servidor estão em um formato inválido.",
      code: "INVALID_RESPONSE_CONTRACT",
    });
  }
  return result.data;
}

export function createHttpClient(config: HttpClientConfig = {}) {
  const baseUrl = config.baseUrl ?? resolveDefaultBaseUrl();
  const fetchFn = config.fetchImpl ?? ((...args: Parameters<typeof fetch>) => fetch(...args));

  let inFlightRefresh: Promise<string | null> | null = null;

  async function executeFetch(
    path: string,
    options: HttpRequestOptions<unknown>,
  ): Promise<Response> {
    try {
      return await fetchFn(`${baseUrl}${path}`, {
        method: options.method ?? "GET",
        headers: buildHeaders(options),
        body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
        credentials: "include",
        signal: options.signal,
      });
    } catch (error) {
      if (error instanceof DOMException && error.name === "AbortError") {
        throw error;
      }
      throw new NetworkError();
    }
  }

  async function refreshSession(failedToken?: string | null): Promise<string | null> {
    const currentToken = tokenStore.getAccessToken();
    if (failedToken && currentToken !== failedToken) {
      if (currentToken) {
        return currentToken;
      }
      if (!inFlightRefresh) {
        return null;
      }
    }

    if (inFlightRefresh) {
      return inFlightRefresh;
    }

    inFlightRefresh = (async () => {
      try {
        const response = await executeFetch(REFRESH_ENDPOINT, {
          method: "POST",
          skipAuth: true,
          skipAuthRefresh: true,
        });
        if (!response.ok) {
          tokenStore.notifySessionExpired();
          return null;
        }
        const data = await parseSuccessResponse(response, refreshResponseSchema);
        tokenStore.setAccessToken(data.accessToken);
        return data.accessToken;
      } catch {
        tokenStore.notifySessionExpired();
        return null;
      } finally {
        inFlightRefresh = null;
      }
    })();

    return inFlightRefresh;
  }

  async function request<TResponse = void>(
    path: string,
    options: HttpRequestOptions<TResponse> = {},
  ): Promise<TResponse> {
    const tokenSent = options.skipAuth ? null : tokenStore.getAccessToken();
    const response = await executeFetch(path, options);

    if (response.status === 401 && shouldAttemptRefresh(path, options.skipAuthRefresh)) {
      const refreshedToken = await refreshSession(tokenSent);
      if (refreshedToken) {
        const retryResponse = await executeFetch(path, {
          ...options,
          skipAuthRefresh: true,
        });
        if (!retryResponse.ok) {
          throw await parseErrorResponse(retryResponse);
        }
        return parseSuccessResponse(retryResponse, options.schema);
      }
    }

    if (!response.ok) {
      throw await parseErrorResponse(response);
    }

    return parseSuccessResponse(response, options.schema);
  }

  return {
    request,
    refreshSession,
  };
}

export const httpClient = createHttpClient();
