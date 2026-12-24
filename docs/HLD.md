# MockX 高层设计（HLD）

> 面向开发/维护者。产品语义（定位、用户故事、权限矩阵）见 [docs/PRD.md](PRD.md)；启动与运行见 [README.md](../README.md)；测试套件见 [e2e/mockx_full_suite/README.md](../e2e/mockx_full_suite/README.md)。

## 修订记录
- V2.45（2026-12-23）：**API Key 闭环重造（V37）+ 模板重命名（T1 裁决）**。①API Key（APIKEYS-DESIGN.md）：名称必填（废 default 默认名）、同用户 active 域内名称唯一（业务校验+V37 partial 唯一索引兜底竞态）、重命名（PATCH /api/api-keys/{id}，仅 ACTIVE）、吊销迁移至 POST /api/api-keys/{id}/revoke（DELETE 回归标准物理删除语义，仅已吊销行可删——先吊销再删，防误删留痕）、lastUsedAt 最近使用（X-API-Key 鉴权命中 60s 节流异步落库，吊销前影响面判断唯一依据）；状态机 ACTIVE→REVOKED（终态）→清除，重新启用永久禁止。②模板：PATCH /api/templates/{id} 重命名（SYSTEM 内置不可变 TEMPLATE_IMMUTABLE 108004，改=重新沉淀/导入覆盖）。③审计新事件 API_KEY_RENAME/API_KEY_DELETE/TEMPLATE_RENAME（BUSINESS 族）。④错误码新增 118003/118004/118005。⑤单测过时审计断言清理（方案 E 残留 import/verify）。⑥e2e 新增 test_apikeys_closure.py；既有吊销调用同步新契约。

