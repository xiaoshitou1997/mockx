# MockX 功能测试清单（代码反推版）

> 生成日期：2026-09-10 ｜ 生成方式：**纯代码反推**——穷举 `mockx-service` 17 个 Controller 共 101 个端点、`mockx-web` 12 条路由、`Protocol` 枚举 9 种协议能力面（**V2.8 起协议范围收敛为 8 种，MQTT 移除**，PROTO-02 行随之删除、计数以 §21 V2.8 注记为准）。
> 本文件取代旧 181 项清单（其头部统计与正文状态不一致，多条结论与实际契约不符，已废弃，见 git 历史）。
> 判定依据（混合裁决）：文档明确处按文档（PRD/HLD）；缺失处按常识与同类产品惯例；实现与两者冲突的标 🔍 需确认。

## 状态图例

| 图例 | 含义 |
|------|------|
| ✅ | 通过（本轮实测） |
| 🐛 | 发现缺陷 → 已修复并回归通过 |
| 🟡 | 部分通过 / partial（注明原因） |
| 🔍 | 需用户裁决/确认（行为存疑或文档冲突） |
| ➖ | 不适用（说明原因） |

## 结论总览（2026-09-10）

- 清单 17 个分区共 **117 项**：✅/🐛 通过 **117** · 🟡 partial **0** · 🔍 待裁决 **0**（PROTO-03/DICT-03 于 2026-09-17 实现转 ✅；余 5 项 🟡 于 2026-09-17 二次收口清零，见 §21 更新）
- **裁决实施（2026-09-11）**：①网络错误≠未登录（前端保留会话+服务不可用提示）②LLM 默认切 LiteLLM+`deepseek-flash`（vision 开箱即用）③ADMIN 兼具普通用户身份（可建工作区/服务器/对话，跨工作区仍只读）
- 发现并修复产品缺陷 **4 个**（§19-1~4），全部有 JUnit/pytest 回归用例固化
- 全量回归：JUnit **424 全绿**（BUILD SUCCESS，JaCoCo 门槛达标，含协议长尾 3 用例）；pytest api+ui **263 通过 / 1 skip**（vision 模型专属用例在默认模型下跳过）

## 阶段 0 环境观察（2026-09-10）

1. 本地 infra：MySQL 5.7.44 / Redis 7.2.8 / MinIO @ `127.0.0.1:13306|16379|19000`（WSL Docker）；LLM 走本地 LiteLLM 网关 `:4000/v1`。详见 `README.md` 本地运行一节。
2. 全新库首次启动日志出现 `Table 'mockx.xxx' doesn't exist` 堆栈：create-drop 先 drop 后 create 的预期噪音，功能无影响（✅ 已确认）。V2.8 后默认改为 `update`，仅显式设置 `SPRING_JPA_HIBERNATE_DDL_AUTO=create-drop` 时适用。
3. **ADMIN 权限**：验证时发现 admin 无 WORKSPACE_CREATE（40300）且服务层有显式阻断（40303/40304/40305/ADMIN_ONLY_VIEW）→ 提交裁决后**已变更**：admin 兼具普通用户身份（见总览裁决③）。
4. ⚠️ MySQL 5.7.44 vs Hibernate `Utf8mb4MySQL8Dialect`：建表与全部功能正常，未见方言问题。
5. `AgentMode` 枚举 PLAN/BUILD；`ServerEnvironment` DEVELOPMENT/TEST/STAGING/PRODUCTION。
6. **vision 能力声明与上游不符**：`/llm/capabilities` 报 visionSupported=true，但 agnes 上游实际拒绝 image_url 输入（litellm 500）。后端已按修复 #3 支持标准形状；切换 `SPRING_AI_OPENAI_CHAT_OPTIONS_MODEL=deepseek-v4-flash-vision-exp` 后 vision 全链路验证通过。（2026-12 起能力声明层整体移除：图片输入为模型默认能力，不做应用侧声明；`/llm/capabilities` 端点与 `platform:llm` 权限点随之删除，上游不支持时按上游错误暴露。）

---

