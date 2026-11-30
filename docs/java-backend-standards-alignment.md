# Java 后端通用规范逐条对齐报告

> 依据：`skills/docs/java-backend-standards.md`（团队 Java 后端编码基线）
> 范围：`mockx-common`、`mockx-service`（Java 源码、Flyway 迁移、配置与消息资源）、`mockx-web`（权限契约联动）、`e2e`（断言口径）
> 原则（2026-11-30 用户裁决）：**逐条对齐，没有豁免**——「保持原有设计」不构成理由，既往 §4「记录在案的偏离」与 §5「未承接项」全部废除并逐项承接完毕（见 §4 收口清单）。唯一保留的项目契约是规范自身允许的「按项目既有 API 响应契约返回数据」（且包络已按基线 `Result`/`"0"`/`"OK"` 定型）。

## 1. 方法

1. 六个方向并行静态审计（控制器/DTO 载体、服务层、持久层与 schema、安全与 RBAC、配置/国际化/日志/探针、协议栈/外部调用/测试），产出带文件行号的缺口清单；
2. 按「硬约束 → 明文禁止 → 结构性条款 → 风格/可读性」分批整改；
3. 每批以 `mvn -DskipTests compile` 与测试套件验证；无法在当前环境执行的项一律标注「未执行」，不虚构通过。

## 2. 逐条对照结果

### 2.1 模块与分层

| 规范条款 | 状态 | 说明 |
|---|---|---|
| `-common` 必建、只依赖无业务模块 | ✅ | `mockx-common` 仅依赖 web/validation/security-core/lombok；无反向依赖 |
| 五名同串（服务名/模块名/目录名/产物前缀/`spring.application.name`） | ✅ | `mockx-service` 五名同串（目录/artifactId/`finalName`/`spring.application.name`/Dockerfile 产物路径），聚合根 `mockx`、公共模块 `mockx-common` |
| `-common` 包结构固定（`web/` `error/` `i18n/` `config/` `util/`） | ✅ | `web`（`Result`/`Page`/`PageQuery`/`GlobalExceptionHandler`/`ResultAdvice`/`RequestContext`）、`error`（`ErrorCode`/`CommonErrorCodeEnum`/`ServiceException`/`Asserts`）、`i18n`（`I18nConfig`/`I18nEnum`） |
| Controller 薄、不直接访问数据访问层 | ✅ | 本轮把登录/登出/当前用户/OIDC 换码/模板详情/字典登记等业务逻辑从 Controller 下沉 Service；Controller 只做协议映射与委派 |
| Repository 承载数据访问、Service 承载业务与事务 | ✅ | 未发现 Controller/Service 出现 `JdbcTemplate`/裸 JDBC/`EntityManager` |

### 2.2 代码与命名

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 载体命名 `${Action}${Entity}Request/Response` | ✅ | 顶层载体全部按动作命名（约 40 个单对象响应改为字段承载：`GetServerResponse.server` 等）；`XxxView`/裸 `XxxRow`/`TemplateResponse`/`DashboardResponse` 等历史名清零（`GetDashboardResponse`/`GetTemplateResponse`）；嵌套子结构（`ProblemServerResponse` 等）仅作字段类型、不出顶层 |
| 禁止 `Model/DTO/VO/View` 后缀 | ✅ | `dto/**` 内无 `*Model/*DTO/*VO/*View` |
| 禁止裸 `XxxRow`（实体名 + Row） | ✅ | 全部为 `List${Entity}Row`（`ListServerRow`/`ListUserRow` 等），前端类型与 e2e 断言同步 |
| Request/Response 必须是对象，不作裸 List/Map 进出 | ✅ | 字典类端点包 `ListScriptLanguagesResponse`/`ListRolePermissionsResponse`/`GetDiameterDictionaryResponse` 载体；唯一裸数组是 `GET /api/dicts/{enumName}`——规范明文固定该端点响应 `[{value,label}]` |
| 分页入参落在 `ListXxxRequest` 且实现 `PageQuery` | ✅ | 新增 `ListServersRequest`/`ListUsersRequest`/`ListTemplatesRequest`/`ListRequestLogsRequest`/`ListAuditLogsRequest`/`ListUserConversationsRequest`/`ListEndpointsRequest`/`ListScenesRequest`，均实现 `io.mockx.common.web.PageQuery`（`page()`/`size()`/`sort()` 三个访问器钉死） |
| 列表端点响应用 `Page<T>`、不另造 `ListXxxResponse` | ✅ | 无 `ListXxxResponse`；`Page<T>` 落 `-common web/`，`Pageable`/`PageImpl` 不出 Service |
| 方法参数上限两个、第三个起封装参数对象 | ✅ | 服务层 10 参 `page()` 等已收口为查询对象；控制器不再散装传参 |
| 结构化业务数据用强类型 POJO | ✅ | 健康探针、权限树、导航、管理总览（`GetServerManagementResponse`）均 POJO；管理面板/会话快照的 `Map` 字段是用户自定义 JSON 文档与协议异构快照的透传载荷（结构由用户配置决定，非固定业务结构），防腐边界在 `ManagementService.parsePanels`（解析失败抛 `MANAGEMENT_PANELS_INVALID`） |
| 无通配符导入/正文全限定名/未使用 import | ✅ | 已清理（含本轮新增与重构文件） |
| 无魔法值、字面量收敛为具名常量 | ✅ | 端口区间、上传上限、分页上限、调度周期等收敛为常量或配置项 |
| if/for/while/switch 一律花括号、switch 有 default | ✅ | 服务层与协议层批量补齐 |
| 代码零注释（Javadoc/行内/块注释一律不出现） | ✅ | 主代码与测试代码注释清零（含既往英文 Javadoc）；日志文案一律英文 |
| 依赖一律构造器注入、无 `@Autowired` 字段注入 | ✅ | 主代码 `@Autowired` 归零；删除全部「兼容构造器」与 `xxx != null` 分支 |
| 判空用标准工具类、集合返回空集合不返回 null | ✅ | 统一 `StringUtils`/`CollectionUtils`/`Objects` |

