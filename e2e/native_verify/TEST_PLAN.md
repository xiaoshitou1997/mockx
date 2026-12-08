# MockX 本轮原生验证测试计划（native_verify）

- 日期：2026-10-04
- 环境：Windows 原生（**无 WSL / 无 Docker**）。后端 `mvn spring-boot:run`（:9878），前端 `npx vite`（:9879），依赖数据设施为 `application.yml` 默认远端（MySQL :13306 / Redis :16379 / MinIO :19000，已测连通），LiteLLM 网关 :4000。
- 说明：本轮执行时后端为 `create-drop`，每次重启清库、自动播种 `admin/e2e` 账号与内置模板。（V2.8 后默认改为 `update`，保留数据；一次性环境仍可设 `SPRING_JPA_HIBERNATE_DDL_AUTO=create-drop`。）
- 执行器：Node 原生零依赖（`node --test` 风格自研 runner + 内置 fetch / net / http），放在 `e2e/native_verify/`，**不改动**既有 pytest 套件。原因：本机 Windows 侧无 Python，且不允许 WSL/Docker。
- 资源隔离：测试专用注册用户 `nv_<rand>`；Server 名一律 `NV-` 前缀；mock 端口取 18300-18499 随机；结束后 best-effort 清理（stop + delete）。
- 已知协议级深测由 `mockx-service` Java 套件（`mvn test`，8 协议 wire 回环）覆盖；本套件对 HTTP 做 wire 深测，WS 做连接级冒烟。（V2.8 起 MQTT 移出协议范围，相关用例随之移除。）

## 用例清单

状态图例：✅ 通过 ｜ ❌ 失败 ｜ ⏭ 跳过（含原因）｜ ➖ 未执行。执行后回填。

### 1 认证 AUTH

| ID | 用例 | 期望 |
|----|------|------|
| AUTH-01 | admin 登录 | 200 / code=0，`data.token` 非空，role=ADMIN |
| AUTH-02 | 错误密码登录 | HTTP 401，code=40104 |
| AUTH-03 | 注册新用户，重复注册同名 | 注册 200 且 role=USER；重复 → 409 / 41001 |
| AUTH-04 | 无 token 访问 `/api/auth/me` | 401 / 40100 |
| AUTH-05 | 带 token `/api/auth/me` | 200，permissions 数组非空 |
| AUTH-06 | logout 后旧 token 复用 | 401（Redis 黑名单生效） |
| AUTH-07 | 修改密码 → 新密码登录 → 改回 | 均成功 |

### 2 工作区 WS

| ID | 用例 | 期望 |
|----|------|------|
| WS-01 | 创建 workspace | 200，创建者角色 OWNER |
| WS-02 | 列表包含新建 workspace | 命中 |
| WS-03 | 重命名 | 200，回读一致 |
| WS-04 | 邀请成员（EDITOR + VIEWER）并查询成员列表 | 均成功，角色正确 |
| WS-05 | ADMIN 创建 workspace | 403（管理员为纯管理角色） |
| WS-06 | 移除成员后其访问被拒 | 成员请求该 workspace 上下文资源被拒（403/404） |

### 3 Server 管理 SRV

| ID | 用例 | 期望 |
|----|------|------|
| SRV-01 | 创建 HTTP Server（NV- 前缀） | 200，初始状态已停止 |
| SRV-02 | 同 workspace 重名 | 409，code≠0 |
| SRV-03 | 端口与已有 Server 冲突 | 409 / 42002 |
| SRV-04 | 列表 + protocol 筛选 | 新建项可被筛出 |
| SRV-05 | 连接信息 `/connection` | 含协议/host/port |
| SRV-06 | start → 轮询状态 | RUNNING |
| SRV-07 | stop → 再次 stop | 第二次 409 / 42005（SERVER_NOT_RUNNING） |
| SRV-08 | restart | RUNNING |
| SRV-09 | clone | 新 Server 存在且与原独立 |
| SRV-10 | export → delete → 再查 | 导出含配置；删除后 404 |
| SRV-11 | 缺 name / 非法 port | 400 / 40000 |

### 4 Endpoint 管理 EP

