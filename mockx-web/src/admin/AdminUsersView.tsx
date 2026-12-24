import { CellText } from '../shared/components/CellText';
import { useCallback, useEffect, useState, useRef } from 'react'
import { Box, Button, IconButton, MenuItem, Paper, Skeleton, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Tooltip, Typography, Dialog, DialogTitle, DialogContent, DialogActions } from '@mui/material'
import { Iconify } from '../components/iconify'
import { useNotification } from '../shared/components/Notification'
import { ToolbarSearch } from '../shared/components/Toolbar'
import { EmptyRow, LoadError, notify, Page, status } from '../shared/components/Page'
import { ListSkeleton } from '../shared/components/ListSkeleton'
import { PaginationFooter } from '../shared/components/PaginationFooter'
import { AdminUserItem, userCreate, userDisable, userEnable, userResetPassword, userUpdate, usersPage, Page as ApiPage } from './adminApi'
import { useAuth } from '../auth'
import { usePageParams } from '../shared/usePageParams'
import { useGlobalDense } from '../shared/useGlobalDense'
import { ACTIONS_ICON_WIDTH, COL } from '../shared/table-columns';
import { DateTimeCell } from '../shared/components/DateTimeCell';
import { useI18n } from '../i18n'

type DialogState =
  | { kind: 'create' }
  | { kind: 'reset'; user: AdminUserItem }
  | { kind: 'toggle'; user: AdminUserItem; next: 'enable' | 'disable' }
  | { kind: 'role'; user: AdminUserItem }
  | null

/** 角色标签键（R1' 四值模型）：映射到 i18n 键，渲染层只过 t() */
const ROLE_LABEL_KEYS: Record<string, string> = {
  USER: 'User',
  SUPER: 'Super admin',
  OPS: 'Ops',
  AUDITOR: 'Auditor',
}