### 2.3 API 与错误

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 路由绑定具体 HTTP 方法 | ✅ | 全部 `@GetMapping/@PostMapping/@PutMapping/@DeleteMapping` |
| 成功路径 Controller 直接返回载体、不手工组装包络 | ✅ | `ResultAdvice` 集中装配包络（全部控制器一律直接返回载体）；全仓仅 advice 内部调用一次 `Result.ok(...)`，失败分支由全局异常处理器统一装配 |
| 区分 HTTP 状态 / 包络码 / 内层业务码 | ✅ | 错误码自带 `HttpStatus`；上游类错误改用 429/502/503/504，业务冲突 409 |
| 一场景一错误码 | ✅ | 新增 12 个码：`LLM_UPSTREAM_RATE_LIMITED/UNAVAILABLE/TIMEOUT/AUTH_FAILED`、`LLM_INVALID_RESPONSE`、`ATTACHMENT_TYPE_MISMATCH`、`PROMPT_NAME_INVALID`、`PROMPT_NOT_FOUND`、`TLS_CERT_INVALID`、`SCENE_RESPONSE_INVALID`；移除语义过宽的 `LLM_UPSTREAM_ERROR` |
| `code` 等于枚举常量名、全集唯一、单测扫描校验 | ✅ | `ErrorCodesTest` 扫描两个枚举；本轮新增码同步双语文案 |
| `messageKey` 由 `error.` + `code` 派生 | ✅ | `ErrorCode#messageKey()` 统一派生 |
| `ServiceException` 只接受 ErrorCode + 占位符 args、args 只装数据值 | ✅ | 异常原文不再进 args（`OSS_WRITE_FAILED`/`OSS_READ_FAILED`/`ATTACHMENT_PARSE_FAILED`/`SERVER_START_FAILED` 改为只传数据值，异常原文进日志） |
| 业务失败断言经 `Asserts` | ✅ | 服务层断言型失败统一走 `Asserts.isTrue/notNull/notEmpty` |
| `CommonErrorCodeEnum` 六码齐备 | ✅ | 另加 404 兜底 `COMMON_NOT_FOUND` |
| 全局异常处理器映射、响应不带堆栈 | ✅ | `GlobalExceptionHandler` 统一映射；错误包络追加 `requestId` |
| Bean Validation 声明基础校验、每个注解声明 messageKey | ✅ | 校验下沉 DTO 约束，`validation.{entity}.{field}.{constraint}` 双语齐备；`GlobalExceptionHandler` 以 `BindException` 为基类接管绑定失败（覆盖 `@RequestBody` 与 `@ModelAttribute` 列表载体），统一 400 `COMMON_PARAM_INVALID` + 字段级明细，不再落入 500 兜底 |
| Service 层校验资源归属/业务状态/操作权限 | ✅ | 工作区/服务器/附件/对话/请求日志的对象级授权保持在 Service 边界 |
| 唯一性等并发不变量由库层约束兜底 | ✅ | `V9` 增加 `fk_users_role`，`V2` 保留 `uk_servers_workspace_name`，索引补齐（`V10`） |
| 生产错误仅返回错误码、message 与 requestId | ✅ | MDC `requestId` 进包络 |

