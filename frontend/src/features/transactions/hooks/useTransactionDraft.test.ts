import { act, renderHook } from "@testing-library/react";
import { beforeEach, describe, expect, it } from "vitest";
import {
  getEditTransactionDraftStorageKey,
  TRANSACTION_DRAFT_STORAGE_KEY,
  useEditTransactionDraft,
  useTransactionDraft,
} from "./useTransactionDraft";
import type { TransactionDraft } from "../model/transactionSchemas";

const TODAY = "2026-04-12";
const CATEGORY_ID = "550e8400-e29b-41d4-a716-446655440001";

describe("useTransactionDraft", () => {
  beforeEach(() => {
    window.sessionStorage.clear();
  });

  it("initializes with EXPENSE and todayDate and persists edits in sessionStorage", () => {
    const { result } = renderHook(() =>
      useTransactionDraft({ initialType: "EXPENSE", todayDate: TODAY }),
    );

    expect(result.current.draft).toEqual({
      type: "EXPENSE",
      amount: "",
      categoryId: "",
      occurredAt: TODAY,
      description: "",
    });
    expect(result.current.isDirty).toBe(false);

    act(() => {
      result.current.updateField("amount", "45,90");
      result.current.updateField("categoryId", CATEGORY_ID);
      result.current.updateField("description", "Almoço");
    });

    expect(result.current.isDirty).toBe(true);
    const persisted = JSON.parse(
      window.sessionStorage.getItem(TRANSACTION_DRAFT_STORAGE_KEY) ?? "{}",
    ) as Record<string, string>;
    expect(persisted.amount).toBe("45,90");
    expect(persisted.categoryId).toBe(CATEGORY_ID);
    expect(persisted.description).toBe("Almoço");
  });

  it("restores a previously persisted draft from sessionStorage on remount", () => {
    window.sessionStorage.setItem(
      TRANSACTION_DRAFT_STORAGE_KEY,
      JSON.stringify({
        type: "EXPENSE",
        amount: "89,50",
        categoryId: CATEGORY_ID,
        occurredAt: TODAY,
        description: "Supermercado",
      }),
    );

    const { result } = renderHook(() =>
      useTransactionDraft({ initialType: "EXPENSE", todayDate: TODAY }),
    );

    expect(result.current.draft.amount).toBe("89,50");
    expect(result.current.draft.description).toBe("Supermercado");
    expect(result.current.isDirty).toBe(true);
  });

  it("clears categoryId when switching transaction type and clears storage on resetDraft", () => {
    const { result } = renderHook(() =>
      useTransactionDraft({ initialType: "EXPENSE", todayDate: TODAY }),
    );

    act(() => {
      result.current.updateField("categoryId", CATEGORY_ID);
    });
    expect(result.current.draft.categoryId).toBe(CATEGORY_ID);

    act(() => {
      result.current.setType("INCOME");
    });
    expect(result.current.draft.type).toBe("INCOME");
    expect(result.current.draft.categoryId).toBe("");

    act(() => {
      result.current.resetDraft();
    });
    expect(window.sessionStorage.getItem(TRANSACTION_DRAFT_STORAGE_KEY)).toBeNull();
    expect(result.current.draft.type).toBe("EXPENSE");
    expect(result.current.isDirty).toBe(false);
  });

  it("falls back safely when sessionStorage contains corrupted JSON", () => {
    window.sessionStorage.setItem(TRANSACTION_DRAFT_STORAGE_KEY, "{broken-json");

    const { result } = renderHook(() =>
      useTransactionDraft({ initialType: "EXPENSE", todayDate: TODAY }),
    );

    expect(result.current.draft).toEqual({
      type: "EXPENSE",
      amount: "",
      categoryId: "",
      occurredAt: TODAY,
      description: "",
    });
  });

  it("falls back safely when sessionStorage contains an invalid draft schema", () => {
    window.sessionStorage.setItem(
      TRANSACTION_DRAFT_STORAGE_KEY,
      JSON.stringify({ type: "INVALID", amount: 123 }),
    );

    const { result } = renderHook(() =>
      useTransactionDraft({ initialType: "EXPENSE", todayDate: TODAY }),
    );

    expect(result.current.draft).toEqual({
      type: "EXPENSE",
      amount: "",
      categoryId: "",
      occurredAt: TODAY,
      description: "",
    });
  });

  it("keeps categoryId intact when setType is called with the already-selected type", () => {
    const { result } = renderHook(() =>
      useTransactionDraft({ initialType: "EXPENSE", todayDate: TODAY }),
    );

    act(() => {
      result.current.updateField("categoryId", CATEGORY_ID);
    });
    act(() => {
      result.current.setType("EXPENSE");
    });

    expect(result.current.draft.categoryId).toBe(CATEGORY_ID);
  });
});

