import { useCallback, useEffect, useState } from 'react'
import { Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, Paper, Skeleton, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography } from '@mui/material'
import { Iconify } from '../components/iconify'
import { useNotification } from '../shared/components/Notification'
import { EmptyRow, LoadError, notify, Page } from '../shared/components/Page'
import { ConfirmDialog } from '../shared/components/ConfirmDialog'
import { ListSkeleton } from '../shared/components/ListSkeleton'
import { PaginationFooter } from '../shared/components/PaginationFooter'
import { AdminWorkspaceItem, AdminWorkspaceMemberItem, Page as ApiPage, usersPage, workspaceDelete, workspaceMembers, workspaceTransfer, workspacesPage } from './adminApi'
import { useAuth } from '../auth'
import { useI18n } from '../i18n'

/** 工作区监管视图（HLD §6.12 状态族）：骨架/LoadError/toast/EmptyRow/PaginationFooter 统一族；AUDITOR 只读。
 *  e2e 锚点：.admin-ws-members-btn/.admin-members-dialog/.admin-ws-delete-btn/.admin-delete-dialog/.admin-transfer-dialog 与中文文案全保留。 */
export default function AdminWorkspacesView() {
  const { t } = useI18n()
  const { user } = useAuth()
  const canWrite = user?.role === 'SUPER' || user?.role === 'OPS'
  const { notifyError, notifySuccess } = useNotification()
  const [page, setPage] = useState<ApiPage<AdminWorkspaceItem> | undefined>(undefined)
  const [pageNumber, setPageNumber] = useState(1)
  const [pageSize, setPageSize] = useState(20)
  const [keyword, setKeyword] = useState('')
  const [applied, setApplied] = useState('')
  const [loadFailed, setLoadFailed] = useState(false)
  const [transferTarget, setTransferTarget] = useState<AdminWorkspaceItem | null>(null)
  const [membersTarget, setMembersTarget] = useState<AdminWorkspaceItem | null>(null)
  const [deleteTarget, setDeleteTarget] = useState<AdminWorkspaceItem | null>(null)

  const load = useCallback((pn: number, ps: number, kw: string) => {
    setLoadFailed(false)
    notify(
      workspacesPage(pn, kw, ps).then((data) => setPage(data)),
      () => {},
      notifyError,
      () => setLoadFailed(true),
    )
  }, [])
  useEffect(() => { load(pageNumber, pageSize, applied) }, [pageNumber, pageSize, applied, load])

  if (loadFailed) return <LoadError title={t('Workspaces')} onRetry={() => load(pageNumber, pageSize, applied)} />

  return (
    <Stack spacing={2}>
      <Page
        title={t('Workspaces')}
        action={
          <Stack direction="row" spacing={1.5} alignItems="center" flexWrap="wrap" useFlexGap>
            <TextField size="small" label={t('Search workspace name')} aria-label={t('Search workspace name')} value={keyword}
              onChange={(e) => setKeyword(e.target.value)}
              onKeyDown={(e) => { if (e.key === 'Enter') { setPageNumber(1); setApplied(keyword.trim()) } }}
              sx={{ width: 260 }} />
            <Button variant="text" onClick={() => { setPageNumber(1); setApplied(keyword.trim()) }}>{t('Search')}</Button>
          </Stack>
        }
      >
      {page === undefined ? (
        <ListSkeleton rows={6} />
      ) : (
        <>
          <TableContainer component={Paper} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: '16px' }}>
            <Table sx={{ tableLayout: "fixed" }} size="small">
              <TableHead>
                <TableRow>
                  <TableCell width={70}>{t('ID')}</TableCell>
                  <TableCell width={160}>{t('Name')}</TableCell>
                  <TableCell width={130}>{t('Owner')}</TableCell>
                  <TableCell width={140}>{t('Display name')}</TableCell>
                  <TableCell width={120}>{t('Created at')}</TableCell>
                  <TableCell align="right">{t('Members')}</TableCell>
                  <TableCell align="right">{t('Servers')}</TableCell>
                  <TableCell align="right">{t('Actions')}</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {page.items.map((w) => (
                  <TableRow key={w.id}>
                    <TableCell>{w.id}</TableCell>
                    <TableCell>{w.name}</TableCell>
                    <TableCell>{w.ownerUsername}</TableCell>
                    <TableCell>{w.ownerName || '—'}</TableCell>
                    <TableCell>{(w.createdAt || '').slice(0, 10)}</TableCell>
                    <TableCell align="right">{w.memberCount}</TableCell>
                    <TableCell align="right">{w.serverCount}</TableCell>
                    <TableCell align="right">
                      <Button size="small" className="admin-ws-members-btn" startIcon={<Iconify icon="eva:people-outline" />}
                        onClick={() => { setMembersTarget(w) }}
                        sx={{ minWidth: 0, px: 1, fontWeight: 600, color: 'text.secondary', '&:hover': { color: 'primary.main', bgcolor: 'transparent' } }}>
                        {t('Members')}
                      </Button>
                      {canWrite && (
                        <>
                          <Button size="small" startIcon={<Iconify icon="eva:swap-outline" />}
                            onClick={() => { setTransferTarget(w) }}
                            sx={{ minWidth: 0, px: 1, fontWeight: 600, color: 'text.secondary', '&:hover': { color: 'primary.main', bgcolor: 'transparent' } }}>
                            {t('Transfer')}
                          </Button>
                          <Button size="small" className="admin-ws-delete-btn" startIcon={<Iconify icon="eva:trash-2-outline" />}
                            onClick={() => { setDeleteTarget(w) }}
                            sx={{ minWidth: 0, px: 1, fontWeight: 600, color: 'error.main', '&:hover': { bgcolor: 'transparent' } }}>
                            {t('Delete')}
                          </Button>
                        </>
                      )}
                    </TableCell>
                  </TableRow>
                ))}
                {page.items.length === 0 && <EmptyRow columns={8} message={t('No workspaces yet.')} />}
              </TableBody>
            </Table>
          </TableContainer>
          <PaginationFooter total={page.total} page={pageNumber} size={pageSize} onChange={(p, s) => { setPageNumber(p); setPageSize(s) }} />
        </>
      )}
      </Page>
      {membersTarget && <MembersDialog workspace={membersTarget} onClose={() => setMembersTarget(null)} />}
      {transferTarget && <TransferDialog workspace={transferTarget} onClose={() => setTransferTarget(null)}
        onSuccess={(name) => { setTransferTarget(null); notifySuccess(t('Workspace transferred to {name}.', { name })) }} />}
      {deleteTarget && <DeleteConfirm workspace={deleteTarget} onClose={() => setDeleteTarget(null)}
        onSuccess={() => { setDeleteTarget(null); notifySuccess(t('Workspace deleted.')); load(pageNumber, pageSize, applied) }} />}
    </Stack>
  )
}