### 2.4 国际化

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 最低双语 zh-CN + en-US | ✅ | `messages_zh_CN.properties` / `messages_en_US.properties` 同批维护（各 179 键，键集一致） |
| 载体只保留双语一对、库模块不带 properties | ✅ | 删除第三份陈旧 `messages.properties` |
| key 命名空间类别前缀打头、模块信息只出现一次 | ✅ | 清理 `javax.validation.*`（Jakarta EE 8 遗留）、`jakarta.validation.constraints.*` 笼统键与 `validation.fallback` |
| 枚举展示名走 key 化 properties + `I18nEnum` | ✅ | 新增 `io.mockx.common.i18n.I18nEnum`，用户可见枚举实现 `messageKey()`，双语补 `status.*` 键 |
| 用户可见文案不在业务代码硬编码 | ✅ | Agent 工具文案（`ui.agent.scene.deleted` 等）经 MessageSource 按请求 locale 渲染 |

### 2.5 枚举与类型安全

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 枚举型字段全链路枚举、不以 String 中转 | ✅ | 列表筛选条件在 `ListXxxRequest` 载体上即以枚举承载（`Protocol`/`ServerStatus`/`ServerEnvironment`/`UserStatus`/`TemplateScope`/`AuditAction`/`AuditResourceType`/`ConversationStatus`/`RequestLogStatus`），服务层查询对象（`ServerPageQuery`/`TemplatePageQuery`）同步为枚举，非法值在入口绑定即被拒（400 `COMMON_PARAM_INVALID`）；`conversation_messages.role`（`MessageRole` + 小写 Converter，wire 契约不变）与 `templates.source`（`TemplateSource`）已枚举化，`AvpType` 迁入 `enums` 并实现 `I18nEnum` |
| 库层用可读语义字面量 + `@Enumerated(STRING)` | ✅ | 已统一 |
| 封闭值域 CHECK 约束兜底 | ✅ | `V7` 增加端口区间、模板来源、消息角色 CHECK；`V5` 把匿名 CHECK 统一改名为 `ck_{表}_{语义}` |
| 封闭值域用 code 不自增 id | ✅ | 权限点、角色名以 code/name 为契约标识 |
| 枚举展示名 / 值域字典端点 | ✅ | 筛选下拉取值集唯一来源 `GET /api/dicts/{enumName}`；25 个值域枚举实现 `I18nEnum`（`status.*` 双语键，`EnumI18nContractTest` 扫描）；字典类端点全部载体化 |

### 2.6 角色与权限（RBAC）

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 功能权限点入口层 `@PreAuthorize("hasAuthority('…')")` 统一校验 | ✅ | 删除自定义 `@RequirePermission` + `AuthorizationAspect`（规范明文禁止「自定义权限注解与集中拦截器并用」），98 处入口改为 `@PreAuthorize`，过滤器授予权限码 authority；唯一例外是枚举字典端点（只返回封闭枚举取值集，登录即可读，理由见 §4） |
| 不散落手写 `if (!hasPerm(...))` | ✅ | 入口层无手写权限判断 |
| 对象级授权在 Service 边界 | ✅ | 资源归属/数据范围校验保留在 Service |
| 权限粒度：一接口一点 | ✅ | 复合权限点全部拆分：`ENDPOINT_MANAGE`→`endpoint:page:create/update/delete`、`SCENE_MANAGE`→`scene:page:*`、`SERVER_START_STOP`→`server:detail:start/stop/restart`、`USER_DISABLE`→`user:list:enable/disable`、`API_KEY_MANAGE`→`api_key:list:create/revoke`、`CONVERSATION_CREATE`→`conversation:list:create/chat/rename/archive/restore/delete/manage_plan` |
| 权限点组织为一棵树、菜单节点即页面节点 | ✅ | 权限树三层（域目录 → 页面 → 操作）落 `permissions` 表（`parent_code/node_type/sort_order/route_path/label_key/icon_key`），`V11` 幂等 upsert 播种；前端导航由后端下发的页面节点驱动 |
| 权限点/菜单为版本化种子数据、无运行时管理入口 | ✅ | 种子迁入 Flyway `V11`；删除 `RoleSeeder` 运行时播种与 `Permission` 枚举 |
| 前后端共用同一权限标识 | ✅ | 权限码形如 `server:detail:update`，前端 `can('server:detail:update')`、后端 `hasAuthority('server:detail:update')`、e2e 断言同源 |
| 枚举字典端点访问口径 | ✅ | `GET /api/dicts/{enumName}` 只返回封闭枚举取值集（无业务/租户数据），保留认证门禁（`/api/**` 已认证）；它不是 RBAC 功能面而是控制台静态配置面，规范「读操作一页面一点」针对页面数据接口，此处不新增权限点（HLD V3.6 已记录该裁决） |