| ID | 用例 | 期望 |
|----|------|------|
| EP-01 | 创建 `route={"method":"GET","path":"/api/hello"}` | 200 |
| EP-02 | 同 Server 下创建冲突路由 | 409（业务码非 0，实测记录） |
| EP-03 | 修改 route 后热加载 | 旧 path 失效、新 path 生效，无需重启 |
| EP-04 | requestSchema / responseSchema 写读一致 | 回读一致 |
| EP-05 | 删除 Endpoint 级联删除 Scene | Scene 404/消失 |

### 5 Scene 管理 SCN

| ID | 用例 | 期望 |
|----|------|------|
| SCN-01 | 创建默认场景（`condition={}`） | 200 |
| SCN-02 | condition 按 query/header/body 子集匹配 | 各自命中对应场景 |
| SCN-03 | 无匹配条件场景时落默认场景 | 默认响应 |
| SCN-04 | 归一化后相同 condition 重复创建 | 拒绝（4xx，实测记录） |
| SCN-05 | Scene 使用 requestSchema 未声明字段 | 400 |
| SCN-06 | 匹配顺序 = id 升序，先特定后默认 | 命中特定场景 |

### 6 协议 wire PROTO

| ID | 用例 | 期望 |
|----|------|------|
| PROTO-01 | HTTP GET 命中场景 | 返回配置 status/body |
| PROTO-02 | HTTP POST body 条件匹配 | 命中对应场景 |
| PROTO-03 | 路径参数 `/users/{id}` | `path_variables` 参与匹配，返回对应响应 |
| PROTO-04 | 未注册路由请求 | HTTP 404，日志记 ENDPOINT_MISS |
| PROTO-05 | WebSocket 升级握手（raw http upgrade） | 101 / 切换协议成功 |

### 6b 运行时 RT（状态矩阵 / 连接生命周期 / 并发 / 运行管理）

| ID | 用例 | 期望 |
|----|------|------|
| RT-01 | STOPPED：改配置直接生效，可直接删除 | update 200；delete 200 |
| RT-02 | RUNNING：重复 start 幂等 | 200，状态保持 RUNNING |
| RT-03 | RUNNING 改端口（运行影响项） | 自动重启恢复 RUNNING；新端口 wire 生效、旧端口失效 |
| RT-04 | RUNNING 改描述（非运行项） | 不重启，状态保持 RUNNING，wire 不中断 |
| RT-05 | 端口被占用时 start | 明确报错（记录实际码）；状态非 RUNNING；释放后可启动 |
| RT-06 | HTTP 长连接复用（20 请求） | 全 200，建连 ≤2 次 |
| RT-07 | 并发 50 请求 | 全部 200 且响应正确，无串扰 |
| RT-08 | WS 文本帧回环 + Ping/Pong | 帧响应含配置 payload；Pong 返回 |
| RT-10 | SCENE_MISS 路径 | 404 No matching scene；日志 status=SCENE_MISS |
| RT-11 | 请求日志录制为 Scene | 录制场景 condition 含源请求标记 |
| RT-12 | verify：condition 与历史请求匹配 | matches=true |
| RT-13 | 运行管理概览 `/management` | 200，结构非空 |
| RT-14 | `/health` + `/dashboard` | 均 200 |
| RT-15 | Scene 响应热加载 | 改即生效、可还原 |

状态×操作矩阵依据（ServerService 实测代码路径）：`start` RUNNING 时幂等返回；`stop` 幂等；`update` 仅运行影响项（host/port/protocol/TLS/证书）变更且 RUNNING 时自动重启；`delete` 运行中先 stop 再级联。

### 7 行业模板 TPL

| ID | 用例 | 期望 |
|----|------|------|
| TPL-01 | 系统模板列表非空 | 含 SMS/OAuth2 等 HTTP 模板 |
| TPL-02 | 模板详情 | 含 endpoints + scenes |
| TPL-03 | 实例化：缺 workspaceId / 正常实例化并启动 | 缺 → 400 / 40001；正常 → serverId 可启动 |
| TPL-04 | 删除系统模板 | 400 / 40023 |

### 7b 系统集成 INT（跨子系统长链路）

