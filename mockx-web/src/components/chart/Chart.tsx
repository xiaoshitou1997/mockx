import { lazy, Suspense, type ComponentProps } from "react";
import { styled, type SxProps, type Theme } from "@mui/material/styles";
import type { Props as ApexProps } from "react-apexcharts";

import { varAlpha } from "../../theme";

import { chartClasses } from "./classes";
import { ChartLoading } from "./ChartLoading";
import type { ChartOptions } from "./useChart";

// apexcharts 体积大：按需加载成独立 chunk，加载期显示骨架
const LazyChart = lazy(() => import("react-apexcharts"));

export type ChartType = NonNullable<ApexProps["type"]>;

export type ChartProps = Omit<ComponentProps<"div">, "title"> & {
  type: ChartType;
  series: ApexProps["series"];
  /** 必须来自 useChart（图表门禁做静态检查），全站图表共享同一套基线。 */
  options: ChartOptions;
  /** 读屏说明：数据图必填——apexcharts 无障碍模式下键盘方向键逐点导航并播报，说明随图表一并朗读。 */
  description?: string;
  /** 装饰性图表（信息已由旁边的文字完整给出，如指标卡迷你图）：对读屏隐藏，不进键盘逐点导航。 */
  decorative?: boolean;
  sx?: SxProps<Theme>;
  slotProps?: { loading?: SxProps<Theme> };
};

/**
 * 图表唯一入口（结构移植自 minimal-ui-kit/material-kit-react (MIT) src/components/chart/chart.tsx）。
 * 页面不得直接使用 react-apexcharts——tooltip 皮肤、加载态与基线都在这里收口。
 */
export function Chart({ type, series, options, description, decorative = false, slotProps, sx, className, ...other }: ChartProps) {
  // 无障碍模式随图声明：装饰图关掉、数据图带上读屏说明（options 每次渲染都是新对象，图表包装层自行按内容比较）
  const accessibility = decorative ? { enabled: false } : description ? { enabled: true, description } : undefined;
  const merged = accessibility ? { ...options, chart: { ...options.chart, accessibility } } : options;
  return (
    <ChartRoot
      dir="ltr"
      aria-hidden={decorative || undefined}
      className={className ? `${chartClasses.root} ${className}` : chartClasses.root}
      sx={sx}
      {...other}
    >
      <Suspense fallback={<ChartLoading type={type} sx={slotProps?.loading} />}>
        <LazyChart type={type} series={series} options={merged} width="100%" height="100%" />
      </Suspense>
    </ChartRoot>
  );
}

const ChartRoot = styled("div")(({ theme }) => {
  // tooltip 皮肤（minimals 付费版预览 2026-12-10 实测）：背景色@90% + 背景模糊 6px、
  // 圆角与弹出层同档（10px）、dropdown 阴影、无边框、无内距；标题条 700 居中、text.secondary 字、neutral 底、
  // 内距 6px、下间距 4px；系列组内距 4px 12px、16×16 圆点位、点位与文字间距 8px。
  // 基线把 tooltip.theme 设成非 light/dark，apexcharts 的两套内置主题规则都不命中，外观只由这里决定。
  // apexcharts 6 自带样式在本皮肤之后注入，同特异性规则会被它压过，所以选择器多带一层类名。
  const tooltipSurface = {
    minWidth: "80px",
    padding: 0,
    border: 0,
    borderRadius: `${theme.shape.borderRadius * 1.25}px`,
    backdropFilter: "blur(6px)",
    color: theme.palette.text.primary,
    boxShadow: theme.customShadows.dropdown,
    backgroundColor: varAlpha(theme.palette.background.default, 0.9),
  };
  return {
    width: "100%",
    flexShrink: 0,
    position: "relative",
    borderRadius: theme.shape.borderRadius * 1.5,
    "& .apexcharts-tooltip, & .apexcharts-xaxistooltip": tooltipSurface,
    "& .apexcharts-tooltip.apexcharts-tooltip .apexcharts-tooltip-title": {
      padding: "6px",
      marginBottom: "4px",
      letterSpacing: 0,
      fontWeight: 700,
      textAlign: "center",
      color: theme.palette.text.secondary,
      backgroundColor: theme.palette.background.neutral,
    },
    "& .apexcharts-tooltip.apexcharts-tooltip .apexcharts-tooltip-series-group": {
      padding: "4px 12px",
      gap: 0,
    },
    "& .apexcharts-tooltip.apexcharts-tooltip .apexcharts-tooltip-marker": {
      width: 16,
      height: 16,
      marginRight: "8px",
    },
    "& .apexcharts-tooltip.apexcharts-tooltip .apexcharts-tooltip-marker svg": { width: 14.4, height: 14.4 },
    "& .apexcharts-legend": { padding: 0 },
    "& .apexcharts-legend-marker": { marginRight: "6px" },
    "& .apexcharts-legend-text": { marginLeft: 0, paddingLeft: 0, lineHeight: "18px" },
  };
});
