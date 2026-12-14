import { Iconify } from "../../components/iconify";
import {
  Avatar, Box, Button, Checkbox, Dialog, DialogActions, DialogContent, DialogTitle,
  IconButton, InputAdornment, MenuItem, menuItemClasses, MenuList, Paper, Popover, Stack, Tooltip,
  Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography,
} from "@mui/material";
import { useEffect, useMemo, useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { roleApi, userApi, UserRow } from "../../api";
import { useI18n } from "../../i18n";
import { usePageTitle } from "../../shared/usePageTitle";
import { EmptyRow, notify, Page, status } from "../../shared/components/Page";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { ListSkeleton } from "../../shared/components/ListSkeleton";
import { useNotification } from "../../shared/components/Notification";
import { FilterTabs } from "../../shared/components/FilterTabs";
import type { FilterTabItem } from "../../shared/components/FilterTabs";
import { TableSelectedAction } from "../../shared/components/TableSelectedAction";
import { useGlobalDense } from "../../shared/useGlobalDense";
import { varAlpha } from "../../theme";
import { TableHeadSortable } from "../../shared/components/table/TableHeadSortable";
import { FilterFeedback } from "../../shared/components/table/FilterFeedback";
import { applySort, getComparator } from "../../shared/components/table/table-utils";

const DEFAULT_ACCOUNT_QUERY = { page: 1, size: 10, status: "", keyword: "" };
type AccountQuery = typeof DEFAULT_ACCOUNT_QUERY;
/** 查询条件回读自 URL（刷新与分享不丢；仅非敏感筛选项）。 */
const accountQueryFromParams = (params: URLSearchParams): AccountQuery => {
  const num = (key: string, fallback: number) => {
    const value = Number(params.get(key));
    return Number.isInteger(value) && value > 0 ? value : fallback;
  };
  return { page: num("page", 1), size: num("size", 10), status: params.get("status") || "", keyword: params.get("keyword") || "" };
};
const accountQueryToParams = (query: AccountQuery): URLSearchParams => {
  const params = new URLSearchParams();
  if (query.page !== 1) params.set("page", String(query.page));
  if (query.size !== 10) params.set("size", String(query.size));
  if (query.status) params.set("status", String(query.status));
  if (query.keyword) params.set("keyword", String(query.keyword));
  return params;
};

/** UTF-8 字节数：密码字节档校验（@Size 管字符档 6-64，bcrypt 输入上限 72 字节）。 */
const passwordBytes = (value: string) => new TextEncoder().encode(value).length;

/** 菜单内启停项的色调：禁用动作红（危险语义），启用动作常规。 */
const u2statusColor = (statusValue: string) => (statusValue === "ENABLED" ? "text.primary" : "error.main");

export function Users() {
  const { t } = useI18n();
  const nav = useNavigate();
  usePageTitle(t("Users"));
  // undefined=首次加载中（骨架屏）；[] 仅表示加载完成后的真空态，避免空态闪现
  const [rows, setRows] = useState<UserRow[]>();
  const [searchParams, setSearchParams] = useSearchParams();
  const [query, setQuery] = useState<AccountQuery>(() => accountQueryFromParams(searchParams));
  // 查询状态同步到 URL（replace，不堆历史），刷新/分享可复原
  useEffect(() => { setSearchParams(accountQueryToParams(query), { replace: true }); }, [query, setSearchParams]);
  const [total, setTotal] = useState(0);
  // 账号状态分组计数（筛选 Tabs 徽标）：与列表同筛选条件（关键字）去掉状态维度
  const [statusCounts, setStatusCounts] = useState<Record<string, number>>();
  const [form, setForm] = useState<any>();
  const [reset, setReset] = useState<any>();
  const [password, setPassword] = useState("");
  const [search, setSearch] = useState("");
  const [selected, setSelected] = useState<number[]>([]);
  const [roles, setRoles] = useState<{ id: number; name: string; system?: boolean }[]>([]);
  const { notifyError } = useNotification();
  const requestSequence = useRef(0);
  // Dense 紧凑行：全局配置（useGlobalDense，跨页生效）
  const [dense, applyDense] = useGlobalDense();
  const [menuTarget, setMenuTarget] = useState<{ user: UserRow; anchor: HTMLElement } | undefined>();
  const load = () => {
    const sequence = ++requestSequence.current;
    notify(userApi.page(query), (d) => {
      if (sequence !== requestSequence.current) return;
      setRows(d.items);
      setTotal(d.total);
    }, (message) => {
      if (sequence === requestSequence.current) notifyError(message);
    }, () => { if (sequence === requestSequence.current) setRows([]); });
    userApi.stats(query.keyword || undefined)
      .then((result) => { if (sequence === requestSequence.current) setStatusCounts(result); })
      .catch(() => { if (sequence === requestSequence.current) setStatusCounts(undefined); });
  };
  useEffect(() => {
    load();
  }, [query]);
  // 防抖搜索：关键字变化时回到第 1 页；无变化不触发重复请求
  useEffect(() => {
    const timer = window.setTimeout(() => {
      const keyword = search.trim();
      setQuery((current) => current.keyword === keyword ? current : { ...current, page: 1, keyword });
    }, 250);
    return () => window.clearTimeout(timer);
  }, [search]);
  // RBAC：角色列表供创建/编辑用户时分配（系统内置 + 自定义角色）
  useEffect(() => { roleApi.list().then((d) => setRoles(d.items)).catch(() => setRoles([])); }, []);
  const save = () =>
    notify(userApi.update(form.id, { name: form.name, role: form.role }).then(() => {
      setForm(undefined);
      load();
    }), () => {}, notifyError);
  const statusTabs: FilterTabItem[] = [
    { value: "", label: t("All"), count: statusCounts ? Object.values(statusCounts).reduce((sum, n) => sum + n, 0) : undefined, tone: "default" },
    { value: "ENABLED", label: t("Enabled"), count: statusCounts ? (statusCounts.ENABLED ?? 0) : undefined, tone: "success" },
    { value: "DISABLED", label: t("Disabled"), count: statusCounts ? (statusCounts.DISABLED ?? 0) : undefined, tone: "neutral" },
  ];

  const selectableRows = (rows || []).filter((r) => r.role !== "ADMIN");

  // 排序状态（上游 user-view 同款交互：同列点击翻转方向，换列重置升序）
  const [sort, setSort] = useState<{ order: "asc" | "desc"; orderBy: string }>({ order: "asc", orderBy: "name" });
  const handleSort = (id: string) => {
    setSort((cur) => (cur.orderBy === id ? { orderBy: id, order: cur.order === "asc" ? "desc" : "asc" } : { orderBy: id, order: "asc" }));
  };
  // 服务端分页语境：排序作用于当前页行
  const sortedRows = useMemo(() => applySort(rows || [], getComparator(sort.order, sort.orderBy as keyof UserRow)), [rows, sort]);

  return (
    <Page
      title={t("Users")}
      action={
        <Button
          variant="contained"
          color="inherit"
          startIcon={<Iconify icon="eva:plus-outline" size={20} />}
          onClick={() => nav("/users/new")}
        >
          {t("New user")}
        </Button>
      }
    >
      <Paper variant="outlined" className="list-card">
        <FilterTabs value={query.status} onChange={(next) => setQuery((current) => ({ ...current, page: 1, status: next }))} items={statusTabs} sx={{ px: 2, pt: 1.5 }} />
        <Box className="list-card-toolbar">
          <Box className="server-toolbar">
            <TextField
              size="small"
              placeholder={t("Search users")}
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              className="toolbar-search"
              slotProps={{
                input: { startAdornment: (
                  <InputAdornment position="start"><Iconify icon="eva:search-outline" size={20} sx={{ color: "text.disabled" }} /></InputAdornment>
                ) },
                htmlInput: { "aria-label": t("Search users") },
              }}
            />
          </Box>
        </Box>
        {(query.status || query.keyword) && (
          <Box sx={{ px: 2, pb: 1 }}>
            <FilterFeedback
              count={total}
              filters={[
                ...(query.status ? [{ label: statusTabs.find((tab) => tab.value === query.status)?.label || query.status, onDelete: () => setQuery({ ...query, status: "", page: 1 }) }] : []),
                ...(query.keyword ? [{ label: `${t("Search")}: ${query.keyword}`, onDelete: () => setQuery({ ...query, keyword: "", page: 1 }) }] : []),
              ]}
              onClear={() => setQuery({ ...query, status: "", keyword: "", page: 1 })}
            />
          </Box>
        )}
        <TableContainer className="embedded-table-wrap">
          <Table size={dense ? "small" : "medium"}>
            <TableHeadSortable
              checkbox
              rowCount={selectableRows.length}
              numSelected={selected.length}
              onSelectAllRows={(checked) => setSelected(checked ? selectableRows.map((r) => r.id) : [])}
              order={sort.order}
              orderBy={sort.orderBy}
              onSort={handleSort}
              headCells={[
                { id: "name", label: t("User") },
                { id: "role", label: t("Role") },
                { id: "status", label: t("Status") },
                { id: "actions", label: t("Actions"), sortable: false, align: "right" },
              ]}
            />
            <TableBody>

              {rows === undefined ? <TableRow><TableCell colSpan={5}><ListSkeleton rows={5} /></TableCell></TableRow> : (<>
                {!rows.length && <EmptyRow columns={5} message={query.keyword ? t("Try clearing search or filters.") : t("No user accounts have been created yet.")} />}
                {sortedRows.map((r) => (
                  <TableRow key={r.id} hover>
                    <TableCell padding="checkbox">
                      <Checkbox
                        checked={selected.includes(r.id)}
                        onChange={() => setSelected((current) => current.includes(r.id) ? current.filter((id) => id !== r.id) : [...current, r.id])}
                        inputProps={{ "aria-label": t("Select user") }}
                      />
                    </TableCell>
                    <TableCell>
                      <Typography variant="subtitle2">{r.name || r.username}</Typography>
                      <Typography variant="caption" color="text.secondary" sx={{ display: "block", lineHeight: "21px" }}>{r.username}</Typography>
                    </TableCell>
                    <TableCell>{r.role === "ADMIN" ? t("Administrator") : r.role === "USER" ? t("Users") : r.role}</TableCell>
                    <TableCell>{status(r.status, t)}</TableCell>
                    <TableCell align="right">
                      {r.role !== "ADMIN" && (
                        <Stack direction="row" spacing={0.5} justifyContent="flex-end">
                          <IconButton
                            size="small"
                            aria-label={t("Edit")}
                            sx={{ width: 36, height: 36, borderRadius: "50%" }}
                            onClick={() => setForm({ ...r, password: "" })}
                          >
                            <Iconify icon="solar:pen-bold" size={24} />
                          </IconButton>
                          <IconButton
                            size="small"
                            aria-label={t("Actions for {name}", { name: r.name || r.username })}
                            sx={{ width: 36, height: 36, borderRadius: "50%" }}
                            onClick={(event) => setMenuTarget({ user: r, anchor: event.currentTarget })}
                          >
                            <Iconify icon="eva:more-vertical-fill" size={24} />
                          </IconButton>
                        </Stack>
                      )}
                    </TableCell>
                  </TableRow>
                ))}
              </>)}
            </TableBody>
              <TableRow sx={{ p: 0 }}>
                <TableCell colSpan={5} sx={{ p: 0, border: 0 }}>
                  <TableSelectedAction
                    numSelected={selected.length}
                    rowCount={selectableRows.length}
                    onSelectAllRows={(checked) => setSelected(checked ? selectableRows.map((r) => r.id) : [])}
                    action={
                      <Stack direction="row" spacing={1}>
                        <Button size="small" color="inherit" onClick={() => notify(Promise.all(selected.map((id) => userApi.enable(id))).then(() => { setSelected([]); load(); }), () => {}, notifyError)}>
                          {t("Batch enable")}
                        </Button>
                        <Button size="small" color="inherit" onClick={() => notify(Promise.all(selected.map((id) => userApi.disable(id))).then(() => { setSelected([]); load(); }), () => {}, notifyError)}>
                          {t("Batch disable")}
                        </Button>
                      </Stack>
                    }
                  />
                </TableCell>
              </TableRow>
          </Table>
        </TableContainer>
        <PaginationFooter total={total} page={query.page} size={query.size} onChange={(page, size) => setQuery((current) => ({ ...current, page, size }))} />
      </Paper>
      <Popover
        open={!!menuTarget}
        anchorEl={menuTarget?.anchor}
        onClose={() => setMenuTarget(undefined)}
        anchorOrigin={{ vertical: "bottom", horizontal: "right" }}
        transformOrigin={{ vertical: "top", horizontal: "right" }}
      >
        <MenuList
          autoFocusItem={!!menuTarget}
          sx={{
            p: 0.5,
            gap: 0.5,
            display: "flex",
            flexDirection: "column",
            [`& .${menuItemClasses.root}`]: { px: 1.5, gap: 1.5, borderRadius: 0.75 },
          }}
        >
          <MenuItem onClick={() => { const u = menuTarget?.user; if (!u) return; setMenuTarget(undefined); setForm({ ...u, password: "" }); }}>
            <Iconify icon="solar:pen-bold" size={18} sx={{ mr: 1.5 }} />{t("Edit")}
          </MenuItem>
          <MenuItem onClick={() => { const u = menuTarget?.user; if (!u) return; setMenuTarget(undefined); setPassword(""); setReset(u); }}>
            <Iconify icon="eva:lock-outline" size={18} sx={{ mr: 1.5 }} />{t("Reset password")}
          </MenuItem>
          <MenuItem
            sx={{ color: u2statusColor(menuTarget?.user.status || "") }}
            onClick={() => { const u = menuTarget?.user; if (!u) return; setMenuTarget(undefined); notify(userApi[u.status === "ENABLED" ? "disable" : "enable"](u.id), load, notifyError); }}
          >
            <Iconify icon="eva:power-outline" size={18} sx={{ mr: 1.5 }} />
            {menuTarget?.user.status === "ENABLED" ? t("Disable") : t("Enable")}
          </MenuItem>
        </MenuList>
      </Popover>
      <Dialog open={!!form} onClose={() => setForm(undefined)} fullWidth maxWidth="sm">
        <DialogTitle>{t("Edit user")}</DialogTitle>
        {/* 角色下拉不提供 ADMIN：后端禁止创建/提权管理员（PRD F01），避免可选但必然失败 */}
        <DialogContent>
          <Stack spacing={2} mt={1}>
            {/* 短字段配对双列（HLD §6.1 规则 5） */}
            <Box sx={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 2 }}>
              <TextField
                disabled={!!form?.id}
                inputProps={{ maxLength: 64 }}
                label={t("Username")}
                value={form?.username || ""}
                onChange={(e) => setForm({ ...form, username: e.target.value })}
                fullWidth
              />
              <TextField
                inputProps={{ maxLength: 64 }}
                label={t("Name")}
                value={form?.name || ""}
                onChange={(e) => setForm({ ...form, name: e.target.value })}
                fullWidth
              />
            </Box>
            <TextField
              select
              label={t("Role")}
              value={form?.role || "USER"}
              onChange={(e) => setForm({ ...form, role: e.target.value })}
              fullWidth
            >
              {roles.filter((r) => r.name !== "ADMIN").map((r) => <MenuItem key={r.id} value={r.name}>{r.name === "USER" ? t("Users") : r.name}{r.system ? ` · ${t("System built-in")}` : ""}</MenuItem>)}
            </TextField>
          </Stack>
        </DialogContent>
        <DialogActions className="dialog-actions">
          <Button onClick={() => setForm(undefined)}>{t("Cancel")}</Button>
          <Button
            variant="contained"
            disabled={!form?.username?.trim()}
            onClick={save}
          >
            {t("Save")}
          </Button>
        </DialogActions>
      </Dialog>
      <Dialog open={!!reset} onClose={() => { setPassword(""); setReset(undefined); }} fullWidth maxWidth="xs">
        <DialogTitle>{t("Reset password")}</DialogTitle>
        <DialogContent>
          <TextField
            type="password"
            label={t("New password")}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            fullWidth
            autoFocus
            helperText={password && passwordBytes(password) > 72
              ? t("Password exceeds the 72-byte (UTF-8) limit — about 24 Chinese characters or 72 ASCII characters")
              : t("Password: 6-64 characters, up to 72 bytes (UTF-8)")}
            error={!!password && passwordBytes(password) > 72}
          />
        </DialogContent>
        <DialogActions className="dialog-actions">
          <Button onClick={() => { setPassword(""); setReset(undefined); }}>{t("Cancel")}</Button>
          <Button
            variant="contained"
            disabled={!password.trim() || passwordBytes(password) > 72}
            onClick={() =>
              notify(
                userApi
                .resetPassword(reset.id, password)
                .then(() => { setPassword(""); setReset(undefined); }),
                () => {},
                notifyError,
              )
            }
          >
            {t("Reset")}
          </Button>
        </DialogActions>
      </Dialog>
    </Page>
  );
}

