# MockX 全量测试套件（API + UI）

覆盖后端全部接口域、前端全部页面/路由/交互，以及 HTTP 协议 wire 级真实闭环。
本套件是接口与 UI 验证的唯一事实源（2026-12-18 退役 `mockx-service/src/test/python` 旧三件套）。

## 前置条件

- 后端已启动：`http://127.0.0.1:8917`（`cd mockx-service && mvn spring-boot:run`）
- 前端已启动：`http://127.0.0.1:9879`（`cd mockx-web && npm run dev`）
- 账号可用：`e2e / changeme123`（USER）、`admin / changeme123`（ADMIN）
- Python 依赖：`pip install pytest requests playwright && playwright install chromium`
- 协议 wire 测试额外依赖：`pip install pysnmp aiocoap ldap3 pyrad`（SNMP/CoAP/LDAP/RADIUS 真实客户端，缺失时对应用例报 ModuleNotFoundError）

## 运行

```bash
# 全量（约 11-13 分钟）
python -m pytest e2e/mockx_full_suite -q

# 只跑 API 层
python -m pytest e2e/mockx_full_suite/api -q

# 只跑 UI 层
python -m pytest e2e/mockx_full_suite/ui -q

# 单个文件 / 单个用例
python -m pytest e2e/mockx_full_suite/api/test_servers.py -q
python -m pytest e2e/mockx_full_suite/ui/test_shell.py::TestAuthPages -v

# 有头模式看浏览器操作（调试用）
MOCKX_E2E_HEADLESS=0 python -m pytest e2e/mockx_full_suite/ui -q
```

## 环境变量

| 变量 | 默认值 | 说明 |
|------|--------|------|
| `MOCKX_API_BASE` | `http://127.0.0.1:8917` | 后端地址 |
| `MOCKX_WEB` | `http://127.0.0.1:9879` | 前端地址 |
| `MOCKX_E2E_USERNAME/PASSWORD` | `e2e / changeme123` | 普通用户（测试用户由管理员经系统建号功能幂等创建） |
| `MOCKX_ADMIN_USERNAME/PASSWORD` | `admin / changeme123` | 管理员 |
| `MOCKX_E2E_HEADLESS` | `1` | UI 测试是否无头 |
| `MOCKX_TEST_TIMEOUT` | `20` | API 超时秒数 |
| `MOCKX_DB_VENDOR` | `mysql` | 被测库类型；PostgreSQL 后端必须设为 `postgres`（否则直连库断言与端口分配全部失败） |
| `MOCKX_DB_HOST/PORT` | `127.0.0.1:3306`（postgres 为 `5432`） | 被测库地址 |
| `MOCKX_DB_USER/PASSWORD` | `root` / 空（postgres 为 `infra`） | 被测库账号 |

PostgreSQL 后端（`SPRING_PROFILES_ACTIVE=postgres`）运行示例：

```bash
MOCKX_DB_VENDOR=postgres MOCKX_DB_PORT=15432 MOCKX_DB_USER=infra \
MOCKX_DB_PASSWORD=*** python -m pytest e2e/mockx_full_suite/api -q
```

直连库同时用于状态断言与端口池分配：连不上时 `_db_used_ports()` 会直接报错终止，而不是分配出后端已占用的端口、让后续用例以 409「Port already in use」的形式连环失败。

## TLS 测试证书

HTTPS 用例需要一对**本地自签**证书，仓库不保存私钥。首次运行前在套件目录生成：

```bash
cd e2e/mockx_full_suite
openssl req -x509 -newkey rsa:2048 -nodes -sha256 -days 365 \
  -keyout e2e_key.pem -out e2e_cert.pem -subj "/CN=localhost"
```

未生成时 `TestTlsServer` 相关用例自动跳过（`e2e_cert.pem/e2e_key.pem 不存在`），其余用例不受影响。

> **Windows（git-bash/MSYS）注意**：MSYS 会把 `-subj "/CN=localhost"` 当路径转换，产出 **空 DN 证书**——openssl 自身不报错，但 JDK 8 的 `CertificateFactory` 解析直接抛 `Empty issuer DN not allowed`，表现为 Server 启动 500「Input stream not contain valid certificates」。生成前禁用转换并校验：
>
> ```bash
> MSYS2_ARG_CONV_EXCL='*' openssl req -x509 -newkey rsa:2048 -nodes -sha256 -days 365 \
>   -keyout e2e_key.pem -out e2e_cert.pem -subj "/CN=localhost"
> openssl x509 -in e2e_cert.pem -noout -subject   # 必须输出 subject=CN=localhost，不能为空
> ```