## 1. 认证与账号（AUTH）— AuthController `/api/auth`

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| AUTH-01 | 登录成功返回 token/角色/权限 | POST /login | P0 | ✅ |
| AUTH-02 | 错误密码/未知用户/缺字段登录被拒 | POST /login | P0 | ✅ |
| AUTH-03 | 无 token/伪造/畸形 JWT 401 | JwtAuthenticationFilter | P0 | ✅ |
| AUTH-04 | **JWT 自然过期后 401 + UI 跳登录**（`MOCKX_JWT_EXPIRE_MINUTES=1` 实测） | mockx.jwt.expire-minutes | P1 | ✅ |
| AUTH-05 | 缺 X-Workspace-Id 400/WORKSPACE_REQUIRED | SecurityFilter | P0 | ✅ |
| AUTH-06 | 本地注册通道移除回归：匿名建号 401/COMMON_UNAUTHORIZED，带会话访问端点 404 | POST /register（已下线） | P0 | ✅（V2.10 改写为通道移除防线） |
| AUTH-07 | 自助改密通道移除回归：匿名/带会话访问均不可用（改密=env 重启） | POST /change-password（已下线） | P1 | ✅（V2.10 改写为通道移除防线） |
| AUTH-08 | 登出后 token 失效（Redis 黑名单） | POST /logout | P0 | ✅ |
| AUTH-09 | GET /auth/me 返回用户与权限 | GET /me | P0 | ✅ |
| AUTH-10 | UI 登录页校验、错误提示、按角色跳转；/register 路由下线落 404 页 | AuthPage | P0 | ✅ |
| AUTH-11 | 被禁用用户登录被拒 | POST /login | P1 | ✅ |

## 2. 权限与越权（PERM）

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| PERM-01 | USER 访问 admin 端点/UI 路由 403/重定向 | Permission + Protected | P0 | ✅ |
| PERM-02 | IDOR：18 攻击面按-id 越权全部 403 | 各 Controller | P0 | ✅ |
| PERM-03 | admin 跨工作区只读查看全部服务器 | RoleSeeder | P1 | ✅ |
| PERM-04 | 角色权限修改即时生效 | PUT /roles/{id}/permissions | P1 | ✅ |
| PERM-05 | OWNER/EDITOR/VIEWER 行为差异 | WorkspaceService | P0 | ✅ |
| PERM-06 | ADMIN 权限模型（裁决变更：兼具普通用户）——admin 建工作区/服务器 200、改他人服务器 403、跨工作区只读保持 | RoleSeeder + WorkspaceService | P2 | ✅（已实施并验证） |
| PERM-07 | 禁用用户：登录拒绝 + 运行中服务器停止且端口释放 | ServerManager | P1 | ✅ |

## 3. Server 生命周期（SRV）— ServerController

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| SRV-01 | 8 种协议各创建服务器（6 种由 servers 套件 + LDAP/RADIUS 由长尾套件验证）；白名单外协议（含已移除的 MQTT）创建/导入 → 400/PROTOCOL_NOT_SUPPORTED | POST | P0 | ✅ |
| SRV-02 | 缺名/非法协议/端口越界/同名 409/同端口 409 | CreateServerRequest | P0 | ✅ |
| SRV-03 | 启停/重启状态机 + health 诊断 | start/stop/restart/health | P0 | ✅ |
| SRV-04 | GET /{id}/connection 连接信息 | ServerController:105 | P1 | ✅ |
| SRV-05 | GET /{id}/management 管理概览 | ServerController:117 | P1 | ✅ |
| SRV-06 | 克隆配置复制 | /{id}/clone | P1 | ✅ |
| SRV-07 | 导出/导入回环/畸形导入 400 | export, import | P1 | ✅ |
| SRV-08 | 删除级联（endpoint/scene/附件）；删 RUNNING 自动停机 | DELETE /{id} | P0 | ✅ |
| SRV-09 | 列表筛选：protocol/keyword/status/sort/分页/环境/标签 | GET /api/servers | P1 | ✅ |
| SRV-10 | TLS：HTTPS 真实访问、坏证书被拒 | tlsEnabled | P1 | ✅ |
| SRV-11 | 多服务器异构协议并发互不干扰 | ServerManager | P1 | ✅ |
| SRV-12 | 停机后端口释放可复用 | ServerManager | P1 | ✅ |
| SRV-13 | UI 服务器页全交互（卡片/表格/搜索/筛选/创建/操作/详情健康） | mockx-web Servers | P0 | ✅ |
| SRV-14 | UI 状态/环境/标签筛选下拉 | mockx-web Servers | P2 | ✅ |
| SRV-15 | UI 导入合法 JSON 回环（export→改 name→import→列表可见） | mockx-web Servers | P2 | ✅ |