- V2.44（2026-12-23）：**V2.43 ⑥ 勘误 + 双面菜单定稿**。V2.43 ⑥「管理台无工作区治理」表述有误，勘误：V2.43 所指「管理面没有工作区的概念」= 管理面页面操作不依赖工作区上下文选择（无 X-Workspace-Id 依赖），**工作区监管功能保留**——AdminWorkspaceController/Service 与管理台「身份与组织」组工作区页（全平台分页/成员只读/级联删除/转移）恢复。管理面其余各项（审计行终稿/归属收敛/软删收敛/守卫）不变。双面菜单定稿：管理面四组（概览/身份与组织[用户+工作区]/治理/运维）；用户面权限树 7 页 5 组 + 头部工作区自治入口，工作区自治不占菜单。
- V2.43（2026-12-23）：**数据结构终稿波（V35）+ 审计行语义定稿**。①审计行收敛为「谁·何时·事件·输入·输出」：删 workspace_id/resource_id/resource_name 三列（资源身份在载荷 uri+body 内，工作区归属归资源自身表管，审计不双记），新增 request_payload/response_payload jsonb（对象形入参合并+uri；响应业务 data；denylist 递归脱敏 password/secret/token/key 家族双侧掩码；32KB 封顶）；用户面=我的操作（actor 界定可见性）+ 详情端点 GET /api/audit-logs/{id}；管理面审计全平台无工作区维度。②归属全批收敛：conversation_messages/agent_runs/mock_plans 回归 conversation 单锚（删 server_id/user_id）；servers 删 user_id（可见性归 workspace）；templates scope 归属规则 CHECK 库级化（USER→user_id/WORKSPACE→workspace_id/SYSTEM→双空）。③request_logs 删 workspace_id（工作区维度走 server 子查询/join）。④软删收敛：@SoftDelete 仅保留 servers/endpoints/scenes/templates/conversations/workspaces/attachments，不可变记录与关系表硬删；created_by/updated_by 仅 users/system_settings 保留（TrackedBaseEntity）。⑤守卫补齐：uk_servers_port（全局端口唯一）/uk_workspace_members_user_workspace/uk_agent_run_operations_run_seq。⑥管理面范围裁决：管理台无工作区治理（AdminWorkspaceController/Service 退役，工作区自治归业务面；WORKSPACE_TRANSFER 事件退役为 legacy 值）；角色管理维持 R1' 四值模型。⑦载荷 text→jsonb 七处 + system_settings 时区统一 timestamptz。
- V2.42（2026-12-22）：**审计改造与两端功能设计定稿（UI-DESIGN V1.0）**。①审计管道：AuditWriteFilter 全量兜底 /api/**+/admin-api/** 成功写操作（动作=HTTP 语义+路径动词映射；排除 auth 噪声/MCP 挂账/调试面/失败写），7 处手工埋点退役；resource_type 枚举扩 API_KEY/TEMPLATE/ATTACHMENT/CONVERSATION（列无 CHECK 免迁移）。②两端分工：用户面「工作区变更历史」+管理台「治理检索」；审计保留期 90 天（audit.retention_days 热改）+AuditCleanupJob 日清。③公告功能退役：AdminM2Controller 端点/AnnouncementService/Entity/Repository/V32 drop 全链路删；管理台菜单 6→5。④用户面导航分组折叠（groupLabelKey 补数据）+重排（API 密钥提前、audit 改「变更历史」）。⑤Shell 收起态展开按钮箭头化（Logo compact 无展开暗示，用户实测找不到恢复入口）。⑥全站复制 execCommand 兜底（HTTP 非安全上下文 navigator.clipboard 缺失，公测 Copy key 失效）。纪律新增 §6.10。
- V2.41（2026-12-21）：**开放推广批次**。①会话 Cookie Secure 标志独立配置 mockx.app.session-cookie-secure（缺省 false 支持 HTTP 直连；HTTPS 部署显式 true；env MOCKX_APP_SESSION_COOKIE_SECURE）——原从 base-url 推断，缺省占位值 https://mockx.cn 致 HTTP 部署误发 Secure Cookie，Chromium 拒收使非 localhost 访问登录态失效（112 实证 cookies=[]）。②死配置清理：base-url 全代码无消费点，AppProperties/yml 同删（零包袱）。③多用户冒烟 8/8：注册即登录、个人工作区同事务、跨用户端口冲突拒绝、工作区隔离、邀请成员、被邀请者可见共享区、成员读属主服务（X-Workspace-Id 头语义）。④启动恢复实证：容器重启后 DB RUNNING 服务引擎监听自动拉起（8081 数据/8082、3868 端口监听实证）；直接 SQL 改场景数据绕开 afterCommit apply 致运行快照残留旧优先级——运维改库须重启对应服务（写入 MOP）。⑤推广材料：docs/TEAM-ONBOARDING.md（成员指南：账号/网页用法/AI 客户端 MCP 接入/两种形态/规范给法/边界）+ docs/DEPLOY-MOP.md（部署升级 HTTPS 切换/值班须知）。
- V2.40（2026-12-21）：**delegate 形态三修（112 实测连环钉死）**。①generate_mock 支持无 serverId 自动建服务（name/protocol/port 可选，缺省 HTTP+自动分配空闲端口，ServerService.findFreePort 开放复用）——delegate 形态原不能 create_server 又要求 serverId 已存在，新用户无法起步。②plan 契约对账：executeMockPlan 后确定性补齐 plan 定义而 BUILD run 漏落的场景（agent 只建端点漏场景，dryRun 同链验证匹配器无恙）——plan 是契约，落地不依赖 agent 自觉。③SceneService 单点归一+钳制：HTTP 场景条件键 query→query_params（内置 agent 写 query，引擎/校验认 query_params）；空条件场景 priority 强制 0（agent 写默认场景 100 抢答条件分支，SceneResolver 优先级降序语义）。112 终测：generate_mock 169s APPLIED、两场景落地、?empty=1 命中条件分支（scene MATCHED）。另：Secure-cookie on HTTP（非 localhost）被 Chromium 拒收致登录态失效——部署形态裁决挂账（用户经 localhost 隧道访问不受影响）；delegate 形态下 start_server/stop_server 被拒，容器重启后服务恢复链断裂（只读可见但管不了）——形态边界裁决挂账。
- V2.39（2026-12-21）：**MCP 工具面 13 工具 + 双形态全局切换（112 实测裁决）**。①实测钉死缺口：claude code 经 MCP 建 DRA/账管 mock 时，端点/服务/启动全走 MCP，但场景层被迫 Bash 直调 8917 REST 补建（MCP 无场景工具，add_endpoint 响应参数静默丢弃→流量全 SCENE_MISS；DRA 会话场景 0 行且报告虚报）。②工具面 9→13：+create_scene/update_scene/delete_scene/list_scenes（协议原生 condition/responsePayload，空条件=默认回退场景，与 REST 契约同源 SceneService 守卫）；add_endpoint 升级「加完即可响应」——响应参数自动落默认场景（HTTP {status_code,headers,body}；原生形态 payload 直传），返回 endpointId+sceneId。③双形态裁决（用户令：设计主体唯一，两形态并存由全局配置二选一）：system_settings 新键 mcp.tool_surface（fine_grained=通用 agent 自设计直调 CRUD+start/stop；delegate=一句话委托 generate_mock，mockx 内置 agent 设计；只读 list_servers/list_endpoints/list_scenes/query_request_logs 两形态共用），无行回落 mockx.app.mcp-tool-surface 缺省 fine_grained（向后兼容），非法行值按缺省处理；约束落在工具调用口实时读 DB——切换即刻生效无需重启（tools/list 由 Spring AI 启动期展开无法动态裁剪，挂账）；管理台设置页新增「MCP 工具形态」Radio 卡片。④e2e：场景工具链断言（sceneId/默认恰一/create→list→update→delete）+形态守卫正反例（delegate 拒细粒度、只读通行、恢复生效）。⑤挂账：generate_mock LLM 长请求 249s SocketException（wget 同路径 4m45s 全程通，定位为 Spring AI okhttp 与网关长请求交互，专项）；MCP 参数名 camelCase 与 agent 内部面 snake_case 差异（@ToolParam 无 name 属性限制，实测零故障，记录不改造）。
- V2.38（2026-12-21）：**agent/MCP 提示词面全量打磨 + 工具面 9 工具**。①P0 缺陷修复：agent 对话 system 按 server 协议拼接 agent-protocol-{slug}，ProtocolEnum 8 协议但 prompts 只有 6 文件（SMPP/LDAP/RADIUS 对话首条消息即 PROMPT_NOT_FOUND）——补齐 3 文件、删除无协议对应的 agent-protocol-sse.md 死文件，机检断言枚举↔文件双向对齐。②协议提示词升级为设计要点（Diameter 命令码/AVP 条件/Result-Code 真实语义、SMPP command_status、LDAP result codes、RADIUS 属性集、CoAP 数字响应码 205=2.05、SNMP MIB 类型一致性），值形态以 protocolMapping.ts 模板为事实源，agent-system 承载通用工作法+8 协议模型事实表（V5：三态工作法/Diameter DRA-SWm worked example/STOPPED 生命周期/边界诚实化）。③MCP 工具面 7→9：新增 start_server/stop_server（创建后 STOPPED 需显式启动；快照协议 COAP/SNMP 配置变更靠重启生效）；add_endpoint 双形态（HTTP path/method/statusCode 快捷形态 与 非 HTTP route/payload 协议原生直传 二选一互斥）。④AgentToolHandler 工具描述精修（get_server_info 提协议/运行态/调用时机、去内部类名 ProtocolEnum、mockPlanDescription 标明 HTTP-only 校验字段、default 场景=空 condition 语义）。
- V2.37（2026-12-21）：**管理台仪表盘丰富化 + 交互态四修**。①M3 仪表盘：`GET /admin-api/stats/trend?days=N`（近 N 天逐日注册/请求/命中，空缺日补零；PlatformTrendPoint 平字段）+ stats 契约加 todayHits/todayMissesAndErrors（命中= MATCHED，未命中与失败=ENDPOINT_MISS/SCENE_MISS/ERROR，与业务面同口径）；页面=六指标卡（新增今日命中率）+ 请求/注册趋势双视角面积图 + 服务器状态环形 + 最近注册/最近平台审计双表。②toast 完成确认分级立法（见 §6.6）。③会话恢复态 `sessionRestoring`：刷新恢复期间不渲染「创建工作区」空态（防闪帧）。④管理台搜索统一 ToolbarSearch（placeholder+图标+300ms 防抖即滤），删除「搜索」文字按钮——§6.1.6 全量对齐。
- V2.36（2026-12-20）：**平台设计 D2 批（注册/设置/MCP 入册 + LLM 调用链修复）**。①系统设置体系：system_settings 键值表（V30 迁移，key 唯一/value/updated_by）承载运行时可变配置，读=DB 行为准、无行回落 mockx.app.* 初始缺省；管理台「设置」页（第六条目，.settings-card 锚点）Switch 形态，SUPER/OPS 可写 AUDITOR 只读双层守卫，写审计 SETTINGS_UPDATE。②自助注册：POST /api/auth/register permitAll（与 login 同行放行），注册即登录（USER+ENABLED+个人工作区同事务，name=username 缺省工作区语义天然一致），审计 REGISTER（V30 重建 ck_audit_logs_action/resource_type 两约束：+REGISTER/SETTINGS_UPDATE；+USER/SETTING）；不做审批与邮箱验证。③MCP Server 入册：STREAMABLE /mcp 入业务安全链 authenticated（SecurityConfig 双处：securityMatcher 与 authorize），X-API-Key 属主身份执行，7 工具面（详见 PRD F17）；@Tool+MethodToolCallbackProvider 为唯一可用注册形态（@McpTool 扫描桥接 schema 不认 required=false），MODERN 协议需 per-message Mcp-Method 头超发布规范不采。④LLM 调用链修复（全产品级）：Spring AI 2.1 buildRequestPrompt 对 Prompt 携带 options 零回填 + OpenAiChatOptions 构造期落 DEFAULT_CHAT_MODEL=gpt-5-mini——LlmClient 以 chatModel.getOptions().mutate() 全字段拷贝为底座、仅叠加工具回调，yml/env 配置模型得以生效（抓包实证 7 轮全带 zhipu/glm-5.3-flash 全 200）。⑤e2e：test_auth +4 注册用例、test_pages_ui +2（设置页锚点/注册页链接跳转与禁用态）；AuthServiceTest 8/8（+3 注册链单测）。⑥文档双向同步机制立法：每批验收门禁固定含「PRD/HLD/README 与本批行为一致」项。（五模块机检 170→0；用户裁决「按推荐开工」+SK③④ 按 ADR 豁免收口）**。①G22-A2 骨架演进：`Asserts.fail(ErrorCode, args...)` 无条件失败出口（返回 `ServiceException` 且必抛，调用形态 `throw Asserts.fail(...)`），-common 外 47 处直抛全量转换（纯守卫 isTrue 反向、catch 映射与穷尽分支 throw fail、异常翻译器 return fail、orElseThrow lambda fail；带副作用守卫布尔提取保日志副作用），skill 条款文与骨架 FeishuClient 样板同批修订。②F1 一级包归位闭集：protocol/security 挂 service 角色目录（java-guide「协议子包/模块分包」二级锚明文），store/cache 归 service/protocol/{store,cache}、enums 归 entity/enums、persistence 三 Converter 并 entity，测试树镜像移动+机检豁免夹具树，闭集增 exception/validation 原地合法；import 全局耦合（276 文件 812 处）按包拆分中间树不可编译，故单提交承载。③SK① JacksonConfig 下沉 -common（JsonMapper 唯一声明点，common 增 spring-boot-jackson 依赖）、GetDictResponse 正名 GetDictResp、RequestContext 迁出 -common 落 service/config 与 trace 过滤器同族聚集；UnreadableBodyCodeResolver 升格骨架固定件（GlobalExceptionHandler 可插拔钩子——原裁决稿「迁出」方案遇 common→service 反向依赖硬伤，改走骨架演进正门）；SecurityConfig/JpaAuditingConfig 按项目 ADR 豁免（多模块结构下依赖业务类型不可物理下沉，机检增 PROJECT_ADR_EXEMPT 通道）。④SK② 脱敏三件落 -common web（@Sensitive + SensitiveTypeEnum + SensitiveSerializer），骨架字面同步升格 Jackson 3（ValueSerializer 内置 contextual，无 ContextualSerializer 接口）与 Enum 尾缀（对齐 F4 机检与团队 Jackson 3 基线）。⑤SK③④ 按用户裁决 ADR 豁免包位：会话端点三件（SessionsController/LoginReq/GetSessionResp）与字典端点两件（DictController/DictService）已按判据完整实现于业务模块（JWT+Cookie 认证 /api/auth 一资源一控制器、DictService 注册 12 业务值域枚举族），common 下沉受多模块依赖方向禁止——零行为变更。⑥G28 门面业务类型化：LlmClient 公共 API 只认业务类型——`chat(List<ConversationTurn>)`、`chatWithTools(List<ConversationTurn>, List<ToolSpec>)` 返回 `AgentTurnResult(content, toolCalls)`（choices 判空与 content 归一收进门面），ConversationTurn/TurnPart/TurnToolCall/ToolSpec 四件落 service 协作位（与 ConversationService 同包 package-private 协作），AgentResult/ToolExecutionResult 判明为业务件（后者是消息 result 字段持久化 JSON 契约，字段与序列化形态零变化）归位 service 包，OpenAI 线格式八件收敛 integration/llm 内部映射，LLM 行为零变化。每批全量 524 用例 0 失败 0 错误（Testcontainers 真 PG 隧道）；五模块机检终态：契约 0 / 资源 0 / 结构 0 / 注解 0 / 骨架 0。
- V2.34（2026-12-15）：**仪表盘后端协同批 + OIDC 集成摘除（设计稿六点裁决按推荐定稿；用户令「删除 OIDC 集成、按最新规范逐条对齐」）**。①指标卡趋势徽标数据源：`GetDashboardResp` 增量字段 `trendComparison`（仅趋势视图返回，basic 视图 null）——当前/等长前一窗口 requests/matched/failed 计数走 SQL COUNT（半开区间 `[from,to)` 防桶边界双计，V10 created_at/workspace_id 索引，不受 2 万行聚合上限影响）+ 三个环比变化率（`(当前-前一)/前一×100` HALF_UP 保留 1 位小数；前一窗口无请求或前一窗口命中率为 0 → null，前端回退说明行不硬造百分比；命中率环比=相对变化率口径，三卡同公式）。徽标行=pro AppWidget 形态（solar double-alt-arrow duotone 18 + subtitle2 粗体百分比 + body2 灰周期文案，周期跟随时间范围选择器复用既有词条），替代说明行同占行位（卡高 162 不变）；着色按语义好坏——未命中与失败卡红涨绿跌（语义反转，对上游 naive 涨绿跌红的有意偏差），请求总量/命中率涨绿跌红；users/servers 卡无请求时序诚实保留说明行；命中率卡数值恒全期口径（徽标窗口由周期文案明示）。②非 admin 第四指标卡=**请求总量**（值=全量计数既有字段、徽标=请求量环比、迷你图=趋势桶、直达 /requests；端点/场景数无全局列表页动作出口、今日请求数与范围选择器双窗口打架，均弃选）；admin 四卡维持 2026-12-10 白名单立法不动。③**OIDC/Logto 联邦登录全量摘除**（规范判据：OIDC 属选配通道，本地密码登录为多用户基线）：后端删 oauth2-client 依赖、`oauth2Login()` 与 OIDC 三组件、`/auth/oidc/exchange` 端点与 DTO、`LogoutResp` 联邦登出字段（logout 回归 `Result<Void>`）、`registerOidcUser`、application.yml oauth2 块、双语 oidcExchange 词条——Boot 4 对 issuer-uri 启动期急校验使 Logto 栈不健康即整栈拒绝启动（12-15 WSL 掉电后 logto 栈未自拉导致 service 崩溃循环实证该脆弱面，此为本批摘除的直接动因）；前端删 SSO 入口/`/oidc-callback` 回调页/`completeOidcLogin`/联邦登出跳转/SSO 词条；部署面删 compose LOGTO 注入与 JVM 信任库挂载、nginx `/oauth2` 路由、vite 代理路由、`deploy/logto` 栈目录（WSL 侧 logto compose down，卷保留可复活）；登录页恢复纯账号密码形态。④规范逐条对齐两处存量漂移：e2e 一致性门禁按钮档补 V2.24 已立法的 26 紧凑图标钮档（此前缺档致全站误报）；工具栏下拉恢复立法 **200px**/搜索 220（同日 5dde04d 收窄 160/200 未附立法修订，一致性门禁 200±6 抓出后归真；对话框密集行内 160 档豁免不动）。⑤电池终值（本批部署栈实测）：后端单测 14/14 + Testcontainers 环比窗口半开区间边界 1/1、DASH-02 环比自洽对账扩展通过、vitest 48/48（spark requests kind + Metric 徽标分支新用例）、一致性门禁+页面套件 20/20、walk 57/57 0 console 错误、h4 0 findings/24 页、click-all 158 点击 0 fails（6 warns=已知加载瞬态）、像素 12 张重核准后复比 0 差异；镜像 `mockx/service:0378ba043be5-dirty-20261215092032` + web bundle `index-B541BScY.js`。⑥存量脚本缺陷顺带修复：journeys_walkthrough.py admin 登录误用 e2e 用户密码（该脚本非电池入口，电池 walk=`mockx-tmp/tasks/ui-walkthrough-p3/walk.py`）；WSL 栈当日掉电一次（~16:13），mockx 栈自拉、logto 栈未回。

