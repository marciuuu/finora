import { useCallback, useRef, useState } from "react";
import { ApiError, NetworkError } from "../../../shared/api/problemDetail";
import {
  transactionsApi,
  type UpdateTransactionApi,
} from "../api/transactionsApi";
import type {
  TransactionResponse,
  UpdateTransactionRequest,
} from "../model/transactionSchemas";
import {
  SAVE_FAILURE_MESSAGE,
  type TransactionSubmitError,
} from "./useCreateTransaction";

export interface UseUpdateTransactionOptions {
  api?: UpdateTransactionApi;
}

function mapUpdateTransactionError(error: unknown): TransactionSubmitError {
  if (error instanceof NetworkError) {
    return {
      kind: "network",
      message: SAVE_FAILURE_MESSAGE,
      fieldErrors: {},
      isRetryable: true,
    };
  }

  if (error instanceof ApiError) {
    if (error.status === 400 || error.status === 422) {
      return {
        kind: "validation",
        message: error.detail || "Verifique os campos destacados.",
        fieldErrors: error.fieldErrors,
        isRetryable: false,
      };
    }

    if (error.status === 404) {
      return {
        kind: "validation",
        message: "Lançamento não encontrado ou já excluído.",
        fieldErrors: {},
        isRetryable: false,
      };
    }

    if (error.status === 429) {
      const waitHint = error.retryAfterSeconds
        ? ` Aguarde ${error.retryAfterSeconds}s e tente novamente.`
        : " Aguarde um instante e tente novamente.";
      return {
        kind: "rate_limit",
        message: `Muitas tentativas seguidas.${waitHint}`,
        fieldErrors: {},
        isRetryable: true,
      };
    }
  }

  return {
    kind: "network",
    message: SAVE_FAILURE_MESSAGE,
    fieldErrors: {},
    isRetryable: true,
  };
}

export function useUpdateTransaction(options: UseUpdateTransactionOptions = {}) {
  const api = options.api ?? transactionsApi;
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<TransactionSubmitError | null>(null);
  const inFlightRef = useRef(false);

  const update = useCallback(
    async (
      id: string,
      payload: UpdateTransactionRequest,
    ): Promise<TransactionResponse | null> => {
      if (inFlightRef.current) {
        return null;
      }

      inFlightRef.current = true;
      setIsSubmitting(true);
      setSubmitError(null);

      try {
        return await api.updateTransaction(id, payload);
      } catch (error) {
        setSubmitError(mapUpdateTransactionError(error));
        return null;
      } finally {
        inFlightRef.current = false;
        setIsSubmitting(false);
      }
    },
    [api],
  );

  const resetError = useCallback(() => {
    setSubmitError(null);
  }, []);

  return {
    isSubmitting,
    submitError,
    update,
    resetError,
  };
}