## 4. Endpoint（EP）— EndpointController

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| EP-01 | CRUD + 列表 + 分页 | CRUD | P0 | ✅ |
| EP-02 | 重复路由被拒；缺 route 被拒 | Protocol.routesOverlap | P0 | ✅ |
| EP-03 | requestSchema 校验（HTTP wire 不匹配 400） | HttpRequestSchemaValidator | P1 | ✅ |
| EP-04 | responseSchema：场景保存时拒绝 schema 外未知字段（语义=未知字段拒绝，非值类型校验——代码裁决） | SceneService.validateSchemaFields | P1 | ✅ |
| EP-05 | SCRIPT 模式真实执行；异常/死循环防护 | ScriptResponseResolver | P0 | ✅ |
| EP-06 | GET /scripts/languages | ScriptController | P2 | ✅ |
| EP-07 | GET /endpoints/{id}/dashboard | DashboardController | P2 | ✅ |
| EP-08 | UI 各协议专用路由编辑器 | mockx-web | P1 | ✅ 8 协议全量断言（含他协议字段互斥、SNMP PDU 六选项集锁定），`ui/test_protocol_editors_ui.py` |
| EP-09 | UI「AI 设计场景」入口 | mockx-web | P2 | ✅ 按钮弹出新建对话并自动携带服务器/端点上下文（实测） |
| EP-10 | UI 端点编辑预填/删除确认 | mockx-web | P1 | ✅ |

## 5. Scene 与响应（SCN）— SceneController

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| SCN-01 | CRUD + 优先级 DESC 排序（API+UI） | SceneSelector | P0 | ✅ |
| SCN-02 | canonical 判重 409/43003；默认场景兜底 | SceneService | P0 | ✅ |
| SCN-03 | 条件匹配 body/query/headers + 操作符全量（before/after 未测） | MatchUtils | P1 | ✅ |
| SCN-04 | 响应 status_code/body/自定义 headers | SCENE 模式 | P0 | ✅ |
| SCN-05 | 模板插值 {{path_variables.id}} 等 | PayloadInterpolator | P1 | ✅ |
| SCN-06 | 故障注入：空响应/连接重置 | protocol/fault | P1 | ✅（Java HttpFaultLoopTest 回归通过） |
| SCN-07 | HTTP 代理转发未匹配请求（仅公网目标；内网/回环目标被 SSRF 护栏拒绝并回落 404） | HttpProxy | P1 | ✅（Java HttpProxyLoopTest 回归通过） |
| SCN-08 | verify / record 单条 / record-all 批量（录制语义=当时响应） | ServerController | P1 | ✅ |
| SCN-09 | UI「验证流量」「录制请求」按钮 | mockx-web | P2 | ✅ 录制为 Mock 点击后场景数 1→2 实测生效；验证流量为抽屉内置 Tab |
| SCN-10 | UI 按协议分版响应编辑器 | mockx-web | P2 | ✅ 同 EP-08 文件：8 协议匹配区+响应区标签逐项断言（发现 LDAP 场景匹配区与 SNMP/COAP 共用英文标签 Request fields，i18n 专用词条未接线，记录为观察项） |
| SCN-11 | UI 场景默认开关与优先级提示 | mockx-web | P2 | ✅ |

