import { describe, expect, it } from "vitest";
import usedIcons from "./used-icons.json";

// 守门：源码引用的每个图标必须已在按需子集注册，防新增图标静默空白。
// used-icons.json 由 scripts/gen-used-icons.mjs 生成（npm run build 自动重跑）。
const sources = import.meta.glob("/src/**/*.{ts,tsx,js,jsx,css}", {
  query: "?raw",
  eager: true,
}) as Record<string, { default: string }>;

describe("iconify 按需子集覆盖", () => {
  it("源码引用的图标全部已注册", () => {
    const referenced = new Set<string>();
    for (const [, mod] of Object.entries(sources)) {
      for (const m of mod.default.matchAll(/["']((?:eva|solar):[a-z0-9-]+)["']/g)) {
        referenced.add(m[1]);
      }
    }
    const registered = new Set<string>();
    for (const [prefix, col] of Object.entries(
      usedIcons as Record<string, { icons: Record<string, unknown> }>,
    )) {
      for (const name of Object.keys(col.icons)) registered.add(prefix + ":" + name);
    }
    const missing = [...referenced].filter((n) => !registered.has(n));
    expect(missing).toEqual([]);
  });
});