/** 成员对话框（监管只读）：e2e 锚点 .admin-members-dialog 与「所有者」「关闭」保留 */
function MembersDialog({ workspace, onClose }: { workspace: AdminWorkspaceItem; onClose: () => void }) {
  const { t } = useI18n()
  const [members, setMembers] = useState<AdminWorkspaceMemberItem[] | undefined>(undefined)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    let current = true
    workspaceMembers(workspace.id).then((data) => { if (current) setMembers(data) }).catch(() => { if (current) setError(t('Load failed')) })
    return () => { current = false }
  }, [workspace])
  return (
    <Dialog open onClose={onClose} maxWidth="xs" fullWidth PaperProps={{ className: 'admin-members-dialog' }}>
      <DialogTitle>{t('Members: {name}', { name: workspace.name })}</DialogTitle>
      <DialogContent>
        {error && <Typography variant="body2" color="error">{error}</Typography>}
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>{t('Username')}</TableCell>
              <TableCell>{t('Display name')}</TableCell>
              <TableCell>{t('Role')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {(members || []).map((m) => (
              <TableRow key={m.id} className="admin-member-row">
                <TableCell>{m.username}</TableCell>
                <TableCell>{m.name || '—'}</TableCell>
                <TableCell>{t(m.role === 'OWNER' ? 'Owner' : m.role === 'EDITOR' ? 'Editor' : 'Viewer')}</TableCell>
              </TableRow>
            ))}
            {members === undefined && !error && (
              <TableRow><TableCell colSpan={3}><Skeleton width="60%" /></TableCell></TableRow>
            )}
          </TableBody>
        </Table>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>{t('Close')}</Button>
      </DialogActions>
    </Dialog>
  )
}

