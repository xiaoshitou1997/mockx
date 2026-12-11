import { Add, SearchOutlined } from "@mui/icons-material";
import { Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, InputAdornment, MenuItem, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField } from "@mui/material";
import { useEffect, useRef, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { roleApi, userApi, UserRow } from "../../api";
import { useI18n } from "../../i18n";
import { usePageTitle } from "../../shared/usePageTitle";
import { EmptyRow, notify, Page, status } from "../../shared/components/Page";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { ListSkeleton } from "../../shared/components/ListSkeleton";
import { useNotification } from "../../shared/components/Notification";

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
  if (query.status) params.set("status", query.status);
  if (query.keyword) params.set("keyword", query.keyword);
  return params;
};

/** UTF-8 字节数：密码字节档校验（@Size 管字符档 6-64，bcrypt 输入上限 72 字节）。 */
const passwordBytes = (value: string) => new TextEncoder().encode(value).length;

export function Users() {
  const { t } = useI18n();
  usePageTitle(t("Users"));
  // undefined=首次加载中（骨架屏）；[] 仅表示加载完成后的真空态，避免空态闪现
  const [rows, setRows] = useState<UserRow[]>();
  const [searchParams, setSearchParams] = useSearchParams();
  const [query, setQuery] = useState<AccountQuery>(() => accountQueryFromParams(searchParams));
  // 查询状态同步到 URL（replace，不堆历史），刷新/分享可复原
  useEffect(() => { setSearchParams(accountQueryToParams(query), { replace: true }); }, [query, setSearchParams]);
  const [total, setTotal] = useState(0);
  const [form, setForm] = useState<any>();
  const [reset, setReset] = useState<any>();
  const [password, setPassword] = useState("");
  const [search, setSearch] = useState("");
  const [roles, setRoles] = useState<{ id: number; name: string; system?: boolean }[]>([]);
  const { notifyError } = useNotification();
  const requestSequence = useRef(0);
  const load = () => {
    const sequence = ++requestSequence.current;
    notify(userApi.page(query), (d) => {
      if (sequence !== requestSequence.current) return;
      setRows(d.items);
      setTotal(d.total);
    }, (message) => {
      if (sequence === requestSequence.current) notifyError(message);
    }, () => { if (sequence === requestSequence.current) setRows([]); });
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
    notify((form.id
      ? userApi.update(form.id, { name: form.name, role: form.role })
      : userApi.create(form)
    ).then(() => {
      setForm(undefined);
      load();
    }), () => {}, notifyError);
  return (
    <Page
      title={t("Users")}
      action={
        <Button
          variant="contained"
          color="inherit"
          startIcon={<Add />}
          onClick={() => setForm({ username: "", name: "", password: "", role: "USER" })}
        >
          {t("New user")}
        </Button>
      }
    >
      <Paper variant="outlined" className="list-card">
        <Box className="list-card-toolbar">
          <Box className="server-toolbar">
            <TextField
              size="small"
              placeholder={t("Search users")}
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              sx={{ flex: "1 1 220px", maxWidth: 260, bgcolor: "background.paper" }}
              slotProps={{
                input: { startAdornment: (
                  <InputAdornment position="start"><SearchOutlined sx={{ color: "text.disabled", fontSize: 20 }} /></InputAdornment>
                ) },
                htmlInput: { "aria-label": t("Search users") },
              }}
            />
            {/* 账号状态筛选：止血检查（禁用号）与开号确认（可用号）是高频动作，不能靠翻页 */}
            <TextField select label={t("Account status")} value={query.status} onChange={(event) => setQuery((current) => ({ ...current, page: 1, status: event.target.value }))} sx={{ width: 160, bgcolor: "background.paper" }}>
              <MenuItem value="">{t("All statuses")}</MenuItem>
              <MenuItem value="ENABLED">{t("Enabled")}</MenuItem>
              <MenuItem value="DISABLED">{t("Disabled")}</MenuItem>
            </TextField>
          </Box>
        </Box>
      <TableContainer className="embedded-table-wrap">
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>{t("Username")}</TableCell>
              <TableCell>{t("Name")}</TableCell>
              <TableCell>{t("Role")}</TableCell>
              <TableCell>{t("Status")}</TableCell>
              <TableCell>{t("Actions")}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {rows === undefined ? <TableRow><TableCell colSpan={5}><ListSkeleton rows={5} /></TableCell></TableRow> : (<>
            {!rows.length && <EmptyRow columns={5} message={query.keyword ? t("Try clearing search or filters.") : t("No user accounts have been created yet.")} />}
            {rows.map((r) => (
              <TableRow key={r.id}>
                <TableCell>{r.username}</TableCell>
                <TableCell>{r.name}</TableCell>
                <TableCell>{r.role === "ADMIN" ? t("Administrator") : r.role === "USER" ? t("Users") : r.role}</TableCell>
                <TableCell>{status(r.status, t)}</TableCell>
                <TableCell>
                  {r.role !== "ADMIN" && (
                    <Stack direction="row" spacing={0.5}>
                      <Button size="small" color="inherit" sx={{ minWidth: 0, px: 1, fontWeight: 600 }}
                        onClick={() => setForm({ ...r, password: "" })}>
                        {t("Edit")}
                      </Button>
                      <Button size="small" color="inherit" sx={{ minWidth: 0, px: 1, fontWeight: 600 }} onClick={() => { setPassword(""); setReset(r); }}>
                        {t("Reset password")}
                      </Button>
                      <Button
                        size="small"
                        color="inherit"
                        sx={{ minWidth: 0, px: 1, fontWeight: 600 }}
                        onClick={() =>
                          notify(userApi[
                            r.status === "ENABLED" ? "disable" : "enable"
                          ](r.id), load, notifyError)
                        }
                      >
                        {r.status === "ENABLED" ? t("Disable") : t("Enable")}
                      </Button>
                    </Stack>
                  )}
                </TableCell>
              </TableRow>
            ))}
            </>)}
          </TableBody>
        </Table>
      </TableContainer>
      <PaginationFooter total={total} page={query.page} size={query.size} onChange={(page, size) => setQuery((current) => ({ ...current, page, size }))} />
      </Paper>
      <Dialog open={!!form} onClose={() => setForm(undefined)} fullWidth maxWidth="sm">
        <DialogTitle>{form?.id ? t("Edit user") : t("New user")}</DialogTitle>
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
            {!form?.id && (
              <TextField
                type="password"
                label={t("Password")}
                value={form?.password || ""}
                onChange={(e) => setForm({ ...form, password: e.target.value })}
                fullWidth
                helperText={form?.password && passwordBytes(form.password) > 72
                  ? t("Password exceeds the 72-byte (UTF-8) limit — about 24 Chinese characters or 72 ASCII characters")
                  : t("Password: 6-64 characters, up to 72 bytes (UTF-8)")}
                error={!!form?.password && passwordBytes(form.password) > 72}
              />
            )}
          </Stack>
        </DialogContent>
        <DialogActions className="dialog-actions">
          <Button onClick={() => setForm(undefined)}>{t("Cancel")}</Button>
          <Button
            variant="contained"
            disabled={!form?.username?.trim() || (!form?.id && (!form?.password || passwordBytes(form.password) > 72))}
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
