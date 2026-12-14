import { Box, Checkbox, Stack, Typography, useTheme } from "@mui/material";
import { ReactNode } from "react";
import { useI18n } from "../../i18n";
import { varAlpha } from "../../theme";

export type TableSelectedActionProps = {
  numSelected: number;
  rowCount: number;
  onSelectAllRows?: (checked: boolean) => void;
  action?: ReactNode;
  dense?: boolean;
  sx?: object;
};

/**
 * 表格批量操作条（移植自 material-kit-react (MIT) user-table-toolbar / TableSelectedAction）：
 * 选中项 > 0 时浮现主色高亮行，带全选/半选勾选框、已选计数与批量操作动作插槽。
 */
export function TableSelectedAction({
  numSelected,
  rowCount,
  onSelectAllRows,
  action,
  dense,
  sx,
}: TableSelectedActionProps) {
  const { t } = useI18n();
  const theme = useTheme();

  if (numSelected <= 0) return null;

  return (
    <Stack
      direction="row"
      alignItems="center"
      justifyContent="space-between"
      sx={{
        position: "sticky",
        top: 0,
        left: 0,
        right: 0,
        zIndex: 9,
        height: dense ? 44 : 56,
        px: 2,
        borderRadius: "8px 8px 0 0",
        color: theme.palette.mode === "dark" ? "primary.light" : "primary.main",
        bgcolor: theme.palette.mode === "dark" ? varAlpha(theme.palette.primary.main, 0.16) : "primary.lighter",
        transition: theme.transitions.create(["all"], { duration: theme.transitions.duration.shorter }),
        ...sx,
      }}
    >
      <Stack direction="row" alignItems="center" spacing={1}>
        <Checkbox
          indeterminate={numSelected > 0 && numSelected < rowCount}
          checked={rowCount > 0 && numSelected === rowCount}
          onChange={(event) => onSelectAllRows?.(event.target.checked)}
          sx={{
            color: "inherit",
            "&.Mui-checked, &.MuiCheckbox-indeterminate": { color: "inherit" },
          }}
        />
        <Typography variant="subtitle2" sx={{ fontWeight: 600 }}>
          {t("{count} selected", { count: numSelected })}
        </Typography>
      </Stack>

      {action && <Box sx={{ display: "flex", alignItems: "center", gap: 1 }}>{action}</Box>}
    </Stack>
  );
}
