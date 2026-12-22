/**
 * 表格列宽语义档位（2026-12-22 骨架纪律 UI-DESIGN §5-7 的执行标准）：
 * 列宽不逐表手调，按**列的业务语义**取档——页面声明语义档，评审一眼核对。
 * 档位按 1440-1920 视口校准：% 档合计控制在 78-85%，动作列固定 px 或自适应剩余；
 * fixed 布局下 % 列随表格等比放大铺满，改一处全局一致。
 */

export const COL = {
  /** ID 等短数字列 */
  ID: "6%",
  /** 完整时间列（YYYY-MM-DD HH:mm，shortDateTime + hover 完整） */
  DATETIME: "15%",
  /** 主名称/标识列（用户名、工作区名等中文长词） */
  NAME: "16%",
  /** 从属名称列（Owner、所属服务等） */
  NAME_SUB: "14%",
  /** 枚举标签列（状态/角色/协议，Chip 全显） */
  ENUM: "12%",
  /** 计数列（右对齐数字） */
  COUNT: "8%",
  /** 短数值列（ms 等） */
  METRIC: "9%",
} as const;

/** 图标动作列固定宽（≤3 个 IconButton） */
export const ACTIONS_ICON_WIDTH = 120;

/** 校验：一组语义档合计应在 78-85%（剩余留给动作列/弹性收尾列），超出视为档位误用。 */
export function assertColumnPlan(label: string, widths: (string | number)[]): void {
  const pct = widths.reduce<number>((sum, w) => sum + (typeof w === "string" && w.endsWith("%") ? Number(w.slice(0, -1)) : 0), 0);
  if (pct < 78 || pct > 85) {
    throw new Error(`[table-columns] ${label} % 档合计 ${pct}% 超出 78-85% 规范区间`);
  }
}
