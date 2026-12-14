import { Box, Button, Chip, Stack, Typography } from "@mui/material";
import { Iconify } from "../../../components/iconify";
import { useI18n } from "../../../i18n";

/**
 * 表格筛选反馈条（pro user-list 实测形态）：
 * - "2 results found" = 粗体数字 + 常规文案；激活条件以 chip 呈现（outlined + X）
 * - Clear = error 红字 + 垃圾桶图标，无实底
 * - filters 为空渲染 null（无筛选不占位）
 */
export interface FilterFeedbackFilter {
  /** chip 文案，形如 "状态: 已启用" */
  label: string;
  onDelete: () => void;
}

export function FilterFeedback({ count, filters, onClear }: {
  count: number;
  filters: FilterFeedbackFilter[];
  onClear: () => void;
}) {
  const { t } = useI18n();
  if (!filters.length) return null;
  return (
    <Stack direction="row" alignItems="center" flexWrap="wrap" sx={{ mb: 2, gap: 1 }}>
      <Typography variant="body2" sx={{ color: "text.secondary", mr: 0.5 }}>
        <Box component="span" sx={{ fontWeight: 700, color: "text.primary", mr: 0.5 }}>{count}</Box>
        {t("results found")}
      </Typography>
      {filters.map((f) => (
        <Chip
          key={f.label}
          label={f.label}
          onDelete={f.onDelete}
          size="small"
          variant="outlined"
          sx={{ bgcolor: "action.selected", borderColor: "divider", fontWeight: 600 }}
        />
      ))}
      <Button
        color="error"
        startIcon={<Iconify icon="eva:trash-2-outline" size={20} />}
        onClick={onClear}
        sx={{ px: 1, minWidth: 0 }}
      >
        {t("Clear")}
      </Button>
    </Stack>
  );
}
