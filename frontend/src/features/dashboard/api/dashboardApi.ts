import { httpClient, type createHttpClient } from "../../../shared/api/httpClient";
import {
  dashboardSummarySchema,
  monthYearSchema,
  type DashboardSummary,
} from "../model/dashboardSchemas";

type HttpClientInstance = ReturnType<typeof createHttpClient>;

function buildSummaryPath(month?: string): string {
  if (month === undefined) {
    return "/api/v1/dashboard/summary";
  }

  const parsedMonth = monthYearSchema.safeParse(month);
  if (!parsedMonth.success) {
    throw new Error("Mês de referência inválido.");
  }

  return `/api/v1/dashboard/summary?month=${encodeURIComponent(parsedMonth.data)}`;
}

export function createDashboardApi(client: HttpClientInstance = httpClient) {
  return {
    async getSummary(month?: string, signal?: AbortSignal): Promise<DashboardSummary> {
      const path = buildSummaryPath(month);
      return client.request(path, {
        method: "GET",
        signal,
        schema: dashboardSummarySchema,
      });
    },
  };
}

export type DashboardApi = ReturnType<typeof createDashboardApi>;

export const dashboardApi = createDashboardApi();
