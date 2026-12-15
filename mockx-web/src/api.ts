import axios from 'axios'
import { translate } from './i18n'

// 列表端点固定分页结构（与后端 io.mockx.common.web.Page 同源）：items/total
export interface Page<T> { pageNumber?: number; pageSize?: number; total: number; items: T[] }
// 非分页全量列表容器（与后端 List${Entity}Response 同源）：仅 items，不回显 total
export interface ListResponse<T> { items: T[] }
export enum UserRole { ADMIN = 'ADMIN', USER = 'USER' }
export enum WorkspaceMemberRole { EDITOR = 'EDITOR', VIEWER = 'VIEWER' }
export type WorkspaceAccessRole = 'OWNER' | WorkspaceMemberRole
export interface WorkspaceMember { userId: number; username: string; name?: string; role: string }
export type ConversationStatus = 'ACTIVE' | 'ARCHIVED'
export interface Conversation { id: number; serverId: number; endpointId?: number; title: string; status: ConversationStatus }
export interface UserConversation extends Conversation { serverName: string; endpointName?: string; createdAt?: string; updatedAt?: string }
export interface AgentRun { id: number; status: 'RUNNING' | 'COMPLETED' | 'CANCELLED' | 'FAILED'; mode: 'PLAN' | 'BUILD'; mockPlanId?: number; completedOperations: number; summary?: string; errorCode?: string; errorMessage?: string; createdAt?: string; updatedAt?: string; operations: Array<{ id: number; sequence: number; tool: string; toolCallId?: string; arguments: string; status: 'RUNNING' | 'COMPLETED' | 'FAILED' | 'BLOCKED'; result: string; startedAt?: string; completedAt?: string; errorCode?: string; errorMessage?: string }> }
export interface MockPlan { id: number; status: 'DRAFT' | 'BUILDING' | 'APPLIED' | 'FAILED' | 'CANCELLED'; plan: { summary?: string; endpoints: Array<{ name?: string; method?: string; path?: string; scenes: Array<{ name: string; purpose?: string; expectedStatus?: number }> }> }; validation?: { status: 'NOT_RUN' | 'PASSED' | 'FAILED'; scenes: Array<{ endpoint: string; scene: string; status: string; expectedStatus?: number; actualStatus?: number }> }; createdAt?: string; updatedAt?: string }
export interface Endpoint { id: number; serverId: number; name: string; route: Record<string, unknown>; responseMode: string }
export type ServerEnvironment = 'DEVELOPMENT' | 'TEST' | 'STAGING' | 'PRODUCTION'
export interface Server {
  id: number; name: string; description?: string; environment?: ServerEnvironment; tags: string[];
  protocol: string; host: string; port: number; tlsEnabled: boolean; certificateConfigured: boolean;
  status: string; restartRequired: boolean; userId: number; userName?: string; createdAt: string;
}
export interface ServerHealth {
  configuredStatus: string; runtimeStatus: 'RUNNING' | 'STOPPED'; consistent: boolean;
  endpointCount: number; sceneCount: number; restartRequired: boolean; limitations: string[];
  diagnostics: Array<{ code: string; severity: 'INFO' | 'WARNING' | 'ERROR'; action: string }>;
}
/** 后端 ConnectionInfo（dto/server/ConnectionInfo.java）契约 */
export interface ConnectionInfo {
  protocol: string; host: string; port: number; tlsEnabled: boolean; example: string;
}
export interface AuditLog {
  id: number; workspaceId: number; actorId: number; actorName: string;
  action: 'CREATE' | 'UPDATE' | 'START' | 'STOP' | 'RESTART' | 'DELETE';
  resourceType: 'SERVER' | 'ENDPOINT' | 'SCENE'; resourceId: number; resourceName: string; createdAt: string;
}
/** 请求录制为 Mock 的落地产物（拦截器已解包 data，直接读字段） */
export interface RecordedStub { endpointId: number }
export type RequestLogStatus = 'MATCHED' | 'ENDPOINT_MISS' | 'SCENE_MISS' | 'ERROR'
// 请求/响应负载是按协议变化的自由 JSON 结构，统一按动态对象读取（对照后端 SceneRow/RequestLogRow）
export interface Scene { id: number; endpointId: number; name: string; priority?: number; condition?: Record<string, unknown>; responsePayload?: Record<string, unknown> }
export interface UserRow { id: number; username: string; name?: string; role: string; status: string; createdAt?: string }
export interface MessageAttachment { id: number; name: string; contentType?: string; sizeBytes?: number }
export interface MessageRow { id: number; role: 'user' | 'assistant'; content: string; attachments?: MessageAttachment[]; createdAt?: string }
export interface RequestLog {
  id: number; traceId: string; workspaceId?: number; serverId: number; serverName?: string;
  endpointId?: number; endpointName?: string; sceneId?: number; sceneName?: string; serverAvailable: boolean;
  protocol: string; status: RequestLogStatus; requestPayload?: Record<string, unknown>; responsePayload?: Record<string, unknown>;
  errorMessage?: string; durationMs: number; createdAt: string;
}
export interface DashboardResponse {
  users: number; servers: number; runningServers: number; endpoints: number; scenes: number;
  requests: number; matchedRequests: number; failedRequests: number; lastRequestAt?: string;
  rangeHours: number;
  requestTrend: Array<{ bucketStart: string; requests: number; matched: number; failed: number }>;
  statusBreakdown: Array<{ status: RequestLogStatus; count: number }>;
  protocolBreakdown: Array<{ protocol: string; count: number }>;
  problemServers: Array<{ serverId: number; serverName?: string; failedRequests: number; requests: number }>;
  recentRequests: Array<{ id: number; serverId: number; serverName?: string; protocol: string; status: RequestLogStatus; durationMs: number; createdAt: string }>;
  /** 环比对比（仅趋势视图返回）：changeRate 为环比变化率（%），前一窗口无请求等无基准场景为 null（前端回退说明行） */
  trendComparison?: {
    requests: number; requestsPrev: number; requestsChangeRate: number | null;
    matchedRequests: number; matchedRequestsPrev: number;
    failedRequests: number; failedRequestsPrev: number; failedChangeRate: number | null;
    hitRateChangeRate: number | null;
  } | null;
}

