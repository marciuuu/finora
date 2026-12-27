import { useCallback, useMemo, useState } from "react";
import {
  createInitialDraft,
  getTodaySaoPauloDate,
  isTransactionDraftDirty,
  transactionDraftSchema,
  type TransactionDraft,
  type TransactionType,
} from "../model/transactionSchemas";

export const TRANSACTION_DRAFT_STORAGE_KEY = "finora_transaction_draft_v1";

export interface UseTransactionDraftOptions {
  initialType?: TransactionType;
  todayDate?: string;
}

function readDraftFromStorage(fallback: TransactionDraft): TransactionDraft {
  try {
    const raw = window.sessionStorage.getItem(TRANSACTION_DRAFT_STORAGE_KEY);
    if (!raw) {
      return fallback;
    }
    const parsedJson: unknown = JSON.parse(raw);
    const parsedDraft = transactionDraftSchema.safeParse(parsedJson);
    return parsedDraft.success ? parsedDraft.data : fallback;
  } catch {
    return fallback;
  }
}

function writeDraftToStorage(draft: TransactionDraft): void {
  try {
    window.sessionStorage.setItem(TRANSACTION_DRAFT_STORAGE_KEY, JSON.stringify(draft));
  } catch {
    // Ignore storage quota or hardened browser restrictions.
  }
}

function removeDraftFromStorage(): void {
  try {
    window.sessionStorage.removeItem(TRANSACTION_DRAFT_STORAGE_KEY);
  } catch {
    // Ignore storage access restrictions.
  }
}

export function useTransactionDraft(options: UseTransactionDraftOptions = {}) {
  const initialType = options.initialType ?? "EXPENSE";
  const todayDate = options.todayDate ?? getTodaySaoPauloDate();

  const [draft, setDraft] = useState<TransactionDraft>(() =>
    readDraftFromStorage(createInitialDraft(initialType, todayDate)),
  );

  const updateField = useCallback(
    <K extends keyof TransactionDraft>(field: K, value: TransactionDraft[K]) => {
      setDraft((current) => {
        const next: TransactionDraft = { ...current, [field]: value };
        writeDraftToStorage(next);
        return next;
      });
    },
    [],
  );

  const setType = useCallback((nextType: TransactionType) => {
    setDraft((current) => {
      if (current.type === nextType) {
        return current;
      }
      const next: TransactionDraft = {
        ...current,
        type: nextType,
        categoryId: "",
      };
      writeDraftToStorage(next);
      return next;
    });
  }, []);

  const resetDraft = useCallback(() => {
    removeDraftFromStorage();
    setDraft(createInitialDraft(initialType, todayDate));
  }, [initialType, todayDate]);

  const isDirty = useMemo(
    () => isTransactionDraftDirty(draft, initialType, todayDate),
    [draft, initialType, todayDate],
  );

  return {
    draft,
    isDirty,
    todayDate,
    updateField,
    setType,
    resetDraft,
  };
}
