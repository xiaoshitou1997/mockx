import axios from 'axios'

export interface Page<T> { total: number; page: number; size: number; records: T[] }
export enum UserRole { ADMIN = 'ADMIN', USER = 'USER' }
export enum WorkspaceMemberRole { EDITOR = 'EDITOR', VIEWER = 'VIEWER' }
export type WorkspaceAccessRole = 'OWNER' | WorkspaceMemberRole
export interface WorkspaceMember { userId: number; username: string; name?: string; role: string }
export type ConversationStatus = 'ACTIVE' | 'ARCHIVED'
export interface Conversation { id: number; serverId: number; endpointId?: number; title: string; status: ConversationStatus }
export interface UserConversation extends Conversation { serverName: string; endpointName?: string; createdAt?: string; updatedAt?: string }
export interface AgentRun { id: number; status: 'RUNNING' | 'COMPLETED' | 'CANCELLED' | 'FAILED'; mode: 'PLAN' | 'BUILD'; mockPlanId?: number; completedOperations: number; summary?: string; errorCode?: string; errorMessage?: string; createdAt?: string; updatedAt?: string; operations: Array<{ id: number; sequence: number; tool: string; toolCallId?: string; arguments: string; status: 'RUNNING' | 'COMPLETED' | 'FAILED' | 'BLOCKED'; result: string; startedAt?: string; completedAt?: string; errorCode?: string; errorMessage?: string }> }
export interface MockPlan { id: number; status: 'DRAFT' | 'BUILDING' | 'APPLIED' | 'FAILED' | 'CANCELLED'; plan: { summary?: string; endpoints: Array<{ name?: string; method?: string; path?: string; scenes: Array<{ name: string; purpose?: string; expectedStatus?: number }> }> }; validation?: { status: 'NOT_RUN' | 'PASSED' | 'FAILED'; scenes: Array<{ endpoint: string; scene: string; status: string; expectedStatus?: number; actualStatus?: number }> }; createdAt?: string; updatedAt?: string }
export interface Endpoint { id: number; serverId: number; name: string; route: any; responseMode: string }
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
export interface AuditLog {
  id: number; workspaceId: number; actorId: number; actorName: string;
  action: 'CREATE' | 'UPDATE' | 'START' | 'STOP' | 'RESTART' | 'DELETE';
  resourceType: 'SERVER' | 'ENDPOINT' | 'SCENE'; resourceId: number; resourceName: string; createdAt: string;
}
export type RequestLogStatus = 'MATCHED' | 'ENDPOINT_MISS' | 'SCENE_MISS' | 'ERROR'
export interface RequestLog {
  id: number; traceId: string; workspaceId?: number; serverId: number; serverName?: string;
  endpointId?: number; endpointName?: string; sceneId?: number; sceneName?: string; serverAvailable: boolean;
  protocol: string; status: RequestLogStatus; requestPayload: any; responsePayload?: any;
  errorMessage?: string; durationMs: number; createdAt: string;
}
export interface DashboardView {
  users: number; servers: number; runningServers: number; endpoints: number; scenes: number;
  requests: number; matchedRequests: number; failedRequests: number; lastRequestAt?: string;
  rangeHours: number;
  requestTrend: Array<{ bucketStart: string; requests: number; matched: number; failed: number }>;
  statusBreakdown: Array<{ status: RequestLogStatus; count: number }>;
  protocolBreakdown: Array<{ protocol: string; count: number }>;
  problemServers: Array<{ serverId: number; serverName?: string; failedRequests: number; requests: number }>;
  recentRequests: Array<{ id: number; serverId: number; serverName?: string; protocol: string; status: RequestLogStatus; durationMs: number; createdAt: string }>;
}

