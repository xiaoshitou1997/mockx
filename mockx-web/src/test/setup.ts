import { afterEach } from "vitest";
import { cleanup } from "@testing-library/react";
import "@testing-library/jest-dom/vitest";

// vitest globals 关闭：显式注册 RTL 的 DOM 清理，避免用例间相互污染
afterEach(() => {
  cleanup();
});