/** 新建用户页（pro user/new 双卡形态，2026-12-12）：左卡=登录凭证，右卡=资料与角色，右下主操作 */
export function UserNew() {
  const { t } = useI18n();
  const nav = useNavigate();
  const { notifyError } = useNotification();
  const [form, setForm] = useState({ username: "", name: "", password: "", role: "USER" });
  const [roles, setRoles] = useState<{ id: number; name: string; system?: boolean }[]>([]);
  const [saving, setSaving] = useState(false);
  // RBAC：角色列表供分配（创建/编辑用户时同源；系统内置 + 自定义角色）
  useEffect(() => { roleApi.list().then((d) => setRoles(d.items)).catch(() => setRoles([])); }, []);
  // 必填未满足禁用主按钮（表单规范）；密码字节档与后端 @Size 同口径（bcrypt 72 字节）
  const passwordTooLong = Boolean(form.password) && passwordBytes(form.password) > 72;
  const canSave = Boolean(form.username.trim()) && Boolean(form.password) && !passwordTooLong;
  const save = () => {
    setSaving(true);
    notify(userApi.create(form).then(() => nav("/users")), () => {}, notifyError)
      .finally(() => setSaving(false));
  };
  return (
    <Page
      title={t("New user")}
      action={<Button onClick={() => nav("/users")}>{t("Cancel")}</Button>}
    >
      <Box sx={{ display: "grid", gridTemplateColumns: { xs: "1fr", md: "337px minmax(0, 1fr)" }, gap: 3, alignItems: "start" }}>
        <Paper variant="outlined" className="section" sx={{ mt: 0 }}>
          <Typography variant="subtitle1" mb={2}>{t("Account credentials")}</Typography>
          <Stack spacing={2}>
            <TextField
              inputProps={{ maxLength: 64 }}
              label={t("Username")}
              value={form.username}
              onChange={(e) => setForm({ ...form, username: e.target.value })}
              fullWidth
            />
            <TextField
              type="password"
              label={t("Password")}
              value={form.password}
              onChange={(e) => setForm({ ...form, password: e.target.value })}
              fullWidth
              helperText={passwordTooLong
                ? t("Password exceeds the 72-byte (UTF-8) limit — about 24 Chinese characters or 72 ASCII characters")
                : t("Password: 6-64 characters, up to 72 bytes (UTF-8)")}
              error={passwordTooLong}
            />
          </Stack>
        </Paper>
        <Paper variant="outlined" className="section" sx={{ mt: 0 }}>
          <Typography variant="subtitle1" mb={2}>{t("Profile and role")}</Typography>
          <Box sx={{ display: "grid", gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr" }, gap: 2 }}>
            <TextField
              inputProps={{ maxLength: 64 }}
              label={t("Name")}
              value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              fullWidth
            />
            <TextField
              select
              label={t("Role")}
              value={form.role}
              onChange={(e) => setForm({ ...form, role: e.target.value })}
              fullWidth
            >
              {roles.filter((r) => r.name !== "ADMIN").map((r) => <MenuItem key={r.id} value={r.name}>{r.name === "USER" ? t("Users") : r.name}{r.system ? ` · ${t("System built-in")}` : ""}</MenuItem>)}
            </TextField>
          </Box>
          <Stack direction="row" justifyContent="flex-end" spacing={1} mt={3}>
            <Button onClick={() => nav("/users")}>{t("Cancel")}</Button>
            <Button variant="contained" disabled={saving || !canSave} onClick={save}>
              {saving ? t("Saving...") : t("Save")}
            </Button>
          </Stack>
        </Paper>
      </Box>
    </Page>
  );
}
