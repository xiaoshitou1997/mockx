import { useEffect, useState } from "react";

const KEY = "mockx_dense";
const EVENT = "mockx_dense_change";
// 2026-12-14 全局化前各页散键清场（无历史包袱，不迁移）
const LEGACY_KEYS = [
  "mockx_users_dense",
  "mockx_keys_dense",
  "mockx_audit_dense",
  "mockx_requests_dense",
  "mockx_servers_dense",
];

let cached: boolean | null = null;

function read(): boolean {
  if (cached === null) {
    LEGACY_KEYS.forEach((k) => localStorage.removeItem(k));
    cached = localStorage.getItem(KEY) === "1";
  }
  return cached;
}

/**
 * 全局紧凑行开关（2026-12-14 用户定案：紧凑是全局配置，不是某页配置）。
 * 一次开关全站生效、跨页持久；页面表格与 PaginationFooter 共用同一实例（事件同步）。
 */
export function useGlobalDense(): [boolean, (next: boolean) => void] {
  const [dense, setDense] = useState(read);
  useEffect(() => {
    const sync = () => setDense(read());
    window.addEventListener(EVENT, sync);
    return () => window.removeEventListener(EVENT, sync);
  }, []);
  const apply = (next: boolean) => {
    cached = next;
    localStorage.setItem(KEY, next ? "1" : "0");
    window.dispatchEvent(new Event(EVENT));
  };
  return [dense, apply];
}
