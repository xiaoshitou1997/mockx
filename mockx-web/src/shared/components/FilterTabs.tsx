import { Box, Stack, Tab, Tabs } from "@mui/material";
import { alpha, Theme } from "@mui/material/styles";

/**
 * 列表筛选 Tabs（pro order/invoice 列表实测形态，2026-12-12）：
 * Tabs 42 档 + 行内计数徽标（未选中 = 状态色 soft 底 16%/深色字，选中 = 墨色实底 + 纸面字）。
 * 计数来自后端 stats 端点（同一筛选条件去掉状态维度的分组计数），前端不做本地统计。
 */
export type FilterTabTone = "default" | "success" | "warning" | "error" | "info" | "neutral";

export interface FilterTabItem {
  value: string;
  label: string;
  count?: number;
  tone?: FilterTabTone;
}

const TONE = {
  default: { bg: (t: Theme) => alpha(t.palette.primary.main, 0.16), fg: (t: Theme) => t.palette.primary.dark },
  success: { bg: (t: Theme) => alpha(t.palette.success.main, 0.16), fg: (t: Theme) => t.palette.success.dark },
  warning: { bg: (t: Theme) => alpha(t.palette.warning.main, 0.16), fg: (t: Theme) => t.palette.warning.dark },
  error: { bg: (t: Theme) => alpha(t.palette.error.main, 0.16), fg: (t: Theme) => t.palette.error.dark },
  info: { bg: (t: Theme) => alpha(t.palette.info.main, 0.16), fg: (t: Theme) => t.palette.info.dark },
  neutral: { bg: (t: Theme) => alpha(t.palette.text.primary, 0.08), fg: (t: Theme) => t.palette.text.secondary },
} as const;

export function FilterTabs({ value, onChange, items, sx }: {
  value: string;
  onChange: (value: string) => void;
  items: FilterTabItem[];
  sx?: object;
}) {
  return <Tabs
    value={value}
    onChange={(_, next: string) => onChange(next)}
    sx={{
      minHeight: 42,
      "& .MuiTab-root": { height: 42, minHeight: 42, paddingTop: 0, paddingBottom: 0 },
      // Tab hover 反馈：色变（未选）+ 面底 action-hover 8%（选中项也要有——门禁 TestHoverFeedback 只认 bg/阴影变化）
      "& .MuiTab-root:hover": { backgroundColor: (t) => alpha(t.palette.text.primary, 0.08) },
      "& .MuiTab-root:not(.Mui-selected):hover": { color: "text.primary" },
      ...sx,
    }}
  >
    {items.map((item) => <Tab
      key={item.value || "all"}
      value={item.value}
      label={<Stack direction="row" spacing={1} alignItems="center">
        {item.label}
        {item.count !== undefined && <Box component="span" sx={{
          minWidth: 20, height: 20, px: 0.75, borderRadius: 1, display: "inline-flex",
          alignItems: "center", justifyContent: "center", fontSize: 12, fontWeight: 700, lineHeight: 1,
          ...(value === item.value
            ? { bgcolor: "text.primary", color: "background.paper" }
            : { bgcolor: TONE[item.tone ?? "neutral"].bg, color: TONE[item.tone ?? "neutral"].fg }),
        }}>{item.count}</Box>}
      </Stack>}
    />)}
  </Tabs>;
}