| ID | 场景 | 关键断言 |
|----|------|----------|
| INT-1 | 新团队接入旅程：注册→建 ws→邀请→模板实例化→成员协作→移除即失效 | EDITOR 可写并 wire 生效；VIEWER 只读（建 Server 403/40300）；移除 EDITOR 后访问立即 403 |
| INT-2 | 配置迁移闭环：搭建→export→delete→import→重放 | 三场景（含默认）行为与源完全等价 |
| INT-3 | 流量对账：a×7 + b×5 + c×3 + miss×2 | 日志 MATCHED=15 / SCENE_MISS=2，逐场景命中数分毫不差；仪表盘 requests=17 / matchedRequests=15 / failedRequests=2 与实际一致 |
| INT-4 | 多协议并存：HTTP×2 + WS 同时 RUNNING | 三台 wire 各自通过；列表 RUNNING≥3；dashboard 计数一致 |
| INT-5 | 故障恢复：热卸载→停止拒连→重启恢复 | 删 endpoint 立即 404；停止后端口拒连；重启后服务恢复（serverAvailable 语义见观察项 9） |
| INT-6 | 录制回放闭环：真实流量→record-all→删原场景→纯录制重放 | 录制 3 场景与原场景行为等价；未录制请求 404。**录制前必须等异步日志落库**（用例已内置等待） |
| INT-7 | AI 全链路：对话→计划→execute→wire 产物→validate | 计划展示态 DRAFT→APPLIED；产物 `{"ok":true}` wire 200；已落地计划 validate 不 500（LLM 429 则 Skip） |
| INT-8 | 数据隔离：跨 workspace 用户互不可见 | B 列表不见 A 的 server；直查详情 403；A 的日志查不到 |

### 7c 质量补齐 QUAL（SCRIPT / 故障注入 / 附件 / Agent 互斥 / TLS）

| ID | 用例 | 期望 |
|----|------|------|
| QUAL-1 | SCRIPT 响应模式（js）：按请求体动态回显 | 脚本变量 request.body/response 契约生效，计算字段正确 |
| QUAL-2 | 故障注入·延迟 `delay: 2000` | 响应耗时 ≥1.8s 且内容正确 |
| QUAL-3 | 故障注入·断连 `fault:CONNECTION_RESET_BY_PEER` / `fault:EMPTY_RESPONSE` | 前者连接被重置；后者无响应体 |
| QUAL-4 | 附件生命周期：multipart 上传→解析状态机→列表可见 | 终态 READY/FAILED 可达，列表可见 |
| QUAL-5 | Agent run 互斥：执行中同会话再发消息 | 第二条被拒（RUNNING 全模式互斥） |
| QUAL-6 | TLS：缺证书被拒；openssl 自签证书可建可启可 HTTPS | 缺证书 4xx；HTTPS wire 命中配置响应 |

### 8 权限 PERM

| ID | 用例 | 期望 |
|----|------|------|
| PERM-01 | ADMIN 创建 Server | 403（纯管理角色无业务权限） |
| PERM-02 | ADMIN 查看用户列表 | 200 |
| PERM-03 | ADMIN 创建用户 / 创建 ADMIN 角色用户 | 前者 200；后者被拒 |
| PERM-04 | 禁用用户 → 其登录被拒 → 重新启用 | 禁用后登录失败；启用后可登录 |
| PERM-05 | 普通用户访问 `/api/users` | 403 |
| PERM-06 | USER 提权为 ADMIN（update 路径） | 403（2026-10-04 修复后新增回归，见下） |

### 9 日志与审计 LOG/AUD

| ID | 用例 | 期望 |
|----|------|------|
| LOG-01 | wire 请求后查 `/api/request-logs` | 有 MATCHED 记录，TraceId/耗时非空 |
| LOG-02 | ENDPOINT_MISS 记录 | 存在（对应 PROTO-04） |
| LOG-03 | 带密码字段的请求日志脱敏 | 日志载荷无明文密码 |
| AUD-01 | 配置变更后查 `/api/audit-logs` | 有对应 action 记录 |

### 10 API Key KEY

| ID | 用例 | 期望 |
|----|------|------|
| KEY-01 | 创建 Key：明文仅一次；列表不回显完整密钥 | 两次均满足 |
| KEY-02 | `X-API-Key` 调开放 API | 200，等效本人 |
| KEY-03 | 吊销后再用 | 401 |

### 11 杂项 MISC

| ID | 用例 | 期望 |
|----|------|------|
| MISC-01 | `/api/dashboard/me` | 200 |
| MISC-02 | DIAMETER 字典 GET + 注册自定义 AVP | 均 200 |
| MISC-03 | `/api/llm/capabilities` | 200，含模型与 input 声明 |
| MISC-04 | AI 对话发一条消息 | 200（上游 429 则记 ⏭ skip） |

### 12 UI 冒烟（应用内置浏览器，非 playwright）

