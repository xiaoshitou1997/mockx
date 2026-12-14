import { Box, Stack, Tab, Tabs } from "@mui/material";
import { alpha, Theme } from "@mui/material/styles";

/**
 * 列表筛选 Tabs（100% 对齐 pro：ref-userlist / ref-order-list 实测形态）：
 * - 选中 = 墨色 600 文字 + 墨色 2px 下划线指示条（无实底胶囊）；未选 = 灰 600；hover = 惰性（pro 2026-12-14 实测无底色不变色）
 * - 计数徽标三态（2026-12-12 pro 运行态实测二次定案：点选非 All Tab 实拍）：
 *   ①All（default/neutral tone）= **恒墨色实底白字**（暗色反白），与选中无关——此前「灰 soft」有误；
 *   ②状态 tone：未选中 = soft（tone@16% + 深字），**选中 = 实底（tone.main + contrastText）**——此前「恒 soft」有误；
 *   ③徽标高 22 / 圆角 6 / 12px 700，每个 Tab 恒显示（计数缺键按 0）
 * - 计数来自后端 stats 端点（同一筛选条件去掉状态维度的分组计数），前端不做本地统计
 */
export type FilterTabTone = "default" | "success" | "warning" | "error" | "info" | "neutral";

export interface FilterTabItem {
  value: string;
  label: string;
  count?: number;
  tone?: FilterTabTone;
}

type PaletteTone = "success" | "warning" | "error" | "info";
// 墨色实底徽标仅 All 专属（default）；neutral 是灰态（Disabled 等）：未选灰 soft、选中灰实底
const INK_TONES = new Set<FilterTabTone>(["default"]);

/** All 徽标 = 墨色实底（浅色 grey-800/白字；暗色反白/grey-800），与选中无关。 */
const inkBadge = (t: Theme) => (t.palette.mode === "dark"
  ? { bgcolor: "#FFFFFF", color: t.palette.grey[800] }
  : { bgcolor: t.palette.grey[800], color: "#FFFFFF" });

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
      // pro 指示条 = 墨色（暗色白），主题层已统一；此处兜底双保险
      "& .MuiTabs-indicator": { backgroundColor: (t) => (t.palette.mode === "dark" ? "#FFFFFF" : t.palette.grey[800]) },
      "& .MuiTab-root": { height: 42, minHeight: 42, paddingTop: 0, paddingBottom: 0, px: 1.25, color: "text.secondary" },
      // hover 惰性（2026-12-14 pro 实测复核：hover 无底色、颜色不变保持灰；12-12 旧记录系误测已作废）
      "& .MuiTab-root:hover": { backgroundColor: "transparent", color: "text.secondary" },
      "& .MuiTab-root.Mui-selected": { color: "text.primary", fontWeight: 600 },
      ...sx,
    }}
  >
    {items.map((item) => {
      const toneKey = item.tone ?? "neutral";
      const inkSolid = INK_TONES.has(toneKey);
      const selected = value === item.value;
      return <Tab
      key={item.value || "all"}
      value={item.value}
      label={<Stack direction="row" spacing={1} useFlexGap alignItems="center">
        {item.label}
        {item.count !== undefined && <Box component="span" sx={[{
          minWidth: 22, height: 22, px: 0.75, borderRadius: 1, display: "inline-flex",
          alignItems: "center", justifyContent: "center", fontSize: 12, fontWeight: 700, lineHeight: 1,
        }, inkSolid ? inkBadge : (t) => {
          if (toneKey === "neutral") {
            return selected
              ? (t.palette.mode === "dark" ? { bgcolor: t.palette.grey[300], color: t.palette.grey[800] } : { bgcolor: t.palette.grey[800], color: "#FFFFFF" })
              : { bgcolor: alpha(t.palette.grey[500], 0.16), color: t.palette.mode === "dark" ? t.palette.grey[300] : t.palette.grey[800] };
          }
          const color = t.palette[toneKey as PaletteTone];
          return selected
            ? { bgcolor: color.main, color: color.contrastText }
            : { bgcolor: alpha(color.main, 0.16), color: t.palette.mode === "dark" ? color.lighter : color.dark };
        }]}>{item.count}</Box>}
      </Stack>}
    />;})}
  </Tabs>;
}
