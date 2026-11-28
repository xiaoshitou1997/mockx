import { describe, expect, it, beforeEach } from "vitest";
import { renderHook, act } from "@testing-library/react";
import { useFormDraft } from "./useFormDraft";

/**
 * 表单草稿暂存的行为契约（ux-interaction-guide「表单校验与容错」）：
 * - 新建表单才暂存；编辑既有对象不覆盖草稿；
 * - 版本不匹配或过期草稿必须丢弃，不静默恢复；
 * - 提交成功后清草稿，恢复提示不再出现。
 */
describe("useFormDraft", () => {
  const KEY = "mockx.test-draft";

  beforeEach(() => {
    window.localStorage.clear();
  });

  it("编辑场景（enabled=false）不写入草稿", async () => {
    renderHook(() => useFormDraft({ key: KEY, value: { name: "a" }, enabled: false, debounceMs: 0 }));
    await new Promise((r) => setTimeout(r, 30));
    expect(window.localStorage.getItem(KEY)).toBeNull();
  });

  it("新建场景会写入带版本与时间戳的草稿", async () => {
    const { rerender } = renderHook(
      ({ value }) => useFormDraft({ key: KEY, value, enabled: true, debounceMs: 0 }),
      { initialProps: { value: { name: "" } } },
    );
    rerender({ value: { name: "draft-name" } });
    await new Promise((r) => setTimeout(r, 30));
    const raw = window.localStorage.getItem(KEY);
    expect(raw).toBeTruthy();
    const parsed = JSON.parse(raw as string);
    expect(parsed.schemaVersion).toBe(1);
    expect(parsed.value.name).toBe("draft-name");
    expect(typeof parsed.savedAt).toBe("number");
  });

  it("版本不匹配的草稿不恢复", () => {
    window.localStorage.setItem(KEY, JSON.stringify({ schemaVersion: 999, savedAt: Date.now(), value: { name: "old" } }));
    const { result } = renderHook(() => useFormDraft({ key: KEY, value: { name: "" }, enabled: true }));
    expect(result.current.restorable).toBeNull();
  });

  it("过期草稿被丢弃且被清除", () => {
    const old = Date.now() - 8 * 24 * 60 * 60 * 1000;
    window.localStorage.setItem(KEY, JSON.stringify({ schemaVersion: 1, savedAt: old, value: { name: "stale" } }));
    const { result } = renderHook(() => useFormDraft({ key: KEY, value: { name: "" }, enabled: true }));
    expect(result.current.restorable).toBeNull();
    expect(window.localStorage.getItem(KEY)).toBeNull();
  });

  it("有效草稿可恢复；accept 后提示消失；clear 彻底删除", async () => {
    window.localStorage.setItem(KEY, JSON.stringify({ schemaVersion: 1, savedAt: Date.now(), value: { name: "saved" } }));
    const { result } = renderHook(() => useFormDraft({ key: KEY, value: { name: "saved" }, enabled: true }));
    expect(result.current.restorable).toEqual({ name: "saved" });

    act(() => result.current.accept());
    expect(result.current.restorable).toBeNull();

    act(() => result.current.clear());
    expect(window.localStorage.getItem(KEY)).toBeNull();
  });
});
