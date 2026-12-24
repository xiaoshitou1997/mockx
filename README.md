# MockX

Protocol-grade. Not replay.

MockX 是一个面向外部依赖联调的真实协议服务端 Mock 平台，支持 HTTP、WebSocket、CoAP、SNMP、Diameter、SMPP、LDAP 和 RADIUS 共 8 种协议。它不是报文回放工具，而是启动真实协议服务端，承载连接、会话、心跳、编解码和错误处理，并将业务路由、场景匹配与响应构造交由用户配置。

## 文档

| 文档 | 内容 |
|------|------|
| [docs/PRD.md](docs/PRD.md) | 产品需求：定位、核心概念、角色权限矩阵、用户故事、功能需求 |
| [docs/HLD.md](docs/HLD.md) | 高层设计：架构、领域模型、权限实现、环境依赖、前端设计体系、交互规范 |
| [CLAUDE.md](CLAUDE.md) / [AGENTS.md](AGENTS.md) | AI 协作开发指令（界面规范、领域一致性、测试约定） |
| [e2e/mockx_full_suite/README.md](e2e/mockx_full_suite/README.md) | 测试套件：运行方式、文件结构、门禁、已知问题 |
| [CONTRIBUTING.md](CONTRIBUTING.md) | 贡献流程、代码约定、测试要求 |
| [CHANGELOG.md](CHANGELOG.md) | 版本更新记录 |
| [SECURITY.md](SECURITY.md) | 漏洞报告渠道与部署安全注意事项 |

## 核心概念

| 层 | 概念 | 职责 |
|----|------|------|
| 协议服务层 | **Server** | 真实协议服务实例：监听端口、协议栈、连接/会话/心跳、编解码 |
| 业务定义层 | **Endpoint** | 业务接口/信令：路由、契约、响应模式（`SCENE` / `SCRIPT`） |
| 场景响应层 | **Scene** | 业务场景：匹配条件 `condition` + 响应 `responsePayload`；空条件为默认场景 |

架构、领域模型与权限实现的完整设计见 [docs/HLD.md](docs/HLD.md)。

## 本地运行

### 前置

- JDK 21、Maven 3.9+、Node 18+
- 构建在 JDK 11+ 时自动引入独立 Nashorn（`nashorn-core`，Maven profile `nashorn-modern-jdk`），保证 Endpoint「脚本响应」模式可用。Docker 镜像基于 JDK 21

### 1. 准备数据库

PostgreSQL 16+（团队基线库）。最快的本地方式：

```bash
docker compose -f docker-compose.infra.yml up -d postgres
```

自动建 `mockx` 库（默认用户 `infra`，密码经 `POSTGRES_PASSWORD` 覆盖；本机已有公共 infra PostgreSQL 占用 `15432` 时直接复用，无需重复启动）。表结构由 Hibernate 在启动时自动创建/补齐，业务数据默认**持久保留**（`spring.jpa.hibernate.ddl-auto=update`，可用 `SPRING_JPA_HIBERNATE_DDL_AUTO` 覆盖；一次性开发/测试环境可设 `create-drop` 让每次重启清库）。内置模板与 Diameter AVP 字典由 Flyway 版本化迁移幂等播种（V15/V16），重复执行不会重复写入。

### 2. 启动后端

```bash
mvn -pl mockx-service -am spring-boot:run
```

后端 API：`http://localhost:8917`，存活探测 `GET /api/health`。账号由环境变量决定：`MOCKX_ADMIN_USERNAME/MOCKX_ADMIN_PASSWORD_HASH`（初始管理员口令以 BCrypt 哈希注入，管理员缺失且未配置哈希时拒绝启动；哈希生成 `htpasswd -bnBC 10 "" '<明文口令>' | tr -d ':\n'`）`MOCKX_JWT_SECRET` 未配置时同样拒绝启动。本地口令登录面向初始管理员与管理员建号用户，常规用户走 OIDC 联邦登录（SSO）。

### 3. 启动前端

```bash
cd mockx-web
npm install
npx vite --port 9879 --host 127.0.0.1
```

前端：`http://localhost:9879`，开发代理 `/api` 到后端 `8917`。必须绑 `127.0.0.1`：Vite 默认可能只绑 IPv6，e2e（`MOCKX_WEB`）连不上。

### 配置

