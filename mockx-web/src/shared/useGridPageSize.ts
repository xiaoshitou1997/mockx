import { useEffect, useRef, useState } from "react";

/**
 * 卡片网格分页尺寸自适应：size = 列数 × rows。
 * 解决固定 size 与每行卡片数不匹配时末行大片留白的问题（ResizeObserver 实测列数）。
 *
 * 用回调 ref 而不是 useRef+空依赖 effect：列表首次渲染是骨架屏，网格节点在数据
 * 返回后才挂载，ref.current 为空时挂载的 effect 不会重跑（曾导致 size 恒为默认 12）。
 */
export function useGridPageSize(rows = 4) {
  const [node, setNode] = useState<HTMLDivElement | null>(null);
  const [size, setSize] = useState(12);
  const [cols, setCols] = useState(0);
  const lastCols = useRef(0);

  useEffect(() => {
    if (!node || typeof ResizeObserver === "undefined") return;
    const measure = () => {
      const next = getComputedStyle(node).gridTemplateColumns.split(" ").filter(Boolean).length;
      if (next > 0 && next !== lastCols.current) {
        lastCols.current = next;
        setCols(next);
        setSize(next * rows);
      }
    };
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(node);
    return () => observer.disconnect();
  }, [node, rows]);

  return { ref: setNode, size, cols };
}