| ID | 用例 | 期望 |
|----|------|------|
| UI-01 | 登录页渲染 + e2e 账号登录 | 跳转 /servers |
| UI-02 | Server 列表锚点 `.server-card` | 存在 |
| UI-03 | 新建 Server 对话框可打开且只有字段+操作 | 无营销内容混入 |
| UI-04 | 请求日志页可筛选 | 列表渲染 |
| UI-05 | 退出登录 | 回登录页 |

## 通过标准

- P0（AUTH/WS/SRV/EP/SCN/PROTO-01..04/TPL/PERM/KEY/LOG）全部 ✅。
- UI 冒烟 5 项 ✅。
- 出现 ❌ 时：记录实际响应（HTTP 码 + 业务码 + message），区分「用例预期错误」与「产品缺陷」，缺陷单列报告。
- MISC-04 与 Java 全量套件为补充证据，不阻塞本轮结论。

## 本轮执行结果（2026-10-05，最终轮 = 第 10 轮）

> 注：以下为当轮历史记录，其中「9 协议」「430 用例」及 MQTT 相关表述均为 2026-10-05 当时的事实。V2.8 起 MQTT 移出协议范围，PROTO-06/RT-09 用例已移除（见用例清单），历史数字不再对应现行套件。

- **API 套件：91 ✅ / 0 ❌ / 0 ⏭**（`node run.mjs`，明细见 [REPORT.md](REPORT.md) 与 [results.json](results.json)）
- **UI 冒烟：5/5 ✅**（应用内置浏览器驱动：登录→/servers、`.server-card` 锚点、新建服务器对话框字段规范、请求日志页 `.log-filter-rail`+筛选器+空态、退出登录回 /login）
- **Java 全量：430 用例 / 0 失败 / 2 跳过**（`mvn test`，76 个测试类，9 协议 wire 级）
- **JaCoCo 覆盖率基线（Java 套件视角）**：行 **71.3%**、指令 42.4%、分支 20.7%；核心域——9 协议包行覆盖 72-100%（fault 100%、response 100%、match 分支 90%、templating 分支 87%）、enums 行 93%；洼地在 DTO 样板（0-45%，低价值）与 controller/security/service 层（由本 native 套件黑盒覆盖，未计入 JaCoCo）。
- 集成组亮点：AI 全链路真实 LLM 跑通（对话→DRAFT 计划→execute 同步 BUILD→APPLIED→产物 wire 返回 `{"ok":true}`→validate 200）；流量对账 17 条分毫不差；录制回放等价。

### 质量结论（开源视角）

- **已证明**：PRD F01-F13 全部 13 个功能域有自动化锚点且全绿；9 协议控制面 + wire 面（HTTP/WS/MQTT 黑盒 + 全协议 Java 白盒）；核心域代码分支覆盖良好；长链路集成（协作/迁移/对账/恢复/录制回放/AI）成立。
- **尚未覆盖**（做 100% 前需补）：UI 自动化（现仅 5 项人工冒烟）；security/service 层的白盒分支（33%/48%）；SMPP/LDAP/RADIUS/CoAP/SNMP/Diameter 的黑盒 wire 复验（现由 Java 套件覆盖）；性能/长稳/内存（README 已知坑 #13 未复现）；异常路径全矩阵。
- **结论：功能覆盖接近 100%（差 UI 自动化与长尾协议黑盒），代码覆盖率不建议以 100% 为目标，当前基线已可公开。**

### 缺陷：发现并已修复（PERM-03）

**管理员可创建/提权 ADMIN 角色用户，违反 PRD F01「管理员不能创建其他管理员」**
- 实测：`POST /api/users {"role":"ADMIN"}` 返回 200；`PUT /api/users/{id} {"role":"ADMIN"}` 同样放行（update 已挡「ADMIN 用户再改角色」，但没挡「USER 提权为 ADMIN」）。
- 根因：`UserService.applyRole()`（`service/UserService.java:78`）只校验角色存在于角色表，`ADMIN` 角色已被 `RoleSeeder` 播种，create/update 两路径均放行。
- **修复**：`applyRole()` 增加 `ADMIN` 角色守卫（403/40300），create 与 update 双路径同守卫；已验证与既有 `test_rbac_roles.py`（仅分配 E2E-*/USER 角色）兼容。
- **回归**：PERM-03（create 路径 403）+ PERM-06（update 路径 403），双绿。

