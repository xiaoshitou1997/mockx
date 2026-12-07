import { Fragment, useEffect, useMemo, useState } from "react";
import { Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, FormControlLabel, Checkbox, IconButton, InputAdornment, Alert, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography } from "@mui/material";
import { Add, DeleteOutline, EditOutlined, LockOutlined, SearchOutlined } from "@mui/icons-material";
import { Role, roleApi } from "../../api";
import { EmptyRow, Page, notify } from "../../shared/components/Page";
import { useI18n } from "../../i18n";
import { usePageTitle } from "../../shared/usePageTitle";
import { useNotification } from "../../shared/components/Notification";

/**
 * 角色管理页（RBAC，2026-09-16）：
 * - 权限为系统内置枚举（不可新增权限类型），角色的权限集从内置枚举中勾选
 * - ADMIN 系统内置超管：不可删除/重命名/改权限（后端 403 双保险）
 * - 自定义角色：可新建/重命名/删除（被用户引用时删除被拒）
 * 2026-11-15 产品化改造：权限按业务域分组 + 中文文案 + 域内全选 + 登录后可见菜单预览，
 * 替代原「裸枚举双列平铺」（HLD §6 走查结论：数据模型不等于用户心智）。
 */

// 权限业务域分组（与后端 Permission.java 的域注释一一对应，顺序 = 建角色的使用频率）
const PERMISSION_GROUPS: { titleKey: string; perms: string[] }[] = [
  { titleKey: "Servers", perms: ["server:list", "server:detail", "server:list:create", "server:list:import", "server:detail:update", "server:detail:delete", "server:detail:start", "server:detail:stop", "server:detail:restart", "server:detail:clone", "server:detail:export"] },
  { titleKey: "Endpoints & scenes", perms: ["endpoint:page", "endpoint:page:create", "endpoint:page:update", "endpoint:page:delete", "scene:page", "scene:page:create", "scene:page:update", "scene:page:delete"] },
  { titleKey: "Templates", perms: ["template:list", "template:list:create", "template:list:instantiate", "template:list:import", "template:list:delete"] },
  { titleKey: "Conversations & AI", perms: ["conversation:list", "conversation:list:create", "conversation:list:chat", "conversation:list:rename", "conversation:list:archive", "conversation:list:restore", "conversation:list:delete", "conversation:list:manage_plan"] },
  { titleKey: "Logs & keys", perms: ["request_log:list", "audit:list", "api_key:list", "api_key:list:create", "api_key:list:revoke", "platform:script", "platform:llm"] },
  { titleKey: "Workspaces", perms: ["workspace:page", "workspace:page:create", "workspace:page:rename", "workspace:page:transfer", "workspace:page:delete", "workspace:page:manage_members"] },
  { titleKey: "User management", perms: ["user:list", "user:list:create", "user:list:update", "user:list:enable", "user:list:disable", "user:list:reset_password"] },
  { titleKey: "Roles & platform", perms: ["role:list", "role:list:create", "role:list:update", "role:list:delete", "platform:dashboard", "platform:dashboard:view_all", "platform:diameter_dict", "platform:diameter_dict:manage", "server:manage", "server:manage:view_all"] },
];

// 登录后可见菜单 = 权限树的页面节点（与后端下发的导航同一套权限点）
const MENU_PREVIEW: { perm: string | null; labelKey: string }[] = [
  { perm: "platform:dashboard", labelKey: "Dashboard" },
  { perm: "server:list", labelKey: "Servers" },
  { perm: "request_log:list", labelKey: "Request logs" },
  { perm: "audit:list", labelKey: "Audit logs" },
  { perm: "conversation:list", labelKey: "Conversations" },
  { perm: "template:list", labelKey: "Templates" },
  { perm: "api_key:list", labelKey: "API keys" },
  { perm: "user:list", labelKey: "Users" },
  { perm: "role:list", labelKey: "Roles" },
];

