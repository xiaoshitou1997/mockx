import { Iconify } from "../../components/iconify";
import {
  Box, Breadcrumbs, Button, Card, Chip, Link, Paper, Stack, TableCell, TableRow,
  Typography, useTheme,
} from "@mui/material";
import type { Theme } from "@mui/material/styles";
import { ReactNode } from "react";
import { Link as RouterLink } from "react-router-dom";
import { useI18n } from "../../i18n";
import { FONT_DISPLAY } from "../../theme";
import { Chart, useChart } from "../../components/chart";
import { EmptyContent, TableEmptyRow } from "./EmptyContent";

export { EmptyContent, TableEmptyRow };

export type Translate = (key: string, params?: Record<string, string | number>) => string;

/**
 * 状态值 → i18n 词条键的唯一映射（2026-11 规范整改：与 ServerDetail 的 statusChip/statusLabel
 * 收敛为一处）。未知值原样返回，由调用方决定是否再过 t()。
 */
const STATUS_LABEL_KEYS: Record<string, string> = {
  RUNNING: "Running",
  STARTING: "Starting",
  STOPPED: "Stopped",
  ERROR: "Error",
  ENABLED: "Enabled",
  DISABLED: "Disabled",
};
export const statusLabel = (value: string | undefined): string => (value ? STATUS_LABEL_KEYS[value] || value : "");

export const status = (value: string | undefined, t: Translate) => (
  <Chip
    size="small"
    color={
      value === "RUNNING" || value === "ENABLED"
        ? "success"
        : value === "STARTING"
          ? "info"
        : value === "ERROR"
          ? "error"
          : "default"
    }
    label={t(statusLabel(value))}
  />
);

export const notify = <T,>(
  work: Promise<T>,
  done: (value: T) => void,
  notifyError: (message: string) => void,
  onError?: () => void,
) => work.then(done).catch((e) => {
  onError?.();
  notifyError(e instanceof Error ? e.message : String(e));
});

/** 指标卡迷你图数据：逐点数值（null = 该点无数据，迷你图留缺口，不画成 0）；format 供悬浮层显示该点数值。 */
export type MetricSpark = { data: (number | null)[]; format: (value: number) => string };

/** 指标卡趋势徽标（pro AppWidget 形态，2026-12-15 后端协同批）：rate=环比变化率（%），null=无基准（回退说明行，不硬造百分比）；
    inverted=指标语义反转（未命中与失败：上涨=坏=红色）。 */
export type MetricTrend = { rate: number | null; periodLabel: string; inverted?: boolean; ariaLabel?: string };

type MetricColor = "primary" | "secondary" | "info" | "warning";

/**
 * 指标卡（版式为 minimals 付费版预览 2026-12-10 实测）：标签 14/600、数值 Barlow 700（响应式 24/26/30/32）、
 * 徽标行（pro AppWidget：双箭头+粗体环比+灰周期文案）或说明行 14/400 灰字（行高 24）；右侧 60×40 柱状迷你图与整卡垂直居中。整卡可点时渲染为链接（键盘可达）。
 */
type MetricProps = {
  label: string;
  value: string | number;
  note?: string;
  color?: MetricColor;
  spark?: MetricSpark;
  trend?: MetricTrend;
  /** 整卡跳转目标——仪表盘指标的动作出口（看到数字之后去哪儿） */
  to?: string;
};

/** 指标数值字档（Barlow 700，响应式 24/26/30/32——付费版预览 2026-12-10 多视口实测）：
   * 仪表盘指标卡与详情页指标条共用同一档，数字语言全站一致。 */
export const metricValueSx = {
  fontFamily: FONT_DISPLAY,
  fontWeight: 700,
  lineHeight: 1.5,
  fontSize: { xs: 24, sm: 26, md: 30, lg: 32 },
} as const;

