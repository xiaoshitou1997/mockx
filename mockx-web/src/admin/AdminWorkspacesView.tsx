import { useCallback, useEffect, useState } from 'react'
import { Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography } from '@mui/material'
import { Iconify } from '../components/iconify'
import { AdminWorkspaceItem, AdminWorkspaceMemberItem, Page, usersPage, workspaceDelete, workspaceMembers, workspaceTransfer, workspacesPage } from './adminApi'

/** 成员角色中文名（工作区成员域：OWNER 隐含自归属，成员域为 EDITOR/VIEWER）。 */
const MEMBER_ROLE_LABELS: Record<string, string> = {
  OWNER: '所有者',
  EDITOR: '编辑者',
  VIEWER: '观察者',
}

/** 工作区监管视图：全平台工作区总览 + 治理动作（成员查看/归属转移/删除级联，2026-12-19 深度缺口批）。AUDITOR 只读：转移与删除入口隐藏。 */
export default function AdminWorkspacesView({ readOnly = false }: { readOnly?: boolean }) {
  const [page, setPage] = useState<Page<AdminWorkspaceItem>>({ total: 0, items: [] })
  const [pageNumber, setPageNumber] = useState(1)
  const [keyword, setKeyword] = useState('')
  const [applied, setApplied] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [transferTarget, setTransferTarget] = useState<AdminWorkspaceItem | null>(null)
  const [membersTarget, setMembersTarget] = useState<AdminWorkspaceItem | null>(null)
  const [deleteTarget, setDeleteTarget] = useState<AdminWorkspaceItem | null>(null)

  const load = useCallback((pn: number, kw: string) => {
    workspacesPage(pn, kw).then(setPage).catch(() => setError('加载失败'))
  }, [])
  useEffect(() => { load(pageNumber, applied) }, [pageNumber, applied, load])

  return (
    <Stack spacing={2}>
      <Stack direction="row" spacing={1.5} alignItems="center">
        <TextField size="small" label="搜索工作区名" aria-label="搜索工作区名" value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
          onKeyDown={(e) => { if (e.key === 'Enter') { setPageNumber(1); setApplied(keyword.trim()) } }}
          sx={{ width: 260 }} />
        <Button variant="text" onClick={() => { setPageNumber(1); setApplied(keyword.trim()) }}>搜索</Button>
        <Box sx={{ flex: 1 }} />
      </Stack>
      {error && <Typography variant="body2" color="error">{error}</Typography>}
      {notice && <Typography variant="body2" color="success.main">{notice}</Typography>}
      <TableContainer component={Paper} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: '16px' }}>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>ID</TableCell>
              <TableCell>工作区名</TableCell>
              <TableCell>归属用户</TableCell>
              <TableCell>显示名</TableCell>
              <TableCell>创建时间</TableCell>
              <TableCell align="right">成员</TableCell>
              <TableCell align="right">服务</TableCell>
              <TableCell align="right">操作</TableCell>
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
                    onClick={() => { setNotice(null); setError(null); setMembersTarget(w) }}
                    sx={{ minWidth: 0, px: 1, fontWeight: 600, color: 'text.secondary', '&:hover': { color: 'primary.main', bgcolor: 'transparent' } }}>
                    成员
                  </Button>
                  {!readOnly && (
                    <>
                      <Button size="small" startIcon={<Iconify icon="eva:swap-outline" />}
                        onClick={() => { setNotice(null); setError(null); setTransferTarget(w) }}
                        sx={{ minWidth: 0, px: 1, fontWeight: 600, color: 'text.secondary', '&:hover': { color: 'primary.main', bgcolor: 'transparent' } }}>
                        转移
                      </Button>
                      <Button size="small" className="admin-ws-delete-btn" startIcon={<Iconify icon="eva:trash-2-outline" />}
                        onClick={() => { setNotice(null); setError(null); setDeleteTarget(w) }}
                        sx={{ minWidth: 0, px: 1, fontWeight: 600, color: 'error.main', '&:hover': { bgcolor: 'transparent' } }}>
                        删除
                      </Button>
                    </>
                  )}
                </TableCell>
              </TableRow>
            ))}
            {page.items.length === 0 && (
              <TableRow><TableCell colSpan={8} align="center" sx={{ py: 4, color: 'text.secondary' }}>暂无工作区</TableCell></TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>
      <Stack direction="row" spacing={1.5} alignItems="center">
        <Button size="small" disabled={pageNumber <= 1} onClick={() => setPageNumber(pageNumber - 1)}>上一页</Button>
        <Typography variant="body2" color="text.secondary">第 {pageNumber} 页 / 共 {page.total} 条</Typography>
        <Button size="small" disabled={pageNumber * 20 >= page.total} onClick={() => setPageNumber(pageNumber + 1)}>下一页</Button>
      </Stack>
      <TransferDialog
        workspace={transferTarget}
        onClose={() => setTransferTarget(null)}
        onSuccess={(ws, username) => {
          setTransferTarget(null)
          setNotice(`工作区「${ws.name}」已转移给 ${username}`)
          load(pageNumber, applied)
        }}
      />
      <MembersDialog workspace={membersTarget} onClose={() => setMembersTarget(null)} />
      <DeleteDialog
        workspace={deleteTarget}
        busy={false}
        onClose={() => setDeleteTarget(null)}
        onSuccess={(ws) => {
          setDeleteTarget(null)
          setNotice(`工作区「${ws.name}」已删除（含 ${ws.serverCount} 个服务级联清理）`)
          load(pageNumber, applied)
        }}
      />
    </Stack>
  )
}