const http = axios.create({ baseURL: '/api', timeout: 15000 })
// 会话凭据走 HttpOnly Cookie（浏览器自动携带）；此处不再读取/存储 token 本体
http.interceptors.request.use((config) => {
  const workspaceId = localStorage.getItem('mockx_workspace_id')
  if (workspaceId) config.headers['X-Workspace-Id'] = workspaceId
  const savedLocale = localStorage.getItem('mockx_locale')
  // BCP47 规范 tag（en-US/zh-CN）：后端 AcceptHeaderLocaleResolver 按 supported locales 精确匹配
  config.headers['Accept-Language'] = savedLocale === 'zh-CN'
    ? 'zh-CN'
    : savedLocale === 'en'
      ? 'en-US'
      : (navigator.language.toLowerCase().startsWith('zh') ? 'zh-CN' : 'en-US')
  return config
})
// 后端错误码契约（六位数字：高三位业务域、低三位域内序号，与 -common ErrorCode 契约同源）；
// 仅收录需前端特殊处理的码，系统生成文案由后端按 Accept-Language 渲染后原样展示
export const ErrorCode = { LLM_API_KEY_MISSING: 112001 } as const
/** 统一包络成功码（CommonErrorCodeEnum.COMMON_SUCCESS，域 100 序号 000） */
const SUCCESS_CODE = 100000
/** 拦截器统一包装的错误：networkError 标记网络层故障（上层据此保留会话），status 为 HTTP 状态码 */
export interface WrappedError extends Error { networkError?: boolean; status?: number }
http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === SUCCESS_CODE) return body.data
      // 业务失败：系统生成文案由后端按 Accept-Language 渲染，原样展示；
      // 仅 LLM API key 未配置追加前端生成的配置指引
      const base = body.message || translate('Request failed')
      const message = body.code === ErrorCode.LLM_API_KEY_MISSING
        ? `${base} · ${translate('LLM is not configured: set SPRING_AI_OPENAI_API_KEY (or a local LiteLLM gateway) on the server, then retry.')}`
        : base
      return Promise.reject(new Error(message))
    }
    return body
  },
  (error) => {
    if (error.response?.status === 401) {
      localStorage.removeItem('mockx_user')
      if (location.pathname !== '/login') location.assign('/login')
    }
    // 网络错误（无响应）≠ 未登录：打标供上层保留会话，并给出明确的"服务不可用"提示
    const networkError = !error.response
    const message = error.response?.data?.message
      || (error.code === 'ECONNABORTED'
        ? translate('Request timed out. The operation may still be processing — confirm the result later.')
        : networkError
          ? translate('Cannot reach the server. It may be temporarily unavailable — please retry.')
          : error.message)
      || translate('Request failed')
    const wrapped = new Error(message) as WrappedError
    wrapped.networkError = networkError
    wrapped.status = error.response?.status
    return Promise.reject(wrapped)
  }
)