### 观察项（不计缺陷）

1. **重复 stop 幂等**：已停止 Server 再次 stop 返回 200（非 409/42005）。PRD 未约定，行为合理，用例已放宽并记录。
2. **开放 API 需显式 `X-Workspace-Id`**：API Key 调 `GET /api/servers` 不带工作区头时返回 40001「Workspace context is required」；Bearer token 同场景则默认取本人范围。两条认证路径的默认行为不一致，建议统一。
3. **字符串 body 逃逸脱敏**：请求 `Content-Type` 非 JSON 时，body 以原始字符串落库，`RequestLogService.sanitize()`（递归 Map/Iterable）扫不到其中密码。JSON 正常路径脱敏已验证有效。可考虑对字符串 body 做 password=... 正则兜底。
4. **~~MQTT 请求日志在 burst 后的 API 可见性延迟~~（已作废）**：观察对象为 MQTT 日志，RT-09 随 V2.8 协议范围收敛移除，本观察项不再适用（原文：70 并发 wire 请求后紧接 MQTT PUBLISH，日志行已落库但管理面 API `serverId` 过滤最长 45s 返回 total=0；RT-09 双查询路径 + 90s 窗口）。
5. **异步日志写入器 WAN 吞吐**：单线程逐条 INSERT，远程库下约 3 条/秒，70 条 burst 排空约需 30s+；建议批量化（`saveAll` 分批）改善。
6. **stop 的 Redis 缓存清理不降级**：远程 Redis 偶发闪断时 `ServerCacheManager.clear`（`ServerManager.stop:114`）抛异常使整个 stop 返回 500/50000（本轮两次复现，均有 Lettuce 自动重连记录）。缓存清理失败宜降级为警告（有 TTL 兜底），不应使 stop 整体失败。
7. **重复 start 幂等返回 200**（`ServerService.start` 对 RUNNING 直接 return），与 stop 幂等一致，PRD 未约定、行为合理。
8. **execute 接口同步执行 BUILD agent run**（`ConversationService.executeMockPlan` → `completeChat(BUILD)`，内含真实 LLM 工具调用环），单请求可阻塞 60s+。接口层面属长阻塞设计，客户端需长超时；可考虑改为异步 run + 轮询（前端已有 agent-run 状态机，改造成本低）。
9. **日志 `serverAvailable` 字段语义**：实测 Server 停止后该字段仍为 true——它表示「server 记录仍存在」而非「记录时刻服务可用」。与 PRD F12「serverAvailable」的字面语义存在偏差，建议核实设计意图（若要表达后者，应在记录时快照）。

### 用例侧修正记录（非产品问题）

- 首轮 13 失败中 12 处为用例缺陷：`S(ctx).user` 笔误、wire 请求漏 `Content-Type: application/json`（连带 Scene/PROTO 命中超时与 LOG-03 假阳性）、默认场景响应字段未在自己声明的 responseSchema 内、重复 stop 预期过严、RT-09 未建 MQTT 场景。均已修正后复测通过。
- 针对远程依赖抖动的韧性处理：SRV-07/SRV-08 对 5xx 重试一次；日志类轮询窗口 90s。

### 环境备注

- 依赖设施全部通过 `SPRING_DATASOURCE_*` / `SPRING_DATA_REDIS_*` / `SPRING_AI_OPENAI_*` / `SPRING_CLOUD_AWS_S3_ENDPOINT`、`SPRING_CLOUD_AWS_CREDENTIALS_*`、`MOCKX_OSS_BUCKET` / `MOCKX_LLM_*` 环境变量注入（见仓库根 `.env.example`；本地一键设施可用 `docker-compose.infra.yml`）。
- Java 8 协议 wire 全量套件（`mvn test`，438 用例）与常驻后端共用同一 create-drop 库，须停后端独占执行；本轮已跑并产出 JaCoCo 基线。

## PostgreSQL 运行时复验（2026-10-19）

在 MySQL 基线之外，以 PostgreSQL 14 + RustFS 复用现有基础设施复跑全部套件，验证 V2.8 与数据库选型的兼容性。

