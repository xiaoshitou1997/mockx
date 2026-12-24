import { Tooltip, Typography } from "@mui/material";
import { ReactNode, useLayoutEffect, useRef, useState } from "react";

/**
 * 自由文本位长文本唯一出口（边界规范 §三，2026-12-23）：非表格场景（头部按钮、欢迎语、
 * 列表项、菜单项等）的动态文本统一「容器内省略 + 仅溢出时悬浮显示全文」。
 * 与 CellText（§3.13 表格单元格）同机制不同宿主：自由文本位需要 minWidth:0 参与弹性布局，
 * 表格单元格由列宽约束。页面只给容器宽度/层级参数，截断与提示由本组件承载（P1 统一）。
 */
export function EllipsisText({ children, sx, component = "span", variant }: {
  children: ReactNode;
  sx?: object;
  component?: "span" | "div";
  /** Typography variant（h6/subtitle2/body2 等），缺省 body2 */
  variant?: "h4" | "h5" | "h6" | "subtitle1" | "subtitle2" | "body2" | "body1" | "caption";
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
      <Typography
        component={component}
        variant={variant ?? "body2"}
        ref={ref}
        noWrap
        sx={{ display: "block", minWidth: 0, ...sx } as object}
      >
        {children}
      </Typography>
    </Tooltip>
  );
}
