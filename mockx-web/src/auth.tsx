import { createContext, ReactNode, useContext, useEffect, useState } from 'react'
import { authApi, workspaceApi, NavigationEntry, SessionProfile, UserRole, WorkspaceAccessRole, WorkspaceMemberRole } from './api'

// R1' 合表改向：单一 users 表，role ∈ USER/SUPER/OPS/AUDITOR；RBAC 权限点体系退役（can() 已删），
// 平台管理员 = 特权用户（isAdmin = role ∈ SUPER/OPS/AUDITOR：跨工作区只读浏览 + 全局总览）。
export const ADMIN_ROLES: UserRole[] = ['SUPER', 'OPS', 'AUDITOR']
export interface AuthUser { userId: number; username: string; name?: string; role: UserRole; navigation: NavigationEntry[] }
export interface Workspace { id: number; name: string; role: WorkspaceAccessRole }
// 会话凭据是 HttpOnly Cookie（浏览器自动携带、JS 不可读），本地只缓存非敏感的用户资料用于首屏渲染
interface AuthState {
  user: AuthUser | null; isAdmin: boolean; canWrite: boolean;
  workspaces: Workspace[]; workspace: Workspace | null; setWorkspace: (workspace: Workspace) => void;
  /** 会话恢复中（刷新后 me()+loadWorkspaces 未落定）：期间不渲染空态/引导，防闪「创建工作区」 */
  sessionRestoring: boolean;
  login: (username: string, password: string) => Promise<SessionProfile>;
  register: (username: string, password: string, name: string) => Promise<SessionProfile>;

  logout: () => Promise<void>;
  backendDown: boolean
}
const AuthContext = createContext<AuthState | null>(null)
function storedUser(): AuthUser | null { try { return JSON.parse(localStorage.getItem('mockx_user') || 'null') } catch { return null } }
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(storedUser)
  const [workspaces, setWorkspaces] = useState<Workspace[]>([])
  const [workspace, setWorkspaceState] = useState<Workspace | null>(null)
  const [backendDown, setBackendDown] = useState(false)
const [sessionRestoring, setSessionRestoring] = useState(true)
  const setWorkspace = (next: Workspace) => { localStorage.setItem('mockx_workspace_id', String(next.id)); setWorkspaceState(next) }
  const loadWorkspaces = async () => { const items = (await workspaceApi.list()).items; setWorkspaces(items); const saved = Number(localStorage.getItem('mockx_workspace_id')); setWorkspaceState(items.find((item) => item.id === saved) || items[0] || null); if (items.length && !items.some((item) => item.id === saved)) localStorage.setItem('mockx_workspace_id', String(items[0].id)); }
  const apply = (data: SessionProfile) => { const next: AuthUser = { userId: data.userId ?? data.id, username: data.username, name: data.name, role: (data.role as UserRole) ?? 'USER', navigation: data.navigation || [] }; localStorage.setItem('mockx_user', JSON.stringify(next)); setUser(next) }
  // Cookie 会话无法在客户端探测：挂载即向 /auth/me 探测，由 401 判定未登录
  useEffect(() => { authApi.me().then((data: SessionProfile) => { apply(data); setBackendDown(false); return loadWorkspaces() }).catch((error: { status?: number }) => {
    // 网络错误/服务端异常 ≠ 未登录：保留会话并标记后端不可用；仅 401/403 才清除会话
    if (error?.status === 401 || error?.status === 403) {
      localStorage.removeItem('mockx_user'); setUser(null)
      return
    }
    setBackendDown(true)
  }).finally(() => setSessionRestoring(false))
  }, [])
  // 后端不可用期间每 8s 轮询恢复：连通后刷新用户/导航/工作区并自动撤掉提示条（2026-09-17 裁决）
  useEffect(() => {
    if (!backendDown) return
    const timer = setInterval(() => {
      authApi.me().then((data: SessionProfile) => {
        apply(data); setBackendDown(false)
        return loadWorkspaces()
      }).catch(() => {})
    }, 8000)
    return () => clearInterval(timer)
  }, [backendDown])
  const clearLocalSession = () => { localStorage.removeItem('mockx_user'); localStorage.removeItem('mockx_workspace_id'); setUser(null); setWorkspaceState(null); setWorkspaces([]) }
  return <AuthContext.Provider value={{
    user, isAdmin: user ? ADMIN_ROLES.includes(user.role) : false, canWrite: Boolean(workspace && (workspace.role === 'OWNER' || workspace.role === WorkspaceMemberRole.EDITOR)),
    workspaces, workspace, setWorkspace, sessionRestoring,
    login: async (u, p) => { const data = await authApi.login(u, p); apply(data); await loadWorkspaces(); return data },
    register: async (u, p, n) => { const data = await authApi.register(u, p, n); apply(data); await loadWorkspaces(); return data },

    logout: async () => {
      // 服务端拉黑凭据并清 HttpOnly Cookie；后端不可达也必须清本地会话态
      try { await authApi.logout() } catch { /* 后端不可达也必须清本地会话态 */ }
      clearLocalSession()
    },
    backendDown,
  }}>{children}</AuthContext.Provider>
}
export function useAuth() { const value = useContext(AuthContext); if (!value) throw new Error('AuthProvider is required'); return value }