// 权限代码 → 英文词条 key（中文翻译统一在 i18n.tsx）
const PERMISSION_LABELS: Record<string, string> = {
  "user:list": "View users",
  "user:list:create": "Create users",
  "user:list:update": "Edit users",
  "user:list:enable": "Enable/disable users",
  "user:list:disable": "Enable/disable users",
  "user:list:reset_password": "Reset user passwords",
  "role:list": "View roles",
  "role:list:create": "Create roles",
  "role:list:update": "Edit role permissions",
  "role:list:delete": "Delete roles",
  "platform:dashboard:view_all": "Admin dashboard",
  "server:manage:view_all": "View all servers (cross-workspace)",
  "server:manage": "View all servers (cross-workspace)",
  "platform:dashboard": "Dashboard",
  "platform:diameter_dict": "View Diameter dictionary",
  "server:list": "List servers",
  "server:detail": "View server details",
  "server:list:create": "Create servers",
  "server:list:import": "Import servers",
  "server:detail:update": "Edit servers",
  "server:detail:delete": "Delete servers",
  "server:detail:start": "Start/stop servers",
  "server:detail:stop": "Start/stop servers",
  "server:detail:restart": "Start/stop servers",
  "server:detail:clone": "Clone servers",
  "server:detail:export": "Export servers",
  "endpoint:page": "Manage endpoints",
  "endpoint:page:create": "Manage endpoints",
  "endpoint:page:update": "Manage endpoints",
  "endpoint:page:delete": "Manage endpoints",
  "scene:page": "Manage scenes",
  "scene:page:create": "Manage scenes",
  "scene:page:update": "Manage scenes",
  "scene:page:delete": "Manage scenes",
  "workspace:page": "View workspaces",
  "workspace:page:create": "Create workspaces",
  "workspace:page:rename": "Rename workspaces",
  "workspace:page:transfer": "Transfer workspaces",
  "workspace:page:delete": "Delete workspaces",
  "workspace:page:manage_members": "Manage workspace members",
  "conversation:list": "View conversations",
  "conversation:list:create": "Create conversations",
  "conversation:list:chat": "Chat in conversations",
  "conversation:list:rename": "Rename conversations",
  "conversation:list:archive": "Archive conversations",
  "conversation:list:restore": "Restore conversations",
  "conversation:list:delete": "Delete conversations",
  "conversation:list:manage_plan": "Execute mock plans",
  "template:list": "View templates",
  "template:list:create": "Create templates",
  "template:list:instantiate": "Instantiate templates",
  "template:list:import": "Import templates",
  "template:list:delete": "Delete templates",
  "request_log:list": "View request logs",
  "audit:list": "View audit logs",
  "api_key:list": "Manage API keys",
  "api_key:list:create": "Manage API keys",
  "api_key:list:revoke": "Manage API keys",
  "platform:script": "View script languages",
  "platform:llm": "View LLM capabilities",
};