const http = axios.create({ baseURL: '/api', timeout: 15000 })
http.interceptors.request.use((config) => {
  const token = localStorage.getItem('mockx_token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  const workspaceId = localStorage.getItem('mockx_workspace_id')
  if (workspaceId) config.headers['X-Workspace-Id'] = workspaceId
  const savedLocale = localStorage.getItem('mockx_locale')
  config.headers['Accept-Language'] = savedLocale === 'zh-CN' || savedLocale === 'en'
    ? savedLocale
    : (navigator.language.toLowerCase().startsWith('zh') ? 'zh-CN' : 'en')
  return config
})
http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 0) return body.data
      // LLM 未配置是服务端环境问题：附上配置指引，用户才知道去哪修（错误码见后端 ErrorCode）
      const message = body.code === 40005
        ? `${body.message || 'LLM API key 未配置'}：请在服务端配置 MOCKX_LLM_API_KEY 环境变量（或接入本地 LiteLLM 网关）后重试`
        : (body.message || '请求失败')
      return Promise.reject(new Error(message))
    }
    return body
  },
  (error) => {
    if (error.response?.status === 401) {
      localStorage.removeItem('mockx_token')
      localStorage.removeItem('mockx_user')
      if (location.pathname !== '/login') location.assign('/login')
    }
    // 网络错误（无响应）≠ 未登录：打标供上层保留会话，并给出明确的"服务不可用"提示
    const networkError = !error.response
    const message = error.response?.data?.message
      || (networkError
        ? '无法连接服务器，服务可能暂时不可用，请稍后重试'
        : error.code === 'ECONNABORTED' ? '请求超时，操作可能仍在处理中，请稍后确认结果' : error.message)
      || '请求失败'
    const wrapped = new Error(message)
    ;(wrapped as any).networkError = networkError
    ;(wrapped as any).status = error.response?.status
    return Promise.reject(wrapped)
  }
)

