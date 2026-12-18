import { useState } from 'react'
import { Navigate, useNavigate } from 'react-router-dom'
import { Box, Button, ButtonBase, Chip, Stack, Typography } from '@mui/material'
import { Iconify } from '../components/iconify'
import { varAlpha } from '../theme'
import { ADMIN_ROLES, useAuth } from '../auth'
import AdminUsersView from './AdminUsersView'
import AdminWorkspacesView from './AdminWorkspacesView'

/** R1' 合表改向：管理员并入 users 表（role ∈ SUPER/OPS/AUDITOR），单登录单令牌。
 * 管理台挂主 SPA /admin 前端路由，与用户面共用同一会话（AuthContext，mockx_admin_user 独立会话域已删）：
 * 组件内按角色守卫——非管理员（含未登录）一律回首页；侧栏两组，AUDITOR 只读徽标保留。 */
const NAV: { key: 'users' | 'workspaces'; label: string; icon: string }[] = [
  { key: 'users', label: '账号治理', icon: 'eva:people-outline' },
  { key: 'workspaces', label: '工作区监管', icon: 'eva:folder-outline' },
]

export default function AdminApp() {
  const { user, logout } = useAuth()
  const nav = useNavigate()
  const [view, setView] = useState<'users' | 'workspaces'>('users')

  if (!user || !ADMIN_ROLES.includes(user.role)) {
    // 非管理员：回用户面首页（未登录由业务面路由守卫接去登录页）
    return <Navigate to="/" replace />
  }

  const handleLogout = async () => {
    // 服务端吊销会话并清 HttpOnly Cookie；管理台与用户面同会话域
    await logout()
    nav('/login')
  }

  const auditor = user.role === 'AUDITOR'

  return (
    <Box sx={{ minHeight: '100dvh', display: 'flex', bgcolor: 'background.default' }}>
      {/* 侧栏（minimal NavDesktop 同构：Logo → 导航 → 底部账户） */}
      <Box
        component="aside"
        className="admin-sidebar"
        sx={{
          width: 240, flex: '0 0 auto', display: 'flex', flexDirection: 'column',
          position: 'sticky', top: 0, height: '100dvh',
          borderRight: (t) => `1px dashed ${t.palette.divider}`, bgcolor: 'background.paper',
        }}
      >
        <Stack direction="row" alignItems="center" spacing={1.5} sx={{ px: 2.5, pt: 2.5, pb: 2 }}>
          <Iconify icon="eva:shield-outline" sx={{ color: 'primary.main' }} />
          <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>MockX 管理控制台</Typography>
        </Stack>
        <Box component="nav" className="admin-nav" sx={{ px: 1.5, display: 'flex', flexDirection: 'column', gap: 0.5 }}>
          {NAV.map((item) => {
            const active = view === item.key
            return (
              <ButtonBase
                key={item.key}
                onClick={() => setView(item.key)}
                className="admin-nav-item"
                aria-current={active ? 'page' : undefined}
                sx={{
                  px: 2, height: 40, borderRadius: 1, justifyContent: 'flex-start', gap: 2,
                  typography: 'body2', fontWeight: active ? 600 : 500, color: active ? 'primary.main' : 'text.secondary',
                  ...(active && { bgcolor: (t) => varAlpha(t.palette.primary.main, 0.08) }),
                  '&:hover': { bgcolor: (t) => varAlpha(t.palette.primary.main, 0.16) },
                }}
              >
                <Box component="span" sx={{ width: 24, height: 24, flex: '0 0 auto' }}>
                  <Iconify icon={item.icon} size={20} />
                </Box>
                {item.label}
              </ButtonBase>
            )
          })}
        </Box>
        <Box sx={{ mt: 'auto', px: 2, pb: 2.5 }}>
          <Stack direction="row" alignItems="center" spacing={1} sx={{ mb: 1.5 }}>
            <Typography variant="body2" sx={{ fontWeight: 600, flex: 1 }}>
              {user.name || user.username}
            </Typography>
            <Chip size="small" label={user.role} color={auditor ? 'warning' : 'primary'} variant="outlined" />
          </Stack>
          <Button fullWidth size="small" color="inherit" startIcon={<Iconify icon="eva:power-outline" />} onClick={handleLogout}>
            退出登录
          </Button>
        </Box>
      </Box>

      {/* 主内容列 */}
      <Box component="main" sx={{ flex: 1, minWidth: 0, p: 3 }}>
        {view === 'users' && <AdminUsersView readOnly={auditor} />}
        {view === 'workspaces' && <AdminWorkspacesView />}
        <Box component="footer" sx={{ mt: 4, color: 'text.disabled', typography: 'caption' }}>
          R1' 合表改向：管理员并入 users 表（role ∈ USER/SUPER/OPS/AUDITOR），单登录单令牌；/admin-api 治理面由后端
          hasAnyAuthority(ROLE_SUPER/OPS/AUDITOR) 守卫（USER 令牌 403；AUDITOR 写操作后端拒绝、前端只读）。
          角色权限视图随 RBAC 退役删除。本控制台仅做治理动作，不承载业务数据 CRUD。
        </Box>
      </Box>
    </Box>
  )
}