- V2.33（2026-12-14）：**G1→G2→G3 设计规范实施批（全站 UX Pattern Spec v1 落地，用户批准后按批执行）**。①G1 对话列表项行内操作：hover ⋮ 浮现于 title 右侧（时间避让、触屏常显）、菜单复用重命名/归档恢复/删除；两行制定稿（标题+短时间 / 图标元数据行——serviceName 场景化图标 solar server/widget duotone 替代 chip，规范 D1）；归档项降透明 60%+尾缀；shortDateTime helper（今天 HH:mm/今年月日/跨年年月日）。实测 60px/21:36/图标/hover 交替 ✓。②G2 行内操作统一：servers 表格行 ⋮ hover 浮现（卡片不变、canOperate 门控不变——admin 对非自有服务器仅配置钮属权限语义非缺陷）、users 双钮合一（pen 摘除，菜单已含 Edit）、keys 表格时间短格式。③G3 请求日志筛选空态补「清除筛选」出口（规范 §2.4 三段式收口；audit/users 已有 onClear、roles 恒非空判定跳过）。④门禁适配与扩展：walk 增至 57 步（对话行内 ⋮ 菜单断言），用户行步骤适配 hover 交互（先悬浮再点）；h4 一次 2 findings 经复跑判定为抽屉动画瞬态量测（复跑 0 findings）。⑤电池终值：walk 57/57、h4 0 findings、vitest 45/45、dense PASS、34px/600 与行内操作实测均 ✓；click-all 终值见下一修订或会话记录（1213l 轮 1 fail=ERR_CONNECTION_RESET 网络瞬态非缺陷）。批次残留：P2 空 audit 出口（真空态无行动语义，维持）、非 admin 第四指标卡（后端）。

