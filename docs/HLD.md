# MockX 高层设计（HLD）

> 面向开发/维护者。产品语义（定位、用户故事、权限矩阵）见 [docs/PRD.md](PRD.md)；启动与运行见 [README.md](../README.md)；测试套件见 [e2e/mockx_full_suite/README.md](../e2e/mockx_full_suite/README.md)。

## 修订记录

| 版本 | 日期 | 修订内容 |
|------|------|----------|
| V3.7 | 2026-11-30 | Java 后端规范对齐收口（无豁免版，废除既往 §4/§5 偏离登记）：①**载体契约**——单对象响应一律 `${Action}${Entity}Response` 字段承载（`GetServerResponse.server` 等约 40 个嵌套载体），请求侧补齐 `GetServerManagementRequest`/`ImportTemplateRequest`（嵌套 `template` 字段）等；前端 `api.ts` 以 `pick(field)` 解包、e2e conftest 以 `CARRIER_FIELDS` 解包表同步；`XxxView`/裸 `XxxRow` 后缀清零；②**逻辑删除**——13 张无业务唯一键实体表 `@SoftDelete(deleted)`（V13），级联删除走 Hibernate 派生 `deleteBy`（load-then-remove，尊重软删标记）；带唯一键表（servers/roles/users/api_keys/permissions）与 request_logs 保持物理删除（软删行占唯一键槽位/保留期清理是硬删契约）；③**时间类型**——审计列与 Agent 操作时刻 `LocalDateTime`→`Instant`、`timestamp(6)`→`timestamptz(6)`（V14，`USING ... at time zone` 按 DB 会话时区解释历史值），日志时间过滤入参为 UTC ISO 串（前端 datetime-local 本地值转 Instant 后提交）；④**种子进迁移**——内置模板 11 个（V15）与 Diameter AVP 字典 56 条（V16）版本化播种，删除 `TemplateSeeder` 与 `classpath:templates/*.json`；AVP 字典落库为只读（`GET /api/diameter/dictionary`），运行时注册端点（POST）与 `platform:diameter_dict:manage` 权限点退役，`AvpDictionary` 为启动期从库加载的只读实例、经构造注入进 `DiameterCodec`（实例化，不再静态）；`Protocol` 枚举去掉反射 `psClass`，`ServerManager` 显式 switch 工厂；⑤**认证收口**——本地口令登录无条件仅面向 env 播种账号（管理员/e2e），删除「未配置 IdP 保留建号口令登录」豁免；新增 e2e 专用令牌通道 `POST /api/auth/e2e/token`（`MOCKX_E2E_PASSWORD` 门禁，仅 `MOCKX_E2E_ENABLED=true` 提供），多用户隔离用例经该通道取令牌；⑥**对象存储去 SDK**——MinIO Java SDK 移除，`S3CompatibleClient` 改 RestClient + 自封装 SigV4（`S3SigV4Signer`，AWS 官方向量单测），上传后回读长度确认；⑦**LLM 瞬时故障重试**——429/5xx/传输失败指数退避+抖动+上限（`MOCKX_LLM_RETRY_MAX_ATTEMPTS/BACKOFF_MS`），参数/鉴权失败不重试；⑧**安全与运行时**——HTTP 代理 SSRF 守卫（拒绝环回/链路本地/内网保留地址，仅 http/https、禁跟随跳转）、Nashorn 沙箱 ClassFilter 全拒、Redis 黑名单「曾可达即 fail-closed」、生产 schema 护栏改 `ProductionSchemaPolicyListener`（EnvironmentPrepared 阶段、Hibernate 初始化前）；⑨**可观测**——协议线程（HTTP/CoAP/RADIUS/Diameter/SNMP/SMPP/LDAP/WebSocket）每请求写 MDC traceId、调度任务与脚本执行池复制上下文，logback 按 profile 拆分（prod 仅 console 由容器采集，dev/test 加滚动文件）；⑩**工程**——主代码与测试代码注释清零、`mockx-service` 五名同串、错误包络/成功码 `Result`（`"0"`/`"OK"`）与规范基线一致。 |
| V3.6 | 2026-11-29 | Java 后端通用规范（`skills/docs/java-backend-standards.md`）逐条对齐：①**包络集中装配**——新增 `mockx-common` 的 `ApiResponseAdvice`，Controller 一律直接返回载体、不再手工组装包络（`ApiResponse.ok(...)` 只剩全局异常处理器与 servlet 入口两处），成功/失败分支各自唯一实现；②**RBAC 重构**——删除自定义 `@RequirePermission` + `AuthorizationAspect`，入口层统一 `@PreAuthorize("hasAuthority('…')")`，权限点由扁平枚举改为**版本化种子权限树**（`permissions` 表新增 `parent_code/node_type/sort_order/route_path/label_key/icon_key`，`domain:page:operation` 三层，页面节点即菜单节点，Flyway `V11` 幂等 upsert 播种），写操作一接口一点（`ENDPOINT_MANAGE`/`SCENE_MANAGE`/`SERVER_START_STOP`/`USER_DISABLE`/`API_KEY_MANAGE`/`CONVERSATION_CREATE` 等复合点全部拆分），前端导航由后端下发的权限树页面节点驱动（`GET /api/auth/me` 的 `navigation` 字段），前后端共用同一权限标识；③**依赖注入**——清零 `@Autowired` 字段注入与「兼容构造器」，协作者一律 `private final` 构造器注入；④**配置**——去掉全部代码侧配置默认值（YAML 唯一事实源）、含连字符的 key 显式声明环境变量占位符、线程池参数配置化；⑤**日志与可观测**——新增 `RequestContextFilter` + `logback-spring.xml`（MDC 写 `traceId`/`requestId`，日志格式统一输出），错误包络带 `requestId`，异步子任务经 `TaskDecorator` 复制 MDC；⑥**探针与指标**——readiness 聚合 `db`、liveness 仅进程内、`/actuator/prometheus` 暴露、compose 补 readiness healthcheck；⑦**持久层**——列名全部显式 `@Column(name=…)`、枚举列定长、CHECK/唯一/外键/索引按 `ck_/uk_/fk_/idx_` 命名规范补齐（`V4`–`V10`）、审计列 `NOT NULL`、启动期 MQTT 清理迁入迁移脚本；⑧**错误码**——LLM 上游/OSS/TLS/提示词等场景一场景一码（新增 12 个码，`LLM_UPSTREAM_*` 按限流/不可用/超时/鉴权拆分），args 只带数据值、异常原文只进日志；⑨**i18n**——删除第三份陈旧 `messages.properties`、清理 `javax.*`/`validation.fallback` 笼统键、新增 `status.*` 枚举展示名键与 `I18nEnum` 公共接口；⑩**校验与分层**——入口校验下沉 Bean Validation（含 `messageKey` 规范）、Controller 只做协议映射（登录/登出/当前用户/OIDC 换码等业务逻辑下沉 Service）；⑪**分页与枚举载体**——列表端点入参统一落 `ListXxxRequest` 载体并实现 `mockx-common` 的 `PageQuery`（`page()`/`size()`/`sort()` 三访问器钉死，默认 `page=1`/`size=20`、`size` 上限 100 以约束注解声明），筛选条件按「枚举全链路」以 Java 枚举承载（协议/服务器状态/环境/模板作用域/审计动作与资源类型/请求日志状态/对话状态/用户状态），非法取值在入口绑定即被拒（400 `COMMON_PARAM_INVALID` + 字段明细），不再以 String 中转进服务层，服务层查询对象（`ServerPageQuery`/`TemplatePageQuery`/`RequestLogPageQuery`）同步枚举化；⑫**枚举字典端点**——新增 `GET /api/dicts/{enumName}`（响应 `[{value,label}]`，`label` 按请求 locale 由 `status.*` 资源渲染），筛选下拉的取值全集以该端点为唯一来源（前端不再维护枚举取值副本，展示文案仍走前端 i18n 词条以保持既有中文文案不变）；该端点只返回封闭枚举取值集（不含业务/租户数据），故不设功能权限点——任何登录用户渲染筛选下拉都需要它，单设权限点会让自定义角色拿不到筛选取值。 |
| V3.5 | 2026-11-28 | 规范审核整改第四轮（补齐 references 未审条款）：①`ux-interaction-guide` 表单容错——新增 `useFormDraft`（草稿自动暂存，含 schemaVersion/有效期/仅新建场景启用），接入 `EndpointDialog`（30 字段长表单）并在保存成功后清除、关闭前确认放弃，配套 5 条单测；②`ux-interaction-guide` 异常页面——新增品牌化整页 403（`/403`），与 `Protected` 的 Shell 内「无权访问该页面」占位分工（后者为 e2e 锚点，文案与行为不变）；③`schema-migrations`——`V2` 迁移补执行安全说明（回填锁路径、`CREATE UNIQUE INDEX CONCURRENTLY` 两条口令替代、事务外执行与无效索引清理要求）；④`accessibility-performance` 与 `readability-refactoring` 核对结论：25 个 IconButton 全部具备 `aria-label`、动效均 ≤200ms、`prefers-reduced-motion` 已覆盖、本次新增方法均在 30 行预算内（存量 49 个超预算方法按最小变更原则不追溯）；⑤`performance-testing` 因项目未定义性能目标，按「未执行」记录。 |
| V3.4 | 2026-11-28 | 规范审核整改第三轮（环境与测试纪律）：①新增 `application-prod.yml` profile 配置——生产默认 `ddl-auto=validate`（`${MOCKX_DDL_AUTO:validate}` 保留显式覆盖能力）、Flyway 迁移与应用启动解耦、e2e 播种默认关闭；新增 `ProductionSchemaGuard` 启动期护栏，非 validate 取值直接拒绝启动并输出明确中文原因（含 5 条单测）；②测试纪律——`DiameterMockLoopTest`/`WebSocketBranchLoopTest` 的固定 `Thread.sleep` 改为有界条件等待助手 `awaitCondition`（命中即返回，超时才失败），SNMP 既有有界轮询保留，`ScriptEngineServiceTest` 的 `Thread.sleep` 属被测脚本内容不变；③仓库卫生——移除 `mockx-web-shadcn` 断链 gitlink（提交树有子模块记录但无 `.gitmodules`、目录为空），`.gitignore` 补 `logs/` 与 `mockx-web-shadcn/`（根 `logs/` 由 `logging.file.name: logs/mockx.log` 在启动目录生成，此前未被忽略）。 |
| V3.3 | 2026-11-28 | 规范审核整改第二轮（补齐剩余项）：①测试资产——`e2e/native_verify` 断言口径改为字符串 `"OK"`，依赖已下线本地注册/自助改密通道的用例改写为「通道移除回归防线」，多用户隔离用例改由管理员 `POST /api/users` 建号（`ensureUser`/`provisionUser`）；`mockx_full_suite` 的 `ok()` 与 rows 嵌套层级统一；②Web 层切片测试——新增 `UserControllerSliceTest`（standaloneSetup + 真实 `GlobalExceptionHandler` + 真实 `messages*.properties` + Bean Validation），覆盖字段级校验、英文本地化、成功包络、不可读请求体、业务错误码、方法级参数约束共 6 条；③真实隔离数据库——接入 Testcontainers（`testcontainers-bom 2.0.5`），新增 `ServerSchemaPostgresIntegrationTest` 在真实 PostgreSQL 上验证 V2 唯一索引与 V3 审计列，宿主无 Docker 时整类跳过（`disabledWithoutDocker`），CI 的 ubuntu-latest 真实执行；④方法级参数校验——`@Validated` 控制器上的分页/取值域参数用 `@Min/@Max` 约束，`GlobalExceptionHandler` 新增 `ConstraintViolationException` 与 `HandlerMethodValidationException` 映射（统一 `COMMON_PARAM_INVALID` + 字段明细），新增 `validation.page.*` 双语键。 |
| V3.2 | 2026-11-28 | 编码规范逐条审核整改（mv-coding-standards 全量复核）：①统一包络/错误码体系补齐——新增 `DASHBOARD_FORBIDDEN`、`AGENT_RUN_NOT_CANCELLABLE` 两个精确错误码（替换借用码），Bean Validation 约束全部声明 `validation.{entity}.{field}.{constraint}` messageKey 且中英双语齐备；②持久层——`TemplateView` 改为纯 DTO 载体并去掉 `Page<TemplateEntity>` 跨层出参（消除 Entity 泄露），附件上传/删除改为 S3 网络 IO 在事务外 + `AttachmentTxService` 独立短事务（修复同类自调用致 `@Transactional` 失效），会话消息与列表的 Server/附件查询批量化（消除 N+1），条件验证与仪表盘聚合加上限（`MAX_CANDIDATES=5000`、`MAX_AGGREGATE_ROWS=20000`），新增 `servers(workspace_id,name)` 唯一索引与 `created_by/updated_by` 审计列（Flyway V2/V3，JPA Auditing + `AuditorAware` 自动填充）；③配置——Redis 命名空间修正为 `spring.data.redis.*`（原 `spring.redis.*` 在 Boot 4 下不绑定），运行态 store 写入补 TTL，登录失败加窗口限流（15min/10 次，进程内实现不依赖 Redis）；④国际化——API Key 提示、Agent 工具文案、面板标题改由后端按 locale 渲染；⑤前端——消灭 `any`（17 处改显式类型/`unknown`）、PLAN/BUILD 改 `ToggleButtonGroup`（状态提示不用按钮样式）、清理 52 条零引用词条、5 个列表页查询状态进 URL、补 CSP 响应头与 skip-link、`apple-touch-icon`/`manifest`/OG/Twitter 分享卡与 favicon.ico 兜底接线；⑥工程——CI 改 JDK 21 并新增 `typecheck`/`npm test` 与真实 PostgreSQL+Redis 的 API 冒烟 job，JaCoCo 门禁扩到 `io.mockx.service`（行 65%/分支 45%）与 `io.mockx.security`（50%/25%），E2E `ok()` 断言口径修正为字符串 `"OK"`、rows 嵌套统一为单层；新增 `AgentRunServiceTest`/`UserServiceTest`/`RoleServiceTest`/`ApiKeyServiceTest`/`AuthServiceTest` 覆盖核心失败路径。 |
| V3.1 | 2026-11-27 | 规范对齐第二批：新建 `mockx-common` 模块（统一包络 `ApiResponse`/全局异常处理器/错误码契约三件 `ErrorCode`+`CommonErrorCodeEnum`+`ServiceException`/国际化装配，聚合根组件扫描覆盖）；错误码字符串化——`code` 等于枚举常量名（`MockxErrorCodeEnum` 一场景一码，Service 层资源归属拒绝按资源拆码 SERVER/ATTACHMENT/CONVERSATION/REQUEST_LOG_FORBIDDEN 等），`messageKey` 按 `error.<code>` 派生双语齐备并由单测扫描校验，包络 `code` 类型 int→String（成功 `"OK"`），入口校验失败 `COMMON_PARAM_INVALID` 字段明细进 `data`；认证严格对齐——移除本地注册与自助改密通道（`/api/auth/register`、`/api/auth/change-password` 下线，多用户认证只走 OIDC 联邦登录，本地登录仅面向 env 播种的初始管理员与 e2e 账号），管理员口令改 BCrypt 哈希 env 注入（`MOCKX_ADMIN_PASSWORD_HASH`，改密=改 env 重启，无 UI 改密入口），过期凭据按 `COMMON_SESSION_EXPIRED` 区分映射，新增 Origin 同源守卫过滤器（SameSite=Lax + CSRF 防护双层）；前端同步（登录页注册入口移除、账户菜单改密项移除、错误码表字符串化）；e2e 同步（数字码断言→字符串码、注册/改密用例改为通道移除回归防线） |
| V3.0 | 2026-11-27 | 编码规范全面对齐（未上线窗口）：主数据库切换 PostgreSQL（移除 MySQL 路径与 Utf8mb4 方言，长文本列统一 text，`condition` 列更名 `match_condition`）；引入 Flyway schema 版本化（V1 基线，存量库 baseline-on-migrate，`ddl-auto` 待真实库验证后切 validate）；认证改造为 HttpOnly Cookie 会话 + OIDC 一次性码交换 + IdP 联邦登出（Bearer 保留给 API/e2e 双通道，CSRF 以 SameSite=Lax + CORS 白名单姿态决策）；安全默认值收紧（JWT 密钥/管理员与 e2e 口令移除仓库内默认、CORS 白名单制、E2E 播种默认关闭、密钥缺失 fail-fast）；交付镜像 JDK 8→21 对齐 Spring Boot 4；LLM 客户端迁移 Spring AI 2.1（OpenAI 兼容 starter，网关根地址不含 /v1）；DTO 化 6 处裸 Map 入参、错误码细分（44xxx 角色段 + 脚本执行段）、Bean Validation 文案走 MessageSource 双语、分页 size 统一钳制 ≤100、Redis 遍历 KEYS→SCAN、事务内 Netty bind 外移 + 场景批量装配消除 N+1、actuator readiness/liveness 双探针；错误文案默认语言调整为 zh-CN（messages.properties=zh、messages_en_US=en）；role 单一事实源收敛（删除死枚举 UserRole，角色改名补引用检查） |

