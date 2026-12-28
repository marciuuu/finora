import { httpClient, type createHttpClient } from "../../../shared/api/httpClient";
import {
  transactionPageResponseSchema,
  transactionResponseSchema,
  type CreateTransactionRequest,
  type ListTransactionsParams,
  type TransactionPageResponse,
  type TransactionResponse,
  type UpdateTransactionRequest,
} from "../model/transactionSchemas";

type HttpClientInstance = ReturnType<typeof createHttpClient>;

function buildListTransactionsPath(params?: ListTransactionsParams): string {
  if (!params) {
    return "/api/v1/transactions";
  }

  const query = new URLSearchParams();
  if (params.from) {
    query.set("from", params.from);
  }
  if (params.to) {
    query.set("to", params.to);
  }
  if (params.categoryId) {
    query.set("categoryId", params.categoryId);
  }
  if (params.type) {
    query.set("type", params.type);
  }
  if (params.page !== undefined) {
    query.set("page", String(params.page));
  }
  if (params.size !== undefined) {
    query.set("size", String(params.size));
  }

  const serialized = query.toString();
  return serialized.length > 0
    ? `/api/v1/transactions?${serialized}`
    : "/api/v1/transactions";
}

export function createTransactionsApi(client: HttpClientInstance = httpClient) {
  return {
    async createTransaction(
      payload: CreateTransactionRequest,
      idempotencyKey: string,
      signal?: AbortSignal,
    ): Promise<TransactionResponse> {
      return client.request("/api/v1/transactions", {
        method: "POST",
        headers: {
          "Idempotency-Key": idempotencyKey,
        },
        body: payload,
        signal,
        schema: transactionResponseSchema,
      });
    },

    async listTransactions(
      params?: ListTransactionsParams,
      signal?: AbortSignal,
    ): Promise<TransactionPageResponse> {
      return client.request(buildListTransactionsPath(params), {
        method: "GET",
        signal,
        schema: transactionPageResponseSchema,
      });
    },

    async updateTransaction(
      id: string,
      payload: UpdateTransactionRequest,
      signal?: AbortSignal,
    ): Promise<TransactionResponse> {
      return client.request(`/api/v1/transactions/${encodeURIComponent(id)}`, {
        method: "PATCH",
        body: payload,
        signal,
        schema: transactionResponseSchema,
      });
    },

    async deleteTransaction(id: string, signal?: AbortSignal): Promise<void> {
      await client.request(`/api/v1/transactions/${encodeURIComponent(id)}`, {
        method: "DELETE",
        signal,
      });
    },
  };
}

export type TransactionsApi = ReturnType<typeof createTransactionsApi>;
export type CreateTransactionApi = Pick<TransactionsApi, "createTransaction">;
export type ListTransactionsApi = Pick<TransactionsApi, "listTransactions">;
export type UpdateTransactionApi = Pick<TransactionsApi, "updateTransaction">;
export type DeleteTransactionApi = Pick<TransactionsApi, "deleteTransaction">;

export const transactionsApi = createTransactionsApi();
