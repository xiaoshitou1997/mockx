# MockX 高层设计（HLD）

> 面向开发/维护者。产品语义（定位、用户故事、权限矩阵）见 [docs/PRD.md](PRD.md)；启动与运行见 [README.md](../README.md)；测试套件见 [e2e/mockx_full_suite/README.md](../e2e/mockx_full_suite/README.md)。

## 修订记录

- V2.21（2026-12-12）：**admin 详情页单点失败修复（批次 D 挂账收口）**。①RBAC 读面补齐：ADMIN（纯管理角色，2026-09-20 裁决「运营管理 + 业务配置只读浏览」）此前有 `server:detail` 能开详情页，却缺 `endpoint:page`/`scene:page`——页内嵌端点/场景列表 403，`Promise.all` 单点失败拖垮整页（admin 访问他人工作区实证）。迁移 V21 补两个只读码，写权限仍不授予（集成测试回归 admin 读 200 / 写 403）；②详情页分区降级：ServerDetail/EndpointDetail 的 `Promise.all` 改单块 `.catch(() => null)`——仅服务器/端点本体失败才整页报错，端点或场景列表失败只置分区旗标、渲染 info Alert（i18n 双语），指标/健康/连接分区静默降级不渲染。
- V2.20（2026-12-12）：**挂账批次 D 收口（功能形态还原，pro order/invoice/user-new 实测对照）**。①列表筛选 Tabs+徽标——`FilterTabs` 共享组件（Tabs 42 + 状态色 soft 计数徽标、选中墨色实底，pro order-list 实测形态）落请求日志/用户/服务器三列表；状态维度从下拉改 Tabs，计数来自新增 stats 端点（`GET /api/request-logs/stats`、`/api/users/stats`、`/api/servers/stats`，与列表同筛选条件去掉状态维度逐状态分组计数，权限沿用列表权限）；审计页无状态维度，Tabs 形态不适用（诚实挂账不硬套）。②日期区间选择器——请求日志起止时间由原生 datetime-local 换 MUI X `DateTimePicker`（v8，适配 MUI 6；dayjs 本地化 zh-CN），URL 同步与 Instant 转换语义不变。③场景试匹配 dry-run——`POST /api/endpoints/{endpointId}/scenes/dry-run`（读权限 `scene:page`），复用运行态同一匹配语义（`SceneResolver` 优先级降序、创建顺序）与同形状样例负载（method/path/headers/query_params/body），只读不落请求日志；端点详情页「试匹配」对话框（JSON 样例 + 命中结果反馈）。④端点 curl 样例复制（端点详情头部，HTTP 协议）、服务器卡片/表格拨测地址复制（协议感知 scheme）。⑤场景对话框草稿保护——与端点对话框同款 `useFormDraft`（仅新建启用、恢复提示、关闭确认）；修正端点对话框 `isNew` 语义（`!v.id`，原 `!value` 判定使草稿在唯一调用方下永不生效）。⑥服务器详情 invoice 式单长卡（pro invoice-detail 单长卡分区实测：单卡内 hero/连接与归属双栏信息区/指标条/端点明细表分节，`.invoice-card` + 分节类；health/管理面板保留独立卡）。⑦新建用户动线改页面 `/users/new`（pro user/new 左右双卡 337/699：左卡账号凭证、右卡资料与角色+右下主操作），编辑保留对话框（纯编辑化）。e2e 同步：users 状态筛选断言改 Tabs 形态；集成测试补 dry-run（优先级/未命中）与三 stats 用例。
- V2.10（2026-12-09）：个人模板读取按所有者校验，同名导入限定当前用户。
- V2.11（2026-12-09 夜间）：minimals 还原批次 A/B（56px 字段、⌘K 搜索、Barlow 标题、soft 徽标、分页圆码、筛选叠加 Clear）；SSO 依赖落位 Logto 独立栈 + TLS 网关（§4）；mock 运行时端口段对栈外发布（§4）；登记 `template:list:create` 孤儿权限（§3）。
- V2.12（2026-12-10）：图表体系专项——`components/chart` 唯一入口 + `useChart` 基线 + tooltip 皮肤，仪表盘按 minimals 版式重排（环形图与堆叠柱图同排），主题补业务阴影/中性面令牌与 h4–h6 响应式排版档（§5、§6.10）；控件档位定为「56 主档 + 40 密集档」（§6.1）。
- V2.13（2026-12-11）：业务页差距快改——h1–h3 响应式排版阶梯（开源版 typography 源码，基准值与付费版实测一致，§5）；移除 DM Sans 死字体包（标题 Barlow + 正文 Public Sans 双栈定稿）；详情页指标条统一仪表盘指标卡字档（`metricValueSx` 共用）；对话 composer 窄屏整组换行不挤压按钮文字。排版档机检同步（门禁 TYPO_SCALE 增 h1–h3）。
- V2.14（2026-12-11）：密码三口径定案——`@Size` 字符档（6–64）+ `@Utf8ByteSize` 字节档（≤72，bcrypt 输入硬上限）独立校验（§3 创建/重置用户）；超字节明文此前能过字符校验但在编码阶段 500（2026-12-11 实证），修复后为 400 校验错 + i18n + 前端同口径提示；登录路径对超长输入天然安全（matches 不抛）。三口径审计规则（前端/API=明文语义上限，DB=变换后上限）入实体审计清单。
- V2.15（2026-12-11）：逐页走查批次 6a——**面板外观档**统一为「圆角 16 / 无边框 / card 软阴影」（list-card、keys 三面板、audit 表格容器、服务器空态退役虚线框、日志流、无权限面板）；**表格体行 77px**（主题写死 69 → 77，py 20）；**Tabs 42px**（section-tabs 48 → 42，pro 实测值，字重分层回主题 500/600）；模板卡脚动作统一 36 档（去拉伸与 40 硬宽）；keys 页 Alert 软色。门禁新增 `TestBatch6Surface`（常量 + 全路由顶层卡片外观档 + 表格行高），一致性门禁档位表补 42（Tabs 档）。走查证据与 pro 对照存 `mockx-tmp/reports/walkthrough-batch6/`；分页形态与 375/暗色深查、全实体三口径审计、pro 列表页补采在批次 6 后续。
- V2.16（2026-12-11）：**全实体三口径审计收口 + 测试栈去 H2**。三口径：建改 DTO 补齐 `@Size`（server name 128 / description 2000 / host 255 / tags ≤32 个且单个 ≤64；endpoint name 128 / scriptLanguage 64；scene name 128；conversation title 128；attachment name 128 / contentType 255；workspace 成员与转让 username 64；role description 255），i18n 双语词条随批；模板导入载体 `ServerTemplate` name 100 → 128 对齐实体列宽、解除 description 500 死限（实体列为 text，导出→导入回环不得被载体限死）；`EndpointTemplate`/`SceneTemplate` 补约束并挂 `@Valid` 使级联生效；前端 maxLength 全量对齐 9 处表单 + 标签前端守卫（超 64 字符或 33 个即禁用保存，双层实现）；实体侧核验无漂移——text 背书字段全部经 `@JdbcTypeCode(Types.LONGVARCHAR)` → PG 方言 text 定制，与 Flyway V1 一致，无需动 DDL。测试栈：仓储切片与系统测试全部迁 Testcontainers `postgres:17-alpine`（per-class 隔离容器，无 Docker 宿主 `disabledWithoutDocker` 跳过），删除 h2 依赖与 `MODE=MySQL` 测试配置；修复 `ServerSchemaPostgresIntegrationTest` 容器从未接线数据源的潜伏缺陷（无 Docker 时被 skip 掩盖）；WSL Docker 经 SSH TCP 隧道 + `TESTCONTAINERS_HOST_OVERRIDE` 接入 Testcontainers（本地真 PG 全量 519 用例通过）。超长入参回归用例落 `e2e/mockx_full_suite/api/test_field_limits.py`。
- V2.17（2026-12-12）：**控件状态矩阵走查开卷 · 文本框行收口**——pro `/dashboard/user/new` 与 amplify 登录页四态实测（空/悬停/聚焦/有值）暴露全站聚焦反馈偏差：MUI 默认聚焦为**主绿**（label 与边框），pro 实测为**深文本色 + 600 字重 + 边框 2px**、无聚焦光环；resting label 为 15px 灰 500（MockX 原为 16px）。主题层新增 `MuiInputLabel` 覆写（resting 15px/grey-500，聚焦或有值转 text.primary + 600）、聚焦边框转 text.primary、移除聚焦光环；登录页 label 覆写为灰 600 字重（amplify 专属档）。数值逐项对齐（六行采样见 `mockx-tmp/reports/form-state-matrix/`）；该维度后续按控件逐行扫（下拉/开关/复选/日期）+ 页面交互性（悬停/按压/过渡/焦点管理）展开。
- V2.18（2026-12-12）：**状态矩阵 · 下拉 Select 行收口**——pro `/dashboard/user/list` 四态 + 菜单实测：①全局输入字号 15px（文本框输入与 Select 触发器一致，MockX 原为 MUI 默认 16px），落 `MuiInputBase` 根档；②菜单几何 paper 圆角 10 / 内边距 4px / list 归零（原 1.25 圆角遗迹 + 内缩 8 在 list 上）；③菜单项 40 档、圆角 6、padding `6px 8px`（原 34/0.75/左 8 的密集形态）；④**选中项 = 灰 500@16%，非主绿**（MUI 6 基线默认主绿 20%——min-height 归零与选中色两处基线需双类选择器压过，主题注释已记）；⑤分页行数菜单 dense 34 档保留（`.MuiTablePagination-menuItem` 作用域）。复测六项逐值一致；残留 0.5px 触发器垂直 padding 差异（MUI 16.5 vs pro 16，视觉不可分辨，挂账）。
- V2.19（2026-12-12）：**状态矩阵 · 其余行全部扫毕**。错误/禁用/必填：错误态三处全 #FF5630 + 边框 1px + helper 12px 逐值一致；双侧均无必填星号（语义一致）；修复禁用态 label 回归（上批 filled 深色规则未排除 `Mui-disabled` → 现恢复 text.disabled 灰）。交互性：**行悬停灰 500@8% 全站补齐**（原 `.MuiTableRow-hover:hover` 因全站无 hover prop 永不生效，改无条件 hover）；**按钮键盘焦点环 2px 深色补齐**（原 focusVisible outline 宽 0——可达性缺陷，pro 保留可见焦点环）。开关/复选/单选：pro 无落点（设置抽屉按钮化、todo/kanban/mail 无实例），MockX 现行值 = MUI 默认 + minimals 灰阶复核一致，不动。日期输入：mockx 原生 datetime-local vs pro MUI DatePicker，差距归挂账批次 D。挂账微差：按钮过渡缓动（ease vs pro cubic-bezier）。

