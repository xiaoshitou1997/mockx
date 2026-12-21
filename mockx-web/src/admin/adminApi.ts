import axios from 'axios'
import type { NavigationEntry } from '../api'

// 管理端 API 客户端（/admin-api 治理面）：R1' 合表后与用户面同会话域（单登录单令牌），
// 凭据是 /api/auth/* 下发的 HttpOnly Cookie，浏览器对同源 /admin-api 自动携带。
const client = axios.create({ baseURL: '/admin-api' })

export interface AdminLoginResp { token: string; userId?: number; username: string; name?: string; role: string; navigation?: NavigationEntry[] }
export interface AdminMeResp { id: number; username: string; name?: string; role: string; status: string; createdAt?: string }
export interface Page<T> { pageNumber?: number; pageSize?: number; total: number; items: T[] }
export interface AdminUserItem { id: number; username: string; name: string; role: string; status: string; createdAt?: string }
export interface AdminWorkspaceItem { id: number; name: string; ownerUsername: string; ownerName: string; createdAt?: string; memberCount: number; serverCount: number }
/** 工作区成员条目（监管只读，含 OWNER 行）：PageWorkspaceMemberItem 同形 */
export interface AdminWorkspaceMemberItem { id: number; username: string; name: string; role: string }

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
export async function usersPage(pageNumber: number, keyword: string, pageSize = 20): Promise<Page<AdminUserItem>> {
  const r = await client.get('/users/page', { params: { pageNumber, pageSize, keyword: keyword || undefined } })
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
/** 角色变更（2026-12-19 深度缺口批）：name+role 四值；守卫在后端（禁自改/护最后一个启用 SUPER）。 */
export async function userUpdate(id: number, name: string, role: string): Promise<void> {
  await client.put(`/users/${id}`, { name, role })
}
export async function workspacesPage(pageNumber: number, keyword: string, pageSize = 20): Promise<Page<AdminWorkspaceItem>> {
  const r = await client.get('/workspaces/page', { params: { pageNumber, pageSize, keyword: keyword || undefined } })
  return r.data.data
}

// ── M2 平台治理面扩展：平台统计 / 平台审计 / 归属转移 / 公告 ──

/** 平台聚合统计（GET /admin-api/stats）：契约已固化（2026-12-19 深度缺口批），
 * 字段=GetPlatformStatsResp 平字段七项；配额相关字段随配额退役删除。 */
export interface PlatformStats {
  totalUsers: number
  totalWorkspaces: number
  totalServers: number
  totalEndpoints: number
  todayRequests: number
  runningServers: number
  stoppedServers: number
  todayHits: number
  todayMissesAndErrors: number
}
export async function getPlatformStats(): Promise<PlatformStats> {
  const r = await client.get('/stats')
  return r.data.data
}

/** 平台趋势点（M3 仪表盘丰富化 2026-12-21）：与后端 PlatformTrendPoint 平字段对齐。 */
export interface PlatformTrendPoint { date: string; registrations: number; requests: number; hits: number; missesAndErrors: number }
export async function getPlatformTrend(days = 30): Promise<PlatformTrendPoint[]> {
  const r = await client.get('/stats/trend', { params: { days } })
  return r.data.data.points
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

/** 工作区成员列表（监管只读，含 OWNER）：GET /admin-api/workspaces/{id}/members */
export async function workspaceMembers(id: number): Promise<AdminWorkspaceMemberItem[]> {
  const r = await client.get(`/workspaces/${id}/members`)
  return r.data.data?.items ?? []
}
/** 删除工作区（级联 servers→members→workspace；仅 SUPER/OPS） */
export async function workspaceDelete(id: number): Promise<void> {
  await client.delete(`/workspaces/${id}`)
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

export interface AdminSettingsResp { registrationEnabled: boolean; mcpToolSurface: string }

export async function settingsGet(): Promise<AdminSettingsResp> {
  const r = await client.get('/settings')
  return r.data.data
}
export async function settingsUpdate(body: { registrationEnabled: boolean; mcpToolSurface?: string | null }): Promise<void> {
  await client.put('/settings', body)
}