- V2.32（2026-12-14）：**对话页两缺陷——创建对话框不关闭（用户报「点创建没反应」）+ 列表项三行形态归两行（用户报「留白+字体显大」）**。①create() 成功后只 nav 不 setCreating(false)：对话框永远盖在新线程上（新线程同名 Endpoint design 视觉无变化），用户看到=没反应；修复=成功回调先 setCreating(false) 再 nav。漏测通道归因：click-all 危险动词守卫跳过创建钮、walk 建会话走 API 不走对话框——**walk 新增「新建对话全流程」断言步（UI 填单→选服务器→点创建→断言对话框关闭+URL 跳线程）堵死该通道（56 步）**。②对话列表项从三行（标题/范围 chips/状态 chip ≈85px）收敛为两行（标题+时间 / 范围 chips+归档内联提示 ≈68px，pro chat 形态）——Active 状态 chip 是默认态噪声，违反状态提示最小化原则。实测：对话框关闭 True+跳转 255、项 68px 14/600。

- V2.31（2026-12-14）：**F3 仪表盘批——卡头范围控件 34px/600（用户规格）+ 卡片 padding 档结案**。①三处卡头范围控件（状态/协议/时间范围 Select）实测 39px/400 → 34px/600（sx 高度 34 + select 内距 4px/600）；h4 门禁 OVERRIDE 补 dashboard input {34,40,56}，顺带修复门禁自身缺陷：OVERRIDE 查找原硬编码只支持 row 键（input 档静默失效），泛化为按键名查找。②卡片 padding 档（挂账 D3）双侧实测归零直接结案：统计卡 162px/24px、图表卡 0 + CardHeader 24/24/0 与 pro 完全一致（f3-dashboard.png）。③全部未提交改动按原子分组落地 11 个 commit（5bd9b3f…4efea00：后端接口/设计令牌/共享层/六页面域/e2e/HLD），fsck 健康、behind=0、TSD 扫描 0 密文。④用户裁决挂账：**紧凑唯一形态**（删开关只留紧凑，宽松保留至还原收官后最后一刀）；非 admin 第四指标卡（需后端）。电池：34/600 实测×3、vitest 45/45、h4 0 findings/24 页、walk 55/55、dense-proof PASS、click-all 复跑。运维注记：WSL 同日两次整机掉电（14:07/16:0x），栈靠 restart 策略自拉起。

- V2.30（2026-12-14）：**F2-β 字重归位批 + hover 交互门禁建立（36 处字重 + 2 处 hover 行为，全部双背书）**。①字重类（36 处）：variant=subtitle1/subtitle2/h6 的内联 fontWeight=700 全量摘除回主题基准（AccountSettings 7/ApiKeys 2/AuditLogs 3/Conversations 2/端点对话框 9，MIT typography.ts=600 基准）；账户切换器名 body2 700→subtitle2（MIT account-popover 惯例）；仪表盘活动/异常条目标题裸 body1 700→subtitle2（MIT 列表条目惯例）；Account/WorkspaceDialogs/ServerDetail/PanelsRenderer 裸 body1 700 分区标题→subtitle1（16/600）；模板详情端点名显式 14/700→subtitle2。值强调类（键值对值 body2/caption 600-700、协议计数 700）裁决保留——语义是数据值不是标题。②hover 门禁（f2-compare/hover-gate.py，双侧同位控件 rest/hover 计算样式逐项对比）：抓出 2 类真偏差并修——**Tab hover 归真**：pro 实测 hover 惰性（matches(:hover) 验证：无底色、颜色不变保持灰），12-12 FilterTabs 记录「hover=墨色+8%」系误测已作废，mockx 自造 hover 摘除；**文字按钮 hover**：text.primary@4%（MUI 默认 hoverOpacity）→ action.hover 同源 grey-500@8%（pro 实测）。**icon-btn hover 挂账结案：无差**（此前疑虑 grey-200 vs 8% 不成立）。复跑偏差 0 条。③电池：tsc 干净、vitest 45/45、h4 0 findings/24 页、walk 55/55、dense-proof PASS、click-all 复跑。

