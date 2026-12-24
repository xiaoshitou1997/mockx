import { CellText } from '../shared/components/CellText';
import { useCallback, useEffect, useState, useRef } from 'react'
import { Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, IconButton, Paper, Skeleton, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Tooltip, Typography } from '@mui/material'
import { Iconify } from '../components/iconify'
import { useNotification } from '../shared/components/Notification'
import { ToolbarSearch } from '../shared/components/Toolbar'
import { EmptyRow, LoadError, notify, Page } from '../shared/components/Page'
import { DateTimeCell } from '../shared/components/DateTimeCell'
import { ConfirmDialog } from '../shared/components/ConfirmDialog'
import { ListSkeleton } from '../shared/components/ListSkeleton'
import { PaginationFooter } from '../shared/components/PaginationFooter'
import { AdminWorkspaceItem, AdminWorkspaceMemberItem, Page as ApiPage, usersPage, workspaceDelete, workspaceMembers, workspaceTransfer, workspacesPage } from './adminApi'
import { useAuth } from '../auth'
import { usePageParams } from '../shared/usePageParams'
import { useGlobalDense } from '../shared/useGlobalDense'
import { ACTIONS_ICON_WIDTH, COL } from '../shared/table-columns';
import { useI18n } from '../i18n'

/** 工作区监管视图（HLD §6.12 状态族）：骨架/LoadError/toast/EmptyRow/PaginationFooter 统一族；AUDITOR 只读。
 *  e2e 锚点：.admin-ws-members-btn/.admin-members-dialog/.admin-ws-delete-btn/.admin-delete-dialog/.admin-transfer-dialog 与中文文案全保留。 */
