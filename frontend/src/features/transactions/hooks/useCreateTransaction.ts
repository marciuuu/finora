import { useCallback, useRef, useState } from "react";
import { ApiError, NetworkError } from "../../../shared/api/problemDetail";
import {
  transactionsApi,
  type CreateTransactionApi,
} from "../api/transactionsApi";
import type {
  CreateTransactionRequest,
  TransactionResponse,
} from "../model/transactionSchemas";

export const SAVE_FAILURE_MESSAGE =
  "Não foi possível salvar agora. Seus dados continuam preenchidos.";

export type SubmitErrorKind =
  | "validation"
  | "conflict"
  | "rate_limit"
  | "network";

export interface TransactionSubmitError {
  kind: SubmitErrorKind;
  message: string;
  fieldErrors: Readonly<Record<string, string>>;
  isRetryable: boolean;
}

export interface UseCreateTransactionOptions {
  api?: CreateTransactionApi;
  generateIdempotencyKey?: () => string;
}

function mapCreateTransactionError(error: unknown): TransactionSubmitError {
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

    if (error.status === 409) {
      return {
        kind: "conflict",
        message:
          "Esta movimentação já está sendo processada. Tente novamente em instantes.",
        fieldErrors: {},
        isRetryable: true,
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

interface PendingIdempotencyIntent {
  key: string;
  payloadFingerprint: string;
}

function serializePayloadFingerprint(payload: CreateTransactionRequest): string {
  return JSON.stringify({
    type: payload.type,
    amount: payload.amount,
    categoryId: payload.categoryId,
    occurredAt: payload.occurredAt,
    description: payload.description ?? null,
  });
}

function defaultGenerateIdempotencyKey(): string {
  return crypto.randomUUID();
}

export function useCreateTransaction(options: UseCreateTransactionOptions = {}) {
  const api = options.api ?? transactionsApi;
  const generateKey = options.generateIdempotencyKey ?? defaultGenerateIdempotencyKey;

  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<TransactionSubmitError | null>(null);
  const pendingIntentRef = useRef<PendingIdempotencyIntent | null>(null);
  const inFlightRef = useRef(false);

  const submit = useCallback(
    async (payload: CreateTransactionRequest): Promise<TransactionResponse | null> => {
      if (inFlightRef.current) {
        return null;
      }

      inFlightRef.current = true;
      setIsSubmitting(true);
      setSubmitError(null);

      const payloadFingerprint = serializePayloadFingerprint(payload);
      if (
        !pendingIntentRef.current ||
        pendingIntentRef.current.payloadFingerprint !== payloadFingerprint
      ) {
        pendingIntentRef.current = {
          key: generateKey(),
          payloadFingerprint,
        };
      }
      const key = pendingIntentRef.current.key;

      try {
        const created = await api.createTransaction(payload, key);
        pendingIntentRef.current = null;
        return created;
      } catch (error) {
        setSubmitError(mapCreateTransactionError(error));
        return null;
      } finally {
        inFlightRef.current = false;
        setIsSubmitting(false);
      }
    },
    [api, generateKey],
  );

  const resetError = useCallback(() => {
    setSubmitError(null);
  }, []);

  const resetIntent = useCallback(() => {
    pendingIntentRef.current = null;
    setSubmitError(null);
  }, []);

  return {
    isSubmitting,
    submitError,
    submit,
    resetError,
    resetIntent,
  };
}