所有外部依赖与敏感信息全部通过环境变量注入，变量名由配置 key 机械可导（点与连字符都转下划线、整体转大写），默认值指向 `127.0.0.1`（见 [.env.example](.env.example)，复制为 `.env` 后填写，不要提交真实值）：`SPRING_DATASOURCE_URL/USERNAME/PASSWORD`、`SPRING_DATA_REDIS_HOST/PORT/PASSWORD`、`SPRING_AI_OPENAI_BASE_URL/API_KEY/CHAT_OPTIONS_MODEL`、`SPRING_CLOUD_AWS_S3_ENDPOINT`、`SPRING_CLOUD_AWS_CREDENTIALS_ACCESS_KEY/SECRET_KEY`、`MOCKX_OSS_BUCKET`、`MOCKX_LLM_MODEL_CONTEXT`、`MOCKX_JWT_SECRET`、`MOCKX_ADMIN_USERNAME/PASSWORD_HASH`（BCrypt 哈希）、`MOCKX_CORS_ALLOWED_ORIGINS`（默认空=不注册 CORS 映射，跨域部署显式配白名单）。

数据库为 PostgreSQL 16+（数据源经 `SPRING_DATASOURCE_*` 覆盖）。e2e 直连数据库的用例默认 `MOCKX_DB_VENDOR=postgres`，并配合 `MOCKX_DB_HOST/PORT/USER/PASSWORD` 指定连接。

LLM 和 OSS 是平台基础设施，不向用户提供 Provider 管理。LLM 经 Spring AI（OpenAI 兼容协议）接入 LiteLLM 网关或任意兼容端点，用于 AI 对话 / Mock 计划，缺省时仅 AI 功能不可用；`SPRING_AI_OPENAI_BASE_URL` 为网关根地址（不含 `/v1`，Spring AI 自动拼接 `/v1/chat/completions`）；模型标识与凭据以 `spring.ai.openai.*` 为单一事实源（`SPRING_AI_OPENAI_CHAT_OPTIONS_MODEL` / `SPRING_AI_OPENAI_API_KEY`）。图片输入是模型默认能力，不做应用侧能力声明；上游模型不支持时按上游错误暴露。OSS 为 MinIO（S3 兼容 API），启动自动建 bucket。

### 一键本地设施（Docker）

```bash
docker compose -f docker-compose.infra.yml up -d
```

拉起 PostgreSQL 17（:15432，自动建 `mockx` 库，用户 `infra`）+ Redis 7（:6379）+ MinIO（:9000，控制台 :9001），密码可通过 `.env` 覆盖。随后启动后端：

```bash
MOCKX_JWT_SECRET='<长随机串>' \
MOCKX_ADMIN_PASSWORD_HASH='<BCrypt 哈希（生成命令见上节）>' \
SPRING_DATASOURCE_PASSWORD='change-me' \
SPRING_DATA_REDIS_PASSWORD='mockx-redis' \
SPRING_CLOUD_AWS_CREDENTIALS_ACCESS_KEY='minioadmin' \
SPRING_CLOUD_AWS_CREDENTIALS_SECRET_KEY='minioadmin' \
SPRING_AI_OPENAI_API_KEY='<你的LLM密钥>' \
mvn -pl mockx-service -am spring-boot:run -Dspring-boot.run.jvmArguments='-XX:+HeapDumpOnOutOfMemoryError'
```

## Docker 一键运行

```bash
docker compose up -d --build
```

Compose 启动独立的 API 与 Web 容器，不内置数据库；默认通过 `host.docker.internal` 连接宿主上的 `docker-compose.infra.yml`（PostgreSQL `infra` / Redis `mockx-redis` / MinIO `minioadmin`）。最快的本地起法：

```bash
docker compose -f docker-compose.infra.yml up -d
docker compose up -d --build
```

生产部署请用 `SPRING_DATASOURCE_*`、`SPRING_DATA_REDIS_*`、`SPRING_AI_OPENAI_*`、`SPRING_CLOUD_AWS_S3_ENDPOINT`、`SPRING_CLOUD_AWS_CREDENTIALS_*`、`MOCKX_OSS_BUCKET`、`MOCKX_JWT_SECRET` 等指向真实设施，并修改默认密码与 JWT 密钥。访问 `http://localhost:9879`。可复制 `.env.example` 为本地 `.env` 后填写；不要提交真实密码。

Mock Server 监听端口需与宿主机映射一致：Compose 默认映射 `8081-8090`，使用其他端口时在 `docker-compose.yml` 的 `ports` 中补充映射（例如 `"9000-9099:9000-9099"`）。

## 快速体验（HTTP）

> 管理员为纯管理角色（管理用户、只读浏览全平台），无业务操作权限。首次启动请先以 `admin` 在「用户管理」新建一个普通用户，再用该用户登录执行以下步骤。

