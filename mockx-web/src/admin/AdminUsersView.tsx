import { useCallback, useEffect, useState } from 'react'
import { Box, Button, IconButton, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Tooltip, Typography, Dialog, DialogTitle, DialogContent, DialogActions } from '@mui/material'
import { Iconify } from '../components/iconify'
import { AdminUserItem, userCreate, userDisable, userEnable, userResetPassword, userSetQuota, usersPage, Page } from './adminApi'
import { useI18n } from '../i18n'

type DialogState =
  | { kind: 'create' }
  | { kind: 'reset'; user: AdminUserItem }
  | { kind: 'quota'; user: AdminUserItem }
  | null

/** 用户视图：业务用户（users 表）总览 + 治理动作（建户/启停/重置密码/配额）。 */
export default function AdminUsersView({ readOnly }: { readOnly?: boolean } = {}) {
  const { t } = useI18n()
  const [page, setPage] = useState<Page<AdminUserItem>>({ total: 0, items: [] })
  const [pageNumber, setPageNumber] = useState(1)
  const [keyword, setKeyword] = useState('')
  const [applied, setApplied] = useState('')
  const [dialog, setDialog] = useState<DialogState>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback((pn: number, kw: string) => {
    usersPage(pn, kw).then(setPage).catch(() => setError('加载失败'))
  }, [])
  useEffect(() => { load(pageNumber, applied) }, [pageNumber, applied, load])

  const act = async (fn: () => Promise<void>) => {
    setBusy(true)
    setError(null)
    try {
      await fn()
      setDialog(null)
      load(pageNumber, applied)
    } catch {
      setError('操作失败，请重试')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Stack spacing={2}>
      <Stack direction="row" alignItems="center" justifyContent="space-between">
        <Box>
          <Typography variant="h6">{t('Users')}</Typography>
          <Typography variant="body2" sx={{ color: 'text.secondary' }}>平台业务用户（users 表）的建号、启停、重置密码与配额治理</Typography>
        </Box>
      </Stack>
      <Stack direction="row" spacing={1.5} alignItems="center">
        <TextField size="small" label="搜索用户名/姓名" aria-label="搜索用户名/姓名" value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
          onKeyDown={(e) => { if (e.key === 'Enter') { setPageNumber(1); setApplied(keyword.trim()) } }}
          sx={{ width: 260 }} />
        <Button variant="text" onClick={() => { setPageNumber(1); setApplied(keyword.trim()) }}>搜索</Button>
        <Box sx={{ flex: 1 }} />
        {!readOnly && (
          <Button variant="contained" startIcon={<Iconify icon="eva:plus-outline" />} onClick={() => setDialog({ kind: 'create' })}>
            新建用户
          </Button>
        )}
      </Stack>
      {error && <Typography variant="body2" color="error">{error}</Typography>}
      <TableContainer component={Paper} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: '16px' }}>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>ID</TableCell>
              <TableCell>用户名</TableCell>
              <TableCell>姓名</TableCell>
              <TableCell>角色</TableCell>
              <TableCell>状态</TableCell>
              <TableCell>创建时间</TableCell>
              <TableCell align="right">治理动作</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {page.items.map((u) => (
              <TableRow key={u.id} className="admin-user-row">
                <TableCell>{u.id}</TableCell>
                <TableCell>{u.username}</TableCell>
                <TableCell>{u.name || '—'}</TableCell>
                <TableCell>{u.role}</TableCell>
                <TableCell>{u.status === 'ENABLED' ? '启用' : '禁用'}</TableCell>
                <TableCell>{(u.createdAt || '').slice(0, 10)}</TableCell>
                <TableCell align="right">
                  {readOnly ? null : u.status === 'ENABLED' ? (
                    <Tooltip title="禁用"><IconButton size="small" disabled={busy}
                      onClick={() => act(() => userDisable(u.id))}><Iconify icon="eva:eye-off-outline" /></IconButton></Tooltip>
                  ) : (
                    <Tooltip title="启用"><IconButton size="small" disabled={busy}
                      onClick={() => act(() => userEnable(u.id))}><Iconify icon="eva:eye-outline" /></IconButton></Tooltip>
                  )}
                  <Tooltip title="重置密码"><IconButton size="small" disabled={busy}
                    onClick={() => setDialog({ kind: 'reset', user: u })}><Iconify icon="solar:pen-bold" /></IconButton></Tooltip>
                  <Tooltip title="配额"><IconButton size="small" disabled={busy}
                    onClick={() => setDialog({ kind: 'quota', user: u })}><Iconify icon="eva:settings-2-outline" /></IconButton></Tooltip>
                </TableCell>
              </TableRow>
            ))}
            {page.items.length === 0 && (
              <TableRow><TableCell colSpan={7} align="center" sx={{ py: 4, color: 'text.secondary' }}>暂无用户</TableCell></TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>
      <Stack direction="row" spacing={1.5} alignItems="center">
        <Button size="small" disabled={pageNumber <= 1} onClick={() => setPageNumber(pageNumber - 1)}>上一页</Button>
        <Typography variant="body2" color="text.secondary">第 {pageNumber} 页 / 共 {page.total} 条</Typography>
        <Button size="small" disabled={pageNumber * 20 >= page.total} onClick={() => setPageNumber(pageNumber + 1)}>下一页</Button>
      </Stack>
      <AdminUserDialog state={dialog} busy={busy} onClose={() => setDialog(null)}
        onSubmit={async (payload) => {
          if (payload.kind === 'create') await act(() => userCreate(payload.username, payload.password, payload.name))
          else if (payload.kind === 'reset') await act(() => userResetPassword(payload.userId, payload.password))
          else if (payload.kind === 'quota') await act(() => userSetQuota(payload.userId, payload.server, payload.endpoint, payload.rps))
        }} />
    </Stack>
  )
}

type DialogPayload =
  | { kind: 'create'; username: string; password: string; name: string }
  | { kind: 'reset'; userId: number; password: string }
  | { kind: 'quota'; userId: number; server: number | null; endpoint: number | null; rps: number | null }

function AdminUserDialog({ state, busy, onClose, onSubmit }: {
  state: DialogState
  busy: boolean
  onClose: () => void
  onSubmit: (payload: DialogPayload) => Promise<void>
}) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [name, setName] = useState('')
  const [quotaServer, setQuotaServer] = useState('')
  const [quotaEndpoint, setQuotaEndpoint] = useState('')
  const [quotaRps, setQuotaRps] = useState('')
  useEffect(() => {
    setUsername(''); setPassword(''); setName(''); setQuotaServer(''); setQuotaEndpoint(''); setQuotaRps('')
  }, [state])
  if (!state) return null
  const num = (s: string) => (s.trim() === '' ? null : Number(s))
  return (
    <Dialog open onClose={onClose} maxWidth="xs" fullWidth>
      <DialogTitle>
        {state.kind === 'create' ? '新建业务用户' : state.kind === 'reset' ? `重置密码：${state.user.username}` : `设置配额：${state.user.username}`}
      </DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }}>
          {state.kind === 'create' && (
            <>
              <TextField label="用户名" value={username} onChange={(e) => setUsername(e.target.value)} fullWidth />
              <TextField label="初始密码" value={password} onChange={(e) => setPassword(e.target.value)} fullWidth />
              <TextField label="显示名（可选）" value={name} onChange={(e) => setName(e.target.value)} fullWidth />
            </>
          )}
          {state.kind === 'reset' && (
            <TextField label="新密码" value={password} onChange={(e) => setPassword(e.target.value)} fullWidth autoFocus />
          )}
          {state.kind === 'quota' && (
            <>
              <TextField label="服务器数配额（留空保持不变）" value={quotaServer} onChange={(e) => setQuotaServer(e.target.value)} fullWidth />
              <TextField label="端点数配额（留空保持不变）" value={quotaEndpoint} onChange={(e) => setQuotaEndpoint(e.target.value)} fullWidth />
              <TextField label="每秒请求配额（留空保持不变）" value={quotaRps} onChange={(e) => setQuotaRps(e.target.value)} fullWidth />
            </>
          )}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>取消</Button>
        <Button variant="contained" disabled={busy}
          onClick={() => {
            if (state.kind === 'create') onSubmit({ kind: 'create', username: username.trim(), password, name: name.trim() })
            else if (state.kind === 'reset') onSubmit({ kind: 'reset', userId: state.user.id, password })
            else onSubmit({ kind: 'quota', userId: state.user.id, server: num(quotaServer), endpoint: num(quotaEndpoint), rps: num(quotaRps) })
          }}>
          确定
        </Button>
      </DialogActions>
    </Dialog>
  )
}
