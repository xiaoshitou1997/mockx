# 更新日志

本项目遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 结构。

## [1.2.0] - 2026-10-19

### 变更

- 协议范围收敛为 8 种：HTTP/HTTPS、WebSocket、LDAP、RADIUS、SMPP、Diameter、SNMP、CoAP；MQTT 移出 V1（Broker 属基础设施，不作为业务服务端 Mock 对象）
- 新增启动期幂等迁移：自动清理历史 MQTT 资源（服务器、端点、场景、日志、附件记录、AI 会话/计划及模板）
- 数据库默认 `ddl-auto` 由 `create-drop` 改为 `update`：**重启保留业务数据**；一次性环境可用 `MOCKX_DDL_AUTO=create-drop` 恢复清库语义
- 新增 PostgreSQL 运行档（`SPRING_PROFILES_ACTIVE=postgres`），普通长文本字段映射 `TextType`，Map 型 JSON 字段读取纳入事务
- OSS bucket 支持 `MOCKX_OSS_BUCKET` 配置
- 新增 `MOCKX_E2E_ENABLED`：容器化部署默认不播种测试账号，本地联调按需开启
- Docker Compose 补齐 Redis / LLM / OSS 环境变量，修正 LLM 模型变量名与默认值，支持 `host.docker.internal` 访问宿主基础设施
- 新增公开存活探测接口 `GET /api/health`，供容器编排与监控探活

### 修复

- 会话分页 `total` 与实际返回条数不一致（`/api/conversations/page` 统计包含 Server 已删除的历史孤儿会话，列表却过滤掉），导致「共 N 项」只剩一行、后续页空白；统计改为关联 `servers` 表过滤孤儿会话
- 删除 Server 未级联清理 AI 数据，遗留孤儿会话/消息/计划/Agent 运行：新增 `AiDataCleanupService`，Server 删除与 Workspace 删除（其下 Server）在同一事务内级联清理
- 顶栏工作区选择器 `width: 100%` 在桌面端铺满整个头部（约 818px 灰色按钮），移动端则把页头撑出横向滚动（375px 视口滚动宽度 509px）；改为内容宽度 + 240px 上限，名称与角色标签在 xs 断点收起、全局搜索在 xs 隐藏
- 端点详情路由 Chip 内 `<code>` 继承全局深绿/浅绿代码色，紫底上对比度仅 1.03（明）/1.6（暗）；Chip 内代码改为继承 Chip 文字色，暗色主题 secondary 对比色改为深紫（5.79）
- 会话列表标题列过窄导致中文标题逐字换行；标题/范围列设最小宽度，时间列不换行
- Server 详情端点表的行内「删除」改为 error 色，操作列右对齐（符合交互规范）
- Servers / Request logs / Audit logs / Conversations 的搜索框统一为 placeholder + 图标（不再使用浮动 label），保留 `aria-label` 供测试定位；Templates 搜索框同步为同一图标并补 `aria-label`
- JDK 15 起内置 Nashorn 被移除，Endpoint「脚本响应」在 JDK 17/21 上返回 40020「脚本语言不可用」；构建时按 JDK 版本激活 `nashorn-modern-jdk` profile 引入 `nashorn-core`（JDK 8 仍用内置实现）
- e2e 直连库连不上时静默返回空端口集合，导致端口池选中后端已占用端口、后续用例连环 409；改为明确报错并提示 `MOCKX_DB_VENDOR/MOCKX_DB_HOST/PORT/USER/PASSWORD` 配置
- PostgreSQL 下端点的场景创建/更新返回 500（`ServerManager.apply` 在 `afterCommit` 回调中读取 `@Lob` 报 "Large objects may not be used in auto-commit mode"）
- PostgreSQL 下重启恢复 RUNNING Server 失败（`ServerStartupInitializer` 调用 `ServerManager.start` 时无事务，同样触发 LOB 自动提交错误）
- 仪表盘在请求日志积累后响应缓慢（1.7 万条日志时 `/api/dashboard/me` 约 10 秒）：聚合改为只查询统计列的投影，不再加载 request/response payload（LOB），实测降至 0.07 秒
- Redis 不可用时协议范围迁移的缓存清理会中断启动；现降级为告警
- Redis 不可用时 Server 停止/删除因缓存清理失败而整体报错；现降级为告警（缓存键有 TTL 兜底）
- 仪表盘时间范围切换的 UI 测试断言改用 Select 自身文本

### 测试

- Java 441 用例 / 0 失败；LLM 直连 DeepSeek `deepseek-flash` 后 e2e api 192 通过 / 1 跳过（缺少 e2e 证书）、e2e ui 91 通过 / 0 跳过、native 90 ✅ / 0 ❌
- 全部套件在 MySQL 与 PostgreSQL 两种数据库上复验通过；持久化库上连续多轮执行稳定
- 前端生产构建分包（react/mui/charts），产物浏览器冒烟通过
- 新增 GitHub Actions CI：后端测试 + 前端构建

## [1.1.0] 及更早

历史版本未维护独立更新日志，功能与修复记录见 Git 提交历史与 `docs/PRD.md` 修订记录。