/** 枚举字典项：value 为契约标识（枚举常量名），label 为后端按请求 locale 渲染的展示名 */
export interface DictOption { value: string; label: string }
/**
 * 枚举字典端点（GET /api/dicts/{enumName}）：筛选下拉的取值全集以此为唯一来源，
 * 前端不再维护枚举取值副本。
 */
export const dictApi = {
  get: (domain: string) => http.get(`/dicts/${domain}`) as Promise<{ options: DictOption[] }>,
}
// 单对象响应按规范平铺业务字段（data 即实体视图，无需二次解包）；
// 具名字段容器（languages/definitions/permissions/template 等，载体以业务语义命名字段）仍按字段解包
const pick = <T>(field: string) => (data: unknown) => ((data as Record<string, T> | null)?.[field] ?? null) as T
export const serverApi = {
  page: <T extends { page: number; size: number }>(params: T) => http.get('/servers', { params: { pageNumber: params.page, pageSize: params.size, ...params } }) as Promise<Page<Server>>,
  get: (id: number) => http.get(`/servers/${id}`) as Promise<Server>,
  create: (body: unknown) => http.post('/servers', body) as Promise<{ id: number }>,
  update: (id: number, body: unknown) => http.put(`/servers/${id}`, body) as Promise<void>,
  start: (id: number) => http.post(`/servers/${id}/start`),
  stop: (id: number) => http.post(`/servers/${id}/stop`), remove: (id: number) => http.delete(`/servers/${id}`),
  restart: (id: number) => http.post(`/servers/${id}/restart`),
  dashboard: (id: number) => http.get(`/servers/${id}/dashboard`) as Promise<DashboardResponse>,
  connection: (id: number) => http.get(`/servers/${id}/connection`) as Promise<ConnectionInfo>,
  health: (id: number) => http.get(`/servers/${id}/health`) as Promise<ServerHealth>,
  clone: (id: number, name?: string) => http.post(`/servers/${id}/clone`, undefined, { params: { name } }) as Promise<{ id: number }>,
  export: (id: number) => http.get(`/servers/${id}/export`) as Promise<Record<string, unknown>>,
  import: (body: unknown) => http.post('/servers/import', body) as Promise<{ id: number }>,
  verify: (id: number, body: unknown) => http.post(`/servers/${id}/requests/verify`, body) as Promise<{ matches: boolean }>,
  recordAll: (id: number, maxScenes = 50) => http.post(`/servers/${id}/requests/record-all`, undefined, { params: { maxScenes } }) as Promise<{ created: number }>,
  // 状态分组计数（筛选 Tabs 徽标）：与 page 同筛选条件去掉状态维度
  stats: (params: Record<string, unknown>) => http.get('/servers/stats', { params }) as Promise<Record<string, number>>,
}
export const auditApi = {
  page: ({ page, size, ...rest }: { page: number; size: number } & Record<string, unknown>) => http.get('/audit-logs', { params: { pageNumber: page, pageSize: size, ...rest } }) as Promise<Page<AuditLog>>,
}
export const requestLogApi = {
  page: ({ page, size, ...rest }: { page: number; size: number } & Record<string, unknown>) => http.get('/request-logs', { params: { pageNumber: page, pageSize: size, ...rest } }) as Promise<Page<RequestLog>>,
  get: (id: number) => http.get(`/request-logs/${id}`) as Promise<RequestLog>,
  settings: () => http.get('/request-logs/settings') as Promise<{ retentionHours: number; maximumPageSize: number }>,
  // 状态分组计数（筛选 Tabs 徽标）：与 page 同筛选条件去掉状态维度
  stats: (params: Record<string, unknown>) => http.get('/request-logs/stats', { params }) as Promise<Record<string, number>>,
  record: (serverId: number, logId: number) => http.post(`/servers/${serverId}/requests/${logId}/record`) as Promise<RecordedStub>,
}
export const dashboardApi = {
  admin: (rangeHours: number) => http.get('/dashboard/admin', { params: { rangeHours } }) as Promise<DashboardResponse>,
  mine: (rangeHours: number) => http.get('/dashboard/me', { params: { rangeHours } }) as Promise<DashboardResponse>,
}
export const endpointApi = { get: (id: number) => http.get(`/endpoints/${id}`) as Promise<Endpoint>, page: (serverId: number, { page, size, ...rest }: { page: number; size: number } & Record<string, unknown>) => http.get(`/servers/${serverId}/endpoints/page`, { params: { pageNumber: page, pageSize: size, ...rest } }) as Promise<Page<Endpoint>>, dashboard: (id: number) => http.get(`/endpoints/${id}/dashboard`) as Promise<DashboardResponse>, create: (serverId: number, body: unknown) => http.post(`/servers/${serverId}/endpoints`, body) as Promise<{ id: number }>, update: (id: number, body: unknown) => http.put(`/endpoints/${id}`, body) as Promise<void>, remove: (id: number) => http.delete(`/endpoints/${id}`) }
export const sceneApi = { page: (endpointId: number, { page, size, ...rest }: { page: number; size: number } & Record<string, unknown>) => http.get(`/endpoints/${endpointId}/scenes/page`, { params: { pageNumber: page, pageSize: size, ...rest } }) as Promise<Page<Scene>>, get: (id: number) => http.get(`/scenes/${id}`) as Promise<Scene>, create: (endpointId: number, body: unknown) => http.post(`/endpoints/${endpointId}/scenes`, body) as Promise<{ id: number }>, update: (id: number, body: unknown) => http.put(`/scenes/${id}`, body) as Promise<void>, remove: (id: number) => http.delete(`/scenes/${id}`), dryRun: (endpointId: number, payload: unknown) => http.post(`/endpoints/${endpointId}/scenes/dry-run`, { payload }) as Promise<{ matched: boolean; sceneId?: number; sceneName?: string }> }
export const userApi = { page: ({ page, size, ...rest }: { page: number; size: number } & Record<string, unknown>) => http.get('/users', { params: { pageNumber: page, pageSize: size, ...rest } }) as Promise<Page<UserRow>>, create: (body: unknown) => http.post('/users', body) as Promise<{ id: number }>, update: (id: number, body: unknown) => http.put(`/users/${id}`, body) as Promise<void>, resetPassword: (id: number, newPassword: string) => http.post(`/users/${id}/reset-password`, { newPassword }), enable: (id: number) => http.post(`/users/${id}/enable`) as Promise<void>, disable: (id: number) => http.post(`/users/${id}/disable`) as Promise<void>, stats: (keyword?: string) => http.get('/users/stats', { params: { keyword: keyword || undefined } }) as Promise<Record<string, number>> }
export const apiKeyApi = {
  page: ({ page, size, ...rest }: { page: number; size: number } & Record<string, unknown>) => http.get('/api-keys/page', { params: { pageNumber: page, pageSize: size, ...rest } }) as Promise<Page<{ id: number; name: string; keyPrefix: string; active: boolean; createdAt: string }>>,
  create: (name: string) => http.post('/api-keys', { name }) as Promise<{ id: number; name: string; key: string; message: string }>,
  revoke: (id: number) => http.delete(`/api-keys/${id}`) as Promise<void>,
}
export interface LogoutResult { oidcEndSessionUrl?: string }
/** 会话用户资料：登录响应与 /auth/me 共用（与后端 LoginResponse 契约字段一一对应） */
export interface SessionProfile { userId: number; id?: number; username: string; name?: string; role: string; permissionCodes?: string[]; navigation?: NavigationEntry[] }
/** 菜单条目 = 权限树的页面节点（后端下发，前端不再另立菜单树） */
export interface NavigationEntry { code: string; route: string; labelKey: string; iconKey: string }