- V2.29（2026-12-14）：**F2 字体对照批——表格 14px 档整类归一 + 卡名 subtitle2 惯例（pro 双侧对照 38 条原始偏差裁决后落地 5 处）**。方法：pro 公开预览 demo 登录 × mockx 双侧同测量体（variant 剖面+语义角色），6 组参照页；每处修复双背书（MIT 源码 + pro 实测）。①请求日志耗时列 body1→body2（.log-duration 锚点保留）；②模板卡名 body1 700→subtitle2（MIT product-item.tsx:81）；③服务器卡名 h6→subtitle2（MIT product/blog 卡名惯例一致）；④⑤角色/用户列表名字格 body1→subtitle2。行高联动真值：users 紧凑 66→64、松散 85→84，dense-proof 已校准 PASS。**探针自我纠错两条**：dashboard 按钮 15px 系探针未限 main 误命中（实探 14px 作废）；pro /dashboard/account 实为 404 页（MIT 账户路由 # 占位），account 对整体作废。F2-β 挂账：subtitle1 内联 700→MIT 600 类（面大需独立批）、模板卡操作钮档、交互质感门禁。对照机检可重跑：mockx-tmp/tasks/f2-compare/f2-compare.py。电池：tsc 干净/vitest 45/h4 0 findings×2/dense PASS/walk 55/55/click-all 复跑。

- V2.28（2026-12-14）：**F1 批——全局配置唯一入口 + 对话历史记录语义 + Servers 空态吞 tab 修复（全站 PM 面审 A 级清单，用户裁决四件）**。①紧凑开关收敛为全站唯一入口：PaginationFooter 剥离开关（业务数据表回归纯分页脚），账户设置新增「界面偏好」tab（紧凑表格 Switch，useGlobalDense 全局态不变）；dense-proof 重写走 /account 路径实测 85→65→66→57→开关态回读同步→关掉复原 86（±1），DENSE-GLOBAL PASS。②对话左栏改历史记录语义：删状态筛选下拉（归档对话走「已归档」Chip+⋮菜单恢复，i18n 退场 All states/Dense 两键），编号分页换 ChatGPT 式渐进「加载更多」（CONV_PAGE_SIZE=20、追加去过期响应、hasMore=length<total、按钮已尽消隐、URL 只留 keyword），左栏空态补「新建对话」动作出口；实测：空态 Select=0/出口钮在，播种 25 条首屏 20→点加载更多 25→按钮消隐，线程态 900×900 无滚动回归。③Servers 表格视图 0 计数 tab（启动中/运行中）点击后整行 tab 消失：空态分支 `!rows?.length` 抢在表格分支前把含 tab 行的整卡吞掉（卡片视图 tab 在外幸存故巡检未炸）——空态分支限卡片视图，表格空态走分支内已有 EmptyRow。④电池：tsc 干净、vitest 45/45、h4-audit 0 findings/24 页（含 no_scroll 探针）、walk 与 click-all 复跑。全站 PM 面审报告：mockx-tmp/reports/pm-audit-2026-12-14.md（A/B/C/D 分级 + F1/F2/F3 批次，F2=逐页 pro 双栏对照建第五层视觉门禁）。

- V2.27（2026-12-14）：**对话工作台整页滚动修复（用户报「对话页面右侧为什么会有滚动条」）**。三处根因一次清：①`.conversations-split` 高度公式 `calc(100vh - 200px)` 少算 17px（真实 chrome=头部 73+main pt 8+面包屑 64+mb 24+main pb 48=217px）→ 整页恒溢出 17px 出滚动条，改为 `calc(100vh - 217px)` 并注记构成；②`.list-card { margin-bottom: 20px }` 打中左栏把网格行撑到 720（split scrollHeight 720>700）；③`.section { margin-top: 20px }` 打中线程卡/空态卡使其下坠 20px 两栏错位——②③以 `
.conversations-split .list-card, .conversations-split .section { margin: 0; }` 就地剥离。实测（p3-1213c，1440×900，user 会话播种对话后）：list/thread 双态 HTML 900×900 精确=视口、split sh=683=高（原 720）、pane0 与 thread 顶 169/底 852 全对齐（原 thread top 189 偏移）。门禁补漏：measure.js 原只探横向溢出（scrollWidth），纵向整页溢出从未有探针=漏报根源；新增 `page-overflow-y` 探针且仅对固定高度工作台页生效（h4-audit `no_scroll=True` 只挂 /conversations，普通列表页整页滚动是常态不误报）。全套电池：tsc 干净、vitest 45/45、h4-audit 0 findings/24 页（含新探针）、walk 55/55、click-all 0 fails（后台复跑）。

