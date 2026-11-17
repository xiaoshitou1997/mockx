# MockX 整夜 UX 打磨晨报

> 2026-10-20 晚 → 10-21 凌晨 · 无人值守走查与修复 · 全部改动停留工作树未提交
> 方法：按 HLD §6.0 六条用户旅程（J1-J6）实际走查 + 全页截屏走查（明暗双模式）+ 截断/枚举裸奔/英文泄漏三扫描，发现→修→实机复验，最后过 e2e 门禁。

## 一、修复清单（均已实机验证）

### P0 · 功能阻断 / 用户报障

| # | 问题 | 修复 | 验证 |
|---|------|------|------|
| 1 | **新建端点对话框 PDU 下拉被截断**（昨晚截图所报） | [Dialogs.tsx](../mockx-web/src/features/endpoints/Dialogs.tsx) 定宽 160 不参与压缩 | 实测 160px 完整显示 |
| 2 | **端口被静默改写无任何提示**：创建/克隆/模板实例化时后端 `findFreePort` 自动 +1 换端口，用户以为用的是自己填的端口（HLD J4 验收点「端口冲突提示」缺失） | [Servers.tsx](../mockx-web/src/features/servers/Servers.tsx)、[Templates.tsx](../mockx-web/src/features/templates/Templates.tsx) 创建回调比对请求端口与实际端口，不一致弹 warning「端口 {requested} 已被占用，已自动改用端口 {actual} 创建。」 | 实测 toast 弹出（j4-conflict.png） |
| 3 | **对话页发送消息后消息从界面消失**：渲染过滤器把乐观插入的 pending 消息整行过滤，「失败+重试」分支成死代码；LLM 未配置时用户面对空白页无任何反馈 | [Conversations.tsx:426](../mockx-web/src/features/conversations/Conversations.tsx) 过滤条件改为仅「空 assistant 气泡不渲染」 | 实测 chat 400 降级链路：用户气泡 + 失败 + 重试 + 错误 toast 全可见（j6probe-4s.png） |
| 4 | **新建对话冷启动死胡同**：工作区无服务器时「创建」恒禁用、零指引 | 对话框内加 Alert「工作区还没有服务器。」+ 辅助链接「先去创建服务器」跳 /servers（表单规范：字段+主操作+辅助链接） | 路由拦截实测：Alert 渲染、链接导航、创建保持禁用（cold-start-dialog.png） |

### P1 · 表单与编辑器

| # | 问题 | 修复 |
|---|------|------|
| 5 | COAP 方法下拉是裸 `<Select>`，无标签、与其他字段不对齐 | 改 `TextField select` 带「Method」标签，定宽 160 |
| 6 | 场景对话框三条一模一样的匿名「未定义结构字段。」，分不清属于哪个字段 | `SchemaValueFields` 空态保留字段标签：「{label}：未定义结构字段。」 |
| 7 | WEBSOCKET 场景编辑器「Response payload」未翻译 | 词条补「响应载荷」，e2e 断言同步 |

### P2 · 一致性与 i18n

| # | 问题 | 修复 |
|---|------|------|
| 8 | MUI 组件内置文案英文（分页 aria-label "Go to previous page" 等） | theme 挂 `zhCN` locale |
| 9 | api.ts 网络失败兜底文案是英文 | 三处改中文（请求失败 / 无法连接服务器 / 请求超时） |
| 10 | Agent 状态枚举裸奔：DRAFT/APPLIED/BUILDING/BLOCKED/COMPLETED/CANCELLED/PASSED 直接显示英文码 | 8 状态中文映射，应用到运行 chip、操作行、Mock 计划 chip、校验状态共 4 处 |
| 11 | 模板卡片 scope/responseMode 枚举裸奔 | 「系统/个人」「场景/脚本」Chip |
| 12 | "Header" 译为「请求头」与表单语义不符 | 改「头部名称」 |
| 13 | 登录页标语 key 与词典不一致（缺 MQTT 协议名） | key 对齐词典原文 |
| 14 | `PanelsRenderer.formatValue` 不接收 `t`，模板面板里传入的翻译词条失效 | 增加 t 参数并全调用点透传 |

### P3 · 可访问性与布局

| # | 问题 | 修复 |
|---|------|------|
| 15 | 服务器表格行操作全是纯图标按钮无 aria-label | 补齐（更多/表格视图等，含 Tooltip） |
| 16 | 角色表展开行键盘不可达 | `tabIndex` + Enter/Space + `aria-expanded` |
| 17 | 端点表行点击进详情无键盘路径 | Enter 导航 + `tabIndex` |
| 18 | 登录页链接无 href 键盘不可达 | href + preventDefault |
| 19 | 搜索框/密钥 textarea/工作区对话框×4 缺 aria-label | 逐一补齐（词条同步 i18n.tsx） |
| 20 | 服务器详情路由/Match 列长路径截断不可读 | word-break 换行 + 最大列宽 |
| 21 | 服务器卡片标题/地址超长溢出 | Tooltip 全文 |
| 22 | ManagementPanel 自制状态色与列表页不一致 | 复用 `Page.status` 单一事实源 |
| 23 | Notification 体系缺 warning 级 | 新增 `notifyWarning`（端口警告即用） |

