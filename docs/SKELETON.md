# MockX 前端骨架复用清单

> 目标（2026-12-22 裁决）：重新开发一个中后台时，**只专心业务，骨架直接用**。
> 本清单是骨架资产的完整地图：哪些是可整体搬走的骨架层、每件怎么用、新项目按什么步骤起步。
> 纪律真源见 docs/UI-DESIGN.md §5（跨端一致性纪律），本清单是其资产视角的落地索引。

## 1. 骨架层 vs 业务层（一句话判据）

- **骨架层**：删掉所有业务页面后依然成立的东西——应用壳、导航、确认范式、列表基建、表格规范、映射、质量门。
- **业务层**：features/ 下的页面与其专属 API/映射——新项目全部重写。
- 判据：*换一个产品域名它还成立吗？* 成立 = 骨架。

## 2. 资产地图（src/ 下与业务无关的全部）

### 2.1 应用壳与导航（src/app/）

| 资产 | 用途 | 要点 |
|---|---|---|
| `Shell.tsx` | 主壳：分组折叠侧栏 + 头部 + 动线身份分流 | 菜单来自后端 `navigation`（groupLabelKey 分组）；`isAdmin` 互斥（管理台角色不见业务菜单、头部不出现工作区切换器与业务搜索）；收起态箭头展开；分组折叠状态持久化 localStorage |
| `HeaderPopovers.tsx` | 工作区切换器 / ⌘K 搜索 / 账户菜单 / 语言切换 | 管理台身份由 Shell 控制显隐，本组件自身身份无关 |
| `App.tsx` 路由模板 | 业务路由 `Protected`、治理路由 `RequireAdmin` 双守卫 | 新项目照抄守卫骨架，只换路由表 |

### 2.2 shared/ 组件库（骨架标准件）

| 资产 | 用途 | 关键 API |
|---|---|---|
| `shared/components/Page.tsx` | 列表页骨架：`Page`（标题+工具栏+动作位）、`Metric`（指标卡：值+note+环比徽标 `trend`+迷你图 `spark`+整卡跳转 `to`）、`LoadError`（分区降级）、`EmptyRow`、`notify/notifyDone/shortDateTime/dateTime` | 通知四参各就各位（§5-5）；时间统一 `shortDateTime`+hover 完整（§5-2） |
| `shared/components/ConfirmDialog.tsx` | 统一确认范式（§5-1） | `open/title/children/confirmLabel/destructive/pending/onConfirm/onClose/paperClassName`；脏关闭、启停、删除一律走它，禁 `window.confirm` |
| `shared/components/Toolbar.tsx` | `ToolbarSearch`（防抖搜索框，placeholder+aria 双词条） | 配合 `usePageParams` 落 URL |
| `shared/components/PaginationFooter.tsx` | 分页脚（total/page/size + onChange） | onChange 里双写 state+URL |
| `shared/components/ListSkeleton.tsx` | 列表骨架屏 | |
| `shared/components/table/` | `TableHeadSortable` + `table-utils`（applySort/getComparator） | 可排序表格 |
| `shared/components/Notification.tsx` | 全局通知上下文 | |
| `shared/components/WorkspaceDialogs.tsx` | 工作区对话框族（邀请/设置） | 业务弱相关，按需取用 |
| `shared/components/FormPrimitives.tsx` | 表单值类型推断 + schema 驱动控件 | |

### 2.3 shared/ 行为件（hooks 与映射）

