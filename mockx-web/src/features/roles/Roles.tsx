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
  { titleKey: "Servers", perms: ["SERVER_LIST", "SERVER_VIEW", "SERVER_CREATE", "SERVER_UPDATE", "SERVER_DELETE", "SERVER_START_STOP", "SERVER_CLONE", "SERVER_EXPORT", "SERVER_IMPORT"] },
  { titleKey: "Endpoints & scenes", perms: ["ENDPOINT_MANAGE", "SCENE_MANAGE"] },
  { titleKey: "Templates", perms: ["TEMPLATE_VIEW", "TEMPLATE_INSTANTIATE", "TEMPLATE_IMPORT", "TEMPLATE_DELETE"] },
  { titleKey: "Conversations & AI", perms: ["CONVERSATION_VIEW", "CONVERSATION_CREATE"] },
  { titleKey: "Logs & keys", perms: ["REQUEST_LOG_VIEW", "AUDIT_VIEW", "API_KEY_MANAGE", "SCRIPT_VIEW", "LLM_VIEW"] },
  { titleKey: "Workspaces", perms: ["WORKSPACE_CREATE", "WORKSPACE_RENAME", "WORKSPACE_TRANSFER", "WORKSPACE_DELETE", "WORKSPACE_MANAGE_MEMBERS"] },
  { titleKey: "User management", perms: ["USER_VIEW", "USER_CREATE", "USER_UPDATE", "USER_DISABLE", "USER_RESET_PASSWORD"] },
  { titleKey: "Roles & platform", perms: ["ROLE_VIEW", "ROLE_UPDATE", "DASHBOARD_ADMIN", "SERVER_VIEW_ALL", "DIAMETER_DICT_MANAGE"] },
];

// 登录后可见菜单 = Shell.tsx 导航的权限门槛（perm=null 表示人人可见）
const MENU_PREVIEW: { perm: string | null; labelKey: string }[] = [
  { perm: null, labelKey: "Dashboard" },
  { perm: "SERVER_LIST", labelKey: "Servers" },
  { perm: "REQUEST_LOG_VIEW", labelKey: "Request logs" },
  { perm: "AUDIT_VIEW", labelKey: "Audit logs" },
  { perm: "CONVERSATION_VIEW", labelKey: "Conversations" },
  { perm: null, labelKey: "Templates" },
  { perm: "API_KEY_MANAGE", labelKey: "API keys" },
  { perm: "USER_VIEW", labelKey: "Users" },
  { perm: "ROLE_VIEW", labelKey: "Roles" },
];

// 权限代码 → 英文词条 key（中文翻译统一在 i18n.tsx）
const PERMISSION_LABELS: Record<string, string> = {
  USER_VIEW: "View users",
  USER_CREATE: "Create users",
  USER_UPDATE: "Edit users",
  USER_DISABLE: "Enable/disable users",
  USER_RESET_PASSWORD: "Reset user passwords",
  ROLE_VIEW: "View roles",
  ROLE_UPDATE: "Edit role permissions",
  DASHBOARD_ADMIN: "Admin dashboard",
  SERVER_VIEW_ALL: "View all servers (cross-workspace)",
  DIAMETER_DICT_MANAGE: "Manage Diameter dictionary",
  SERVER_LIST: "List servers",
  SERVER_VIEW: "View server details",
  SERVER_CREATE: "Create servers",
  SERVER_UPDATE: "Edit servers",
  SERVER_DELETE: "Delete servers",
  SERVER_START_STOP: "Start/stop servers",
  SERVER_CLONE: "Clone servers",
  SERVER_EXPORT: "Export servers",
  SERVER_IMPORT: "Import servers",
  ENDPOINT_MANAGE: "Manage endpoints",
  SCENE_MANAGE: "Manage scenes",
  WORKSPACE_CREATE: "Create workspaces",
  WORKSPACE_RENAME: "Rename workspaces",
  WORKSPACE_TRANSFER: "Transfer workspaces",
  WORKSPACE_DELETE: "Delete workspaces",
  WORKSPACE_MANAGE_MEMBERS: "Manage workspace members",
  CONVERSATION_VIEW: "View conversations",
  CONVERSATION_CREATE: "Create conversations",
  TEMPLATE_VIEW: "View templates",
  TEMPLATE_INSTANTIATE: "Instantiate templates",
  TEMPLATE_IMPORT: "Import templates",
  TEMPLATE_DELETE: "Delete templates",
  REQUEST_LOG_VIEW: "View request logs",
  AUDIT_VIEW: "View audit logs",
  API_KEY_MANAGE: "Manage API keys",
  SCRIPT_VIEW: "View script languages",
  LLM_VIEW: "View LLM capabilities",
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
    setRoles(nextRoles.rows);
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