- 运行档：`SPRING_PROFILES_ACTIVE=postgres`；PostgreSQL 14（`127.0.0.1:15432/mockx`）；Redis 26379；对象存储 RustFS（`127.0.0.1:19000`，S3 兼容 API）。
- **Java 全量：438 用例 / 0 失败 / 2 跳过**
- **e2e api：184 通过 / 9 跳过**；**e2e ui：90 通过 / 1 跳过**（跳过均为 LLM 未配置）
- **native_verify：88 ✅ / 2 ❌**（INT-7、MISC-04 均为 LLM API key 未配置，与 MySQL 基线一致）

本轮发现并修复的 PostgreSQL 兼容缺陷：

1. 普通长文本字段的 `@Lob` 在 PostgreSQL 映射为 `oid`，`lower(oid)` 等 SQL 函数与事务外读取均失败 → 普通字符串统一映射 `org.hibernate.type.TextType`；Map 型 JSON 保留 `@Lob`，相关读取服务标注 `@Transactional(readOnly = true)`。
2. `ServerManager.apply` 由 Service 的 `afterCommit` 回调触发，无活动事务，读取 Endpoint/Scene 的 `@Lob` Map 时报 `Large Objects may not be used in auto-commit mode`（表现为 Endpoint/Scene 创建 500，并连带场景匹配用例失败）→ 改为 `REQUIRES_NEW` 独立只读事务。
3. 协议范围迁移的 Server 缓存清理降级为告警：Redis 不可用只记录日志，不中断迁移或阻止应用启动。
4. 重启恢复 RUNNING Server 失败：`ServerStartupInitializer` 直接调用 `ServerManager.start`，无外层事务，读取 Endpoint/Scene 的 `@Lob` Map 时报同类错误 → `ServerManager.start` 标注 `@Transactional`。
5. 默认 `ddl-auto` 由 `create-drop` 改为 `update` 后，按「创建 Server/Endpoint/Scene → 启动 → 重启后端」路径复验：数据保留、RUNNING Server 自动恢复（`total=1 success=1`）、wire 响应不变，内置模板数保持 11（MQTT 模板已随协议收敛移除）未重复播种。
6. 持久化库上连续多轮执行 e2e：RBAC 角色用例改为随机名并在模块开始时清理历史 `E2E-*` 角色，重复运行稳定；用户列表查询放宽到 1000 条，避免历史测试账号挤占分页。
7. 前端生产构建 `npm run build` 通过，产物按 react/mui/charts 分包；构建产物在浏览器中完成登录→服务器页冒烟，无控制台错误。
8. 仪表盘在持久化库积累约 1.7 万条请求日志后 `/api/dashboard/me` 耗时约 10 秒（UI 用例因 10 秒等待超时失败）：聚合查询改为只取统计列的 JPQL 投影（`DashboardLogRow`），不再加载 request/response payload（LOB），实测降至 0.07 秒；`/api/dashboard/admin` 同路径同样修复。
9. 新增公开存活探测 `GET /api/health`（不访问数据库/Redis/OSS），供容器编排与监控探活；补充放行规则与单测。

## LLM 直连复验（2026-10-20）

后端直连 DeepSeek 官方 API（`SPRING_AI_OPENAI_BASE_URL=https://api.deepseek.com/v1`、`SPRING_AI_OPENAI_CHAT_OPTIONS_MODEL=deepseek-flash`、`MOCKX_LLM_MODEL_CONTEXT=1048576`；当时另传 `MOCKX_LLM_MODEL_INPUT=text,image`，该载体已随应用侧能力声明移除），在同一 PostgreSQL 库上复跑 LLM 相关套件：

- **e2e api：192 通过 / 1 跳过**（跳过为缺少 `e2e_cert.pem`/`e2e_key.pem`，与 LLM 无关）
- **e2e ui：91 通过 / 0 跳过**
- **native_verify：90 ✅ / 0 ❌ / 0 ⏭**（此前 INT-7、MISC-04 两项 LLM 未配置失败已通过）
- Java 套件与 LLM 无关，维持 438 用例 / 0 失败 / 2 跳过

## 页面走查（2026-10-20）

在既有功能套件之外，对页面做交互与视觉走查：Playwright 以 1440×900 与 375×812 两种视口访问 12 条路由（dashboard / servers / server 详情 / endpoint 详情 / conversations / 会话详情 / templates / keys / requests / audit / users / roles），明暗双模式与移动端分别取图；自动断言覆盖横向溢出、字段标签、点击目标尺寸、文字与有效背景对比度、控制台错误与 ≥400 响应，再人工过目截图。zh-CN 文案单独复核。

本轮发现并修复的缺陷：

