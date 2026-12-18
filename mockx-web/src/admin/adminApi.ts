import axios from 'axios'

// 管理端 API 客户端：独立凭据域（/admin-api + mockx_admin_session），与用户端 /api 互不互通。
const client = axios.create({ baseURL: '/admin-api' })

export interface AdminLoginResp { token: string; adminId: number; username: string; name: string; role: string; status: string }
export interface AdminMeResp { adminId: number; username: string; name: string; role: string; status: string }
export interface Page<T> { pageNumber?: number; pageSize?: number; total: number; items: T[] }
export interface AdminUserItem { id: number; username: string; name: string; role: string; status: string; createdAt?: string }
export interface AdminWorkspaceItem { id: number; name: string; ownerUsername: string; ownerName: string; createdAt?: string }

export async function login(username: string, password: string): Promise<AdminLoginResp> {
  const r = await client.post('/auth/login', { username, password })
  return r.data.data
}
export async function me(): Promise<AdminMeResp> {
  const r = await client.get('/auth/me')
  return r.data.data
}
export async function logout(): Promise<void> {
  await client.post('/auth/logout')
}
export async function usersPage(pageNumber: number, keyword: string): Promise<Page<AdminUserItem>> {
  const r = await client.get('/users/page', { params: { pageNumber, pageSize: 20, keyword: keyword || undefined } })
  return r.data.data
}
export async function userCreate(username: string, password: string, name: string): Promise<void> {
  await client.post('/users', { username, password, name, role: 'USER' })
}
export async function userDisable(id: number): Promise<void> { await client.put(`/users/${id}/disable`) }
export async function userEnable(id: number): Promise<void> { await client.put(`/users/${id}/enable`) }
export async function userResetPassword(id: number, newPassword: string): Promise<void> {
  await client.put(`/users/${id}/reset-password`, { newPassword })
}
export async function userSetQuota(id: number, quotaServer: number | null, quotaEndpoint: number | null, quotaRps: number | null): Promise<void> {
  await client.put(`/users/${id}/quota`, { quotaServer, quotaEndpoint, quotaRps })
}
export async function workspacesPage(pageNumber: number, keyword: string): Promise<Page<AdminWorkspaceItem>> {
  const r = await client.get('/workspaces/page', { params: { pageNumber, pageSize: 20, keyword: keyword || undefined } })
  return r.data.data
}
