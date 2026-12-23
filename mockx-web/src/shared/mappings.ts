/**
 * 全站视觉映射单一来源（2026-12-22 骨架纪律 UI-DESIGN §5-3）：协议 Chip 色、请求状态四态
 * （MUI 色 + 图表 hex + i18n 词条键一处定义、双形态输出）、协议图表色板。
 * 新增协议/状态先入此表；禁止页面内私建映射（病根：Templates 缺 WEBSOCKET、
 * 管理台仪表盘页内写死——历史上三处重复各自漂移）。
 */

export type MuiChipColor = "default" | "primary" | "secondary" | "success" | "warning" | "info" | "error";

/** 协议 Chip 色（全站统一；Chip color prop 直接消费）。 */
export const PROTOCOL_CHIP_COLOR: Record<string, MuiChipColor> = {
  HTTP: "success",
  WEBSOCKET: "primary",
  COAP: "info",
  SNMP: "warning",
  DIAMETER: "secondary",
  SMPP: "primary",
  LDAP: "error",
  RADIUS: "info",
};

export const protocolChipColor = (protocol: string, fallback: MuiChipColor = "default"): MuiChipColor =>
  PROTOCOL_CHIP_COLOR[protocol] ?? fallback;

export interface RequestStatusMeta {
  /** MUI 语义色（Chip/图标 color prop） */
  mui: MuiChipColor;
  /** 图表 hex（apexcharts donut/bar 系列） */
  hex: string;
  /** i18n 词条键 */
  labelKey: string;
}

/** 请求状态四态（与用户面状态分布、管理台状态扇形同口径）。 */
export const REQUEST_STATUS_META: Record<string, RequestStatusMeta> = {
  MATCHED: { mui: "primary", hex: "#00A76F", labelKey: "Matched" },
  ENDPOINT_MISS: { mui: "warning", hex: "#F0B429", labelKey: "Endpoint miss" },
  SCENE_MISS: { mui: "info", hex: "#378ADD", labelKey: "Scene miss" },
  ERROR: { mui: "error", hex: "#E24B4A", labelKey: "Error" },
};

export const REQUEST_STATUS_KEYS = Object.keys(REQUEST_STATUS_META);

/** MUI Chip 色收敛到 Palette 安全色（default→primary）：供 theme.palette 索引等需要实体色的场景。 */
export const paletteColorOf = (color: MuiChipColor): Exclude<MuiChipColor, "default"> => (color === "default" ? "primary" : color);

export const requestStatusMeta = (status: string): RequestStatusMeta =>
  REQUEST_STATUS_META[status] ?? { mui: "default", hex: "#878787", labelKey: status };

/** 协议分布图表色板（apexcharts 默认板序，8 协议封顶；扇面与图例同源取色）。 */
export const PROTOCOL_CHART_COLORS = ["#008FFB", "#00E436", "#FEB019", "#FF4560", "#775DD0", "#3DDBD9", "#C673B3", "#546E7A"];

/** 审计事件 Chip 色（按事件名末段动作派生：CREATE 绿 / DELETE 红 / UPDATE 蓝 / START·RESTART 黄，事件目录模型 2026-12-23）。 */
export const AUDIT_EVENT_SUFFIX_COLOR: Record<string, MuiChipColor> = {
  CREATE: "success",
  DELETE: "error",
  UPDATE: "info",
  START: "warning",
  RESTART: "warning",
  STOP: "default",
  IMPORT: "info",
  EXECUTE: "warning",
};

export const auditEventColor = (event: string, fallback: MuiChipColor = "default"): MuiChipColor =>
  AUDIT_EVENT_SUFFIX_COLOR[event.split("_").pop() ?? ""] ?? fallback;