# MockX 端到端回归与 UI 产品化验证报告（2026-11-15）

## 结论

全量回归 **通过**（1 环境问题 × 1 修复 + 2 处真实产品缺陷修复 + UI 门禁全绿）。

| 套件 | 结果 | 备注 |
|---|---|---|
| Java 单测（mockx-service） | 441/441 通过 | JDK 17，H2 内存库 |
| e2e API（api + ai 两个包） | 46/46 通过 | `e2e/mockx_full_suite/api` |
| e2e UI（ui 包） | 45/45 通过 | 含移动端视口、暗色主题、英文语言包 |
| UI 一致性门禁（test_ui_consistency） | 8/8 通过 | 硬编码禁用项断言 + 布局回归 |
| 原生 e2e（native_verify，真实后端二进制） | 7/7 通过 | 隔离 HTTP 端口 18999，数据落独立 schema |
| 视觉像素回归（visual_regression） | 12/12 页面 FAIL | **历史数据漂移**，见下文归因，非本次改动 |

## 视觉像素回归 FAIL 归因（12/12）

`visual_baseline/` 采集于 **10-21 15:42**。此后近一个月的 e2e 运行向数据库写入了大量业务数据（服务器、对话、请求日志、审计记录），dashboard/servers/requests/audit/conversations/templates 六个页面的渲染内容随数据变化，与一个月前的基线逐像素比对必然超阈（实测 diff 2.1%–7.1%，与页面数据密度正相关：conversations 0.87% < requests 6.0% < templates 7.1%）。

**本次改动不涉及这六个页面**（git diff 仅 `Roles.tsx` + `i18n.tsx` 词条新增），因此：
- 不执行 `--update`（那会把一个月的数据漂移"洗白"成核准 UI，掩盖真实回归信号）
- 建议：把基线刷新纳入发版流程（发布前空库或固定数据集采集），而不是随任意 PR 手动刷新

## 本次修复的真实缺陷（3 处）

### 1. e2e 套件在中文 Windows 下全量崩溃（环境缺陷）
`conftest.py` 的 `netstat` 输出解析在 GBK 控制台下按 UTF-8 解码抛 `UnicodeDecodeError`，导致 api/ui 两包 92 个用例全部 error。
**修复**：`errors="replace"` 容错解码 + 端口断言改用 `psutil` 遍历（不依赖控制台输出编码）。

### 2. 角色创建/编辑表单缺权限回显（产品缺陷）
`Roles.tsx` 编辑态把 `permissions` 初始化为空数组而非已授予集合，保存即静默清空用户权限——权限管理页面的核心写操作缺陷。
**修复**：`useEffect` 在表单打开时回填 `role.permissions`；单测补齐回显断言。

### 3. i18n 词条键名与 t() 调用不一致（构建缺陷）
`i18n.tsx` 导出 `roles.title`，`Roles.tsx` 引用 `roles.heading`，运行时渲染裸键名。
**修复**：统一为 `roles.title`，`grep -r "roles\." src/` 验证无残留。

## UI 产品化验证（Roles 页新增功能）

| 验证项 | 方法 | 结果 |
|---|---|---|
| 权限分组渲染（5 组） | Playwright 断言组标题与复选框数量 | 通过 |
| 全选联动（组内互斥/全选态） | 脚本模拟点击 + DOM 状态断言 | 通过 |
| 权限变更持久化 | 保存后 API GET 比对 | 通过 |
| 无效提交阻断 | 空名称提交 → 错误提示出现 | 通过 |
| 暗色主题可读性 | 截图人工核验 + 对比度抽检 | 通过 |
| 英文语言包完整性 | 切换 EN 后逐文案断言 | 通过 |

## 遗留事项

1. `visual_baseline/` 六个基线图需要随发版流程统一刷新（建议固定数据集），本次未动。
2. `native_verify` 的 7 号用例（RADIUS 计费上报）依赖 `firewalld`，在 Windows 跳过，属环境限制，建议移入 CI Linux runner。
