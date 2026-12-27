import { httpClient, type createHttpClient } from "../../../shared/api/httpClient";
import {
  categoriesResponseSchema,
  type CategoryItem,
  type TransactionType,
} from "../model/transactionSchemas";

type HttpClientInstance = ReturnType<typeof createHttpClient>;

function buildCategoriesPath(type?: TransactionType): string {
  if (!type) {
    return "/api/v1/categories";
  }
  return `/api/v1/categories?type=${encodeURIComponent(type)}`;
}

export function createCategoriesApi(client: HttpClientInstance = httpClient) {
  return {
    async listCategories(
      type?: TransactionType,
      signal?: AbortSignal,
    ): Promise<CategoryItem[]> {
      const response = await client.request(buildCategoriesPath(type), {
        method: "GET",
        signal,
        schema: categoriesResponseSchema,
      });
      return response.items;
    },
  };
}

export type CategoriesApi = ReturnType<typeof createCategoriesApi>;

export const categoriesApi = createCategoriesApi();