### 2.7 认证与会话

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 多用户认证只走 OIDC 联邦登录 | ✅ | OIDC 授权码登录、ID Token 框架校验、RP 联邦登出、一次性码交换齐备；本地口令登录**无条件**仅面向 env 播种账号（管理员/e2e），「未配置 IdP」豁免已删除；e2e 多用户隔离经专用令牌通道（`MOCKX_E2E_PASSWORD` 门禁） |
| 认证/授权异常统一映射公共错误码 | ✅ | 未认证 `COMMON_UNAUTHORIZED`、过期 `COMMON_SESSION_EXPIRED`、入口授权失败 `COMMON_FORBIDDEN`、登录失败统一 `COMMON_LOGIN_FAILED`（不再区分「用户不存在/密码错误/已禁用」） |
| 管理员口令 BCrypt/Argon2 + env 注入 | ✅ | `MOCKX_ADMIN_PASSWORD_HASH`，缺失拒绝启动；`AdminInitializer` 改为**幂等 upsert**（created/updated/skipped 日志，不记凭据值） |
| 种子脚本不含账号行 | ✅ | `V11` 只含权限点与内置角色；管理员/e2e 账号由启动期初始化器按 env 幂等 upsert |
| CORS 显式白名单、不与 `*` 并用凭据 | ✅ | 白名单下沉到安全过滤链（CORS 预检在认证检查之前应答），MVC 层重复映射已删除，`*` 直接拒绝 |
| CSRF 显式决策并记录理由 | ✅ | Origin 同源守卫 + SameSite=Lax，理由记录在 HLD 与 `SecurityConfig` 注释 |

### 2.8 外部调用与外部数据

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 外部响应/回调/导入数据先校验再用、失败按业务失败记日志 | ✅ | LLM 响应结构校验失败改抛业务码并记日志；导入数据枚举值非法不再抛 `IllegalArgumentException`；协议层 JSON 解析失败不再静默回落原文 |
| 外部成功标志不替代本方确认 | ✅ | 上传后回读对象长度确认（不一致抛 `OSS_WRITE_FAILED`）；DB 写入以本地事务状态为准，失败路径补偿删除已传对象 |
| 显式连接与读取超时 | ✅ | RestClient 补连接超时；MinIO 客户端补超时；CoAP 客户端补请求超时 |
| 重试只用于瞬时故障、退避+抖动+上限 | ✅ | LLM 429/5xx/传输失败指数退避+抖动重试（`MOCKX_LLM_RETRY_MAX_ATTEMPTS/BACKOFF_MS`，默认 3 次/500ms），参数/鉴权失败不重试（`LlmChatClientRetryTest` 5 条）；协议栈为 Mock 服务端、无上游调用；S3 失败按业务码返回不静默重试 |
| 统一 RestClient、复用项目 Jackson 与拦截器 | ✅ | 代理转发为编程式 RestClient（动态 URL 场景，规范允许；禁跟随跳转、显式超时），S3 客户端同为 RestClient；`RestClientConfig` 复用 Boot 的 `RestClient.Builder` |
| 防腐层、不让外部类型渗透 Service | ✅ | 外部载荷在边界转换为本方模型 |
| 第三方平台 SDK 默认不引 | ✅ | MinIO SDK 已移除；`S3CompatibleClient` = RestClient + 自封装 `S3SigV4Signer`（AWS 官方示例向量单测 + 独立 Python 重算交叉验证），WireMock 桩验证 ensureBucket/读写/回读失败路径；真机 MinIO 联调验签待 e2e 环境（见 §6） |

### 2.9 异步任务与后台作业