## 1. 总体架构

### 1.1 分层模型

| 层 | 概念 | 职责 |
|----|------|------|
| 协议服务层 | **Server** | 一个真实的协议服务实例：监听端口、协议栈、连接/会话/心跳、控制报文、编解码、基础错误处理 |
| 业务定义层 | **Endpoint** | 一个业务接口 / 信令：定义业务路由、输入输出契约和响应模式（`SCENE` / `SCRIPT`） |
| 场景响应层 | **Scene** | Endpoint 下的一个业务场景：定义匹配条件 `condition` 与响应数据 `responsePayload`；空条件可作为默认场景 |

请求处理流程：`协议控制面（内置）→ 命中 Endpoint（业务路由）→ 按响应模式执行 Scene 匹配或 API 进程内脚本 → 构造并回写协议响应`。脚本由 API 进程通过 `ScriptEngineManager` 执行，不存在独立 Worker。

**条件求值语义（2026-12-10 修订）**：操作符求值失败——数值比较类型不符、日期不可解析、正则非法——一律按「该场景不匹配」落空继续（告警日志暴露配置问题），不中断匹配链、不对 wire 请求返回 500；`doesNotMatch` 的非法正则同样条件不成立，不得当作取反放行。

业务请求异步写入 `request_logs`，记录 `traceId`、资源 ID、协议、`requestPayload`、`responsePayload`、匹配状态和耗时。敏感字段在落库前递归脱敏，日志写入不会阻塞协议请求线程。

### 1.2 模块结构

