import { useCallback } from "react";
import { useSearchParams } from "react-router-dom";

/**
 * 管理台列表 URL 同步（骨架纪律 UI-DESIGN §5-2）：分页/筛选参数落 URL（replace 不污染历史），
 * 初始值从 URL 读、浏览器前进后退跟随。消费形态见 AdminUsersView/AdminWorkspacesView/AdminAuditView。
 */
export function usePageParams() {
  const [searchParams, setSearchParams] = useSearchParams();

  const get = (key: string, fallback: string) => searchParams.get(key) ?? fallback;

  const getNum = (key: string, fallback: number) => {
    const v = Number(searchParams.get(key));
    return Number.isFinite(v) && v > 0 ? v : fallback;
  };

  const set = useCallback(
    (entries: Record<string, string | number>) => {
      const next = new URLSearchParams(searchParams);
      for (const [k, v] of Object.entries(entries)) {
        const s = String(v);
        if (s === "") next.delete(k);
        else next.set(k, s);
      }
      if (next.toString() !== searchParams.toString()) setSearchParams(next, { replace: true });
    },
    [searchParams, setSearchParams],
  );

  return { searchParams, get, getNum, set };
}
