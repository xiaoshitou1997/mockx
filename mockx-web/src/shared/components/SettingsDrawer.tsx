import { Iconify } from "../../components/iconify";
import {
  Box, Divider, Drawer, FormControlLabel, IconButton, Paper, Stack, Switch, Tooltip,
  Typography, useTheme,
} from "@mui/material";
import { useState } from "react";
import { useI18n } from "../../i18n";
import { PRIMARY_PRESETS, PresetColor, useSettings, varAlpha } from "../../theme";

const PRESET_OPTIONS: { id: PresetColor; name: string; color: string }[] = [
  { id: "default", name: "Default", color: PRIMARY_PRESETS.default.main },
  { id: "cyan", name: "Cyan", color: PRIMARY_PRESETS.cyan.main },
  { id: "purple", name: "Purple", color: PRIMARY_PRESETS.purple.main },
  { id: "blue", name: "Blue", color: PRIMARY_PRESETS.blue.main },
  { id: "orange", name: "Orange", color: PRIMARY_PRESETS.orange.main },
  { id: "red", name: "Red", color: PRIMARY_PRESETS.red.main },
];

/**
 * 全局浮动设置抽屉（移植自 material-kit-react (MIT) settings-drawer 规范）：
 * 右侧边缘固定悬浮齿轮按钮，支持实时切换外观明暗模式、6 种预设主色、页面全宽拉伸与一键恢复默认。
 */
