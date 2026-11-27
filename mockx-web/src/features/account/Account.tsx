import { Add, SearchOutlined } from "@mui/icons-material";
import { Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, InputAdornment, MenuItem, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography } from "@mui/material";
import { useEffect, useRef, useState } from "react";
import { authApi, roleApi, userApi } from "../../api";
import { useI18n } from "../../i18n";
import { EmptyRow, notify, Page, status } from "../../shared/components/Page";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { ListSkeleton } from "../../shared/components/ListSkeleton";
import { useNotification } from "../../shared/components/Notification";

export function PasswordDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { t } = useI18n();
  const [oldPassword, setOld] = useState("");
  const [newPassword, setNew] = useState("");
  const [submitted, setSubmitted] = useState(false);
  const [saving, setSaving] = useState(false);
  const { notifyError, notifySuccess } = useNotification();
  const close = () => {
    setOld("");
    setNew("");
    setSubmitted(false);
    onClose();
  };
  const submit = () => {
    setSubmitted(true);
    if (!oldPassword || !newPassword) {
      notifyError(t("Both password fields are required."));
      return;
    }
    setSaving(true);
    notify(
      authApi.changePassword(oldPassword, newPassword).then(() => {
        close();
        notifySuccess(t("Password updated."));
      }).finally(() => setSaving(false)),
      () => {},
      notifyError,
    );
  };
  return (
    <Dialog open={open} onClose={saving ? undefined : close} fullWidth maxWidth="xs">
      <DialogTitle>{t("Change password")}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} mt={1}>
          <TextField
            type="password"
            label={t("Current password")}
            value={oldPassword}
            onChange={(e) => setOld(e.target.value)}
            error={submitted && !oldPassword}
            required
            fullWidth
          />
          <TextField
            type="password"
            label={t("New password")}
            value={newPassword}
            onChange={(e) => setNew(e.target.value)}
            error={submitted && !newPassword}
            required
            fullWidth
          />
        </Stack>
      </DialogContent>
      <DialogActions className="dialog-actions">
        <Button color="inherit" disabled={saving} onClick={close}>{t("Cancel")}</Button>
        <Button variant="contained" disabled={saving || !oldPassword || !newPassword} onClick={submit}>{saving ? t("Saving...") : t("Update password")}</Button>
      </DialogActions>
    </Dialog>
  );
}
export function Users() {
  const { t } = useI18n();
  // undefined=首次加载中（骨架屏）；[] 仅表示加载完成后的真空态，避免空态闪现
  const [rows, setRows] = useState<any[]>();
  const [query, setQuery] = useState({ page: 1, size: 10, keyword: "" });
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
      setRows(d.records);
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
  useEffect(() => { roleApi.list().then(setRoles).catch(() => setRoles([])); }, []);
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
          startIcon={<Add />}
          onClick={() => setForm({ username: "", name: "", password: "", role: "USER" })}
        >
          {t("New user")}
        </Button>
      }
    >
      <Box className="server-toolbar">
        <TextField
          size="small"
          placeholder={t("Search users")}
          value={search}
          onChange={(event) => setSearch(event.target.value)}
          sx={{ flex: "1 1 220px", maxWidth: 320, bgcolor: "background.paper" }}
          slotProps={{
            input: { startAdornment: (
              <InputAdornment position="start"><SearchOutlined sx={{ color: "text.disabled", fontSize: 20 }} /></InputAdornment>
            ) },
            htmlInput: { "aria-label": t("Search users") },
          }}
        />
      </Box>
      <Paper variant="outlined" className="list-card">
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
            {rows.map((r: any) => (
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
                label={t("Username")}
                value={form?.username || ""}
                onChange={(e) => setForm({ ...form, username: e.target.value })}
                fullWidth
              />
              <TextField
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
              />
            )}
          </Stack>
        </DialogContent>
        <DialogActions className="dialog-actions">
          <Button onClick={() => setForm(undefined)}>{t("Cancel")}</Button>
          <Button
            variant="contained"
            disabled={!form?.username?.trim() || (!form?.id && !form?.password)}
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
          />
        </DialogContent>
        <DialogActions className="dialog-actions">
          <Button onClick={() => { setPassword(""); setReset(undefined); }}>{t("Cancel")}</Button>
          <Button
            variant="contained"
            disabled={!password.trim()}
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

