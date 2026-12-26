import "@testing-library/jest-dom/vitest";
import { expect } from "vitest";
import * as axeMatchers from "vitest-axe/matchers";

expect.extend(axeMatchers);

// jsdom does not implement canvas; axe-core probes getContext during ligature checks.
Object.defineProperty(HTMLCanvasElement.prototype, "getContext", {
  value: () => null,
});
