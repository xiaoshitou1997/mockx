import { Iconify } from "../components/iconify";
import {
  Alert, AppBar, Box, Button, ButtonBase, Divider, Drawer, GlobalStyles, IconButton, List,
  ListItem, ListItemButton, Paper, Stack, Toolbar, Typography,
} from "@mui/material";
import { ReactNode, useEffect, useState } from "react";
import { Navigate, useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../auth";
import { useI18n } from "../i18n";
import { useSettings, varAlpha } from "../theme";
import { SettingsDrawer } from "../shared/components/SettingsDrawer";
import { WorkspaceDialog, WorkspaceSettingsDialog } from "../shared/components/WorkspaceDialogs";
import { AccountPopover, LanguagePopover, Searchbar, WorkspacesPopover } from "./HeaderPopovers";
import { Logo, NotificationsPopover, Scrollbar } from "../components/Minimal";

/**
 * 外壳布局移植自 minimal-ui-kit (MIT) layouts/dashboard：
 * 固定左侧栏（--layout-nav-vertical-width）+ CSS 变量 + 头部右侧 popover 组。
 */

const LAYOUT_QUERY = "lg"; // min-width: 1200px 起显示桌面侧栏

// 权限树页面节点的图标键 → 图标组件（文案由前端 i18n 按 labelKey 渲染，与后端下发的键一一对应）
const NAV_ICONS: Record<string, string> = {
  dashboard: "eva:home-outline",
  servers: "eva:hard-drive-outline",
  "request-logs": "eva:file-text-outline",
  "audit-logs": "eva:clock-outline",
  conversations: "eva:message-square-outline",
  templates: "eva:layers-outline",
  "api-keys": "eva:keypad-outline",
  users: "eva:people-outline",
  roles: "eva:shield-outline",
};

function Shell({ children }: { children: ReactNode }) {
  const { locale, t } = useI18n();
  const { mode, toggleColorMode, stretch } = useSettings();
  const { user, can, isAdmin, logout, workspace, setWorkspace, backendDown } = useAuth();
  const nav = useNavigate();
  const location = useLocation();
  const [open, setOpen] = useState(false);
  // 折叠状态持久化（minimals 付费版实测：刷新保持）
  const [collapsed, setCollapsed] = useState(() => localStorage.getItem("mockx_nav_collapsed") === "1");
  useEffect(() => { localStorage.setItem("mockx_nav_collapsed", collapsed ? "1" : "0"); }, [collapsed]);
  const [workspaceDialogOpen, setWorkspaceDialogOpen] = useState(false);
  const [settingsDialogOpen, setSettingsDialogOpen] = useState(false);

  // 导航来自后端下发的权限树页面节点（GET /api/auth/me 的 navigation 字段）：菜单不再在前端另立一棵树
  const items: [string, string, string][] = (user?.navigation ?? []).map((entry) => [
    NAV_ICONS[entry.iconKey] ?? "eva:hard-drive-outline",
    t(entry.labelKey),
    entry.route,
  ] as [string, string, string]);

  // 路由变化关闭移动端抽屉（minimal NavMobile 行为）
  useEffect(() => { setOpen(false); }, [location.pathname]);

  const isActive = (path: string) =>
    location.pathname === path
    || (path === "/servers" && (location.pathname.startsWith("/servers/") || location.pathname.startsWith("/endpoints/")))
    || (path === "/conversations" && location.pathname.startsWith("/conversations/"));

  /** minimal NavContent：Logo + 折叠按钮 → 导航列表 → 底部账户；工作区切换器已上移至头部 */
  const navContent = (footer?: ReactNode, isCollapsed = false) => (
    <>
      <Box sx={{ px: 1.5, pt: 0.5, pb: 1, display: "flex", alignItems: "center", justifyContent: isCollapsed ? "center" : "space-between" }}>
        <Logo />
        {!isCollapsed ? (
          <IconButton size="small" aria-label={t("Collapse sidebar")} onClick={() => setCollapsed(true)} sx={{ width: 26, height: 26 }}>
            <Iconify icon="eva:arrow-ios-back-outline" size={18} />
          </IconButton>
        ) : (
          <IconButton size="small" aria-label={t("Expand sidebar")} onClick={() => setCollapsed(false)} sx={{ width: 26, height: 26 }}>
            <Iconify icon="eva:arrow-ios-forward-outline" size={18} />
          </IconButton>
        )}
      </Box>

      <Box component="nav" sx={{ display: "flex", flex: "1 1 auto", flexDirection: "column", minHeight: 0 }}>
        {!isCollapsed && <Typography className="nav-section-label">{t("Workspace")}</Typography>}
        <Scrollbar sx={{ minHeight: 0, flex: "1 1 auto" }}>
        <Box component="ul" sx={{ gap: 0.5, display: "flex", flexDirection: "column" }}>
          {items.map(([icon, label, path]) => {
            const active = isActive(path);
            return (
              <ListItem key={path} disableGutters disablePadding sx={{ display: "list-item" }}>
                <ListItemButton
                  disableGutters
                  onClick={() => nav(path)}
                  sx={{
                    pl: isCollapsed ? 0 : 2, py: 1, gap: 2, pr: isCollapsed ? 0 : 1.5, borderRadius: 1,
                    justifyContent: isCollapsed ? "center" : "flex-start",
                    typography: "body2", fontWeight: "fontWeightMedium",
                    color: "text.secondary", minHeight: 44,
                    ...(active && {
                      fontWeight: 600,
                      color: mode === "dark" ? "primary.light" : "primary.main",
                      bgcolor: (theme) => varAlpha(theme.palette.primary.main, 0.08),
                      "&:hover": { bgcolor: (theme) => varAlpha(theme.palette.primary.main, 0.16) },
                    }),
                  }}
                  aria-current={active ? "page" : undefined}
                >
                  <Box component="span" sx={{ width: 24, height: 24, flex: "0 0 auto" }}><Iconify icon={icon} size={22} /></Box>
                  {!isCollapsed && <Box component="span" sx={{ flexGrow: 1 }}>{label}</Box>}
                </ListItemButton>
              </ListItem>
            );
          })}
        </Box>
        </Scrollbar>
      </Box>

      <Stack spacing={0.5} sx={{ pb: 1 }}>
        {can("workspace:page:create") && (
          <ButtonBase
            onClick={() => setWorkspaceDialogOpen(true)}
            title={t("+ Workspace")}
            sx={{ px: isCollapsed ? 0 : 2, height: 40, borderRadius: 0.75, typography: "body2", fontWeight: 600, color: "text.secondary", justifyContent: isCollapsed ? "center" : "flex-start" }}
          >
            <Iconify icon="eva:grid-outline" size={24} />
            {!isCollapsed && <Box component="span" sx={{ ml: 2 }}>{t("+ Workspace")}</Box>}
          </ButtonBase>
        )}
        {workspace?.role === "OWNER" && (
          <ButtonBase
            onClick={() => setSettingsDialogOpen(true)}
            title={t("Settings")}
            sx={{ px: isCollapsed ? 0 : 2, height: 40, borderRadius: 0.75, typography: "body2", fontWeight: 600, color: "text.secondary", justifyContent: isCollapsed ? "center" : "flex-start" }}
          >
            <Iconify icon="eva:shield-outline" size={24} />
            {!isCollapsed && <Box component="span" sx={{ ml: 2 }}>{t("Settings")}</Box>}
          </ButtonBase>
        )}
      </Stack>
      {footer}
    </>
  );

  /** 移动端抽屉内的账户区（桌面端账户在头部） */
  const mobileAccountFooter = (
    <Box sx={{ pt: 1 }}>
      <Divider sx={{ borderStyle: "dashed", mb: 1 }} />
      <Stack direction="row" alignItems="center" spacing={1.25} sx={{ px: 1, py: 0.5 }}>
        <AccountAvatar />
        <Box sx={{ minWidth: 0 }}>
          <Typography variant="subtitle2" noWrap>{user?.name || user?.username}</Typography>
        </Box>
      </Stack>
    </Box>
  );

  return (
    <Box className="app-shell" sx={{ "&&": { bgcolor: (theme) => theme.palette.mode === "light" ? theme.palette.background.paper : theme.palette.background.default } }}>
      <GlobalStyles
        styles={{
          body: {
            "--layout-nav-vertical-width": collapsed ? "88px" : "300px",
            "--layout-nav-mobile-width": "288px",
            "--layout-header-mobile-height": "64px",
            "--layout-header-desktop-height": "72px",
          },
        }}
      />
      {/* 移动端抽屉导航 */}
      <Drawer
        variant="temporary"
        open={open}
        onClose={() => setOpen(false)}
        sx={{
          display: { xs: "block", [LAYOUT_QUERY]: "none" },
          [`& .MuiDrawer-paper`]: { pt: 2.5, px: 2.5, width: "var(--layout-nav-mobile-width)" },
        }}
      >
        {navContent(mobileAccountFooter, false)}
      </Drawer>

      {/* 桌面固定侧栏（minimal NavDesktop） */}
      <Box
        sx={{
          pt: 2.5, px: 2.5, top: 0, left: 0, height: 1,
          display: { xs: "none", [LAYOUT_QUERY]: "flex" },
          position: "fixed", flexDirection: "column",
          zIndex: (theme) => theme.zIndex.drawer + 1,
          width: "var(--layout-nav-vertical-width)",
          borderRight: (theme) => `1px solid ${varAlpha(theme.palette.grey[500], 0.08)}`,
          bgcolor: "background.default",
        }}
      >
        {navContent(undefined, collapsed)}
      </Box>

      {/* 主内容列（侧栏让位 minimal sidebarContainer 模式） */}
      <Box
        sx={{
          display: "flex", flex: "1 1 auto", flexDirection: "column", minWidth: 0,
          pl: { [LAYOUT_QUERY]: "var(--layout-nav-vertical-width)" },
          transition: "padding-left 120ms linear",
        }}
      >
        <AppBar position="sticky" color="transparent" elevation={0} className="app-header">
          <Toolbar sx={{ minHeight: { xs: "var(--layout-header-mobile-height)", md: "var(--layout-header-desktop-height)" }, gap: 0.75 }}>
            <IconButton onClick={() => setOpen(true)} aria-label={t("Open navigation")} sx={{ mr: 1, display: { xs: "inline-flex", [LAYOUT_QUERY]: "none" } }}>
              <Iconify icon="eva:menu-2-outline" size={24} />
            </IconButton>
            {/* admin 为纯管理角色（无工作区业务）：头部不出现工作区选择器 */}
            {!isAdmin && <WorkspacesPopover />}
            <Searchbar />
            <Box sx={{ flexGrow: 1 }} />
            <Box sx={{ display: "flex", alignItems: "center", gap: { xs: 0, sm: 0.75 } }}>
              <NotificationsPopover />
              <IconButton
                onClick={toggleColorMode}
                aria-label={t(mode === "light" ? "Switch to dark mode" : "Switch to light mode")}
                title={t(mode === "light" ? "Switch to dark mode" : "Switch to light mode")}
              >
                {mode === "light" ? <Iconify icon="eva:moon-outline" size={24} /> : <Iconify icon="eva:sun-outline" size={24} />}
              </IconButton>
              <LanguagePopover />
              {/* 联邦登出必须整页跳转 IdP：用 window.location（组件内 location 是 router Location，无 assign） */}
              <AccountPopover onLogout={() => { logout().then((oidcEndSessionUrl) => { if (oidcEndSessionUrl) { window.location.assign(oidcEndSessionUrl); return } nav("/login"); }) }} />
            </Box>
          </Toolbar>
        </AppBar>

        {/* 后端不可用：会话保留 + 每 8s 自动重试，恢复后自动消失（2026-09-17 裁决） */}
        {backendDown && (
          <Alert severity="error" variant="outlined" className="backend-down-banner"
            sx={{ mx: { xs: 2, [LAYOUT_QUERY]: 3 }, mt: 1.5, borderRadius: 2, bgcolor: "background.paper" }}>
            {t("Cannot reach the server. Retrying automatically — your session is preserved.")}
          </Alert>
        )}

        {/* 键盘可达：首个 Tab 停靠点直达主内容（WCAG 2.4.1 绕过块） */}
        <Box component="a" href="#main-content" className="skip-link">
          {t("Skip to main content")}
        </Box>

        <Box component="main" id="main-content" className="main" sx={{ px: { xs: 2, sm: 3, md: 4 }, pt: 1, pb: 6, maxWidth: stretch ? "none" : 1440, mx: "auto", width: "100%" }}>
          {/* 2026-09-20 裁决：admin 为纯管理角色——无工作区时不显示建工作区引导，直接进入全平台只读浏览 */}
        {!workspace && can("workspace:page:create") ? (
            <Stack alignItems="center" justifyContent="center" sx={{ minHeight: "70vh", p: 3 }}>
              <Paper variant="outlined" sx={{ p: 5, maxWidth: 460, textAlign: "center" }}>
                <Iconify icon="eva:grid-outline" size={56} sx={{ color: "text.secondary", mb: 1 }} />
                <Typography variant="h5" fontWeight={700} gutterBottom>{t("Create your first workspace")}</Typography>
                <Typography variant="body2" color="text.secondary" sx={{ mb: 3 }}>
                  {t("Workspace is where your servers, endpoints, and scenes live. Create one to get started.")}
                </Typography>
                <Button variant="contained" size="large" startIcon={<Iconify icon="eva:grid-outline" size={20} />} onClick={() => setWorkspaceDialogOpen(true)}>
                  {t("New workspace")}
                </Button>
              </Paper>
            </Stack>
          ) : children}
        </Box>
      </Box>

      <WorkspaceDialog open={workspaceDialogOpen} onClose={() => setWorkspaceDialogOpen(false)} />
      <WorkspaceSettingsDialog open={settingsDialogOpen} onClose={() => setSettingsDialogOpen(false)} />
      <SettingsDrawer />
    </Box>
  );
}

function AccountAvatar() {
  const { user } = useAuth();
  return (
    <Box
      sx={{
        width: 36, height: 36, borderRadius: "50%", display: "grid", placeItems: "center",
        bgcolor: "primary.lighter", color: "primary.dark", fontWeight: 700, fontSize: 14,
      }}
    >
      {(user?.name || user?.username || "M").slice(0, 1).toUpperCase()}
    </Box>
  );
}

export function Protected({
  children,
  permission,
}: {
  children: ReactNode;
  permission?: string;
}) {
  const { user, can } = useAuth();
  const { t } = useI18n();
  const location = useLocation();
  if (!user) {
    // 记录来源页：登录成功后由 AuthPage 读取 state.from 回跳
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  }
  if (permission && !can(permission)) {
    // 已登录但无该页权限：显式提示，不再静默跳转（PRD §4.5 体验要求）
    return (
      <Shell>
        <Paper sx={{ p: 6, textAlign: "center", m: 3, border: 0, borderRadius: "16px", boxShadow: (t) => t.customShadows.card }}>
          <Typography variant="h5" fontWeight={700} gutterBottom>{t("No access to this page")}</Typography>
          <Typography color="text.secondary" sx={{ mb: 3 }}>{t("Your account does not have permission to view this page. Contact an administrator if you need access.")}</Typography>
          <Button variant="contained" onClick={() => { window.location.href = window.location.origin + "/servers"; }}>{t("Back to servers")}</Button>
        </Paper>
      </Shell>
    );
  }
  return <Shell>{children}</Shell>;
}
