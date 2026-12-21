import { Iconify } from "../../components/iconify";
import { Skeleton,
  Alert, Avatar, Box, Button, Chip, Divider, Paper, Stack, Switch, Tab, Table, TableBody,
  TableCell, TableContainer, TableHead, TableRow, Tabs, TextField, Typography,
} from "@mui/material";
import { useEffect, useState } from "react";
import { announcementApi, type Announcement, authApi } from "../../api";
import { useAuth } from "../../auth";
import { useI18n } from "../../i18n";
import { dateTime, notify, Page } from "../../shared/components/Page";
import { useNotification } from "../../shared/components/Notification";
import { usePageTitle } from "../../shared/usePageTitle";
import { useGlobalDense } from "../../shared/useGlobalDense";
import { varAlpha } from "../../theme";
import { useUnsavedGuard } from "../../shared/useUnsavedGuard";

/** UTF-8 字节数：密码字节档校验（@Size 管字符档 6-64，bcrypt 输入上限 72 字节）。 */
const passwordBytes = (value: string) => new TextEncoder().encode(value).length;

export function AccountSettings() {
  const { locale, t } = useI18n();
  usePageTitle(t("Account settings"));
  const { user, isAdmin, workspaces, workspace, setWorkspace } = useAuth();
  const { notifyError, notifySuccess } = useNotification();
  const [tab, setTab] = useState(0);
  // 界面偏好：全局紧凑行开关（useGlobalDense 全站唯一入口）
  const [dense, applyDense] = useGlobalDense();

  // General 资料表单
  const [name, setName] = useState(user?.name || "");
  const [savingProfile, setSavingProfile] = useState(false);

  // Security 改密表单
  const [oldPassword, setOldPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  // NN/g 表单报错时机（HLD §6.12 族 4）：确认密码不匹配在离开字段后才报，不边打边报
  const [confirmTouched, setConfirmTouched] = useState(false);
  const [savingPassword, setSavingPassword] = useState(false);

  const passwordTooLong = Boolean(newPassword) && passwordBytes(newPassword) > 72;
  const passwordMismatch = confirmTouched && Boolean(confirmPassword) && newPassword !== confirmPassword;
  const canSavePassword =
    Boolean(oldPassword) &&
    Boolean(newPassword) &&
    newPassword.length >= 6 &&
    !passwordTooLong &&
    newPassword === confirmPassword;
  // 未保存离开守卫（HLD §6.12 族 4）：昵称改动或任一密码框非空即视为脏
  useUnsavedGuard(name.trim() !== (user?.name || "") || Boolean(oldPassword || newPassword || confirmPassword));
  // 会话恢复期骨架（HLD §6.12 族 2）：auth 上下文未挂载时不渲染空壳
  if (!user) {
    return (
      <Stack sx={{ p: 5, alignItems: "center" }}>
        <Skeleton variant="rounded" width={420} height={220} />
      </Stack>
    );
  }

  const saveProfile = () => {
    setSavingProfile(true);
    notify(
      authApi.updateProfile({ name: name.trim() }).then(() => {
        notifySuccess(t("Profile updated successfully"));
        window.location.reload();
      }),
      () => {},
      notifyError,
    ).finally(() => setSavingProfile(false));
  };

  const changePassword = () => {
    if (!canSavePassword) return;
    setSavingPassword(true);
    notify(
      authApi.changePassword({ oldPassword, newPassword }).then(() => {
        notifySuccess(t("Password updated successfully"));
        setOldPassword("");
        setNewPassword("");
        setConfirmPassword("");
      }),
      () => {},
      notifyError,
    ).finally(() => setSavingPassword(false));
  };

  return (
    <Page
      title={t("Account settings")}
      breadcrumbs={[

        { name: t("Account settings") },
      ]}
    >
      {/* 平台公告展示位：有启用中的公告才渲染（无则零渲染，不占位） */}
      <PlatformAnnouncements />

      <Paper variant="outlined" sx={{ borderRadius: 2, mb: 3 }}>
        <Tabs
          value={tab}
          onChange={(_, next) => setTab(next)}
          sx={{
            px: 2,
            borderBottom: 1,
            borderColor: "divider",
            "& .MuiTab-root": { minHeight: 42, height: 42, fontWeight: 600 },
          }}
        >
          <Tab label={t("General")} />
          <Tab label={t("Security")} />
          <Tab label={t("Workspaces")} />
          <Tab label={t("Preferences")} />
        </Tabs>

        {/* Tab 0: General 资料 */}
        {tab === 0 && (
          <Box sx={{ p: 3 }}>
            <Box
              sx={{
                display: "grid",
                gridTemplateColumns: { xs: "1fr", md: "280px minmax(0, 1fr)" },
                gap: 3,
                alignItems: "start",
              }}
            >
              {/* 左侧头像与身份摘要卡片 */}
              <Paper
                variant="outlined"
                sx={{
                  p: 3,
                  textAlign: "center",
                  display: "flex",
                  flexDirection: "column",
                  alignItems: "center",
                  bgcolor: (theme) => theme.palette.mode === "dark" ? "grey.900" : "grey.50",
                }}
              >
                <Avatar
                  sx={{
                    width: 96,
                    height: 96,
                    mb: 2,
                    fontSize: 36,
                    fontWeight: 700,
                    bgcolor: "primary.lighter",
                    color: (theme) => theme.palette.mode === "dark" ? "primary.lighter" : "primary.dark",
                  }}
                >
                  {(user?.name || user?.username || "U").slice(0, 1).toUpperCase()}
                </Avatar>
                <Typography variant="h6" noWrap>
                  {user?.name || user?.username}
                </Typography>
                <Typography variant="body2" color="text.secondary" noWrap sx={{ mb: 1.5 }}>
                  {user?.username}
                </Typography>
                <Stack direction="row" spacing={1} justifyContent="center" mb={2}>
                  <Chip
                    size="small"
                    color="success"
                    label={t("Enabled")}
                  />
                  <Chip
                    size="small"
                    variant="outlined"
                    label={user?.role && user.role !== "USER" ? t("Administrator") : t("Users")}
                  />
                </Stack>
                <Divider sx={{ borderStyle: "dashed", width: "100%", my: 1.5 }} />
                <Stack spacing={1} width="100%" sx={{ textAlign: "left" }}>
                  <Stack direction="row" justifyContent="space-between">
                    <Typography variant="caption" color="text.secondary">{t("User ID")}</Typography>
                    <Typography variant="caption" fontWeight={600}>#{user?.userId || "-"}</Typography>
                  </Stack>
                  <Stack direction="row" justifyContent="space-between">
                    <Typography variant="caption" color="text.secondary">{t("Workspaces")}</Typography>
                    <Typography variant="caption" fontWeight={600}>{isAdmin && workspaces.length === 0 ? t("Default workspace (built-in)") : workspaces.length}</Typography>
                  </Stack>
                  <Stack direction="row" justifyContent="space-between">
                    <Typography variant="caption" color="text.secondary">{t("Role")}</Typography>
                    <Typography variant="caption" fontWeight={600}>{user?.role || "USER"}</Typography>
                  </Stack>
                </Stack>
              </Paper>

              {/* 右侧详细资料卡片 */}
              <Paper variant="outlined" sx={{ p: 3 }}>
                <Typography variant="subtitle1" mb={2.5}>
                  {t("Profile details")}
                </Typography>
                <Stack spacing={2.5}>
                  <TextField
                    label={t("Name")}
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    inputProps={{ maxLength: 64 }}
                    fullWidth
                  />
                <Box sx={{ display: "flex", justifyContent: "flex-end", pt: 1 }}>
                    <Button
                      variant="contained"
                      disabled={savingProfile || !name.trim() || name.trim() === (user?.name || "")}
                      onClick={saveProfile}
                    >
                      {savingProfile ? t("Saving...") : t("Save changes")}
                    </Button>
                  </Box>
                </Stack>
              </Paper>
            </Box>
          </Box>
        )}

        {/* Tab 1: Security 安全与改密（双栏充盈布局，杜绝留白） */}
        {tab === 1 && (
          <Box sx={{ p: 3 }}>
            <Box
              sx={{
                display: "grid",
                gridTemplateColumns: { xs: "1fr", md: "minmax(0, 1.2fr) minmax(0, 0.8fr)" },
                gap: 3,
                alignItems: "start",
              }}
            >
              {/* 左栏：改密表单卡片或管理员托管提示 */}
              <Paper variant="outlined" sx={{ p: 3 }}>
                <Typography variant="subtitle1" mb={2.5}>
                  {t("Change password")}
                </Typography>
                {isAdmin ? (
                  <Stack spacing={2}>
                    <Alert severity="info">
                      {t("The administrator password is configured via server environment variables (ADMIN_PASSWORD) and cannot be modified here.")}
                    </Alert>
                    <Paper variant="outlined" sx={{ p: 2, bgcolor: (theme) => theme.palette.mode === "dark" ? "grey.900" : "grey.50" }}>
                      <Typography variant="caption" color="text.secondary" fontWeight={600} display="block" mb={0.5}>
                        {t("Administrator account governance")}
                      </Typography>
                      <Typography variant="body2" color="text.secondary">
                        {t("Admin account credentials are fully managed by infrastructure orchestration (Docker Compose / K8s secrets) to prevent unauthorized tampering.")}
                      </Typography>
                    </Paper>
                  </Stack>
                ) : (
                  <Stack spacing={2.5}>
                    <TextField
                      type="password"
                      label={t("Old password")}
                      value={oldPassword}
                      onChange={(e) => setOldPassword(e.target.value)}
                      fullWidth
                    />
                    <TextField
                      type="password"
                      label={t("New password")}
                      value={newPassword}
                      onChange={(e) => setNewPassword(e.target.value)}
                      fullWidth
                      helperText={passwordTooLong ? t("Password exceeds the 72-byte (UTF-8) limit — about 24 Chinese characters or 72 ASCII characters") : undefined}
                      error={passwordTooLong}
                    />
                    <TextField
                      type="password"
                      label={t("Confirm new password")}
                      value={confirmPassword}
                      onChange={(e) => setConfirmPassword(e.target.value)}
                      onBlur={() => setConfirmTouched(true)}
                      fullWidth
                      helperText={passwordMismatch ? t("Passwords do not match") : ""}
                      error={passwordMismatch}
                    />

                    <Box sx={{ display: "flex", justifyContent: "flex-end", pt: 1 }}>
                      <Button
                        variant="contained"
                        disabled={savingPassword || !canSavePassword}
                        onClick={changePassword}
                      >
                        {savingPassword ? t("Saving...") : t("Save changes")}
                      </Button>
                    </Box>
                  </Stack>
                )}
              </Paper>

              {/* 右栏：安全要求与账户防护卡片（充盈信息，告别空白） */}
              <Stack spacing={2.5}>
                <Paper variant="outlined" sx={{ p: 2.5, bgcolor: (theme) => theme.palette.mode === "dark" ? "grey.900" : "grey.50" }}>
                  <Stack direction="row" spacing={1} alignItems="center" mb={1.5}>
                    <Iconify icon="eva:keypad-outline" size={20} sx={{ color: "primary.main" }} />
                    <Typography variant="subtitle2">
                      {t("Password requirements")}
                    </Typography>
                  </Stack>
                  <Stack spacing={1}>
                    {[
                      t("Between 6 and 64 characters"),
                      t("Maximum 72 bytes (UTF-8)"),
                      t("Supports letters, numbers, and symbols"),
                    ].map((item, idx) => (
                      <Stack key={idx} direction="row" spacing={1} alignItems="center">
                        <Iconify icon="eva:checkmark-circle-2-outline" size={16} sx={{ color: "success.main" }} />
                        <Typography variant="caption" color="text.secondary">
                          {item}
                        </Typography>
                      </Stack>
                    ))}
                  </Stack>
                </Paper>

                <Paper variant="outlined" sx={{ p: 2.5, bgcolor: (theme) => theme.palette.mode === "dark" ? "grey.900" : "grey.50" }}>
                  <Stack direction="row" spacing={1} alignItems="center" mb={1.5}>
                    <Iconify icon="eva:shield-outline" size={20} sx={{ color: "primary.main" }} />
                    <Typography variant="subtitle2">
                      {t("Account protection")}
                    </Typography>
                  </Stack>
                  <Stack spacing={1.5}>
                    <Box>
                      <Typography variant="caption" fontWeight={600} display="block">
                        {t("Session security")}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        {t("HttpOnly Cookie (XSS protected)")}
                      </Typography>
                    </Box>
                    <Box>
                      <Typography variant="caption" fontWeight={600} display="block">
                        {t("Brute-force protection")}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        {t("Throttling rate limit active")}
                      </Typography>
                    </Box>
                    <Box>
                      <Typography variant="caption" fontWeight={600} display="block">
                        {t("Access control")}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        {t("Workspace roles: Owner / Editor / Viewer")}
                      </Typography>
                    </Box>
                  </Stack>
                </Paper>
              </Stack>
            </Box>
          </Box>
        )}

        {/* Tab 2: Workspaces 工作区概览 */}
        {tab === 2 && (
          <Box sx={{ p: 3 }}>
            <Stack direction="row" justifyContent="space-between" alignItems="center" mb={2}>
              <Typography variant="subtitle1">
                {t("My workspaces")} ({isAdmin && workspaces.length === 0 ? t("Default workspace (built-in)") : workspaces.length})
              </Typography>
            </Stack>
            <TableContainer className="embedded-table-wrap">
              <Table size="small">
                <TableHead>
                  <TableRow>
                    <TableCell>{t("Workspace")}</TableCell>
                    <TableCell>{t("Role")}</TableCell>
                    <TableCell>{t("Status")}</TableCell>
                    <TableCell align="right">{t("Actions")}</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {workspaces.map((ws) => {
                    const isCurrent = ws.id === workspace?.id;
                    return (
                      <TableRow key={ws.id} hover selected={isCurrent}>
                        <TableCell>
                          <Stack direction="row" alignItems="center" spacing={1.5}>
                            <Avatar
                              sx={{
                                width: 28,
                                height: 28,
                                fontSize: 13,
                                fontWeight: 700,
                                bgcolor: "primary.lighter",
                                color: (theme) => theme.palette.mode === "dark" ? "primary.lighter" : "primary.dark",
                              }}
                            >
                              {ws.name.slice(0, 1).toUpperCase()}
                            </Avatar>
                            <Typography fontWeight={isCurrent ? 700 : 500}>{ws.name}</Typography>
                          </Stack>
                        </TableCell>
                        <TableCell>
                          <Chip
                            size="small"
                            variant="outlined"
                            label={t(ws.role === "OWNER" ? "Owner" : ws.role === "EDITOR" ? "Editor" : "Viewer")}
                          />
                        </TableCell>
                        <TableCell>
                          {isCurrent ? (
                            <Chip size="small" color="primary" icon={<Iconify icon="eva:checkmark-circle-2-outline" size={20} />} label={t("Current workspace")} />
                          ) : (
                            <Typography variant="caption" color="text.secondary">-</Typography>
                          )}
                        </TableCell>
                        <TableCell align="right">
                          {!isCurrent && (
                            <Button
                              size="small"
                              color="inherit"
                              sx={{ minWidth: 0, px: 1, fontWeight: 600 }}
                              onClick={() => {
                                setWorkspace(ws);
                                window.location.reload();
                              }}
                            >
                              {t("Switch")}
                            </Button>
                          )}
                        </TableCell>
                      </TableRow>
                    );
                  })}
                </TableBody>
              </Table>
            </TableContainer>
          </Box>
        )}

        {/* Tab 3: Preferences 界面偏好 */}
        {tab === 3 && (
          <Box sx={{ p: 3 }}>
            <Paper variant="outlined" sx={{ p: 3 }}>
              <Typography variant="subtitle1" mb={2.5}>
                {t("Interface preferences")}
              </Typography>
              <Stack direction="row" alignItems="center" justifyContent="space-between" spacing={2}>
                <Box>
                  <Typography variant="body2" fontWeight={600}>{t("Dense tables")}</Typography>
                  <Typography variant="caption" color="text.secondary">{t("Show lists and tables with compact row heights.")}</Typography>
                </Box>
                <Switch checked={dense} onChange={(e) => applyDense(e.target.checked)} inputProps={{ "aria-label": t("Dense tables") }} />
              </Stack>
            </Paper>
          </Box>
        )}
      </Paper>
    </Page>
  );
}
/** 平台公告展示位：GET /api/announcements/active——有启用中的公告才渲染 Alert 栈（info），无则零渲染。 */
function PlatformAnnouncements() {
  const { t } = useI18n();
  const [items, setItems] = useState<Announcement[] | null>(null);
  useEffect(() => {
    let current = true;
    announcementApi
      .active()
      .then((data) => { if (current) setItems(data.items ?? []); })
      .catch(() => { if (current) setItems([]); });
    return () => { current = false; };
  }, []);
  if (!items || items.length === 0) return null;
  return (
    <Box className="platform-announcements" sx={{ mb: 3 }} aria-label={t("Platform announcements")}>
      <Typography variant="subtitle2" sx={{ mb: 1.5 }}>
        {t("Platform announcements")}
      </Typography>
      <Stack spacing={1.5}>
        {items.map((item) => (
          <Alert key={item.id} severity="info">
            <Typography variant="subtitle2" fontWeight={700}>{item.title}</Typography>
            <Typography variant="body2" sx={{ whiteSpace: "pre-line" }}>{item.content}</Typography>
          </Alert>
        ))}
      </Stack>
    </Box>
  );
}