1. 登录后进入「Server 管理」，新建一个 `HTTP` Server（如端口 8081），点击「启动」。
2. 进入该 Server 配置页，新建 Endpoint：`route = {"method":"GET","path":"/api/hello"}`。
3. 新建默认 Scene：`responsePayload = {"status_code":200,"body":{"msg":"hi"}}`。
4. 访问 `http://localhost:8081/api/hello`，即可得到该响应。

## 内置行业模板

内置模板可直接实例化为可启动的 Server：

- HTTP：SMS 短信平台、3A 认证授权计费、OAuth2/OIDC Provider、GBA BSF Bootstrapping、GAT1400 视图库。
- Diameter：DRA 双信令认证、Gy 在线计费、EAP AAA 认证。
- SNMP：网络设备。
- CoAP：传感器。

`Echo API` 作为调试样例保留，不属于行业模板。

## 其他能力

- **AI 工作区**：基于对话和附件收集 Mock 配置需求，自然语言问答；Agent「计划 → 确认 → 应用」直接生成服务器/端点/场景。
- **HTTP 路径参数**：Endpoint 路由支持 `/users/{id}`，命中后 `path_variables` 可用于 Scene 匹配。
- **DIAMETER 字典外 AVP**：响应 AVP 可显式声明 `{"code":9999,"type":"OCTETSTRING","value":"x","vendor_id":0}`，不再被静默丢弃。
- **前端协议编辑器**：按 8 协议提供独立路由编辑器；DIAMETER AVP 字典经 `GET /api/diameter/dictionary` 提供。

## MCP Server（AI 客户端接入）

MockX 作为 MCP server 供开发者的 AI 客户端（Claude Code、Cursor 等）直接操作 Mock 平台。

- 端点：`http://<mockx-host>:8917/mcp`（Streamable HTTP，MCP 2025-06-18 规范）
- 鉴权：请求头 `X-API-Key: <你的 API Key>`（在「API 密钥」页创建；工具调用以属主身份执行，权限守卫与页面一致）
- 工具（7）：create_server / list_servers / delete_server / add_endpoint / list_endpoints / query_request_logs / generate_mock（AI 生成 Mock 并直接落地）
- 示例（Claude Code）：`claude mcp add --transport http mockx http://localhost:8917/mcp --header "X-API-Key: <你的 Key>"`

## 验证与测试

```bash
# Java 套件：8 协议 wire 级闭环（真实协议客户端回环），441 用例；产出 JaCoCo 报告
cd mockx-service && mvn test

# Python e2e 全量（约 11-13 分钟）；api / ui 子目录可单独跑
python -m pytest e2e/mockx_full_suite -q

# UI 一致性门禁（改任何前端表单/按钮后必跑）
python -m pytest e2e/mockx_full_suite/ui/test_ui_consistency.py -q

# 原生验证套件（Node 零依赖，90 项：功能/运行时/集成/质量 + AI 全链路）
node e2e/native_verify/run.mjs
```

质量基线（2026-10-20，LLM 直连 DeepSeek `deepseek-flash`）：Java 441 用例 0 失败；native 90 ✅ / 0 ❌；e2e api 192 通过 / 1 跳过（缺少 e2e 证书）、e2e ui 91 通过 / 0 跳过；JaCoCo 行覆盖 71.7%（8 协议核心域 72-100%）。功能清单（117 项，代码反推）见 [e2e/mockx_full_suite/TEST_CASES.md](e2e/mockx_full_suite/TEST_CASES.md)，本轮验证计划与结果见 [e2e/native_verify/TEST_PLAN.md](e2e/native_verify/TEST_PLAN.md)。可用 `MOCKX_API_BASE`、`MOCKX_WEB`、`MOCKX_E2E_USERNAME`、`MOCKX_E2E_PASSWORD` 覆盖本地默认连接与凭据。

## 已知坑

1. 后端连续跑 20+ 分钟可能静默死亡（疑似内存压力）——长跑分段执行，已加 `-XX:+HeapDumpOnOutOfMemoryError` 抓现场。
2. 默认 `ddl-auto=update`，重启保留数据；若显式设置 `SPRING_JPA_HIBERNATE_DDL_AUTO=create-drop`（旧行为），每次重启清库，只剩种子账号 + 内置模板。
3. 后端异常退出后 Netty 监听残留占用 e2e 端口池（18100-18599）——重启后端即可释放。
4. LLM 免费额度限流：AI 相关测试 429 时自动 skip；连续跑多轮会耗尽额度。
5. UI 测试会注册临时用户（`euireg_*` 等）累积，必要时 SQL 清理（仅保留 admin/e2e）。
