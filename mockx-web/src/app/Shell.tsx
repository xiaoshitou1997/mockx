import { EllipsisText } from '../shared/components/EllipsisText';
import { Iconify } from "../components/iconify";
import {
  Alert, AppBar, Box, Button, ButtonBase, Collapse, Divider, Drawer, GlobalStyles, IconButton, List, Tooltip,
  ListItem, ListItemButton, Paper, Stack, Toolbar, Typography,
} from "@mui/material";
import { ReactNode, useEffect, useMemo, useState } from "react";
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
  const { user, isAdmin, logout, workspace, setWorkspace, backendDown, sessionRestoring } = useAuth();
  const nav = useNavigate();
  const location = useLocation();
  const [open, setOpen] = useState(false);
  // 折叠状态持久化（minimals 付费版实测：刷新保持）
  const [collapsed, setCollapsed] = useState(() => localStorage.getItem("mockx_nav_collapsed") === "1");
  useEffect(() => { localStorage.setItem("mockx_nav_collapsed", collapsed ? "1" : "0"); }, [collapsed]);
  const [workspaceDialogOpen, setWorkspaceDialogOpen] = useState(false);
  const [settingsDialogOpen, setSettingsDialogOpen] = useState(false);
  // 分组可折叠（设计稿 §2 树形导航）：状态持久化 localStorage，默认全展开
  const [collapsedGroups, setCollapsedGroups] = useState<Record<string, boolean>>(() => {
    try { return JSON.parse(localStorage.getItem("mockx.nav-collapsed-groups") || "{}") as Record<string, boolean>; } catch { return {}; }
  });
  const toggleGroup = (key: string) => setCollapsedGroups((prev) => {
    const next = { ...prev, [key]: !prev[key] };
    try { localStorage.setItem("mockx.nav-collapsed-groups", JSON.stringify(next)); } catch { /* 持久化失败不阻断 */ }
    return next;
  });

  // 导航来自后端下发的权限树页面节点（GET /api/auth/me 的 navigation 字段）：菜单不再在前端另立一棵树。
  // M1 分组化：navigation 带 groupLabelKey（V23 分组目录），按后端顺序分组渲染（第 1 层=分组标签，第 2 层=页面项）。
  const groups = useMemo(() => {
    const order: string[] = [];
    const byGroup = new Map<string, [string, string, string][]>();
    for (const entry of user?.navigation ?? []) {
      if (isAdmin) continue; // 方案 A+：管理台角色不见业务菜单（角色互斥）
      const g = entry.groupLabelKey ?? "";
      if (!byGroup.has(g)) { byGroup.set(g, []); order.push(g); }
      byGroup.get(g)!.push([
        NAV_ICONS[entry.iconKey] ?? "eva:hard-drive-outline",
        t(entry.labelKey),
        entry.route,
      ] as [string, string, string]);
    }
    const groups = order.map((g) => ({ key: g, label: g ? t(g) : "", items: byGroup.get(g)! }));
    // R1' 合表：管理视图融入同一侧栏（同一页面零跳转）；动线分离（设计稿 §1）——菜单按角色互斥。
    // 管理面拍扁（2026-12-19 二次裁决）：无分组纯名词，与用户面同一设计语言；管理台身份由头部「管理台」徽标表达
    if (isAdmin) {
      groups.push(
        { key: "admin-overview", label: t("Overview"), items: [
          ["eva:home-outline", t("Dashboard"), "/admin/dashboard"],
        ] as [string, string, string][] },
        { key: "admin-identity", label: t("Identity & organization"), items: [
          ["eva:people-outline", t("Users"), "/admin/users"],
          ["eva:folder-outline", t("Workspaces"), "/admin/workspaces"],
        ] as [string, string, string][] },
        { key: "admin-governance", label: t("Governance"), items: [
          ["eva:clock-outline", t("Audit logs"), "/admin/audit"],
        ] as [string, string, string][] },
        { key: "admin-operations", label: t("Operations"), items: [
          ["eva:settings-outline", t("Settings"), "/admin/settings"],
        ] as [string, string, string][] },
      );
    }
    return groups;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user?.navigation, locale, isAdmin]);

  // 路由变化关闭移动端抽屉（minimal NavMobile 行为）
  useEffect(() => { setOpen(false); }, [location.pathname]);

  const isActive = (path: string) =>
    location.pathname === path
    || (path === "/servers" && (location.pathname.startsWith("/servers/") || location.pathname.startsWith("/endpoints/")))
    || (path === "/conversations" && location.pathname.startsWith("/conversations/"))
    || (path.startsWith("/admin") && location.pathname === path);

  /** minimal NavContent：Logo + 折叠按钮 → 导航列表 → 底部账户；工作区切换器已上移至头部 */
  const navContent = (footer?: ReactNode, isCollapsed = false) => (
    <>
      <Box sx={{ px: 1.5, pt: 0.5, pb: 1, display: "flex", alignItems: "center", justifyContent: isCollapsed ? "center" : "space-between" }}>
        {isCollapsed ? (
          <Tooltip title={t("Expand sidebar")}>
            <IconButton
              size="small"
              aria-label={t("Expand sidebar")}
              onClick={() => setCollapsed(false)}
              sx={{ width: 36, height: 36, borderRadius: 1 }}
            >
              <Iconify icon="eva:arrow-ios-forward-outline" size={18} />
            </IconButton>
          </Tooltip>
        ) : (
          <>
            <Box sx={{ display: "flex", alignItems: "center", gap: 1, minWidth: 0 }}>
              <Logo />
            </Box>
            <IconButton size="small" aria-label={t("Collapse sidebar")} onClick={() => setCollapsed(true)} sx={{ width: 26, height: 26 }}>
              <Iconify icon="eva:arrow-ios-back-outline" size={18} />
            </IconButton>
          </>
        )}
      </Box>

      <Box component="nav" sx={{ display: "flex", flex: "1 1 auto", flexDirection: "column", minHeight: 0 }}>
        <Scrollbar sx={{ minHeight: 0, flex: "1 1 auto" }}>
        <Box component="ul" sx={{ gap: 0.5, display: "flex", flexDirection: "column" }}>
          {groups.map((group) => (
            <Box component="li" key={group.key || "ungrouped"} sx={{ display: "list-item", listStyle: "none" }}>
              {!isCollapsed && group.label && (
              <ButtonBase
                className="nav-section-label"
                onClick={() => toggleGroup(group.key || "ungrouped")}
                aria-expanded={!collapsedGroups[group.key || "ungrouped"]}
                aria-label={group.label}
                sx={{ height: 34, pl: 2, pr: 1.5, width: 1, justifyContent: "space-between", alignItems: "center", typography: "body2", fontWeight: 600, color: "text.secondary", textTransform: "none" }}
              >
                {group.label}
                <Iconify icon={collapsedGroups[group.key || "ungrouped"] ? "eva:arrow-ios-downward-outline" : "eva:arrow-ios-upward-outline"} size={18} />
              </ButtonBase>
              )}
              <Collapse in={isCollapsed || !collapsedGroups[group.key || "ungrouped"]} sx={{ display: "flex", flexDirection: "column" }}>
              <Box component="ul" sx={{ gap: 0.5, display: "flex", flexDirection: "column" }}>
              {group.items.map(([icon, label, path]) => {
                const active = isActive(path);
                return (
                  <ListItem key={path} disableGutters disablePadding sx={{ display: "list-item" }}>
                    <ListItemButton
                      disableGutters
                      onClick={() => nav(path)}
                      sx={{
                        pl: isCollapsed ? 0 : 4, py: 0.5, gap: 2, pr: isCollapsed ? 0 : 1.5, borderRadius: 1,
                        justifyContent: isCollapsed ? "center" : "flex-start",
                        typography: "body2", fontWeight: "fontWeightMedium",
                        color: "text.secondary", minHeight: 36,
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
              </Collapse>
            </Box>
          ))}
        </Box>
        </Scrollbar>
      </Box>

      <Stack spacing={0.5} sx={{ pb: 1 }}>
          {!isAdmin && <ButtonBase
            onClick={() => setWorkspaceDialogOpen(true)}
            aria-label={t("+ Workspace")}
            title={t("+ Workspace")}
            sx={{ px: isCollapsed ? 0 : 2, height: 40, borderRadius: 0.75, typography: "body2", fontWeight: 600, color: "text.secondary", justifyContent: isCollapsed ? "center" : "flex-start" }}
          >
            <Iconify icon="eva:grid-outline" size={24} />
            {!isCollapsed && <Box component="span" sx={{ ml: 2 }}>{t("+ Workspace")}</Box>}
          </ButtonBase>}
        {!isAdmin && workspace?.role === "OWNER" && (
          <ButtonBase
            onClick={() => setSettingsDialogOpen(true)}
            aria-label={t("Settings")}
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
          <EllipsisText variant="subtitle2">{user?.name || user?.username}</EllipsisText>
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
            {/* admin 为纯管理角色：头部不出现工作区选择器与业务搜索 */}
            {!isAdmin && <WorkspacesPopover />}
            {!isAdmin && <Searchbar />}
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
              <AccountPopover onLogout={() => { logout().then(() => nav("/login")); }} />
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

        <Box component="main" id="main-content" key={location.pathname} className="main page-enter" sx={{ px: { xs: 2, sm: 3, md: 4 }, pt: 1, pb: 6, maxWidth: stretch ? "none" : 1440, mx: "auto", width: "100%" }}>
{/* R1' 合表改向（方案2原话）：管理员=特权用户，建工作区引导/入口对全员常显 */}
{sessionRestoring ? null /* 会话恢复中不渲染空态，防刷新闪「创建工作区」（HLD §6.12 族 2） */ : !workspace ? (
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

/** 管理面守卫：role ∈ SUPER/OPS/AUDITOR 才渲染；其余回用户面仪表盘（合表改向：管理视图在主 Shell 内）。 */
export function RequireAdmin({ children }: { children: ReactNode }) {
  const { isAdmin, user } = useAuth();
  if (!user) return <Navigate to="/login" replace state={{ from: locationPath() }} />;
  if (!isAdmin) return <Navigate to="/dashboard" replace />;
  return <>{children}</>;
}

function locationPath() {
  return typeof window !== "undefined" ? window.location.pathname + window.location.search : "/";
}

export function Protected({
  children,
}: {
  children: ReactNode;
}) {
  // R1' RBAC 退役：permission 属性删除，仅判登录（页面可见性由后端 navigation 下发与 Service 层业务约束承载）
  const { user } = useAuth();
  const location = useLocation();
  if (!user) {
    // 记录来源页：登录成功后由 AuthPage 读取 state.from 回跳
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  }
  return <Shell>{children}</Shell>;
}