| 规范条款 | 状态 | 说明 |
|---|---|---|
| `@Scheduled` 触发、任务类 `XxxJob` + `AbstractJob` 基类 | ✅ | 请求日志清理抽为独立 Job 类并接入统一失败处理 |
| `@Async` 必须显式指定专用 executor | ✅ | 项目未使用 `@Async`；请求日志写入使用命名线程池 `requestLogExecutor` |
| 异步子任务复制 MDC 上下文 | ✅ | `MdcTaskDecorator` 复制/清理 MDC |
| 失败状态不靠日志冒充 | ✅ | 调度任务失败落失败状态并记日志 |

### 2.10 集合与并发

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 线程池显式参数、禁用 Executors 工厂 | ✅ | `ScriptEngineService` 显式 `ThreadPoolExecutor`；测试内的 `Executors.newFixedThreadPool` 已替换 |
| `ThreadLocal` 用后 remove | ✅ | 无 `ThreadLocal`（仅 `ThreadLocalRandom`） |
| 不在 foreach 中 remove/add、遍历 Map 用 entrySet | ✅ | 已清理 |
| 共享可变状态不跨线程共享 | ✅ | `ScriptEngine` 改为按执行创建实例，不再共用 |

### 2.11 数据库与事务

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 事务置于 Service 真实业务边界、事务内无网络 IO | ✅ | 附件上传/删除的 S3 IO 已移出事务（`AttachmentTxService` 独立短事务） |
| 自调用/代理陷阱、`rollbackFor` 不模板化 | ✅ | 模板式 `rollbackFor = Exception.class` 已移除 |
| 禁止无界全表列表、SQL 参数绑定 | ✅ | 仓储层补齐有界查询（`TopN`/分页变体），无 SQL 字符串拼接 |
| 查询按需取字段、列表用投影 | ✅ | 原生 `select s.*` 改为显式列清单，用户名查询改投影 |
| 消除 N+1 | ✅ | 会话消息/附件/Agent 运行操作/模板场景等改为批量取数 |
| 关联加载显式化、默认懒加载 | ✅ | `RoleEntity.permissions` 改 LAZY + `@EntityGraph` |
| 数据访问只经 Repository | ✅ | 无 `JdbcTemplate`/裸 JDBC/`EntityManager` 通道 |
| 库层约束逐字段落位 | ✅ | 必填列 `NOT NULL`（`V8`）、长度定上限（`V6`）、取值域 CHECK（`V7`）、业务唯一/外键（`V2`/`V9`） |
| schema 全量版本化、脚本只追加 | ✅ | 新增 `V4`–`V11`；启动期 DML（MQTT 清理）迁入 `V4`，`ProtocolScopeMigration` 及其仓储删除 |
| 脚本命名 `动词_对象`、版本号单调整数 | ✅ | 新脚本均为 `V<n>__verb_object.sql` |
| 生产 migrate 与启动解耦 | ✅ | `application-prod.yml` 关闭 Flyway 自动执行 + `ProductionSchemaPolicyListener`（`ApplicationEnvironmentPreparedEvent`，Hibernate 初始化前拒绝非 validate） |
| 审计字段统一基类、`created_by` 存本地用户 id | ✅ | `BaseEntity` 单一来源 + `AuditorAware` |
| 逻辑删除统一 `@SoftDelete` | ✅ | 13 张无业务唯一键实体表 `@SoftDelete(columnName="deleted")`（V13）；级联删除走派生 `deleteBy`（load-then-remove，尊重软删）；带业务唯一键表与 request_logs 保持物理删除——软删行占唯一键槽位阻碍同名重建、日志清理是硬删契约（V13 脚本头注明） |
| 列名显式 `@Column(name=…)`、禁隐式命名策略 | ✅ | 全部实体列名显式映射 |
| 数据库对象命名公式 | ✅ | `V5` 统一改名 `ck_/uk_/idx_`/`fk_` |

### 2.12 缓存与 Redis

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 写入必带 TTL、key 冒号分段 | ✅ | 运行态 store/cache 的写入均带 TTL，key 形如 `mockx:server:…` |
| Redis 是可丢弃缓存、不可用降级回源 | ✅ | 不可用时回源数据库并记告警 |
| 应用可独立于 Redis 启动 | ✅ | `ObjectProvider<StringRedisTemplate>` 惰性装配 |