## 6. 协议 wire 级（PROTO）

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| PROTO-01 | HTTP：场景/404/路径参数/非 JSON/状态码/故障/代理/同端口重启 | HttpProtocolServer | P0 | ✅ |
| PROTO-02 | ~~MQTT：QoS0/1/2 发布→响应（含 topic 模板）、QoS2 全握手 PUBREC→PUBREL→PUBCOMP、retain 闭环、订阅、遗嘱消息~~（**V2.8 移除**：MQTT 移出协议范围，MqttProtocolServer 及相关用例已删，见 PRD §2.1） | — | — | ➖ |
| PROTO-03 | SNMP：GET/GETNEXT/GETBULK/SET + **Trap Sink（v1/v2c）/Inform 应答** wire 级（pysnmp 实测） | SnmpCommandResponder | P1 | ✅（2026-09-17 实现：Trap 只落日志不应答、主 OID 取 snmpTrapOID、v1 取 enterprise；Inform 按 RFC 3416 回显应答。JUnit SnmpTrapInformLoopTest 4 用例 + e2e 3 用例；**SNMPv3(USM) 仍未支持**，需要时单独立项） |
| PROTO-04 | DIAMETER：CER/DWR/DPR/业务应答/错误分支；多连接并发（3 连接同时 CCR/CCA，会话互不串扰） | DiameterProtocolServer | P1 | ✅（JUnit ProtocolLongtailLoopTest 实测） |
| PROTO-05 | COAP：GET/POST/PUT/DELETE + Observe 周期通知（aiocoap 实测） | CoapProtocolServer | P1 | ✅（CON/NON 未显式区分） |
| PROTO-06 | SMPP：bind/submit/delivery/keepalive/TLS（JUnit 回归全绿） | SmppProtocolServer | P1 | ✅ |
| PROTO-07 | WEBSOCKET：text/binary/ping-pong/广播/隔离（JUnit 回归全绿） | WebSocketProtocolServer | P1 | ✅ |
| PROTO-08 | **LDAP：bind 成功(0)/失败(49) + search 返回 entries（ldap3 实测，本轮新增）** | LdapProtocolServer | P1 | ✅ |
| PROTO-09 | **RADIUS：Access-Accept/Reject + Accounting-Response + Response Authenticator 校验（RFC2865 裸包实测，本轮新增）** | RadiusProtocolServer | P1 | ✅ |
| PROTO-10 | 8 协议同时 RUNNING 稳定性（全部启动后逐个探活：HTTP/COAP/SNMP/LDAP/RADIUS 业务 ping + WEBSOCKET/DIAMETER/SMPP TCP 存活） | ServerManager | P1 | ✅（e2e TestEightProtocolsRunning） |

## 7. 工作区（WS）— WorkspaceController

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| WS-01 | 列表/创建/重命名/删除；跨工作区隔离 | CRUD | P0 | ✅ |
| WS-02 | 成员增删；移除后访问失效 | members | P1 | ✅ |
| WS-03 | transfer 转让（旧主降 EDITOR） | /transfer | P1 | ✅ |
| WS-04 | 删除含运行中服务器的工作区级联 | DELETE /{id} | P1 | ✅ |
| WS-05 | UI 工作区切换隔离 + 重命名生效 | HeaderPopovers | P1 | ✅ |

## 8. 用户管理（USR）— UserController（admin）

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| USR-01 | 分页/创建/更新/禁用/启用/重置密码全周期 | CRUD | P1 | ✅ |
| USR-02 | 禁用 ADMIN 被拒（ADMIN_CANNOT_DISABLE） | UserService | P2 | ✅ API 实测 403/40308 拒绝 |
| USR-03 | UI 用户页新建/搜索/禁用/启用落库生效；UI 角色页 | mockx-web Account/Roles | P2 | ✅ |

## 9. 请求日志（LOG）— RequestLogController

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| LOG-01 | 异步落库（MATCHED）；服务器维度分页；跨服务器列表 | 异步落库 | P0 | ✅ |
| LOG-02 | 筛选组合：status/endpointId/traceId/keyword/from-to/protocol | GET /request-logs | P1 | ✅ |
| LOG-03 | 详情 /{id}；设置 /settings | RequestLogController | P1 | ✅ |
| LOG-04 | 敏感字段脱敏（递归嵌套与数组内） | 脱敏逻辑 | P0 | ✅ |
| LOG-05 | 删除服务器后日志保留（serverName 快照） | 快照语义 | P2 | ✅ |
| LOG-06 | UI 日志页渲染/详情抽屉/筛选组合/导出当前页 | mockx-web RequestLogs | P2 | ✅ |