## 1. 总体架构

### 1.1 分层模型

| 层 | 概念 | 职责 |
|----|------|------|
| 协议服务层 | **Server** | 一个真实的协议服务实例：监听端口、协议栈、连接/会话/心跳、控制报文、编解码、基础错误处理 |
| 业务定义层 | **Endpoint** | 一个业务接口 / 信令：定义业务路由、输入输出契约和响应模式（`SCENE` / `SCRIPT`） |
| 场景响应层 | **Scene** | Endpoint 下的一个业务场景：定义匹配条件 `condition` 与响应数据 `responsePayload`；空条件可作为默认场景 |

请求处理流程：`协议控制面（内置）→ 命中 Endpoint（业务路由）→ 按响应模式执行 Scene 匹配或 API 进程内脚本 → 构造并回写协议响应`。脚本由 API 进程通过 `ScriptEngineManager` 执行，不存在独立 Worker。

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

- **三级资源**：Server → Endpoint → Scene，全部归属 Workspace；模板可实例化为 Server。
- **多租户工作区**：非 admin 用户所有数据按 `X-Workspace-Id` 头隔离；admin 跨工作区只读。
- **配置生效语义**：HTTP/WebSocket/DIAMETER/SMPP/LDAP/RADIUS 支持配置热加载；CoAP/SNMP 为启动快照，Endpoint/Scene 变更需重启生效（UI 显式提示，见 PRD F07）。
- **用户 / 角色**：**权限树**（`permissions` 表，版本化种子数据，见 `V11__seed_permissions_and_roles.sql`）是核心——三层结构「域目录 → 页面 → 操作」：页面节点 = 一个页面的读权限且**同时是菜单节点**（前端导航由后端下发，不再另立菜单树），操作节点 = 一个写操作（一接口一点）；权限码形如 `server:detail:update`，前后端共用同一标识，后端入口层统一 `@PreAuthorize("hasAuthority('…')")`、前端 `can('…')`；授权判定为**精确匹配**，不递归祖先节点。原先的 `Permission` 枚举已下线（权限点改为种子数据，不再由代码枚举维护）。角色是实体（`roles` 表，`User.role` 字符串挂接），ADMIN / USER 为系统内置（`V11` 迁移播种，锁定），自定义角色支持 CRUD（删除/改名有引用保护，防止存量用户 role 悬空）；权限变更对角色用户下次请求即时生效。Workspace 成员角色枚举仅 EDITOR / VIEWER，Owner 由 `Workspace.creator` 派生、不入成员表。
- **认证与会话**：浏览器凭据为 HttpOnly 会话 Cookie（`mockx_session`，SameSite=Lax，token 不落前端存储）；OIDC 登录经一次性码（60s 单次）交换 Cookie，登出联动 IdP `end_session_endpoint` 联邦登出；API 客户端/e2e 走 `Authorization: Bearer` 双通道，与 Cookie 同一 JWT 黑名单校验。**多用户认证只走 OIDC 联邦登录**（V3.1，V3.7 收口）：本地注册与自助改密通道已移除，本地密码登录**无条件**仅面向 env 播种的初始管理员与 e2e 账号（不再保留「未配置 IdP」豁免；初始管理员口令以 BCrypt 哈希 `MOCKX_ADMIN_PASSWORD_HASH` 注入，改密 = 改 env 重启，无 UI 改密入口）；e2e 多用户隔离用例经专用令牌通道 `POST /api/auth/e2e/token`（`MOCKX_E2E_PASSWORD` 门禁，仅 `MOCKX_E2E_ENABLED=true` 时提供）为管理员建号账号签发令牌；登录失败统一 `COMMON_LOGIN_FAILED` 不区分「用户不存在」与「密码错误」，过期凭据按 `COMMON_SESSION_EXPIRED` 区分映射；写端点 CSRF 防护为 Origin 同源守卫过滤器 + SameSite=Lax 双层（非浏览器请求无 Origin 头自然放行）；JWT 密钥、管理员哈希与 e2e 口令全部经环境变量注入，缺失即拒绝启动；CORS 仅显式白名单放行。
- **错误码契约（V3.1）**：统一包络 `code/message/data`，`code` 为字符串——成功 `"OK"`，失败取错误码枚举常量名；`ErrorCode` 接口（`HttpStatus status()` / `code()` / 派生 `messageKey()=` `error.<code>`）是 `ServiceException`、全局异常处理器与文案解析共同依赖的唯一类型；无业务归属码收敛于 common `CommonErrorCodeEnum`（六个标准 `COMMON_*` 码：INTERNAL_ERROR/PARAM_INVALID/UNAUTHORIZED/SESSION_EXPIRED/LOGIN_FAILED/FORBIDDEN，附加 404 兜底码 `COMMON_NOT_FOUND` 承接未匹配路由），业务码 `MockxErrorCodeEnum` 一场景一码且 Service 层资源归属拒绝按资源拆业务码（不以 COMMON_FORBIDDEN 统一吞）；文案键 `error.<code>` 在 `messages_zh_CN/messages_en_US` 双语同批补齐，全集唯一性与双语齐备由单测扫描校验（`ErrorCodesTest`/`ErrorMessageKeysTest`）；入口校验失败映射 `COMMON_PARAM_INVALID`，字段级明细列表放包络 `data`。
- **分页契约（V3.1）**：列表端点响应载荷为 common 固定分页结构 `Page<T>`（与包络同级，字段固定 `rows`/`total`，包络 `data` 直接为本结构，`page`/`size` 不回显）；分页参数作普通查询参数进列表端点（`page`/`size`/`sort`，size 统一钳制 ≤100）；Spring `Pageable`/`Page<T>` 止步 Service 内部消费（`var` 推断承接 repository 返回值），不出 Service 签名。主资源集合（servers/users/templates/endpoints/scenes 分页端点）走 `page`/`size` 分页；子资源全量列表（某 Server 的 Endpoint/Scene、Workspace 成员、API Key、会话/消息/附件列表）响应同样包 `Page` 结构但 `rows` 全量返回、`total=rows.size()`——**分页豁免记录**：此类集合规模受业务约束（单服务器配置/单会话消息量级），暂不分页，超规模时再引入分页参数。**载体契约（V3.7 收口）**：行元素统一 `${Action}${Entity}Row`（`ListServerRow` 等，`XxxView`/裸 `XxxRow` 已清零）；单对象响应用字段承载（`GetServerResponse` 内 `server` 字段），字典类端点（`/scripts/languages`、`/roles/permissions`、`/diameter/dictionary`）同样包 `ListXxxResponse` 载体；仅 `GET /api/dicts/{enumName}` 按规范固定形态返回 `[{value,label}]` 裸数组。
- **对话与附件**：归属创建者私有；附件解析状态 `PENDING` / `PARSING` / `READY` / `FAILED`。
- **删除级联与逻辑删除（V3.7）**：13 张无业务唯一键的实体表（endpoints/scenes/templates/template_endpoints/template_scenes/conversations/conversation_messages/mock_plans/agent_runs/agent_run_operations/attachments/workspaces/workspace_members）统一 Hibernate `@SoftDelete`（`deleted` 布尔列，V13）；级联删除经派生 `deleteBy` 方法（load-then-remove）落软删标记，全部在删除方 `@Transactional` 事务内。带业务唯一键的表（servers/roles/users/api_keys/permissions）与 request_logs 保持物理删除——软删行会占住唯一键槽位阻碍同名重建，日志保留期清理是硬删契约。删除 Server 时级联清理 Endpoint/Scene、附件 DB 行与该 Server 的 AI 数据（`AiDataCleanupService`）；Netty 停机、缓存清理与 OSS 对象删除一律 `afterCommit` 回调（事务提交后才做网络 IO）；删除 Workspace 复用同一清理逻辑且不设条数上限（防漏删孤儿）。会话分页查询以 `exists` 关联 `servers` 表排除历史孤儿会话（V2.9）。
- **审计**：操作与 mock 流量分开落库；AI Agent 的「方案 → 执行」全程以 AgentRun（含 Operations）留痕；MockPlan 为纯方案文档、无状态机，关联 BUILD run COMPLETED 即视为落地。
- **Agent 模型**：run 仅持 `mode`（PLAN 产出计划草案 / BUILD 落地配置），Agent 域内无 permission 概念；权限边界在平台 API 层（`CONVERSATION_*` 权限守卫会话/计划端点），工具面随 mode 裁剪——PLAN = `get_server_info` + `submit_mock_plan`（只读 + 草案），BUILD = 端点/场景 CRUD（端点内会话收敛为该端点场景读写）。
- **Mock 范围原则（V2.8）**：服务端 Mock 只针对被测系统依赖的外部业务服务端，V1 范围为八协议（HTTP/HTTPS、WebSocket、LDAP、RADIUS、SMPP、Diameter、SNMP、CoAP）；MQ/FTP/Kafka 等基础设施与 MQTT Broker 不做 Server Mock（MQTT 已移除，存量数据由启动期迁移级联删除，见 §4）；模拟终端主动请求的客户端/终端模拟属后续独立产品线，详见 PRD §2.1。

