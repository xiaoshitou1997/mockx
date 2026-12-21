import { useEffect } from "react";

/** 未保存离开守卫（HLD §6.12 族 4）：dirty 时拦截标签关闭/刷新。
 *  SPA 内路由切换守卫待迁移 data-router（useBlocker）后另议，当前只保浏览器级离开。 */
export function useUnsavedGuard(dirty: boolean) {
  useEffect(() => {
    if (!dirty) return;
    const handler = (e: BeforeUnloadEvent) => {
      e.preventDefault();
      e.returnValue = "";
    };
    window.addEventListener("beforeunload", handler);
    return () => window.removeEventListener("beforeunload", handler);
  }, [dirty]);
}
