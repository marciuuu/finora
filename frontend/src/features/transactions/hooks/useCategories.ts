import { useCallback, useEffect, useState } from "react";
import { categoriesApi, type CategoriesApi } from "../api/categoriesApi";
import type { CategoryItem, TransactionType } from "../model/transactionSchemas";

export type CategoriesLoadStatus = "idle" | "loading" | "success" | "error";

export interface UseCategoriesOptions {
  type?: TransactionType;
  enabled: boolean;
  api?: CategoriesApi;
}

type CategoryFilterKey = TransactionType | "ALL";

interface CategoriesState {
  status: CategoriesLoadStatus;
  items: CategoryItem[];
  loadedKey: CategoryFilterKey | null;
}

function isAbortError(error: unknown): boolean {
  return error instanceof DOMException && error.name === "AbortError";
}

export function useCategories({
  type,
  enabled,
  api = categoriesApi,
}: UseCategoriesOptions) {
  const targetKey: CategoryFilterKey = type ?? "ALL";
  const [reloadCounter, setReloadCounter] = useState(0);
  const [state, setState] = useState<CategoriesState>({
    status: enabled ? "loading" : "idle",
    items: [],
    loadedKey: null,
  });

  const reload = useCallback(() => {
    setReloadCounter((count) => count + 1);
  }, []);

  useEffect(() => {
    if (!enabled) {
      return;
    }

    const controller = new AbortController();
    let isActive = true;

    setState({ status: "loading", items: [], loadedKey: targetKey });

    api
      .listCategories(type, controller.signal)
      .then((items) => {
        if (isActive) {
          setState({ status: "success", items, loadedKey: targetKey });
        }
      })
      .catch((error: unknown) => {
        if (isActive && !isAbortError(error)) {
          setState({ status: "error", items: [], loadedKey: targetKey });
        }
      });

    return () => {
      isActive = false;
      controller.abort();
    };
  }, [api, enabled, targetKey, type, reloadCounter]);

  if (!enabled) {
    return { status: "idle" as const, items: [], reload };
  }

  if (state.loadedKey !== targetKey) {
    return { status: "loading" as const, items: [], reload };
  }

  return {
    status: state.status,
    items: state.items,
    reload,
  };
}
