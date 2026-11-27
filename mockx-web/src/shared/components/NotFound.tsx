import { Box, Button, Paper, Stack, Typography } from "@mui/material";
import { useNavigate } from "react-router-dom";
import { useI18n } from "../../i18n";
import { Logo } from "../../components/Minimal";
import { usePageTitle } from "../../shared/usePageTitle";

/** 品牌化 404 页（2026-11 规范整改 D12）：通配路由不再静默重定向。 */
export function NotFound() {
  const { t } = useI18n();
  const nav = useNavigate();
  usePageTitle(t("Page not found"));
  return (
    <Box sx={{ minHeight: "100vh", display: "grid", placeItems: "center", p: 3, bgcolor: "background.default" }}>
      <Paper variant="outlined" sx={{ p: 5, maxWidth: 460, textAlign: "center" }}>
        <Stack spacing={2} alignItems="center">
          <Logo />
          <Typography variant="h4" fontWeight={700}>404</Typography>
          <Typography variant="body1" color="text.secondary">{t("Page not found")}</Typography>
          <Button variant="contained" onClick={() => nav("/servers")}>{t("Back to home")}</Button>
        </Stack>
      </Paper>
    </Box>
  );
}
