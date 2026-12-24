import { Iconify } from "../../components/iconify";
import { ConfirmDialog } from "../../shared/components/ConfirmDialog";
import { Alert, Button, Dialog, DialogActions, DialogContent, DialogTitle, Divider, FormControl, FormControlLabel, InputLabel, MenuItem, Select, Stack, Switch, TextField, Typography, Box, IconButton } from "@mui/material";
import { ReactNode, useEffect, useRef, useState } from "react";
import { scriptApi } from "../../api";
import { KeyValueFields, SchemaFieldTable, StructuredField, StructuredValueField } from "../../shared/components/FormPrimitives";
import { useI18n } from "../../i18n";
import { useDictValues } from "../../shared/useDictValues";
import { useNotification } from "../../shared/components/Notification";
import { useFormDraft } from "../../shared/useFormDraft";
import { asRecord, EndpointFormValue, SceneFormValue } from "../servers/protocolMapping";
import { ConditionRow, conditionToRows, rowsToCondition, validateRows, schemaPathHints, MATCH_OPERATORS } from "./conditionRows";

/** best-effort JS 脚本格式化：按 {}/; 断行缩进，字符串字面量内不处理。 */
function formatScript(code: string): string {
  if (!code) return code;
  const NL = String.fromCharCode(10);
  let out = "";
  let indent = 0;
  let quote: string | null = null;
  for (let i = 0; i < code.length; i++) {
    const ch = code[i];
    if (quote) {
      out += ch;
      if (ch === quote && code[i - 1] !== "\\") quote = null;
      continue;
    }
    if (ch === '"' || ch === "'" || ch === "`") { quote = ch; out += ch; continue; }
    if (ch === "{") { indent += 1; out += " {" + NL + "  ".repeat(indent); continue; }
    if (ch === "}") {
      indent = Math.max(0, indent - 1);
      out = out.replace(/\s+$/, "") + NL + "  ".repeat(indent) + "}";
      const next = code[i + 1];
      if (next && next !== ";" && next !== NL && next !== "}") out += NL + "  ".repeat(indent);
      continue;
    }
    if (ch === ";") { out += ";" + NL + "  ".repeat(indent); continue; }
    out += ch;
  }
  return out.split(NL).map((line) => (line.trim() ? line : "")).join(NL).replace(new RegExp(NL + "{3,}", "g"), NL + NL).trim();
}

/** 响应模式取值：后端枚举（status.response_mode.*）在前端 i18n 中的文案键 */
const RESPONSE_MODE_LABEL_KEYS: Record<string, string> = {
  SCENE: "Scene",
  SCRIPT: "Script",
};

