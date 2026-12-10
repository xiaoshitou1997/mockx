import type { CSSProperties, ReactNode } from "react";

import { styled, type SxProps, type Theme } from "@mui/material/styles";

import { chartClasses } from "./classes";

export type ChartLegendsProps = {
  labels: string[];
  colors: string[];
  /** 主数值：显示在标签下方（h6 档）；不传则图例只有标签。 */
  values?: string[];
  /** 副标签：以「标签 (副标签)」跟在标签后。 */
  sublabels?: string[];
  /** 逐项图标（如国旗、协议标）：给了就用图标代替圆点。 */
  icons?: ReactNode[];
  className?: string;
  sx?: SxProps<Theme>;
};

/**
 * 图例（移植自 minimal-ui-kit/material-kit-react (MIT) src/components/chart/components/chart-legends.tsx）。
 * 形态为付费版预览 2026-12-10 实测：12px 圆点、点与标签间距 6px、标签 13px/500、数值 18px/600（h6 档）。
 * 两个及以上系列的图例始终存在——读者不靠颜色也能对上系列；数值让读者不必悬停也能读到汇总。
 */
export function ChartLegends({ labels, colors, values, sublabels, icons, className, sx }: ChartLegendsProps) {
  const rootClass = className ? `${chartClasses.legends.root} ${className}` : chartClasses.legends.root;
  return (
    <ListRoot className={rootClass} sx={sx}>
      {labels.map((label, index) => (
        <ItemWrap key={label} className={chartClasses.legends.item.wrap} style={{ "--icon-color": colors[index] } as CSSProperties}>
          <ItemRoot className={chartClasses.legends.item.root}>
            {icons?.length ? (
              <ItemIcon className={chartClasses.legends.item.icon}>{icons[index]}</ItemIcon>
            ) : (
              <ItemDot className={chartClasses.legends.item.dot} />
            )}
            <ItemLabel className={chartClasses.legends.item.label}>
              {label}
              {sublabels?.[index] !== undefined ? ` (${sublabels[index]})` : ""}
            </ItemLabel>
          </ItemRoot>
          {values?.[index] !== undefined && <ItemValue className={chartClasses.legends.item.value}>{values[index]}</ItemValue>}
        </ItemWrap>
      ))}
    </ListRoot>
  );
}

const ListRoot = styled("ul")(({ theme }) => ({
  display: "flex",
  flexWrap: "wrap",
  gap: theme.spacing(2),
}));

const ItemWrap = styled("li")({
  display: "inline-flex",
  flexDirection: "column",
});

const ItemRoot = styled("div")(({ theme }) => ({
  gap: "6px",
  alignItems: "center",
  display: "inline-flex",
  justifyContent: "flex-start",
  fontSize: theme.typography.pxToRem(13),
  fontWeight: theme.typography.fontWeightMedium,
}));

const ItemIcon = styled("span")({
  display: "inline-flex",
  color: "var(--icon-color)",
  // 图标统一 20×20（同开源版写法：兼容 SSR 下 emotion 把 <style> 注入为首个子节点的情况）
  "& > :first-of-type:not(style):not(:first-of-type ~ *), & > style + *": { width: 20, height: 20 },
});

const ItemDot = styled("span")({
  width: "12px",
  height: "12px",
  flexShrink: 0,
  display: "flex",
  borderRadius: "50%",
  position: "relative",
  alignItems: "center",
  justifyContent: "center",
  color: "var(--icon-color)",
  backgroundColor: "currentColor",
});

const ItemLabel = styled("span")({ flexShrink: 0 });

const ItemValue = styled("span")(({ theme }) => ({
  ...theme.typography.h6,
  marginTop: theme.spacing(1),
}));
