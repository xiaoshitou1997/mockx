import { useEffect } from "react";

/** 入口默认标题（产品名，与 index.html 保持一致；不参与 i18n）。 */
export const BASE_TITLE = "MockX";

/**
 * 路由级 document.title（2026-11 规范整改 D12）：
 * 每个路由页面传入当前页面名（i18n 词条），统一拼上产品名；不传时回落到入口默认标题。
 */
export function usePageTitle(title?: string) {
  useEffect(() => {
    document.title = title ? `${title} · MockX` : BASE_TITLE;
  }, [title]);
}
