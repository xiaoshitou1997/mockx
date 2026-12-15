import { Fragment, useEffect, useMemo, useState } from "react";
import { Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, FormControlLabel, Checkbox, Divider, IconButton, InputAdornment, Alert, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Tooltip, Typography } from "@mui/material";
import { Iconify } from "../../components/iconify";
import { PermissionNode, Role, roleApi } from "../../api";
import { EmptyRow, Page, notify } from "../../shared/components/Page";
import { useI18n } from "../../i18n";
import { usePageTitle } from "../../shared/usePageTitle";
import { useNotification } from "../../shared/components/Notification";
import { ListSkeleton } from "../../shared/components/ListSkeleton";

/**
 * 角色管理页（RBAC，2026-09-16）：
 * - 权限为系统内置枚举（不可新增权限类型），角色的权限集从内置枚举中勾选
 * - ADMIN 系统内置超管：不可删除/重命名/改权限（后端 403 双保险）
 * - 自定义角色：可新建/重命名/删除（被用户引用时删除被拒）
 * 2026-11-15 产品化改造：权限按业务域分组 + 中文文案 + 域内全选 + 登录后可见菜单预览，
 * 替代原「裸枚举双列平铺」（HLD §6 走查结论：数据模型不等于用户心智）。
 * 2026-12-08 数据源收口：分组/菜单预览/文案全部来自后端权限树（/api/permissions/tree，
 * 数据库 permissions 表是唯一事实源），前端不再维护「权限码 → 文案」映射表——
 * labelKey 由前端 i18n 渲染，与导航同一契约（HLD「导航与角色编辑都读后端下发的权限树」）。
 */

/** 页面节点即一组：页面读权限 + 其下全部操作点（树序天然 = 菜单序） */
type PermGroup = { page: PermissionNode; items: PermissionNode[] };

const toGroups = (roots: PermissionNode[]): PermGroup[] => {
  const groups: PermGroup[] = [];
  const walk = (node: PermissionNode) => {
    if (node.nodeType === "PAGE") groups.push({ page: node, items: [node, ...node.children] });
    node.children.forEach(walk);
  };
  roots.forEach(walk);
  return groups;
};