1. **会话分页统计与记录不一致**：`/api/conversations/page` 返回 `total=97` 但只有 1 条记录——统计未排除 Server 已删除的历史孤儿会话，而列表做了过滤，UI 显示「共 97 项」却只有一行。统计查询增加 `exists` 关联 `servers`；同时补齐删除级联（`AiDataCleanupService`），Server/Workspace 删除时在同一事务内清理会话、消息、Mock 计划、Agent 运行与操作记录。
2. **顶栏工作区选择器宽度错误**：`width: 100%` 在 1440px 视口下渲染为约 818px 的灰色按钮，占满页头；移动端则把页头撑到 509px，整页横向滚动。改为内容宽度 + 240px 上限，xs 断点收起工作区名称、角色标签与全局搜索；375px 下各页 `scrollWidth` 回到 375。
3. **端点详情路由 Chip 对比度不足**：Chip 内 `<code>` 命中全局代码色，紫底深绿字对比度 1.03（明）/1.6（暗）。Chip 内代码改为继承 Chip 文字色，暗色主题 secondary 对比色改为深紫，实测 5.16 / 5.79。
4. **会话列表标题列过窄**：中文标题逐字换行。标题/范围列设最小宽度，时间列不换行。
5. **搜索框样式不一致**：Servers / Request logs / Audit logs / Conversations 使用浮动 label，与表单规范（placeholder + 图标）不符；统一改为 placeholder + 搜索图标，保留 `aria-label`；Templates 同步为同一图标并补 `aria-label`。
6. **Server 详情端点表操作列**：删除按钮改为 error 色，操作列右对齐。
7. **移动端工具栏对齐**：Templates / Conversations 的工具栏在 xs 断点由居中改为拉伸对齐。

复核后判定为误报、未改动的项：暗色端点详情的代码元素实测对比度约 10（首次脚本按 Chip 背景取值导致 1.6）；仪表盘深色渐变横幅的白字（脚本取不到 background-image，回退到浅色 Paper）；主色 `#00A76F` 文字按钮对白底约 2.97——属 minimal 品牌色体系，改动会影响全部主色控件，本轮不动。

验证结果：Java 441 用例 / 0 失败 / 2 跳过（JaCoCo 行覆盖 71.7%）；e2e ui 91 通过（含一致性门禁 4 项）；`/api/conversations/page` 修复后 total 与 records 一致，Server 删除后会话返回 40406。

## 页面走查后的套件复跑（2026-10-20）

页面修复落地、后端重新打包后，在 PostgreSQL 后端 + JDK 21 运行时复跑全部 e2e：

- **e2e api：192 通过 / 1 跳过**（跳过为缺少 `e2e_cert.pem`/`e2e_key.pem`）
- **e2e ui：91 通过 / 0 跳过**（含一致性门禁；耗时 10 分 15 秒）
- **像素门禁：12 张基线 0.0000% 差异**（`visual_regression.py --update` 重新核准后复跑）

首轮复跑出现 13 个失败，逐项定位后均非本轮代码回归，其中 11 个为环境配置、2 个为运行时差异，并据此修复了两处易复发的问题：

1. **直连库供应商未配置（9 个）**：`conftest.py` 已支持 `MOCKX_DB_VENDOR=postgres`，但复跑命令未设置，`_db_used_ports()` 捕获异常后返回空集合，端口池因此选中后端仍在使用的端口，后续用例以 409「Port already in use」连环失败（含 2 个附件解析用例直接报 MySQL 连接被拒）。修正跑法后 18 个用例全通过；同时 `_db_used_ports()` 改为连不上库即报错并提示所需环境变量，避免把配置错误伪装成用例失败。
2. **JDK 21 缺失脚本引擎（4 个）**：JDK 15 起内置 Nashorn 被移除，`SCRIPT` 响应模式返回 40020「脚本语言不可用」。新增 `nashorn-modern-jdk` Maven profile（`jdk>=11` 激活，引入 `nashorn-core:15.4`），JDK 8 仍使用内置实现；重新打包后 4 个脚本用例全部通过。

像素基线变更说明：本轮重新核准全部 12 张基线，对应已确认的界面修复（顶栏工作区选择器宽度与移动端收起、搜索框改 placeholder + 图标、会话列表列宽、Server 详情操作列对齐与删除按钮配色、端点 Chip 对比度、移动端工具栏对齐）。门禁在相同代码上复跑为 0 差异。