## 3. 权限模型（裁决口径）

- **ADMIN 为纯管理角色**：只保留管理运营 + 全平台只读浏览（用户/角色管理、SERVER_VIEW_ALL、平台仪表盘、日志/审计、模板查看），**不含任何业务写权限**——不能建工作区/服务器/对话/模板，不能启停他人服务器，不能管理 API Key。业务操作一律使用普通用户账号（管理员账号与日常业务账号分离）。
- 实现要点：`V11` 种子中 ADMIN 权限集收缩；`WorkspaceService.create/requireWrite` 与 `ConversationService.createConversation` 服务层守卫（ADMIN_CANNOT_CREATE_* / ADMIN_ONLY_VIEW）；`PermissionResolver.resolveWithWorkspace` 对 ADMIN 不叠加工作区成员权限；模板删除仅限所有者。
- 行级语义：`canOperate` 回归纯 `canWrite`——admin 无行级操作按钮。
- **删除保护**：被引用实体拒绝删除（角色被用户引用）；系统内置实体（`is_system`）加锁（后端 403 双保险）。
- 前端入口级：无权限不渲染（`Protected` / `can(permission)`）。
- **权限点组织**：权限点为一棵三层树（域目录 `DIRECTORY` → 页面 `PAGE` → 操作 `ACTION`），页面节点即控制台菜单项，前端导航由 `GET /api/auth/me` 的 `navigation` 字段驱动；种子数据版本化（Flyway `V11` 幂等 upsert，新增权限点一律追加新脚本），无运行时管理入口。