export const protocols = ['HTTP', 'WEBSOCKET', 'COAP', 'SNMP', 'DIAMETER', 'SMPP', 'LDAP', 'RADIUS'] as const
export const serverApi = {
  page: (params: unknown) => http.get('/servers', { params }) as Promise<Page<Server>>,
  get: (id: number) => http.get(`/servers/${id}`) as Promise<Server>, create: (body: unknown) => http.post('/servers', body),
  update: (id: number, body: unknown) => http.put(`/servers/${id}`, body), start: (id: number) => http.post(`/servers/${id}/start`),
  stop: (id: number) => http.post(`/servers/${id}/stop`), remove: (id: number) => http.delete(`/servers/${id}`),
  restart: (id: number) => http.post(`/servers/${id}/restart`),
  dashboard: (id: number) => http.get(`/servers/${id}/dashboard`),
  connection: (id: number) => http.get(`/servers/${id}/connection`),
  health: (id: number) => http.get(`/servers/${id}/health`) as Promise<ServerHealth>,
  clone: (id: number, name?: string) => http.post(`/servers/${id}/clone`, undefined, { params: { name } }),
  export: (id: number) => http.get(`/servers/${id}/export`),
  import: (body: unknown) => http.post('/servers/import', body),
  verify: (id: number, body: unknown) => http.post(`/servers/${id}/requests/verify`, body),
  recordAll: (id: number, maxScenes = 50) => http.post(`/servers/${id}/requests/record-all`, undefined, { params: { maxScenes } }),
}
export const auditApi = {
  page: (params: unknown) => http.get('/audit-logs', { params }) as Promise<Page<AuditLog>>,
}
export const requestLogApi = {
  page: (params: unknown) => http.get('/request-logs', { params }) as Promise<Page<RequestLog>>,
  get: (id: number) => http.get(`/request-logs/${id}`) as Promise<RequestLog>,
  settings: () => http.get('/request-logs/settings') as Promise<{ retentionHours: number; maximumPageSize: number }>,
  record: (serverId: number, logId: number) => http.post(`/servers/${serverId}/requests/${logId}/record`),
}
export const dashboardApi = {
  admin: (rangeHours: number) => http.get('/dashboard/admin', { params: { rangeHours } }) as Promise<DashboardView>,
  mine: (rangeHours: number) => http.get('/dashboard/me', { params: { rangeHours } }) as Promise<DashboardView>,
}
export const endpointApi = { get: (id: number) => http.get(`/endpoints/${id}`) as Promise<Endpoint>, list: (serverId: number) => http.get(`/servers/${serverId}/endpoints`) as Promise<Endpoint[]>, page: (serverId: number, params: unknown) => http.get(`/servers/${serverId}/endpoints/page`, { params }) as Promise<Page<Endpoint>>, dashboard: (id: number) => http.get(`/endpoints/${id}/dashboard`), create: (serverId: number, body: unknown) => http.post(`/servers/${serverId}/endpoints`, body), update: (id: number, body: unknown) => http.put(`/endpoints/${id}`, body), remove: (id: number) => http.delete(`/endpoints/${id}`) }
export const sceneApi = { list: (endpointId: number) => http.get(`/endpoints/${endpointId}/scenes`) as Promise<any[]>, page: (endpointId: number, params: unknown) => http.get(`/endpoints/${endpointId}/scenes/page`, { params }) as Promise<Page<any>>, create: (endpointId: number, body: unknown) => http.post(`/endpoints/${endpointId}/scenes`, body), update: (id: number, body: unknown) => http.put(`/scenes/${id}`, body), remove: (id: number) => http.delete(`/scenes/${id}`) }
export const userApi = { page: (params: unknown) => http.get('/users', { params }) as Promise<Page<any>>, create: (body: unknown) => http.post('/users', body), update: (id: number, body: unknown) => http.put(`/users/${id}`, body), resetPassword: (id: number, newPassword: string) => http.post(`/users/${id}/reset-password`, { newPassword }), enable: (id: number) => http.post(`/users/${id}/enable`), disable: (id: number) => http.post(`/users/${id}/disable`) }
export const apiKeyApi = {
  list: () => http.get('/api-keys') as Promise<{ id: number; name: string; keyPrefix: string; active: boolean; createdAt: string }[]>,
  create: (name: string) => http.post('/api-keys', { name }) as Promise<{ id: number; name: string; key: string; message: string }>,
  revoke: (id: number) => http.delete(`/api-keys/${id}`) as Promise<void>,
}
export const authApi = { login: (username: string, password: string) => http.post('/auth/login', { username, password }), register: (username: string, password: string, name: string) => http.post('/auth/register', { username, password, name }), me: () => http.get('/auth/me'), changePassword: (oldPassword: string, newPassword: string) => http.post('/auth/change-password', { oldPassword, newPassword }) }
export const workspaceApi = {
  list: () => http.get('/workspaces') as Promise<{ id: number; name: string; role: WorkspaceAccessRole }[]>,
  create: (name: string) => http.post('/workspaces', { name }) as Promise<{ id: number; name: string }>,
  rename: (id: number, name: string) => http.put(`/workspaces/${id}`, { name }) as Promise<{ id: number; name: string }>,
  remove: (id: number) => http.delete(`/workspaces/${id}`),
  members: (id: number) => http.get(`/workspaces/${id}/members`) as Promise<WorkspaceMember[]>,
  addMember: (id: number, username: string, role: WorkspaceMemberRole) => http.post(`/workspaces/${id}/members`, { username, role }),
  updateMemberRole: (id: number, userId: number, role: WorkspaceMemberRole) => http.put(`/workspaces/${id}/members/${userId}`, { role }),
  removeMember: (id: number, userId: number) => http.delete(`/workspaces/${id}/members/${userId}`),
  transfer: (id: number, username: string) => http.post(`/workspaces/${id}/transfer`, { username }),
}
export const scriptApi = { languages: () => http.get('/scripts/languages') as Promise<string[]> }
export const diameterApi = { dictionary: () => http.get('/diameter/dictionary') as Promise<any[]> }
export const conversationApi = {
  conversations: (serverId: number) => http.get(`/servers/${serverId}/conversations`) as Promise<Conversation[]>,
  page: (params: unknown) => http.get('/conversations/page', { params }) as Promise<Page<UserConversation>>,
  userConversations: () => http.get('/conversations') as Promise<UserConversation[]>,
  get: (id: number) => http.get(`/conversations/${id}`) as Promise<UserConversation>,
  rename: (id: number, title: string) => http.put(`/conversations/${id}`, { title }) as Promise<UserConversation>,
  archive: (id: number) => http.post(`/conversations/${id}/archive`) as Promise<UserConversation>,
  restore: (id: number) => http.post(`/conversations/${id}/restore`) as Promise<UserConversation>,
  remove: (id: number) => http.delete(`/conversations/${id}`),
  createServerConversation: (serverId: number, body: unknown) => http.post(`/servers/${serverId}/conversations`, body) as Promise<Conversation>,
  createEndpointConversation: (endpointId: number, body: unknown) => http.post(`/endpoints/${endpointId}/conversations`, body) as Promise<Conversation>,
  messages: (id: number) => http.get(`/conversations/${id}/messages`) as Promise<any[]>,
  latestAgentRun: (id: number) => http.get(`/conversations/${id}/agent-runs/latest`) as Promise<AgentRun | null>,
  latestMockPlan: (id: number) => http.get(`/conversations/${id}/mock-plans/latest`) as Promise<MockPlan | null>,
  // 执行会同步启动 BUILD agent（多轮 LLM 工具循环，1-3 分钟），必须放宽 15s 全局超时
  executeMockPlan: (conversationId: number, planId: number) => http.post(`/conversations/${conversationId}/mock-plans/${planId}/execute`, undefined, { timeout: 300000 }),
  // 校验会对每个场景发真实探测请求，场景多时超出台账 15s
  validateMockPlan: (conversationId: number, planId: number) => http.post(`/conversations/${conversationId}/mock-plans/${planId}/validate`, undefined, { timeout: 120000 }) as Promise<MockPlan>,
  cancelAgentRun: (conversationId: number, runId: number) => http.post(`/conversations/${conversationId}/agent-runs/${runId}/cancel`),
  chat: (id: number, content: string, files: File[], mode: 'PLAN' | 'BUILD') => {
    const body = new FormData();
    body.append('content', content);
    body.append('mode', mode);
    files.forEach((file) => body.append('files', file));
    return http.post(`/conversations/${id}/messages`, body, { timeout: 300000 }) as Promise<any>;
  },
  continue: (id: number) => http.post(`/conversations/${id}/continue`, undefined, { timeout: 300000 }) as Promise<any>,
}
export interface ManagementOverview {
  server: { id: number; name: string; protocol: string; host: string; port: number; status: string; sourceTemplateId?: number };
  cache: Array<{ key: string; value: any; ttlSeconds: number }>;
  store: Record<string, Array<any>>;
  panels: Array<{
    title: string; type: 'table' | 'stat' | 'list';
    cachePrefix?: string;
    source?: { type: 'cache' | 'store' | 'sessions'; collection?: string; prefix?: string; limit?: number };
    metric?: string; unit?: string;
    columns?: Array<{ label: string; from: string; type?: string }>;
  }>;
  sessions: Array<Record<string, any>>;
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
    id: number; name: string; sortOrder?: number; route: any;
    requestSchema?: any; responseSchema?: any; responseMode: string;
    scriptLanguage?: string; scriptContent?: string;
    scenes: Array<{ id: number; name: string; sortOrder?: number; priority?: number; condition?: any; responsePayload?: any }>;
  }>;
}
export interface Role { id: number; name: string; description?: string; system: boolean; permissions: string[] }
export const roleApi = {
  list: () => http.get('/roles') as Promise<Role[]>,
  permissions: () => http.get('/roles/permissions') as Promise<string[]>,
  updatePermissions: (id: number, permissions: string[]) => http.put(`/roles/${id}/permissions`, { permissions }) as Promise<Role>,
  create: (body: { name: string; description?: string; permissions: string[] }) => http.post('/roles', body) as Promise<Role>,
  rename: (id: number, body: { name?: string; description?: string }) => http.put(`/roles/${id}`, body) as Promise<Role>,
  remove: (id: number) => http.delete(`/roles/${id}`) as Promise<void>,
}
export const templateApi = {
  page: (params: { page: number; size: number; keyword?: string; protocol?: string; category?: string; scope?: string }) =>
    http.get('/templates', { params }) as Promise<Page<TemplateSummary>>,
  detail: (id: number) => http.get(`/templates/${id}`) as Promise<TemplateDetail>,
  export: (id: number) => http.get(`/templates/${id}/export`) as Promise<Record<string, unknown>>,
  instantiate: (id: number, body: { workspaceId: number; serverName?: string; port?: number }) =>
    http.post(`/templates/${id}/instantiate`, body) as Promise<{ serverId: number }>,
  import: (body: unknown) => http.post('/templates/import', body) as Promise<{ id: number }>,
  fromServer: (serverId: number, body: { name: string; description?: string; category?: string; version?: string }) =>
    http.post(`/templates/from-server/${serverId}`, body) as Promise<{ serverId: number }>,
  remove: (id: number) => http.delete(`/templates/${id}`),
}