```
mockx
├── mockx-common             横切骨架库（必建）：统一包络 Result / 全局异常处理器 / 错误码契约
│                        (ErrorCode 接口 + CommonErrorCodeEnum + ServiceException) / 国际化装配
├── mockx-service            可运行后端入口（唯一含 main），依赖 mockx-common：
│                        common(util / enums / exception / Json / MatchUtils / PathPattern)
│                        protocol(ProtocolServer SPI / EndpointRegistry / SceneSelector / 8 协议服务)
│                        platform(entity / repository / service / controller / security)
│                        boot(MockxApplication / CoreBeanConfig / AdminInitializer)
├── mockx-web            React 18 + Vite + MUI 管理前端
└── e2e                  Python 全量测试套件（API + UI + 一致性门禁）
```

### 1.3 技术栈

- 后端：Java 21、Spring Boot 4.0、Spring Framework 7、Spring Data JPA、Spring Security + JWT + BCrypt、Netty
- 协议栈：Netty（HTTP / DIAMETER / WEBSOCKET / SMPP / LDAP / RADIUS）、SNMP4J（SNMP）、Eclipse Californium（COAP）；Diameter 自研编解码，内置 CER/CEA、DWR/DWA、DPR/DPA 状态机与 AVP 字典
- 前端：React 18、Vite、TypeScript、MUI 6、react-router 6
- 基础设施：PostgreSQL、Redis（token 黑名单 / Server 缓存）、MinIO（S3 兼容附件）、LLM 网关（OpenAI 兼容）

## 2. 领域模型与数据隔离

