import { ErrorOutlineOutlined, InboxOutlined } from "@mui/icons-material";
import { Box, Button, Chip, Paper, Stack, TableCell, TableRow, Typography } from "@mui/material";
import { Sparkline } from "../../components/Minimal";
import { ReactNode } from "react";
import { useI18n } from "../../i18n";
import { varAlpha } from "../../theme";

export type Translate = (key: string, params?: Record<string, string | number>) => string;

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
    label={
      (
        {
           RUNNING: t("Running"),
           STARTING: t("Starting"),
           STOPPED: t("Stopped"),
          ERROR: t("Error"),
          ENABLED: t("Enabled"),
          DISABLED: t("Disabled"),
        } as any
      )[value || ""] || value
    }
  />
);
export const notify = (
  work: Promise<any>,
  done: (value: any) => void,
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
export function Metric({ label, value, note, icon, color = "primary", spark }: any) {
  return (
    <Paper
      className="metric"
      sx={(theme: any) => {
        const key = ["primary", "secondary", "warning", "info"].includes(color) ? color : "primary";
        return {
          p: 3, position: "relative", overflow: "hidden", display: "block",
          border: `1px solid ${varAlpha(theme.palette.grey[500], 0.16)}`,
          boxShadow: "none !important", borderRadius: 4,
          bgcolor: "background.paper",
        };
      }}
    >
      <Box
        aria-hidden="true"
        sx={(theme: any) => {
          const key = ["primary", "secondary", "warning", "info"].includes(color) ? color : "primary";
          const tone = (name: string) => (theme.palette[key] || theme.palette.primary)[name] || theme.palette.primary.main;
          return {
            width: 48, height: 48, mb: 3, display: "grid", placeItems: "center", borderRadius: 2,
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
export function Page({ title, action, children }: any) {
  return (
    <>
      <Stack
        direction={{ xs: "column", sm: "row" }}
        justifyContent="space-between"
        alignItems={{ xs: "flex-start", sm: "center" }}
        mb={3}
      >
        <Box><Typography variant="h4">{title}</Typography></Box>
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
const hitRate = (data: any) => data?.requests ? Math.round(((data.matchedRequests ?? 0) * 10000) / data.requests) / 100 : 0;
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