## 文件结构

```
e2e/mockx_full_suite/
├── conftest.py                  # Api 客户端/Playwright fixtures/端口池/自动清理
├── api/
│   ├── test_auth.py             # 登录/注册/改密/401/403 权限边界
│   ├── test_servers.py          # Server CRUD/启停/克隆/导入导出/筛选/端口冲突
│   ├── test_mock_loop.py        # Endpoint/Scene CRUD + HTTP wire 闭环 + 非HTTP协议控制面
│   ├── test_platform.py         # 工作区/用户/角色/审计/APIKey/模板/Dashboard/LLM/字典
│   └── test_ai_workspace.py     # 真实 LLM 对话/Agent 工具调用/附件上传 MinIO/多轮上下文
└── ui/
    ├── test_shell.py            # 登录注册/路由守卫/导航/主题/语言/账户/移动端
    ├── test_servers_ui.py       # 服务器列表卡片+表格/创建对话框/启停/克隆/导出/删除
    ├── test_endpoint_detail_ui.py # 端点详情：场景 CRUD/优先级排序/默认场景
    ├── test_conversations_ui.py # 对话列表/搜索/归档/详情页
    └── test_pages_ui.py         # 仪表盘/请求日志/审计/模板/对话/设置/管理端
```

AI 工作区测试依赖 `application.yml` 中的真实 LLM（agnes-2.5-flash）与 OSS（MinIO）
可用；LLM 真实调用约 3-30s/条，只断言结构不断言内容。

## 设计要点

- **真实行为断言**：所有断言先经实测校准（如：同端口创建即 409/42002、
  条件匹配是 requestPayload 子集语义、API Key 删除为软删除、
  场景同 condition canonical 判重 43003）。
- **测试隔离**：UI fixture 每个用例前后清理 `E2E-` 前缀服务器；端口从
  18100-18199 池分配；名字带随机后缀防跨运行残留。
- **混合造数**：列表数据用 API 造（快、稳），交互路径用 UI 走（真）。
- **异步友好**：请求日志异步落库、状态流转、列表刷新全部轮询等待。

## 已知产品问题与修复状态（2026-08-20 修复批次后）

已修复（对应 xfail 已移除、用例转正向通过）：

1. ✅ **禁用用户不停机+端口泄漏**：`ServerManager.stopAllOfUser` 误用按 workspaceId
   过滤的查询。已新增 `findByOwnerUserIdAndStatus` 并修正调用（ServerManager.java / ServerRepository.java）。
2. ✅ **管理员跨工作区视图不可用**：ADMIN 角色缺 `SERVER_LIST`（`SERVER_VIEW_ALL` 为
   死权限）。已在 RoleSeeder 给 ADMIN 增加 `SERVER_LIST`。
3. ✅ **logout 后 JWT 仍有效**：新增 `TokenBlacklistService`（Redis 持久化、
   进程内兜底，TTL=token 剩余有效期），`/api/auth/logout` 拉黑当前 token，
   `JwtAuthenticationFilter` 解析后先查黑名单。
4. ✅ **附件孤儿导致用户附件列表 404**：删除 server 时级联删除附件
   （ServerService.delete + AttachmentRepository.deleteByServerId）。
5. ✅ **畸形 JSON 导入服务器 500**：`importConfig` 增加前置校验与协议枚举解析
   兜底，统一返回 400/40000。
6. ✅ **Diameter 字典注册畸形请求 500**：`registerAvp` 参数校验返回 400/40000。
   （注：原记录「USER 收到 400 而非 403」为误判——USER 角色本就含
   DIAMETER_DICT_MANAGE，400 是正确响应。）
7. ✅ **Agent submit_mock_plan 畸形字段 500**：反序列化异常转为业务错误
   400/40025；工具 schema 补充字段类型约束（Map 必须为对象）。模型生成质量
   仍依赖提示词，正向「计划→确认→应用」闭环未纳入自动化（行为不确定）。