export function SettingsDrawer() {
  const { t } = useI18n();
  const theme = useTheme();
  const [open, setOpen] = useState(false);
  const { mode, setMode, preset, setPreset, stretch, setStretch, resetSettings } = useSettings();

  return (
    <>
      {/* 右侧悬浮齿轮按钮 */}
      <Tooltip title={t("Settings")} placement="left">
        <IconButton
          onClick={() => setOpen(true)}
          aria-label={t("Settings")}
          sx={{
            position: "fixed",
            top: 320,
            right: 0,
            zIndex: 1200,
            width: 40,
            height: 40,
            p: 1,
            borderTopLeftRadius: 12,
            borderBottomLeftRadius: 12,
            borderTopRightRadius: 0,
            borderBottomRightRadius: 0,
            bgcolor: "background.paper",
            color: "text.primary",
            boxShadow: theme.customShadows.dropdown,
            border: 1,
            borderColor: "divider",
            borderRight: 0,
            transition: theme.transitions.create(["transform", "background-color"], {
              duration: theme.transitions.duration.shorter,
            }),
            "&:hover": {
              bgcolor: "action.hover",
              "& svg": { transform: "rotate(60deg)" },
            },
            "& svg": {
              transition: theme.transitions.create("transform", {
                duration: theme.transitions.duration.shorter,
              }),
            },
          }}
        >
          <Iconify icon="eva:settings-2-outline" size={20} />
        </IconButton>
      </Tooltip>

      {/* 设置面板抽屉 */}
      <Drawer
        anchor="right"
        open={open}
        onClose={() => setOpen(false)}
        PaperProps={{
          sx: {
            width: 320,
            p: 2.5,
            display: "flex",
            flexDirection: "column",
          },
        }}
      >
        {/* 顶部标题与操作 */}
        <Stack direction="row" justifyContent="space-between" alignItems="center" mb={2}>
          <Typography variant="h6" fontWeight={700}>
            {t("Settings")}
          </Typography>
          <Stack direction="row" spacing={0.5} alignItems="center">
            <Tooltip title={t("Reset")}>
              <IconButton size="small" onClick={resetSettings} aria-label={t("Reset")}>
                <Iconify icon="eva:refresh-outline" size={20} />
              </IconButton>
            </Tooltip>
            <IconButton size="small" onClick={() => setOpen(false)} aria-label={t("Close")}>
              <Iconify icon="eva:close-outline" size={20} />
            </IconButton>
          </Stack>
        </Stack>

        <Divider sx={{ borderStyle: "dashed", mb: 3 }} />

        <Stack spacing={3.5} flexGrow={1} overflow="auto">
          {/* Section 1: 外观模式 Mode */}
          <Box>
            <Typography variant="caption" color="text.secondary" fontWeight={700} sx={{ textTransform: "uppercase", letterSpacing: ".06em", display: "block", mb: 1.5 }}>
              {t("Mode")}
            </Typography>
            <Box sx={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 1.5 }}>
              <Paper
                variant="outlined"
                onClick={() => setMode("light")}
                sx={{
                  p: 2,
                  display: "flex",
                  flexDirection: "column",
                  alignItems: "center",
                  gap: 1,
                  cursor: "pointer",
                  borderRadius: 1.5,
                  transition: theme.transitions.create(["border-color", "background-color"]),
                  ...(mode === "light" && {
                    borderColor: "primary.main",
                    borderWidth: 2,
                    bgcolor: (theme) => varAlpha(theme.palette.primary.main, 0.08),
                    color: "primary.main",
                  }),
                }}
              >
                <Iconify icon="eva:sun-outline" size={20} sx={{ color: mode === "light" ? "primary.main" : "inherit" }} />
                <Typography variant="body2" fontWeight={mode === "light" ? 700 : 500}>
                  {t("Light")}
                </Typography>
              </Paper>

              <Paper
                variant="outlined"
                onClick={() => setMode("dark")}
                sx={{
                  p: 2,
                  display: "flex",
                  flexDirection: "column",
                  alignItems: "center",
                  gap: 1,
                  cursor: "pointer",
                  borderRadius: 1.5,
                  transition: theme.transitions.create(["border-color", "background-color"]),
                  ...(mode === "dark" && {
                    borderColor: "primary.main",
                    borderWidth: 2,
                    bgcolor: (theme) => varAlpha(theme.palette.primary.main, 0.08),
                    color: "primary.main",
                  }),
                }}
              >
                <Iconify icon="eva:moon-outline" size={20} sx={{ color: mode === "dark" ? "primary.main" : "inherit" }} />
                <Typography variant="body2" fontWeight={mode === "dark" ? 700 : 500}>
                  {t("Dark")}
                </Typography>
              </Paper>
            </Box>
          </Box>

          {/* Section 2: 预设主题色 Color presets */}
          <Box>
            <Typography variant="caption" color="text.secondary" fontWeight={700} sx={{ textTransform: "uppercase", letterSpacing: ".06em", display: "block", mb: 1.5 }}>
              {t("Color presets")}
            </Typography>
            <Box sx={{ display: "grid", gridTemplateColumns: "repeat(3, 1fr)", gap: 1.5 }}>
              {PRESET_OPTIONS.map((item) => {
                const isSelected = preset === item.id;
                return (
                  <Paper
                    key={item.id}
                    variant="outlined"
                    onClick={() => setPreset(item.id)}
                    sx={{
                      height: 52,
                      display: "flex",
                      alignItems: "center",
                      justifyContent: "center",
                      cursor: "pointer",
                      borderRadius: 1.5,
                      transition: theme.transitions.create(["border-color", "background-color"]),
                      ...(isSelected && {
                        borderColor: item.color,
                        borderWidth: 2,
                        bgcolor: varAlpha(item.color, 0.08),
                      }),
                    }}
                  >
                    <Box
                      sx={{
                        width: 24,
                        height: 24,
                        borderRadius: "50%",
                        bgcolor: item.color,
                        display: "flex",
                        alignItems: "center",
                        justifyContent: "center",
                        color: "#FFFFFF",
                        boxShadow: `0 4px 8px ${varAlpha(item.color, 0.36)}`,
                      }}
                    >
                      {isSelected && <Iconify icon="eva:checkmark-outline" size={16} />}
                    </Box>
                  </Paper>
                );
              })}
            </Box>
          </Box>

          {/* Section 3: 页面全宽拉伸 Layout */}
          <Box>
            <Typography variant="caption" color="text.secondary" fontWeight={700} sx={{ textTransform: "uppercase", letterSpacing: ".06em", display: "block", mb: 1.5 }}>
              {t("Layout")}
            </Typography>
            <Paper variant="outlined" sx={{ p: 1.5, borderRadius: 1.5 }}>
              <FormControlLabel
                control={
                  <Switch
                    checked={stretch}
                    onChange={(e) => setStretch(e.target.checked)}
                  />
                }
                label={
                  <Typography variant="body2" fontWeight={600}>
                    {t("Stretch")}
                  </Typography>
                }
                sx={{ m: 0, width: "100%", justifyContent: "space-between" }}
              />
            </Paper>
          </Box>
        </Stack>
      </Drawer>
    </>
  );
}