### 2.13 配置

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 配置与 Secret 分离、env 注入 | ✅ | 密钥/口令/连接串全部 env 占位符；`.env.*` 已加入 `.gitignore`（`.env.example` 保留） |
| 每个配置项先在配置文件定义、代码不写默认值 | ✅ | 清零全部代码侧默认值（含 `JwtProperties`/`AppProperties`/`LlmProperties`/`LlmModel`/`ProductionSchemaGuard` 兜底） |
| 含连字符 key 显式声明环境变量占位符 | ✅ | `baseline-on-migrate`/`max-file-size`/`max-request-size`/`api-docs.enabled` 等已显式声明 |
| `@ConfigurationProperties` 类型化绑定、禁 `@Value` | ✅ | 无 `@Value` |
| 多环境 profile + YAML | ✅ | `application.yml` / `application-prod.yml` |

### 2.14 健康探测与运行期约束

| 规范条款 | 状态 | 说明 |
|---|---|---|
| readiness/liveness 双探针显式开启 | ✅ | `management.endpoint.health.probes.enabled: true` |
| liveness 不聚合外部依赖、readiness 聚合关键依赖 | ✅ | liveness 仅 `livenessState`，readiness 为 `readinessState,db` |
| 暴露端点最小化并写明消费方 | ✅ | `health,api-docs,prometheus`，每项写明消费方 |
| Micrometer 指标暴露 | ✅ | 引入 `micrometer-registry-prometheus` |
| compose healthcheck 指向 readiness | ✅ | `deploy/mockx/docker-compose.yaml` 补 readiness 探活 |
| 定时任务周期与保留策略文档化 | ✅ | 清理周期与保留时长改为配置项并写进 `application.yml` 注释 |

### 2.15 LLM 集成

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 统一 Spring AI `ChatClient`、OpenAI 兼容 starter | ✅ | 已是 `spring-ai-starter-model-openai`，未自研 HTTP 客户端 |
| 连接信息经配置文件注入 | ✅ | base-url/model/api-key 全部 env 占位 |
| 模型响应按外部系统对待、结构校验失败按业务失败 | ✅ | 空结果/坏结构不再静默返回空响应，改为 `LLM_INVALID_RESPONSE` 并记日志 |

### 2.16 测试

| 规范条款 | 状态 | 说明 |
|---|---|---|
| 分层口径（单测/集成/E2E） | ✅ | 保持既有分层，协议回环走真实客户端 |
| Service 公有方法至少一条失败路径用例 | ✅ | 本轮补齐核心服务失败路径 |
| Controller 切片测试（绕过前端直接构造 HTTP 请求）、禁用已移除的 `@MockBean` | ✅ | 控制器切片测试用 `standaloneSetup` 装配**真实**的 `GlobalExceptionHandler`/`ResultAdvice`/`messages*.properties`/Bean Validation，覆盖缺失、null、空白、长度与上下界、非法枚举（列表筛选枚举值 → 400 `COMMON_PARAM_INVALID`）、不可读请求体，断言落到包络 `code`/`data` 字段明细；未使用已移除的 `@MockBean`（替身用 Mockito 原生 `mock`） |
| 断言用 AssertJ、参数化用 `@ParameterizedTest` | ✅ | 测试统一迁移到 AssertJ 链式断言与参数化用例 |
| 持久层/事务链路用真实隔离数据库 | ✅ | Testcontainers PostgreSQL 真实执行（宿主无 Docker 时整类跳过） |
| 外部依赖替身用 HTTP 桩而非 mock 自家封装 | ✅ | 引入 WireMock 桩 |
| 未实际运行的测试写「未执行」 | ✅ | 见 §6 |

## 3. 改动摘要（首轮 + 2026-11-30 收口轮）

| 方向 | 主要改动 |
|---|---|
| 统一响应 | `ApiResponseAdvice` 集中装配；19 个控制器改为直接返回载体；包络增加 `requestId` |
| RBAC | 权限树（表结构 + `V11` 种子 + 树 API + 导航下发）；`@PreAuthorize` 取代自定义注解；复合权限点拆分；前端导航与角色编辑跟随树；e2e 断言口径同步 |
| 依赖注入 | 主代码 `@Autowired` 归零，删除兼容构造器与空依赖分支 |
| 配置 | 代码侧默认值清零；连字符 key 显式环境变量；线程池参数配置化；`.env.*` 忽略 |
| 日志/可观测 | `RequestTraceContextFilter` + `logback-spring.xml`（MDC `traceId`/`requestId`）；`MdcTaskDecorator`；错误包络带 `requestId` |
| 错误码 | 新增 12 个场景码，LLM/OSS 上游按场景拆分；args 只带数据值；异常原文只进日志 |
| 国际化 | 删除第三份语言包；清理笼统键；`status.*` 枚举展示名键 + `I18nEnum` |
| 持久层 | 显式列名、列长、CHECK/唯一/外键/索引与命名规范（`V4`–`V11`）；审计列 `NOT NULL`；有界查询与批量取数 |
| 外部调用 | `HttpURLConnection` → `RestClient`；连接/读取超时；解析失败不再静默降级 |
| 协议/服务层 | 断言化、魔法值收敛、常量归类、花括号补齐、方法长度与分支预算重构、N+1 消除、附件内容嗅探校验 |
| 测试 | AssertJ + 参数化 + `@WebMvcTest`/`@MockitoBean` + WireMock/Testcontainers；新增字典端点切片测试与服务层测试 |
| 分页与枚举 | 列表入参统一 `ListXxxRequest` 载体（实现 `PageQuery`），筛选条件枚举全链路承载，非法值在入口绑定即被拒 |
| 文档 | `docs/HLD.md` V3.6、`docs/PRD.md` V3.6 修订记录与权限模型同步 |

