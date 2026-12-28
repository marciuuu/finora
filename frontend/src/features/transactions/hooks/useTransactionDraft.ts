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
export const TRANSACTION_EDIT_DRAFT_STORAGE_PREFIX =
  "finora:transaction-draft:edit:";

export function getEditTransactionDraftStorageKey(transactionId: string): string {
  return `${TRANSACTION_EDIT_DRAFT_STORAGE_PREFIX}${transactionId}`;
}

export interface UseTransactionDraftOptions {
  initialType?: TransactionType;
  todayDate?: string;
}

export interface UseEditTransactionDraftOptions {
  transactionId: string | null;
  baseline: TransactionDraft | null;
}

function readDraftFromStorage(
  storageKey: string,
  fallback: TransactionDraft,
): TransactionDraft {
  try {
    const raw = window.sessionStorage.getItem(storageKey);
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

function writeDraftToStorage(storageKey: string, draft: TransactionDraft): void {
  try {
    window.sessionStorage.setItem(storageKey, JSON.stringify(draft));
  } catch {
    // Ignore storage quota or hardened browser restrictions.
  }
}

function removeDraftFromStorage(storageKey: string): void {
  try {
    window.sessionStorage.removeItem(storageKey);
  } catch {
    // Ignore storage access restrictions.
  }
}

export function isEditTransactionDraftDirty(
  current: TransactionDraft,
  baseline: TransactionDraft,
): boolean {
  return (
    current.type !== baseline.type ||
    current.amount.trim() !== baseline.amount.trim() ||
    current.categoryId !== baseline.categoryId ||
    current.occurredAt !== baseline.occurredAt ||
    current.description.trim() !== baseline.description.trim()
  );
}

export function useTransactionDraft(options: UseTransactionDraftOptions = {}) {
  const initialType = options.initialType ?? "EXPENSE";
  const todayDate = options.todayDate ?? getTodaySaoPauloDate();

  const [draft, setDraft] = useState<TransactionDraft>(() =>
    readDraftFromStorage(
      TRANSACTION_DRAFT_STORAGE_KEY,
      createInitialDraft(initialType, todayDate),
    ),
  );

  const updateField = useCallback(
    <K extends keyof TransactionDraft>(field: K, value: TransactionDraft[K]) => {
      setDraft((current) => {
        const next: TransactionDraft = { ...current, [field]: value };
        writeDraftToStorage(TRANSACTION_DRAFT_STORAGE_KEY, next);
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
      writeDraftToStorage(TRANSACTION_DRAFT_STORAGE_KEY, next);
      return next;
    });
  }, []);

  const resetDraft = useCallback(() => {
    removeDraftFromStorage(TRANSACTION_DRAFT_STORAGE_KEY);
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

interface EditDraftState {
  transactionId: string | null;
  draft: TransactionDraft | null;
}

export function useEditTransactionDraft({
  transactionId,
  baseline,
}: UseEditTransactionDraftOptions) {
  const storageKey = transactionId
    ? getEditTransactionDraftStorageKey(transactionId)
    : null;

  const [state, setState] = useState<EditDraftState>(() => {
    if (!transactionId || !baseline || !storageKey) {
      return { transactionId: null, draft: null };
    }
    return {
      transactionId,
      draft: readDraftFromStorage(storageKey, baseline),
    };
  });

  const activeDraft = useMemo<TransactionDraft | null>(() => {
    if (!transactionId || !baseline || !storageKey) {
      return null;
    }
    if (state.transactionId === transactionId && state.draft) {
      return state.draft;
    }
    return readDraftFromStorage(storageKey, baseline);
  }, [baseline, state.draft, state.transactionId, storageKey, transactionId]);

  const updateField = useCallback(
    <K extends keyof TransactionDraft>(field: K, value: TransactionDraft[K]) => {
      if (!transactionId || !baseline || !storageKey) {
        return;
      }
      setState((current) => {
        const baseDraft =
          current.transactionId === transactionId && current.draft
            ? current.draft
            : readDraftFromStorage(storageKey, baseline);
        const next: TransactionDraft = { ...baseDraft, [field]: value };
        if (isEditTransactionDraftDirty(next, baseline)) {
          writeDraftToStorage(storageKey, next);
        } else {
          removeDraftFromStorage(storageKey);
        }
        return { transactionId, draft: next };
      });
    },
    [baseline, storageKey, transactionId],
  );

  const setType = useCallback(
    (nextType: TransactionType) => {
      if (!transactionId || !baseline || !storageKey) {
        return;
      }
      setState((current) => {
        const baseDraft =
          current.transactionId === transactionId && current.draft
            ? current.draft
            : readDraftFromStorage(storageKey, baseline);
        if (baseDraft.type === nextType) {
          return { transactionId, draft: baseDraft };
        }
        const next: TransactionDraft = {
          ...baseDraft,
          type: nextType,
          categoryId: "",
        };
        if (isEditTransactionDraftDirty(next, baseline)) {
          writeDraftToStorage(storageKey, next);
        } else {
          removeDraftFromStorage(storageKey);
        }
        return { transactionId, draft: next };
      });
    },
    [baseline, storageKey, transactionId],
  );

  const clearDraft = useCallback(() => {
    if (storageKey) {
      removeDraftFromStorage(storageKey);
    }
    setState({ transactionId: null, draft: null });
  }, [storageKey]);

  const isDirty = useMemo(() => {
    if (!activeDraft || !baseline) {
      return false;
    }
    return isEditTransactionDraftDirty(activeDraft, baseline);
  }, [activeDraft, baseline]);

  return {
    draft: activeDraft,
    isDirty,
    updateField,
    setType,
    clearDraft,
  };
}
