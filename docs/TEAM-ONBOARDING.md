# MockX 团队使用指南

> 面向团队成员的 Mock 平台使用说明。版本：m1-1221g+（2026-12-21）

## MockX 是什么

MockX 是多协议 Mock 平台：真实协议栈模拟 HTTP、Diameter、CoAP、SNMP、SMPP、LDAP、RADIUS、WebSocket 服务端，支持场景条件匹配、故障注入与 AI 辅助设计——**让联调不再等外部依赖**。

典型场景：你的服务要对接 DRA/账管平台/第三方网关，对方没就绪或联调窗口紧张——用 MockX 起一台行为可控的 mock，按场景切换成功/失败/超时分支。

## 开账号

- **自助注册**：访问平台首页 →「没有账号？注册」→ 用户名+密码（管理台「设置」页可全局关闭注册）
- 注册即登录，自动创建个人工作区；邀请同事进工作区即可共享 Mock 配置
- 管理员也可在管理台「用户」页建号（默认 USER 角色）

## 网页直接用（不用 AI 客户端）

1. 「服务器」→ 新建服务器：选协议、监听端口（全局唯一，冲突会拒绝）
2. 端点：HTTP 用 method+path；非 HTTP 协议用协议原生路由字段（如 Diameter 的 command_code/application_id）
3. 场景：每个端点**恰好一个默认场景**（空条件=兜底，系统强制它最后匹配）；更多分支用条件场景——
   HTTP 条件形态：`{"query_params": {...}}`、`{"headers": {...}}`、`{"body": {...}}`
   Diameter 条件形态：`{"avps": {...}}`（注意：Diameter 路由只按 command_code+application_id，**AVP 不能做路由键**，分支靠多服务多端口表达）
4. 「启动」后按页面显示的地址联调；请求日志页可查每次请求的命中场景（MATCHED/SCENE_MISS）
5. COAP/SNMP 是快照协议：端点/路由变更需重启服务生效（页面会有提示）

## AI 客户端接入（Claude Code / Cursor 等）

### 第一步：创建 API Key
网页右上角「API 密钥」→ 新建 → **明文只显示一次**，妥善保存。

### 第二步：接入 MCP
```
claude mcp add --transport http mockx http://<平台地址>/mcp --header "X-API-Key: <你的Key>"
```
Key 即身份：工具调用以你的账号执行，工作区权限原样生效。

### 两种用法（管理台「设置」页全局切换，对所有人生效）

| 形态 | 说明 | 适用 |
|---|---|---|
| **细粒度**（缺省） | AI 自己拆解需求，直接调 create_server/add_endpoint/create_scene 等全套工具 | 复杂规范（有接口文档）——AI 读文档自己落地 |
| **委托** | AI 一句话丢给 `generate_mock`，平台内置 agent 设计+落地 | 简单需求一句话出 mock |

只读工具（列表/日志）两种形态都可用；形态切换实时生效无需重启。

## 给 AI 的规范文档怎么给

把接口规范（docx/pdf/md）放到工作目录，在任务里写清「按 docs/xxx.md 的规范 mock」，AI 会读取并落地。规范里的字段表、响应示例、错误码表越完整，mock 还原度越高。

## 边界与已知限制

- **HTTP 条件匹配**支持 query_params/headers/body；非 HTTP 协议条件按各自协议形态
- **Diameter**：AVP 不能做路由键（一台一分支多端口方案）；场景条件支持 avps
- **快照协议**（COAP/SNMP）：端点/路由变更需重启
- **端口全局唯一**（跨用户），分配走自动扫描，冲突明确报错
- **generate_mock 需要平台 LLM 配置**（环境变量 SPRING_AI_OPENAI_*）；未配置时细粒度工具不受影响
- HTTPS 部署请设置 `MOCKX_APP_SESSION_COOKIE_SECURE=true`（HTTP 直连保持缺省 false）
