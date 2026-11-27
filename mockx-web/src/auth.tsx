import { createContext, ReactNode, useContext, useEffect, useState } from 'react'
import { authApi, LogoutResult, UserRole, WorkspaceAccessRole, WorkspaceMemberRole, workspaceApi } from './api'

export type Permission = string
export interface AuthUser { userId: number; username: string; name?: string; role: UserRole; permissions: Permission[] }
export interface Workspace { id: number; name: string; role: WorkspaceAccessRole }
// 会话凭据是 HttpOnly Cookie（浏览器自动携带、JS 不可读），本地只缓存非敏感的用户资料用于首屏渲染
interface AuthState {
  user: AuthUser | null; isAdmin: boolean; can: (permission: Permission) => boolean; canWrite: boolean;
  workspaces: Workspace[]; workspace: Workspace | null; setWorkspace: (workspace: Workspace) => void;
  login: (username: string, password: string) => Promise<any>;
  completeOidcLogin: (data: any) => Promise<void>;
  logout: () => Promise<string | undefined>;
  backendDown: boolean
}
const AuthContext = createContext<AuthState | null>(null)
function storedUser(): AuthUser | null { try { return JSON.parse(localStorage.getItem('mockx_user') || 'null') } catch { return null } }
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(storedUser)
  const [workspaces, setWorkspaces] = useState<Workspace[]>([])
  const [workspace, setWorkspaceState] = useState<Workspace | null>(null)
  const [backendDown, setBackendDown] = useState(false)
  const setWorkspace = (next: Workspace) => { localStorage.setItem('mockx_workspace_id', String(next.id)); setWorkspaceState(next) }
  const loadWorkspaces = async () => { const items = (await workspaceApi.list()).rows; setWorkspaces(items); const saved = Number(localStorage.getItem('mockx_workspace_id')); setWorkspaceState(items.find((item) => item.id === saved) || items[0] || null); if (items.length && !items.some((item) => item.id === saved)) localStorage.setItem('mockx_workspace_id', String(items[0].id)); }
  const apply = (data: any) => { const next = { userId: data.userId, username: data.username, name: data.name, role: data.role, permissions: data.permissions || [] }; localStorage.setItem('mockx_user', JSON.stringify(next)); setUser(next) }
  const can = (permission: Permission) => Boolean(user?.permissions.includes(permission))
  // Cookie 会话无法在客户端探测：挂载即向 /auth/me 探测，由 401 判定未登录
  useEffect(() => { authApi.me().then((data: any) => { const next = { userId: data.id, username: data.username, name: data.name, role: data.role, permissions: data.permissions || [] }; localStorage.setItem('mockx_user', JSON.stringify(next)); setUser(next); setBackendDown(false); return loadWorkspaces() }).catch((error: any) => {
    // 网络错误/服务端异常 ≠ 未登录：保留会话并标记后端不可用；仅 401/403 才清除会话
    if (error?.status === 401 || error?.status === 403) {
      localStorage.removeItem('mockx_user'); setUser(null)
      return
    }
    setBackendDown(true)
  }) }, [])
  // 后端不可用期间每 8s 轮询恢复：连通后刷新用户/权限/工作区并自动撤掉提示条（2026-09-17 裁决）
  useEffect(() => {
    if (!backendDown) return
    const timer = setInterval(() => {
      authApi.me().then((data: any) => {
        const next = { userId: data.id, username: data.username, name: data.name, role: data.role, permissions: data.permissions || [] }
        localStorage.setItem('mockx_user', JSON.stringify(next)); setUser(next); setBackendDown(false)
        return loadWorkspaces()
      }).catch(() => {})
    }, 8000)
    return () => clearInterval(timer)
  }, [backendDown])
  const clearLocalSession = () => { localStorage.removeItem('mockx_user'); localStorage.removeItem('mockx_workspace_id'); setUser(null); setWorkspaceState(null); setWorkspaces([]) }
  return <AuthContext.Provider value={{
    user, isAdmin: user?.role === UserRole.ADMIN, can, canWrite: Boolean(workspace && (workspace.role === 'OWNER' || workspace.role === WorkspaceMemberRole.EDITOR)),
    workspaces, workspace, setWorkspace,
    login: async (u, p) => { const data = await authApi.login(u, p); apply(data); await loadWorkspaces(); return data },
    completeOidcLogin: async (data) => { apply(data); await loadWorkspaces() },
    logout: async () => {
      // 服务端拉黑凭据并清 HttpOnly Cookie；OIDC 用户返回 IdP 联邦登出地址，由调用方跳转
      let result: LogoutResult | undefined
      try { result = await authApi.logout() } catch { /* 后端不可达也必须清本地会话态 */ }
      clearLocalSession()
      return result?.oidcEndSessionUrl
    },
    backendDown,
  }}>{children}</AuthContext.Provider>
}
export function useAuth() { const value = useContext(AuthContext); if (!value) throw new Error('AuthProvider is required'); return value }
export function usePermission(permission: Permission) { return useAuth().can(permission) }