- **三级资源**：Server → Endpoint → Scene，全部归属 Workspace；模板可实例化为 Server。个人模板的详情、导出、实例化和删除在服务层校验所有者；导入按名称、USER 范围及当前用户查找已有模板。
- **多租户工作区**：非 admin 用户所有数据按 `X-Workspace-Id` 头隔离；admin 跨工作区只读。
- **配置生效语义**：HTTP/WebSocket/DIAMETER/SMPP/LDAP/RADIUS 支持配置热加载；CoAP/SNMP 为启动快照，Endpoint/Scene 变更需重启生效（UI 显式提示，见 PRD F07）。
- **用户 / 角色**：**权限树**（`permissions` 表，版本化种子数据，见 `V11__seed_permissions_and_roles.sql`）是核心——三层结构「域目录 → 页面 → 操作」：页面节点 = 一个页面的读权限且**同时是菜单节点**（前端导航由后端下发，不再另立菜单树），操作节点 = 一个写操作（一接口一点）；权限码形如 `server:detail:update`，前后端共用同一标识，后端入口层统一 `@PreAuthorize("hasAuthority('…')")`、前端 `can('…')`；授权判定为**精确匹配**，不递归祖先节点。原先的 `Permission` 枚举已下线（权限点改为种子数据，不再由代码枚举维护）。角色是实体（`roles` 表，`User.role` 字符串挂接），ADMIN / USER 为系统内置（`V11` 迁移播种，锁定），自定义角色支持 CRUD（删除/改名有引用保护，防止存量用户 role 悬空）；权限变更对角色用户下次请求即时生效。Workspace 成员角色枚举仅 EDITOR / VIEWER，Owner 由 `Workspace.creator` 派生、不入成员表。
- **认证与会话**：浏览器凭据为 HttpOnly 会话 Cookie（`mockx_session`，SameSite=Lax，token 不落前端存储）；OIDC 登录经一次性码（60s 单次）交换 Cookie，登出联动 IdP `end_session_endpoint` 联邦登出；API 客户端/e2e 走 `Authorization: Bearer` 双通道，与 Cookie 同一 JWT 黑名单校验。**多用户认证走 OIDC 联邦登录**：本地口令登录面向初始管理员与管理员建号用户（管理员建号时设初始口令、可重置；OIDC 供给账号无本地口令，不能口令登录；初始管理员口令以 BCrypt 哈希 `MOCKX_ADMIN_PASSWORD_HASH` 注入，改密 = 改 env 重启，无 UI 改密入口）；登录失败统一 `COMMON_LOGIN_FAILED` 不区分「用户不存在」与「密码错误」，过期凭据按 `COMMON_SESSION_EXPIRED` 区分映射；写端点 CSRF 防护为 Origin 同源守卫过滤器 + SameSite=Lax 双层（非浏览器请求无 Origin 头自然放行）；JWT 密钥与管理员哈希全部经环境变量注入，缺失即拒绝启动；CORS 仅显式白名单放行。
- **错误码契约**：统一包络 `Result<T>`（record：`code`/`message`/`data`）——`code` 为六位数字 int（高三位业务域、低三位域内序号），成功固定 `100000`（`COMMON_SUCCESS`，域 100 序号 000，全表唯一非错误成员）、`message` 为协议字面量 `"success"`；失败 `message` 由全局异常处理器按请求 locale 渲染，校验失败字段级明细列表放包络 `data`。`ErrorCode` 接口（`HttpStatus getStatus()` / `int getCode()` / 继承 `Localizable` 按 `error.{语义名}.{取值}` 派生键基座 + `.message` 完整文案键）是 `ServiceException`、全局异常处理器与文案解析共同依赖的唯一类型；无业务归属码收敛于 common `CommonErrorCodeEnum`（`COMMON_SUCCESS` + 13 个标准 `COMMON_*` 码目录，全集由规范通用错误域目录定死）；业务码按域拆分为 20 个 `${域}ErrorCodeEnum`，域分配表（101 workspace / 102 server / 103 endpoint / 104 scene / 105 conversation / 106 message / 107 attachment / 108 template / 109 user / 110 role / 111 admin / 112 llm / 113 agent / 114 mock-plan / 115 prompt / 116 script / 117 oss / 118 api-key / 119 request-log / 120 dict）是 code 唯一事实源；`ErrorCodeContractTest` 扫描校验六位形态、全域唯一、同枚举同域段、双语齐备与无孤儿键；控制器显式返回 `Result.success(...)`，不设自动包络装配；Service 层资源归属拒绝按资源拆业务码（不以 COMMON_FORBIDDEN 统一吞）；`error.*` 文案键四段语法 `error.{语义}.{取值}.message`，在 `messages_zh_CN/messages_en_US` 双语同批补齐；值域枚举统一 `Enum` 家族后缀实现 `Localizable`，字典标签键 `dict.{语义}.{取值}.label` 双语同批补齐。
- **分页契约**：分页列表端点响应载荷为 common 固定容器 `PageResp<E>`（与包络同级，字段固定 `pageNumber`/`pageSize`/`total`/`items`，包络 `data` 直接为本结构）；行元素双公式：分页条目 `Page${Entity}Item`（无方向中缀）、写动作条目 `${Action}${Entity}RespItem`；列表查询动作词统一 `Page`（`List` 退役），非分页小集合（角色、workspace 及其成员）走 `PageResp.singlePage` 全量形态（2026-12-08 批 3 起 `List*Response` 容器退役）；单对象响应按规范平铺业务字段（`data` 即实体视图，不嵌套行对象）；分页参数作普通查询参数进列表端点（`pageNumber`/`pageSize`，入参继承 common `PageReq` 基类归一钳制 ≤100；排序不入 API 入参——排序退役，后端定序默认 order by id desc）；Spring `Pageable`/`Page<T>` 止步 Service 内部消费（`var` 推断承接 repository 返回值），不出 Service 签名。主资源集合（servers/users/templates/endpoints/scenes/conversations 分页端点）与 API Key、会话消息（2026-12-08 起按 id 倒序真分页，第 1 页为最新）走 `pageNumber`/`pageSize` 分页；查询型数据一律分页，纯枚举与归属小集合（角色、workspace 及其成员）保留全量列表——**分页豁免记录**：workspace 成员规模受单工作区业务约束，暂不分页。**载体契约**：行元素公式与嵌套中性命名等判据以 skills 仓 `mv-coding-standards` 现行立法为真源（java-guide「构建期机检」节），mockx 对齐进度见 skills 仓 docs/alignment-mockx.md 台账；迁移期由通用版扫描工具 `tools/backend-checks/check_contracts.py` 服务「先扫出来再改」（基线随迁移批消化（批 2 C2 入参×30 清零、批 3 PageResp 容器与条目公式清零）），对齐完成后以 ArchUnit 规则单测落项目内构建期机检并退役该工具；**CRUD 返回语义**——响应字段=用户不知道（系统产生）且业务闭环需要的：Create 族仅回显此类字段（`id` 一类），Update/Rename/Archive/Restore 与状态动作返回 `Result<Void>`（客户端提交与可推断的不回显），批量在整事务语义下回逐项结果；字典类端点（`/scripts/languages`、`/diameter/dictionary`）包 Get 动作载体（`GetScriptLanguagesResp` 已落地，`GetDiameterDictionaryResp` 随词形批翻案）；权限点集合唯一来源为 `GET /api/permissions/tree`（labelKey 经前端 i18n 渲染），不另设码集端点；仅 `GET /api/dicts/{enumName}` 按规范固定形态返回 `[{value,label}]` 裸数组。
- **对话与附件**：归属创建者私有；附件解析状态 `PENDING` / `PARSING` / `READY` / `FAILED`。
- **删除级联与逻辑删除**：13 张无业务唯一键的实体表（endpoints/scenes/templates/template_endpoints/template_scenes/conversations/conversation_messages/mock_plans/agent_runs/agent_run_operations/attachments/workspaces/workspace_members）统一 Hibernate `@SoftDelete`（`deleted` 布尔列，V13）；级联删除经派生 `deleteBy` 方法（load-then-remove）落软删标记，全部在删除方 `@Transactional` 事务内。带业务唯一键的表（servers/roles/users/api_keys/permissions）与 request_logs 保持物理删除——软删行会占住唯一键槽位阻碍同名重建，日志保留期清理是硬删契约。删除 Server 时级联清理 Endpoint/Scene、附件 DB 行与该 Server 的 AI 数据（`AiDataCleanupService`）；Netty 停机、缓存清理与 OSS 对象删除一律 `afterCommit` 回调（事务提交后才做网络 IO）；删除 Workspace 复用同一清理逻辑且不设条数上限（防漏删孤儿）。会话分页查询以 `exists` 关联 `servers` 表排除历史孤儿会话。
- **审计**：操作与 mock 流量分开落库；AI Agent 的「方案 → 执行」全程以 AgentRun（含 Operations）留痕；MockPlan 为纯方案文档、无状态机，关联 BUILD run COMPLETED 即视为落地。
- **Agent 模型**：run 仅持 `mode`（PLAN 产出计划草案 / BUILD 落地配置），Agent 域内无 permission 概念；权限边界在平台 API 层（`CONVERSATION_*` 权限守卫会话/计划端点），工具面随 mode 裁剪——PLAN = `get_server_info` + `submit_mock_plan`（只读 + 草案），BUILD = 端点/场景 CRUD（端点内会话收敛为该端点场景读写）。
- **Mock 范围原则**：服务端 Mock 只针对被测系统依赖的外部业务服务端，V1 范围为八协议（HTTP/HTTPS、WebSocket、LDAP、RADIUS、SMPP、Diameter、SNMP、CoAP）；MQ/FTP/Kafka 等基础设施与 MQTT Broker 不做 Server Mock（MQTT 已移除，存量数据由启动期迁移级联删除，见 §4）；模拟终端主动请求的客户端/终端模拟属后续独立产品线，详见 PRD §2.1。

## 3. 权限模型（裁决口径）

- **ADMIN 为纯管理角色**：只保留管理运营 + 全平台只读浏览（用户/角色管理、SERVER_VIEW_ALL、平台仪表盘、日志/审计、模板查看），**不含任何业务写权限**——不能建工作区/服务器/对话/模板，不能启停他人服务器，不能管理 API Key。业务操作一律使用普通用户账号（管理员账号与日常业务账号分离）。
- 实现要点：`V11` 种子中 ADMIN 权限集收缩；`WorkspaceService.create/requireWrite` 与 `ConversationService.createConversation` 服务层守卫（ADMIN_CANNOT_CREATE_* / ADMIN_ONLY_VIEW）；`PermissionResolver.resolveWithWorkspace` 对 ADMIN 不叠加工作区成员权限；模板删除仅限所有者。
- 行级语义：`canOperate` 回归纯 `canWrite`——admin 无行级操作按钮。
- **删除保护**：被引用实体拒绝删除（角色被用户引用）；系统内置实体（`is_system`）加锁（后端 403 双保险）。
- 前端入口级：无权限不渲染（`Protected` / `can(permission)`）。
- **权限点组织**：权限点为一棵三层树（域目录 `DIRECTORY` → 页面 `PAGE` → 操作 `ACTION`），页面节点即控制台菜单项，前端导航由 `GET /api/auth/me` 的 `navigation` 字段驱动；种子数据版本化（Flyway `V11` 幂等 upsert，新增权限点一律追加新脚本），无运行时管理入口。
- **孤儿权限登记**：`template:list:create`（存为模板）当前无任何种子角色持有——ADMIN/USER 均不含该码，功能对存量账号不可达（服务端 `@PreAuthorize` 守卫 + 前端入口不渲染，行为自洽）。需要该能力时经自定义角色授予；e2e 对应用例走「自定义角色授权」链路验证。

