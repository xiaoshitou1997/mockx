import axios from 'axios'
import type { NavigationEntry } from '../api'

// 管理端 API 客户端（/admin-api 治理面）：R1' 合表后与用户面同会话域（单登录单令牌），
// 凭据是 /api/auth/* 下发的 HttpOnly Cookie，浏览器对同源 /admin-api 自动携带。
const client = axios.create({ baseURL: '/admin-api' })

export interface AdminLoginResp { token: string; userId?: number; username: string; name?: string; role: string; navigation?: NavigationEntry[] }
export interface AdminMeResp { id: number; username: string; name?: string; role: string; status: string; createdAt?: string }
export interface Page<T> { pageNumber?: number; pageSize?: number; total: number; items: T[] }
export interface AdminUserItem { id: number; username: string; name: string; role: string; status: string; createdAt?: string }
export interface AdminWorkspaceItem { id: number; name: string; ownerUsername: string; ownerName: string; createdAt?: string }

export async function login(username: string, password: string): Promise<AdminLoginResp> {
  // R1'：唯一登录入口 /api/auth/login（/admin-api/auth/* 已删）；服务端同答下发会话 Cookie
  const r = await axios.post('/api/auth/login', { username, password })
  return r.data.data
}
export async function me(): Promise<AdminMeResp> {
  const r = await axios.get('/api/auth/me')
  return r.data.data
}
export async function logout(): Promise<void> {
  await axios.post('/api/auth/logout')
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