export function Metric({ label, value, note, color = "primary", spark, trend, to }: MetricProps) {
  const theme = useTheme();
  const sparkOptions = useChart({
    colors: [theme.palette[color].main],
    chart: { sparkline: { enabled: true } },
    // 迷你图柱：列宽 64%、顶角 1.5px、不描边（付费版预览实测：60×40 内 8 根柱、柱宽 4.8px、柱距 2.7px）
    stroke: { width: 0 },
    plotOptions: { bar: { columnWidth: "64%", borderRadius: 1.5 } },
    tooltip: { y: { formatter: (val: number) => (spark ? spark.format(val) : String(val)) } },
  });
  // 可点卡片 = 链接：去掉下划线，悬停用透明度反馈（同开源版 src/sections/product/product-cart-widget.tsx 的可点卡片）
  const linkCardSx = ({ transitions }: Theme) => ({
    p: 3,
    display: "flex",
    alignItems: "center",
    textDecoration: "none",
    transition: transitions.create("opacity"),
    "&:hover": { opacity: 0.72 },
  });
  const body = (
    <>
      <Box sx={{ flexGrow: 1, minWidth: 0 }}>
        <Box sx={{ typography: "subtitle2" }}>{label}</Box>
        <Box sx={{ ...metricValueSx, mt: 1.5, mb: 1 }}>{value}</Box>
        {/* 徽标行/说明行同占行位（行高 24：付费版预览多视口实测卡高 162/159/153/150，反推该行为 24，body2 默认 22）。
            徽标=pro AppWidget 形态：solar 双箭头 + 粗体百分比 + 灰周期文案；着色按语义好坏（inverted 卡红涨绿跌），
            rate 无基准（null）时回退说明行——不硬造百分比 */}
        {trend && trend.rate != null ? (
          <Box aria-label={trend.ariaLabel} sx={{ gap: 0.5, display: "flex", alignItems: "center" }}>
            <Box sx={{ display: "flex", alignItems: "center", color: (trend.rate >= 0) !== Boolean(trend.inverted) ? "success.main" : "error.main" }}>
              <Iconify size={18} icon={trend.rate >= 0 ? "solar:double-alt-arrow-up-bold-duotone" : "solar:double-alt-arrow-down-bold-duotone"} />
              <Box component="span" sx={{ ml: 0.5, typography: "subtitle2", fontWeight: "fontWeightBold" }}>
                {trend.rate >= 0 ? "+" : ""}{trend.rate.toFixed(1)}%
              </Box>
            </Box>
            <Box sx={{ typography: "body2", color: "text.secondary" }}>{trend.periodLabel}</Box>
          </Box>
        ) : note ? <Box sx={{ typography: "body2", lineHeight: 24 / 14, color: "text.secondary" }}>{note}</Box> : null}
      </Box>
      {spark && spark.data.length > 1 && (
        <Chart type="bar" decorative series={[{ data: spark.data as number[] }]} options={sparkOptions} sx={{ width: 60, height: 40 }} />
      )}
    </>
  );
  return to ? (
    <Card className="metric" component={RouterLink} to={to} sx={linkCardSx}>{body}</Card>
  ) : (
    <Card className="metric" sx={{ p: 3, display: "flex", alignItems: "center" }}>{body}</Card>
  );
}

export type BreadcrumbLink = {
  name: string;
  href?: string;
};

/**
 * 统一页面头部与面包屑导航（移植自 material-kit-react (MIT) custom-breadcrumbs 规范）：
 * 大标题 h4 (24px / 700) + 下方层级导航（圆点分割、可跳转上级、当前级为禁用灰色） + 右侧动作按钮区。
 */
