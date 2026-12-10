import { useTheme, type Theme } from "@mui/material/styles";
import type { Props as ApexProps } from "react-apexcharts";

import { varAlpha } from "../../theme";

export type ChartOptions = NonNullable<ApexProps["options"]>;

/**
 * 图表基线（移植自 minimal-ui-kit/material-kit-react (MIT) src/components/chart/use-chart.ts）。
 * 页面只写差异项：useChart({ ... }) 以基线为底深合并覆写，全站图表因此共享同一套
 * 网格（divider 色虚线）、轴标（text.disabled）、柱形（顶部 4px 圆角）、tooltip 机制与图例排版。
 * 基线中与 minimals 付费版预览有出入的数值，以 2026-12-10 的预览实测为准。
 */
export function useChart(options?: ChartOptions): ChartOptions {
  const theme = useTheme();
  return deepMerge(baseChartOptions(theme), options ?? {});
}

const isRecord = (value: unknown): value is Record<string, unknown> =>
  typeof value === "object" && value !== null && !Array.isArray(value);

/** 深合并：以基线为底叠加覆写；数组整体替换（页面给几个色就是几个色），undefined 不覆盖。 */
function deepMerge<T>(base: T, patch: T): T {
  if (patch === undefined) return base;
  if (Array.isArray(base) || Array.isArray(patch) || !isRecord(base) || !isRecord(patch)) return patch;
  const out: Record<string, unknown> = { ...base };
  for (const [key, value] of Object.entries(patch)) {
    if (value === undefined) continue;
    out[key] = key in out ? deepMerge(out[key], value) : value;
  }
  return out as T;
}

function baseChartOptions(theme: Theme): ChartOptions {
  // 环形图中心文案：标签用 subtitle2 档、数值用 h4 档
  const LABEL_TOTAL = {
    show: true,
    label: "Total",
    color: theme.palette.text.secondary,
    fontSize: theme.typography.subtitle2.fontSize as string,
    fontWeight: theme.typography.subtitle2.fontWeight,
  };
  const LABEL_VALUE = {
    offsetY: 8,
    color: theme.palette.text.primary,
    fontSize: theme.typography.h4.fontSize as string,
    fontWeight: theme.typography.h4.fontWeight,
  };

  return {
    chart: {
      toolbar: { show: false },
      zoom: { enabled: false },
      parentHeightOffset: 0,
      fontFamily: theme.typography.fontFamily,
      foreColor: theme.palette.text.disabled,
      animations: {
        enabled: true,
        speed: 360,
        animateGradually: { enabled: true, delay: 120 },
        dynamicAnimation: { enabled: true, speed: 360 },
      },
    },
    // 系列色板按固定顺序取用，不循环生成（图表语义上：matched=主色、未命中=警示色）
    colors: [
      theme.palette.primary.main,
      theme.palette.warning.main,
      theme.palette.info.main,
      theme.palette.error.main,
      theme.palette.success.main,
      theme.palette.warning.dark,
      theme.palette.success.darker ?? theme.palette.success.dark,
      theme.palette.info.dark,
      theme.palette.info.darker ?? theme.palette.info.dark,
    ],
    states: {
      hover: { filter: { type: "darken" } },
      active: { filter: { type: "darken" } },
    },
    fill: {
      opacity: 1,
      gradient: { type: "vertical", shadeIntensity: 0, opacityFrom: 0.4, opacityTo: 0, stops: [0, 100] },
    },
    dataLabels: { enabled: false },
    stroke: { width: 2.5, curve: "smooth", lineCap: "round" },
    grid: {
      strokeDashArray: 3,
      borderColor: theme.palette.divider,
      padding: { top: 0, right: 0, bottom: 0 },
      xaxis: { lines: { show: false } },
    },
    xaxis: { axisBorder: { show: false }, axisTicks: { show: false } },
    yaxis: { tickAmount: 5 },
    markers: { size: 0, strokeColors: theme.palette.background.paper },
    // theme 取非 light/dark 的值：apexcharts 只把它拼进类名（apexcharts-theme-<值>），
    // 两套内置主题规则因此都不命中，tooltip 外观完全交给 Chart 组件的皮肤（付费版预览实测类名为 apexcharts-theme-false）。
    // arrow：apexcharts 6 默认带指向箭头，付费版预览的 tooltip 无箭头
    tooltip: {
      theme: "false" as unknown as "light",
      fillSeriesColor: false,
      arrow: false,
      x: { show: true },
    },
    legend: {
      show: false,
      position: "top",
      fontWeight: 500,
      fontSize: "13px",
      horizontalAlign: "right",
      markers: { shape: "circle" },
      labels: { colors: theme.palette.text.primary },
      itemMargin: { horizontal: 8, vertical: 8 },
    },
    plotOptions: {
      bar: { borderRadius: 4, columnWidth: "48%", borderRadiusApplication: "end" },
      pie: { donut: { labels: { show: true, value: { ...LABEL_VALUE }, total: { ...LABEL_TOTAL } } } },
      radialBar: {
        hollow: { margin: -8, size: "100%" },
        track: { margin: -8, strokeWidth: "50%", background: varAlpha(theme.palette.grey[500], 0.16) },
        dataLabels: { value: { ...LABEL_VALUE }, total: { ...LABEL_TOTAL } },
      },
      radar: {
        polygons: {
          fill: { colors: ["transparent"] },
          strokeColors: theme.palette.divider,
          connectorColors: theme.palette.divider,
        },
      },
      polarArea: {
        rings: { strokeColor: theme.palette.divider },
        spokes: { connectorColors: theme.palette.divider },
      },
      heatmap: { distributed: true },
    },
    responsive: [
      { breakpoint: theme.breakpoints.values.sm, options: { plotOptions: { bar: { borderRadius: 3, columnWidth: "80%" } } } },
      { breakpoint: theme.breakpoints.values.md, options: { plotOptions: { bar: { columnWidth: "60%" } } } },
    ],
  };
}