## 4. 环境依赖与集成

`application.yml` 默认指向本机（`127.0.0.1`），实际地址与凭据全部通过环境变量注入（变量名由配置 key 机械可导：点与连字符都转下划线、整体转大写；见 `.env.example`）：

| 服务 | 默认地址 | 说明 |
|------|------|------|
| PostgreSQL | `127.0.0.1:15432/mockx（示例）` | `ddl-auto: update`（`SPRING_JPA_HIBERNATE_DDL_AUTO` 可覆盖），业务数据重启保留 |
| Redis | `127.0.0.1:6379（示例）` | token 黑名单、Server 缓存 |
| OSS/MinIO | `http://127.0.0.1:9000（示例）` | 附件上传；`S3CompatibleClient` 为 RestClient + 自封装 SigV4（无 MinIO SDK），首次写入前 ensureBucket，上传后回读长度确认 |
| LLM | 默认本地 LiteLLM 网关 `http://127.0.0.1:4000`（根地址，Spring AI 自动拼 `/v1/chat/completions`） | 兼容 OpenAI 协议；`SPRING_AI_OPENAI_BASE_URL` / `SPRING_AI_OPENAI_API_KEY` / `SPRING_AI_OPENAI_CHAT_OPTIONS_MODEL` 覆盖 |
| Logto OIDC（独立栈 `deploy/logto/`） | issuer `https://<host>:3443/oidc`，console `https://<host>:3444` | SSO 登录；与 mockx 栈零共享组件。Logto SPA 有 secure context 硬性检查，经 TLS 网关（自签证书，`gateway.conf`）发布；`ENDPOINT/ADMIN_ENDPOINT` 指向网关地址，自签证书需加入 mockx-service JVM 信任库（正式部署换真证书）。SSO 接线：`SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_LOGTO_CLIENT_ID/CLIENT_SECRET` + `PROVIDER_LOGTO_ISSUER_URI` |

**LLM 语义**：默认模型 `agnes-3.0-flash`（文本+图像双模态，vision 开箱即用）；图片输入是默认能力，应用侧不再维护模型能力声明，上游不支持时按 `LLM_UPSTREAM_*` 业务码暴露。上游瞬时故障（408/409/429/5xx）重试由 OpenAI SDK 客户端内置执行（`spring.ai.openai.chat.max-retries`，默认 3，指数退避无抖动；应用侧不自研重试循环——spring-guide「不重复实现其已有的重试」）；参数错误与鉴权失败不重试；异常按场景一次性映射为业务码返回（`LLM_UPSTREAM_RATE_LIMITED/UNAVAILABLE/TIMEOUT/AUTH_FAILED`），不落 500。

**数据库选型**：统一 PostgreSQL 16+（团队基线库，数据源由 `SPRING_DATASOURCE_URL/USERNAME/PASSWORD` 覆盖；本机公共 infra 默认 `127.0.0.1:15432`，或经 `docker-compose.infra.yml` 拉起）。长文本与 Map 型 JSON 字段统一映射 `LONGVARCHAR`（PostgreSQL=`text`），不使用 `@Lob`（避免 PostgreSQL `oid` 的事务内读取约束）；运行态快照热刷 `ServerManager.apply` 由 Service 的 `afterCommit` 回调触发，本身无活动事务，故以 `REQUIRES_NEW` 独立只读事务读取 Endpoint/Scene。e2e 直连数据库默认 `MOCKX_DB_VENDOR=postgres`。

**数据生命周期**：默认 `ddl-auto=update`，重启后业务数据保留；初始管理员账号经 `MOCKX_ADMIN_USERNAME/MOCKX_ADMIN_PASSWORD_HASH`（BCrypt 哈希）环境变量注入（管理员缺失且未配置哈希时拒绝启动，`AdminInitializer` 幂等播种）；e2e 测试账号由测试套件经管理员建号功能幂等创建，后端无任何 e2e 专属配置；内置模板（V15）与 Diameter AVP 字典（V16）为版本化迁移种子，幂等播种、不覆盖已有行。一次性开发/测试环境可设 `SPRING_JPA_HIBERNATE_DDL_AUTO=create-drop` 恢复清库语义。e2e conftest 在无工作区时自动创建 `E2E-默认`。

**协议范围迁移**：MQTT 服务端 Mock 移出范围后，其存量资源由版本化迁移 `V4__delete_mqtt_servers.sql` 幂等清除：servers/endpoints/scenes/request_logs/attachments（DB 行，OSS 对象不清，与既有删除行为一致）及关联 conversations/conversation_messages/agent_runs/agent_run_operations/mock_plans，并删除 `protocol='MQTT'` 的 templates。AI 域各表 `server_id` 为 NOT NULL、无引用可置空，故随级联删除。白名单外协议（含 MQTT）的拒绝语义统一为 400/`PROTOCOL_NOT_SUPPORTED`(40029)：创建/更新走协议枚举 JSON 绑定失败映射（`GlobalExceptionHandler`），导入/列表筛选/模板导入为显式校验。

端口约定：后端 9878、前端 9879；e2e 动态端口池 18100-18599。容器交付时该端口段以 TCP+UDP 全段对栈外发布（mock server 是产品本体功能，调用方/被测系统在栈外；SNMP/CoAP/RADIUS 走 UDP）；Logto TLS 网关 3443（OIDC）/3444（console）。

OSS 兼容端点注意：RustFS/MinIO 为桶寻址目标时必须启用 path-style（`SPRING_CLOUD_AWS_S3_PATH_STYLE_ACCESS_ENABLED=true`）——virtual-host 风格会把 bucket 拼进主机名（`mockx.rustfs`）导致解析失败。