### 测试同步（e2e 与实现一起修）

- `test_servers_ui.py::test_create_via_dialog`：存量脆弱定位（nth(5) 实际填的是标签输入框，端口从未生效，导致 409 假失败）→ 改 `input[type=number]` 定位并注释输入序
- `test_protocol_editors_ui.py`：EXCLUSIVE 协议互斥表改多属主集合（「方法」HTTP+COAP 共有）；泄漏检查改「无属主」才报；websocket 断言同步「响应载荷」
- `test_gaps_ui_round2.py::test_switch_workspace_isolates_server_list`：**存量环境耦合**——硬编码切回「E2E-默认」，而该工作区只在空库首启时由 conftest 补建（conftest.py:79 仅列表为空时创建），本库只有工作区「1」，此测试在任何有数据的环境必挂（此前被输出截断误判为通过）→ 改排除法切回（排除带测试前缀的菜单项）；菜单项可访问名含角色/成员角标，名字匹配不可靠

## 二、上报项后续处置（用户指示「全部修复」后逐项核实处理）

| # | 项 | 处置 |
|---|---|---|
| 1 | Account 角色码裸显示 | ✅ 已修：表格与下拉选项均中文化（管理员/用户，自定义角色回退原名）；journeys 脚本锚点同步 |
| 2 | LLM 未配置缺指引 | ✅ 已修：api.ts 对错误码 40005 追加「请在服务端配置 MOCKX_LLM_API_KEY 环境变量（或接入本地 LiteLLM 网关）后重试」 |
| 3 | 录制成功后无出口 | ✅ 已修：Notification 支持可选 action，录制成功 toast 带「查看端点」直达 /endpoints/{id}（实测点击跳转 ✓） |
| 4 | HLD 150 vs 160 漂移 | ✅ 已回写 HLD §6.1 规则 4（下拉新增 160 档说明，日期注记） |
| 5 | RequestLogs 筛选 150px | ✅ 已放宽至 160（与全站一致） |
| 6 | DIAMETER 窄容器风险 | ⚪ 核实为**非问题**：端点编辑器仅两个数字字段并排、场景编辑器复用通用 KeyValueFields，与其他协议同构，无定制拥挤布局——按 §6.9 不修 |
| 7 | React Router v7 告警 | ⚪ **尝试修复后回退**：挂 future flags 实测告警归零，但 `v7_startTransition` 会把路由内容渲染降为 transition，存量套件登录后即时断言（`is_visible()` 无重试）集体失稳（4 failed，复现+摘除实验确认因果）——控制台告警本是无害提示，不值为难测试确定性；留待升 v7 时与断言改造一并做 |

有意保留：`.data-table` nowrap 窄屏横向滚动（表格惯例）；账号页 ADMIN 编辑/删除按钮对 ADMIN 隐藏的逻辑不变（仅展示层中文化）。

## 三、测试证据

| 项 | 结果 |
|---|---|
| 基线一致性门禁（改前） | test_ui_consistency 4 passed |
| **全量 UI 套件（改后最终轮）** | **90 passed / 0 failed / 1 skipped**（445s） |
| **视觉回归像素门禁** | **12/12 passed**（重核准后） |
| J4 行为流（实例化+端口冲突警告） | 通过，toast 实测（j4-conflict.png） |
| J5 行为流（启动→命中 200→未命中 404→录制为 Mock） | 通过，全链路实测（j5-log-drawer/j5-recorded.png） |
| J6 行为流（对话创建→发送→LLM 未配置降级） | 通过（依赖 #3 修复，j6probe-4s.png） |
| 冷启动（无服务器新建对话） | 通过（路由拦截实测，cold-start-dialog.png） |
| TypeScript `tsc --noEmit` | 0 错误 |

**视觉基线重核准说明**：原基线摄于原作者环境（空库「E2E-默认」工作区、当日测试数据、英文 OS 日期格式），在任何其他机器上必然全页 FAIL——本次目检确认差异全部为①数据漂移（整晚 e2e 流量写入请求/审计/仪表盘）②OS locale 日期输入框格式③有意变更（模板/对话页），无布局事故后按脚本文档纪律 `--update` 重核准。**建议**（后续）：该门禁环境敏感，可考虑对动态数据区做遮罩或只对静态页做像素门禁。

证据截图：`ux-audit/`（j4-conflict / j5-log-drawer / j5-recorded / j6probe-4s / cold-start-dialog / 全页明暗走查 dlg-ns-* / page-* / vr-current-*）

## 四、待用户确认

- 所有改动**未提交**，在工作树中（`git status` 可见 mockx-web 18 文件 + e2e 2 文件 + ux-audit/ 未跟踪）；确认后可一并提交
- 探针/走查产生的测试数据已清理（E2E-UX审计-* 服务器均已删除）
- 后端仍在终端标签 c1 前台运行（mv-local-debug 规范），前端 vite 由预览面板托管