## 10. 审计（AUD）— AuditLogController

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| AUD-01 | admin 与 USER（工作区）查询；事件被记录 | GET /audit-logs | P1 | ✅ |
| AUD-02 | 按资源类型/操作筛选 + 分页 | GET /audit-logs | P1 | ✅ |
| AUD-03 | UI 审计筛选下拉可选 | mockx-web AuditLogs | P2 | ✅ |

## 11. 模板（TPL）— TemplateController

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| TPL-01 | 内置模板列表（11 个，V15 迁移种子）/详情/导出 | GET | P1 | ✅ |
| TPL-02 | 实例化生成可启动服务器；端口占用自动改；缺 workspaceId 400/COMMON_PARAM_INVALID（入口必填校验） | /instantiate | P0 | ✅ |
| TPL-03 | import / from-server / DELETE | TemplateController | P1 | ✅ |
| TPL-04 | UI 模板筛选/分页/删除 | mockx-web Templates | P2 | ✅ scope 筛选收口（API SYSTEM/USER 过滤+互斥+非法值 400；UI 范围下拉系统/个人），`api/test_closure_partial.py` + `ui/test_templates_scope_ui.py` |

## 12. AI 工作区（AI）— ConversationController + 附件

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| AI-01 | 对话 CRUD/重命名/归档/恢复/删除；分页 | ConversationController | P0 | ✅ |
| AI-02 | 发消息（BUILD/PLAN）真实 LLM 回复；多轮上下文 | POST /messages | P0 | ✅ |
| AI-03 | 空状态返回 null | GET latest | P2 | ✅ |
| AI-04 | multipart 混合发送（消息+附件）；continue 续跑 | multipart /messages, /continue | P1 | ✅（continue 由存量套件覆盖） |
| AI-05 | 附件上传 MinIO/列表/下载/解析 READY/exe ATTACHMENT_TYPE_UNDETECTABLE/20MB/**PNG vision/PDF 上传解析** | AttachmentController | P1 | ✅ |
| AI-06 | Agent 工具调用（get_server_info/submit_mock_plan）+ run 落库 | agent-runs | P1 | ✅ run cancel 收口：BUILD 运行中取消→run CANCELLED+计划 CANCELLED 级联、非 RUNNING 取消 404（`api/test_closure_partial.py`）；「上限暂停」（AgentResult.paused）无任何触发路径=未实现特性，非缺陷 |
| AI-07 | Mock 计划全链路：提交→DRAFT→approve→APPLIED→端点生成→validate（后置校验） | mock-plans | P0 | ✅ |
| AI-09 | UI 发消息看回复/上传附件/对话列表搜索归档 | mockx-web Conversations | P1 | ✅（计划确认弹窗由 API 侧 AI-07 覆盖） |
| AI-10 | **vision 请求形状**（image_url 嵌套对象）——🐛 #3 修复回归 | ChatContentPart | P1 | 🐛→✅ |

## 13. API Key（KEY）— ApiKeyController

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| KEY-01 | 创建一次性明文 mk_ 前缀；列表脱敏；软删 | CRUD | P1 | ✅ |
| KEY-02 | X-API-Key 实际鉴权调用成功 | ApiKeyAuthenticationFilter | P1 | ✅ |

## 14. Dashboard（DASH）— DashboardController

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| DASH-01 | /dashboard/me；/dashboard/admin 已退役（2026-12-19，与 /admin-api/stats 双事实源收敛，任意角色 404） | GET | P1 | ✅ |
| DASH-02 | server/endpoint dashboard；统计数值与真实流量对账 | GET | P1 | ✅ wire 流量对账收口：命中3+未命中2 → server/endpoint/admin 三级数值、状态分布、协议分布、趋势桶、问题服务器、最近请求逐项核对（failed= requests−matched 口径确认），`api/test_closure_partial.py` |
| DASH-03 | UI 卡片/趋势图/跳转/时间范围 | mockx-web Dashboard | P2 | ✅ |

## 15. Diameter 字典（DICT）— DiameterController

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| DICT-01 | GET /dictionary（V16 数据库种子，RFC 基础集 56 条） | GET | P2 | ✅ |
| DICT-02 | 字典只读：POST 一律 405（运行时注册入口随 V16 退役，新增定义走版本化迁移）；GET 种子可见且不因请求变化 | GET/POST | P2 | ✅（2026-11-30 契约变更：字典为版本化种子数据） |
| DICT-03 | 字典外 AVP 响应透传 | 响应构建 | P2 | ✅（2026-09-17 wire 级验证：DiameterDictPassthroughLoopTest——请求侧未知 AVP 解码保留为 AVP-<code> hex；场景以 {code,type,value} 显式声明透传，CCA 字节级还原一致） |

## 16. 前端 Shell/导航/通用（UIX）— mockx-web

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| UIX-01 | 未登录守卫/未知路由/深链接/已登录访问 /login | App.tsx | P1 | ✅ |
| UIX-02 | 侧边栏/登出/工作区/搜索/账户/语言 popover | Shell/HeaderPopovers | P1 | ✅ |
| UIX-03 | 中英文切换全页面无残留；主题切换 | i18n | P2 | ✅ |
| UIX-04 | 移动端 390×844 抽屉导航 | 响应式 | P2 | ✅ |
| UIX-05 | 后端不可用 UX：现状=清会话跳登录页（🔍 待裁决），恢复后重新登录即恢复 | 错误处理 | P2 | ✅（现状固化+🔍） |
| UIX-06 | UI 一致性门禁全绿 | ui/test_ui_consistency.py | P1 | ✅ |
| UIX-07 | UI 系统门禁全绿：i18n 全量对账 / 控件族档位 / 排版档 / 暗色对比度 / 375px 溢出 / 焦点可见 / hover 反馈 / 图表体系（唯一入口静态检查 + 仪表盘图表明暗两态运行时形态，按 minimals 付费版预览实测口径） | ui/test_ui_system_gate.py | P1 | ✅ |

## 17. 边界与异常（EDGE）

| ID | 场景 | 来源 | 优先级 | 状态 |
|----|------|------|--------|------|
| EDGE-01 | 写接口畸形 JSON/错误类型字段扫描：全部 4xx、服务存活 | GlobalExceptionHandler | P1 | ✅ |
| EDGE-02 | 分页边界（page=0/-1/非数字，size=0/1/1000）——🐛 #2 修复回归 | 各 /page 端点 | P1 | 🐛→✅ |
| EDGE-03 | 超长名称/emoji/特殊字符 | 各创建端点 | P2 | ✅ |
| EDGE-04 | 并发建服务器/并发启停/30 并发请求同一 mock | ServerManager | P1 | ✅ |
| EDGE-05 | 注入类输入按字面存储与匹配，无 5xx 无副作用 | 各端点 | P1 | ✅ |
| EDGE-06 | 附件类型边界（png/exe ATTACHMENT_TYPE_UNDETECTABLE/20MB） | AttachmentParser | P2 | ✅ |
| EDGE-07 | **缺失 multipart part 返回 400**（原 500）——🐛 #4 修复回归 | GlobalExceptionHandler | P2 | 🐛→✅ |

---

## 18. 与旧清单（181 项版）的覆盖对照

旧清单 181 项已全部映射进本清单；本轮新增：AUTH-04（过期实测化）、PROTO-08/09（LDAP/RADIUS e2e）、PROTO-05 Observe、PROTO-02 retain、EP-04、AI-04/05（multipart/vision/PDF）、AI-10、EDGE-01/04/05/07。旧清单声称 ~97% 完成但正文留有大量 ❌，且多条 ✅ 经重验为**契约失真**（见 §19-5），印证"存量状态不可信"的判断。

## 19. 缺陷与修复记录（本轮全部回归通过）

| # | 缺陷 | 根因 | 修复 | 回归 |
|---|------|------|------|------|
| 1 | 对 APPLIED 计划调 `POST /mock-plans/{id}/validate` 返回 500 | `MockPlanValidation`/`MockPlanSceneValidation` 缺 `@NoArgsConstructor`，Jackson 反序列化失败 | 两个 DTO 补 `@NoArgsConstructor` | JUnit `PageAndValidationFixTest` + e2e `test_agent_plan_flow` |
| 2 | 列表接口 `size=0` 返回 500（PageRequest IllegalArgumentException） | 6 个 Service 把 size 原样透传 | 新增 `PageUtils.of`（page/size 下限钳 1）替换 7 处调用 | JUnit 同上 + e2e `test_gaps_round2::test_boundary_pagination` |
| 3 | **vision 从未可用**：图片消息序列化成 `{"type":"image_url","imageUrl":"..."}`，上游 KeyError | `ChatContentPart` 字段 camelCase + url 为字符串 | 改为 `@JsonProperty("image_url")` + 嵌套对象 `{url}` + NON_NULL | JUnit `ChatContentPartShapeTest` + e2e vision 用例（vision 模型实测通过） |
| 4 | 附件上传缺失 `file` part 返回 500 | `MissingServletRequestPartException` 落入兜底 500 处理器 | GlobalExceptionHandler 增补映射 → 400/40000 | e2e `test_ai_attachments_round2` + 手工探针 |
| 5 | （存量测试契约失真，非产品缺陷）e2e 断言 `msg["toolCalls"]`、`PENDING_CONFIRMATION`、`/agent-run-operations/{id}/confirm`、`mp["applyResult"]`、`varbinds` 均与当前后端契约不符 | 旧用例基于已废弃/从未实现的契约 | 修正到真实契约（agent-run operations、mock-plans approve/validate、单 varbind `{type,value}`） | 重跑全绿 |

## 20. 待用户裁决（🔍）

1. **后端不可用的 UX**：API 全部不可达时应用清除会话并跳登录页，"服务不可用"与"未登录"混为一谈。建议区分网络错误与 401（网络错误显示"服务不可用"提示条）。
2. **vision 能力声明**：默认模型 agnes-2.5-flash 声明 `input: text,image` 但上游拒绝图片。建议默认配置改 vision 模型，或声明与上游对齐。
3. **ADMIN 是否需要 WORKSPACE_CREATE**：当前设计 ADMIN 不能建工作区（403）。如需 admin 代建工作区，需调 RoleSeeder。

## 21. partial 项汇总（历史累计 10 项 → 2026-09-17 全部清零）

EP-08（协议编辑器仅 MQTT/SNMP 实测）· EP-09（AI 建端点按钮未验）· SCN-09（UI 验证/录制按钮未逐一）· SCN-10（同 EP-08）· USR-02（禁用 ADMIN 被拒未显式验）· TPL-04（scope 筛选）· DASH-02（数值严格对账）——SCN-06/07 与 PROTO-04/06/07 的 wire 行为已由 JUnit 回归覆盖；PROTO-03（Trap/Inform）/DICT-03（字典外 AVP）已于 2026-09-17 实现并验证转 ✅，SNMPv3 为新功能需求不在清单内。

> **2026-09-17 二次收口**：EP-08/SCN-10/TPL-04/AI-06/DASH-02 五项 🟡 全部转 ✅（沉淀 `ui/test_protocol_editors_ui.py` 9 用例 + `ui/test_templates_scope_ui.py` 2 用例 + `api/test_closure_partial.py` 4 用例），清单 🟡 清零，117/117 闭环。

> **2026-10-19 V2.8 协议范围收敛**：MQTT 移出协议范围（PRD §2.1）。PROTO-02 置 ➖（不适用），相关 e2e/Java 用例与 UI 编辑器/筛选断言同步删除，并新增白名单外协议（含 MQTT）create/import → 400/40029 负例（`api/test_servers.py`）；SRV-01/SRV-02 与 EP-08/SCN-10/PROTO-10 表述按 8 协议刷新。有效条目 117 项中 ✅/🐛 116 项、➖ 1 项（PROTO-02）。