export function Roles() {
  const { t, locale } = useI18n();
  usePageTitle(t("Roles"));
  const { notifyError, notifySuccess } = useNotification();
  // undefined=首帧加载中（骨架屏）；[] 仅表示加载完成后的真空态
  const [roles, setRoles] = useState<Role[] | undefined>(undefined);
  const [roots, setRoots] = useState<PermissionNode[]>([]);
  const [expanded, setExpanded] = useState<number | null>(null);
  const [form, setForm] = useState<{ id?: number; name: string; description: string; permissionCodes: string[] } | undefined>();
  const [removeTarget, setRemoveTarget] = useState<Role | null>(null);
  const [saving, setSaving] = useState(false);
  const [removing, setRemoving] = useState(false);
  const [permSearch, setPermSearch] = useState("");

  // 权限文案：后端 labelKey 经 i18n 渲染（中文优先，代码只作辅助说明）
  const nodeIndex = useMemo(() => {
    const m = new Map<string, PermissionNode>();
    const walk = (n: PermissionNode) => { m.set(n.code, n); n.children.forEach(walk); };
    roots.forEach(walk);
    return m;
  }, [roots]);
  // 业务域分组：权限树根节点即业务域——授权心智是「哪个域的哪个页面能做什么」，不是 65 个平铺勾选框
  const domainGroups = useMemo(
    () => roots.map((dir) => ({ dir, pages: toGroups([dir]) })).filter((d) => d.pages.length > 0),
    [roots],
  );
  // 登录后可见菜单 = 权限树的页面节点（与后端下发的导航同一套权限点）
  const menuPreview = useMemo(() => {
    const list: { perm: string; labelKey?: string }[] = [];
    const walk = (n: PermissionNode) => {
      if (n.nodeType === "PAGE" && n.routePath) list.push({ perm: n.code, labelKey: n.labelKey });
      n.children.forEach(walk);
    };
    roots.forEach(walk);
    return list;
  }, [roots]);
  const permLabel = (code: string) => t(nodeIndex.get(code)?.labelKey || code);
  const load = () => notify(Promise.all([roleApi.list(), roleApi.tree()]).then(([nextRoles, nextRoots]) => {
    setRoles(nextRoles.items);
    setRoots(nextRoots);
  }), () => {}, notifyError);
  useEffect(() => { load(); }, []);

  const openCreate = () => { setPermSearch(""); setPermExpanded(new Set()); setForm({ name: "", description: "", permissionCodes: [] }); };
  const openEdit = (role: Role) => { setPermSearch(""); setPermExpanded(new Set()); setForm({ id: role.id, name: role.name, description: role.description || "", permissionCodes: [...(role.permissionCodes || [])] }); };

  const saveRole = () => {
    if (!form || saving || !form.name.trim()) return;
    setSaving(true);
    const calls: Promise<unknown>[] = [];
    if (form.id) {
      // 权限集更新（所有角色）；重命名仅自定义角色（系统内置 rename 会 403）
      const orig = roles?.find((r) => r.id === form.id);
      calls.push(roleApi.updatePermissions(form.id, form.permissionCodes));
      if (orig && !orig.system && (orig.name !== form.name || (orig.description || "") !== form.description)) {
        calls.push(roleApi.rename(form.id, { name: form.name, description: form.description }));
      }
    } else {
      calls.push(roleApi.create({ name: form.name, description: form.description, permissionCodes: form.permissionCodes }));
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

  // 权限搜索：按文案或权限代码匹配，页面整卡保留/隐藏，空域不渲染
  const filteredDomains = useMemo(() => {
    const q = permSearch.trim().toLowerCase();
    const hit = (p: PermissionNode) => p.code.toLowerCase().includes(q) || t(p.labelKey || p.code).toLowerCase().includes(q);
    return domainGroups
      .map((d) => ({ dir: d.dir, pages: d.pages.map((g) => ({ ...g, items: g.items.filter(hit) })).filter((g) => g.items.length > 0) }))
      .filter((d) => d.pages.length > 0);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [permSearch, domainGroups, locale]);

  const togglePerm = (p: string, on: boolean) => {
    if (!form) return;
    setForm({ ...form, permissionCodes: on ? [...form.permissionCodes, p] : form.permissionCodes.filter((x) => x !== p) });
  };
  const groupState = (perms: PermissionNode[]) => {
    if (!form) return { all: false, some: false, count: 0 };
    const count = perms.filter((p) => form.permissionCodes.includes(p.code)).length;
    return { all: count === perms.length, some: count > 0 && count < perms.length, count };
  };
  const toggleGroup = (perms: PermissionNode[], on: boolean) => {
    if (!form) return;
    const codes = perms.map((p) => p.code);
    const rest = form.permissionCodes.filter((p) => !codes.includes(p));
    setForm({ ...form, permissionCodes: on ? [...rest, ...codes] : rest });
  };
  const menuVisible = (perm: string | null) => !perm || Boolean(form?.permissionCodes.includes(perm));

  // 树的展开状态：权限本质是一棵树（域→页面→操作），默认收起到域层，点开逐层下钻；
  // 搜索时全展开（命中项必须可见）
  const [permExpanded, setPermExpanded] = useState<Set<string>>(() => new Set());
  const toggleNode = (code: string) =>
    setPermExpanded((prev) => {
      const next = new Set(prev);
      if (next.has(code)) next.delete(code); else next.add(code);
      return next;
    });
  const nodeOpen = (code: string) => Boolean(permSearch.trim()) || permExpanded.has(code);

  const renderPermCheckbox = (node: PermissionNode) => (
    // 权限码只在 hover Tooltip：管理员视角是中文业务名，码是调试信息，不再糊满界面
    <Tooltip key={node.code} title={node.code} placement="top" enterDelay={400} disableInteractive>
      <FormControlLabel
        control={<Checkbox size="small" checked={Boolean(form?.permissionCodes.includes(node.code))} onChange={(e) => togglePerm(node.code, e.target.checked)} />}
        label={permLabel(node.code)}
        sx={{ mr: 0, m: 0, width: "100%" }}
      />
    </Tooltip>
  );

  return <Page title={t("Roles")} breadcrumbs={[{ name: t("Dashboard"), href: "/dashboard" }, { name: t("Roles"), href: "/roles" }, { name: t("List") }]} action={
    <Button variant="contained" startIcon={<Iconify icon="eva:plus-outline" size={20} />} onClick={openCreate}>
      {t("New role")}
    </Button>
  }>
    <Paper variant="outlined" className="list-card">
      <TableContainer className="embedded-table-wrap">
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>{t("Role")}</TableCell>
              <TableCell>{t("Description")}</TableCell>
              <TableCell>{t("Type")}</TableCell>
              <TableCell align="center">{t("Permissions")}</TableCell>
              <TableCell align="right">{t("Actions")}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {roles === undefined && (
              <TableRow><TableCell colSpan={5}><ListSkeleton rows={4} /></TableCell></TableRow>
            )}
            {roles !== undefined && !roles.length && <EmptyRow columns={5} message={t("No roles.")} />}
            {roles !== undefined && roles.map((role) => (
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
                      <Typography variant="subtitle2" noWrap sx={{ maxWidth: 180 }}>{role.name}</Typography>
                      {Boolean(role.system) && <Chip size="small" icon={<Iconify icon="eva:lock-outline" size={20} />} label={t("System built-in")} />}
                    </Stack>
                  </TableCell>
                  <TableCell><Typography variant="body2" noWrap sx={{ maxWidth: 260 }}>{role.system ? t(role.description || "") : role.description}</Typography></TableCell>
                  <TableCell>{role.system ? t("System built-in") : t("Custom")}</TableCell>
                  <TableCell align="center">
                    <Chip size="small" variant="outlined" label={role.permissionCodes.length} />
                  </TableCell>
                  <TableCell align="right" onClick={(e) => e.stopPropagation()}>
                    {/* ADMIN 权限锁定；USER 等其他角色可调整权限；删除仅自定义角色 */}
                    {role.name !== "ADMIN" && (
                      <Stack direction="row" spacing={0.5}>
                        <IconButton size="small" aria-label={t("Edit")} onClick={() => openEdit(role)} sx={{ width: 36, height: 36, borderRadius: "50%" }}>
                          <Iconify icon="solar:pen-bold" size={24} />
                        </IconButton>
                        {!role.system && (
                          <IconButton size="small" aria-label={t("Delete")} sx={{ color: "error.main", width: 36, height: 36, borderRadius: "50%" }} onClick={() => setRemoveTarget(role)}>
                            <Iconify icon="eva:trash-2-outline" size={24} />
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
                        {role.permissionCodes.map((p) => <Chip key={p} size="small" label={permLabel(p)} variant="outlined" />)}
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
              inputProps={{ maxLength: 64 }}
              label={t("Role name")}
              value={form?.name || ""}
              onChange={(e) => setForm((f) => f && { ...f, name: e.target.value })}
              fullWidth
              disabled={Boolean(form?.id && roles?.find((r) => r.id === form.id)?.system)}
            />
            <TextField
              inputProps={{ maxLength: 255 }}
              label={t("Description")}
              value={form?.id && roles?.find((r) => r.id === form.id)?.system ? t(form.description) : form?.description || ""}
              onChange={(e) => setForm((f) => f && { ...f, description: e.target.value })}
              fullWidth
              // 系统内置角色 rename 会 403：描述字段一并禁用，避免「改了静默不保存」
              disabled={Boolean(form?.id && roles?.find((r) => r.id === form.id)?.system)}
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
                  startAdornment: <InputAdornment position="start"><Iconify icon="eva:search-outline" size={20} /></InputAdornment>,
                }}
              />
            </Stack>
            {form && (
              <Typography variant="caption" color="text.secondary" sx={{ display: "block", mb: 1 }}>
                {t("{selected} / {total} selected", { selected: form.permissionCodes.length, total: nodeIndex.size })}
              </Typography>
            )}
            {form && form.permissionCodes.length === 0 && (
              <Alert severity="info" variant="outlined" sx={{ mb: 1 }}>
                {t("No permissions selected — this role can sign in but will only see the dashboard, servers and templates menus.")}
              </Alert>
            )}
            {/* 权限是一棵树：域 → 页面 → 操作。树形勾选语义 = 勾父节点即全选子树、半选表示部分；
                默认收起到域层逐层下钻，搜索时全展开；权限码只在 hover Tooltip。 */}
            <Stack spacing={2.5} divider={<Divider sx={{ borderStyle: "dashed" }} />}>
              {filteredDomains.map(({ dir, pages }) => {
                const domainItems = pages.flatMap((g) => g.items);
                const dst = groupState(domainItems);
                const open = nodeOpen(dir.code);
                return (
                  <Box key={dir.code}>
                    <Stack direction="row" alignItems="center" spacing={0.5}>
                      <IconButton
                        size="small"
                        aria-expanded={open}
                        aria-label={open ? t("Collapse") : t("Expand")}
                        onClick={() => toggleNode(dir.code)}
                        sx={{ width: 30, height: 30, mr: 0.5, color: "text.secondary",
                          transform: open ? "rotate(90deg)" : "none", transition: "transform 150ms" }}
                      >
                        <Iconify icon="eva:arrow-ios-forward-outline" size={20} />
                      </IconButton>
                      {/* 域节点勾选框 = 全选/清空整个子树；半选 = 部分选中 */}
                      <Checkbox
                        size="small"
                        checked={dst.all}
                        indeterminate={dst.some}
                        onChange={(e) => toggleGroup(domainItems, e.target.checked)}
                        inputProps={{ "aria-label": `${t("Select all")}: ${t(dir.labelKey || dir.code)}` }}
                        sx={{ p: 0.5 }}
                      />
                      <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>{t(dir.labelKey || dir.code)}</Typography>
                      <Chip
                        size="small"
                        sx={{ bgcolor: "action.selected", color: "text.secondary", fontWeight: 700, borderRadius: 1 }}
                        label={`${dst.count}/${domainItems.length}`}
                      />
                    </Stack>
                    {open && (
                      <Stack spacing={1.25} sx={{ ml: 3.25, borderLeft: 2, borderColor: "divider", pl: 1.5, mt: 0.75 }}>
                        {pages.map((group) => {
                          const st = groupState(group.items);
                          const pageOpen = nodeOpen(group.page.code);
                          return (
                            <Box key={group.page.code}>
                              <Stack direction="row" alignItems="center" spacing={0.5}>
                                <IconButton
                                  size="small"
                                  aria-expanded={pageOpen}
                                  aria-label={pageOpen ? t("Collapse") : t("Expand")}
                                  onClick={() => toggleNode(group.page.code)}
                                  sx={{ width: 30, height: 30, mr: 0.5, color: "text.secondary",
                                    transform: pageOpen ? "rotate(90deg)" : "none", transition: "transform 150ms" }}
                                >
                                  <Iconify icon="eva:arrow-ios-forward-outline" size={18} />
                                </IconButton>
                                <Checkbox
                                  size="small"
                                  checked={st.all}
                                  indeterminate={st.some}
                                  onChange={(e) => toggleGroup(group.items, e.target.checked)}
                                  inputProps={{ "aria-label": `${t("Select all")}: ${t(group.page.labelKey || group.page.code)}` }}
                                  sx={{ p: 0.5 }}
                                />
                                <Typography variant="body2" fontWeight={600}>{t(group.page.labelKey || group.page.code)}</Typography>
                                <Typography variant="caption" color="text.secondary">
                                  {st.count}/{group.items.length}
                                </Typography>
                              </Stack>
                              {pageOpen && (
                                <Box sx={{ display: "grid", gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr" }, columnGap: 2, ml: 4.25, mt: 0.25 }}>
                                  {group.items.map(renderPermCheckbox)}
                                </Box>
                              )}
                            </Box>
                          );
                        })}
                      </Stack>
                    )}
                  </Box>
                );
              })}
            </Stack>
            {!filteredDomains.length && (
              <Typography variant="body2" color="text.secondary" py={2}>
                {t("No permissions match the search.")}
              </Typography>
            )}
          </Box>
          {/* 登录后可见菜单预览：权限 → 导航菜单的直接后果，防止产出「登录后一片空白」的角色 */}
          <Paper variant="outlined" sx={{ p: 1.5, bgcolor: "action.hover" }}>
            <Typography variant="subtitle2" mb={1}>{t("Menus visible after sign-in")}</Typography>
            <Stack direction="row" flexWrap="wrap" gap={0.5}>
              {menuPreview.map((m) => (
                <Chip
                  key={m.perm}
                  size="small"
                  color={menuVisible(m.perm) ? "primary" : "default"}
                  variant={menuVisible(m.perm) ? "filled" : "outlined"}
                  sx={menuVisible(m.perm) ? undefined : { opacity: 0.45 }}
                  icon={menuVisible(m.perm) ? undefined : <Iconify icon="eva:lock-outline" size={14} />}
                  label={t(m.labelKey || m.perm)}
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
      <Iconify icon="eva:lock-outline" size={14} sx={{ verticalAlign: "middle", mr: 0.5 }} />
      {t("ADMIN permissions are built-in and cannot be changed.")}
    </Box>
  </Page>;
}
