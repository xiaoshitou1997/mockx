import { useState } from "react";
import { useSearchParams } from "react-router-dom";

/**
 * 分页 ↔ URL 同步唯一出口（统一规范 §3.9，2026-12-22）：page/size 进查询串（默认值不写入），
 * 刷新/分享/浏览器回退不丢页。prefix 用于同页多个独立分页表（如详情页端点/场景两表用 ep/sp 区分）。
 */
export function useUrlPaging(prefix = "", defaults = { page: 1, size: 10 }) {
  const [searchParams, setSearchParams] = useSearchParams();
  const read = (key: string, fallback: number) => {
    const v = Number(searchParams.get(prefix + key));
    return Number.isInteger(v) && v > 0 ? v : fallback;
  };
  const [paging, setPagingState] = useState(() => ({ page: read("page", defaults.page), size: read("size", defaults.size) }));
  const setPaging = (next: { page: number; size: number }) => {
    setPagingState(next);
    const params = new URLSearchParams(searchParams);
    const apply = (key: string, value: number, fallback: number) => {
      if (value !== fallback) params.set(prefix + key, String(value));
      else params.delete(prefix + key);
    };
    apply("page", next.page, defaults.page);
    apply("size", next.size, defaults.size);
    setSearchParams(params, { replace: true });
  };
  return [paging, setPaging] as const;
}
