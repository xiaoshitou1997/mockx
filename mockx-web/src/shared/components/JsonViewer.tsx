import { copyText } from "../utils/clipboard";
import { Iconify } from "../../components/iconify";
import { Box, Chip, IconButton, Paper, Stack, Tooltip, Typography, useTheme } from "@mui/material";
import { useState } from "react";
import { useI18n } from "../../i18n";
import { varAlpha } from "../../theme";

export type JsonViewerProps = {
  data: unknown;
  title?: string;
  maxHeight?: number | string;
  sx?: object;
};

/**
 * 结构化 JSON 阅读器（移植自 material-kit-react (MIT) code-viewer 规范）：
 * 顶部带有格式标签与一键复制按钮；暗色/浅色自适应等宽代码体，清晰展现载荷结构。
 */
export function JsonViewer({ data, title, maxHeight = 380, sx }: JsonViewerProps) {
  const { t } = useI18n();
  const theme = useTheme();
  const [copied, setCopied] = useState(false);

  const formatted =
    data === undefined || data === null || (typeof data === "object" && Object.keys(data as object).length === 0)
      ? ""
      : typeof data === "string"
        ? data
        : JSON.stringify(data, null, 2);

  const onCopy = () => {
    if (!formatted) return;
    copyText(formatted).then((ok) => {
      if (!ok) return;
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    });
  };

  return (
    <Paper
      variant="outlined"
      sx={{
        borderRadius: 1.5,
        overflow: "hidden",
        bgcolor: theme.palette.mode === "dark" ? varAlpha(theme.palette.grey[900], 0.6) : "grey.50",
        borderColor: "divider",
        ...sx,
      }}
    >
      <Stack
        direction="row"
        alignItems="center"
        justifyContent="space-between"
        sx={{
          px: 2,
          py: 0.75,
          borderBottom: 1,
          borderColor: "divider",
          bgcolor: theme.palette.mode === "dark" ? "grey.900" : varAlpha(theme.palette.grey[500], 0.08),
        }}
      >
        <Stack direction="row" alignItems="center" spacing={1}>
          <Chip size="small" label={title || "JSON"} sx={{ height: 20, fontSize: 11, fontWeight: 700 }} />
          {formatted && (
            <Typography variant="caption" color="text.secondary">
              {formatted.length} {t("characters")}
            </Typography>
          )}
        </Stack>

        <Tooltip title={copied ? t("Copied") : t("Copy")}>
          <IconButton size="small" onClick={onCopy} disabled={!formatted} aria-label={t("Copy")}>
            {copied ? <Iconify icon="eva:checkmark-outline" size={20} sx={{ color: "success.main" }} /> : <Iconify icon="eva:copy-outline" size={20} />}
          </IconButton>
        </Tooltip>
      </Stack>

      <Box
        component="pre"
        sx={{
          m: 0,
          p: 2,
          maxHeight,
          overflowY: "auto",
          overflowX: "auto",
          fontSize: 13,
          lineHeight: 1.6,
          fontFamily: `"SFMono-Regular", Consolas, "Liberation Mono", Menlo, Courier, monospace`,
          color: theme.palette.mode === "dark" ? "grey.100" : "text.primary",
        }}
      >
        {formatted || (
          <Typography variant="body2" color="text.disabled" sx={{ fontStyle: "italic" }}>
            {t("No payload")}
          </Typography>
        )}
      </Box>
    </Paper>
  );
}