**存活探测**：`GET /api/health` 无需认证，返回 `{"code":"0","message":"OK","data":{"status":"UP"}}`；不访问数据库、Redis、OSS 或 LLM，供容器编排与监控探活使用。

## 5. 前端设计体系

- **设计基准**：[minimals.cc](https://minimals.cc)（设计令牌实测优先）；组件细节参考上游开源仓库 [minimal-ui-kit/material-kit-react](https://github.com/minimal-ui-kit/material-kit-react)（MIT，不在仓库内）。
- **关键文件**：

| 文件 | 内容 |
|------|------|
| `mockx-web/src/theme.tsx` | 色板/字体/阴影/组件覆写（minimal 绿 `#00A76F` 体系，Public Sans） |
| `mockx-web/src/app/Shell.tsx` | 布局外壳（侧栏/头部/工作区空态） |
| `mockx-web/src/app/HeaderPopovers.tsx` | 工作区/搜索/账户/语言四个 popover |
| `mockx-web/src/components/Minimal.tsx` | Logo/Scrollbar/通知中心 |
| `mockx-web/src/components/chart/` | 图表体系唯一入口：`Chart`（懒加载 + tooltip 皮肤）/ `ChartLegends` / `useChart`（全站基线）/ `chartClasses`（稳定类名，门禁与皮肤按它定位）；规范见 §6.10 |
| `mockx-web/src/styles.css` | 全局 CSS（含大量旧页面样式类） |
| `mockx-web/src/i18n.tsx` | 全中文词条（含 aria-label） |

- **锚点红线**：不改既有 class 名（`.server-card` / `.log-event` / `.list-card` / `.templates-grid` 等）与中文文案——UI 测试依赖；样式改动只走 `styleOverrides`/`sx`。
- **像素回归门禁**：`e2e/mockx_full_suite/ui/visual_regression.py`，对自有核准基线逐页比对（纪律见 §6.9）。

## 6. 交互与设计规范

> 来源：组件走查与用户反馈中反复出现的反模式。**新代码落地前按本规范自检；走查时按本清单扫**。每条规则后面标注的是真实案例（都是本系统实际出现过的问题）。

### 6.0 核心用户旅程（走查的起点——新功能/改动先对照这些旅程）

| # | 角色 | 旅程 | 关键断点检查 |
|---|------|------|-------------|
| J1 | 管理员 | 创建用户 → 分配角色 → 同事登录开始使用 | 创建对话框有无角色选择？角色列表可管理？ |
| J2 | 管理员 | 调整某角色的权限 → 相关用户即时生效 | 修改入口？生效即时性？ADMIN 锁定？ |
| J3 | 测试工程师 | 建服务器 → 建端点 → 配场景 → 启动 → 客户端调用 → 查日志 | 全链路每步的反馈与下一步引导 |
| J4 | 测试工程师 | 模板实例化 → 改场景 → 打桩 | 端口冲突提示、场景生效方式 |
| J5 | 开发者 | 录制真实请求 → 转 Mock → 验证 | 抽屉入口、录制语义 |
| J6 | 所有人 | AI 对话 → 生成计划 → 确认 → 应用 → wire 验证 | 计划可见性、执行中输入禁用 |

使用方式：写代码前对照自检；提交前跑一致性门禁 + 相关页面套件；审查期按「用户旅程」走查而非按页面。三类高发问题的定向检查——交互反模式（§6.1/6.6/6.7）、领域不自洽（§6.3）、状态机漏洞（§6.2）。

### 6.1 表单规范

1. 表单页只包含三类内容：**字段、主操作、辅助链接**（切换登录/注册、找回密码）。
   - ❌ 反例：登录表单里塞"多协议 MOCK 平台"分隔线 + 8 协议列表（产品宣传混进表单）
2. 表单下方只允许条款链接或留白；产品介绍只出现在营销区（登录页插画栏）。
3. 必填未满足时**禁用主按钮**；字段错误用字段下红字，不用 toast 报字段错。
4. 控件高度：**全线 56px 主档**（`MuiTextField/MuiSelect` 主题中档，`MuiInputBase minHeight:56`；minimals 付费版实测全线 56px，2026-12-09 用户裁决切换）· **40px 密集档**（组件内显式 `size="small"`，即 MUI 原生 small 档；用于密集编辑器行内与表格分页行数选择器——2026-12-10 双档定案：minimals 没定的回退 MUI 原生档位）。宽度：下拉 150（易截断的长枚举字段用 160，如协议参数 PDU、COAP 方法）· 搜索 260 · 日期 180。（2026-12-09 修订：对齐 minimals 付费版，废除 2026-10-06 的 40px 紧凑主档；2026-10-21 调整：下拉 160 档保留；2026-10-06 调整：原「对话框 56px 主档」改 40px——本轮再改回 56px 主档。）
5. 对话框的宽度与布局以**视觉效果为验收标准**（2026-10-07 修订，替代原「宽度跟内容走」）：打开第一眼应当是一张饱满、有节奏的卡片——无大片空白、无细长条、行列有节奏。字段分析（短字段语义配对、长内容整行）是**手段**，视觉均衡才是**标准**；默认参考值 sm(600)/md(960) 仅作起点，允许按观感调整，走查以截图为准。反例：960px 单列排小字段（细长条）；反之，两三个字段的表单若 600px 下留白均衡，也无需强配对。
6. 搜索类输入一律 placeholder+图标，**不用浮动 label**。
7. 全局搜索 = **⌘K 模态对话框**（2026-12-09 定案，对齐 minimals）：头部搜索胶囊（图标+"搜索…"+⌘K 徽标）触发 600px 对话框，按「页面/工作区」分组展示层级路径，Esc 关闭，Meta/Ctrl+K 快捷键打开；替代原头部内展开输入形态。

### 6.2 状态 × 操作矩阵（有状态实体必定义）

每个有状态实体先画"状态 × 允许操作"表，前端禁用 + 后端守卫**双层**实现：

| 实体 | 状态 | 禁止的操作 |
|------|------|-----------|
| Agent run | RUNNING | 同会话再发消息/再起 run（43006，PLAN/BUILD 全模式互斥） |
| Server | RUNNING | 直接删除（自动停机）；改连接需重启提示 |
| User | DISABLED | 登录、操作；其运行中服务器自动停止 |

> MockPlan 无自有状态：展示状态从最新关联 BUILD run 派生（RUNNING→执行中 / COMPLETED→已落地 / FAILED→失败可重试 / 无 run 或 CANCELLED→待执行）；执行入口 = `POST .../mock-plans/{planId}/execute`。

- ❌ 反例：Agent 执行中仍可发消息（守卫只挡 BUILD，PLAN 可并发交错）

### 6.3 领域模型一致性（CRUD + 关系矩阵）

每个名词实体必须有完整的 增/删/改/查/列表 + 与其他实体的分配关系；缺失即半成品，上线前补齐或明确砍掉：

| 实体 | C | R | U | D | 分配关系 |
|------|---|---|---|---|---------|
| 服务器/端点/场景/模板/对话 | ✅ | ✅ | ✅ | ✅ | 归属工作区 |
| 用户 | ✅ | ✅ | ✅（含角色分配） | 禁用替代 | 关联角色 |
| 角色 | ✅ | ✅ | ✅ | ✅（引用保护） | 用户→角色；权限内置 |
| API Key | ✅ | ✅ | —（软删） | ✅ | 归属用户 |

- ❌ 反例：角色有"改权限"却没有创建/删除；用户管理创建时没有角色概念
- **删除保护**：被引用实体不可删（角色被用户引用、ADMIN 系统角色锁定）

### 6.4 单一事实源

同一业务事实只允许一份可变数据。角色既在枚举又在表里 = 两套平行事实必然漂移。
新实体字段必须回答："这个值改了之后，所有引用它的地方是否同步？"

- **枚举取值集**：后端枚举是唯一事实源，控制台筛选下拉的取值经 `GET /api/dicts/{enumName}` 下发，前端不再维护取值副本（展示文案仍走前端 i18n 词条，以保持既有中文文案不变）。
- **权限点**：数据库 `permissions` 表是唯一事实源（Flyway 版本化种子），前端导航与角色编辑都读后端下发的权限树。

### 6.5 权限与可见性

- 入口级：无权限不渲染（Protected/permission）
- 行级：admin 跨工作区只读（canOperate）
- 系统内置资源：标注"系统内置/已锁定"，后端 403 双保险（ADMIN 权限锁）

### 6.6 反馈规范

| 场景 | 反馈方式 |
|------|---------|
| 操作成功 | 右上 toast |
| 字段错误 | 字段下红字 |
| 网络错误 | **保留会话** + 显式"服务不可用"提示（≠ 未登录跳转；仅 401 清会话） |
| 长任务 | 按钮内 spinner；执行中禁用输入并提示原因 |
| 空数据 | 空态卡 + 引导动作（嵌在容器内，不做卡中卡） |

### 6.7 布局与动线

- 主操作区跟随交互热区：表单放右侧（鼠标常驻侧），营销/插画放对侧
- 宣传内容只进营销区，工作界面不出现介绍性文案
- 同层级操作颜色一致：默认灰字 600 权重、hover 主色；危险操作 error 色；**状态提示不用按钮样式**（❌ 满宽绿横幅表示"默认场景：是"）
- 卡片网格分页 size = 每行卡片数 × 行数（useGridPageSize 自适应）

### 6.8 文案

- 界面语言统一中文，专有名词保留英文（协议名、HTTP method、权限码）
- 新增文案必须同步 i18n 词条（含 aria-label）——缺失即回落英文，视为缺陷
- 按钮文案 = 动词短语；状态 = 名词/形容词
- 面向用户的说明性文字不放表单/列表（放帮助文档或 tooltip）

### 6.9 UI 还原度工作法（来源：对 minimals.cc 的 92→99.5 分还原实战）

**两套指标各司其职**：

- 主观评分卡（五层加权）：令牌 30% / 组件形态 25% / 页面版式 20% / 状态覆盖 15% / 交互行为 10%，每项 0/0.5/1 三档——用来**定位问题层**，打方向。
- 像素回归门禁（`e2e/mockx_full_suite/ui/visual_regression.py`）：对**自有核准基线**逐页比对，diff < 0.01% 为过——用来**保状态**，防回归。
- 红线单列一票否决：class 名/中文文案/aria-label 锚点破坏，与还原度得分无关，直接不过。

**偏差处置三原则**：

1. **基准要实测**：抓 computed style 逐位比对（实测值 > 文档转述 > 代码注释）。主色 `#00A76F` 零漂移靠的就是"minimals.cc 实测令牌优先于仓库内克隆"被真正执行。
2. **先归因根因，再动手**：视觉异常永远能在源码里找到唯一根因（侧栏 6px 之谜 → `Shell.tsx` 的 `borderRadius: 0.75` 覆盖了主题 8px）。不许"看着像就改"。
3. **测试环境会制造假偏差**：评估发现的"偏差"先在真实用户上下文复核——日期占位 `yyyy/mm/dd` 是 Playwright 缺 `locale=zh-CN` 的伪偏差；"字体回落"是没查打包产物就想当然（`@fontsource-variable/public-sans` 实际已入包）。两个"偏差"修一个错一个的教训：**误报比漏报更浪费**。

**修改规范**：

- **在系统层修，不在调用点修**：Chip 柔和化波及 6+ 页面，修法是 `theme.tsx` 一处 `MuiChip` 覆写（soft 底色 + 色系文字），不是逐个调用点加 sx。主题层修法天然一致、天然防回归。
- **锚点红线是前置约束**：样式改动只走 styleOverrides/sx（不动 class 名/文案/aria 语义）；改完立即跑 `test_ui_consistency.py` + 相关页面套件。
- **深扫自洽性 > 像度**：全页面采集令牌（主色/圆角/字体/Chip 底色）做自洽比对——还原度的最大敌人往往不是"和基准不像"，而是"自己和自己不一致"（组件 sx 偷偷覆盖主题令牌）。

**门禁纪律**：

- 有意改 UI → `visual_regression.py --update` 重新核准基线 + 变更说明；其余情况 diff FAIL 即拦截。
- 数据变化导致 diff FAIL 是**门禁本意**（它保护的就是"页面为什么变了"），不要为了让它变绿而放宽阈值。
- 评估脚本第一版结果先自我怀疑一轮（脚本自身的 bug：断言漏前引号、响应形状假设错）再采信——评估器也要被验证。

**快速清单（改 UI 前后各过一遍）**：

改前：① 定位基准 token 实测值 → ② 确认改动在主题层还是调用点 → ③ 列出受影响测试锚点
改后：① 一致性门禁 + 相关页面套件 → ② 令牌深扫无新漂移 → ③ 像素门禁 `--update` 核准 → ④ 明暗双模式截图人工过目

### 6.10 图表体系规范（2026-12-10）

基准来源：开源仓库 `src/components/chart`（实现写法）+ minimals 付费版预览的**运行态配置实测**（从页面 React fiber 的 hook ref 读出每张图的完整 options，2026-12-10）。付费版跑的同样是 apexcharts 6.x / react-apexcharts 2.x，所以基线移植后柱形、堆叠圆角、tooltip 机制与基准同源。

1. **唯一入口**：页面只用 `components/chart` 导出的 `Chart` / `ChartLegends` / `useChart`；不得直接引入 `react-apexcharts`/`apexcharts`，不得在图表模块外写 `apexcharts-` 选择器。`options` 必须出自 `useChart({ ...差异项 })`（以全站基线为底深合并，数组整体替换）。机检：`TestChartEntry`。
2. **基线**（`useChart.ts`，页面只写差异项）：网格 divider 色 1px 虚线（`strokeDashArray: 3`、无竖线）；轴标 text.disabled（y 11px / x 12px）、y 轴 5 档；柱顶圆角 4px、列宽 48%；**填充类图形不描边**（柱图/环形图/迷你图 `stroke.width: 0`）；tooltip 非 shared、无箭头、`theme: "false"`（让 apexcharts 内置两套主题规则都不命中）；响应式列宽（窗口 <900 60%、<600 80%）。
3. **tooltip 皮肤**（只收口在 `Chart.tsx`）：背景色 @90% + 背景模糊 6px、圆角 10、dropdown 阴影、无边框无内距、最小宽 80；标题条 12/700 居中、text.secondary 字、neutral 底、内距 6 下间距 4；系列组内距 `4px 12px`、16×16 圆点右距 8、系列名 12/400、数值 12/600。暗色只换表面色（背景 `rgba(20,26,33,.9)`、标题条 `#28323D`、黑基阴影）。
4. **图例**：`ChartLegends`——12px 圆点、点标间距 6、标签 13/500、数值 18/600；两个及以上系列的图必须带图例（系列身份不靠颜色单独承载），数值写进图例让读者不必悬停就能读到汇总。
5. **无障碍**：数据图必须给 `description`（apexcharts 无障碍模式：图表可聚焦、方向键逐点导航并播报）；信息已由旁边文字完整给出的装饰图（指标卡迷你图）显式 `decorative`（对读屏隐藏、不进键盘导航）。
6. **轴标**：桶数 > 12 时稀疏轴标（24 桶 12 个、30 桶 10 个；窄屏 6 / 4 个），桌面宽度关掉 apexcharts 的自动斜排——它按「全部桶的标签宽度」判断，与 tickAmount 无关。
7. **色彩**：系列色跟实体走（请求状态 → 已命中=主色、端点未命中=警示色、场景未命中=信息色、错误=错误色），不从下标取色；暗色模式系列色不变。
8. **仪表盘版式**（与付费版「环形 + 柱图」同排的节奏一致）：首排欢迎卡（lg4）+ 指标卡 2×2（lg8）；第二排状态分布环形图（lg4，240×240、中心总量、悬停切扇区名）+ 请求趋势堆叠柱图（lg8）；第三排最近活动（lg7）+ 右列上下两张（lg5）。指标卡：标签 14/600、数值 Barlow 700 响应式 24/26/30/32、说明行 14/400、右侧 60×40 柱状迷你图（≤12 根柱，无请求的桶留缺口不画成 0）；整卡可点时渲染为链接。机检：`TestChartRendering`（造真实流量后明暗两态逐项核对）。
9. **配套主题令牌**：`theme.customShadows`（card / dropdown / dialog 三档，`MuiCard` / `MuiPopover` / `MuiDialog` 消费）、`palette.background.neutral`（弹层标题条、表头底色）、h4–h6 响应式字号（h4 ≥900 为 24；h5 ≥600 为 19；h6 ≥600 为 18）、`MuiCardHeader` 标题默认 h6 / 副标 body2 / 内距 `24px 24px 0`。

## 7. 测试体系

| 套件 | 位置 | 定位 |
|------|------|------|
| Java JUnit | `mockx-service/src/test` | 协议 wire 级闭环（8 协议真实客户端回环 + 故障注入/代理/长尾），`mvn test` |
| Python e2e | `e2e/mockx_full_suite` | API 控制面 + Playwright UI + 一致性门禁 + 核心旅程走查，清单见 [TEST_CASES.md](../e2e/mockx_full_suite/TEST_CASES.md) |
| 一致性/像素门禁 | `e2e/mockx_full_suite/ui` | 几何/标注一致性（三档制）+ UI 系统门禁（`test_ui_system_gate.py`：i18n、控件档位、排版档、图表体系等静态与运行时机检）+ 像素基线回归，详见 e2e README |
| Node 原生验证 | `e2e/native_verify` | 零依赖全链路验证（功能/运行时/集成/质量 + AI 全链路），`node e2e/native_verify/run.mjs` |

关键约定：测试数据一律 `E2E-` 前缀（名字 + 工作区），会话级 fixture 自动清理；端口池 18100-18599，`alloc_port` 实时查 DB + netstat + bind 三重防冲突；LLM 相关测试 429 时自动 skip。运行方式见 [e2e README](../e2e/mockx_full_suite/README.md)。

## 8. 已知限制与待办

1. **后端长跑静默死亡**：20+ 分钟高压回归尾段偶发进程无日志消失（疑似内存压力），重启即恢复；已加 `-XX:+HeapDumpOnOutOfMemoryError` 抓现场，待加内存监控定位根因。
2. **SNMPv3 未实现**（USM 用户/引擎 ID/认证加密为独立特性，需要时单独立项）；SNMP Trap/Inform 已实现。
3. **交互态审计**（聚焦环/hover/禁用态一致性）待补；像素门禁只覆盖基线页面，不覆盖全部状态组合。
4. LLM 免费额度限流：AI 相关测试连续多轮会耗尽额度（429 → skip）。