/** 归属转移对话框：输入目标用户名 → 前端按用户名精确解析 userId → PUT transfer {targetUserId} */
function TransferDialog({ workspace, onClose, onSuccess }: {
  workspace: AdminWorkspaceItem
  onClose: () => void
  onSuccess: (username: string) => void
}) {
  const { t } = useI18n()
  const { notifyError } = useNotification()
  const [username, setUsername] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    setUsername('')
    setError(null)
  }, [workspace])

  const submit = async () => {
    const target = username.trim()
    if (!target || busy) return
    setBusy(true)
    setError(null)
    try {
      const matched = await usersPage(1, target)
      const hit = matched.items.find((u) => u.username === target)
      if (!hit) {
        setError(t('No user matches this username. Please check and retry.'))
        return
      }
      await workspaceTransfer(workspace.id, hit.id)
      onSuccess(hit.username)
    } catch {
      setError(t('Transfer failed. Please retry.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <Dialog open onClose={onClose} maxWidth="xs" fullWidth PaperProps={{ className: 'admin-transfer-dialog' }}>
      <DialogTitle>{t('Transfer workspace: {name}', { name: workspace.name })}</DialogTitle>
      <DialogContent>
        <Stack spacing={1.5} sx={{ mt: 1 }}>
          <Typography variant="body2" color="text.secondary">
            {t('Current owner: {username} ({name}).', { username: workspace.ownerUsername, name: workspace.ownerName || '—' })}
            {t('After transfer the workspace belongs to the target user.')}
          </Typography>
          <TextField label={t('Target username')} aria-label={t('Target username')} value={username} onChange={(e) => setUsername(e.target.value)}
            fullWidth autoFocus
            onKeyDown={(e) => { if (e.key === 'Enter') submit() }} />
          {error && <Typography variant="body2" color="error">{error}</Typography>}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>{t('Cancel')}</Button>
        <Button variant="contained" disabled={busy || !username.trim()} onClick={submit}>{t('Confirm')}</Button>
      </DialogActions>
    </Dialog>
  )
}

/** 删除确认（统一 ConfirmDialog destructive）：e2e 锚点 .admin-delete-dialog 与「级联删除」「取消」保留 */
function DeleteConfirm({ workspace, onClose, onSuccess }: {
  workspace: AdminWorkspaceItem
  onClose: () => void
  onSuccess: () => void
}) {
  const { t } = useI18n()
  const { notifyError } = useNotification()
  const [busy, setBusy] = useState(false)

  const submit = async () => {
    if (busy) return
    setBusy(true)
    try {
      await workspaceDelete(workspace.id)
      onSuccess()
    } catch {
      notifyError(t('Delete failed. Please retry.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <ConfirmDialog
      open
      title={t('Delete workspace: {name}', { name: workspace.name })}
      destructive
      pending={busy}
      paperClassName="admin-delete-dialog"
      confirmLabel={t('Confirm delete')}
      onClose={onClose}
      onConfirm={submit}
    >
      {t('Current owner: {username} ({name}).', { username: workspace.ownerUsername, name: workspace.ownerName || '—' })}
      {t('Scale: {members} members, {servers} servers.', { members: workspace.memberCount, servers: workspace.serverCount })}
      {t('This cascade-deletes all servers with their endpoints, scenes and request logs. This cannot be undone.')}
    </ConfirmDialog>
  )
}