export const authApi = {
  login: (username: string, password: string) => http.post('/auth/login', { username, password }) as Promise<SessionProfile>,
  exchangeOidc: (code: string) => http.post('/auth/oidc/exchange', { code }) as Promise<SessionProfile>,
  logout: () => http.post('/auth/logout') as Promise<LogoutResult>,
  me: () => http.get('/auth/me') as Promise<SessionProfile>,
  updateProfile: (data: { name: string }) => http.put('/auth/profile', data) as Promise<void>,
  changePassword: (data: { oldPassword: string; newPassword: string }) => http.post('/auth/password', data) as Promise<void>,
}
export const workspaceApi = {
  list: () => http.get('/workspaces') as Promise<ListResponse<{ id: number; name: string; role: WorkspaceAccessRole }>>,
  create: (name: string) => http.post('/workspaces', { name }) as Promise<{ id: number }>,
  rename: (id: number, name: string) => http.put(`/workspaces/${id}`, { name }) as Promise<void>,
  remove: (id: number) => http.delete(`/workspaces/${id}`),
  members: (id: number) => http.get(`/workspaces/${id}/members`) as Promise<ListResponse<WorkspaceMember>>,
  addMember: (id: number, username: string, role: WorkspaceMemberRole) => http.post(`/workspaces/${id}/members`, { username, role }),
  updateMemberRole: (id: number, userId: number, role: WorkspaceMemberRole) => http.put(`/workspaces/${id}/members/${userId}`, { role }),
  removeMember: (id: number, userId: number) => http.delete(`/workspaces/${id}/members/${userId}`),
  transfer: (id: number, username: string) => http.post(`/workspaces/${id}/transfer`, { username }),
}
export const scriptApi = { languages: () => http.get('/scripts/languages').then(pick<string[]>('languages')) as Promise<string[]> }
export const diameterApi = {
  dictionary: () => http.get('/diameter/dictionary').then(pick<Array<Record<string, unknown>>>('definitions')) as Promise<Array<Record<string, unknown>>>,
}
export const conversationApi = {
  page: ({ page, size, ...rest }: { page: number; size: number } & Record<string, unknown>) => http.get('/conversations/page', { params: { pageNumber: page, pageSize: size, ...rest } }) as Promise<Page<UserConversation>>,
  get: (id: number) => http.get(`/conversations/${id}`) as Promise<UserConversation>,
  rename: (id: number, title: string) => http.put(`/conversations/${id}`, { title }) as Promise<void>,
  archive: (id: number) => http.post(`/conversations/${id}/archive`) as Promise<void>,
  restore: (id: number) => http.post(`/conversations/${id}/restore`) as Promise<void>,
  remove: (id: number) => http.delete(`/conversations/${id}`),
  createServerConversation: (serverId: number, body: unknown) => http.post(`/servers/${serverId}/conversations`, body) as Promise<{ id: number }>,
  createEndpointConversation: (endpointId: number, body: unknown) => http.post(`/endpoints/${endpointId}/conversations`, body) as Promise<{ id: number }>,
  messages: (id: number, page: number, size: number) => http.get(`/conversations/${id}/messages/page`, { params: { pageNumber: page, pageSize: size } }) as Promise<Page<MessageRow>>,
  latestAgentRun: (id: number) => http.get(`/conversations/${id}/agent-runs/latest`) as Promise<AgentRun | null>,
  latestMockPlan: (id: number) => http.get(`/conversations/${id}/mock-plans/latest`) as Promise<MockPlan | null>,
  // 执行会同步启动 BUILD agent（多轮 LLM 工具循环，1-3 分钟），必须放宽 15s 全局超时
  executeMockPlan: (conversationId: number, planId: number) => http.post(`/conversations/${conversationId}/mock-plans/${planId}/execute`, undefined, { timeout: 300000 }) as Promise<MessageRow>,
  // 校验会对每个场景发真实探测请求，场景多时超出台账 15s
  validateMockPlan: (conversationId: number, planId: number) => http.post(`/conversations/${conversationId}/mock-plans/${planId}/validate`, undefined, { timeout: 120000 }) as Promise<MockPlan>,
  cancelAgentRun: (conversationId: number, runId: number) => http.post(`/conversations/${conversationId}/agent-runs/${runId}/cancel`),
  chat: (id: number, content: string, files: File[], mode: 'PLAN' | 'BUILD') => {
    const body = new FormData();
    body.append('content', content);
    body.append('mode', mode);
    files.forEach((file) => body.append('files', file));
    return http.post(`/conversations/${id}/messages`, body, { timeout: 300000 }) as Promise<MessageRow>;
  },
  continue: (id: number) => http.post(`/conversations/${id}/continue`, undefined, { timeout: 300000 }) as Promise<MessageRow>,
}
export interface ManagementOverview {
  server: { id: number; name: string; protocol: string; host: string; port: number; status: string; sourceTemplateId?: number };
  cache: Array<{ key: string; value: unknown; ttlSeconds: number }>;
  store: Record<string, unknown[]>;
  panels: Array<{
    title: string; type: 'table' | 'stat' | 'list';
    cachePrefix?: string;
    source?: { type: 'cache' | 'store' | 'sessions'; collection?: string; prefix?: string; limit?: number };
    metric?: string; unit?: string;
    columns?: Array<{ label: string; from: string; type?: string }>;
  }>;
  sessions: Array<Record<string, unknown>>;
}
export const managementApi = {
  overview: (serverId: number, logLimit = 0) => http.get(`/servers/${serverId}/management`, { params: { logLimit } }) as Promise<ManagementOverview>,
}
export const attachmentApi = {
  content: (id: number) => http.get(`/attachments/${id}/content`, { responseType: 'blob' }) as Promise<Blob>,
}

