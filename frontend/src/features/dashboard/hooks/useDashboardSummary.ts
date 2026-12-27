import { useCallback, useEffect, useState } from "react";
import { dashboardApi, type DashboardApi } from "../api/dashboardApi";
import type { DashboardSummary } from "../model/dashboardSchemas";

const DASHBOARD_LOAD_ERROR_MESSAGE = "Não foi possível carregar o painel.";

export type DashboardLoadStatus = "loading" | "success" | "error";

export interface UseDashboardSummaryOptions {
  month?: string;
  api?: DashboardApi;
}

export interface UseDashboardSummaryResult {
  status: DashboardLoadStatus;
  summary: DashboardSummary | null;
  errorMessage: string | null;
  reload: () => void;
}

interface DashboardState {
  status: DashboardLoadStatus;
  summary: DashboardSummary | null;
  errorMessage: string | null;
  loadedMonth: string | undefined;
}

function isAbortError(error: unknown): boolean {
  return error instanceof DOMException && error.name === "AbortError";
}

function createLoadingState(month: string | undefined): DashboardState {
  return { status: "loading", summary: null, errorMessage: null, loadedMonth: month };
}

export function useDashboardSummary(
  options: UseDashboardSummaryOptions = {},
): UseDashboardSummaryResult {
  const { month, api = dashboardApi } = options;
  const [reloadCounter, setReloadCounter] = useState(0);
  const [state, setState] = useState<DashboardState>(() => createLoadingState(month));

  const reload = useCallback(() => {
    setReloadCounter((current) => current + 1);
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    let isActive = true;

    setState(createLoadingState(month));

    api
      .getSummary(month, controller.signal)
      .then((summary) => {
        if (isActive) {
          setState({ status: "success", summary, errorMessage: null, loadedMonth: month });
        }
      })
      .catch((error: unknown) => {
        if (isActive && !isAbortError(error)) {
          setState({
            status: "error",
            summary: null,
            errorMessage: DASHBOARD_LOAD_ERROR_MESSAGE,
            loadedMonth: month,
          });
        }
      });

    return () => {
      isActive = false;
      controller.abort();
    };
  }, [api, month, reloadCounter]);

  if (state.loadedMonth !== month) {
    return { status: "loading", summary: null, errorMessage: null, reload };
  }

  return {
    status: state.status,
    summary: state.summary,
    errorMessage: state.errorMessage,
    reload,
  };
}