## 4. 环境依赖与集成

`application.yml` 默认指向本机（`127.0.0.1`），实际地址与凭据全部通过 `MOCKX_*` 环境变量注入（见 `.env.example`）：

| 服务 | 默认地址 | 说明 |
|------|------|------|
| PostgreSQL | `127.0.0.1:15432/mockx（示例）` | `ddl-auto: update`（`MOCKX_DDL_AUTO` 可覆盖），业务数据重启保留 |
| Redis | `127.0.0.1:6379（示例）` | token 黑名单、Server 缓存 |
| OSS/MinIO | `http://127.0.0.1:9000（示例）` | 附件上传；`S3CompatibleClient` 为 RestClient + 自封装 SigV4（无 MinIO SDK），首次写入前 ensureBucket，上传后回读长度确认 |
| LLM | 默认本地 LiteLLM 网关 `http://127.0.0.1:4000`（根地址，Spring AI 自动拼 `/v1/chat/completions`） | 兼容 OpenAI 协议；`MOCKX_LLM_BASE_URL` / `MOCKX_LLM_API_KEY` / `MOCKX_LLM_MODEL` 覆盖 |

**LLM 语义**：默认模型 `agnes-3.0-flash`（文本+图像双模态，vision 开箱即用）；换非 vision 模型需同步 `MOCKX_LLM_MODEL_INPUT=text` 使能力声明与上游一致。上游瞬时故障（429/5xx/传输失败）按指数退避+抖动重试，上限 `MOCKX_LLM_RETRY_MAX_ATTEMPTS`（默认 3）、基距 `MOCKX_LLM_RETRY_BACKOFF_MS`（默认 500ms）；参数错误与鉴权失败不重试；耗尽后按场景码返回（`LLM_UPSTREAM_RATE_LIMITED/UNAVAILABLE/TIMEOUT/AUTH_FAILED`），不落 500。