/** 用户视图（HLD §6.12 状态族）：骨架/LoadError/toast/EmptyRow/PaginationFooter；AUDITOR 只读（写控件隐藏）。 */
export default function AdminUsersView() {
  const { t } = useI18n()
  const { user } = useAuth()
  const canWrite = user?.role === 'SUPER' || user?.role === 'OPS'
  const { notifyError } = useNotification()
  const [page, setPage] = useState<ApiPage<AdminUserItem> | undefined>(undefined)
  // URL 同步（骨架纪律 §5-2）：分页/筛选参数落 URL（replace），浏览器前进后退跟随
  const { searchParams, getNum, set } = usePageParams()
  const [pageNumber, setPageNumber] = useState(() => getNum('page', 1))
  const [pageSize, setPageSize] = useState(() => getNum('size', 20))
  const [keyword, setKeyword] = useState('')
  const [applied, setApplied] = useState('')
  // 搜索即滤（ToolbarSearch 规范 §表单）：300ms 防抖回写 applied 触发取数
  const mountedRef = useRef(true)
  useEffect(() => {
    if (mountedRef.current) { mountedRef.current = false; return }
    const timer = setTimeout(() => { setPageNumber(1); setApplied(keyword.trim()) }, 300)
    return () => clearTimeout(timer)
  }, [keyword])
  const [loadFailed, setLoadFailed] = useState(false)
  const [dialog, setDialog] = useState<DialogState>(null)
  const [busy, setBusy] = useState(false)

  const load = useCallback((pn: number, ps: number, kw: string) => {
    setLoadFailed(false)
    notify(
      usersPage(pn, kw, ps).then((data) => setPage(data)),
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

  const act = async (fn: () => Promise<void>) => {
    setBusy(true)
    try {
      await fn()
      setDialog(null)
      load(pageNumber, pageSize, applied)
    } finally {
      setBusy(false)
    }
  }

  // Dense 紧凑行：全局偏好（useGlobalDense，跨页生效）
  const [dense] = useGlobalDense()

  if (loadFailed) return <LoadError title={t('Users')} onRetry={() => load(pageNumber, pageSize, applied)} />

  return (
    <Stack spacing={2}>
      <Page
        title={t('Users')}
        action={
          <Stack direction="row" spacing={1.5} alignItems="center" flexWrap="wrap" useFlexGap>
            <ToolbarSearch placeholder={t('Search username or name')} value={keyword} onChange={setKeyword} ariaLabel={t('Search username or name')} />
            {canWrite && (
              <Button variant="contained" startIcon={<Iconify icon="eva:plus-outline" />} onClick={() => setDialog({ kind: 'create' })}>
                {t('New user')}
              </Button>
            )}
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
                  <TableCell width={COL.ID}>{t('ID')}</TableCell>
                  <TableCell width={COL.NAME}>{t('Username')}</TableCell>
                  <TableCell width={COL.NAME}>{t('Display name')}</TableCell>
                  <TableCell width={COL.ENUM}>{t('Role')}</TableCell>
                  <TableCell width={COL.ENUM}>{t('Status')}</TableCell>
                  <TableCell width={COL.DATETIME}>{t('Created at')}</TableCell>
                  <TableCell width={ACTIONS_ICON_WIDTH} align="right">{t('Governance actions')}</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {page.items.map((u) => (
                  <TableRow key={u.id} className="admin-user-row">
                    <TableCell>{u.id}</TableCell>
                    <TableCell><CellText>{u.username}</CellText></TableCell>
                    <TableCell><CellText>{u.name || '—'}</CellText></TableCell>
                    <TableCell>{t(ROLE_LABEL_KEYS[u.role] ?? u.role)}</TableCell>
                    <TableCell>{status(u.status, t)}</TableCell>
                    <TableCell><DateTimeCell value={u.createdAt} /></TableCell>
                    <TableCell align="right">
                      {canWrite ? (
                        <>
                          {u.status === 'ENABLED' ? (
                            <Tooltip title={t('Disable')}><IconButton size="small" disabled={busy}
                              onClick={() => setDialog({ kind: 'toggle', user: u, next: 'disable' })}><Iconify icon="eva:eye-off-outline" /></IconButton></Tooltip>
                          ) : (
                            <Tooltip title={t('Enable')}><IconButton size="small" disabled={busy}
                              onClick={() => setDialog({ kind: 'toggle', user: u, next: 'enable' })}><Iconify icon="eva:eye-outline" /></IconButton></Tooltip>
                          )}
                          <Tooltip title={t('Change role')}><IconButton size="small" disabled={busy}
                            onClick={() => setDialog({ kind: 'role', user: u })}><Iconify icon="eva:people-outline" /></IconButton></Tooltip>
                          <Tooltip title={t('Reset password')}><IconButton size="small" disabled={busy}
                            onClick={() => setDialog({ kind: 'reset', user: u })}><Iconify icon="solar:pen-bold" /></IconButton></Tooltip>
                        </>
                      ) : null}
                    </TableCell>
                  </TableRow>
                ))}
                {page.items.length === 0 && <EmptyRow columns={7} message={t('No users yet.')} />}
              </TableBody>
            </Table>
          </TableContainer>
          <PaginationFooter total={page.total} page={pageNumber} size={pageSize} onChange={(p, s) => { setPageNumber(p); setPageSize(s); set({ page: p, size: s }) }} />
        </>
      )}
      </Page>
      <AdminUserDialog state={dialog} busy={busy} onClose={() => setDialog(null)}
        onSubmit={async (payload) => {
          if (payload.kind === 'create') await act(() => userCreate(payload.username, payload.password, payload.name))
          else if (payload.kind === 'reset') await act(() => userResetPassword(payload.userId, payload.password))
          else if (payload.kind === 'toggle') await act(() => (payload.next === 'enable' ? userEnable(payload.userId) : userDisable(payload.userId)))
          else if (payload.kind === 'role') await act(() => userUpdate(payload.userId, payload.name, payload.role))
        }} />
    </Stack>
  )
}

type DialogPayload =
  | { kind: 'create'; username: string; password: string; name: string }
  | { kind: 'reset'; userId: number; password: string }
  | { kind: 'toggle'; userId: number; next: 'enable' | 'disable' }
  | { kind: 'role'; userId: number; name: string; role: string }

function AdminUserDialog({ state, busy, onClose, onSubmit }: {
  state: DialogState
  busy: boolean
  onClose: () => void
  onSubmit: (payload: DialogPayload) => Promise<void>
}) {
  const { t } = useI18n()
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
    <Dialog open onClose={busy ? undefined : onClose} maxWidth="xs" fullWidth>
      <DialogTitle>
        {state.kind === 'create' ? t('Create business user') : state.kind === 'reset' ? t('Reset password: {name}', { name: state.user.username }) : state.kind === 'toggle' ? (state.next === 'enable' ? t('Enable user: {name}', { name: state.user.username }) : t('Disable user: {name}', { name: state.user.username })) : t('Change role: {name}', { name: state.user.username })}
      </DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }}>
          {state.kind === 'create' && (
            <>
              <TextField label={t('Username')} value={username} onChange={(e) => setUsername(e.target.value)} fullWidth />
              <TextField label={t('Initial password')} value={password} onChange={(e) => setPassword(e.target.value)} fullWidth />
              <TextField label={t('Display name')} value={name} onChange={(e) => setName(e.target.value)} fullWidth />
            </>
          )}
          {state.kind === 'toggle' && (
            <Typography variant="body2" color="text.secondary">{state.next === 'enable' ? t('The account can sign in again.') : t('The account can no longer sign in; running mock servers keep serving.')}</Typography>
          )}
          {state.kind === 'reset' && (
            <TextField label={t('New password')} value={password} onChange={(e) => setPassword(e.target.value)} fullWidth autoFocus />
          )}
          {state.kind === 'role' && (
            <>
              <TextField select label={t('Role')} value={role} onChange={(e) => setRole(e.target.value)} fullWidth autoFocus>
                {Object.entries(ROLE_LABEL_KEYS).map(([value, key]) => (
                  <MenuItem key={value} value={value}>{t(key)}</MenuItem>
                ))}
              </TextField>
              <Typography variant="body2" color="text.secondary">
                {t('After switching to an admin role (SUPER/OPS/AUDITOR) the account signs into the admin console; you cannot change your own role, and at least one enabled super admin must remain.')}
              </Typography>
            </>
          )}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>{t('Cancel')}</Button>
        {/* 必填未满足禁用主按钮（统一规范 §3.12 + CLAUDE.md 表单规范）：不再 toast 报校验错 */}
        <Button
          variant="contained"
          disabled={busy || (state.kind === 'create' && (!username.trim() || !password)) || (state.kind === 'reset' && !password)}
          onClick={() => {
            if (state.kind === 'create') {
              onSubmit({ kind: 'create', username: username.trim(), password, name: name.trim() })
            } else if (state.kind === 'reset') {
              onSubmit({ kind: 'reset', userId: state.user.id, password })
            } else if (state.kind === 'toggle') {
              onSubmit({ kind: 'toggle', userId: state.user.id, next: state.next })
            } else {
              onSubmit({ kind: 'role', userId: state.user.id, name: state.user.name ?? '', role })
            }
          }}>
          {t('Confirm')}
        </Button>
      </DialogActions>
    </Dialog>
  )
}
