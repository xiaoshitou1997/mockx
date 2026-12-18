import { Box, Button, Paper, Stack, Typography } from "@mui/material";
import { useNavigate } from "react-router-dom";
import { useI18n } from "../../i18n";
import { Logo } from "../../components/Minimal";
import { usePageTitle } from "../../shared/usePageTitle";

/**
 * 品牌化整页 403（ux-interaction-guide「权限视图与异常页面」：
 * 404/403/500 各有页面，给返回入口或联系渠道）。
 *
 * 说明：R1' RBAC 退役后页面级「无该页权限」占位已删（Protected 仅判登录）；本页负责**无应用外壳的直接访问**场景，
 * 例如会话过期后直接打开受限地址，避免落到空白页。
 */
export function Forbidden() {
  const { t } = useI18n();
  const nav = useNavigate();
  usePageTitle(t("Access denied"));
  return (
    <Box sx={{ minHeight: "100vh", display: "grid", placeItems: "center", p: 3, bgcolor: "background.default" }}>
      <Paper variant="outlined" sx={{ p: 5, maxWidth: 460, textAlign: "center" }}>
        <Stack spacing={2} alignItems="center">
          <Logo />
          <Typography variant="h4" fontWeight={700}>403</Typography>
          <Typography variant="body1" color="text.secondary">{t("Access denied")}</Typography>
          <Typography variant="body2" color="text.secondary">
            {t("Sign in with an account that has permission, or contact an administrator.")}
          </Typography>
          <Button variant="contained" onClick={() => nav("/servers")}>{t("Back to home")}</Button>
        </Stack>
      </Paper>
    </Box>
  );
}