**数据库选型**：统一 PostgreSQL 16+（团队基线库，数据源由 `MOCKX_DATASOURCE_URL/USERNAME/PASSWORD` 覆盖；本机公共 infra 默认 `127.0.0.1:15432`，或经 `docker-compose.infra.yml` 拉起）。长文本与 Map 型 JSON 字段统一映射 `LONGVARCHAR`（PostgreSQL=`text`），不使用 `@Lob`（避免 PostgreSQL `oid` 的事务内读取约束）；运行态快照热刷 `ServerManager.apply` 由 Service 的 `afterCommit` 回调触发，本身无活动事务，故以 `REQUIRES_NEW` 独立只读事务读取 Endpoint/Scene。e2e 直连数据库默认 `MOCKX_DB_VENDOR=postgres`。

**数据生命周期**：默认 `ddl-auto=update`，重启后业务数据保留；初始管理员账号经 `MOCKX_ADMIN_USERNAME/MOCKX_ADMIN_PASSWORD_HASH`（BCrypt 哈希）环境变量注入（管理员缺失且未配置哈希时拒绝启动，`AdminInitializer` 幂等播种）；e2e 测试账号默认不播种（`MOCKX_E2E_ENABLED=true` 且配置口令时才创建）；内置模板（V15）与 Diameter AVP 字典（V16）为版本化迁移种子，幂等播种、不覆盖已有行，应用侧不再有 `TemplateSeeder`。一次性开发/测试环境可设 `MOCKX_DDL_AUTO=create-drop` 恢复清库语义。e2e conftest 在无工作区时自动创建 `E2E-默认`。

