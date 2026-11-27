import {
  StorageOutlined, ApiOutlined, RouteOutlined, HubOutlined, CheckCircleOutline,
  Visibility, VisibilityOff,
} from "@mui/icons-material";
import { Box, Button, IconButton, InputAdornment, Link, Stack, TextField, Typography } from "@mui/material";
import { FormEvent, useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../auth";
import { Logo } from "../../components/Minimal";
import { useI18n } from "../../i18n";
import { notify } from "../../shared/components/Page";
import { useNotification } from "../../shared/components/Notification";

/** 登录/注册页：右侧表单卡（交互热区）+ 左侧动态品牌插画栏（流动渐变/浮动图标/特性清单）。 */
export function AuthPage({ register = false }: { register?: boolean }) {
  const { t } = useI18n();
  const auth = useAuth();
  const nav = useNavigate();
  const [form, setForm] = useState({ username: "", password: "", name: "" });
  const [showPassword, setShowPassword] = useState(false);
  const [busy, setBusy] = useState(false);
  const { notifyError } = useNotification();

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (busy) return;
    if (!form.username || !form.password)
      return notifyError(t("Enter username and password."));
    setBusy(true);
    notify(
      (register
        ? auth.register(form.username, form.password, form.name)
        : auth.login(form.username, form.password)).finally(() => setBusy(false)),
      // admin 兼具普通用户身份（2026-09-17 裁决）：统一落业务首页，运管入口（用户/角色/审计）在导航
      () => nav("/servers"),
      notifyError,
    );
  };

  return (
    <Box className="auth-split">
      {/* 左侧：动态品牌插画栏 */}
      <Box className="auth-visual-pane" aria-hidden="true">
        <Box className="auth-visual-aurora" />
        <Box className="auth-visual-grid" />
        <Box className="auth-float-icon" sx={{ left: "14%", top: "10%", fontSize: 120, animationDuration: "7s" }}>
          <StorageOutlined sx={{ fontSize: "inherit" }} />
        </Box>
        <Box className="auth-float-icon" sx={{ right: "12%", top: "30%", fontSize: 100, animationDuration: "9s", animationDelay: "1.2s" }}>
          <RouteOutlined sx={{ fontSize: "inherit" }} />
        </Box>
        <Box className="auth-float-icon" sx={{ left: "20%", bottom: "14%", fontSize: 88, animationDuration: "8s", animationDelay: "0.6s" }}>
          <ApiOutlined sx={{ fontSize: "inherit" }} />
        </Box>
        <Box className="auth-float-icon" sx={{ right: "22%", bottom: "8%", fontSize: 76, animationDuration: "10s", animationDelay: "2s" }}>
          <HubOutlined sx={{ fontSize: "inherit" }} />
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
                <CheckCircleOutline sx={{ color: "common.white", fontSize: 20 }} />
                <Typography variant="body2" sx={{ color: "rgba(255,255,255,0.92)" }}>{item}</Typography>
              </Stack>
            ))}
          </Stack>
        </Stack>
      </Box>

      {/* 右侧：表单栏（交互热区） */}
      <Box className="auth-form-pane auth-fade-up">
        <Box component="header" sx={{ mb: 4 }}>
          <Logo />
        </Box>
        <Box component="main" sx={{ display: "flex", flex: "1 1 auto", flexDirection: "column", justifyContent: "center" }}>
          <Box component="form" onSubmit={submit} className="auth-content" sx={{ maxWidth: 440, width: 1, mx: "auto" }}>
            <Stack spacing={1} mb={4}>
              <Typography variant="h3">
                {register ? t("Create an account") : t("Hi, Welcome back")} 👋
              </Typography>
              <Typography variant="body2" color="text.secondary">
                {register ? t("Already have an account?") : t("Don't have an account?")}
                <Link variant="subtitle2" sx={{ ml: 0.5, cursor: "pointer" }} href={register ? "/login" : "/register"} onClick={(e) => { e.preventDefault(); nav(register ? "/login" : "/register"); }}>
                  {register ? t("Back to sign in") : t("Get started")}
                </Link>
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
                slotProps={{ inputLabel: { shrink: true } }}
              />
              {register && (
                <TextField
                  size="medium"
                  fullWidth
                  name="name"
                  label={t("Name (optional)")}
                  value={form.name}
                  onChange={(e) => setForm({ ...form, name: e.target.value })}
                  slotProps={{ inputLabel: { shrink: true } }}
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
                  inputLabel: { shrink: true },
                  input: {
                    endAdornment: (
                      <InputAdornment position="end">
                        <IconButton onClick={() => setShowPassword(!showPassword)} edge="end" aria-label={t("Show password")}>
                          {showPassword ? <VisibilityOff /> : <Visibility />}
                        </IconButton>
                      </InputAdornment>
                    ),
                  },
                }}
              />
              <Button fullWidth size="large" type="submit" color="inherit" variant="contained" disabled={busy}>
                {register ? t("Register and sign in") : t("Sign in")}
              </Button>
            </Stack>
          </Box>
        </Box>
      </Box>
    </Box>
  );
}
