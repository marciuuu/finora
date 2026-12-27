import { act, renderHook, waitFor } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { NetworkError } from "../../../shared/api/problemDetail";
import type { DashboardApi } from "../api/dashboardApi";
import type { DashboardSummary } from "../model/dashboardSchemas";
import { useDashboardSummary } from "./useDashboardSummary";

const SAMPLE_SUMMARY: DashboardSummary = {
  month: "2026-04",
  currency: "BRL",
  totalIncome: "3200.00",
  totalExpense: "1450.50",
  balance: "1749.50",
  expensesByCategory: [
    {
      categoryId: "550e8400-e29b-41d4-a716-446655440001",
      categoryName: "Alimentação",
      iconKey: "utensils",
      total: "620.00",
      percentage: "42.74",
    },
  ],
};

const MARCH_SUMMARY: DashboardSummary = {
  month: "2026-03",
  currency: "BRL",
  totalIncome: "2500.00",
  totalExpense: "900.00",
  balance: "1600.00",
  expensesByCategory: [],
};

function createDeferred<T>() {
  let resolve!: (value: T) => void;
  let reject!: (reason?: unknown) => void;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

describe("useDashboardSummary", () => {
  it("transitions from loading to success with validated summary", async () => {
    const api: DashboardApi = {
      getSummary: vi.fn<DashboardApi["getSummary"]>(() => Promise.resolve(SAMPLE_SUMMARY)),
    };

    const { result } = renderHook(() => useDashboardSummary({ api }));

    expect(result.current.status).toBe("loading");
    expect(result.current.summary).toBeNull();

    await waitFor(() => {
      expect(result.current.status).toBe("success");
    });
    expect(result.current.summary).toEqual(SAMPLE_SUMMARY);
    expect(result.current.errorMessage).toBeNull();
  });

  it("handles errors gracefully and recovers on reload", async () => {
    let shouldFail = true;
    const getSummary = vi.fn<DashboardApi["getSummary"]>(() => {
      if (shouldFail) {
        return Promise.reject(new NetworkError());
      }
      return Promise.resolve(SAMPLE_SUMMARY);
    });
    const api: DashboardApi = { getSummary };

    const { result } = renderHook(() => useDashboardSummary({ api }));

    await waitFor(() => {
      expect(result.current.status).toBe("error");
    });
    expect(result.current.errorMessage).toBe("Não foi possível carregar o painel.");

    shouldFail = false;
    act(() => {
      result.current.reload();
    });

    await waitFor(() => {
      expect(result.current.status).toBe("success");
    });
    expect(result.current.summary).toEqual(SAMPLE_SUMMARY);
    expect(getSummary).toHaveBeenCalledTimes(2);
  });

  it("enters loading immediately on month change without exposing the previous month summary", async () => {
    const marchDeferred = createDeferred<DashboardSummary>();
    const getSummary = vi.fn<DashboardApi["getSummary"]>((month) => {
      if (month === "2026-03") {
        return marchDeferred.promise;
      }
      return Promise.resolve(SAMPLE_SUMMARY);
    });
    const api: DashboardApi = { getSummary };

    const snapshots: Array<{
      month: string | undefined;
      status: string;
      summary: DashboardSummary | null;
    }> = [];

    const { result, rerender } = renderHook(
      ({ month }: { month: string }) => {
        const value = useDashboardSummary({ api, month });
        snapshots.push({ month, status: value.status, summary: value.summary });
        return value;
      },
      { initialProps: { month: "2026-04" } },
    );

    await waitFor(() => {
      expect(result.current.status).toBe("success");
    });
    expect(result.current.summary?.month).toBe("2026-04");

    rerender({ month: "2026-03" });

    const marchSnapshots = snapshots.filter((entry) => entry.month === "2026-03");
    expect(marchSnapshots.length).toBeGreaterThan(0);
    for (const snapshot of marchSnapshots) {
      expect(snapshot.status).toBe("loading");
      expect(snapshot.summary).toBeNull();
    }

    act(() => {
      marchDeferred.resolve(MARCH_SUMMARY);
    });

    await waitFor(() => {
      expect(result.current.status).toBe("success");
    });
    expect(result.current.summary).toEqual(MARCH_SUMMARY);
  });

  it("ignores out-of-order delayed responses from a previous month", async () => {
    const aprilDeferred = createDeferred<DashboardSummary>();
    const marchDeferred = createDeferred<DashboardSummary>();
    const getSummary = vi.fn<DashboardApi["getSummary"]>((month) => {
      if (month === "2026-04") {
        return aprilDeferred.promise;
      }
      return marchDeferred.promise;
    });
    const api: DashboardApi = { getSummary };

    const { result, rerender } = renderHook(
      ({ month }: { month: string }) => useDashboardSummary({ api, month }),
      { initialProps: { month: "2026-04" } },
    );

    rerender({ month: "2026-03" });

    act(() => {
      marchDeferred.resolve(MARCH_SUMMARY);
    });

    await waitFor(() => {
      expect(result.current.status).toBe("success");
    });
    expect(result.current.summary).toEqual(MARCH_SUMMARY);

    act(() => {
      aprilDeferred.resolve(SAMPLE_SUMMARY);
    });
    await Promise.resolve();

    expect(result.current.status).toBe("success");
    expect(result.current.summary).toEqual(MARCH_SUMMARY);
  });

  it("ignores out-of-order delayed errors from a previous month", async () => {
    const aprilDeferred = createDeferred<DashboardSummary>();
    const marchDeferred = createDeferred<DashboardSummary>();
    const getSummary = vi.fn<DashboardApi["getSummary"]>((month) => {
      if (month === "2026-04") {
        return aprilDeferred.promise;
      }
      return marchDeferred.promise;
    });
    const api: DashboardApi = { getSummary };

    const { result, rerender } = renderHook(
      ({ month }: { month: string }) => useDashboardSummary({ api, month }),
      { initialProps: { month: "2026-04" } },
    );

    rerender({ month: "2026-03" });

    act(() => {
      marchDeferred.resolve(MARCH_SUMMARY);
    });

    await waitFor(() => {
      expect(result.current.status).toBe("success");
    });

    act(() => {
      aprilDeferred.reject(new NetworkError());
    });
    await Promise.resolve();

    expect(result.current.status).toBe("success");
    expect(result.current.summary).toEqual(MARCH_SUMMARY);
    expect(result.current.errorMessage).toBeNull();
  });

  it("aborts in-flight requests on unmount and month change without entering error state", async () => {
    const signals: Array<AbortSignal | undefined> = [];
    const getSummary = vi.fn<DashboardApi["getSummary"]>((_month, signal) => {
      signals.push(signal);
      return new Promise<DashboardSummary>((_resolve, reject) => {
        signal?.addEventListener("abort", () => {
          reject(new DOMException("Aborted", "AbortError"));
        });
      });
    });
    const api: DashboardApi = { getSummary };

    const { result, rerender, unmount } = renderHook(
      ({ month }: { month: string }) => useDashboardSummary({ api, month }),
      { initialProps: { month: "2026-04" } },
    );

    expect(signals[0]?.aborted).toBe(false);

    rerender({ month: "2026-03" });
    expect(signals[0]?.aborted).toBe(true);
    expect(signals[1]?.aborted).toBe(false);
    expect(result.current.status).toBe("loading");

    unmount();
    expect(signals[1]?.aborted).toBe(true);
    await Promise.resolve();
  });
});