**协议范围迁移（V2.8）**：`config/ProtocolScopeMigration`（ApplicationRunner，`@Order` 先于 `ServerStartupInitializer`）启动时幂等删除历史 MQTT 资源：servers/endpoints/scenes/request_logs/attachments（DB 行，OSS 对象不清，与既有删除行为一致）及关联 conversations/conversation_messages/agent_runs/agent_run_operations/mock_plans，并删除 `protocol='MQTT'` 的 templates。AI 域各表 `server_id` 为 NOT NULL、无引用可置空，故随级联删除，该语义已于 V2.8 修订确认。迁移整体在事务内执行；Server 缓存清理为尽力而为，Redis 不可用只记录告警、不中断迁移或阻止启动。白名单外协议（含 MQTT）的拒绝语义统一为 400/`PROTOCOL_NOT_SUPPORTED`(40029)：创建/更新走协议枚举 JSON 绑定失败映射（`GlobalExceptionHandler`），导入/列表筛选/模板导入为显式校验。

端口约定：后端 9878、前端 9879；e2e 动态端口池 18100-18599。

**存活探测**：`GET /api/health` 无需认证，返回 `{"code":"0","message":"OK","data":{"status":"UP"}}`；不访问数据库、Redis、OSS 或 LLM，供容器编排与监控探活使用。

