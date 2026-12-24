import { Iconify } from "../../components/iconify";
import { Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, Divider, IconButton, MenuItem, Paper, Select, Stack, Table, TableBody, TableCell, TableContainer, TableRow, TextField, Typography } from "@mui/material";
import { useEffect, useState } from "react";
import { WorkspaceMember, WorkspaceMemberRole, workspaceApi } from "../../api";
import { useAuth } from "../../auth";
import { useI18n } from "../../i18n";
import { notify } from "./Page";
import { ConfirmDialog } from "./ConfirmDialog";
import { useNotification } from "./Notification";
import { useDictValues } from "../useDictValues";

export function WorkspaceDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { t } = useI18n();
  const { setWorkspace } = useAuth();
  const { notifyError, notifySuccess, notifyDone } = useNotification();
  const [name, setName] = useState("");
  const [submitted, setSubmitted] = useState(false);
  const [saving, setSaving] = useState(false);
  const close = () => { setName(""); setSubmitted(false); onClose(); };
  const submit = () => {
    setSubmitted(true);
    if (!name.trim()) { notifyError(t("Workspace name is required.")); return; }
    setSaving(true);
    notify(
      workspaceApi.create(name.trim()).then((created) => {
        setWorkspace({ id: created.id, name: name.trim(), role: "OWNER" });
        notifySuccess(t("Workspace created."));
        close();
        window.location.reload();
      }).finally(() => setSaving(false)),
      () => {},
      notifyError,
    );
  };
  return (
    <Dialog open={open} onClose={saving ? undefined : close} fullWidth maxWidth="xs">
      <DialogTitle>{t("New workspace")}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} mt={1}>
          <TextField
            autoFocus
            inputProps={{ maxLength: 128 }}
            label={t("Workspace name")}
            value={name}
            onChange={(e) => setName(e.target.value)}
            error={submitted && !name.trim()}
            required
            disabled={saving}
            fullWidth
          />
        </Stack>
      </DialogContent>
      <DialogActions className="dialog-actions">
        <Button color="inherit" disabled={saving} onClick={close}>{t("Cancel")}</Button>
        <Button variant="contained" disabled={saving || !name.trim()} onClick={submit}>{saving ? t("Saving...") : t("Create")}</Button>
      </DialogActions>
    </Dialog>
  );
}

export function InviteDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { t } = useI18n();
  const { workspace } = useAuth();
  const { notifyError, notifySuccess, notifyDone } = useNotification();
  const [username, setUsername] = useState("");
  const [role, setRole] = useState<WorkspaceMemberRole>(WorkspaceMemberRole.EDITOR);
  const [submitted, setSubmitted] = useState(false);
  const [saving, setSaving] = useState(false);
  const close = () => { setUsername(""); setRole(WorkspaceMemberRole.EDITOR); setSubmitted(false); onClose(); };
  const submit = () => {
    if (!workspace) return;
    setSubmitted(true);
    if (!username.trim()) { notifyError(t("Username is required.")); return; }
    setSaving(true);
    notify(
      workspaceApi.addMember(workspace.id, username.trim(), role).then(() => {
        notifySuccess(t("Member invited."));
        close();
      }).finally(() => setSaving(false)),
      () => {},
      notifyError,
    );
  };
  return (
    <Dialog open={open} onClose={saving ? undefined : close} fullWidth maxWidth="xs">
      <DialogTitle>{t("Invite member")}</DialogTitle>
      <DialogContent>
        {/* 短字段配对双列（HLD §6.1 规则 5） */}
        <Box sx={{ display: "grid", gridTemplateColumns: "1.5fr 1fr", gap: 2, mt: 1 }}>
          <TextField
            autoFocus
            inputProps={{ maxLength: 64 }}
            label={t("Username")}
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            error={submitted && !username.trim()}
            required
            disabled={saving}
            fullWidth
          />
          <TextField
            select
            label={t("Role")}
            value={role}
            onChange={(e) => setRole(e.target.value as WorkspaceMemberRole)}
            disabled={saving}
            fullWidth
          >
            <MenuItem value={WorkspaceMemberRole.EDITOR}>{t("Editor")}</MenuItem>
            <MenuItem value={WorkspaceMemberRole.VIEWER}>{t("Viewer")}</MenuItem>
          </TextField>
        </Box>
      </DialogContent>
      <DialogActions className="dialog-actions">
        <Button color="inherit" disabled={saving} onClick={close}>{t("Cancel")}</Button>
        <Button variant="contained" disabled={saving || !username.trim()} onClick={submit}>{saving ? t("Saving...") : t("Invite")}</Button>
      </DialogActions>
    </Dialog>
  );
}