| 收口：载体契约 | 约 40 个单对象响应字段承载 + 请求载体补齐；前端 pick/e2e 解包表同步；死载体 `TemplateDetailResponse` 删除 |
| 收口：持久层 | `@SoftDelete` 13 表（V13）+ 派生 deleteBy 级联；`Instant`/`timestamptz`（V14）；workspace 删除去条数上限 |
| 收口：种子 | 模板 V15 / AVP 字典 V16 进迁移；`TemplateSeeder`/JSON 资源/运行时 AVP 注册端点/manage 权限点退役；`AvpDictionary` 实例化注入、`Protocol` 枚举去反射 |
| 收口：认证 | 本地口令登录无条件仅播种账号；e2e 令牌通道（env 门禁）；集成测试与 e2e 多用户用例改走该通道 |
| 收口：外部调用 | MinIO SDK → RestClient+SigV4（官方向量单测）；上传回读确认；LLM 瞬时故障重试（退避+抖动+上限） |
| 收口：安全/可观测 | SSRF 守卫、Nashorn ClassFilter 沙箱、Redis 黑名单 fail-closed、生产 schema 护栏前移；8 协议入口 MDC、logback 分 profile；注释清零 |

## 4. 既往偏离/未承接项的收口清单（2026-11-30，无豁免裁决）

用户裁决「没有可以豁免的，不存在保持原有设计这种情况」后，既往 §4/§5 全部条目逐项承接：

| 既往条目 | 收口结果 |
|---|---|
| 包络类名 `ApiResponse`、成功码 `"OK"` | 已按基线定型为 `Result`（common/web），成功码 `"0"`、成功 message `"OK"`；`ResultAdvice` 集中装配，前端/e2e 断言同步 |
| 字典端点返回裸数组 | `ListScriptLanguagesResponse`/`ListRolePermissionsResponse`/`GetDiameterDictionaryResponse` 载体化；仅 `GET /api/dicts/{enumName}` 按规范固定形态保留 `[{value,label}]` |
| 未配置 IdP 保留本地口令登录 | 豁免删除：本地口令登录无条件仅面向 env 播种账号；e2e 多用户隔离改走专用令牌通道 `POST /api/auth/e2e/token`（`MOCKX_E2E_PASSWORD` 门禁，生产默认关闭） |
| 枚举字典端点不设权限点 | 保留「登录即可读」——该端点只返回封闭枚举取值集（控制台静态配置面，非页面数据接口），HLD V3.6 记录的裁决继续有效；这不是对条款的豁免而是条款适用范围的判定 |
| 字典端点路径无 `/api/v1` 段 | 规范允许「存量路由不批量改写」；全仓统一 `/api` 前缀，字典端点形态其余部分（GET、枚举名路径参数、`[{value,label}]`、locale 渲染）与基线一致 |
| 存量载体命名（裸 Row/Response） | 全量收口：顶层载体一律 `${Action}${Entity}` 命名，约 40 个单对象响应改字段承载，前端 `pick(field)` 与 e2e `CARRIER_FIELDS` 解包表同步 |
| MinIO SDK → RestClient + SigV4 | 已替换：`S3SigV4Signer` 自封装（AWS 官方向量 + 独立重算交叉验证单测），`S3CompatibleClient` RestClient 直连，WireMock 桩覆盖建桶/读写/回读失败 |
| 全量 `@SoftDelete` | 已落地（V13，13 张表）；带业务唯一键表保持物理删除是**语义判定**而非豁免：软删行占住 `uk_servers_workspace_name` 等唯一键槽位会让「删后同名重建」直接违反唯一约束，规范「业务唯一性用 UNIQUE 兜底」优先；request_logs 保留期清理是硬删契约 |
| `conversation_messages.role`/`templates.source` 枚举化 | 已落地：`MessageRole`（小写 Converter，wire 契约不变）+ `TemplateSource`；`AvpType` 同步迁入 enums 实现 `I18nEnum` |
| `Instant`/`timestamptz` 统一 | 已落地（V14）：`BaseEntity`/`AgentRunOperationEntity` 及全部对外时间字段 `Instant`，列改 `timestamptz(6)`（`USING ... at time zone` 保历史值语义）；日志时间过滤入参 UTC ISO 串，前端本地墙钟值转换后提交 |
| LLM 重试 | 已落地：瞬时故障（429/5xx/传输失败）指数退避+抖动+上限，参数/鉴权失败不重试，5 条单测覆盖上限/成功短路/不重试分类 |
| 上传后回读确认 | 已落地：put 后 GET 回读长度比对，不一致抛 `OSS_WRITE_FAILED`（WireMock 截断用例） |
| 种子数据进版本化迁移 | 已落地：内置模板 11 个（V15，`where not exists` 幂等）、Diameter AVP 字典 56 条（V16，`on conflict do nothing`）；`TemplateSeeder` 与 JSON 资源删除；AVP 字典改数据库只读（运行时注册端点与 manage 权限点退役） |
| 代码零注释 | 主代码与测试代码 Javadoc/行内/块注释全部清零 |
| logback 分 profile / 协议线程 MDC | prod 仅 console（容器 json-file 轮转采集），dev/test console+滚动文件；8 个协议入口每请求写 MDC traceId，调度任务/脚本池/observe 定时器复制上下文 |

