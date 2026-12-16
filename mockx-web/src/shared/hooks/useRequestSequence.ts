import { useRef } from "react";

/**
 * 请求竞态防护（规范⑥状态）：连续触发加载/筛选时丢弃过期响应，防止旧结果覆盖新结果。
 * 用法：const seq = useRequestSequence(); const n = seq.begin();
 *       promise.then((d) => { if (!seq.isCurrent(n)) return; ... });
 * 此前该模式在 10 个文件手写重复（2026-12-16 收敛为本 hook）。
 */
export function useRequestSequence() {
  const ref = useRef(0);
  return {
    begin: () => ++ref.current,
    isCurrent: (seq: number) => seq === ref.current,
  };
}