- V2.26（2026-12-14）：**紧凑全局化 + 开关档回正 + 用户页重建（用户三连：紧凑是全局配置/开关太胖/对话页滚动条待查）**。①「紧凑」升全局配置：新增 `shared/useGlobalDense`（localStorage `mockx_dense` + 事件同步，初始化时清场 5 个历史散键），PaginationFooter 内置（表格视图恒显、卡片视图隐藏），requests/users/servers/audit/keys 五页删各自 dense 态改用 hook；dense-proof.py 实测：requests 85→65 → 跳 users 66 → 跳 audit 57 → 开关态同步 → 关掉复原，DENSE-GLOBAL PASS。②开关回 MUI 默认（=pro 同款）：删除主题自造 `root 46×28` 可见粗轨道覆写（胖的根源——MUI 默认是不可见 padding 盒 + 34×14 纤轨道），MIT 无 Switch 覆写佐证。③意外事故与恢复：fix-dense 批对混合行尾文件（CRLF/LF）做行 splice 引发连锁吞行——Account.tsx（函数头+状态簇+尾部全丢）、ApiKeys（paging）、AuditLogs（query）、RequestLogs（logs）、Servers（query）五文件受损；.git 元数据同场报错（inflate/non-monotonic，按 rt-dlp skill 红线未做任何 git 写操作）；恢复路径=git show HEAD 可读的批次 D 版做骨架 + 本会话转储片段 + 幸存引用反推（tsc 语义错误清单=缺失声明清单）精确重建 Account.tsx 全文，ApiKeys/AuditLogs/RequestLogs/Servers 按 HEAD 原行补回被吞声明。④重建验证闭环：tsc/vitest 45/walk 55/55（批量条+三点 aria=「{name} 的操作」锚点全兼容、批量启用/禁用接线）/h4-audit **0 findings/24 页（含暗色首巡）**/click-all 0 fails/dense-proof PASS。⑤暗色巡检并入 h4-audit 常态（24 页=13 亮+11 暗），cardPad 盘点档新增。⑥挂账：对话页右侧滚动条（用户报，待查）。
- V2.25（2026-12-14 深夜）：**点击全量门禁 + 语义 lint（用户连续追问「每个按钮都点了吗」「你是怎么测试前端的」后的体系补全）**。①新增 click-all 门禁（mockx-tmp/tasks/click-all/）：双会话 14 页面上下文枚举全部可交互元素逐个真实点击（164 次），每次点击断言 0 console 错误/无 5xx/无 ErrorBoundary；弹层（Dialog/Drawer/Popover/Menu）当场跑几何电池（measure.js 同源）；危险动词（保存/启动/停止/克隆/导入/发送/邀请等直接改数据者）按名单跳过，删除类打开确认框后取消；深度 2=菜单安全项（编辑/查看/详情/账户设置）递归点开、弹层中的弹层再测、对话框内开关逐个切换。②新增语义 lint（scan-semantics.js）：控件标签含静态状态词（已启用/已禁用等）= FAIL——本批抓到并修：服务器编辑对话框「TLS 已启用」→**「启用 TLS」**（未勾选时文案矛盾）；开关行 FormControlLabel `ml: 0` 消除 MUI 默认 -11 左悬出（与对话框字段左缘 0 偏差，tls-proof.py 实测）。③修复：theme h5 去 600px 自造 19px bump 回 MIT **18px 平档**（Forbidden/模板抽屉标题受益）；语言菜单旗帜徽章 10→**12px**。④measurement 沉淀：FormControlLabel 根边距 0px 是 MUI labelPlacement=end 全局默认（16px margin 仅 start/top/bottom 变体），不可判缺陷；Switch 视觉空隙来自控件内部 12px padding（pro 同款）。验证（p3-1212x）：click-all **164 点击 0 fails 0 弹层缺陷**、h4-audit **0 findings/13 页**、walk **55/55**、语义 lint 0、tls-proof 对齐 0 偏差、tsc/vitest 45/45。已知保留：6 个 WARN=加载瞬态未命名占位（非缺陷）；click-all 深度 2 依赖数据存在（空工作区无 ⋮ 可递归）。
- V2.24（2026-12-14）：**H4 全站几何巡检批（用户令「我说一下你改一下什么时候是个头」——收敛循环定型：巡检→修→复测归零→部署验收）**。①新增巡检门禁 mockx-tmp/tasks/h4-sweep/（h4-audit.py 13 上下文双会话 + measure.js 浏览器内测量）：截断/横向溢出/字号档/控件高度档四类不变量全数值判定，归零为验收线；AST 静态扫 scan-spacing-ast.js 封「裸文本节点+Stack spacing」类（TS 编译器解析，38 命中 36 误报 2 真缺陷已修）。②修复（p3-1212v）：表头行 56→**57**（pro 实测，垂直 padding 0 + height 57 定死）；侧栏「工作区」标签 11→**12px/700**（MIT overline）；紧凑图标钮档 **26×26 圆 + 18 图标**（pro user-list 实测 26：折叠侧栏、复制钮 servers 卡/表格、server-detail×2）；roles 行钮补齐 **36 圆 + 24 图标**（此前漏改 30px）；快捷时间/配置按钮去 size small 回 **36** 档；server-detail 页标题 h5→**h4**（pro 标题 24/700 档）；dashboard 精选卡标题 h5→subtitle1。③探针判定修正：sort 视觉隐藏标签/头像/品牌 logo/svg 文字/列表行钮（dashboard activity-row 62px 设计档）白名单、表头行与表体行分开判档、行高 ±1 亚像素容差、双行内容行高 85/71 为内容驱动例外（users/requests）。验证：巡检 **0 findings/13 页**、walk 55/55、gap-check 23 行、vitest 45/45、tsc 0 错。
- V2.23（2026-12-13）：**图标体系换装（H2，100% 还原攻坚）**。全站 24 文件 ~110 处 @mui/icons-material 图标替换为 Iconify 离线集——eva（导航/头部/工具栏/状态/协议图标，pro 同源图形语言）+ solar（编辑钢笔 pen-bold、运行 play-bold）；`components/iconify` 唯一入口（Box+Icon 封装，sx 支持，构建期打包零运行时请求）；NAV_ICONS/PROTOCOL_ICONS 改图标名字符串表；状态点 FiberManualRecord 保留 MUI（装饰锚点）；尺寸档：行内动作钮 24、工具栏/菜单 20、导航 22、明示字号沿用。验证：tsc/vitest 45/45/walk 55/55×2、0 console 错误、9 页截图目检（§6.11）。
- V2.22（2026-12-12）：**100% 还原形态矫正批（pro 实测闭环）**。①修正 V2.20 的 FilterTabs 选中形态：pro 实测为**墨色文字+2px 墨色下划线**（无实底胶囊）；徽标三态（pro 运行态二次实测——点选非 All Tab 实拍定案）：All（default）=**恒墨色实底白字**（暗色反白），状态 tone 未选中 soft（tone@16%+深字）、**选中实底（tone.main+contrastText）**，灰态（neutral）未选灰 soft 选中灰实底，徽标每 Tab 恒显示（缺键按 0）——此前「恒 soft」结论有误，以运行态实拍为准；②Dense 行高档——表行 77↔57px（`MuiTableCell` sizeSmall 57 档），分页行左侧 Dense 开关落 Users/服务器表格/审计/密钥四表，localStorage 持久化；③工具栏搜索通栏（flex-1，min 220）+ 全站下拉统一 200px（§6.1 规则 4，e2e 门禁同步 200±6）；④Chip small 档圆角 8（root 恒 10）、soft 暗色字用 `*.lighter`；⑤Tabs indicator 墨色/暗色白；⑥用户列表行内操作改 pro 铅笔+三点（启停入三点菜单，e2e 同步）；⑦user-new 双卡同构 pro（左卡头像预览+说明、右卡 2 列字段网格+右下主按钮）；⑧角色表回 77px 默认档。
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
- **删除级联与软删（V35 收敛）**：软删（@SoftDelete）仅限有生命周期语义的业务实体（servers/endpoints/scenes/templates/template_endpoints/template_scenes/conversations/workspaces/attachments）；不可变记录（agent_run_operations、审计/请求日志）与关系表（workspace_members）硬删；servers 删除级联 endpoints→scenes。
- **审计**：审计行=谁(actor_id/actor_name 快照)·何时(created_at)·做了什么(event，事件目录与写端点一一对应)·输入(request_payload)·输出(response_payload)；成功才审（AOP @Audited 端点注解+启动覆盖守卫）；载荷 denylist 脱敏+32KB 封顶；保留期 90 天日清硬删。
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