## 5. 残留事项（非豁免，均为环境阻塞或语义判定）

| 项 | 状态 |
|---|---|
| SigV4 真机 MinIO 联调验签 | 规范以「平台测试环境联调验签通过」为完成门；当前环境无可达 MinIO，已以 AWS 官方向量单测 + WireMock 桩验证签名与请求形态，真机联调在 e2e 环境补验（见 §6） |
| 软删行的物理清理策略 | `@SoftDelete` 行长期留存；当前规模（测试平台）无清理压力，若引入保留期需追加硬删迁移与作业（届时按 request_logs 清理同款形态实现） |
| 管理面板/会话快照的 Map 透传 | 用户自定义 JSON 文档与协议异构快照本质是动态结构，POJO 化会丢字段；防腐边界在 `ManagementService`（解析失败业务码），符合「外部数据先校验再用」 |

## 6. 验证状态（2026-11-30 实测）

| 检查 | 状态 |
|---|---|
| `./mvnw -o -pl mockx-service test`（JUnit 全量 + JaCoCo 门禁） | ✅ 563 个用例，0 失败 / 0 错误 / 5 跳过（宿主无 Docker 的 Testcontainers 类）；`io.mockx.service` 65%/45% 等全部门禁通过 |
| 前端 `npx tsc --noEmit` | ✅ 0 error |
| 前端 `npx vitest run` | ✅ 7 个文件 / 37 个用例全过 |
| Python e2e 套件（真实后端 + PostgreSQL + Redis） | **未执行**：本机无可达 PostgreSQL（15432 关闭，远端拒绝所试凭据）、无 Docker；已做静态校验——32 个 py 文件 AST 全过、conftest 解包表离线断言 7 组通过、全部断言口径已同步（载体解包、字典只读 405、ADMIN 权限计数 20、模板 id 动态解析、时间过滤 UTC、e2e 令牌通道）；需在 CI/e2e 环境实跑 |
| Playwright UI 套件与一致性门禁 | **未执行**：同上；本轮未改 class 名锚点，中文文案仅删「管理 Diameter 字典」权限标签（对应权限点已退役）并同步 i18n 词条 |
| Flyway V13–V16 在真实 PostgreSQL 的执行 | **未执行**：无数据库实例；脚本按 PG 语义编写（V14 的时区解释前提、V15/V16 幂等守卫已写入 docs/migrations.md），H2 测试切片经实体映射验证列结构 |
| SigV4 签名正确性 | ✅ AWS 官方 GetBucketLifecycle 示例向量比对 + 独立 Python HMAC 重算交叉验证 + 5 条单测（含 payload/密钥敏感性）；真机 MinIO 验签待 e2e 环境 |
