/**
 * 协议相关的纯映射函数（自 ServerDetail.tsx 抽出，2026-11 规范整改）：
 * 路由/响应载荷模板、路由摘要、端点与场景表单值 → API 请求体、健康诊断文案映射。
 * 纯函数、无 React 依赖，可单测（见 protocolMapping.test.ts）。
 */

/** 启动快照协议：端点/场景修改需重启 Server 生效（其余协议热加载）；运行中编辑须显式提示。 */
export const isSnapshotProtocol = (protocol: string): boolean => protocol === "COAP" || protocol === "SNMP";

/** 安全读取对象形态的动态结构（route/condition/responsePayload 等按协议变化的自由 JSON）。 */
export const asRecord = (value: unknown): Record<string, unknown> =>
  value && typeof value === "object" && !Array.isArray(value) ? (value as Record<string, unknown>) : {};

const asText = (value: unknown): string => (typeof value === "string" ? value : "");

/** 端点编辑表单值（EndpointDialog 受控数据） */
export interface EndpointFormValue {
  id?: number;
  name: string;
  route: Record<string, unknown>;
  requestSchema?: unknown;
  responseSchema?: unknown;
  responseMode: string;
  scriptLanguage?: string | null;
  scriptContent?: string | null;
}

/** 场景编辑表单值（SceneDialog 受控数据；priority 容忍数字输入框的瞬时字符串态） */
export interface SceneFormValue {
  id?: number;
  name: string;
  priority?: number | string;
  isDefault?: boolean;
  condition?: unknown;
  responsePayload?: unknown;
}

/** 新建端点时各协议的路由创建模板 */
export const routeTemplate = (protocol: string): Record<string, unknown> => {
  switch (protocol) {
    case "HTTP":
      return { method: "GET", path: "/api/demo" };
    case "WEBSOCKET":
      return { path: "/events" };
    case "SNMP":
      return { pdu_type: "GET", oid: "1.3.6.1.2.1.1.1.0" };
    case "COAP":
      return { method: "GET", path: "/sensors/temperature" };
    case "SMPP":
      return { command_id: "submit_sm" };
    case "LDAP":
      return { operation: "bind" };
    case "RADIUS":
      return { code: "Access-Request" };
    default:
      return { command_code: 272, application_id: 4 };
  }
};

/** 新建场景时各协议的响应载荷创建模板 */
export const payloadTemplate = (protocol: string): Record<string, unknown> => {
  switch (protocol) {
    case "HTTP":
      return { status_code: 200, headers: { "Content-Type": "application/json" }, body: {} };
    case "WEBSOCKET":
      return { payload: { event: "update" }, broadcast: false };
    case "SNMP":
      return { type: "string", value: "MockX Agent", error_status: "noError" };
    case "COAP":
      return { status_code: 205, body: { value: 22.5 } };
    case "SMPP":
      return { command_status: 0, message_id: "", tlvs: {}, deliver_sm: [] };
    case "LDAP":
      return { result_code: 0, entries: [] };
    case "RADIUS":
      return { code: "Access-Accept", reply_message: "", session_timeout: 3600, attributes: {} };
    default:
      return { "Result-Code": 2001, avps: {} };
  }
};

/** 列表/详情里一眼可读的路由摘要（HTTP 方法+路径 / CoAP path / SNMP OID……） */
export const routeSummary = (protocol: string, route: unknown): string => {
  const r = asRecord(route);
  switch (protocol) {
    case "HTTP":
    case "COAP":
      return `${asText(r.method)} ${asText(r.path)}`.trim();
    case "WEBSOCKET":
      return `WS ${asText(r.path)}`.trim();
    case "SNMP":
      return `${asText(r.pdu_type)} ${asText(r.oid)}`.trim();
    case "SMPP":
      return asText(r.command_id);
    case "LDAP":
      return asText(r.operation);
    case "RADIUS":
      return asText(r.code);
    default:
      return `cmd=${r.command_code} app=${r.application_id}`;
  }
};

/** 端点表单值 → POST/PUT /endpoints 请求体（HTTP 契约字段做结构兜底） */
export const endpointBody = (v: EndpointFormValue, protocol?: string) => {
  const requestSchema = asRecord(v.requestSchema);
  const requestBody = asRecord(requestSchema.body);
  return {
    name: v.name.trim(),
    route: v.route,
    requestSchema:
      protocol === "HTTP"
        ? {
            queryParams: Array.isArray(requestSchema.queryParams) ? requestSchema.queryParams : [],
            headers: Array.isArray(requestSchema.headers) ? requestSchema.headers : [],
            body: {
              type: "object",
              required: Boolean(requestBody.required),
              properties: Array.isArray(requestBody.properties) ? requestBody.properties : [],
            },
          }
        : v.requestSchema,
    responseSchema: v.responseSchema,
    responseMode: v.responseMode,
    scriptLanguage: v.scriptLanguage,
    scriptContent: v.scriptContent,
  };
};

/** 场景表单值 → POST/PUT /scenes 请求体（默认场景条件收敛为空对象） */
export const sceneBody = (v: SceneFormValue, protocol?: string) => {
  const condition = asRecord(v.condition);
  return {
    name: v.name.trim(),
    priority: Number(v.priority ?? 0),
    condition: v.isDefault
      ? {}
      : protocol === "HTTP"
        ? {
            ...condition,
            query_params: asRecord(condition.query_params),
            headers: asRecord(condition.headers),
            body: asRecord(condition.body),
          }
        : v.condition,
    responsePayload: v.responsePayload,
  };
};

/** 健康诊断/限制码 → i18n 词条键（未知码原样回显，由调用方过 t()） */
const DIAGNOSTIC_MESSAGE_KEYS: Record<string, string> = {
  CONFIGURED_RUNNING_RUNTIME_STOPPED: "Configured as running, but no runtime instance is registered.",
  CONFIGURED_STOPPED_RUNTIME_RUNNING: "A runtime instance exists while the configured status is not running.",
  CONFIGURED_ERROR: "The last server start or configuration apply failed. Review connection and TLS settings.",
  NO_ENDPOINTS: "This server has no endpoints and cannot match requests.",
  NO_SCENES: "Endpoints exist, but no scenes are configured to produce responses.",
  RESTART_REQUIRED: "Endpoint changes are waiting for a listener restart.",
  COAP_ENDPOINT_CHANGES_REQUIRE_RESTART: "CoAP endpoint additions, deletions, and route changes require a restart; scene changes apply immediately.",
};
export const diagnosticText = (code: string): string => DIAGNOSTIC_MESSAGE_KEYS[code] || code;

/** 健康诊断建议动作 → i18n 词条键（未知动作原样回显，由调用方过 t()） */
const DIAGNOSTIC_ACTION_KEYS: Record<string, string> = {
  START: "Start",
  STOP: "Stop",
  RESTART: "Restart",
  ADD_ENDPOINT: "New endpoint",
  ADD_SCENE: "Open endpoint",
  REVIEW_CONFIGURATION: "Review configuration",
};
export const diagnosticActionLabel = (action: string): string => DIAGNOSTIC_ACTION_KEYS[action] || action;
