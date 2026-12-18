import { useCallback, useEffect, useState } from 'react'
import { AppBar, Box, Button, Stack, Tab, Tabs, Toolbar, Typography } from '@mui/material'
import { Iconify } from '../components/iconify'
import { AdminMeResp, login as apiLogin, me as apiMe, logout as apiLogout } from './adminApi'
import AdminLoginPage from './AdminLoginPage'
import AdminUsersView from './AdminUsersView'
import AdminWorkspacesView from './AdminWorkspacesView'

const STORAGE_KEY = 'mockx_admin_user'

function readStored(): AdminMeResp | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    return raw ? (JSON.parse(raw) as AdminMeResp) : null
  } catch {
    return null
  }
}

export default function AdminApp() {
  const [admin, setAdmin] = useState<AdminMeResp | null>(readStored)
  const [view, setView] = useState<'users' | 'workspaces'>('users')
  const [checking, setChecking] = useState(admin != null)
  const [sessionGone, setSessionGone] = useState(false)

  useEffect(() => {
    if (!admin) return
    apiMe().then((me) => {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(me))
      setAdmin(me)
      setChecking(false)
    }).catch(() => {
      localStorage.removeItem(STORAGE_KEY)
      setAdmin(null)
      setSessionGone(true)
      setChecking(false)
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const handleLogin = useCallback(async (username: string, password: string) => {
    const resp = await apiLogin(username, password)
    const identity: AdminMeResp = { adminId: resp.adminId, username: resp.username, name: resp.name, role: resp.role, status: resp.status }
    localStorage.setItem(STORAGE_KEY, JSON.stringify(identity))
    setAdmin(identity)
  }, [])

  const handleLogout = useCallback(async () => {
    try { await apiLogout() } catch { /* 会话已失效视为登出成功 */ }
    localStorage.removeItem(STORAGE_KEY)
    setAdmin(null)
  }, [])

  if (!admin) {
    return <AdminLoginPage onLogin={handleLogin} notice={sessionGone ? '会话已失效，请重新登录' : undefined} />
  }
  if (checking) return null

  return (
    <Box sx={{ minHeight: '100dvh', bgcolor: 'background.default' }}>
      <AppBar position="static" color="default" elevation={0} sx={{ borderBottom: (t) => `1px dashed ${t.palette.divider}` }}>
        <Toolbar>
          <Iconify icon="eva:shield-outline" sx={{ mr: 1.5, color: 'primary.main' }} />
          <Typography variant="subtitle1" sx={{ fontWeight: 700, flex: 1 }}>MockX 管理控制台</Typography>
          <Typography variant="body2" sx={{ color: 'text.secondary', mr: 2 }}>
            {admin.name || admin.username} · {admin.role}
          </Typography>
          <Button size="small" color="inherit" startIcon={<Iconify icon="eva:power-outline" />} onClick={handleLogout}>
            退出登录
          </Button>
        </Toolbar>
      </AppBar>
      <Box sx={{ p: 3 }}>
        <Stack direction="row" alignItems="center" sx={{ mb: 2 }}>
          <Tabs value={view} onChange={(_, v) => setView(v)}>
            <Tab value="users" label="账号治理" />
            <Tab value="workspaces" label="工作区监管" />
          </Tabs>
        </Stack>
        {view === 'users'
          ? <AdminUsersView readOnly={admin.role === 'AUDITOR'} />
          : <AdminWorkspacesView />}
      </Box>
      <Box component="footer" sx={{ px: 3, pb: 2, color: 'text.disabled', typography: 'caption' }}>
        两表分离模型（2026-12-17 裁决）：管理员凭据与业务用户完全隔离，本控制台仅做治理动作，不承载业务数据 CRUD。
      </Box>
    </Box>
  )
}
