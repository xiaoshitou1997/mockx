import { Box, Button, Stack, TableCell, TableRow, Typography } from "@mui/material";
import { ReactNode } from "react";
import { useI18n } from "../../i18n";
import { varAlpha } from "../../theme";

/**
 * 统一矢量插画空态（移植自 material-kit-react (MIT) empty-content 规范）：
 * 自适应明暗模式，无外链图片依赖；居中大标题 18px / 700 + 说明文案 14px + 可选 CTA 按钮。
 */

export function EmptyIllustration({ sx }: { sx?: object }) {
  return (
    <Box
      component="svg"
      viewBox="0 0 240 180"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      sx={{ width: 180, height: 135, mb: 1, ...sx }}
    >
      <defs>
        <linearGradient id="empty-grad" x1="0%" y1="0%" x2="100%" y2="100%">
          <stop offset="0%" stopColor="var(--palette-primary-main, #00A76F)" stopOpacity="0.12" />
          <stop offset="100%" stopColor="var(--palette-primary-main, #00A76F)" stopOpacity="0.04" />
        </linearGradient>
      </defs>
      {/* 底部柔和光晕底座 */}
      <ellipse cx="120" cy="150" rx="90" ry="18" fill="url(#empty-grad)" />
      {/* 悬浮文件夹主体 */}
      <path
        d="M48 54C48 48.4772 52.4772 44 58 44H96L112 60H182C187.523 60 192 64.4772 192 70V132C192 137.523 187.523 142 182 142H58C52.4772 142 48 137.523 48 132V54Z"
        fill="currentColor"
        fillOpacity="0.04"
        stroke="currentColor"
        strokeOpacity="0.25"
        strokeWidth="2"
      />
      {/* 抽出卡片层 */}
      <rect
        x="64"
        y="30"
        width="112"
        height="80"
        rx="8"
        fill="var(--palette-background-paper, #ffffff)"
        stroke="currentColor"
        strokeOpacity="0.18"
        strokeWidth="2"
      />
      {/* 卡片装饰横线 */}
      <rect x="78" y="46" width="48" height="6" rx="3" fill="var(--palette-primary-main, #00A76F)" fillOpacity="0.6" />
      <rect x="78" y="60" width="84" height="4" rx="2" fill="currentColor" fillOpacity="0.12" />
      <rect x="78" y="70" width="64" height="4" rx="2" fill="currentColor" fillOpacity="0.12" />
      <circle cx="152" cy="49" r="5" fill="var(--palette-primary-main, #00A76F)" fillOpacity="0.8" />
      {/* 文件夹前盖 */}
      <path
        d="M44 80L56 142H184L196 80H44Z"
        fill="currentColor"
        fillOpacity="0.08"
        stroke="currentColor"
        strokeOpacity="0.3"
        strokeWidth="2"
      />
    </Box>
  );
}

export type EmptyContentProps = {
  title?: ReactNode;
  description?: ReactNode;
  action?: ReactNode;
  filled?: boolean;
  sx?: object;
};

export function EmptyContent({
  title,
  description,
  action,
  filled,
  sx,
}: EmptyContentProps) {
  const { t } = useI18n();
  return (
    <Stack
      alignItems="center"
      justifyContent="center"
      sx={{
        py: filled ? 8 : 5,
        px: 3,
        textAlign: "center",
        color: "text.disabled",
        ...(filled && {
          borderRadius: 2,
          bgcolor: (theme) => varAlpha(theme.palette.grey[500], 0.04),
          border: (theme) => `1px dashed ${varAlpha(theme.palette.grey[500], 0.2)}`,
        }),
        ...sx,
      }}
    >
      <EmptyIllustration />
      <Typography variant="h6" sx={{ mt: 1, color: "text.secondary", fontWeight: 700 }}>
        {title ?? t("Nothing here yet")}
      </Typography>
      {description && (
        <Typography variant="body2" sx={{ mt: 0.5, color: "text.disabled", maxWidth: 420 }}>
          {description}
        </Typography>
      )}
      {action && <Box sx={{ mt: 2.5 }}>{action}</Box>}
    </Stack>
  );
}

export function TableEmptyRow({
  columns,
  message,
  action,
}: {
  columns: number;
  message?: string;
  action?: ReactNode;
}) {
  const { t } = useI18n();
  return (
    <TableRow>
      <TableCell colSpan={columns}>
        <Box className="table-empty">
          <EmptyContent
            title={t("Nothing here yet")}
            description={message}
            action={action}
          />
        </Box>
      </TableCell>
    </TableRow>
  );
}