端口约定：后端 8917、前端 9879；e2e 动态端口池 18100-18599。容器交付时该端口段以 TCP+UDP 全段对栈外发布（mock server 是产品本体功能，调用方/被测系统在栈外；SNMP/CoAP/RADIUS 走 UDP）；Logto TLS 网关 3443（OIDC）/3444（console）。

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
4. 控件高度：**全线 56px 主档**（`MuiTextField/MuiSelect` 主题中档，`MuiInputBase minHeight:56`；minimals 付费版实测全线 56px，2026-12-09 用户裁决切换）· **40px 密集档**（组件内显式 `size="small"`，即 MUI 原生 small 档；用于密集编辑器行内与表格分页行数选择器——2026-12-10 双档定案：minimals 没定的回退 MUI 原生档位）。宽度：下拉 200 · 搜索 flex-1 通栏（min-width 220，跟随容器）· 日期 180。（2026-12-12 修订：对齐 minimals pro 实测——下拉 200px、搜索通栏不设上限，废除 150/160 窄档与 260 搜索档；2026-12-09 修订：对齐 minimals 付费版，废除 2026-10-06 的 40px 紧凑主档；2026-10-21 调整：下拉 160 档保留；2026-10-06 调整：原「对话框 56px 主档」改 40px——本轮再改回 56px 主档。）
5. 对话框的宽度与布局以**视觉效果为验收标准**（2026-10-07 修订，替代原「宽度跟内容走」）：打开第一眼应当是一张饱满、有节奏的卡片——无大片空白、无细长条、行列有节奏。字段分析（短字段语义配对、长内容整行）是**手段**，视觉均衡才是**标准**；默认参考值 sm(600)/md(960) 仅作起点，允许按观感调整，走查以截图为准。反例：960px 单列排小字段（细长条）；反之，两三个字段的表单若 600px 下留白均衡，也无需强配对。
6. 搜索类输入一律 placeholder+图标，**不用浮动 label**。
7. 全局搜索 = **⌘K 模态对话框**（2026-12-09 定案，对齐 minimals）：头部搜索胶囊（图标+"搜索…"+⌘K 徽标）触发 600px 对话框，按「页面/工作区」分组展示层级路径，Esc 关闭，Meta/Ctrl+K 快捷键打开；替代原头部内展开输入形态。
8. **必填标注约定（2026-12-21 立法）**：必填字段标 `*`（MUI `required`，星标走主题色）；选填字段**不加任何后缀标注**（禁 `(optional)`/`（可选）`/`（选填）`），可选性由字段顺序与表单上下文表达。星标全量铺设随表单规范批逐表单对照后端契约落地；此前散落的选填后缀已清零（2026-12-21）。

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
| 服务器/端点/场景/模板/对话 | ✅ | ✅ | ✅（模板重命名 V2.45；SYSTEM 内置不可变） | ✅ | 归属工作区 |
| 用户 | ✅ | ✅ | ✅（含角色分配） | 禁用替代 | 关联角色 |
| 角色 | —（RBAC 全域退役，R1' ef38856：管理员=users 特权用户，权限点三表已删） | — | — | — | 见合表裁决 |
| API Key | ✅ | ✅ | ✅ 重命名（仅 ACTIVE，V2.45） | 吊销=终态（POST /revoke）→物理删除（仅已吊销行） | 归属用户；同用户 active 域内名称唯一；lastUsedAt 使用痕迹 |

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
- **完成确认分级（2026-12-21 立法）**：toast 语义与操作性质对齐——`notifySuccess` 绿底仅正向成就（创建/保存/复制/导入导出）；删除、吊销、禁用、移除、所有权转移等**危险/治理动作**的完成确认走 `notifyDone` 中性 ink 底（success 绿在删除场景传达「删得好」的语义错位）；错误红底不变。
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
8. **仪表盘版式**（与付费版「环形 + 柱图」同排的节奏一致）：首排欢迎卡（lg4）+ 精选模板卡（md4，pro app-featured 位）；指标行 4×lg3 一行满——admin=用户/服务器/未命中与失败请求/命中率（2026-12-10 白名单立法），非 admin 以「请求总量」补位（V2.34，值=全量计数、直达 /requests）；第二排状态分布环形图（lg4，240×240、中心总量、悬停切扇区名）+ 请求趋势堆叠柱图（lg8）；第三排最近活动（lg7）+ 右列上下两张（lg5）。指标卡：标签 14/600、数值 Barlow 700 响应式 24/26/30/32、右侧 60×40 柱状迷你图（≤12 根柱，无请求的桶留缺口不画成 0）；第三行为趋势徽标行或说明行（行高 24 同占行位，卡高 162 不变）：徽标=pro AppWidget 形态（solar double-alt-arrow duotone 18 + subtitle2 粗体百分比 1 位小数 + body2 灰周期文案，周期跟随时间范围选择器），数据源=`GetDashboardResp.trendComparison`（V2.34：当前窗口 vs 等长前一窗口 SQL COUNT 半开区间，变化率 HALF_UP 1 位小数，前一窗口无请求→null 回退说明行）；着色按语义好坏（未命中与失败卡红涨绿跌语义反转，其余涨绿跌红）；users/servers 卡无请求时序保留说明行不加徽标。整卡可点时渲染为链接。机检：`TestChartRendering`（造真实流量后明暗两态逐项核对）。
9. **配套主题令牌**：`theme.customShadows`（card / dropdown / dialog 三档，`MuiCard` / `MuiPopover` / `MuiDialog` 消费）、`palette.background.neutral`（弹层标题条、表头底色）、h4–h6 响应式字号（h4 ≥900 为 24；h5 ≥600 为 19；h6 ≥600 为 18）、`MuiCardHeader` 标题默认 h6 / 副标 body2 / 内距 `24px 24px 0`。

### 6.11 图标体系规范（2026-12-13）

- **唯一入口**：`components/iconify` 的 `<Iconify icon="eva:xxx" size={20} />`（Box+Icon 封装，支持 sx）；新代码禁再新增 @mui/icons-material 导入（存量仅剩 FiberManualRecord 状态点两处，装饰锚点保留）。
- **集与离线**：`@iconify/react` + `@iconify-json/eva`（全套 ~130 图标）+ `@iconify-json/solar`，addCollection 整集注册、构建期打包、零运行时网络请求。
- **语义映射基线**：导航=home/hard-drive/file-text/clock/message-square/layers/keypad/people/shield/grid-outline；行内动作=编辑 solar:pen-bold、更多 eva:more-vertical-fill、启停 power/play、删除 trash-2、复制 copy；协议=globe-2/radio/wifi/sync/message-square/folder/shield/share；反馈=checkmark-circle-2/alert-triangle/alert-circle。
- **尺寸档**：行内动作钮/空态大图标按原字号（24/40/48/56）；工具栏、菜单项、startIcon/endIcon=20；侧栏导航=22；`fontSize: "inherit"` 场景用 `size="1em"`。
- **换装工作法**：锚点清单脚本（逐对 count 断言、任一失配整文件不写盘）；注意 Shell.tsx 为 CRLF 行尾，多行锚点须按行尾适配。

