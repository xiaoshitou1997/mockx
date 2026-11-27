import { describe, expect, it } from "vitest";
import { setActiveLocale, translate, zhCNMessages } from "./i18n";

const placeholdersOf = (value: string) =>
  Array.from(value.matchAll(/\{(\w+)\}/g)).map((match) => match[1]);

describe("i18n zhCN 映射完整性（脚本式断言）", () => {
  it("词条量达到基线规模，且每个映射值非空", () => {
    const entries = Object.entries(zhCNMessages);
    expect(entries.length).toBeGreaterThan(100);
    for (const [key, value] of entries) {
      expect(value.trim(), `键「${key}」的中文映射为空`).not.toBe("");
    }
  });

  it("无占位符残留：译文中的 {参数} 必须在原文键中也存在", () => {
    for (const [key, value] of Object.entries(zhCNMessages)) {
      for (const name of placeholdersOf(value)) {
        expect(
          new RegExp(`\\{${name}\\}`).test(key),
          `译文「${value}」包含键「${key}」没有的占位符 {${name}}`,
        ).toBe(true);
      }
    }
  });

  it("无调试/兜底残留（undefined、[object、NaN）", () => {
    for (const [key, value] of Object.entries(zhCNMessages)) {
      expect(value, `键「${key}」的译文含调试残留`).not.toMatch(/undefined|\[object|NaN/);
    }
  });

  it("translate() 模块级入口在 React 之外可用（api.ts 拦截器依赖），随语言切换渲染中文", () => {
    setActiveLocale("zh-CN");
    expect(translate("Request failed")).toBe("请求失败");
    expect(translate("{count} running", { count: 3 })).toBe("3 个运行中");
    // 未知键原样返回（en 即键本身）
    expect(translate("No such key {x}", { x: 1 })).toBe("No such key 1");
    setActiveLocale("en");
    expect(translate("Request failed")).toBe("Request failed");
  });
});
