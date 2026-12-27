import { httpClient, type createHttpClient } from "../../../shared/api/httpClient";
import {
  transactionResponseSchema,
  type CreateTransactionRequest,
  type TransactionResponse,
} from "../model/transactionSchemas";

type HttpClientInstance = ReturnType<typeof createHttpClient>;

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
  };
}

export type TransactionsApi = ReturnType<typeof createTransactionsApi>;

export const transactionsApi = createTransactionsApi();