### 6.12 交互状态规范（2026-12-21 立法，来源：M3/NN/g/SLDS/Carbon/本地契约调研）

任何页面/数据区/元素的呈现质量按本节走查；走查载体=27 项×16 面矩阵（工作文档 mockx-tmp/tasks/platform-design/STATES-SPEC.md），发车标准=矩阵清零+走查报告（探针数字+截图）全绿。

**族 1 元素级状态**：可交互元素必须定义 enabled/hover/focus/pressed/selected/disabled 全态（M3）+ loading pending；持久激活（activated）与临时选中（selected）语义区分。

**族 2 数据区状态**：①首载骨架镜像布局（整页 >300ms / 区域 >150ms 才显，防闪烁，SLDS 阈值）；②空态三分必须区分文案——无数据（教用法+CTA）/ 筛选无命中（改筛选出路）/ 错误（重试出路），用户创建内容区的空态不得像「被删了」（Carbon）；③加载时长分档：<1s 不显 / 1-10s 循环动画 / >10s 百分比进度（NN/g 三阈值）；④错误呈现=人话+恢复出路，三层分流（页级 LoadError / 动作级 toast / 字段级红字）；⑤数据陈旧与后端失联 banner + 重连自动刷新；⑥权限拒绝态。

**族 3 表格列表**：排序/筛选/分页/行选全态；「控件作用于全量数据还是已加载行」必须明示。

**族 4 表单**：必填标注随 §6.1.8；校验时机=离开字段后报错（不边打边报，NN/g）；提交 pending+防重复；未保存离开守卫。

**族 5 长任务**：进度指示按时长选型；可取消+完成反馈+跨页通知（agent RUNNING/服务器 STARTING/方案 BUILDING）。

**族 6 业务域呈现**：后端 20 域 86 条错误码逐条映射呈现面并改写为「给出路」；实体状态机×操作互斥的控件落地（§6.2 的 UI 面）；敏感信息掩码/一次性展示。

**未知态兜底（2026-12-21 用户令）**：枚举不完备，完备性由兜底机制承载——将来出现的任何未预见状态，第一落点必须是统一兜底组件族（ErrorBoundary / Suspense 骨架 / toast / LoadError / StatePanel），随后走增补立法（矩阵增行+框架版本递增）；**禁止就地发明新形态**。新形态确有必要时先出设计裁决，裁决通过后收编进组件族。

**两根正交轴**：语境轴（角色×明暗×断点×语言×网络×DPR，按项选敏感切片——凹槽 bug 教训）；旅程轴（进入→理解→操作→等待→反馈→出错→恢复→离开→返回，逐阶段覆盖反问）。
## 6A MCP Server 与自助注册（2026-12-20）

### 6A.1 系统设置（system_settings）

- 运行时可变配置的单一事实源：DB 行为准，无行回落 `mockx.app.*` 初始缺省（yml/env 可覆盖初始缺省）。
- 管理台「设置」页（第六条目）：Switch 形态行（状态提示用 Switch，绝不用按钮样式）+ dirty 才可用的保存；SUPER/OPS 可写、AUDITOR 只读（前端禁用+后端 requireWriteRole 双层）。
- 首键 registration.enabled：关闭后 POST /api/auth/register 返回 403/109006，已有账号不受影响。

### 6A.2 自助注册
/register 页复用 AuthPage 布局（mode 双形态，零新样式），注册即登录（token+导航+cookie 同 login），个人工作区同事务自动建（初始名 default，中性缺省值不绑身份，可在工作区设置改名）；错误 409/109002 重名、403/109006 关闭态、400 参数。

### 6A.3 MCP Server

- STREAMABLE 协议（MCP 2025-06-18 发布规范），路径 /mcp，入业务安全链 authenticated；X-API-Key 属主身份执行，Service 守卫原样生效。
- 注册形态：@Tool + MethodToolCallbackProvider（@McpTool 注解扫描桥接 schema 不认 required=false，全参必填，实证唯一可用形态）；MODERN 协议要求 per-message Mcp-Method 头超发布规范，不采。
- 工具面 13 工具（契约见 PRD F17；V2.39 起 +create_scene/update_scene/delete_scene/list_scenes，add_endpoint 自动落默认场景）+双形态全局切换：system_settings.mcp.tool_surface 二选一（fine_grained=细粒度 CRUD+start/stop；delegate=generate_mock 委托 mockx 内置 agent；只读四件两形态共用），调用口实时生效；generate_mock 内部串：建会话→PLAN chat→latest 方案→validate→execute→回读端点。
- LLM 调用链：LlmClient 以模型默认 options（chat.model）为底座 mutate 拷贝叠加工具回调（Spring AI 2.1 Prompt options 整体替换语义的修正，见修订 V2.36 ④）。

### 6.10 功能与一致性纪律（UI-DESIGN V1.0，2026-12-22 裁决）

- **配置分层**：env 层（LLM/JWT/admin 初始密码等部署期配置）管理台**不读不写不展示**，归部署 MOP；settings 层（注册开关/MCP 形态/保留期）管理台热改实时生效。杜绝「改了不生效」类工单。
- **确认范式四级矩阵**：不可逆+级联（删工作区）→输入名称确认；不可逆（删除类/启停用户/转让/重置密码）→ConfirmDialog+后果明示；可逆低险（Clone/Record）→轻确认或无；日常开关→无确认。
- **列表基建标准**：筛选/分页 URL 同步、防抖、FilterFeedback chips、EmptyContent 引导、时间 `shortDateTime` 本地化、Dense 偏好生效——用户面与管理台同标（管理台补齐）。
- **映射单一来源**：协议色/状态标签/scope/角色映射统一 shared 抽取，禁止各文件自抄（Templates 缺 WEBSOCKET 的病根）。
- **字典驱动下拉全站统一**（useDictValues 推广到管理台）。
- **toast 通道约定**：notify 四参各就各位，成功不得走 error 通道。
- **功能去留审查**：每个功能过业务本质检验（见 docs/UI-DESIGN.md §1.1），不以「已实现」为由保留；退役=代码+表+菜单+e2e 全链路清干净（公告退役为先例）。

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
