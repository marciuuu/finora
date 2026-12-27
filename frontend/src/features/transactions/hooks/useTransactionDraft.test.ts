import { act, renderHook } from "@testing-library/react";
import { beforeEach, describe, expect, it } from "vitest";
import {
  TRANSACTION_DRAFT_STORAGE_KEY,
  useTransactionDraft,
} from "./useTransactionDraft";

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
