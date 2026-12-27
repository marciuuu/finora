import "@testing-library/jest-dom/vitest";
import { expect } from "vitest";
import * as axeMatchers from "vitest-axe/matchers";

expect.extend(axeMatchers);

// jsdom does not implement canvas; axe-core probes getContext during ligature checks.
Object.defineProperty(HTMLCanvasElement.prototype, "getContext", {
  value: () => null,
});

function createMemoryStorage(): Storage {
  const store = new Map<string, string>();
  return {
    get length(): number {
      return store.size;
    },
    clear(): void {
      store.clear();
    },
    getItem(key: string): string | null {
      return store.get(key) ?? null;
    },
    key(index: number): string | null {
      return Array.from(store.keys())[index] ?? null;
    },
    removeItem(key: string): void {
      store.delete(key);
    },
    setItem(key: string, value: string): void {
      store.set(key, value);
    },
  };
}

function hasValidStorage(name: "localStorage" | "sessionStorage"): boolean {
  try {
    const storage: unknown = Reflect.get(globalThis, name);
    return (
      typeof storage === "object" &&
      storage !== null &&
      typeof Reflect.get(storage, "clear") === "function"
    );
  } catch {
    return false;
  }
}

if (!hasValidStorage("localStorage")) {
  const memoryLocalStorage = createMemoryStorage();
  Object.defineProperty(globalThis, "localStorage", {
    value: memoryLocalStorage,
    configurable: true,
    writable: true,
  });
  Object.defineProperty(window, "localStorage", {
    value: memoryLocalStorage,
    configurable: true,
    writable: true,
  });
}

if (!hasValidStorage("sessionStorage")) {
  const memorySessionStorage = createMemoryStorage();
  Object.defineProperty(globalThis, "sessionStorage", {
    value: memorySessionStorage,
    configurable: true,
    writable: true,
  });
  Object.defineProperty(window, "sessionStorage", {
    value: memorySessionStorage,
    configurable: true,
    writable: true,
  });
}