export interface TemplateSummary {
  id: number; name: string; description?: string; protocol: string;
  category?: string; version?: string; host?: string; port?: number;
  scope: 'SYSTEM' | 'WORKSPACE' | 'USER'; source: string;
}
export interface TemplateDetail extends TemplateSummary {
  endpoints: Array<{
    id: number; name: string; sortOrder?: number; route?: Record<string, unknown>;
    requestSchema?: Record<string, unknown>; responseSchema?: Record<string, unknown>; responseMode: string;
    scriptLanguage?: string; scriptContent?: string;
    scenes: Array<{ id: number; name: string; sortOrder?: number; priority?: number; condition?: Record<string, unknown>; responsePayload?: Record<string, unknown> }>;
  }>;
}
export interface Role { id: number; name: string; description?: string; system: boolean; permissionCodes: string[] }
/** 权限树节点：后端 permissions 表是唯一事实源；labelKey 经前端 i18n 渲染，与导航同一契约 */
export interface PermissionNode { code: string; parentCode?: string; nodeType: string; sortOrder: number; routePath?: string; labelKey?: string; iconKey?: string; children: PermissionNode[] }
export const roleApi = {
  list: () => http.get('/roles') as Promise<ListResponse<Role>>,
  tree: () => http.get('/permissions/tree').then(pick<PermissionNode[]>('roots')) as Promise<PermissionNode[]>,
  updatePermissions: (id: number, permissionCodes: string[]) => http.put(`/roles/${id}/permissions`, { permissionCodes }) as Promise<void>,
  create: (body: { name: string; description?: string; permissionCodes: string[] }) => http.post('/roles', body) as Promise<{ id: number }>,
  rename: (id: number, body: { name?: string; description?: string }) => http.put(`/roles/${id}`, body) as Promise<void>,
  remove: (id: number) => http.delete(`/roles/${id}`) as Promise<void>,
}
export const templateApi = {
  page: ({ page, size, ...rest }: { page: number; size: number } & Record<string, unknown>) => http.get('/templates', { params: { pageNumber: page, pageSize: size, ...rest } }) as Promise<Page<TemplateSummary>>,
  detail: (id: number) => http.get(`/templates/${id}`) as Promise<TemplateDetail>,
  export: (id: number) => http.get(`/templates/${id}/export`).then(pick<Record<string, unknown>>('template')) as Promise<Record<string, unknown>>,
  instantiate: (id: number, body: { workspaceId: number; serverName?: string; port?: number }) =>
    http.post(`/templates/${id}/instantiate`, body) as Promise<{ serverId: number }>,
  import: (body: unknown) => http.post('/templates/import', { template: body }) as Promise<{ templateId: number }>,
  fromServer: (serverId: number, body: { name: string; description?: string; category?: string; version?: string }) =>
    http.post(`/templates/from-server/${serverId}`, body) as Promise<{ templateId: number }>,
  remove: (id: number) => http.delete(`/templates/${id}`),
}
