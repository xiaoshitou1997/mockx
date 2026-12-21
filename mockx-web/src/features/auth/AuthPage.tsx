import { Iconify } from "../../components/iconify";
import { Box, Button, IconButton, InputAdornment, Stack, TextField, Typography } from "@mui/material";
import { FormEvent, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { ADMIN_ROLES, useAuth } from "../../auth";
import type { UserRole } from "../../api";
import { Logo } from "../../components/Minimal";
import { useI18n } from "../../i18n";
import { usePageTitle } from "../../shared/usePageTitle";
import { notify } from "../../shared/components/Page";
import { useNotification } from "../../shared/components/Notification";

// 登录页 label 档（pro amplify 登录实测）：常态灰 600 字重，聚焦/有值转深文本色
const authLabelSx = {
  fontWeight: 600,
  color: "text.secondary",
  "&.Mui-focused, &.MuiFormLabel-filled": { color: "text.primary", fontWeight: 600 },
} as const;

/** 登录页：右侧表单卡（交互热区）+ 左侧动态品牌插画栏（流动渐变/浮动图标/特性清单）。
 * 本地口令登录面向全部账号（初始管理员与管理员建号用户）。 */
export function AuthPage({ mode = "login" }: { mode?: "login" | "register" }) {
  const { t } = useI18n();
  usePageTitle(t(mode === "register" ? "Create your account" : "Sign in"));
  const auth = useAuth();
  const nav = useNavigate();
  const location = useLocation();
  const [form, setForm] = useState({ username: "", password: "", confirm: "", name: "" });
  const [showPassword, setShowPassword] = useState(false);
  const [busy, setBusy] = useState(false);
  const { notifyError } = useNotification();
  // 登录成功回跳：优先回到登录前想访问的页面（Protected 写入的 state.from），只接受站内路径
  const stateFrom = (location.state as { from?: unknown } | null)?.from;
  const afterLoginPath = typeof stateFrom === "string" && stateFrom.startsWith("/") && !stateFrom.startsWith("//") ? stateFrom : null;

  const registerSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (busy) return;
    if (!form.username || !form.password || !form.confirm)
      return notifyError(t("Enter username and password."));
    if (form.password !== form.confirm) return notifyError(t("Passwords do not match."));
    setBusy(true);
    notify(
      auth.register(form.username, form.password, form.name).finally(() => setBusy(false)),
      () => nav("/servers"),
      notifyError,
    );
  };

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (busy) return;
    if (!form.username || !form.password)
      return notifyError(t("Enter username and password."));
    setBusy(true);
    notify(
      auth.login(form.username, form.password).finally(() => setBusy(false)),
        // 方案 A+：深链回跳优先；默认落点按角色互斥——管理台角色落管理台仪表盘（/admin/dashboard），业务角色落服务器
        (profile) => nav(afterLoginPath ?? (profile.role && ADMIN_ROLES.includes(profile.role) ? "/admin/dashboard" : "/servers")),
      notifyError,
    );
  };

  return (
    <Box className="auth-split" sx={{ position: "relative", bgcolor: "background.paper" }}>
      {/* 左侧：动态品牌插画栏 */}
      <Box
        className="auth-visual-pane"
        aria-hidden="true"
        sx={{
          "&&": { flex: "0 0 480px", bgcolor: "background.default", backgroundImage: "none" },
          "& .auth-visual-aurora, & .auth-visual-grid": { display: "none" },
          "& .auth-float-icon": { color: "primary.main", opacity: 0.12, animation: "none" },
          "& .auth-visual-copy": { top: "18%", bottom: "auto", textAlign: "center", alignItems: "center" },
          "& .auth-visual-copy .MuiTypography-root": { color: (theme) => `${theme.palette.text.primary} !important` },
          "& .auth-feature-item": { justifyContent: "center" },
          "& .auth-feature-item .MuiSvgIcon-root": { color: "primary.main" },
        }}
      >
        <Box className="auth-visual-aurora" />
        <Box className="auth-visual-grid" />
        <Box className="auth-float-icon" sx={{ left: "14%", top: "44%", fontSize: 120, animationDuration: "7s" }}>
          <Iconify icon="eva:hard-drive-outline" size="1em" />
        </Box>
        <Box className="auth-float-icon" sx={{ right: "12%", top: "55%", fontSize: 100, animationDuration: "9s", animationDelay: "1.2s" }}>
          <Iconify icon="eva:map-outline" size="1em" />
        </Box>
        <Box className="auth-float-icon" sx={{ left: "20%", bottom: "14%", fontSize: 88, animationDuration: "8s", animationDelay: "0.6s" }}>
          <Iconify icon="eva:code-outline" size="1em" />
        </Box>
        <Box className="auth-float-icon" sx={{ right: "22%", bottom: "8%", fontSize: 76, animationDuration: "10s", animationDelay: "2s" }}>
          <Iconify icon="eva:share-outline" size="1em" />
        </Box>
        <Stack className="auth-visual-copy" spacing={2}>
          <Typography variant="h3" sx={{ color: "common.white", fontWeight: 800 }}>
            {t("Multi-protocol mock platform")}
          </Typography>
          <Typography variant="body1" sx={{ color: "rgba(255,255,255,0.78)", maxWidth: 420 }}>
            {t("Real protocol stacks for HTTP, MQTT, SNMP, Diameter, CoAP, WebSocket, SMPP, LDAP and RADIUS — with scenes, fault injection and AI-assisted design.")}
          </Typography>
          <Stack spacing={1.5} mt={2}>
            {[
              t("Real protocol stacks, not packet replay"),
              t("Scene matching, templating and fault injection"),
              t("AI-assisted endpoint & scene design"),
            ].map((item, index) => (
              <Stack key={item} direction="row" spacing={1.5} alignItems="center" className="auth-feature-item" sx={{ animationDelay: `${0.3 + index * 0.15}s` }}>
                <Iconify icon="eva:checkmark-circle-2-outline" size={20} sx={{ color: "common.white" }} />
                <Typography variant="body2" sx={{ color: "rgba(255,255,255,0.92)" }}>{item}</Typography>
              </Stack>
            ))}
          </Stack>
        </Stack>
      </Box>

      {/* 右侧：表单栏（交互热区） */}
      <Box className="auth-form-pane auth-fade-up" sx={{ "&&": { flex: 1, bgcolor: "background.paper" } }}>
        <Box component="header" sx={{ mb: 4, position: { xs: "static", md: "absolute" }, top: 24, left: 24, zIndex: 1 }}>
          <Logo />
        </Box>
        <Box component="main" sx={{ display: "flex", flex: "1 1 auto", flexDirection: "column", justifyContent: "center" }}>
          <Box component="form" onSubmit={mode === "register" ? registerSubmit : submit} className="auth-content" sx={{ "&&": { maxWidth: 420, width: 1, mx: "auto", p: 0, bgcolor: "transparent", boxShadow: "none" } }}>
            <Stack spacing={1} mb={4}>
              <Typography variant="h3">
                {mode === "register" ? t("Create your account") : t("Hi, Welcome back")} 👋
              </Typography>

            </Stack>

            <Stack spacing={3}>
              <TextField
                size="medium"
                fullWidth
                name="username"
                label={t("Username")}
                value={form.username}
                onChange={(e) => setForm({ ...form, username: e.target.value })}
                slotProps={{ inputLabel: { shrink: true, sx: authLabelSx } }}
              />
              {mode === "register" && (
                <TextField
                  size="medium"
                  fullWidth
                  name="name"
                  label={t("Display name (optional)")}
                  value={form.name}
                  onChange={(e) => setForm({ ...form, name: e.target.value })}
                  slotProps={{ inputLabel: { shrink: true, sx: authLabelSx } }}
                />
              )}
              <TextField
                size="medium"
                fullWidth
                name="password"
                label={t("Password")}
                type={showPassword ? "text" : "password"}
                value={form.password}
                onChange={(e) => setForm({ ...form, password: e.target.value })}
                slotProps={{
                  inputLabel: { shrink: true, sx: authLabelSx },
                  input: {
                    endAdornment: (
                      <InputAdornment position="end">
                        <IconButton onClick={() => setShowPassword(!showPassword)} edge="end" aria-label={t("Show password")}>
                          {showPassword ? <Iconify icon="eva:eye-off-outline" size={20} /> : <Iconify icon="eva:eye-outline" size={20} />}
                        </IconButton>
                      </InputAdornment>
                    ),
                  },
                }}
              />
              {mode === "register" && (
                <TextField
                  size="medium"
                  fullWidth
                  name="confirm"
                  label={t("Confirm password")}
                  type={showPassword ? "text" : "password"}
                  value={form.confirm}
                  onChange={(e) => setForm({ ...form, confirm: e.target.value })}
                  error={form.confirm.length > 0 && form.confirm !== form.password}
                  helperText={form.confirm.length > 0 && form.confirm !== form.password ? t("Passwords do not match.") : undefined}
                  slotProps={{ inputLabel: { shrink: true, sx: authLabelSx } }}
                />
              )}
              <Button
                fullWidth
                size="large"
                type="submit"
                color="inherit"
                variant="contained"
                disabled={busy || !form.username || !form.password || (mode === "register" && (!form.confirm || form.confirm !== form.password))}
              >
                {mode === "register" ? t("Sign up") : t("Sign in")}
              </Button>

              <Stack direction="row" justifyContent="center" spacing={0.5}>
                <Typography variant="body2" sx={{ color: "text.secondary" }}>
                  {mode === "register" ? t("Already have an account?") : t("No account?")}
                </Typography>
                <Typography
                  variant="body2"
                  component={Link}
                  to={mode === "register" ? "/login" : "/register"}
                  sx={{ color: "primary.main", fontWeight: 600, textDecoration: "none", "&:hover": { textDecoration: "underline" } }}
                >
                  {mode === "register" ? t("Sign in") : t("Sign up")}
                </Typography>
              </Stack>

            </Stack>
          </Box>
        </Box>
      </Box>
    </Box>
  );
}