export function CustomBreadcrumbs({
  heading,
  links,
  action,
  sx,
}: {
  heading: ReactNode;
  links?: BreadcrumbLink[];
  action?: ReactNode;
  sx?: object;
}) {
  return (
    <Stack
      direction={{ xs: "column", sm: "row" }}
      justifyContent="space-between"
      alignItems={{ xs: "flex-start", sm: "center" }}
      spacing={2}
      sx={{ mb: { xs: 2.5, md: 3 }, ...sx }}
    >
      <Box sx={{ flexGrow: 1, minWidth: 0 }}>
        <Typography variant="h4" sx={{ fontSize: 24, lineHeight: 36 / 24, fontWeight: 700, mb: links?.length ? 0.75 : 0 }}>
          {heading}
        </Typography>
        {Boolean(links?.length) && (
          <Breadcrumbs
            separator={<Box component="span" sx={{ width: 4, height: 4, borderRadius: "50%", bgcolor: "text.disabled", mx: 0.5 }} />}
            aria-label="breadcrumb"
            sx={{
              "& .MuiBreadcrumbs-ol": { flexWrap: "wrap" },
              typography: "body2",
            }}
          >
            {links!.map((link, idx) => {
              const isLast = idx === links!.length - 1;
              return isLast || !link.href ? (
                <Typography key={link.name} variant="body2" sx={{ color: "text.disabled", fontWeight: isLast ? 600 : 400 }}>
                  {link.name}
                </Typography>
              ) : (
                <Link
                  key={link.name}
                  component={RouterLink}
                  to={link.href}
                  underline="hover"
                  color="inherit"
                  sx={{
                    typography: "body2",
                    color: "text.secondary",
                    "&:hover": { color: "text.primary" },
                  }}
                >
                  {link.name}
                </Link>
              );
            })}
          </Breadcrumbs>
        )}
      </Box>
      {action && <Box className="page-actions">{action}</Box>}
    </Stack>
  );
}

export function Page({
  title,
  breadcrumbs,
  action,
  children,
}: {
  title: ReactNode;
  breadcrumbs?: BreadcrumbLink[];
  action?: ReactNode;
  children?: ReactNode;
}) {
  return (
    <>
      <CustomBreadcrumbs heading={title} links={breadcrumbs} action={action} />
      <Box className="page-content-fade">{children}</Box>
    </>
  );
}

/** 加载失败面板核心（统一规范 §3.5，2026-12-22）：页面级用 LoadError（带头部与面包屑），内嵌面板用 LoadErrorPanel。 */
export function LoadErrorPanel({ onRetry }: { onRetry: () => void }) {
  const { t } = useI18n();
  return (
    <Paper variant="outlined" className="state-panel">
      <Iconify icon="eva:alert-circle-outline" size={40} sx={{ color: "text.disabled", mb: 1 }} />
      <Typography variant="h6">{t("Unable to load this page.")}</Typography>
      <Typography variant="body2" color="text.secondary">{t("Try again in a moment.")}</Typography>
      <Button variant="outlined" sx={{ mt: 2 }} onClick={onRetry}>{t("Refresh")}</Button>
    </Paper>
  );
}

export function LoadError({ title, onRetry }: { title: string; onRetry: () => void }) {
  const { t } = useI18n();
  return <Page title={title} action={<Button onClick={onRetry}>{t("Refresh")}</Button>}>
    <LoadErrorPanel onRetry={onRetry} />
  </Page>;
}

export const dateTime = (value: string | undefined, locale: string) => value ? new Date(value).toLocaleString(locale) : "-";
/** 短时间格式（全站规范 §2.3）：今天 HH:mm；今年非今天 月日；跨年 年/月/日。精确时刻用 dateTime + Tooltip。 */
export const shortDateTime = (value: string | undefined, locale: string) => {
  if (!value) return "-";
  const d = new Date(value);
  const now = new Date();
  if (d.toDateString() === now.toDateString()) return d.toLocaleTimeString(locale, { hour: "2-digit", minute: "2-digit" });
  if (d.getFullYear() === now.getFullYear()) return d.toLocaleDateString(locale, { month: "short", day: "numeric" });
  return d.toLocaleDateString(locale, { year: "numeric", month: "numeric", day: "numeric" });
};
export const hitRate = (data?: { requests?: number; matchedRequests?: number }) => data?.requests ? Math.round(((data.matchedRequests ?? 0) * 10000) / data.requests) / 100 : 0;

export function MetricsStrip({ items }: { items: (string | number)[][] }) {
  return <Box className="metrics-strip">
    {items.map(([label, value]) => <Card className="metric-compact" key={String(label)}>
      <Box sx={{ typography: "subtitle2" }}>{label}</Box>
      <Box sx={{ ...metricValueSx, mt: 0.5 }}>{value}</Box>
    </Card>)}
  </Box>;
}

/** 兼容旧代码与测试的空行组件（内部接入统一矢量空态） */
export function EmptyRow({ columns, message }: { columns: number; message: string }) {
  return <TableEmptyRow columns={columns} message={message} />;
}
