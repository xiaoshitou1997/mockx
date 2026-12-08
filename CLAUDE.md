# MockX 项目指令

## 界面与交互（生成任何 UI 代码前必读 docs/HLD.md §6 交互与设计规范）

- 技术栈：mockx-web = React 18 + Vite + MUI 6，主题在 src/theme.tsx（minimal 绿 #00A76F 体系，Public Sans）
- 设计基准：minimals.cc（实测令牌优先；组件细节参考上游开源仓库 minimal-ui-kit/material-kit-react，https://github.com/minimal-ui-kit/material-kit-react）
- **表单规范**：表单只含字段+主操作+辅助链接；禁放宣传/介绍/统计内容；搜索用 placeholder+图标不用浮动 label；必填未满足禁用主按钮
- **状态×操作**：有状态实体的每个状态先列"允许/禁止操作"表，前端禁用+后端守卫双层实现（参考 AgentRun RUNNING 全模式互斥）
- **操作层级**：行内操作灰字 600 权重（hover 主色）；危险操作 error 色；状态提示用 Switch/Chip/Alert，**绝不用按钮样式**
- **动线**：主表单/操作区放右侧（交互热区）；营销/介绍内容只进登录插画栏等营销区
- **文案**：全中文界面（协议名/HTTP method 保留英文）；每条新文案必须同步 src/i18n.tsx 词条（含 aria-label）
- **锚点红线**：不改既有 class 名（.server-card/.log-event/.list-card/.templates-grid 等）与中文文案——UI 测试依赖

## 领域一致性（新增/修改实体时必查）

- 每个名词实体必须闭环：创建/查询/修改/删除/列表 + 与其他实体的分配关系；缺任一项需在 PR/汇报中明示
- 删除保护：被引用实体拒绝删除（如角色被用户引用）；系统内置实体（is_system）加锁
- 单一事实源：禁止同一业务事实存在两套可变数据（历史教训：UserEntity.role 枚举 vs roles 表）
- 有状态实体先画状态机再写代码（AgentRun RUNNING 全模式互斥是既定先例）
- **机检**：载体契约对齐已清零（2026-12-08 批 3/4，见 mockx-tmp/reports/contract-baseline.txt）；立法全集机检改用规范 skill 内置五模块 `python3 C:/Users/xiaoshitou/.claude/skills/mv-coding-standards/scripts/backend-checks/run_checks.py .`（载体契约/包结构/注解语句/资源配置/骨架符合度，判据-条款映射见 scripts/backend-checks/README.md）；全量对齐完成后以 ArchUnit 规则单测落项目内构建期机检并退役迁移期工具
- **文档一致性**：接口契约、状态机、匹配/权限语义等行为变更必须同步 docs/PRD.md 与 docs/HLD.md（两份文档是实现的事实源，修订记录注明版本）

## 测试约定（详见 e2e/mockx_full_suite/README.md 与 docs/HLD.md §7）

- UI 改动必须跑：e2e 一致性门禁（test_ui_consistency.py）+ 相关页面套件
- 测试锚点（class 名/中文文案/aria-label）改动必须同步 e2e
- 存量测试结论不可直接采信；每轮验证以实际执行为准

## 环境快速参考

- 本地启动/种子数据/凭证：README.md（本地运行一节）
- LLM：本地 LiteLLM 网关（:4000，Spring AI 自动拼 /v1/chat/completions）或直连 agnes，默认模型 `agnes-3.0-flash`（文本+图像双模态，vision 开箱即用；图片输入是默认能力，不做应用侧能力声明，上游不支持时按上游错误暴露）
