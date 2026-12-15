// テストの準備。jest-dom の判定（toBeInTheDocument など）を使えるようにする
import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterEach, vi } from "vitest";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  // テストごとに Cookie（XSRF-TOKEN）を消す
  document.cookie = "XSRF-TOKEN=; max-age=0";
});
