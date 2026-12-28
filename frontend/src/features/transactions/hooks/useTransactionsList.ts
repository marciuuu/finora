import { useCallback, useEffect, useMemo, useState } from "react";
import { ApiError } from "../../../shared/api/problemDetail";
import {
  transactionsApi,
  type ListTransactionsApi,
} from "../api/transactionsApi";
import { DEFAULT_TRANSACTIONS_PAGE_SIZE } from "../model/transactionHistoryModel";
import type {
  ListTransactionsParams,
  TransactionPageResponse,
  TransactionType,
} from "../model/transactionSchemas";

const TRANSACTIONS_LOAD_ERROR_MESSAGE =
  "Não foi possível carregar as movimentações.";

export type TransactionsListStatus = "idle" | "loading" | "success" | "error";

export interface UseTransactionsListOptions {
  from?: string;
  to?: string;
  categoryId?: string;
  type?: TransactionType;
  page?: number;
  size?: number;
  enabled?: boolean;
  api?: ListTransactionsApi;
}

export interface UseTransactionsListResult {
  status: TransactionsListStatus;
  data: TransactionPageResponse | null;
  errorMessage: string | null;
  reload: () => void;
}

interface TransactionsListState {
  status: TransactionsListStatus;
  data: TransactionPageResponse | null;
  errorMessage: string | null;
  loadedKey: string | null;
}

function isAbortError(error: unknown): boolean {
  return error instanceof DOMException && error.name === "AbortError";
}

function mapListError(error: unknown): string {
  if (error instanceof ApiError && (error.status === 400 || error.status === 422)) {
    return error.detail || TRANSACTIONS_LOAD_ERROR_MESSAGE;
  }
  return TRANSACTIONS_LOAD_ERROR_MESSAGE;
}

export function useTransactionsList(
  options: UseTransactionsListOptions = {},
): UseTransactionsListResult {
  const {
    from,
    to,
    categoryId,
    type,
    page = 0,
    size = DEFAULT_TRANSACTIONS_PAGE_SIZE,
    enabled = true,
    api = transactionsApi,
  } = options;

  const queryParams = useMemo<ListTransactionsParams>(
    () => ({
      ...(from ? { from } : {}),
      ...(to ? { to } : {}),
      ...(categoryId ? { categoryId } : {}),
      ...(type ? { type } : {}),
      page,
      size,
    }),
    [from, to, categoryId, type, page, size],
  );

  const requestKey = useMemo(() => JSON.stringify(queryParams), [queryParams]);

  const [reloadCounter, setReloadCounter] = useState(0);
  const [state, setState] = useState<TransactionsListState>({
    status: enabled ? "loading" : "idle",
    data: null,
    errorMessage: null,
    loadedKey: null,
  });

  const reload = useCallback(() => {
    setReloadCounter((current) => current + 1);
  }, []);

  const listTransactions = api.listTransactions;

  useEffect(() => {
    if (!enabled) {
      return;
    }

    const controller = new AbortController();
    let isActive = true;

    setState({
      status: "loading",
      data: null,
      errorMessage: null,
      loadedKey: requestKey,
    });

    listTransactions(queryParams, controller.signal)
      .then((response) => {
        if (isActive) {
          setState({
            status: "success",
            data: response,
            errorMessage: null,
            loadedKey: requestKey,
          });
        }
      })
      .catch((error: unknown) => {
        if (isActive && !isAbortError(error)) {
          setState({
            status: "error",
            data: null,
            errorMessage: mapListError(error),
            loadedKey: requestKey,
          });
        }
      });

    return () => {
      isActive = false;
      controller.abort();
    };
  }, [listTransactions, enabled, queryParams, requestKey, reloadCounter]);

  if (!enabled) {
    return {
      status: "idle",
      data: null,
      errorMessage: null,
      reload,
    };
  }

  if (state.loadedKey !== requestKey) {
    return {
      status: "loading",
      data: null,
      errorMessage: null,
      reload,
    };
  }

  return {
    status: state.status,
    data: state.data,
    errorMessage: state.errorMessage,
    reload,
  };
}