8. ✅ **卡片图标按钮无 aria-label**：Servers.tsx 与 ServerDetail.tsx 的全部
   IconButton 已补（与 Tooltip 同文案）。
9. ✅ **admin 登录落点错误（修复 #2 时暴露的前端既有 bug）**：登录跳转原先依赖
   尚未更新的 React state（`auth.isAdmin` 闭包为 null）导致 admin 落 /servers；
   现按登录响应中的 role 决定跳转（auth.tsx login/register 返回 data；
   AuthPage.tsx 使用 data.role）。

10. ✅ **Agent 计划落库后序列化 500（JSR310 缺失）**：`JsonUtils` 私有
    ObjectMapper 未注册 `JavaTimeModule`，序列化含 `LocalDateTime` 的
    `MockPlanView` 抛异常。已注册模块（JsonUtils.java）。修复后
    「计划→确认→应用」全链路首次跑通并自动化固化
    （test_agent_plan_flow.py：模型提交计划 → DRAFT → 确认 → APPLIED →
    端点/场景真实生成 → wire 验证）。
11. ✅ **模板实例化缺 workspaceId 时 NPE 500**：`TemplateController.instantiate`
    对 body.get("workspaceId") 直接强转。已加类型校验返回 400/40001。
    （端口被占时的行为是设计如此：portHint 仅作提示，自动改用可用端口。）
12. ✅ **LLM 上游限流(429)导致 500**：`OpenAiCompatibleClient` 未捕获
    HttpStatusCodeException。已转为业务错误 400/40030；LLM 依赖用例在
    限流时自动 skip 而非 fail。

待观察：

13. **高压长跑后端进程曾被外力终止**（单次现象，疑似内存压力）：未复现，
    未定位。生产部署建议加内存监控。

非 bug（行为说明）：

11. 已登录访问 `/login` 不强制跳转应用内。

## UI 一致性门禁（test_ui_consistency.py）

遍历全站页面 + 对话框，断言控件几何/标注一致性。规则：同类同高（允差 2px）、主档字段必须有 label/aria-label、按钮高度在标准档位、工具栏筛选宽度档位（下拉 150 / 搜索 260 / 日期 180）。

**三档制**（有意设计，不是 bug）：

- 工具栏档：输入/下拉 40px 高、宽 150（搜索 260、日期 180）
- 表单主档：对话框字段 56px 高（MUI 默认）
- 密集编辑档：表格内/分页器/KV 编辑器/行内开关（`dense-editor` class 标记），豁免主档同高要求

按钮档位：30（表格行内）/ 34 / 36 / 40 / 44 / 48 / 56 / 72。

改任何前端表单/按钮后跑一遍门禁，它会精确报出哪个控件哪个尺寸偏离。像素级回归另见 `ui/visual_regression.py`（基准核准与纪律见 docs/HLD.md §交互与设计规范）。

## UI 系统门禁（test_ui_system_gate.py）

组件协调的机检层，18 项（静态扫描 + 运行时）：i18n 全量对账、图标按钮可访问名、控件族档位、静态令牌（间距/圆角/硬编码色）、暗色对比度、375px 溢出、对话框宽度档、加载态、页头标题档、表单协调、焦点可见、排版档、hover 反馈、禁用态语义，以及图表体系两项：

- `TestChartEntry`（静态）：图表只能经 `components/chart` 的唯一入口；`options` 出自 `useChart`；皮肤选择器只收口在图表模块内；每张图给 `description`（数据图）或 `decorative`（装饰图）。
- `TestChartRendering`（运行时）：造真实流量后按 minimals 付费版预览实测口径逐项核对仪表盘图表——网格/轴标/柱形/图例/环形中心/迷你图尺寸/无障碍属性，tooltip 明暗两态的表面色与内距，24/30 桶的稀疏轴标与不斜排。

规范正文见 docs/HLD.md §6.10。

## 多用户令牌获取

本地口令登录面向初始管理员及管理员建号用户。多用户隔离用例由管理员 `POST /api/users` 建号
（统一初始密码约定见 `conftest.USER_PASS`），再经 `conftest.e2e_token_for(username)`
走正常 `POST /api/auth/login` 获取该账号令牌。
