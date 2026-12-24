# MockX 产品需求文档

| 项目 | MockX |
|---------|-------|
| 版本 | V2.22 |
| 状态 | 现行有效 |
| 更新日期 | 2026-12-20 |

## 修订记录
- V2.22（2026-12-23）：**API Key 闭环重造 + 模板重命名入册**。①US-13/F13 改写：名称必填（废默认名）、同用户 active 域内同名唯一、重命名（仅有效密钥）、吊销=安全终态（重新启用永久禁止）、物理删除仅限已吊销行（先吊销再删，防误删留痕）、lastUsedAt 最近使用（鉴权命中节流记录，吊销前影响面判断）；端点语义修订：吊销迁 POST /api/api-keys/{id}/revoke，DELETE 回归物理删除。②模板支持重命名（PATCH /api/templates/{id}）；SYSTEM 内置模板不可变（改=重新沉淀/导入覆盖）。

- V2.21（2026-12-23）：**V2.20 勘误 + 菜单定稿**。V2.20「管理面无工作区治理」表述有误，勘误：工作区监管保留（分页/成员只读/级联删除/转移），「管理面无工作区」仅指管理面页面不依赖工作区上下文选择；F18 工作区监管条目恢复。菜单定稿：管理面四组含工作区监管；用户面 7 页 5 组 + 头部工作区自治。详见 HLD V2.44。
- V2.20（2026-12-23）：**审计行语义与数据结构终稿（V35）**。①审计=谁·何时·事件·输入·输出（载荷详情端点下发，列表轻量；用户面=我的操作）；②管理面无工作区治理（工作区自治归业务面，级联删除经业务面完成）；③角色管理维持四值模型+守卫；④请求日志/审计筛选不含工作区直连列（工作区维度经服务器关联）。详见 HLD V2.43。
- V2.10（2026-12-09）：明确个人模板的读取权限和同名导入范围。
- V2.11（2026-12-11）：字段长度三口径全实体审计收口——全部建改入口补齐长度校验（含密码 72 字节档补记），超长入参统一 400 校验错；模板导入载体与实体列宽对齐，导出→导入回环不因长度失真。
- V2.12（2026-12-12）：挂账批次 D 功能形态——①新增场景试匹配能力：用户在端点详情用样例负载（method/path/headers/query_params/body，与运行态同形状）即时评估场景命中结果，按优先级降序、创建顺序（与运行态一致），只读不产生流量、不落请求日志（`POST /api/endpoints/{endpointId}/scenes/dry-run`，读权限 scene:page）；②列表筛选形态升级：请求日志/用户/服务器三列表状态维度改「Tabs+计数徽标」，计数来自与列表同筛选条件的分组计数端点（`/api/request-logs/stats`、`/api/users/stats`、`/api/servers/stats`，读权限沿用列表权限），审计页无状态维度不适用；③请求日志起止时间换日历选择器（本地时区，URL 与查询语义不变）；④端点 curl 样例复制、服务器拨测地址复制（协议感知）；⑤新建用户动线改页面（`/users/new`，账号凭证与资料/角色双卡），编辑保留对话框；⑥场景对话框草稿自动暂存与恢复提示（仅新建）。
- V2.19（2026-12-22）：**审计改造与功能去留（UI-DESIGN V1.0 裁决）**。①审计管道重构：写操作审计由 AuditWriteFilter 全量兜底（/api/** 与 /admin-api/** 成功 POST/PUT/DELETE/PATCH，动作按 HTTP 语义+路径动词映射；排除认证会话噪声、MCP 面挂账、调试面与失败写），历史 7 处手工埋点退役。②两端分工：用户面「工作区变更历史」（成员只读本工作区）、管理台「治理检索」（全平台+操作人/资源筛选）。③保留期缺省 90 天（audit.retention_days 热改）+日清任务。④公告功能退役（公司群触达已覆盖）：管理台 CRUD、用户面展示位、announcements 表全删。⑤用户面导航分组折叠+重排（API 密钥提前、审计改「变更历史」）。详见 docs/UI-DESIGN.md。
- V2.18（2026-12-21）：开放推广批次——会话 Cookie Secure 独立配置（HTTP 直连缺省可登录，修复非 localhost 登录态失效）；推广材料入册（TEAM-ONBOARDING 成员指南 + DEPLOY-MOP 部署手册）。
- V2.17（2026-12-21）：F17 delegate 形态三修：generate_mock 无 serverId 自动建服务（一句话委托从零起步）；plan 落地对账补齐（BUILD 漏场景确定性补建）；HTTP 场景条件键归一（query→query_params）与空条件场景优先级钳制（默认兜底恒最后匹配）。
- V2.16（2026-12-21）：F17 MCP 双形态立法（用户裁决：设计主体唯一、两形态并存全局二选一）：工具面 9→13（+场景四工具；add_endpoint 响应参数自动落默认场景，加完即可响应）；system_settings.mcp.tool_surface 切换 fine_grained（细粒度 CRUD+生命周期）与 delegate（一句话委托 generate_mock），只读工具两形态共用，管理台设置页 Radio 卡片承载，切换实时生效无需重启；缺省 fine_grained 向后兼容。
- V2.15（2026-12-21）：F17 MCP Server 工具面 7→9（+start_server/stop_server：创建后 STOPPED 需显式启动，快照协议 COAP/SNMP 配置变更靠重启生效）；add_endpoint 双形态（HTTP path/method/statusCode 快捷形态；非 HTTP 协议 route/payload 原生直传，二选一互斥）；agent 提示词面全量打磨（协议提示词 8 协议闭环——补 SMPP/LDAP/RADIUS 删 SSE 死文件，agent-system V5 协议原生模型表+Diameter DRA worked example+生命周期+边界诚实化）。
- V2.14（2026-12-20）：**平台设计 D2 批——自助注册、系统设置、MCP Server、管理台运营能力入册（文档↔实现双向同步欠账清偿）**。①F15 自助注册：开放注册+可配置开关（system_settings 运行时值，管理台设置页治理，SUPER/OPS 可写、AUDITOR 只读、SETTINGS_UPDATE 审计），注册即登录（USER+ENABLED），个人工作区同事务自动建；不做审批态与邮箱验证（企业 SaaS 概念不再引入）。②F16 系统设置：管理台第六条目「设置」，键值表承载运行时可变配置，DB 行为准、无行回落 mockx.app.* 初始缺省。③F17 MCP Server：mockx 作为 MCP server 供开发者 AI 客户端接入（STREAMABLE /mcp，X-API-Key 鉴权等同本人，7 工具：create_server/list_servers/delete_server/add_endpoint/list_endpoints/query_request_logs/generate_mock；generate_mock 走 PLAN 对话链路真实 LLM 生成并落地）。④F18 管理台运营治理入册：公告管理、全平台工作区监管（成员只读/级联删除/按目标用户转移）、跨工作区审计检索、平台统计聚合——M2 起已实现能力补录。⑤LLM 调用链修复：Spring AI 2.1 下 Prompt 携带运行时 options 会整体替换模型默认且不回填（构造期落缺省模型），LlmClient 改以模型默认 options 为底座 mutate 拷贝，配置模型得以生效。——服务器/端点详情页内嵌的端点、场景列表对 ADMIN 角色可读（V21 迁移补 `endpoint:page`/`scene:page`，写权限仍不授予，与 2026-09-20「运营管理 + 业务配置只读浏览」裁决一致）；详情页分区降级：单块列表加载失败只影响对应分区，不再拖垮整页。

## 1 背景与目标

### 1.1 业务背景

研发与测试团队在多协议联调场景中依赖 HTTP、DIAMETER、SNMP 等外部系统。现有 Mock 工具存在以下问题：

- 工具分散：不同协议使用不同 Mock 工具，配置方式不统一。
- 真实度不足：普通 API Mock 无法承载长连接、建链、心跳、PDU/AVP 编解码、Broker/Agent/Peer 等真实协议能力。
- 协作困难：Mock 配置归属个人，团队成员之间无法共享 Server 和场景，重复配置成本高。
- 场景沉淀困难：业务信令、响应规则和异常场景难以在团队内复用。
- 排障困难：请求未命中、协议异常、响应异常缺少统一日志链路。

### 1.2 产品目标

MockX 提供一个面向外部系统依赖的多协议真实服务端 Mock 平台，统一纳管 HTTP、WebSocket、CoAP、SNMP、Diameter、SMPP、LDAP 和 RADIUS，并以 Workspace 为单位支持团队协作。

核心目标：

- 八种协议各自实现真实 Mock 闭环：真实监听端口、使用真实协议栈处理请求、内置协议自身控制能力。
- 引入 Workspace 作为资源隔离和团队协作的基本单位：用户创建 Workspace，邀请团队成员，共享 Server、Endpoint、Scene 配置。
- 统一 Server、Endpoint、Scene 三层资源模型，协议层保真，业务层统一。
- 业务请求记录请求 Payload、响应 Payload、匹配结果和耗时，支持全链路追踪。

### 1.3 核心价值

平台层统一，协议层保真，团队层共享：一个平台配置多协议真实 Mock，业务场景在团队内可复用，问题链路可追踪。

## 2 产品定位

MockX 是面向研发和测试团队的多协议真实 Mock 平台。它不是普通 HTTP Mock 工具，也不是简单的配置管理平台。

统一能力：

- 统一账号、Workspace 隔离和成员权限。
- 统一 Server、Endpoint、Scene 资源模型。
- 统一业务路由、场景匹配和响应配置。
- 按协议提供结构化配置表单。

协议保真能力：

- HTTP：真实 HTTP Server，支持请求路由、Header/Query/Body 匹配、TLS、代理和 HTTP 响应。
- CoAP：真实 CoAP Server，支持 REST 路由和 Observe 通知。
- SNMP：真实 SNMP Agent 能力，支持 GET、GETNEXT、GETBULK、SET 的 OID Mock。
- DIAMETER：真实 DIAMETER Peer/Server 能力，支持建链、心跳、业务 Command Mock。
- WebSocket：真实 WebSocket Server，支持握手、Ping/Pong、帧响应和同 Server 广播。
- SMPP：真实 SMPP Server（SMSC 侧），支持三种 BIND、ENQUIRE_LINK 心跳、SUBMIT_SM/QUERY_SM 业务应答和 DELIVER_SM 主动下发。
- LDAP：真实 LDAP Server，内置 Bind/Unbind，业务可配 Search/Add/Modify/Delete/ModifyDN/Compare 的目录操作应答。
- RADIUS：真实 RADIUS Server，支持共享密钥验证与 Access-Request、Accounting-Request 的业务应答。

### 2.1 范围边界与 Mock 原则

Mock 范围按以下原则划定（硬约束）：

- Mock 的对象是被测系统依赖的**外部业务服务端**，不是协议标签或基础设施本身。某协议进入服务端 Mock 范围，仅当被测系统以客户端身份调用其业务服务端，且该服务的请求、响应、状态或行为需要被替代。
- 协议入选后按协议真实语义实现：Server 承载协议控制面，Endpoint 定义业务路由，Scene 定义场景响应；不为业务领域另造与协议平行的运行时抽象。
- In Scope（V1 服务端 Mock）：HTTP/HTTPS、WebSocket、LDAP、RADIUS、SMPP、Diameter、SNMP、CoAP。
- Out of Scope：通用消息基础设施的 Broker/Server Mock（RabbitMQ/AMQP、Kafka 等）与 FTP/SFTP Server Mock——此类设施默认直接使用测试环境基础设施；MQTT Broker 移出默认范围，如出现不可由真实测试基础设施覆盖的 IoT Broker 替代需求，再单独评估。
- 模拟终端/外部系统**主动发起**请求、上报、消费或文件传输的能力（协议客户端模拟）属于后续独立的客户端/终端模拟产品线，不混入服务端 Mock。
- 优先少而精、可端到端 wire 级验证的协议能力，不以协议数量为目标。
- 存量数据处理：协议移除时由版本化迁移级联删除相关配置与运行数据（V4 迁移删除 MQTT Server 及其关联的端点/场景/请求日志/AI 会话与消息/Agent 运行/计划/模板数据），不保留可运行的遗留分支。

## 3 核心概念

### 3.1 资源层级

```mermaid
graph TD
    U[User] -->|创建/加入| W[Workspace]
    W -->|包含| S[Server]
    S -->|包含| EP[Endpoint]
    EP -->|包含| SC[Scene]
```

| 层级 | 概念 | 职责 |
|------|------|------|
| Workspace | 团队工作空间 | 资源隔离和协作的基本单位，包含一组 Server 及其下属资源 |
| Server | 协议服务实例 | 一个真实协议服务实例，负责监听端口、协议栈、连接、会话、心跳、协议控制报文、编解码和基础错误处理 |
| Endpoint | 业务接口 | 一个业务接口或业务信令，负责业务路由、业务输入契约和业务输出契约 |
| Scene | 场景响应 | 一个业务场景，负责匹配条件和响应数据 |

### 3.2 Server 与 Endpoint 边界

Server 必须让客户端相信它是一个真实协议服务。协议维持自身可用所需的能力由 Server 内置处理，不由 Endpoint 配置。Endpoint 只定义业务能力。

| 协议 | Server 内置能力 | Endpoint 定义内容 |
|------|-----------------|-------------------|
| HTTP | 监听、HTTP 编解码、Keep-Alive、TLS、基础 404/405/500 | Method + Path、请求契约、响应契约 |
| SNMP | Agent、UDP 监听、SNMP 编解码、Community/Security、基础 PDU 处理 | GET/GETNEXT/SET 的 OID 业务行为 |
| DIAMETER | Peer、CER/CEA、DWR/DWA、DPR/DPA、连接状态机、事务、AVP 编解码 | Command-Code + Application-Id 的业务信令 |
| CoAP | UDP 监听、CoAP 编解码、Observe 协商 | Method + Path 的业务资源 |
| WebSocket | HTTP 升级握手、Ping/Pong、会话管理 | Path、帧响应和广播 |
| SMPP | ESME 会话、BIND/BIND_RESP（receiver/transmitter/transceiver）、ENQUIRE_LINK、序列号与编解码 | SMPP 命令（PDU Type，业务聚焦 SUBMIT_SM/QUERY_SM）的业务行为与 DELIVER_SM 下发内容 |
| LDAP | TCP 监听、BER 编解码、Bind/Unbind、未 Bind 拒绝业务操作 | 目录操作（Search/Add/Modify/Delete/ModifyDN/Compare）的条目与结果码 |
| RADIUS | UDP 监听、RADIUS 编解码、共享密钥验证 | Access-Request / Accounting-Request 的响应（Accept/Reject/Challenge、Accounting-Response）与属性 |

### 3.3 请求处理流程

```text
真实协议请求进入 Server（ProtocolServer）
-> 判断是否协议控制消息（CONNECT/SUBSCRIBE/CER/DWR 等）
-> 协议控制消息由 Server 内置处理
-> 业务消息归一化为请求字段（协议字段 + pathVariables）
-> 协议原生路由匹配 Endpoint（Method+Path / Topic / OID / Command）
-> 路由未命中 -> 返回协议原生 404/NOOP
-> 路由命中 Endpoint -> 按 responseMode 分支
-> SCENE：SceneSelector 按 priority 降序、id 升序遍历 Scene，对 condition 求值并使用 responsePayload 构造协议响应
-> SCRIPT：由 API 进程内的 ScriptEngineManager 执行 Endpoint 脚本构造协议响应
-> ProtocolServer 编码真实协议响应
-> 返回真实客户端
```

## 4 用户角色与权限

### 4.1 两套角色体系

MockX 使用两套独立的角色体系：平台角色决定平台范围操作权限，Workspace 成员角色决定 Workspace 内业务操作权限。

**平台角色（RBAC）**：角色（Role）是实体而非枚举，用户通过 `User.role` 挂接唯一角色。

- 系统内置角色 `ADMIN` / `USER` 由种子数据播种，标注"系统内置"并锁定（不可删除，ADMIN 权限集不可修改）。
- 支持自定义角色：创建、重命名、删除（被用户引用时拒绝删除）、编辑权限集合；权限以**权限树**为最小单位（域目录 → 页面 → 操作三层，版本化种子数据），页面节点 = 一个页面的读权限且同时是菜单节点，操作节点 = 一个 API 端点（一接口一点），前后端共享同一份权限码定义。
- 角色权限调整后，该角色用户的下一次请求即按新权限拦截，无需重新登录。
- 内置 `ADMIN` 为纯管理角色：仅保留管理运营 + 全平台只读浏览，不含任何业务写权限。内置 `USER` 为默认业务角色，经 OIDC 新登录用户自动挂接。

**Workspace 成员角色**：枚举仅 `EDITOR` / `VIEWER`，记录于 WorkspaceMember 表。

- Owner 不是成员角色的取值：由 Workspace 创建者派生（创建者即 Owner），不占用成员表；每个 Workspace 仅一个 Owner，不可转让。
- ADMIN 不是任何 Workspace 的成员；可只读浏览任意 Workspace，但不能执行任何写操作，包括创建 Workspace。
- USER 通过创建或被邀请加入 Workspace 获得成员身份，在 Workspace 内的操作权限由成员角色 + 所属角色的权限集合共同决定。

### 4.2 角色权限矩阵

一个操作能否执行，由平台角色（权限集合）和 Workspace 成员身份共同决定。下表以系统内置 USER 角色的默认权限集为基准列出规则，自定义角色按其权限集在此基准上裁剪；`-` 表示该角色组合不存在或操作不按此维度控制。

| 操作 | ADMIN | USER + Owner | USER + Editor | USER + Viewer | USER + 非成员 |
|------|-------|--------------|---------------|---------------|---------------|
| 用户管理（创建、编辑、禁用、重置密码） | 可以 | 不可以 | 不可以 | 不可以 | 不可以 |
| 查看用户列表 | 可以 | 不可以 | 不可以 | 不可以 | 不可以 |
| 全平台跨 Workspace 只读浏览 | 可以 | - | - | - | - |
| 创建 Workspace | 不可以 | 可以 | - | - | - |
| 邀请 Workspace 成员 | 不可以 | 可以 | 不可以 | 不可以 | 不可以 |
| 修改成员角色 | 不可以 | 可以 | 不可以 | 不可以 | 不可以 |
| 移除成员 | 不可以 | 可以 | 不可以 | 不可以 | 不可以 |
| 查看 Server / Endpoint / Scene | 可以 | 可以 | 可以 | 可以 | 不可以 |
| 创建 Server | 不可以 | 可以 | 可以 | 不可以 | 不可以 |
| 编辑 Server | 不可以 | 可以 | 可以 | 不可以 | 不可以 |
| 删除 Server | 不可以 | 可以 | 可以 | 不可以 | 不可以 |
| 启动 / 停止 Server | 不可以 | 可以 | 可以 | 不可以 | 不可以 |
| 创建 Endpoint | 不可以 | 可以 | 可以 | 不可以 | 不可以 |
| 编辑 Endpoint | 不可以 | 可以 | 可以 | 不可以 | 不可以 |
| 删除 Endpoint | 不可以 | 可以 | 可以 | 不可以 | 不可以 |
| 创建 Scene | 不可以 | 可以 | 可以 | 不可以 | 不可以 |
| 编辑 Scene | 不可以 | 可以 | 可以 | 不可以 | 不可以 |
| 删除 Scene | 不可以 | 可以 | 可以 | 不可以 | 不可以 |
| 创建对话 | 不可以 | 可以 | 可以 | 可以 | 可以 |
| 上传附件 | 不可以 | 可以 | 可以 | 可以 | 可以 |
| 切换当前 Workspace | 可以 | 可以 | 可以 | 可以 | - |

矩阵说明：

- Owner 由 Workspace 创建者派生，不是 WorkspaceMember 表中的角色取值（成员表仅 EDITOR/VIEWER）。
- 对话和附件归属创建者私有，不随 Workspace 共享；可不关联 Server 独立创建，关联 Server 时要求对该 Server 具备查看权限。
- 自定义角色在内置 USER 权限集基准上裁剪：移除某业务写权限后，即使成员角色为 Owner/Editor 也不可执行对应操作。
- `-` 表示该角色组合不存在（如 USER 必须加入 Workspace 才持有成员角色）或该操作不按 Workspace 成员角色控制。

### 4.4 交叉规则

- 对话（Conversation）和附件（Attachment）保持创建者私有，不随 Workspace 共享。
- 被移除的成员立即失去该 Workspace 的访问权限。
- 用户可属于多个 Workspace，通过顶部切换器选择当前工作上下文。

### 4.5 权限执行机制

权限控制必须在后端和前端同时生效，两层各自独立，互不替代。

后端拦截：

- 每个业务 API 请求必须校验当前用户的平台角色和目标 Workspace 中的成员角色。
- 权限不足时返回 HTTP 403，不执行任何业务逻辑。
- 校验基于后端持有的成员关系，不信任前端传入的任何权限标识。
- 资源访问（Server、Endpoint、Scene）通过资源所属 Workspace 逐级解析成员资格。
- 枚举字典端点（`GET /api/dicts/{enumName}`）只返回封闭枚举的取值集（不含业务数据与租户数据），因此不设功能权限点：任何登录用户渲染筛选下拉都需要它，单设权限点会让自定义角色拿不到筛选取值。

前端屏蔽：

- 无权限的操作入口完全隐藏，不显示禁用态按钮。
- ADMIN 看不到创建 Workspace 入口，看不到全部业务写操作入口。
- Viewer 看不到创建、编辑、删除按钮，看不到启动、停止按钮。
- Editor 看不到成员管理入口。
- 非 Owner 看不到邀请成员、修改成员角色、移除成员入口。
- 前端屏蔽仅用于体验优化，不作为安全边界；即使绕过前端直接调用 API，后端仍拒绝未授权请求。

## 5 用户故事与核心旅程

> 本章回答"用户怎么一步步用成完整流程"。每个故事给出前置、主流程（UI 入口与对应 API 双层）、异常分支与可测验收标准；
> 状态标注当前实现：✅ 已闭环（有自动化测试佐证）· ⚠️ 有断裂点（见 §5.4）· ⬜ 未实现。
> 故事与功能需求（§6）的映射见 §5.5 覆盖矩阵。

### 5.1 用户画像

| 编号 | 画像 | 目标 | 主要旅程 |
|------|------|------|---------|
| P1 测试工程师 | 联调外部依赖的测试人员 | 快速造出真实协议桩，团队复用 | US-01/02/03/05/06/09 |
| P2 后端开发者 | 需要自测的开发者 | 录制/手配依赖服务自测 | US-01/02/04/06/07 |
| P3 管理员 | 平台管理员 | 开账号、管权限、看全平台 | US-10/11/12 |
| P4 AI 辅助用户 | P1/P2 的 AI 减负形态 | 对话生成 Mock 配置 | US-08 |

### 5.2 用户故事总表

| 编号 | 用户故事 | 关联需求 | 状态 |
|------|---------|---------|------|
| US-01 | 作为测试工程师，我要创建协议 Server 并配置 Endpoint/Scene，启动后让被测系统真实调用，以便替代不可用的外部依赖 | F04/F05/F06 | ✅ |
| US-02 | 作为测试工程师，我要按条件（报文字段/路径参数）区分多场景响应，以便用同一接口模拟成功/失败/边界 | F06 | ✅ |
| US-03 | 作为测试工程师，我要从行业模板一键实例化 Server（SMS/OAuth2/Gy 计费等），以便跳过手工配置 | F08 | ✅ |
| US-04 | 作为开发者，我要录制真实服务的请求并转为 Mock 场景，以便从真实流量快速沉淀桩 | F06 | ✅ |
| US-05 | 作为团队 Owner，我要邀请成员为 EDITOR/VIEWER 并共享 Workspace 资源，以便团队共用一套 Mock 配置 | F03 | ✅ |
| US-06 | 作为用户，我要导出/导入/克隆 Server 配置，以便在环境间迁移与复用 | F04 | ✅ |
| US-07 | 作为开发者，我要对 SNMP/CoAP/Diameter/WebSocket/LDAP 等协议做控制面+业务场景 Mock，以便联调非 HTTP 依赖 | F07 | ✅（SNMPv3 ⬜） |
| US-08 | 作为用户，我要通过对话与附件让 AI 生成 Mock 配置计划，确认后一键应用并验证，以便降低配置成本 | F09/F10/F11 | ⚠️ 依赖 LLM/OSS 基础设施 |
| US-09 | 作为用户，我要按服务器/协议/状态/时间筛选请求日志、看 TraceId 与脱敏载荷，以便排障命中失败 | F12 | ⚠️（筛选/详情/TraceId 已闭环；「导出当前页」未实现） |
| US-10 | 作为管理员，我要创建用户、创建/编辑角色并分配权限，以便新同事即刻可用 | F01/F14 | ✅（角色 C/U/D 已于 2026-09-16 RBAC 改造补齐） |
| US-11 | 作为管理员，我要调整角色权限并对所属用户即时生效，以便快速收放权限 | F14 | ✅（同上，已修复） |
| US-12 | 作为管理员，我要禁用用户并让其运行中 Server 自动停止，以便止血违规使用 | F01 | ✅ |
| US-13 | 作为用户，我要管理个人 API Key 以便脚本化调用平台 API | F13 | ✅（V2.22 闭环重造：重命名/同名唯一/吊销终态/死行物理删除/最近使用） |

### 5.3 核心旅程详解

#### US-01 HTTP Mock 全链路（主旅程）
- **前置**：已有账号的普通用户并登录；进入目标 Workspace。
- **主流程**：
  1. 「服务器」→「新建服务器」→ 选协议 HTTP、名称、端口（UI `POST /api/servers`）；
  2. 进入服务器详情 →「新建端点」→ 定义路由 `GET /users/{id}`（`POST /api/servers/{id}/endpoints`）；
  3. 端点详情 →「新建场景」→ 默认场景 `{"status_code":200,"body":{...}}`（`POST /api/endpoints/{id}/scenes`）；
  4. 服务器列表/详情「启动」→ 状态 RUNNING（`POST /api/servers/{id}/start`）；
  5. 被测系统调用 `http://<host>:<port>/users/1` 得到场景响应；
  6. 「请求日志」按服务器筛选，核对命中状态/耗时/TraceId；
  7. 用完「停止/删除」（RUNNING 禁止直接删除 → 先停机）。
- **异常分支**：端口被占 → 创建即 409 显式报错；启动失败 → 状态 ERROR 可重试；请求未命中任何端点 → 日志记 ENDPOINT_MISS。
- **验收**：全链路无第二系统依赖；步骤 5 的响应与场景配置逐字段一致；日志 5 秒内可查。

#### US-02 条件场景与优先级
- **前置**：US-01 的 Endpoint 已存在。
- **主流程**：建多场景并设优先级：VIP 场景（条件 `path_variables.id = 1`，优先级 10）+ 默认场景（优先级 0）；调用 id=1 命中 VIP，其余走默认；请求体字段匹配同理（`payload.*` 条件）。
- **异常分支**：条件重叠按优先级取胜；全部未命中场景 → SCENE_MISS 落日志。
- **验收**：优先级与匹配结果一致；默认场景（空条件）可兜底。

#### US-03 模板实例化
- **主流程**：「模板」页按范围（系统/个人）与协议筛选 → 选模板（如 OAuth2 Provider）→「实例化」→ 生成可启动的 Server（端口可改）→ 启动 → 按模板文档调用。
- **异常分支**：端口冲突提示重填；实例化产物与源模板隔离（改场景不影响模板）。
- **验收**：实例化后无需额外配置即可启动并通过模板声明的核心信令。

#### US-04 录制转 Mock
- **主流程**：端点/对话内「录制请求」→ 开启录制后向真实服务发流量 → 录制条目「录制为 Mock」→ 生成 Scene（请求特征为条件、真实响应为载荷）→ 启动复放。
- **验收**：录制产物可直接命中回放；敏感字段在场景载荷中同样脱敏。

#### US-05 团队协作
- **主流程**：Owner「邀请成员」→ 指定 EDITOR（可改配置）/VIEWER（只读）→ 成员登录切换 Workspace 即见共享资源；Owner 可改成员角色/移除。
- **异常分支**：VIEWER 无任何写入口（前端隐藏 + 后端 403 双层）；被移除成员立即失访。
- **验收**：三种角色的可见/可操作边界与 §4.2 矩阵一致。

#### US-06 导出/导入/克隆
- **主流程**：服务器「导出」得 JSON → 目标环境「导入」还原端点与场景；「克隆」在本环境复制副本。
- **异常分支**：导入同名冲突显式 409（与创建的重名策略一致）；畸形导入拒绝。
- **验收**：删源后导入可完整还原（端点+场景+路由）；克隆件可独立启停。

#### US-07 非 HTTP 协议 Mock
- **主流程**：按协议建 Server → 用对应协议路由编辑器配 Endpoint（SNMP OID、Diameter command_code/AVP、CoAP method/path 等）→ 启动 → 真实协议客户端建链/订阅/BIND → 业务请求按场景应答；协议控制面（Diameter CER/CEA+DWR/DWA、SMPP bind、RADIUS Access 等）由服务端内置承载。
- **异常分支**：CoAP/SNMP 端点须启动前配置（快照语义，见断裂点 GAP-3）；Diameter 字典外 AVP 需显式声明（字典本身为版本化种子、运行时只读，V3.7）。
- **验收**：八协议各自 wire 级真实客户端闭环（自动化覆盖）；控制面由服务端自动应答。

#### US-08 AI 辅助配置（J6）
- **主流程**：「对话」→ 上传文档/图片附件（可选）→ 自然语言描述需求 → AI 出方案（PLAN）→ 用户「执行」（一键切 BUILD 直接落地端点/场景，完成后卡片标注已落地）→ wire 调用验证。
- **异常分支**：run 执行中禁止并发消息/新 run（互斥）；执行中可取消 run；执行失败可重新执行。
- **验收**：计划执行后产物与对话确认内容一致；失败计划可重新执行。
- **⚠️ 断裂点**：全域硬依赖 LLM 网关与 MinIO；上游不可用时对话/附件/计划全灭且无降级提示（见 GAP-2）。

#### US-09 日志排障
- **主流程**：「请求日志」→ 按服务器/协议/状态/时间窗筛选 → 看单条 TraceId、匹配状态、脱敏请求/响应载荷、耗时 → 导出当前页。
- **验收**：敏感字段（password/token 等）落库前递归脱敏；日志写入不阻塞协议线程。

#### US-10 管理员开账号（J1）
- **主流程（期望）**：管理员「用户管理」→ 创建用户 → 分配角色（含权限集合）→ 告知同事登录即用。
- **⚠️ 断裂点（现状）**：创建用户可选既有角色，但**角色本身只能看和改权限，无法创建/编辑/删除**（GAP-1）——新业务角色只能靠内置 Seeder。
- **验收（补齐后）**：不写代码即可完成"建角色→授权→建用户→分配→用户生效登录"全程。

#### US-11 调整角色权限即时生效（J2）
- **主流程**：「角色页」→ 编辑角色权限 → 保存 → 该角色用户的令牌在下次请求即按新权限拦截（无需改密重登）。
- **⚠️ 断裂点**：仅内置角色可改（is_system 锁定语义不清晰），自定义角色不存在（GAP-1 同源）。
- **验收**：权限收窄后用户越权请求 403；ADMIN 角色锁定不可改。

#### US-12 禁用止血
- **主流程**：用户管理 → 禁用 → 该用户立即 401/403，其 RUNNING Server 自动停止。
- **验收**：禁用即时生效；启用后可恢复使用，Server 不自动重启（需手动）。

#### US-13 API Key
- **主流程**：「API keys」页 → 新建（命名必填，同有效名唯一）→ 明文仅创建时展示一次 → 脚本以 Key 调用平台 API → 改名（随时）→ 吊销（终态，立即失效）→ 死行删除（仅已吊销行，从列表移除）。
- **验收**：吊销后脚本调用 401；列表不回显完整密钥；同名创建 409；最近使用列反映脚本调用。

### 5.4 旅程断裂点清单（"用不了"的根源）

| 编号 | 断裂点 | 影响 | 优先级 | 建议 |
|------|--------|------|--------|------|
| ~~GAP-1~~ | ✅ 已修复（2026-09-16 RBAC 改造）：RoleController create/rename/delete + 前端角色管理页 + 引用保护 + 系统角色锁定均已上线 | — | — | — |
| GAP-2 | AI 域硬依赖 LLM 网关与 MinIO：上游不可用时对话/附件/计划全灭，前端仅报内部错误，无健康自检与降级提示 | US-08 体验为"功能坏了"（实为基础设施失联） | **P1** | 启动时/请求时探活 LLM/OSS；不可用时 UI 显式提示"AI 服务未连接"而非 50000；配置缺失时隐藏 AI 入口 |
| GAP-3 | ⚠️ 语义已固化：CoAP/SNMP 端点为启动快照（修改后需重启生效），其余 6 协议支持热加载；残余行动项 = 编辑器对运行中快照协议 Server 显式提示"需重启生效"；彻底热加载作为独立增强立项 | 用户按 HTTP 习惯先启动后配端点 → 配置"不生效"，误判为坏功能 | P2 | 编辑器提示先行；热加载增强另行立项 |
| GAP-4 | SNMPv3（USM 用户/认证加密）未实现 | 需 v3 的网管联调不可用 | P2 | 独立立项 |
| GAP-5 | Agent「上限暂停」（AgentResult.paused）无触发路径 | 超长任务无法暂停续跑 | P2 | 独立立项 |
| ~~GAP-6~~ | ✅ 已修复（2026-10-06）：F03「修改成员角色」此前前后端均缺失——补 WorkspaceController PUT /members/{userId}（OWNER-only，EDITOR/VIEWER 互转）+ 工作区设置弹窗改角色控件 | — | — | — |

### 5.5 故事 × 需求覆盖矩阵

| 需求 | US-01 | US-02 | US-03 | US-04 | US-05 | US-06 | US-07 | US-08 | US-09 | US-10/11 | US-12 | US-13 |
|------|-------|-------|-------|-------|-------|-------|-------|-------|-------|---------|-------|-------|
| F01 用户管理 | | | | | | | | | | ✅ | ✅ | |
| F02 登录与会话 | | | | | | | | | | ✅ | | |
| F03 Workspace | | | | | ✅ | | | | | | | |
| F04 Server | ✅ | | ✅ | | | ✅ | | | | | | |
| F05 Endpoint | ✅ | | | ✅ | | | ✅ | | | | | |
| F06 Scene | | ✅ | | ✅ | | | | ✅ | | | | |
| F07 八协议 | | | | | | | ✅ | | | | | |
| F08 模板 | | | ✅ | | | | | | | | | |
| F09 AI 对话 | | | | | | | | ⚠️ GAP-2 | | | | |
| F10 附件 | | | | | | | | ⚠️ GAP-2 | | | | |
| F11 Mock 计划 | | | | | | | | ⚠️ GAP-2 | | | | |
| F12 日志审计 | | | | | | | | | ⚠️ | | | |
| F13 API Key | | | | | | | | | | | | ✅ |
| F14 角色权限 | | | | | | | | | | ✅ | | |

## 6 功能需求

### F01 用户管理

管理员管理普通用户账号。

- 创建普通用户。
- 编辑用户信息。
- 重置密码。
- 禁用/启用用户。
- 用户列表支持状态筛选和分页。

业务规则：

- 不支持删除用户，仅支持禁用。
- 管理员不能创建其他管理员。
- 用户禁用后，其创建的 Workspace 下运行中的 Server 自动停止。
- 重新启用后，Server 保持停止状态，需要用户手动启动。

### F02 登录与会话

- OIDC 联邦登录（常规用户认证通道）：多用户系统不为终端用户建本地注册入口，新用户经 IdP 登录后由身份映射自动挂接系统内置 USER 角色。
- 本地口令登录：初始管理员与管理员建号用户可经用户名口令登录；管理员建号时设置初始口令并可重置，OIDC 供给账号不设本地口令、不能口令登录；初始管理员口令哈希以 BCrypt 形态经环境变量注入（`MOCKX_ADMIN_PASSWORD_HASH`），改密 = 改 env 重启，不提供 UI 改密入口。
- 会话凭据：浏览器走 HttpOnly Cookie，API 客户端/e2e 走 Bearer；登出时 OIDC 用户联动 IdP 联邦登出。
- 系统不提供本地注册与自助改密通道：

### F03 Workspace 管理

Workspace 是团队协作和资源隔离的基本单位。

- 创建 Workspace：输入名称，创建者自动成为 Owner。
- 查看 Workspace 列表：当前用户创建的和被邀请的 Workspace。
- 切换 Workspace：前端顶部选择当前 Workspace，后续资源操作基于当前 Workspace 上下文。
- 邀请成员：Owner 输入用户名和角色（Editor/Viewer），将已有平台用户加入 Workspace。
- 修改成员角色：Owner 修改已有成员的角色。
- 移除成员：Owner 将成员从 Workspace 移除。

业务规则：

- 每个 Workspace 只有一个 Owner，即创建者。
- Owner 不能通过 API 转让所有权。
- 被移除的成员立即失去该 Workspace 的访问权限。
- 用户可属于多个 Workspace，通过顶部切换器选择当前工作上下文。

### F04 Server 管理

Server 表示真实协议服务实例，归属于 Workspace。

- 创建 Server：选择协议、配置名称、端口、是否启用 TLS。启用 TLS 时需上传 PEM 格式证书和私钥（Base64 编码存储）。
- 启动 Server：真实监听协议端口。
- 停止 Server：释放端口和协议运行资源。
- 编辑 Server：修改名称、Host、端口、协议、TLS 等配置。运行中修改影响运行的配置项时自动重启。
- 删除 Server：运行中删除时先停止，再级联删除 Endpoint 和 Scene、附件记录，以及该 Server 下的 AI 会话、会话消息、Mock 计划、Agent 运行与运行操作记录（否则会话列表会残留无法渲染的孤儿会话）；删除 Workspace 时其下 Server 按同一规则级联删除。
- 查看连接信息：展示协议、Host、Port、示例访问方式。
- 服务状态：已停止、运行中、异常。
- 导出 Server：将 Server 及其 Endpoint/Scene 导出为 JSON。
- 导入 Server：从 JSON 还原（含端点与场景）；同名冲突显式 409，畸形导入拒绝。
- 克隆 Server：在本 Workspace 内复制副本（含端点与场景），可独立启停。

业务规则：

- Server 名称在同一 Workspace 下唯一。
- 端口全局唯一。
- 启动时若端口被占用，启动失败并返回明确错误。
- Owner 和 Editor 可执行全部操作，Viewer 只读。

### F05 Endpoint 管理

Endpoint 表示业务接口或业务信令，归属于 Server 所在的 Workspace。

- 创建 Endpoint：配置业务路由、请求契约、响应契约和响应模式。
- 编辑 Endpoint：修改后热加载到运行中的 Server（配置生效语义见 F07）。
- 删除 Endpoint：级联删除其下 Scene。
- 路由冲突校验：同一 Server 下不允许业务路由冲突。
- 配置热加载：支持热加载协议的 Endpoint 变更无需重启协议服务；CoAP/SNMP 为启动快照，修改后需重启生效。

Endpoint 包含：

- `route`：结构化业务路由配置，由对应协议编辑器校验，数据库以 JSON 存储。
- `requestSchema`：供用户描述业务输入结构的 JSON 契约。
- `responseSchema`：供用户描述业务输出结构的 JSON 契约。
- `responseMode`：`SCENE` 使用下属 Scene 响应；`SCRIPT` 使用 Endpoint 脚本响应。脚本在 API 进程内执行。

### F06 Scene 管理

Scene 表示 Endpoint 下的业务场景。

- 创建 Scene：配置优先级（priority，数值大者优先）、匹配条件和响应数据。
- 编辑 Scene：修改后热加载（配置生效语义见 F07）。
- 删除 Scene。
- 默认 Scene：空匹配条件的 Scene 恒命中；将 priority 置为最低（如负值）即可保证最后兜底。
- 录制转场景：端点/对话内开启录制后采集真实请求/响应，一键转为 Scene（请求特征为条件、真实响应为载荷）；敏感字段在产物中同样脱敏。
- 配置热加载：支持热加载协议的 Scene 变更无需重启协议服务；CoAP/SNMP 为启动快照，修改后需重启生效。

匹配规则：

- `condition` 使用 JSON 对象子集匹配语义。
- 空 `condition` `{}` 表示默认场景，恒命中。
- 对象递归按字段匹配，数组按包含关系匹配，数字按数值比较。
- 操作符求值失败（数值比较类型不符、日期不可解析、正则非法）按「该场景不匹配」落空继续，不中断匹配链、不对调用方返回 500（2026-12-10 修订；实现语义详见 HLD §1.1）。
- 所有协议共用同一套 Scene 匹配语义，无协议自定义 Matcher。
- Scene 按 priority 降序、id 升序匹配；priority 相同（含默认 0）时先创建者优先。
- 同一 Endpoint 下任意请求最多命中一个 Scene。

冲突规则：

- 同一 Endpoint 下 `condition` 归一化后不允许完全相同。

Schema 约束规则：

- Scene 的匹配条件和响应 Body 只能使用 Endpoint 已在 `requestSchema` / `responseSchema` 中声明的字段。
- Scene 不得添加 Endpoint 未定义的字段。
- 后端在创建和更新 Scene 时校验，前端在编辑表单中限制可编辑字段范围。

### F07 八协议真实 Mock

平台必须实现八种协议（HTTP、WebSocket、CoAP、SNMP、DIAMETER、SMPP、LDAP、RADIUS）的真实 Mock 能力。

**配置生效语义**：HTTP/WebSocket/DIAMETER/SMPP/LDAP/RADIUS 支持配置热加载（Endpoint/Scene 变更无需重启）；CoAP/SNMP 为启动快照语义，Endpoint/Scene 变更需重启 Server 生效，UI 必须对运行中的快照协议 Server 显式提示"需重启生效"。

#### HTTP

- 真实监听 HTTP 端口。
- Endpoint 路由：Method + Path。
- Scene 匹配：Query Parameters、Headers、Body。
- 响应：Status Code、Headers、Body。
- 验收：使用 `curl` 可直接访问 MockX 暴露端口并得到配置响应。

#### WebSocket

- 真实 WebSocket Server 能力。
- Server 内置 HTTP 升级握手、Ping/Pong 和连接生命周期管理。
- Endpoint 路由：Path。
- 响应：文本帧、二进制帧或当前 Server 内广播。
- 验收：真实 WebSocket 客户端完成握手、发送帧并收到配置响应。

#### CoAP

- 真实 CoAP Server 能力。
- Server 内置 UDP 监听、CoAP 编解码和 Observe 协商。
- Endpoint 路由：Method + Path。
- Scene 匹配：Method、Path、Query Parameters、Body。
- 响应：CoAP 状态码、Body、可选 Observe 通知。
- 验收：真实 CoAP 客户端可读取资源、更新资源并接收配置响应。

#### SNMP

- 真实 SNMP Agent 能力。
- Server 内置 UDP 监听、SNMP 编解码、Community/Security 基础处理。
- Endpoint 路由：PDU Type + OID。
- Scene 匹配：OID、Community、Value。
- 响应：VarBind Value 或 Error Status。
- V1 支持 GET、GETNEXT、GETBULK、SET。
- 验收：`snmpget`、`snmpwalk`、`snmpset` 可直接访问 MockX Agent。

#### DIAMETER

- 真实 DIAMETER Peer/Server 能力。
- Server 内置 CER/CEA、DWR/DWA、DPR/DPA、连接状态机和事务处理。
- Endpoint 路由：Command-Code + Application-Id。
- Scene 匹配：AVP 子集。
- 响应：Answer Message、Result-Code、AVP 列表。
- 验收：真实 DIAMETER Client 可完成建链并收到业务 Command 的 Answer。

#### SMPP

- 真实 SMPP Server（SMSC 侧）能力。
- Server 内置三种 BIND（receiver/transmitter/transceiver）及 BIND_RESP、ENQUIRE_LINK/ENQUIRE_LINK_RESP 心跳、序列号管理与编解码。
- Endpoint 路由：SMPP 命令（PDU Type），业务聚焦 SUBMIT_SM/QUERY_SM。
- Scene 匹配：System ID、源/目的地址、消息内容子集。
- 响应：SUBMIT_SM_RESP（message_id）、错误状态；支持服务端主动 DELIVER_SM 下发（状态报告/上行短信模拟）。
- 验收：真实 SMPP 客户端完成 bind、enquire_link 后提交 submit_sm，收到 RESP 与可选 DELIVER_SM。

#### LDAP

- 真实 LDAP Server 能力。
- Server 内置 TCP 监听、BER 编解码、Bind/Unbind；未 Bind 的业务操作被拒绝。
- Endpoint 路由：目录操作类型（Search/Add/Modify/Delete/ModifyDN/Compare）。
- Scene 匹配：Base DN、Scope、Filter、属性子集。
- 响应：操作对应的 Response（SearchResultEntry/SearchResultDone 等）与结果码。
- 验收：`ldapsearch`/`ldapadd` 等真实客户端完成 Bind 并获得配置的目录数据/结果码。

#### RADIUS

- 真实 RADIUS Server 能力。
- Server 内置 UDP 监听、RADIUS 编解码与共享密钥验证。
- Endpoint 路由：包类型（Access-Request / Accounting-Request）。
- Scene 匹配：User-Name、NAS-IP、Calling/Called 等属性子集。
- 响应：Access-Accept/Reject/Challenge 或 Accounting-Response 及属性列表。
- 验收：`radtest` 等真实 RADIUS 客户端获得配置的认证/计费应答。

### F08 行业模板（US-03）

模板是预置的完整 Mock 配置包（Server + Endpoint + Scene），归属系统（内置）或个人。

- 模板列表：按范围（系统/个人）与协议筛选，展示协议、场景数、说明。
- 实例化：选择模板生成可启动的 Server，端口可改；产物与源模板隔离，修改产物不影响模板。
- 模板管理：个人/工作区模板可重命名（V2.22）；个人模板可删除；系统模板只读（重命名/删除均拒绝——改=重新沉淀/导入覆盖）。个人模板的详情、导出、实例化和删除仅限所有者；导入同名模板只更新当前用户的个人模板，不覆盖其他用户的模板。
- 验收：实例化产物无需二次配置即可启动，并通过模板声明的核心信令；`Echo API` 为调试样例，不算行业模板。

### F09 AI 对话（US-08）

对话（Conversation）是 AI 辅助配置的载体，归属创建者私有，可关联 Server/Endpoint。

- 对话管理：创建、重命名、归档、搜索、删除。
- 消息：发送自然语言，AI 回复；多轮上下文（近期消息 + 摘要）。
- Agent run：run 携带 mode（`PLAN` / `BUILD`）。PLAN 产出 Mock 计划草稿，工具面 = `get_server_info` + `submit_mock_plan`，不修改任何配置；BUILD 执行指定计划落地配置，工具面 = 端点/场景 CRUD（端点内会话收敛为该端点的场景读写）。run 状态 RUNNING/COMPLETED/CANCELLED/FAILED。
- **Agent 模型原则**：与通用 code agent 的 mode + permission 双层模型不同，MockAgent 域内只有 mode、无 permission——权限边界统一在平台 API 层（会话/计划端点按 CONVERSATION_* 权限守卫），Agent 能力面仅由 mode 裁剪。
- 互斥规则：run 执行中禁止同会话再发消息或再起新 run；执行中（BUILD run RUNNING）可取消 run；非 RUNNING 取消返回 404。
- 验收：方案在对话中可见、可执行；执行中输入被禁用且有明确提示。

### F10 附件管理（US-08）

附件归属创建者私有，供 AI 对话引用。

- 上传：multipart 上传至 MinIO（S3 兼容），单文件 ≤ 20MB；支持文本/图片/PDF（能力随 LLM `input` 声明）。
- 解析状态机：PENDING → PARSING → READY / FAILED；FAILED 保留原因可重试。
- 视觉：包含 image 能力时支持图片对话（`image_url` 契约）。
- 验收：混合 multipart（文本+图片+PDF）可一次发送；状态机不可跳变；缺失 file part 返回 400/40000。

### F11 Mock 计划（US-08）

计划（Mock Plan）是 AI 生成的方案文档，**不持有状态机**；执行进度由其关联的 BUILD run 派生。

- 执行：用户点「执行」= 以该计划为指令启动 BUILD run（`POST .../mock-plans/{planId}/execute`），直接落地端点/场景；run 互斥规则同 F09，执行中取消走 run 取消。
- 展示状态（派生，仅用于 UI）：待执行（无 run 或上次取消）→ 执行中（run RUNNING）→ 已落地（run COMPLETED）/ 失败（run FAILED，可重新执行）。
- 留痕：未执行的计划不作废，保留在对话中；新一轮计划生成后，最新计划自然替代（latest 语义）。
- 校验：validate 随时可调，返回计划与现状的差异与合法性结论。
- 验收：执行产物 wire 可验证；validate 不 500；失败可重新执行。

### F12 请求日志与审计（US-09）

- 请求日志：协议请求异步落库，记录 TraceId、Server/Endpoint/Scene、协议、请求/响应载荷、匹配状态（MATCHED/ENDPOINT_MISS/SCENE_MISS/ERROR）、耗时、serverAvailable。
- 脱敏：敏感字段（password/token/secret 等）落库前递归脱敏；日志写入不阻塞协议请求线程。
- 筛选：按服务器/协议/状态/时间窗/TraceId 筛选，分页；导出当前页待实现（见 US-09 状态）。
- 审计（V35 终稿）：写操作经 @Audited 端点注解+切面捕获（成功才审），行=谁·何时·事件·输入·输出；载荷脱敏+32KB 封顶；用户面「我的操作」+详情下钻；管理台全平台检索（操作人/事件关键字/时间范围）。
- 验收：响应体不含任何敏感明文；筛选条件组合结果与真实流量对账一致。

### F13 API Key（US-13，V2.22 闭环重造）

- 生成：用户可创建个人 API Key，名称必填（1-64 字符），同用户有效密钥域内同名唯一（已吊销不占名）；明文仅创建时展示一次。
- 使用：以 `X-API-Key` 请求头调用平台 API（登录等匿名端点除外），认证后权限等同本人（要求账号处于启用状态）；Workspace 上下文仍由 `X-Workspace-Id` 决定；每次鉴权命中记录「最近使用」（节流落库）。
- 重命名：随时改名（仅有效密钥；已吊销为终态不可变）。
- 吊销：安全终态（`POST /api/api-keys/{id}/revoke`），立即失效且不可重新启用（泄露处置通道，复活即失效）；吊销后记录保留可溯源。
- 删除：物理删除仅限已吊销行（`DELETE /api/api-keys/{id}`），从列表移除不可恢复；有效密钥须先吊销再删（防误删留痕）。
- 验收：吊销后调用 401；列表不回显完整密钥；同名创建 409；已吊销行重命名 409；有效行物理删除 409；最近使用列反映脚本调用。

### F14 角色与权限管理（US-10/US-11）

角色（Role）是平台权限的载体，内置 ADMIN/USER 为系统角色。

- 角色列表：展示名称、描述、是否系统内置、权限集合、关联用户数。
- 创建角色：名称唯一，勾选权限集合（权限树节点，每操作点 = 一个 API 端点，页面节点 = 一个 UI 入口）。
- 编辑角色：重命名、修改描述、调整权限集合；系统内置角色的权限集锁定不可改。
- 删除角色：被用户引用时拒绝删除；系统内置角色不可删除。
- 分配：创建/编辑用户时挂接角色；角色权限变更对该角色全部用户即时生效（下次请求按新权限拦截，无需重新登录）。
- 验收：不写代码完成"建角色→授权→建用户→分配→用户生效登录"全程；权限收窄后用户越权请求 403；ADMIN 系统角色锁定不可改/不可删。

### F15 自助注册（平台设计 D2）

- 准入：开放注册+可配置开关。开关运行时值以 system_settings（registration.enabled）为准，无行回落初始缺省（mockx.app.registration-enabled，env 可覆盖初始缺省）；管理台「设置」页治理，SUPER/OPS 可写、AUDITOR 只读，写动作审计 SETTINGS_UPDATE。
- 流程：注册即登录——提交用户名（3-64，全局唯一）+密码（6-64，≤72 UTF-8 字节）+昵称（选填，缺省用户名）→ 创建 USER/ENABLED 账号 → 同事务创建个人工作区（初始名 default，天然成为该用户缺省工作区，可在工作区设置改名）→ 审计 REGISTER → 下发会话令牌与导航，直达业务面。
- 边界：不做注册审批态、不做邮箱验证；关闭开关后注册端点返回 403/109006，已有账号不受影响。
- 验收：注册→me→个人工作区在场→建服务器开箱可用；重名 409/109002；密码过短 400；关闭开关 403/109006。

### F16 系统设置（平台设计 D2）

- 形态：管理台第六条目「设置」；键值表 system_settings（key varchar(64) 唯一/value varchar(32)/updated_by/updated_at）承载运行时可变配置；首个键 registration.enabled。
- 语义：单一事实源=DB 行；无行回落 mockx.app.* 初始缺省（yml/env）；管理台 PUT 写行并审计。
- 权限：GET 任一管理角色；PUT 仅 SUPER/OPS（后端守卫+前端只读态双层）。
- 验收：AUDITOR PUT 403；USER 令牌 401/403；写入后 GET 反映新值。

### F17 MCP Server（平台设计 D2 入册；2026-12-19 实现）

- 形态：mockx 作为 MCP server（Streamable HTTP，路径 /mcp，Spring AI MCP server webmvc starter），供开发者 AI 客户端（Claude Code、Cursor 等）接入。
- 鉴权：复用 X-API-Key 认证链，工具调用以属主用户身份执行，Service 层权限守卫原样生效；匿名请求 401；/mcp 在业务安全链内 authenticated。
- 工具面（13，V2.39）：create_server / list_servers / delete_server / add_endpoint（HTTP 快捷形态与非 HTTP 协议原生直传二选一互斥，响应参数自动落默认场景）/ list_endpoints / create_scene / list_scenes / update_scene / delete_scene / query_request_logs / start_server / stop_server / generate_mock（服务内建会话走 PLAN 模式真实 LLM 生成方案→校验→落地）；工作区上下文可显式传参，缺省解析本人缺省工作区。工具形态按 system_settings.mcp.tool_surface 全局切换：fine_grained=CRUD+生命周期+只读，delegate=generate_mock+只读；只读四件（list_servers/list_endpoints/list_scenes/query_request_logs）两形态共用。
- 验收：initialize/tools/list 九工具、全链路 CRUD、generate_mock 真实 LLM 往返、匿名 401（e2e api/test_mcp.py 三用例）。

### F18 管理台运营治理（M2 起已实现，本版补录入册）

- 平台统计：/admin-api/stats 聚合（用户/工作区/服务器/端点/今日请求/运行中/已停止），管理台仪表盘展示；扩充指标（趋势/协议分布/端口池容量）见 HLD 待办。
- 用户治理：分页检索（关键词）、创建（默认 USER）、资料与角色变更（四值合法域、禁自改、末位 SUPER 保护）、启用/禁用（禁用联动停其全部运行中服务）、重置密码。
- 工作区监管（保留，V2.21 勘误恢复）：全平台分页（归属人/成员数/服务数）、成员只读列表（含 OWNER）、级联删除（审计 WORKSPACE_DELETE）、按目标用户转移（目标须 ENABLED，审计 WORKSPACE_TRANSFER）。
- 公告管理：已退役（UI-DESIGN V1.0 裁决 7——公司群触达已覆盖，公告不提供平台级广播价值，全链路删除）。
- 平台审计检索：操作人/事件关键字/时间范围分页检索（无工作区维度，2026-12-23 裁决）。
- 边界：管理台为治理聚合视角，不提供业务内容（服务器/端点/对话/场景）镜像视图。

## 7 数据需求

核心实体：

| 实体 | 关键字段 | 说明 |
|------|---------|------|
| User | 用户名、密码、姓名、角色（→Role）、状态 | 管理员仅由系统初始化创建 |
| Role | 名称（唯一）、描述、is_system、权限集合（M2M） | RBAC 载体；内置 ADMIN/USER 系统角色锁定 |
| Permission | 权限码（权限树节点，版本化种子数据） | 页面节点 = 一个 UI 入口，操作节点 = 一个 API 端点，前后端共享 |
| Workspace | 名称、创建者（userId） | 资源隔离和团队协作的基本单位；创建者即 Owner |
| WorkspaceMember | Workspace、用户、角色（EDITOR/VIEWER 枚举） | 仅记录被邀请成员；Owner 由创建者派生，不入成员表 |
| Server | Workspace、名称、协议、Host、端口、TLS（证书/私钥 PEM）、状态、创建者 | 真实协议服务实例 |
| Endpoint | Server、名称、业务路由（route JSON）、路由指纹、请求/响应契约、响应模式（SCENE/SCRIPT） | 业务接口或业务信令 |
| Scene | Endpoint、名称、优先级（priority）、匹配条件、匹配指纹、响应数据 | 业务场景；按 priority 降序、id 升序匹配 |
| Template | 名称、协议、归属（系统/个人）、配置族（Server/Endpoint/Scene 模板） | 行业模板，可实例化为 Server |
| Conversation | 用户（归属）、可选关联 Server、状态 | AI 对话，创建者私有 |
| ConversationMessage | 会话、角色、内容 | 对话消息 |
| Attachment | 用户、可选关联 Server/会话/消息、对象键、解析状态 | 附件，创建者私有；PENDING→PARSING→READY/FAILED |
| AgentRun | 会话、用户、Server、MockPlan、状态、进度、错误 | AI 执行记录；RUNNING/COMPLETED/CANCELLED/FAILED |
| AgentRunOperation | AgentRun、序号、工具、参数、结果、状态 | Agent 工具调用留痕 |
| MockPlan | 用户、Server、计划 JSON、校验结果 | AI 方案文档，无状态字段；执行进度由关联 BUILD run 派生 |
| RequestLog | Workspace、TraceId、Server、Endpoint、Scene、协议、请求/响应 Payload、状态、耗时 | 业务请求追踪记录 |
| AuditLog | 动作、用户、Workspace、时间、详情 | 平台操作审计 |
| ApiKey | 用户、keyHash、keyPrefix、名称、active | 明文仅创建时展示一次；吊销为软删 |

## 8 非功能需求

| 类型 | 要求 |
|------|------|
| 性能 | Mock 服务请求响应时间 P95 <= 50ms（不含网络延迟）；支持热加载协议的配置修改 5 秒内生效（CoAP/SNMP 需重启生效） |
| 可用性 | 平台可用性 >= 99%；Mock 服务可用性 >= 99.5% |
| 安全 | 用户密码 BCrypt 加密存储（明文 6–64 字符且 ≤72 UTF-8 字节，字符档与字节档独立校验——多字节明文按字节判，哈希 60 字符入库）；平台管理 API 使用 JWT 鉴权；Workspace 数据按成员资格隔离 |
| 兼容性 | 浏览器：Chrome、Edge、Firefox 最新版本；服务端：Linux 主流发行版；数据库：MySQL 5.7+ / 8.0 |

## 9 风险与应对

| 风险项 | 影响 | 应对策略 |
|------|------|---------|
| 八协议真实 Mock 实现复杂 | 开发周期和测试成本增加 | 每个协议严格限定最小真实闭环能力 |
| 协议控制能力和业务 Endpoint 混淆 | 用户配置复杂，真实度下降 | 文档和实现强制区分 Server 协议能力与 Endpoint 业务能力 |
| DIAMETER 业务字典差异大 | 不同项目 AVP 定义不一致 | V1 支持通用 AVP 配置，业务字典作为后续增强 |
| Workspace 成员权限误操作 | Viewer 误获写权限或 Editor 越权 | 后端按 Workspace 成员资格逐请求校验，前端按角色屏蔽操作入口 |

## 10 上线标准

### 10.1 平台与 Workspace

- [ ] 管理员登录、登出、会话过期处理正常。
- [ ] 初始管理员账号按 env 哈希幂等播种（缺失且未配置时拒绝启动）；改密走 env 重启，无 UI 改密入口。
- [ ] OIDC 联邦登录、登出（含联邦登出）正常；本地注册/改密通道已移除，匿名建号请求被拒。
- [ ] 用户管理创建、编辑、禁用、启用正常。
- [ ] 禁用用户后，其 Workspace 下运行中的 Server 自动停止。
- [ ] 用户可创建 Workspace，创建者自动成为 Owner。
- [ ] Owner 可邀请已有用户加入 Workspace，指定 Editor 或 Viewer 角色。
- [ ] 用户可在多个 Workspace 之间切换。

### 10.2 权限拦截与前端屏蔽

- [ ] ADMIN 调用创建 Workspace API 返回 403。
- [ ] ADMIN 调用创建 Server / Endpoint / Scene API 返回 403。
- [ ] ADMIN 调用启动/停止 Server API 返回 403。
- [ ] ADMIN 调用邀请成员 API 返回 403。
- [ ] Viewer 调用创建 Server API 返回 403。
- [ ] Viewer 调用编辑 Server API 返回 403。
- [ ] Viewer 调用删除 Server API 返回 403。
- [ ] Viewer 调用启动/停止 Server API 返回 403。
- [ ] Viewer 调用创建/编辑/删除 Endpoint API 返回 403。
- [ ] Viewer 调用创建/编辑/删除 Scene API 返回 403。
- [ ] Editor 调用邀请成员 API 返回 403。
- [ ] 非 Owner 调用邀请成员 API 返回 403。
- [ ] 非成员访问该 Workspace 下任意资源 API 返回 403。
- [ ] 前端 ADMIN 界面不显示创建 Workspace 入口。
- [ ] 前端 ADMIN 界面不显示业务写操作入口。
- [ ] 前端 Viewer 界面不显示创建、编辑、删除、启停按钮。
- [ ] 前端 Editor 界面不显示成员管理入口。
- [ ] 前端非 Owner 界面不显示邀请成员入口。
- [ ] 绕过前端直接调用受保护 API，后端仍拒绝未授权请求。

### 10.3 资源管理

- [ ] Server 名称同 Workspace 下唯一校验正常。
- [ ] 端口全局唯一校验正常。
- [ ] 端口被占用时启动失败并返回明确错误。
- [ ] 运行中 Server 修改影响运行的配置项后自动重启。
- [ ] 删除运行中 Server 自动停止后删除。
- [ ] Endpoint 路由冲突校验正常。
- [ ] Scene 默认场景恒命中。
- [ ] Scene 匹配条件归一化后唯一校验正常。
- [ ] Scene 按 priority 降序、id 升序匹配。
- [ ] Scene 字段受 Endpoint Schema 约束，未定义字段被拒绝。
- [ ] 支持热加载的协议（HTTP/WebSocket/DIAMETER/SMPP/LDAP/RADIUS）Endpoint/Scene 修改无需重启即生效；CoAP/SNMP 重启后生效。

### 10.4 八协议真实 Mock

- [ ] HTTP：`curl` 可请求 MockX HTTP 端口并按 Scene 返回响应。
- [ ] WebSocket：真实客户端可完成握手、发送帧并收到配置响应；不同 Server 的广播不串扰。
- [ ] CoAP：真实 CoAP 客户端可读取资源、更新资源，并接收配置响应。
- [ ] SNMP：`snmpget`、`snmpwalk`、`snmpset` 可访问 MockX Agent 并得到配置响应。
- [ ] DIAMETER：真实 DIAMETER Client 可完成 CER/CEA、DWR/DWA，并收到业务 Command 的 Answer。
- [ ] SMPP：真实 SMPP 客户端可完成 bind、enquire_link，提交 submit_sm 收到 RESP 及可选 DELIVER_SM。
- [ ] LDAP：真实 LDAP 客户端（如 `ldapsearch`）完成 Bind 并获得配置的目录数据/结果码。
- [ ] RADIUS：真实 RADIUS 客户端（如 `radtest`）获得配置的 Access-Accept/Reject 或 Accounting 应答。

### 10.5 内置行业模板

- [ ] HTTP：SMS 短信平台、3A 认证授权计费、OAuth2/OIDC Provider、GBA BSF Bootstrapping、GAT1400 视图库可实例化并启动。
- [ ] Diameter：DRA 双信令认证、Gy 在线计费可实例化并启动。
- [ ] SNMP：网络设备模板可通过 `GET`、`GETNEXT` 或 `GETBULK` 读取预置 OID。
- [ ] CoAP：传感器模板可读取温度、更新采样配置并执行执行器控制。
