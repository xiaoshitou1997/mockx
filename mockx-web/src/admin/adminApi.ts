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

// ── M2 平台治理面扩展：平台统计 / 平台审计 / 归属转移 / 公告 ──

/** 平台聚合统计（GET /admin-api/stats）：字段名宽松对齐，后端未落字段按空态渲染 */
export interface PlatformStats {
  totalUsers: number
  totalWorkspaces: number
  totalServers: number
  totalEndpoints: number
  todayRequests: number
  /** 后端 GetPlatformStatsResp 契约为平字段：状态计数 + 三项配额汇总 sum */
  runningServers?: number
  stoppedServers?: number
  quotaServerSum?: number
  quotaEndpointSum?: number
  quotaRpsSum?: number
  /** 宽松兼容位：后端未来若改聚合 map 载体则直接可用 */
  serverStatusDist?: Record<string, number>
  quotaSummary?: Record<string, number | null> | null
}
export async function getPlatformStats(): Promise<PlatformStats> {
  const r = await client.get('/stats')
  return r.data.data
}

/** 平台审计项：字段对齐用户面审计页（AuditLog 同源映射），ip/workspaceName 宽松可选——后端补齐则展示，缺失显示占位符 */
export type AdminAuditItem = {
  id: number
  workspaceId?: number
  workspaceName?: string
  actorId: number
  actorName: string
  action: string
  resourceType?: string
  resourceId?: number
  resourceName?: string
  createdAt: string
  ip?: string
}
export interface AuditLogsQuery {
  pageNumber: number
  pageSize: number
  actorUsername?: string
  workspaceId?: number
  action?: string
}
export async function auditLogsPage(query: AuditLogsQuery): Promise<Page<AdminAuditItem>> {
  const { pageNumber, pageSize, actorUsername, workspaceId, action } = query
  const r = await client.get('/audit-logs/page', {
    params: {
      pageNumber,
      pageSize,
      actorUsername: actorUsername || undefined,
      workspaceId: workspaceId === undefined ? undefined : workspaceId,
      // 后端契约参数名是 actionKeyword（模糊过滤）
      actionKeyword: action || undefined,
    },
  })
  return r.data.data
}

/** 归属转移：把工作区转给目标业务用户（契约 body {targetUserId}） */
export async function workspaceTransfer(id: number, targetUserId: number): Promise<void> {
  await client.put(`/workspaces/${id}/transfer`, { targetUserId })
}

/** 平台公告（管理台 CRUD）：GET/POST /admin-api/announcements、PUT/DELETE /admin-api/announcements/{id} */
export interface AdminAnnouncement {
  id: number
  title: string
  content: string
  enabled: boolean
  createdAt?: string
  updatedAt?: string
}
export async function announcementsList(): Promise<AdminAnnouncement[]> {
  const r = await client.get('/announcements')
  const data = r.data.data
  // 宽松对齐：后端可能回 Page 载体（items）或裸数组，前端单点归一
  return Array.isArray(data) ? data : ((data && Array.isArray(data.items)) ? data.items : [])
}
export async function announcementCreate(title: string, content: string, enabled: boolean): Promise<void> {
  await client.post('/announcements', { title, content, enabled })
}
export async function announcementUpdate(id: number, title: string, content: string, enabled: boolean): Promise<void> {
  await client.put(`/announcements/${id}`, { title, content, enabled })
}
export async function announcementDelete(id: number): Promise<void> {
  await client.delete(`/announcements/${id}`)
}
