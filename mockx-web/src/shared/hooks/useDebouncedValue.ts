import { useEffect, useRef, useState } from "react";

/**
 * 值防抖（规范 T-3）：远程搜索/重过滤场景用 300ms 档；
 * 本地小数据集（<500 条）即时过滤豁免，无需接线。
 */
export function useDebouncedValue<T>(value: T, delayMs = 300): T {
  const [debounced, setDebounced] = useState(value);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  useEffect(() => {
    if (timer.current !== undefined) clearTimeout(timer.current);
    timer.current = setTimeout(() => setDebounced(value), delayMs);
    return () => {
      if (timer.current !== undefined) clearTimeout(timer.current);
    };
  }, [value, delayMs]);
  return debounced;
}