export function Roles() {
  const { t, locale } = useI18n();
  usePageTitle(t("Roles"));
  const { notifyError, notifySuccess } = useNotification();
  const [roles, setRoles] = useState<Role[]>([]);
  const [permissions, setPermissions] = useState<string[]>([]);
  const [expanded, setExpanded] = useState<number | null>(null);
  const [form, setForm] = useState<{ id?: number; name: string; description: string; permissions: string[] } | undefined>();
  const [removeTarget, setRemoveTarget] = useState<Role | null>(null);
  const [saving, setSaving] = useState(false);
  const [removing, setRemoving] = useState(false);
  const [permSearch, setPermSearch] = useState("");

  // 权限文案：中文优先，代码只作辅助说明（不再裸露给用户）
  const permLabel = (code: string) => t(PERMISSION_LABELS[code] || code);
  const load = () => notify(Promise.all([roleApi.list(), roleApi.permissions()]).then(([nextRoles, nextPermissions]) => {
    setRoles(nextRoles.items);
    setPermissions(nextPermissions);
  }), () => {}, notifyError);
  useEffect(() => { load(); }, []);

  const openCreate = () => { setPermSearch(""); setForm({ name: "", description: "", permissions: [] }); };
  const openEdit = (role: Role) => { setPermSearch(""); setForm({ id: role.id, name: role.name, description: role.description || "", permissions: [...(role.permissions || [])] }); };

  const saveRole = () => {
    if (!form || saving || !form.name.trim()) return;
    setSaving(true);
    const calls: Promise<unknown>[] = [];
    if (form.id) {
      // 权限集更新（所有角色）；重命名仅自定义角色（系统内置 rename 会 403）
      const orig = roles.find((r) => r.id === form.id);
      calls.push(roleApi.updatePermissions(form.id, form.permissions));
      if (orig && !orig.system && (orig.name !== form.name || (orig.description || "") !== form.description)) {
        calls.push(roleApi.rename(form.id, { name: form.name, description: form.description }));
      }
    } else {
      calls.push(roleApi.create({ name: form.name, description: form.description, permissions: form.permissions }));
    }
    notify(Promise.all(calls).then(() => { setForm(undefined); load(); }), () => {}, notifyError)
      .finally(() => setSaving(false));
  };
  const doRemove = () => {
    if (!removeTarget || removing) return;
    setRemoving(true);
    notify(roleApi.remove(removeTarget.id).then(() => { notifySuccess(t("Role deleted.")); setRemoveTarget(null); load(); }), () => {}, notifyError)
      .finally(() => setRemoving(false));
  };

  // 权限搜索：按中文文案或权限代码匹配
  const filteredGroups = useMemo(() => {
    const q = permSearch.trim().toLowerCase();
    if (!q) return PERMISSION_GROUPS;
    return PERMISSION_GROUPS
      .map((g) => ({ ...g, perms: g.perms.filter((p) => p.toLowerCase().includes(q) || t(PERMISSION_LABELS[p] || p).toLowerCase().includes(q)) }))
      .filter((g) => g.perms.length > 0);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [permSearch, locale]);

  const togglePerm = (p: string, on: boolean) => {
    if (!form) return;
    setForm({ ...form, permissions: on ? [...form.permissions, p] : form.permissions.filter((x) => x !== p) });
  };
  const groupState = (perms: string[]) => {
    if (!form) return { all: false, some: false, count: 0 };
    const count = perms.filter((p) => form.permissions.includes(p)).length;
    return { all: count === perms.length, some: count > 0 && count < perms.length, count };
  };
  const toggleGroup = (perms: string[], on: boolean) => {
    if (!form) return;
    const rest = form.permissions.filter((p) => !perms.includes(p));
    setForm({ ...form, permissions: on ? [...rest, ...perms] : rest });
  };
  const menuVisible = (perm: string | null) => !perm || Boolean(form?.permissions.includes(perm));

  const renderPermCheckbox = (p: string) => (
    <FormControlLabel
      key={p}
      control={<Checkbox size="small" checked={Boolean(form?.permissions.includes(p))} onChange={(e) => togglePerm(p, e.target.checked)} />}
      label={
        <Stack spacing={0} sx={{ minWidth: 0 }}>
          <Typography variant="body2">{permLabel(p)}</Typography>
          <Typography variant="caption" color="text.secondary" sx={{ fontFamily: "monospace", fontSize: 11 }}>{p}</Typography>
        </Stack>
      }
      sx={{ mr: 0, m: 0, width: "100%" }}
    />
  );

  return <Page title={t("Roles")} action={
    <Button variant="contained" startIcon={<Add />} onClick={openCreate}>
      {t("New role")}
    </Button>
  }>
    <Paper variant="outlined" className="list-card">
      <TableContainer className="embedded-table-wrap">
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>{t("Role")}</TableCell>
              <TableCell>{t("Description")}</TableCell>
              <TableCell>{t("Type")}</TableCell>
              <TableCell>{t("Permissions")}</TableCell>
              <TableCell>{t("Actions")}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {!roles.length && <EmptyRow columns={5} message={t("No roles.")} />}
            {roles.map((role) => (
              <Fragment key={role.id}>
                <TableRow
                  hover
                  sx={{ cursor: "pointer" }}
                  aria-expanded={expanded === role.id}
                  tabIndex={0}
                  onClick={() => setExpanded(expanded === role.id ? null : role.id)}
                  onKeyDown={(event) => { if (event.key === "Enter" || event.key === " ") { event.preventDefault(); setExpanded(expanded === role.id ? null : role.id); } }}
                >
                  <TableCell>
                    <Stack direction="row" alignItems="center" spacing={1}>
                      <Typography fontWeight={700}>{role.name}</Typography>
                      {Boolean(role.system) && <Chip size="small" icon={<LockOutlined />} label={t("System built-in")} />}
                    </Stack>
                  </TableCell>
                  <TableCell>{role.description}</TableCell>
                  <TableCell>{role.system ? t("System built-in") : t("Custom")}</TableCell>
                  <TableCell>
                    <Chip size="small" variant="outlined" label={role.permissions.length} />
                  </TableCell>
                  <TableCell onClick={(e) => e.stopPropagation()}>
                    {/* ADMIN 权限锁定；USER 等其他角色可调整权限；删除仅自定义角色 */}
                    {role.name !== "ADMIN" && (
                      <Stack direction="row" spacing={0.5}>
                        <IconButton size="small" aria-label={t("Edit")} onClick={() => openEdit(role)}>
                          <EditOutlined />
                        </IconButton>
                        {!role.system && (
                          <IconButton size="small" aria-label={t("Delete")} sx={{ color: "error.main" }} onClick={() => setRemoveTarget(role)}>
                            <DeleteOutline />
                          </IconButton>
                        )}
                      </Stack>
                    )}
                  </TableCell>
                </TableRow>
                {expanded === role.id && (
                  <TableRow>
                    <TableCell colSpan={5}>
                      <Stack direction="row" flexWrap="wrap" gap={0.5} py={1}>
                        {role.permissions.map((p) => <Chip key={p} size="small" label={permLabel(p)} variant="outlined" />)}
                      </Stack>
                    </TableCell>
                  </TableRow>
                )}
              </Fragment>
            ))}
          </TableBody>
        </Table>
      </TableContainer>
    </Paper>

    {/* 新建/编辑角色对话框：权限按业务域分组勾选 + 登录后可见菜单预览；系统内置角色不可改名/描述 */}
    <Dialog open={!!form} onClose={() => setForm(undefined)} fullWidth maxWidth="md">
      <DialogTitle>{form?.id ? t("Edit role") : t("New role")}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} mt={1}>
          <Stack direction="row" spacing={2}>
            <TextField
              label={t("Role name")}
              value={form?.name || ""}
              onChange={(e) => setForm((f) => f && { ...f, name: e.target.value })}
              fullWidth
              disabled={Boolean(form?.id && roles.find((r) => r.id === form.id)?.system)}
            />
            <TextField
              label={t("Description")}
              value={form?.description || ""}
              onChange={(e) => setForm((f) => f && { ...f, description: e.target.value })}
              fullWidth
              // 系统内置角色 rename 会 403：描述字段一并禁用，避免「改了静默不保存」
              disabled={Boolean(form?.id && roles.find((r) => r.id === form.id)?.system)}
            />
          </Stack>
          <Box>
            <Stack direction="row" alignItems="center" justifyContent="space-between" sx={{ mb: 0.5 }}>
              <Typography variant="subtitle2">{t("Permissions")}</Typography>
              <TextField
                placeholder={t("Search permissions")}
                value={permSearch}
                onChange={(e) => setPermSearch(e.target.value)}
                size="small"
                sx={{ width: 260 }}
                aria-label={t("Search permissions")}
                InputProps={{
                  startAdornment: <InputAdornment position="start"><SearchOutlined fontSize="small" /></InputAdornment>,
                }}
              />
            </Stack>
            {form && (
              <Typography variant="caption" color="text.secondary" sx={{ display: "block", mb: 1 }}>
                {t("{selected} / {total} selected", { selected: form.permissions.length, total: permissions.length })}
              </Typography>
            )}
            {form && form.permissions.length === 0 && (
              <Alert severity="info" variant="outlined" sx={{ mb: 1 }}>
                {t("No permissions selected — this role can sign in but will only see the dashboard, servers and templates menus.")}
              </Alert>
            )}
            <Box sx={{ display: "grid", gridTemplateColumns: { xs: "1fr", md: "1fr 1fr" }, gap: 1.5 }}>
              {filteredGroups.map((group) => {
                const st = groupState(group.perms);
                return (
                  <Paper key={group.titleKey} variant="outlined" sx={{ p: 1.5 }}>
                    <Stack direction="row" alignItems="center" sx={{ mb: 0.5 }}>
                      <Typography variant="subtitle2">{t(group.titleKey)}</Typography>
                      <Chip size="small" variant="outlined" sx={{ ml: 1 }} label={`${st.count}/${group.perms.length}`} />
                      <Box sx={{ flex: 1 }} />
                      <FormControlLabel
                        control={
                          <Checkbox
                            size="small"
                            checked={st.all}
                            indeterminate={st.some}
                            onChange={(e) => toggleGroup(group.perms, e.target.checked)}
                            inputProps={{ "aria-label": `${t("Select all")}: ${t(group.titleKey)}` }}
                          />
                        }
                        label={<Typography variant="caption" color="text.secondary">{t("Select all")}</Typography>}
                        sx={{ mr: 0, m: 0 }}
                      />
                    </Stack>
                    <Box sx={{ display: "grid", gridTemplateColumns: "1fr 1fr", columnGap: 1 }}>
                      {group.perms.map(renderPermCheckbox)}
                    </Box>
                  </Paper>
                );
              })}
            </Box>
            {!filteredGroups.length && (
              <Typography variant="body2" color="text.secondary" py={2}>
                {t("No permissions match the search.")}
              </Typography>
            )}
          </Box>
          {/* 登录后可见菜单预览：权限 → 导航菜单的直接后果，防止产出「登录后一片空白」的角色 */}
          <Paper variant="outlined" sx={{ p: 1.5, bgcolor: "action.hover" }}>
            <Typography variant="subtitle2" mb={1}>{t("Menus visible after sign-in")}</Typography>
            <Stack direction="row" flexWrap="wrap" gap={0.5}>
              {MENU_PREVIEW.map((m) => (
                <Chip
                  key={m.labelKey}
                  size="small"
                  color={menuVisible(m.perm) ? "primary" : "default"}
                  variant={menuVisible(m.perm) ? "filled" : "outlined"}
                  sx={menuVisible(m.perm) ? undefined : { opacity: 0.45 }}
                  icon={menuVisible(m.perm) ? undefined : <LockOutlined sx={{ fontSize: 14 }} />}
                  label={t(m.labelKey)}
                />
              ))}
            </Stack>
            <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 1 }}>
              {t("Dashboard, servers and templates menus are always visible; SERVER_LIST controls the server data scope.")}
            </Typography>
          </Paper>
        </Stack>
      </DialogContent>
      <DialogActions className="dialog-actions">
        <Button color="inherit" disabled={saving} onClick={() => setForm(undefined)}>{t("Cancel")}</Button>
        <Button variant="contained" disabled={saving || !form?.name.trim()} onClick={saveRole}>{t("Save")}</Button>
      </DialogActions>
    </Dialog>

    {/* 删除确认 */}
    <Dialog open={!!removeTarget} onClose={() => setRemoveTarget(null)} fullWidth maxWidth="xs">
      <DialogTitle>{t("Delete role")}</DialogTitle>
      <DialogContent>
        <Typography variant="body2" color="text.secondary">{t("Delete role {name}?", { name: removeTarget?.name || "" })}</Typography>
      </DialogContent>
      <DialogActions className="dialog-actions">
        <Button color="inherit" disabled={removing} onClick={() => setRemoveTarget(null)}>{t("Cancel")}</Button>
        <Button variant="contained" color="error" disabled={removing} onClick={doRemove}>{t("Delete")}</Button>
      </DialogActions>
    </Dialog>

    <Box className="roles-note" sx={{ mt: 1 }}>
      <LockOutlined sx={{ fontSize: 14, verticalAlign: "middle", mr: 0.5 }} />
      {t("ADMIN permissions are built-in and cannot be changed.")}
    </Box>
  </Page>;
}
