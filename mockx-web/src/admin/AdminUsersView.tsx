import { useCallback, useEffect, useState } from 'react'
import { Box, Button, IconButton, MenuItem, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Tooltip, Typography, Dialog, DialogTitle, DialogContent, DialogActions } from '@mui/material'
import { Iconify } from '../components/iconify'
import { AdminUserItem, userCreate, userDisable, userEnable, userResetPassword, userUpdate, usersPage, Page } from './adminApi'
import { useI18n } from '../i18n'

type DialogState =
  | { kind: 'create' }
  | { kind: 'reset'; user: AdminUserItem }
  | { kind: 'role'; user: AdminUserItem }
  | null

/** 角色中文名（表格列与角色对话框共用）：USER=业务用户，其余为平台管理面角色（R1' 四值模型）。 */
const ROLE_LABELS: Record<string, string> = {
  USER: '用户',
  SUPER: '超级管理员',
  OPS: '运维',
  AUDITOR: '审计',
}

/** 用户视图：业务用户（users 表）总览 + 治理动作（建户/角色/启停/重置密码）。 */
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
          <Typography variant="body2" sx={{ color: 'text.secondary' }}>平台业务用户（users 表）的建号、角色、启停与密码治理</Typography>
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
                <TableCell>{ROLE_LABELS[u.role] ?? u.role}</TableCell>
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
                  <Tooltip title="角色变更"><IconButton size="small" disabled={busy}
                    onClick={() => setDialog({ kind: 'role', user: u })}><Iconify icon="eva:people-outline" /></IconButton></Tooltip>
                  <Tooltip title="重置密码"><IconButton size="small" disabled={busy}
                    onClick={() => setDialog({ kind: 'reset', user: u })}><Iconify icon="solar:pen-bold" /></IconButton></Tooltip>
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
          else if (payload.kind === 'role') await act(() => userUpdate(payload.userId, payload.name, payload.role))
        }} />
    </Stack>
  )
}

type DialogPayload =
  | { kind: 'create'; username: string; password: string; name: string }
  | { kind: 'reset'; userId: number; password: string }
  | { kind: 'role'; userId: number; name: string; role: string }

function AdminUserDialog({ state, busy, onClose, onSubmit }: {
  state: DialogState
  busy: boolean
  onClose: () => void
  onSubmit: (payload: DialogPayload) => Promise<void>
}) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [name, setName] = useState('')
  const [role, setRole] = useState('')
  useEffect(() => {
    setUsername(''); setPassword(''); setName('')
    setRole(state?.kind === 'role' ? state.user.role : '')
  }, [state])
  if (!state) return null
  return (
    <Dialog open onClose={onClose} maxWidth="xs" fullWidth>
      <DialogTitle>
        {state.kind === 'create' ? '新建业务用户' : state.kind === 'reset' ? `重置密码：${state.user.username}` : `角色变更：${state.user.username}`}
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
          {state.kind === 'role' && (
            <>
              <TextField select label="角色" value={role} onChange={(e) => setRole(e.target.value)} fullWidth autoFocus>
                {Object.entries(ROLE_LABELS).map(([value, label]) => (
                  <MenuItem key={value} value={value}>{label}</MenuItem>
                ))}
              </TextField>
              <Typography variant="body2" color="text.secondary">
                改为管理面角色（SUPER/OPS/AUDITOR）后该账号登录进入管理台；不能修改自己的角色，平台至少保留一个启用的超级管理员。
              </Typography>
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
            else onSubmit({ kind: 'role', userId: state.user.id, name: state.user.name ?? '', role })
          }}>
          确定
        </Button>
      </DialogActions>
    </Dialog>
  )
}