export default function AdminWorkspacesView() {
  const { t } = useI18n()
  const { user } = useAuth()
  const canWrite = user?.role === 'SUPER' || user?.role === 'OPS'
  const { notifyError, notifySuccess, notifyDone } = useNotification()
  const [page, setPage] = useState<ApiPage<AdminWorkspaceItem> | undefined>(undefined)
  // URL 同步（骨架纪律 §5-2）：分页/筛选参数落 URL（replace），浏览器前进后退跟随
  const { searchParams, getNum, set } = usePageParams()
  const [pageNumber, setPageNumber] = useState(() => getNum('page', 1))
  const [pageSize, setPageSize] = useState(() => getNum('size', 20))
  const [keyword, setKeyword] = useState('')
  const [applied, setApplied] = useState('')
  // 搜索即滤（ToolbarSearch 规范）：300ms 防抖
  const mountedRef = useRef(true)
  useEffect(() => {
    if (mountedRef.current) { mountedRef.current = false; return }
    const timer = setTimeout(() => { setPageNumber(1); setApplied(keyword.trim()) }, 300)
    return () => clearTimeout(timer)
  }, [keyword])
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
  // 浏览器前进后退：URL → state 回读
  useEffect(() => {
    const p = getNum('page', 1)
    const s = getNum('size', 20)
    if (p !== pageNumber) setPageNumber(p)
    if (s !== pageSize) setPageSize(s)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams])
  useEffect(() => { load(pageNumber, pageSize, applied) }, [pageNumber, pageSize, applied, load])

  // Dense 紧凑行：全局偏好（useGlobalDense，跨页生效）
  const [dense] = useGlobalDense()

  if (loadFailed) return <LoadError title={t('Workspaces')} onRetry={() => load(pageNumber, pageSize, applied)} />

  return (
    <Stack spacing={2}>
      <Page
        title={t('Workspaces')}
        action={
          <Stack direction="row" spacing={1.5} alignItems="center" flexWrap="wrap" useFlexGap>
            <ToolbarSearch placeholder={t('Search workspace name')} ariaLabel={t('Search workspace name')} value={keyword} onChange={setKeyword} />
          </Stack>
        }
      >
      {page === undefined ? (
        <ListSkeleton rows={6} />
      ) : (
        <>
          <TableContainer component={Paper} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: '16px' }}>
            <Table sx={{ tableLayout: "fixed" }} size={dense ? "small" : "medium"}>
              <TableHead>
                <TableRow>
                  {/* 列语义档（表级设计 2026-12-23）：Owner 合并 Display name；动作列=120px 图标范式（§5-7） */}
                  <TableCell width={COL.ID}>{t('ID')}</TableCell>
                  <TableCell width={COL.NAME}>{t('Name')}</TableCell>
                  <TableCell width={COL.NAME_SUB}>{t('Owner')}</TableCell>
                  <TableCell width={COL.DATETIME}>{t('Created at')}</TableCell>
                  <TableCell width={COL.COUNT}>{t('Members')}</TableCell>
                  <TableCell width={COL.COUNT}>{t('Servers')}</TableCell>
                  <TableCell width={ACTIONS_ICON_WIDTH} align="right">{t('Actions')}</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {page.items.map((w) => (
                  <TableRow key={w.id}>
                    <TableCell>{w.id}</TableCell>
                    <TableCell><CellText>{w.name}</CellText></TableCell>
                    <TableCell>
                      <Box sx={{ minWidth: 0 }}>
                        <CellText>{w.ownerUsername}</CellText>
                        {w.ownerName && w.ownerName !== w.ownerUsername && (
                          <CellText variant="caption" sx={{ color: "text.secondary" }}>{w.ownerName}</CellText>
                        )}
                      </Box>
                    </TableCell>
                    <TableCell><DateTimeCell value={w.createdAt} /></TableCell>
                    <TableCell>{w.memberCount}</TableCell>
                    <TableCell>{w.serverCount}</TableCell>
                    <TableCell align="right">
                      {/* 治理动作=图标+Tooltip（§5-7 动作列 120px 范式）；e2e 锚点 .admin-ws-*-btn 保留 */}
                      <Stack direction="row" justifyContent="flex-end" alignItems="center" spacing={0.5}>
                        <Tooltip title={t('Members')}>
                          <IconButton size="small" className="admin-ws-members-btn" aria-label={t('Members')} onClick={() => { setMembersTarget(w) }}>
                            <Iconify icon="eva:people-outline" size={20} />
                          </IconButton>
                        </Tooltip>
                        {canWrite && (
                          <>
                            <Tooltip title={t('Transfer')}>
                              <IconButton size="small" aria-label={t('Transfer')} onClick={() => { setTransferTarget(w) }}>
                                <Iconify icon="eva:swap-outline" size={20} />
                              </IconButton>
                            </Tooltip>
                            <Tooltip title={t('Delete')}>
                              <IconButton size="small" className="admin-ws-delete-btn" aria-label={t('Delete')} color="error" onClick={() => { setDeleteTarget(w) }}>
                                <Iconify icon="eva:trash-2-outline" size={20} />
                              </IconButton>
                            </Tooltip>
                          </>
                        )}
                      </Stack>
                    </TableCell>
                  </TableRow>
                ))}
                {page.items.length === 0 && <EmptyRow columns={7} message={t('No workspaces yet.')} />}
              </TableBody>
            </Table>
          </TableContainer>
          <PaginationFooter total={page.total} page={pageNumber} size={pageSize} onChange={(p, s) => { setPageNumber(p); setPageSize(s); set({ page: p, size: s }) }} />
        </>
      )}
      </Page>
      {membersTarget && <MembersDialog workspace={membersTarget} onClose={() => setMembersTarget(null)} />}
      {transferTarget && <TransferDialog workspace={transferTarget} onClose={() => setTransferTarget(null)}
        onSuccess={(name) => { setTransferTarget(null); notifyDone(t('Workspace transferred to {name}.', { name })) }} />}
      {deleteTarget && <DeleteConfirm workspace={deleteTarget} onClose={() => setDeleteTarget(null)}
        onSuccess={() => { setDeleteTarget(null); notifyDone(t('Workspace deleted.')); load(pageNumber, pageSize, applied) }} />}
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
      <DialogTitle noWrap sx={{ maxWidth: 400 }} title={t('Members: {name}', { name: workspace.name })}>{t('Members: {name}', { name: workspace.name })}</DialogTitle>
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
      <DialogTitle noWrap sx={{ maxWidth: 400 }} title={t('Transfer workspace: {name}', { name: workspace.name })}>{t('Transfer workspace: {name}', { name: workspace.name })}</DialogTitle>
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
