import { Tooltip, Typography } from "@mui/material";
import { ReactNode, useLayoutEffect, useRef, useState } from "react";

/**
 * 长文本单元格唯一出口（统一规范 §3.13，2026-12-22）：noWrap 截断 + 仅溢出时悬浮显示全文
 * （shadcn-admin long-text 同思路的溢出检测）。fixed 表格无需 maxWidth；自适应布局经 sx 传入。
 */
export function CellText({ children, sx, variant = "body2" }: {
  children: ReactNode;
  sx?: object;
  variant?: "body2" | "subtitle2" | "caption";
}) {
  const ref = useRef<HTMLSpanElement | null>(null);
  const [overflow, setOverflow] = useState(false);
  useLayoutEffect(() => {
    const node = ref.current;
    if (!node) return;
    const over = node.scrollWidth > node.offsetWidth + 1;
    setOverflow((cur) => (cur === over ? cur : over));
  }, [children]);
  return (
    <Tooltip title={children} disableHoverListener={!overflow} placement="top">
      <Typography component="span" variant={variant} ref={ref} noWrap sx={{ display: "block", ...sx }}>
        {children}
      </Typography>
    </Tooltip>
  );
}