export function EndpointDialog({ protocol, value, close, save, saveTitle = "Save", restartHint }: {
  protocol: string;
  /** 所属服务器运行中且为快照协议（CoAP/SNMP）：本次修改需重启后生效 */
  restartHint?: boolean;
  value: EndpointFormValue | undefined;
  close: () => void;
  save: (value: EndpointFormValue) => unknown;
  saveTitle?: string;
}) {
  const { t } = useI18n();
  // 响应模式下拉的取值全集来自后端枚举字典（唯一来源）
  const responseModes = useDictValues("response_mode");
  const { notifyError } = useNotification();
  const [v, setV] = useState(value);
  const [languages, setLanguages] = useState<string[]>([]);
  const [saving, setSaving] = useState(false);
  // 必填项红字校验：字段被触碰过（blur）后未填/非法才显示，避免开窗即红
  const [nameTouched, setNameTouched] = useState(false);
  const [pathTouched, setPathTouched] = useState(false);
  const [scriptLangTouched, setScriptLangTouched] = useState(false);
  useEffect(() => {
    setV(value);
    setNameTouched(false);
    setPathTouched(false);
    if (value) scriptApi.languages().then(setLanguages).catch((error) => notifyError(error instanceof Error ? error.message : String(error)));
  }, [value, notifyError]);
  // 草稿自动暂存 + 关闭前确认（ux-interaction-guide：关键表单不静默丢弃用户输入）
  const draftKey = `mockx.endpoint-draft.${protocol}`;
  const isNew = !value;
  const draft = useFormDraft<EndpointFormValue>({ key: draftKey, value: v ?? ({} as EndpointFormValue), enabled: isNew });
  // FORM-AUDIT F11：编辑态同样检测脏——关窗前确认，不静默丢弃
  const dirty = isNew
    ? Boolean(v && (v.name?.trim() || String(asRecord(v.route).path ?? "").trim()))
    : Boolean(v && value && JSON.stringify(v) !== JSON.stringify(value));
  const [confirmDiscard, setConfirmDiscard] = useState(false);
  const confirmDiscardAndClose = () => { setConfirmDiscard(false); draft.discard(); };
  const requestClose = () => {
    if (saving) return;
    if (dirty) { setConfirmDiscard(true); return; }
    draft.clear();
    close();
  };

  if (!v) return null;
  const route = (key: string, x: unknown) =>
    setV({ ...v, route: { ...v.route, [key]: x } });
  const requestSchema = asRecord(v.requestSchema);
  const requestBody = asRecord(requestSchema.body);
  const setRequestSchema = (key: string, x: unknown) =>
    setV({ ...v, requestSchema: { ...requestSchema, [key]: x } });
  const httpRequestSchema = {
    queryParams: Array.isArray(requestSchema.queryParams) ? requestSchema.queryParams : [],
    headers: Array.isArray(requestSchema.headers) ? requestSchema.headers : [],
    body: {
      type: "object",
      required: Boolean(requestBody.required),
      properties: Array.isArray(requestBody.properties) ? requestBody.properties : [],
    },
  };
  const responseSchema = asRecord(v.responseSchema);
  const responseBody = asRecord(responseSchema.body);
  const httpResponseSchema = {
    body: {
      type: "object",
      required: Boolean(responseBody.required),
      properties: Array.isArray(responseBody.properties) ? responseBody.properties : [],
    },
  };
  // HTTP/CoAP/WEBSOCKET 端点的路径必填且必须以 / 开头（后端监听路由的统一约定）
  const pathRequired = protocol === "HTTP" || protocol === "COAP" || protocol === "WEBSOCKET";
  const pathValue = typeof v.route.path === "string" ? v.route.path : "";
  const pathError = !pathTouched || !pathRequired ? undefined
    : !pathValue.trim() ? t("Path is required.")
    : !pathValue.trim().startsWith("/") ? t("Path must start with /.")
    : undefined;
  const pathValid = !pathRequired || (Boolean(pathValue.trim()) && pathValue.trim().startsWith("/"));
  const pathFieldProps = {
    onBlur: () => setPathTouched(true),
    error: Boolean(pathError),
    helperText: pathError,
  };
  return (
    <Dialog open onClose={requestClose} fullWidth maxWidth="md">
      <DialogTitle>{v.id ? t("Edit endpoint") : t("New endpoint")}</DialogTitle>
      <DialogContent className="editor-dialog-content">
        <Stack spacing={2} mt={1}>
          {/* 快照协议运行中：改完「不生效」不是坏了，是快照语义——显式说破（GAP-3 残余行动项） */}
          {restartHint && <Alert severity="warning" variant="outlined">{t("Snapshot protocol — changes take effect after the server restarts.")}</Alert>}
          {/* 检测到未提交草稿时提示恢复（可关闭，不重复弹） */}
          {isNew && draft.restorable ? (
            <Alert severity="info" onClose={draft.discard}
              action={<Button color="inherit" size="small" onClick={() => { setV(draft.restorable as EndpointFormValue); draft.accept(); }}>{t("Restore draft")}</Button>}>
              {t("A saved draft was found for this form.")}
            </Alert>
          ) : null}
          {protocol === "HTTP" && <Typography variant="overline" sx={{ color: "text.secondary", fontWeight: 700, letterSpacing: ".06em" }}>{t("Interface")}</Typography>}
           <TextField
            fullWidth
            inputProps={{ maxLength: 128 }}
            label={t("Name")}
            value={v.name}
            onChange={(e) => setV({ ...v, name: e.target.value })}
            onBlur={() => setNameTouched(true)}
            error={nameTouched && !v.name.trim()}
            helperText={nameTouched && !v.name.trim() ? t("Name is required.") : undefined}
           />
           <QuickJson
             validate={(parsed: unknown) => {
               const candidate = parsed as Record<string, unknown>;
               return typeof candidate.name === "string" && candidate.route && typeof candidate.route === "object"
                 ? "" : t("Quick JSON must include name and route.");
             }}
             apply={(parsed: unknown) => setV({ ...v, ...(parsed as Partial<EndpointFormValue>) })}
           />
          {protocol === "HTTP" && (
            <Stack direction="row" spacing={2}>
              <TextField
                select
                label={t("Method")}
                sx={{ width: 160, flex: "0 0 auto" }}
                value={v.route.method}
                onChange={(e) => route("method", e.target.value)}
              >
                {[
                  "GET",
                  "POST",
                  "PUT",
                  "PATCH",
                  "DELETE",
                  "HEAD",
                  "OPTIONS",
                ].map((x) => (
                  <MenuItem value={x} key={x}>
                    {x}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                fullWidth
                label={t("Path")}
                value={v.route.path}
                onChange={(e) => route("path", e.target.value)}
                {...pathFieldProps}
              />
            </Stack>
          )}
          {protocol === "HTTP" && (
            <>
               <Divider />
                <Typography variant="overline" sx={{ color: "text.secondary", fontWeight: 700, letterSpacing: ".06em" }}>{t("Request contract")}</Typography>
                <SchemaFieldTable label={t("Query parameters")} value={httpRequestSchema.queryParams} onChange={(queryParams) => setRequestSchema("queryParams", queryParams)} />
                <SchemaFieldTable label={t("Request headers")} value={httpRequestSchema.headers} onChange={(headers) => setRequestSchema("headers", headers)} />
                <Stack spacing={1}>
                  <Stack direction="row" spacing={2} alignItems="center" className="dense-editor"><Typography variant="subtitle2">{t("Request body")}</Typography><Typography variant="body2" color="text.secondary">{t("object")}</Typography><Select size="small" value={httpRequestSchema.body.required ? "true" : "false"} onChange={(e) => setRequestSchema("body", { ...httpRequestSchema.body, required: e.target.value === "true" })}><MenuItem value="false">{t("Optional")}</MenuItem><MenuItem value="true">{t("Required")}</MenuItem></Select></Stack>
                  <SchemaFieldTable label={t("Body properties")} value={httpRequestSchema.body.properties} onChange={(properties) => setRequestSchema("body", { ...httpRequestSchema.body, properties })} />
                </Stack>
                <Typography variant="overline" sx={{ color: "text.secondary", fontWeight: 700, letterSpacing: ".06em" }}>{t("Response contract")}</Typography>
                <Stack spacing={1}>
                  <Stack direction="row" spacing={2} alignItems="center" className="dense-editor"><Typography variant="subtitle2">{t("Response body")}</Typography><Typography variant="body2" color="text.secondary">{t("object")}</Typography><Select size="small" value={httpResponseSchema.body.required ? "true" : "false"} onChange={(e) => setV({ ...v, responseSchema: { ...responseSchema, body: { ...httpResponseSchema.body, required: e.target.value === "true" } } })}><MenuItem value="false">{t("Optional")}</MenuItem><MenuItem value="true">{t("Required")}</MenuItem></Select></Stack>
                  <SchemaFieldTable label={t("Response body properties")} value={httpResponseSchema.body.properties} onChange={(properties) => setV({ ...v, responseSchema: { ...responseSchema, body: { ...httpResponseSchema.body, properties } } })} />
                </Stack>
               <Divider />
               <Typography variant="overline" sx={{ color: "text.secondary", fontWeight: 700, letterSpacing: ".06em" }}>{t("Response handling")}</Typography>
            </>
          )}
          {protocol === "SNMP" && (
            <Stack direction="row" spacing={2}>
              <TextField
                select
                label={t("PDU type")}
                sx={{ width: 160, flex: "0 0 auto" }}
                value={v.route.pdu_type || "GET"}
                onChange={(e) => route("pdu_type", e.target.value)}
              >
                {["GET", "GETNEXT", "SET", "GETBULK", "TRAP", "INFORM"].map((pdu) => (
                  <MenuItem key={pdu} value={pdu}>{pdu}</MenuItem>
                ))}
              </TextField>
              <TextField
                label="OID"
                fullWidth
                value={v.route.oid}
                onChange={(e) => route("oid", e.target.value)}
              />
            </Stack>
          )}
           {protocol === "DIAMETER" && (
             <Stack direction="row" spacing={2}>
              {/* FORM-AUDIT F1：空串留空不归零（路由键缺失由后端缺省/校验兜底） */}
              <TextField
                type="number"
                label={t("Command code")}
                value={v.route.command_code ?? ""}
                onChange={(e) => route("command_code", e.target.value === "" ? "" : Number(e.target.value))}
              />
              <TextField
                type="number"
                label={t("Application ID")}
                value={v.route.application_id ?? ""}
                onChange={(e) => route("application_id", e.target.value === "" ? "" : Number(e.target.value))}
              />
             </Stack>
           )}
           {protocol === "COAP" && (
             <Stack direction="row" spacing={2}>
               <TextField
                 select
                 label={t("Method")}
                 sx={{ width: 160, flex: "0 0 auto" }}
                 value={v.route.method}
                 onChange={(e) => route("method", e.target.value)}
               >
                 {["GET", "POST", "PUT", "DELETE"].map((x) => <MenuItem value={x} key={x}>{x}</MenuItem>)}
               </TextField>
               <TextField fullWidth label={t("Path")} value={v.route.path} onChange={(e) => route("path", e.target.value)} {...pathFieldProps} />
             </Stack>
           )}
            {protocol === "SMPP" && (
              <FormControl fullWidth size="small">
                <InputLabel>{t("SMPP command")}</InputLabel>
                <Select label={t("SMPP command")} value={v.route.command_id} onChange={(e) => route("command_id", e.target.value)}>
                  {["bind_transmitter", "bind_receiver", "bind_transceiver", "submit_sm", "deliver_sm", "query_sm", "cancel_sm", "replace_sm", "data_sm", "enquire_link", "unbind"].map((command) =>
                    <MenuItem value={command} key={command}>{command}</MenuItem>
                  )}
                </Select>
              </FormControl>
            )}
            {protocol === "LDAP" && (
              <FormControl fullWidth size="small">
                <InputLabel>{t("LDAP operation")}</InputLabel>
                <Select label={t("LDAP operation")} value={v.route.operation} onChange={(e) => route("operation", e.target.value)}>
                  {["bind", "search", "compare", "unbind", "abandon", "extended"].map((operation) =>
                    <MenuItem value={operation} key={operation}>{operation}</MenuItem>
                  )}
                </Select>
              </FormControl>
            )}
            {protocol === "RADIUS" && (
              <FormControl fullWidth size="small">
                <InputLabel>{t("RADIUS packet type")}</InputLabel>
                <Select label={t("RADIUS packet type")} value={v.route.code} onChange={(e) => route("code", e.target.value)}>
                  {["Access-Request", "Accounting-Request", "Disconnect-Request", "CoA-Request", "Status-Server"].map((code) =>
                    <MenuItem value={code} key={code}>{code}</MenuItem>
                  )}
                </Select>
              </FormControl>
            )}
            {protocol === "WEBSOCKET" && (
             <TextField fullWidth label={t("Path")} value={v.route.path} onChange={(e) => route("path", e.target.value)} {...pathFieldProps} />
           )}
           <FormControl>
            <InputLabel>{t("Response mode")}</InputLabel>
            <Select
              label={t("Response mode")}
              value={v.responseMode}
              onChange={(e) => setV({ ...v, responseMode: e.target.value })}
            >
              {responseModes.map((mode) => <MenuItem value={mode} key={mode}>{t(RESPONSE_MODE_LABEL_KEYS[mode] ?? mode)}</MenuItem>)}
            </Select>
          </FormControl>
          {v.responseMode === "SCRIPT" && (
            <>
              <FormControl error={scriptLangTouched && !v.scriptLanguage}>
                <InputLabel shrink>{t("Script language")}</InputLabel>
                <Select
                  label={t("Script language")}
                  value={v.scriptLanguage || ""}
                  displayEmpty
                  renderValue={(value) =>
                    value ? value : <Typography variant="body2" color="text.disabled">{t("Select a language")}</Typography>
                  }
                  onBlur={() => setScriptLangTouched(true)}
                  onChange={(e) =>
                    setV({ ...v, scriptLanguage: e.target.value })
                  }
                >
                  <MenuItem value="" disabled sx={{ display: "none" }} />
                  {languages.map((x) => (
                    <MenuItem value={x} key={x}>
                      {x}
                    </MenuItem>
                  ))}
                </Select>
                {scriptLangTouched && !v.scriptLanguage && <Typography variant="body2" color="error" sx={{ mt: 0.5 }}>{t("Language is required.")}</Typography>}
              </FormControl>
              <Stack direction="row" justifyContent="space-between" alignItems="center">
                <Typography variant="subtitle2">{t("Response script")}</Typography>
                <Button
                  size="small"
                  startIcon={<Iconify icon="eva:code-outline" size={20} />}
                  disabled={!v.scriptContent}
                  onClick={() => setV({ ...v, scriptContent: formatScript(v.scriptContent || "") })}
                >
                  {t("Format")}
                </Button>
              </Stack>
              <TextField
                multiline
                minRows={8}
                fullWidth
                value={v.scriptContent || ""}
                onChange={(e) => setV({ ...v, scriptContent: e.target.value })}
                sx={{ "& textarea": { fontFamily: "'SFMono-Regular', Consolas, monospace", fontSize: 13, lineHeight: 1.6 } }}
              />
            </>
          )}
            {protocol !== "HTTP" && <StructuredField label={t("Request schema")} value={v.requestSchema} onChange={(x) => setV({ ...v, requestSchema: x })} />}
            {protocol !== "HTTP" && <StructuredField label={t("Response schema")} value={v.responseSchema} onChange={(x) => setV({ ...v, responseSchema: x })} />}
        </Stack>
      </DialogContent>
      <DialogActions className="dialog-actions">
        <Button disabled={saving} onClick={close}>{t("Cancel")}</Button>
        <Button
          variant="contained"
          disabled={saving || !v.name.trim() || !pathValid || (v.responseMode === "SCRIPT" && !v.scriptLanguage)}
          onClick={() => { setSaving(true); setScriptLangTouched(true); Promise.resolve(save(v)).then(() => draft.clear()).catch(() => {}).finally(() => setSaving(false)); }}
        >
          {saving ? t("Saving...") : t(saveTitle)}
        </Button>
      </DialogActions>
    <ConfirmDialog
      open={confirmDiscard}
      title={t("Discard unsaved changes?")}
      onClose={() => setConfirmDiscard(false)}
      onConfirm={confirmDiscardAndClose}
      destructive
    >
      {t("You have unsaved changes. Discard them?")}
    </ConfirmDialog>
    </Dialog>
  );
}
export function SceneDialog({ protocol, value, close, save, saveTitle = "Save", selector, requestSchema, responseSchema, restartHint }: {
  protocol: string;
  /** 所属服务器运行中且为快照协议（CoAP/SNMP）：本次修改需重启后生效 */
  restartHint?: boolean;
  value: SceneFormValue | undefined;
  close: () => void;
  save: (value: SceneFormValue) => unknown;
  saveTitle?: string;
  selector?: ReactNode;
  requestSchema?: unknown;
  responseSchema?: unknown;
}) {
  const { t } = useI18n();
  const [v, setV] = useState(value);
  const [saving, setSaving] = useState(false);
  const [nameTouched, setNameTouched] = useState(false);
  useEffect(() => { setV(value); setNameTouched(false); }, [value]);
  // 草稿自动暂存 + 关闭前确认（与 EndpointDialog 同款；仅新建启用，编辑以服务端为准）
  const draftKey = `mockx.scene-draft.${protocol}`;
  const isNew = Boolean(v && !v.id);
  const draft = useFormDraft<SceneFormValue>({ key: draftKey, value: v ?? ({} as SceneFormValue), enabled: isNew });
  // FORM-AUDIT F11：编辑态同样检测脏——关窗前确认，不静默丢弃
  const dirty = isNew
    ? Boolean(v && (v.name?.trim() || Object.keys(asRecord(v.condition)).length))
    : Boolean(v && value && JSON.stringify(v) !== JSON.stringify(value));
  const [confirmDiscard, setConfirmDiscard] = useState(false);
  const confirmDiscardAndClose = () => { setConfirmDiscard(false); draft.discard(); };
  const requestClose = () => {
    if (saving) return;
    if (dirty) { setConfirmDiscard(true); return; }
    draft.clear();
    close();
  };
  if (!v) return null;
  const setPayload = (k: string, x: unknown) =>
    setV({ ...v, responsePayload: { ...asRecord(v.responsePayload), [k]: x } });
  const responsePayload = asRecord(v.responsePayload);
  const condition = asRecord(v.condition);
  const requestSchemaRecord = asRecord(requestSchema);
  const responseSchemaRecord = asRecord(responseSchema);
  const pathHints = schemaPathHints(requestSchema);
  const setHttpCondition = (key: string, x: unknown) =>
    setV({ ...v, condition: { ...condition, query_params: asRecord(condition.query_params), headers: asRecord(condition.headers), body: asRecord(condition.body), [key]: x } });
  return (
    <Dialog open onClose={requestClose} fullWidth maxWidth="md">
      <DialogTitle>{v.id ? t("Edit scene") : t("New scene")}</DialogTitle>
      <DialogContent className="editor-dialog-content">
        <Stack spacing={2} mt={1}>
          {/* 快照协议运行中：改完「不生效」不是坏了，是快照语义——显式说破（GAP-3 残余行动项） */}
          {restartHint && <Alert severity="warning" variant="outlined">{t("Snapshot protocol — changes take effect after the server restarts.")}</Alert>}
          {isNew && draft.restorable ? (
            <Alert severity="info" onClose={draft.discard}
              action={<Button color="inherit" size="small" onClick={() => { setV(draft.restorable as SceneFormValue); draft.accept(); }}>{t("Restore draft")}</Button>}>
              {t("A saved draft was found for this form.")}
            </Alert>
          ) : null}
          {selector}
          {/* 短字段配对双列（HLD §6.1 规则 5）：名称+优先级一行，避免 md 宽度下单列拉长 */}
          <Box sx={{ display: "grid", gridTemplateColumns: "2fr 1fr", gap: 2 }}>
            <TextField
              fullWidth
              inputProps={{ maxLength: 128 }}
              label={t("Name")}
              value={v.name}
              onChange={(e) => setV({ ...v, name: e.target.value })}
              onBlur={() => setNameTouched(true)}
              error={nameTouched && !v.name.trim()}
              helperText={nameTouched && !v.name.trim() ? t("Name is required.") : undefined}
            />
            <TextField
              fullWidth
              type="number"
              label={t("Priority")}
              helperText={t("Higher priority scenes are evaluated first.")}
              value={v.priority ?? ""}
              onChange={(e) => setV({ ...v, priority: e.target.value === "" ? "" : Number(e.target.value) })}
            />
          </Box>
          <FormControlLabel
            control={<Switch checked={v.isDefault} onChange={(e) => setV({ ...v, isDefault: e.target.checked })} />}
            label={t("Default scene: {value}", { value: v.isDefault ? t("Yes") : t("No") })}
            slotProps={{ typography: { fontWeight: 600 } }}
          />
          {v.isDefault && <Typography variant="body2" color="warning.main">{t("Default scenes match every request. Keep their priority lower than specific scenes.")}</Typography>}
          {protocol === "HTTP" && <>
            <Typography variant="subtitle1">{t("Match request")}</Typography>
            {!v.isDefault && <>
              <ConditionRowsEditor label={t("Query parameters")} value={condition.query_params} hints={pathHints.query} onChange={(x) => setHttpCondition("query_params", x)} />
              <ConditionRowsEditor label={t("Request headers")} value={condition.headers} hints={pathHints.header} onChange={(x) => setHttpCondition("headers", x)} />
              <ConditionRowsEditor label={t("Request body fields")} value={condition.body} hints={pathHints.body} onChange={(x) => setHttpCondition("body", x)} />
            </>}
          </>}
          {!v.isDefault && protocol === "SNMP" && <>
            <Typography variant="subtitle1">{t("Match request")}</Typography>
            <KeyValueFields label={t("Request fields")} keyLabel={t("Field")} valueLabel={t("Expected value")} value={condition} onChange={(x) => setV({ ...v, condition: x })} />
          </>}
           {!v.isDefault && protocol === "DIAMETER" && <>
             <Typography variant="subtitle1">{t("Match request")}</Typography>
             <KeyValueFields label={t("Request AVPs")} keyLabel={t("AVP")} valueLabel={t("Expected value")} value={condition} onChange={(x) => setV({ ...v, condition: x })} />
           </>}
            {!v.isDefault && protocol === "SMPP" && <>
              <Typography variant="subtitle1">{t("Match request")}</Typography>
              <StructuredField label={t("SMPP request fields")} value={condition} onChange={(x) => setV({ ...v, condition: x })} />
            </>}
            {!v.isDefault && protocol === "LDAP" && <>
              <Typography variant="subtitle1">{t("Match request")}</Typography>
              <KeyValueFields label={t("LDAP request fields")} keyLabel={t("Field")} valueLabel={t("Expected value")} value={condition} onChange={(x) => setV({ ...v, condition: x })} />
            </>}
            {!v.isDefault && protocol === "RADIUS" && <>
              <Typography variant="subtitle1">{t("Match request")}</Typography>
              <KeyValueFields label={t("Request attributes")} keyLabel={t("Attribute")} valueLabel={t("Expected value")} value={condition.attributes} onChange={(x) => setV({ ...v, condition: { ...condition, attributes: x } })} />
            </>}
          {protocol === "HTTP" && (
            <>
              <Divider />
              <Typography variant="subtitle1">{t("Response")}</Typography>
              <TextField
                type="number"
                label={t("Status code")}
                sx={{ width: 240 }}
                value={responsePayload.status_code ?? ""}
                onChange={(e) => setPayload("status_code", e.target.value === "" ? "" : Number(e.target.value))}
              />
              <KeyValueFields label={t("Response headers")} keyLabel={t("Header")} valueLabel={t("Value")} value={responsePayload.headers} onChange={(x) => setPayload("headers", x)} />
              <JsonBodyEditor label={t("Response body fields")} value={responsePayload.body} onChange={(x) => setPayload("body", x)} />
            </>
          )}
          {protocol === "SNMP" && (
            <>
              <TextField
                fullWidth
                label={t("Value type")}
                value={responsePayload.type}
                onChange={(e) => setPayload("type", e.target.value)}
              />
              <TextField
                fullWidth
                label={t("Value")}
                value={responsePayload.value}
                onChange={(e) => setPayload("value", e.target.value)}
              />
              <TextField
                fullWidth
                label={t("Error status")}
                value={responsePayload.error_status}
                onChange={(e) => setPayload("error_status", e.target.value)}
              />
            </>
          )}
           {protocol === "DIAMETER" && (
             <>
              <TextField
                fullWidth
                type="number"
                label="Result-Code"
                value={responsePayload["Result-Code"] ?? ""}
                onChange={(e) => setPayload("Result-Code", e.target.value === "" ? "" : Number(e.target.value))}
              />
              <KeyValueFields label="AVPs" keyLabel={t("AVP")} valueLabel={t("Value")} value={responsePayload.avps} onChange={(x) => setPayload("avps", x)} />
             </>
            )}
              {protocol === "SMPP" && <>
                <TextField fullWidth type="number" label={t("Command status")} value={responsePayload.command_status ?? 0} onChange={(e) => setPayload("command_status", Number(e.target.value))} />
                <TextField fullWidth label={t("Message ID")} value={responsePayload.message_id ?? ""} onChange={(e) => setPayload("message_id", e.target.value)} />
                <KeyValueFields label="TLVs" keyLabel="Tag" valueLabel={t("Value")} value={responsePayload.tlvs} onChange={(x) => setPayload("tlvs", x)} />
                <StructuredValueField label={t("Deliver SM queue")} value={Array.isArray(responsePayload.deliver_sm) ? responsePayload.deliver_sm : []} onChange={(x) => setPayload("deliver_sm", x)} />
              </>}
              {protocol === "LDAP" && <>
                <TextField fullWidth label={t("Result code")} value={responsePayload.result_code ?? 0} onChange={(e) => setPayload("result_code", e.target.value)} />
                <StructuredValueField label={t("Search entries")} value={Array.isArray(responsePayload.entries) ? responsePayload.entries : []} onChange={(x) => setPayload("entries", x)} />
              </>}
              {protocol === "RADIUS" && <>
                <TextField fullWidth label={t("Response code")} value={responsePayload.code ?? "Access-Accept"} onChange={(e) => setPayload("code", e.target.value)} />
                <TextField fullWidth label={t("Reply message")} value={responsePayload.reply_message ?? ""} onChange={(e) => setPayload("reply_message", e.target.value)} />
                <KeyValueFields label={t("Response attributes")} keyLabel={t("Attribute")} valueLabel={t("Value")} value={responsePayload.attributes} onChange={(x) => setPayload("attributes", x)} />
              </>}
             {!v.isDefault && protocol === "COAP" && <>
             <Typography variant="subtitle1">{t("Match request")}</Typography>
             <KeyValueFields label={t("Request fields")} keyLabel={t("Field")} valueLabel={t("Expected value")} value={condition} onChange={(x) => setV({ ...v, condition: x })} />
           </>}
           {protocol === "COAP" && <>
             <TextField type="number" label={t("Status code")} sx={{ width: 240 }} value={responsePayload.status_code ?? ""} onChange={(e) => setPayload("status_code", e.target.value === "" ? "" : Number(e.target.value))} />
             <KeyValueFields label={t("Response body")} keyLabel={t("Field")} valueLabel={t("Value")} value={responsePayload.body} onChange={(x) => setPayload("body", x)} />
           </>}
           {!v.isDefault && protocol === "WEBSOCKET" && <>
             <Typography variant="subtitle1">{t("Match request")}</Typography>
             <KeyValueFields label={t("Payload fields")} keyLabel={t("Field")} valueLabel={t("Expected value")} value={condition.payload} onChange={(x) => setV({ ...v, condition: { ...condition, payload: x } })} />
           </>}
           {protocol === "WEBSOCKET" && <>
             <KeyValueFields label={t("Response payload")} keyLabel={t("Field")} valueLabel={t("Value")} value={responsePayload.payload} onChange={(x) => setPayload("payload", x)} />
             <Select size="small" value={responsePayload.broadcast ? "true" : "false"} onChange={(e) => setPayload("broadcast", e.target.value === "true")}>
               <MenuItem value="false">{t("Reply to sender")}</MenuItem><MenuItem value="true">{t("Broadcast")}</MenuItem>
             </Select>
           </>}
        </Stack>
      </DialogContent>
      <DialogActions className="dialog-actions">
        <Button disabled={saving} onClick={requestClose}>{t("Cancel")}</Button>
        <Button
          variant="contained"
          disabled={saving || !v.name.trim()}
          onClick={() => { setSaving(true); Promise.resolve(save(v)).then(() => draft.clear()).catch(() => {}).finally(() => setSaving(false)); }}
        >
          {saving ? t("Saving...") : t(saveTitle)}
        </Button>
      </DialogActions>
    <ConfirmDialog
      open={confirmDiscard}
      title={t("Discard unsaved changes?")}
      onClose={() => setConfirmDiscard(false)}
      onConfirm={confirmDiscardAndClose}
      destructive
    >
      {t("You have unsaved changes. Discard them?")}
    </ConfirmDialog>
    </Dialog>
  );
}

function QuickJson({ validate, apply }: { validate: (value: unknown) => string; apply: (value: unknown) => void }) {
  const { t } = useI18n();
  const { notifyError } = useNotification();
  const [open, setOpen] = useState(false);
  const [json, setJson] = useState("");
  const load = () => {
    try {
      const parsed = JSON.parse(json);
      if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) throw new Error(t("Quick JSON must be an object."));
      const validationError = validate(parsed);
      if (validationError) throw new Error(validationError);
      apply(parsed);
      setOpen(false);
    } catch (cause) {
      notifyError(cause instanceof Error ? cause.message : t("Invalid JSON."));
    }
  };
  return <Stack spacing={1} alignItems="flex-start">
    <Button size="small" onClick={() => setOpen(!open)}>{t("Quick JSON")}</Button>
    {open && <><TextField fullWidth multiline minRows={6} label={t("Paste Create request JSON")} value={json} onChange={(e) => setJson(e.target.value)} /><Button size="small" variant="outlined" onClick={load}>{t("Load JSON into form")}</Button></>}
  </Stack>;
}

/** 条件行编辑器（方案 A）：行 = 路径 + 匹配方式 + 期望值，直接绑定 condition 自身（不投影端点 schema）。 */
function ConditionRowsEditor({ label, value, onChange, hints }: { label: string; value: unknown; onChange: (v: Record<string, unknown>) => void; hints?: string[] }) {
  const { t } = useI18n();
  const [rows, setRows] = useState<ConditionRow[]>(() => conditionToRows(value));
  const lastEmitted = useRef<unknown>(null);
  useEffect(() => {
    if (value !== lastEmitted.current) setRows(conditionToRows(value));
  }, [value]);
  const emit = (next: ConditionRow[]) => {
    const cond = rowsToCondition(next);
    lastEmitted.current = cond;
    setRows(next);
    onChange(cond);
  };
  const invalid = validateRows(rows);
  const update = (index: number, patch: Partial<ConditionRow>) => emit(rows.map((row, i) => (i === index ? { ...row, ...patch } : row)));
  return (
    <Stack spacing={1} className="dense-editor">
      <Typography variant="subtitle2">{label}</Typography>
      {rows.map((row, index) => (
        <Stack key={index} direction="row" spacing={1} alignItems="center">
          <TextField size="small" fullWidth label={t("Path")} value={row.path} onChange={(e) => update(index, { path: e.target.value })} />
          <TextField select size="small" sx={{ width: 190 }} label={t("Match type")} value={row.op} onChange={(e) => update(index, { op: e.target.value })}>
            {["equalTo", ...MATCH_OPERATORS.filter((op) => op !== "equalTo"), "absent", "jsonPath"].map((op) => (
              <MenuItem key={op} value={op}>{op}</MenuItem>
            ))}
          </TextField>
          <TextField size="small" fullWidth label={t("Expected value")} value={row.value} onChange={(e) => update(index, { value: e.target.value })} />
          <IconButton aria-label={t("Remove {name}", { name: row.path })} onClick={() => emit(rows.filter((_, i) => i !== index))}>
            <Iconify icon="eva:trash-2-outline" size={20} />
          </IconButton>
        </Stack>
      ))}
      {invalid === "JSONPATH_EXCLUSIVE" && <Alert severity="warning" variant="outlined">{t("JSONPath rows must be the only condition in this section.")}</Alert>}
      {invalid === "JSONPATH_MULTI" && <Alert severity="warning" variant="outlined">{t("Only one JSONPath row per section.")}</Alert>}
      <Button size="small" sx={{ alignSelf: "flex-start" }} startIcon={<Iconify icon="eva:plus-outline" size={20} />} onClick={() => emit([...rows, { path: "", op: "equalTo", value: "" }])}>
        {t("Add row")}
      </Button>
    </Stack>
  );
}

/** 场景响应体 JSON 编辑器：自由 JSON + 校验（响应体是载荷不是条件，schema 投影退役）。 */
function JsonBodyEditor({ label, value, onChange }: { label: string; value: unknown; onChange: (v: unknown) => void }) {
  const { t } = useI18n();
  const [text, setText] = useState(() => (value === undefined || value === null ? "" : JSON.stringify(value, null, 2)));
  const [error, setError] = useState(false);
  const lastEmitted = useRef<unknown>(null);
  useEffect(() => {
    if (value !== lastEmitted.current) {
      setText(value === undefined || value === null ? "" : JSON.stringify(value, null, 2));
      setError(false);
    }
  }, [value]);
  const change = (raw: string) => {
    setText(raw);
    if (raw.trim() === "") {
      lastEmitted.current = undefined;
      setError(false);
      onChange(undefined);
      return;
    }
    try {
      const parsed = JSON.parse(raw);
      lastEmitted.current = parsed;
      setError(false);
      onChange(parsed);
    } catch {
      setError(true);
    }
  };
  return (
    <Stack spacing={1} className="dense-editor">
      <Stack direction="row" justifyContent="space-between" alignItems="center">
        <Typography variant="subtitle2">{label}</Typography>
        <Button size="small" onClick={() => { try { setText(JSON.stringify(JSON.parse(text), null, 2)); setError(false); } catch { setError(true); } }}>{t("Format")}</Button>
      </Stack>
      <TextField multiline minRows={8} fullWidth value={text} onChange={(e) => change(e.target.value)}
        error={error} helperText={error ? t("Invalid JSON") : undefined}
        sx={{ "& textarea": { fontFamily: "'SFMono-Regular', Consolas, monospace", fontSize: 13, lineHeight: 1.6 } }} />
    </Stack>
  );
}
