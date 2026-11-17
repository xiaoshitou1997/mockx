package io.mockx.enums;

/**
 * 原子权限标识符。每个值 = 一个操作 = 一个 API + 一个 UI 入口。
 * 前后端共享：后端 @RequirePermission 拦截，前端 usePermission() 控制 UI。
 */
public enum Permission {

    // ── 用户管理 ──
    USER_VIEW,            // GET /api/users (分页列表)        → 用户管理菜单
    USER_CREATE,          // POST /api/users                  → "新增用户" 按钮
    USER_UPDATE,          // PUT /api/users/{id}              → "编辑" 按钮
    USER_DISABLE,         // PUT /api/users/{id}/status       → "启用/禁用" 按钮
    USER_RESET_PASSWORD,  // PUT /api/users/{id}/password     → "重置密码" 按钮
    ROLE_VIEW,            // GET /api/roles                  → 角色权限菜单
    ROLE_UPDATE,          // PUT /api/roles/{id}/permissions  → 保存角色权限

    // ── 平台管理 ──
    DASHBOARD_ADMIN,      // GET /api/dashboard/admin         → 平台仪表盘（仅管理员）
    SERVER_VIEW_ALL,      // GET /api/servers (跨 workspace)  → 管理员查看所有 Server
    DIAMETER_DICT_MANAGE, // POST /api/diameter/dictionary    → AVP 字典注册

    // ── Server 管理 ──
    SERVER_LIST,          // GET /api/servers (自己的)        → Server 管理菜单
    SERVER_VIEW,          // GET /api/servers/{id}            → Server 详情页
    SERVER_CREATE,        // POST /api/servers                → "新建 Server" 按钮
    SERVER_UPDATE,        // PUT /api/servers/{id}            → "编辑" 按钮
    SERVER_DELETE,        // DELETE /api/servers/{id}         → "删除" 按钮
    SERVER_START_STOP,    // POST /api/servers/{id}/start|stop → "启动/停止" 按钮
    SERVER_CLONE,         // POST /api/servers/{id}/clone     → "克隆" 按钮
    SERVER_EXPORT,        // GET /api/servers/{id}/export     → "导出" 按钮
    SERVER_IMPORT,        // POST /api/servers/import         → "导入" 按钮

    // ── Endpoint / Scene ──
    ENDPOINT_MANAGE,      // POST/PUT/DELETE /api/endpoints   → Endpoint CRUD 按钮
    SCENE_MANAGE,         // POST/PUT/DELETE /api/scenes      → Scene CRUD 按钮

    // ── Workspace ──
    WORKSPACE_CREATE,     // POST /api/workspaces             → "新建 Workspace" 按钮
    WORKSPACE_RENAME,     // PUT /api/workspaces/{id}         → "重命名" 按钮
    WORKSPACE_TRANSFER,   // POST /api/workspaces/{id}/transfer → "转让" 按钮
    WORKSPACE_DELETE,     // DELETE /api/workspaces/{id}      → "删除 Workspace" 按钮
    WORKSPACE_MANAGE_MEMBERS, // POST/DELETE /api/workspaces/{id}/members → 成员管理按钮

    // ── 对话 ──
    CONVERSATION_CREATE,  // POST /api/servers/{id}/conversations → "新建对话" 按钮
    CONVERSATION_VIEW,    // GET /api/conversations           → 对话列表页

    // ── 模板 ──
    TEMPLATE_VIEW,        // GET /api/templates               → 模板管理菜单
    TEMPLATE_INSTANTIATE, // POST /api/templates/{id}/instantiate → "实例化" 按钮
    TEMPLATE_IMPORT,      // POST /api/templates/import       → "导入" 按钮
    TEMPLATE_DELETE,      // DELETE /api/templates/{id}       → "删除" 按钮

    // ── 请求日志 ──
    REQUEST_LOG_VIEW,     // GET /api/servers/{id}/requests   → 请求日志 Tab
    AUDIT_VIEW,           // GET /api/audit-logs              → Workspace 审计日志

    // ── 其他 ──
    API_KEY_MANAGE,       // POST/GET/DELETE /api/api-keys    → API Key 管理
    SCRIPT_VIEW,          // GET /api/scripts/languages       → 脚本语言列表
    LLM_VIEW,             // GET /api/llm/capabilities        → LLM 能力查询
}