/** 成员对话框：GET members 监管只读展示（OWNER 行 + 成员行）。 */
function MembersDialog({ workspace, onClose }: { workspace: AdminWorkspaceItem | null; onClose: () => void }) {
  const [members, setMembers] = useState<AdminWorkspaceMemberItem[]>([])
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    setMembers([])
    setError(null)
    if (workspace) {
      workspaceMembers(workspace.id).then(setMembers).catch(() => setError('加载失败'))
    }
  }, [workspace])
  if (!workspace) return null
  return (
    <Dialog open onClose={onClose} maxWidth="xs" fullWidth PaperProps={{ className: 'admin-members-dialog' }}>
      <DialogTitle>成员：{workspace.name}</DialogTitle>
      <DialogContent>
        {error && <Typography variant="body2" color="error">{error}</Typography>}
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>用户名</TableCell>
              <TableCell>显示名</TableCell>
              <TableCell>角色</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {members.map((m) => (
              <TableRow key={m.id} className="admin-member-row">
                <TableCell>{m.username}</TableCell>
                <TableCell>{m.name || '—'}</TableCell>
                <TableCell>{MEMBER_ROLE_LABELS[m.role] ?? m.role}</TableCell>
              </TableRow>
            ))}
            {members.length === 0 && !error && (
              <TableRow><TableCell colSpan={3} align="center" sx={{ py: 3, color: 'text.secondary' }}>加载中…</TableCell></TableRow>
            )}
          </TableBody>
        </Table>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>关闭</Button>
      </DialogActions>
    </Dialog>
  )
}

/** 删除对话框：展示级联规模（成员/服务数），确认后 DELETE（SUPER/OPS；AUDITOR 无入口）。 */
function DeleteDialog({ workspace, onClose, onSuccess }: {
  workspace: AdminWorkspaceItem | null
  busy: boolean
  onClose: () => void
  onSuccess: (workspace: AdminWorkspaceItem) => void
}) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    setError(null)
  }, [workspace])
  if (!workspace) return null

  const submit = async () => {
    setBusy(true)
    setError(null)
    try {
      await workspaceDelete(workspace.id)
      onSuccess(workspace)
    } catch {
      setError('删除失败，请重试')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Dialog open onClose={onClose} maxWidth="xs" fullWidth PaperProps={{ className: 'admin-delete-dialog' }}>
      <DialogTitle>删除工作区：{workspace.name}</DialogTitle>
      <DialogContent>
        <Stack spacing={1.5} sx={{ mt: 1 }}>
          <Typography variant="body2" color="text.secondary">
            当前归属：{workspace.ownerUsername}（{workspace.ownerName || '—'}）。规模：{workspace.memberCount} 名成员、{workspace.serverCount} 个服务。
          </Typography>
          <Typography variant="body2" color="error">
            将级联删除全部服务及其端点、场景、请求记录，删除不可恢复。
          </Typography>
          {error && <Typography variant="body2" color="error">{error}</Typography>}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>取消</Button>
        <Button variant="contained" color="error" className="admin-delete-confirm" disabled={busy} onClick={submit}>确认删除</Button>
      </DialogActions>
    </Dialog>
  )
}

/** 归属转移对话框：输入目标用户名 → 前端按用户名精确解析 userId（/admin-api/users/page?keyword=）→ PUT transfer {targetUserId} */
function TransferDialog({ workspace, onClose, onSuccess }: {
  workspace: AdminWorkspaceItem | null
  onClose: () => void
  onSuccess: (workspace: AdminWorkspaceItem, username: string) => void
}) {
  const [username, setUsername] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    setUsername('')
    setError(null)
  }, [workspace])
  if (!workspace) return null

  const submit = async () => {
    const target = username.trim()
    if (!target) return
    setBusy(true)
    setError(null)
    try {
      const matched = await usersPage(1, target)
      const hit = matched.items.find((u) => u.username === target)
      if (!hit) {
        setError('未找到该用户名对应的用户，请确认后重试')
        return
      }
      await workspaceTransfer(workspace.id, hit.id)
      onSuccess(workspace, hit.username)
    } catch {
      setError('转移失败，请重试')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Dialog open onClose={onClose} maxWidth="xs" fullWidth PaperProps={{ className: 'admin-transfer-dialog' }}>
      <DialogTitle>转移工作区：{workspace.name}</DialogTitle>
      <DialogContent>
        <Stack spacing={1.5} sx={{ mt: 1 }}>
          <Typography variant="body2" color="text.secondary">
            当前归属：{workspace.ownerUsername}（{workspace.ownerName || '—'}）。转移后此工作区将归属目标用户。
          </Typography>
          <TextField label="目标用户名" aria-label="目标用户名" value={username} onChange={(e) => setUsername(e.target.value)}
            fullWidth autoFocus
            onKeyDown={(e) => { if (e.key === 'Enter') submit() }} />
          {error && <Typography variant="body2" color="error">{error}</Typography>}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>取消</Button>
        <Button variant="contained" disabled={busy || !username.trim()} onClick={submit}>确认转移</Button>
      </DialogActions>
    </Dialog>
  )
}