/** 工作区成员角色取值：后端枚举（status.workspace_member_role.*）在前端 i18n 中的文案键 */
const MEMBER_ROLE_LABEL_KEYS: Record<string, string> = {
  EDITOR: "Editor",
  VIEWER: "Viewer",
};

const roleLabel = (role: string, t: (k: string) => string) =>
  role === "OWNER" ? t("Owner") : t(MEMBER_ROLE_LABEL_KEYS[role] ?? role);

export function WorkspaceSettingsDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { t } = useI18n();
  // 成员角色下拉的取值全集来自后端枚举字典（唯一来源）
  const memberRoles = useDictValues("workspace_member_role");
  const { workspace, setWorkspace } = useAuth();
  const { notifyError, notifySuccess, notifyDone } = useNotification();
  const [name, setName] = useState("");
  const [members, setMembers] = useState<WorkspaceMember[]>([]);
  const [inviteOpen, setInviteOpen] = useState(false);
  const [transferUser, setTransferUser] = useState("");
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (open && workspace) {
      setName(workspace.name);
      setDeleteOpen(false);
      setTransferUser("");
      workspaceApi.members(workspace.id).then((page) => setMembers(page.items)).catch(() => setMembers([]));
    }
  }, [open, workspace]);

  if (!workspace) return null;
  const reloadMembers = () => workspaceApi.members(workspace.id).then((page) => setMembers(page.items));
  const changeRole = (userId: number, role: WorkspaceMemberRole) => {
    notify(workspaceApi.updateMemberRole(workspace.id, userId, role).then(() => {
      notifySuccess(t("Role updated."));
      return reloadMembers();
    }), () => {}, notifyError);
  };
  const close = () => { setInviteOpen(false); setDeleteOpen(false); setTransferUser(""); onClose(); };

  const rename = () => {
    if (!name.trim() || name.trim() === workspace.name) return;
    setSaving(true);
    notify(workspaceApi.rename(workspace.id, name.trim()).then(() => {
      setWorkspace({ ...workspace, name: name.trim() });
      notifySuccess(t("Workspace renamed."));
    }).finally(() => setSaving(false)), () => {}, notifyError);
  };
  const removeMember = (userId: number) => {
    notify(workspaceApi.removeMember(workspace.id, userId).then(() => {
      notifyDone(t("Member removed."));
      return reloadMembers();
    }), () => {}, notifyError);
  };
  const transfer = () => {
    if (!transferUser.trim()) return;
    setSaving(true);
    notify(workspaceApi.transfer(workspace.id, transferUser.trim()).then(() => {
      notifyDone(t("Ownership transferred."));
      close();
      window.location.reload();
    }).finally(() => setSaving(false)), () => {}, notifyError);
  };
  const del = () => {
    // 短语一致性由 ConfirmDialog confirmPhrase 模式把关（统一规范 §3.6）
    setSaving(true);
    notify(workspaceApi.remove(workspace.id).then(() => {
      notifyDone(t("Workspace deleted."));
      localStorage.removeItem("mockx_workspace_id");
      window.location.reload();
    }).finally(() => setSaving(false)), () => {}, notifyError);
  };

  return (
    <Dialog open={open} onClose={saving ? undefined : close} fullWidth maxWidth="sm">
      <DialogTitle>{t("Workspace settings")}</DialogTitle>
      <DialogContent>
        <Stack spacing={3} mt={1} divider={<Divider />}>
          <Stack spacing={1}>
            <Typography variant="subtitle1">{t("Rename")}</Typography>
            <Stack direction="row" spacing={1}>
              <TextField fullWidth value={name} onChange={(e) => setName(e.target.value)} disabled={saving} inputProps={{ maxLength: 128 }} slotProps={{ htmlInput: { maxLength: 128, "aria-label": t("Rename") } }} />
              <Button variant="outlined" disabled={saving || !name.trim() || name.trim() === workspace.name} onClick={rename}>{t("Save")}</Button>
            </Stack>
          </Stack>
          <Stack spacing={1}>
            <Stack direction="row" justifyContent="space-between" alignItems="center">
              <Typography variant="subtitle1">{t("Members")}</Typography>
              <Button size="small" startIcon={<Iconify icon="eva:person-add-outline" size={20} />} onClick={() => setInviteOpen(true)}>{t("Invite member")}</Button>
            </Stack>
            <TableContainer component={Paper} variant="outlined">
              <Table size="small">
                <TableBody>
                  {members.map((m) => (
                    <TableRow key={m.userId}>
                      <TableCell>{m.username}{m.name ? <Typography component="span" variant="caption" color="text.secondary" sx={{ ml: 1 }}>{m.name}</Typography> : null}</TableCell>
                      <TableCell width={140}>
                        {m.role === "OWNER" ? roleLabel(m.role, t) : (
                          <Select fullWidth value={m.role} disabled={saving} aria-label={t("Role")}
                            onChange={(e) => changeRole(m.userId, e.target.value as WorkspaceMemberRole)}>
                            {memberRoles.map((role) => <MenuItem value={role} key={role}>{t(MEMBER_ROLE_LABEL_KEYS[role] ?? role)}</MenuItem>)}
                          </Select>
                        )}
                      </TableCell>
                      <TableCell width={60} align="right">
                        {m.role !== "OWNER" && <IconButton size="small" aria-label={t("Remove member")} onClick={() => removeMember(m.userId)}><Iconify icon="eva:person-remove-outline" size={20} /></IconButton>}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          </Stack>
          <Stack spacing={1}>
            <Typography variant="subtitle1">{t("Transfer ownership")}</Typography>
            <Typography variant="body2" color="text.secondary">{t("Transfer this workspace to another user. You will become an editor afterwards.")}</Typography>
            <Stack direction="row" spacing={1}>
              <TextField fullWidth placeholder={t("Username")} value={transferUser} onChange={(e) => setTransferUser(e.target.value)} disabled={saving} slotProps={{ htmlInput: { maxLength: 64, "aria-label": t("Username") } }} />
              <Button color="warning" variant="outlined" disabled={saving || !transferUser.trim()} onClick={transfer}>{t("Transfer")}</Button>
            </Stack>
          </Stack>
          <Stack spacing={1}>
            <Typography variant="subtitle1" color="error">{t("Delete workspace")}</Typography>
            <Typography variant="body2" color="text.secondary">{t("This will stop all running servers and delete all endpoints, scenes, and members. This cannot be undone.")}</Typography>
            <Box>
              <Button color="error" variant="contained" disabled={saving} onClick={() => setDeleteOpen(true)} startIcon={<Iconify icon="eva:trash-2-outline" size={20} />}>{t("Delete workspace")}</Button>
            </Box>
          </Stack>
        </Stack>
      </DialogContent>
      <DialogActions className="dialog-actions">
        <Button onClick={close}>{t("Close")}</Button>
      </DialogActions>
      <InviteDialog open={inviteOpen} onClose={() => { setInviteOpen(false); reloadMembers(); }} />
      <ConfirmDialog
        open={deleteOpen}
        destructive
        pending={saving}
        title={t("Delete workspace")}
        confirmLabel={t("Delete workspace")}
        confirmPhrase={workspace.name}
        confirmPhrasePlaceholder={t("Type workspace name to confirm")}
        onClose={() => setDeleteOpen(false)}
        onConfirm={del}
      >
        {t("This will stop all running servers and delete all endpoints, scenes, and members. This cannot be undone.")}
      </ConfirmDialog>
    </Dialog>
  );
}
