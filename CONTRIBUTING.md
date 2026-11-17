# 参与贡献

MockX 是面向外部依赖联调的多协议真实 Mock 平台。提交代码前请阅读本文件与 [CLAUDE.md](CLAUDE.md)（界面规范、领域一致性、测试约定）。

## 开发环境

- JDK 8+、Maven 3.6+、Node.js 18+、MySQL 8（或 PostgreSQL 14）、Redis、S3 兼容对象存储
- 本地基础设施与启动步骤见 [README.md](README.md)「本地运行」一节
- LLM 为可选依赖：未配置 API Key 时仅 AI 相关功能不可用，其余功能不受影响

## 分支与提交

- 从主分支切出功能分支，命名建议 `feat/<主题>`、`fix/<主题>`、`docs/<主题>`
- 一个提交只做一件事；提交信息使用 Conventional Commits 前缀（`feat`、`fix`、`docs`、`test`、`refactor`、`chore`）
- 不提交真实凭据、`.env`、构建产物与测试截图

## 代码约定

- 后端分层、错误码、事务与数据访问约定见 [CLAUDE.md](CLAUDE.md) 与 [docs/HLD.md](docs/HLD.md)；错误码新增需同步 `ErrorCode` 与 `messages*.properties`
- 前端遵循 [docs/HLD.md](docs/HLD.md) §6 交互与设计规范：全中文界面、文案同步 `src/i18n.tsx`、不放宣传内容、状态提示不用按钮样式
- 新增/修改名词实体必须闭环（创建/查询/修改/删除/列表 + 分配关系）；有状态实体先画状态机；被引用实体拒绝删除
- 行为变更（接口契约、状态机、匹配/权限语义）必须同步 `docs/PRD.md` 与 `docs/HLD.md`，并在修订记录注明版本

## 测试要求

提交 PR 前至少执行：

```bash
cd mockx-service && mvn test
python -m pytest e2e/mockx_full_suite/api -q
python -m pytest e2e/mockx_full_suite/ui/test_ui_consistency.py -q
```

- 修改前端表单/按钮/文案后必须跑 UI 一致性门禁与相关页面套件
- 测试锚点（class 名、中文文案、aria-label）属于契约，改动必须同步 e2e
- 新增行为需附回归用例；存量测试结论不可直接采信，以实际执行为准

## PR

- 描述中说明：改了什么、为什么、如何验证；涉及接口/权限/状态机时附行为说明
- 界面改动附明暗双模式截图
- 保持 PR 聚焦；无关重构、格式化拆分为独立 PR