describe("useEditTransactionDraft", () => {
  const TX_ID_A = "550e8400-e29b-41d4-a716-446655440010";
  const TX_ID_B = "550e8400-e29b-41d4-a716-446655440011";

  const BASELINE_A: TransactionDraft = {
    type: "EXPENSE",
    amount: "45,90",
    categoryId: CATEGORY_ID,
    occurredAt: TODAY,
    description: "Almoço",
  };

  const BASELINE_B: TransactionDraft = {
    type: "EXPENSE",
    amount: "80,00",
    categoryId: CATEGORY_ID,
    occurredAt: TODAY,
    description: "Transporte",
  };

  beforeEach(() => {
    window.sessionStorage.clear();
  });

  it("persists edit draft under isolated key per transaction ID and restores it on remount", () => {
    const keyA = getEditTransactionDraftStorageKey(TX_ID_A);
    expect(keyA).toBe(`finora:transaction-draft:edit:${TX_ID_A}`);

    const { result, unmount } = renderHook(() =>
      useEditTransactionDraft({ transactionId: TX_ID_A, baseline: BASELINE_A }),
    );

    expect(result.current.draft).toEqual(BASELINE_A);
    expect(result.current.isDirty).toBe(false);

    act(() => {
      result.current.updateField("amount", "59,90");
      result.current.updateField("description", "Almoço especial");
    });

    expect(result.current.isDirty).toBe(true);
    const stored = JSON.parse(
      window.sessionStorage.getItem(keyA) ?? "{}",
    ) as Record<string, string>;
    expect(stored.amount).toBe("59,90");
    expect(stored.description).toBe("Almoço especial");

    unmount();

    const remounted = renderHook(() =>
      useEditTransactionDraft({ transactionId: TX_ID_A, baseline: BASELINE_A }),
    );
    expect(remounted.result.current.draft?.amount).toBe("59,90");
    expect(remounted.result.current.draft?.description).toBe("Almoço especial");
    expect(remounted.result.current.isDirty).toBe(true);
  });

  it("isolates create draft and edit drafts across distinct transaction IDs", () => {
    const createDraftPayload = JSON.stringify({
      type: "EXPENSE",
      amount: "120,00",
      categoryId: CATEGORY_ID,
      occurredAt: TODAY,
      description: "Rascunho de criação",
    });
    window.sessionStorage.setItem(TRANSACTION_DRAFT_STORAGE_KEY, createDraftPayload);

    const hookA = renderHook(() =>
      useEditTransactionDraft({ transactionId: TX_ID_A, baseline: BASELINE_A }),
    );
    act(() => {
      hookA.result.current.updateField("amount", "99,90");
    });

    const hookB = renderHook(() =>
      useEditTransactionDraft({ transactionId: TX_ID_B, baseline: BASELINE_B }),
    );
    expect(hookB.result.current.draft).toEqual(BASELINE_B);
    expect(hookB.result.current.isDirty).toBe(false);

    act(() => {
      hookA.result.current.clearDraft();
    });

    expect(
      window.sessionStorage.getItem(getEditTransactionDraftStorageKey(TX_ID_A)),
    ).toBeNull();
    expect(window.sessionStorage.getItem(TRANSACTION_DRAFT_STORAGE_KEY)).toBe(
      createDraftPayload,
    );
  });

  it("removes storage entry when field is reverted to baseline and falls back safely on corrupted JSON", () => {
    const keyA = getEditTransactionDraftStorageKey(TX_ID_A);
    const { result } = renderHook(() =>
      useEditTransactionDraft({ transactionId: TX_ID_A, baseline: BASELINE_A }),
    );

    act(() => {
      result.current.updateField("amount", "75,00");
    });
    expect(window.sessionStorage.getItem(keyA)).not.toBeNull();

    act(() => {
      result.current.updateField("amount", "45,90");
    });
    expect(result.current.isDirty).toBe(false);
    expect(window.sessionStorage.getItem(keyA)).toBeNull();

    window.sessionStorage.setItem(keyA, "{corrupted");
    const restored = renderHook(() =>
      useEditTransactionDraft({ transactionId: TX_ID_A, baseline: BASELINE_A }),
    );
    expect(restored.result.current.draft).toEqual(BASELINE_A);

    window.sessionStorage.setItem(
      keyA,
      JSON.stringify({ type: "UNKNOWN", amount: 999 }),
    );
    const restoredInvalidSchema = renderHook(() =>
      useEditTransactionDraft({ transactionId: TX_ID_A, baseline: BASELINE_A }),
    );
    expect(restoredInvalidSchema.result.current.draft).toEqual(BASELINE_A);
  });

  it("handles setType transitions and dynamic transactionId switching without leaking state across IDs", () => {
    const keyA = getEditTransactionDraftStorageKey(TX_ID_A);
    const { result, rerender } = renderHook(
      ({
        transactionId,
        baseline,
      }: {
        transactionId: string | null;
        baseline: TransactionDraft | null;
      }) => useEditTransactionDraft({ transactionId, baseline }),
      {
        initialProps: {
          transactionId: TX_ID_A as string | null,
          baseline: BASELINE_A as TransactionDraft | null,
        },
      },
    );

    // Calling setType with same type keeps categoryId and stays clean
    act(() => {
      result.current.setType("EXPENSE");
    });
    expect(result.current.draft?.categoryId).toBe(CATEGORY_ID);
    expect(result.current.isDirty).toBe(false);

    // Switching to INCOME clears categoryId and persists isolated edit draft
    act(() => {
      result.current.setType("INCOME");
    });
    expect(result.current.draft?.type).toBe("INCOME");
    expect(result.current.draft?.categoryId).toBe("");
    expect(result.current.isDirty).toBe(true);
    expect(window.sessionStorage.getItem(keyA)).toContain("INCOME");

    // Switching active transaction to TX_B must immediately reflect BASELINE_B without leaking TX_A
    rerender({ transactionId: TX_ID_B, baseline: BASELINE_B });
    expect(result.current.draft).toEqual(BASELINE_B);
    expect(result.current.isDirty).toBe(false);

    // Switching back to TX_A restores its isolated persisted edit draft
    rerender({ transactionId: TX_ID_A, baseline: BASELINE_A });
    expect(result.current.draft?.type).toBe("INCOME");
    expect(result.current.draft?.categoryId).toBe("");
    expect(result.current.isDirty).toBe(true);

    // Closing edit modal (null) returns null draft and clean state
    rerender({ transactionId: null, baseline: null });
    expect(result.current.draft).toBeNull();
    expect(result.current.isDirty).toBe(false);
  });
});