| 资产 | 用途 | 关键 API |
|---|---|---|
| `shared/usePageParams.ts` | 列表页 URL 同步（§5-2）：分页/筛选落 URL（replace）、前进后退跟随 | `{ searchParams, get, getNum, set }`；onChange 里双写 |
| `shared/useDictValues.ts` | 字典驱动下拉（§5-4）：选项来自 `/api/dicts`，前端不私建枚举表 | `useDictValues('audit_action')` → string[] |
| `shared/useGlobalDense.ts` | Dense 紧凑行全局偏好，跨页生效 | `[dense, applyDense]`；Table `size={dense ? 'small' : 'medium'}` |
| `shared/useDictValues` 配套 | `useFormDraft`（草稿）、`useUnsavedGuard` | |
| `shared/mappings.ts` | 视觉映射单一来源（§5-3）：`PROTOCOL_CHIP_COLOR`/`protocolChipColor(protocol, fallback)`/`paletteColorOf`（theme.palette 索引安全色）、`REQUEST_STATUS_META`（四态 mui+hex+labelKey 双形态）、`PROTOCOL_CHART_COLORS` | 新增协议/状态**先入此表**；禁止页面私建（病根：Templates 缺 WEBSOCKET、仪表盘页内写死——历史三处漂移） |
| `shared/utils/clipboard.ts` | 复制：secure 走 `navigator.clipboard`；非 secure 一律诚实降级（返回 false，调用方全选+提示 Ctrl+C）——Edge 新版 `execCommand('copy')` 返回 true 却不写剪贴板（有头实测证伪），**不要复活它** | `copyText(text): Promise<boolean>` |

### 2.4 图表（src/components/chart）

`Chart`（apexcharts 封装：`type/series/options/description`）+ `ChartLegends`（扇形图例：labels/colors/values 同源）+ `useChart`（主题化 options）。仪表盘级图表（折线/柱/环形）全走这一族。

### 2.5 主题（src/theme.tsx）

minimals 绿（#00A76F）令牌体系、明暗双模。骨架复用时整文件带走，只换品牌色。

### 2.6 质量门（构建链，package.json `build`）

```
gen-used-icons → tsc --noEmit → check-orphans → vite build → check-bundle
```

| 门 | 防什么 |
|---|---|
| `tsc --noEmit` | 类型错误 |
| `scripts/check-orphans.mjs` | **孤儿类型体**（`{ field: string; ... }` 单行残留——合法 JS（块+标签语句）esbuild/tsc 都不报，运行时才炸 `boolean is not defined`；两次线上事故的病灶门） |
| `check-bundle.mjs` | 包体限额（main/admin/total gzip 预算） |

## 3. 新项目起步五步

1. **搬骨架**：整体复制 `src/app/`、`src/shared/`、`src/components/`（chart/iconify）、`src/theme.tsx`、`scripts/`（三质量门）、`vite.config.ts`、`tsconfig.json`、`i18n.tsx` 骨架（词条清空保留机制）。
2. **换导航数据**：后端下发 `navigation`（`labelKey`+`groupLabelKey`+`iconKey`），前端分组渲染自动成立；分组词条进 i18n。
3. **写业务页**：列表页按标准件组装（`Page`+`ToolbarSearch`+`usePageParams`+`useDictValues`+`useGlobalDense`+表格列规范 `tableLayout:fixed`+百分比列宽+动作列 120px+`shortDateTime`）；动作一律 `ConfirmDialog`；仪表盘按「业务三问」组织 `Metric`+`Chart`。
4. **过质量门**：`npm run build` 五门全绿；提交前跑 sweep（本仓另有 TSD 环境专属步骤，见仓库 README）。
5. **对纪律**：逐条过 docs/UI-DESIGN.md §5（现 8 条），评审时按条核。

## 4. 已知边界（复用前必读）

- `navigation` 下发契约与后端耦合：管理台菜单目前由前端按 `isAdmin` 拍扁追加（AuthService.FIXED_NAVIGATION 下发业务菜单），复用到新项目时按同样「后端下发业务菜单+前端治理菜单」模式接线。
- 动线身份纯净（§5-6）依赖 `isAdmin` 全局判断：登录落地分流（admin 恒落管理台）在 AuthPage，新增共用页面必须按 isAdmin 分流审计。
- `execCommand('copy')` 兜底已被证伪删除（见 clipboard.ts 注释），HTTP 部署的复制交互=手动 Ctrl+C 提示，HTTPS 部署不受影响。
