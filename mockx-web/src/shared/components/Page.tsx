import { ErrorOutlineOutlined, InboxOutlined } from "@mui/icons-material";
import { Box, Button, Chip, Paper, Stack, TableCell, TableRow, Typography } from "@mui/material";
import { Sparkline } from "../../components/Minimal";
import { ReactNode } from "react";
import { useI18n } from "../../i18n";
import { varAlpha, type Theme } from "../../theme";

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
const SPARK_COLORS: Record<string, string> = {
  primary: "#007B55", secondary: "#5119B7", info: "#006C9C", warning: "#B76E00",
};

/** minimals.cc 指标卡版式：白卡 + 顶部标题 + 大数字 + 右下迷你图 + 彩色图标块。 */
type MetricProps = {
  label: string;
  value: string | number;
  note?: string;
  icon?: React.ReactNode;
  color?: "primary" | "secondary" | "info" | "warning";
  spark?: number[];
  /** 点击整卡跳转（仪表盘指标的动作出口） */
  onClick?: () => void;
};

export function Metric({ label, value, note, icon, color = "primary", spark, onClick }: MetricProps) {
  return (
    <Paper
      className="metric"
      onClick={onClick}
      sx={(theme: Theme) => {
        return {
          ...(onClick ? { cursor: "pointer" } : {}),
          p: 3, position: "relative", overflow: "hidden", display: "block",
          border: `1px solid ${varAlpha(theme.palette.grey[500], 0.16)}`,
          boxShadow: "none !important", borderRadius: 4,
          bgcolor: "background.paper",
        };
      }}
    >
      <Box
        aria-hidden="true"
        sx={(theme: Theme) => {
          const key = ["primary", "secondary", "warning", "info"].includes(color) ? color : "primary";
          const tone = (name: string) => ((theme.palette as unknown as Record<string, Record<string, string>>)[key] || theme.palette.primary)[name] || theme.palette.primary.main;
          return {
            width: 40, height: 40, mb: 3, display: "grid", placeItems: "center", borderRadius: 2,
            color: tone("dark"), bgcolor: `${tone("main")}1F`,
          };
        }}
      >
        {icon}
      </Box>
      <Box sx={{ mb: 1, typography: "subtitle2", color: "text.primary" }}>{label}</Box>
      <Box sx={{ display: "flex", alignItems: "flex-end", justifyContent: "space-between", gap: 1 }}>
        <Box sx={{ minWidth: 0 }}>
          <Box sx={{ typography: "h4", fontSize: "2rem", fontWeight: 700, color: "text.primary" }}>{value}</Box>
          {note ? <Box sx={{ typography: "caption", mt: 0.5, color: "text.secondary" }}>{note}</Box> : null}
        </Box>
        {spark && spark.length > 1 && (
          <Sparkline data={spark} color={SPARK_COLORS[color] || "#007B55"} width={84} height={56} />
        )}
      </Box>
    </Paper>
  );
}
export function Page({ title, action, children }: { title: ReactNode; action?: ReactNode; children?: ReactNode }) {
  return (
    <>
      <Stack
        direction={{ xs: "column", sm: "row" }}
        justifyContent="space-between"
        alignItems={{ xs: "flex-start", sm: "center" }}
        mb={3}
      >
        <Box><Typography variant="h4" sx={{ fontSize: 24, lineHeight: 36 / 24, fontWeight: 700 }}>{title}</Typography></Box>
        {action && <Box className="page-actions">{action}</Box>}
      </Stack>
      {children}
    </>
  );
}
export function LoadError({ title, onRetry }: { title: string; onRetry: () => void }) {
  const { t } = useI18n();
  return <Page title={title} action={<Button onClick={onRetry}>{t("Refresh")}</Button>}>
    <Paper variant="outlined" className="state-panel">
      <ErrorOutlineOutlined sx={{ fontSize: 40, color: "text.disabled", mb: 1 }} />
      <Typography variant="h6">{t("Unable to load this page.")}</Typography>
      <Typography variant="body2" color="text.secondary">{t("Try again in a moment.")}</Typography>
      <Button variant="outlined" sx={{ mt: 2 }} onClick={onRetry}>{t("Refresh")}</Button>
    </Paper>
  </Page>;
}
export const dateTime = (value: string | undefined, locale: string) => value ? new Date(value).toLocaleString(locale) : "-";
export const hitRate = (data?: { requests?: number; matchedRequests?: number }) => data?.requests ? Math.round(((data.matchedRequests ?? 0) * 10000) / data.requests) / 100 : 0;
export function MetricsStrip({ items }: { items: (string | number)[][] }) {
  return <Box className="metrics-strip">
    {items.map(([label, value]) => <Paper variant="outlined" className="metric-compact" key={String(label)}>
      <Typography variant="caption" color="text.secondary">{label}</Typography>
      <Typography variant="h6">{value}</Typography>
    </Paper>)}
  </Box>;
}
export function EmptyRow({ columns, message }: { columns: number; message: string }) {
  const { t } = useI18n();
  return <TableRow><TableCell colSpan={columns}><Box className="table-empty"><InboxOutlined sx={{ fontSize: 36, color: "text.disabled", mb: 0.5 }} /><Typography variant="subtitle2">{t("Nothing here yet")}</Typography><Typography variant="body2" color="text.secondary">{message}</Typography></Box></TableCell></TableRow>;
}