## 5. 前端设计体系

- **设计基准**：[minimals.cc](https://minimals.cc)（设计令牌实测优先）；组件细节参考上游开源仓库 [minimal-ui-kit/material-kit-react](https://github.com/minimal-ui-kit/material-kit-react)（MIT，不在仓库内）。
- **关键文件**：

| 文件 | 内容 |
|------|------|
| `mockx-web/src/theme.tsx` | 色板/字体/阴影/组件覆写（minimal 绿 `#00A76F` 体系，Public Sans） |
| `mockx-web/src/app/Shell.tsx` | 布局外壳（侧栏/头部/工作区空态） |
| `mockx-web/src/app/HeaderPopovers.tsx` | 工作区/搜索/账户/语言四个 popover |
| `mockx-web/src/components/Minimal.tsx` | Logo/Scrollbar/Sparkline/通知中心 |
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
4. 控件高度分三档：**工具栏/工作对话框字段 40px**（`MuiTextField/MuiSelect` 主题默认 `size:"small"`）· **登录/注册大字段档 56px**（AuthPage 显式 `size="medium"`，低频仪式感页面保留 minimals 大字段语法）· **密集编辑器（dense-editor）行内紧凑档**。宽度：下拉 150（易截断的长枚举字段用 160，如协议参数 PDU、COAP 方法）· 搜索 260 · 日期 180。（2026-10-21 调整：下拉新增 160 档——SNMP PDU/COAP 方法等长枚举在 150px 实测截断；2026-10-06 调整：原「对话框 56px 主档」按用户反馈改为 40px 紧凑档——工作对话框是高频效率工具，非展示页。）
5. 对话框的宽度与布局以**视觉效果为验收标准**（2026-10-07 修订，替代原「宽度跟内容走」）：打开第一眼应当是一张饱满、有节奏的卡片——无大片空白、无细长条、行列有节奏。字段分析（短字段语义配对、长内容整行）是**手段**，视觉均衡才是**标准**；默认参考值 sm(600)/md(960) 仅作起点，允许按观感调整，走查以截图为准。反例：960px 单列排 40px 小字段（细长条）；反之，两三个字段的表单若 600px 下留白均衡，也无需强配对。
6. 搜索类输入一律 placeholder+图标，**不用浮动 label**。

### 6.2 状态 × 操作矩阵（有状态实体必定义）

每个有状态实体先画"状态 × 允许操作"表，前端禁用 + 后端守卫**双层**实现：

| 实体 | 状态 | 禁止的操作 |
|------|------|-----------|
| Agent run | RUNNING | 同会话再发消息/再起 run（43006，PLAN/BUILD 全模式互斥） |
| Server | RUNNING | 直接删除（自动停机）；改连接需重启提示 |
| User | DISABLED | 登录、操作；其运行中服务器自动停止 |

> MockPlan 无自有状态（V2.7 去状态化）：展示状态从最新关联 BUILD run 派生（RUNNING→执行中 / COMPLETED→已落地 / FAILED→失败可重试 / 无 run 或 CANCELLED→待执行）；执行入口 = `POST .../mock-plans/{planId}/execute`。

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

## 7. 测试体系

| 套件 | 位置 | 定位 |
|------|------|------|
| Java JUnit | `mockx-service/src/test` | 协议 wire 级闭环（8 协议真实客户端回环 + 故障注入/代理/长尾），`mvn test` |
| Python e2e | `e2e/mockx_full_suite` | API 控制面 + Playwright UI + 一致性门禁 + 核心旅程走查，清单见 [TEST_CASES.md](../e2e/mockx_full_suite/TEST_CASES.md) |
| 一致性/像素门禁 | `e2e/mockx_full_suite/ui` | 几何/标注一致性（三档制）+ 像素基线回归，详见 e2e README |
| Node 原生验证 | `e2e/native_verify` | 零依赖全链路验证（功能/运行时/集成/质量 + AI 全链路），`node e2e/native_verify/run.mjs` |

关键约定：测试数据一律 `E2E-` 前缀（名字 + 工作区），会话级 fixture 自动清理；端口池 18100-18599，`alloc_port` 实时查 DB + netstat + bind 三重防冲突；LLM 相关测试 429 时自动 skip。运行方式见 [e2e README](../e2e/mockx_full_suite/README.md)。

## 8. 已知限制与待办

1. **后端长跑静默死亡**：20+ 分钟高压回归尾段偶发进程无日志消失（疑似内存压力），重启即恢复；已加 `-XX:+HeapDumpOnOutOfMemoryError` 抓现场，待加内存监控定位根因。
2. **SNMPv3 未实现**（USM 用户/引擎 ID/认证加密为独立特性，需要时单独立项）；SNMP Trap/Inform 已实现。
3. **交互态审计**（聚焦环/hover/禁用态一致性）待补；像素门禁只覆盖基线页面，不覆盖全部状态组合。
4. LLM 免费额度限流：AI 相关测试连续多轮会耗尽额度（429 → skip）。
