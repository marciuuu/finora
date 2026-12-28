import { useCallback, useRef, useState } from "react";
import { ApiError, NetworkError } from "../../../shared/api/problemDetail";
import {
  transactionsApi,
  type DeleteTransactionApi,
} from "../api/transactionsApi";

export const DELETE_FAILURE_MESSAGE =
  "Não foi possível excluir o lançamento. Tente novamente.";

export interface UseDeleteTransactionOptions {
  api?: DeleteTransactionApi;
}

function mapDeleteTransactionError(error: unknown): string {
  if (error instanceof NetworkError) {
    return DELETE_FAILURE_MESSAGE;
  }

  if (error instanceof ApiError) {
    if (error.status === 404) {
      return "Lançamento não encontrado ou já excluído.";
    }
    if (error.status === 429) {
      const waitHint = error.retryAfterSeconds
        ? ` Aguarde ${error.retryAfterSeconds}s e tente novamente.`
        : " Aguarde um instante e tente novamente.";
      return `Muitas tentativas seguidas.${waitHint}`;
    }
  }

  return DELETE_FAILURE_MESSAGE;
}

export function useDeleteTransaction(options: UseDeleteTransactionOptions = {}) {
  const api = options.api ?? transactionsApi;
  const [isDeleting, setIsDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);
  const inFlightRef = useRef(false);

  const remove = useCallback(
    async (id: string): Promise<boolean> => {
      if (inFlightRef.current) {
        return false;
      }

      inFlightRef.current = true;
      setIsDeleting(true);
      setDeleteError(null);

      try {
        await api.deleteTransaction(id);
        return true;
      } catch (error) {
        setDeleteError(mapDeleteTransactionError(error));
        return false;
      } finally {
        inFlightRef.current = false;
        setIsDeleting(false);
      }
    },
    [api],
  );

  const resetError = useCallback(() => {
    setDeleteError(null);
  }, []);

  return {
    isDeleting,
    deleteError,
    remove,
    resetError,
  };
}
