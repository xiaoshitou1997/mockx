import { Add, BookmarkAddOutlined, ContentCopy, FactCheckOutlined, FiberManualRecordOutlined, MoreVertOutlined, Refresh, SmartToyOutlined } from "@mui/icons-material";
import { Alert, Box, Button, Chip, CircularProgress, IconButton, MenuItem, menuItemClasses, MenuList, Paper, Popover, Stack, Tab, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, Tabs, Tooltip, Typography } from "@mui/material";
import { useEffect, useRef, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { endpointApi, sceneApi, serverApi, templateApi } from "../../api";
import { useAuth } from "../../auth";
import { useI18n } from "../../i18n";
import { ConfirmDialog } from "../../shared/components/ConfirmDialog";
import { EmptyRow, LoadError, MetricsStrip, notify, Page } from "../../shared/components/Page";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { useNotification } from "../../shared/components/Notification";
import { EndpointDialog, SceneDialog } from "../endpoints/Dialogs";
import { ManagementPanel } from "./ManagementPanel";

export function ServerDetail() {
  const { locale, t } = useI18n();
  const id = Number(useParams().id);
  const { isAdmin, can, canWrite } = useAuth();
  const nav = useNavigate();
  const [server, setServer] = useState<any>();
  const [serverMetrics, setServerMetrics] = useState<any>();
  const [connection, setConnection] = useState<any>();
  const [health, setHealth] = useState<any>();
  const [ends, setEnds] = useState<any[]>([]);
  const [endpointQuery, setEndpointQuery] = useState({ page: 1, size: 10 });
  const [endpointTotal, setEndpointTotal] = useState(0);
  const [endpoint, setEndpoint] = useState<any>();
  const [endpointDelete, setEndpointDelete] = useState<any>();
  const [moreAnchor, setMoreAnchor] = useState<HTMLElement | null>(null);
  const [deletingEndpoint, setDeletingEndpoint] = useState(false);
  const [tab, setTab] = useState(0);
  const { notifyError, notifySuccess } = useNotification();
  const [loadFailed, setLoadFailed] = useState(false);
  // 请求序号：翻页/切换服务器时丢弃过期响应，避免旧结果覆盖新结果。
  const requestSequence = useRef(0);
  const load = () => {
    const sequence = ++requestSequence.current;
    setLoadFailed(false);
    notify(
      Promise.all([serverApi.get(id), endpointApi.page(id, endpointQuery), serverApi.dashboard(id), serverApi.connection(id), serverApi.health(id)]).then(([s, e, metrics, connectionInfo, healthInfo]) => {
        if (sequence !== requestSequence.current) return;
        setServer(s);
        setEnds(e.records);
        setEndpointTotal(e.total);
        setServerMetrics(metrics);
        setConnection(connectionInfo);
        setHealth(healthInfo);
      }),
      () => {},
      (message) => { if (sequence === requestSequence.current) notifyError(message); },
      () => { if (sequence === requestSequence.current) setLoadFailed(true); },
    );
  };
  useEffect(() => {
    load();
  }, [id, endpointQuery]);
  // 仅在确实需要时重置查询；返回同一对象可避免首次挂载时触发第二次请求。
  useEffect(() => { setEndpointQuery((q) => (q.page === 1 && q.size === 10 ? q : { page: 1, size: 10 })); }, [id]);
  const newEndpoint = () => setEndpoint({
    name: "",
    route: routeTemplate(server.protocol),
    requestSchema: server.protocol === "HTTP" ? { queryParams: [], headers: [], body: { type: "object", required: false, properties: [] } } : null,
    responseSchema: null,
    responseMode: "SCENE",
    scriptLanguage: null,
    scriptContent: null,
  });
  const diagnosticAction = (action: string) => {
    if (action === "START") return notify(serverApi.start(id), load, notifyError);
    if (action === "STOP") return notify(serverApi.stop(id), load, notifyError);
    if (action === "RESTART") return notify(serverApi.restart(id), load, notifyError);
    if (action === "ADD_ENDPOINT") return newEndpoint();
    if (action === "ADD_SCENE" && ends[0]) return nav(`/endpoints/${ends[0].id}`);
    return nav("/servers");
  };
  if (!server) {
    return loadFailed
      ? <LoadError title={t("Server")} onRetry={load} />
      : <Box className="page-loader"><CircularProgress size={28} /></Box>;
  }
  return (
    <Page
      title={server.name}
      action={
        <Stack direction="row" spacing={0.5} alignItems="center" flexWrap="wrap">
          {can("REQUEST_LOG_VIEW") && <Button onClick={() => nav(`/requests?serverId=${id}`)}>{t("Request logs")}</Button>}
          {can("SERVER_START_STOP") && canWrite && <Button variant={server.status === "RUNNING" ? "outlined" : "contained"} onClick={() => notify(server.status === "RUNNING" ? serverApi.stop(id) : serverApi.start(id), load, notifyError)}>{server.status === "RUNNING" ? t("Stop") : t("Start")}</Button>}
          {can("SERVER_START_STOP") && canWrite && server.status === "RUNNING" && <Tooltip title={t("Rebind the listener and reload all endpoints.")}><Button startIcon={<Refresh />} onClick={() => notify(serverApi.restart(id), load, notifyError)}>{t("Restart")}</Button></Tooltip>}
          <IconButton aria-label={t("More")} aria-haspopup="menu" onClick={(event) => setMoreAnchor(event.currentTarget)}>
            <MoreVertOutlined />
          </IconButton>
          <Popover open={Boolean(moreAnchor)} anchorEl={moreAnchor} onClose={() => setMoreAnchor(null)}
            anchorOrigin={{ vertical: "bottom", horizontal: "right" }} transformOrigin={{ vertical: "top", horizontal: "right" }}>
          <MenuList disablePadding sx={{ p: 0.75, gap: 0.5, display: "flex", flexDirection: "column", [`& .${menuItemClasses.root}`]: { px: 1.5, gap: 1.5, borderRadius: 0.75 } }}>
            {can("REQUEST_LOG_VIEW") && <MenuItem onClick={() => { setMoreAnchor(null); notify(serverApi.verify(id, { minCount: 1, sinceMinutes: 5, condition: {} }), (result) => notifySuccess(result.matches ? t("Traffic received in the last 5 minutes.") : t("No traffic received in the last 5 minutes.")), notifyError); }}>
              <FactCheckOutlined sx={{ fontSize: 18, mr: 1.5 }} />{t("Verify traffic")}
            </MenuItem>}
            {can("SCENE_MANAGE") && canWrite && <MenuItem onClick={() => { setMoreAnchor(null); notify(serverApi.recordAll(id, 20), (result) => { notifySuccess(t("Created {count} scenes from requests.", { count: result.created })); load(); }, notifyError); }}>
              <FiberManualRecordOutlined sx={{ fontSize: 18, mr: 1.5 }} />{t("Record requests")}
            </MenuItem>}
            {can("TEMPLATE_IMPORT") && canWrite && <MenuItem onClick={() => { setMoreAnchor(null); notify(templateApi.fromServer(id, { name: `${server.name} template`, description: server.description, category: server.environment, version: "1.0" }), () => notifySuccess(t("Server saved as template")), notifyError); }}>
              <BookmarkAddOutlined sx={{ fontSize: 18, mr: 1.5 }} />{t("Save as template")}
            </MenuItem>}
            {!isAdmin && canWrite && <MenuItem onClick={() => { setMoreAnchor(null); nav(`/conversations?serverId=${id}&target=endpoint`); }}>
              <SmartToyOutlined sx={{ fontSize: 18, mr: 1.5 }} />{t("AI create endpoint")}
            </MenuItem>}
          </MenuList>
          </Popover>
        </Stack>
      }
    >
      <Paper variant="outlined" className="server-detail-hero">
        <Stack spacing={1.5}>
          <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap">
            {statusChip(server.status, t)}<Chip size="small" label={server.protocol} /><Chip size="small" variant="outlined" label={t(server.environment || "DEVELOPMENT")} />{server.tlsEnabled && <Chip size="small" variant="outlined" label="TLS" />}{server.tags?.map((tag: string) => <Chip size="small" key={tag} label={tag} />)}
          </Stack>
          {server.description && <Typography variant="body2" color="text.secondary">{server.description}</Typography>}
          <Stack direction={{ xs: "column", md: "row" }} spacing={2} flexWrap="wrap">
            <Stack direction="row" spacing={1} alignItems="center" className="connection-inline">
              <Typography variant="caption" color="text.secondary">{t("Listening address")}</Typography>
              <Typography component="code" className="connection-value">{server.host}:{server.port}</Typography>
              <Tooltip title={t("Copy")}><IconButton aria-label={t("Copy")} size="small" onClick={() => navigator.clipboard.writeText(`${connection?.host ?? server.host}:${server.port}`).then(() => notifySuccess(t("Copied"))).catch(() => notifyError(t("Unable to copy.")))}><ContentCopy fontSize="small" /></IconButton></Tooltip>
            </Stack>
            {connection && <Stack direction="row" spacing={1} alignItems="center" className="connection-inline">
              <Typography variant="caption" color="text.secondary">{t("Connection example")}</Typography>
              <code>{connection.example}</code>
              <Tooltip title={t("Copy")}><IconButton aria-label={t("Copy")} size="small" onClick={() => navigator.clipboard.writeText(connection.example).then(() => notifySuccess(t("Copied"))).catch(() => notifyError(t("Unable to copy.")))}><ContentCopy fontSize="small" /></IconButton></Tooltip>
            </Stack>}
          </Stack>
        </Stack>
      </Paper>
      {health && <Paper variant="outlined" className="section health-panel">
        <Stack direction={{ xs: "column", md: "row" }} justifyContent="space-between" spacing={2} mb={health.diagnostics.length ? 2 : 0}>
          <Box><Typography fontWeight={700}>{t("Health and diagnostics")}</Typography><Typography variant="body2" color="text.secondary">{t("Passive status only. No network probes are performed.")}</Typography></Box>
          <Stack direction="row" spacing={1} flexWrap="wrap">
            <Chip size="small" label={`${t("Configured")}: ${t(statusLabel(health.configuredStatus))}`} />
            <Chip size="small" color={health.consistent ? "success" : "error"} label={`${t("Runtime")}: ${t(statusLabel(health.runtimeStatus))}`} />
            <Chip size="small" label={`${health.endpointCount} ${t("Endpoints")}`} />
            <Chip size="small" label={`${health.sceneCount} ${t("Scenes")}`} />
          </Stack>
        </Stack>
        {health.limitations.map((limitation: string) => <Alert key={limitation} severity="info" sx={{ mb: 1 }}>{diagnosticText(limitation, t)}</Alert>)}
        {health.diagnostics.map((diagnostic: any) => <Alert key={diagnostic.code} severity={diagnostic.severity === "ERROR" ? "error" : diagnostic.severity === "WARNING" ? "warning" : "info"} sx={{ mb: 1 }} action={canWrite ? <Button color="inherit" size="small" onClick={() => diagnosticAction(diagnostic.action)}>{diagnosticActionLabel(diagnostic.action, t)}</Button> : undefined}>{diagnosticText(diagnostic.code, t)}</Alert>)}
        {!health.diagnostics.length && <Alert severity="success">{t("Configured and runtime state are consistent.")}</Alert>}
      </Paper>}
      {serverMetrics && <MetricsStrip
        items={[
          [t("Requests"), serverMetrics.requests ?? 0],
          [t("Hit rate"), `${hitRate(serverMetrics)}%`],
          [t("Endpoints"), serverMetrics.endpoints ?? ends.length],
          [t("Scenes"), serverMetrics.scenes ?? 0],
          [t("Failed"), serverMetrics.failedRequests ?? 0],
        ]}
      />}
      {server.status === "RUNNING" && server.protocol === "COAP" && <Alert severity="info" className="restart-guidance">{t("CoAP endpoint additions and route changes require Restart to re-register resources. Scene changes apply immediately.")}</Alert>}
      <Tabs value={tab} onChange={(_, v) => setTab(v)} className="section-tabs">
        <Tab label={t("Configuration")} />
        <Tab label={t("Management")} />
      </Tabs>
      {tab === 1 && <ManagementPanel serverId={id} />}
      {tab === 0 && <>
      <Paper variant="outlined" className="section">
        <Stack direction="row" justifyContent="space-between" mb={2}>
           <Typography fontWeight={700}>{t("Endpoints")}</Typography>
          {canWrite && <Button
            startIcon={<Add />}
            variant="contained"
            onClick={newEndpoint}
          >
             {t("New endpoint")}
          </Button>}
        </Stack>
        <TableContainer component={Box} className="data-table embedded-table">
        <Table>
          <TableHead>
            <TableRow>
               <TableCell>{t("Name")}</TableCell>
               <TableCell>{t("Route")}</TableCell>
              <TableCell align="right" />
            </TableRow>
          </TableHead>
          <TableBody>
             {!ends.length && <EmptyRow columns={3} message={t("Create an endpoint to start defining mock behavior.")} />}
            {ends.map((e) => (
              <TableRow
                key={e.id}
                onClick={() => nav(`/endpoints/${e.id}`)}
                onKeyDown={(event) => { if (event.key === "Enter") nav(`/endpoints/${e.id}`); }}
                tabIndex={0}
                hover
              >
                <TableCell>{e.name}</TableCell>
                <TableCell>
                  <code style={{ wordBreak: "break-all", whiteSpace: "normal" }}>{routeSummary(server.protocol, e.route)}</code>
                </TableCell>
                <TableCell align="right">
                  {canWrite && <Stack direction="row" spacing={0.5} justifyContent="flex-end">
                    <Button
                      size="small"
                      color="inherit"
                      sx={{ minWidth: 0, px: 1, fontWeight: 600 }}
                      onClick={(x) => {
                        x.stopPropagation();
                        setEndpoint(e);
                      }}
                    >
                      {t("Edit")}
                    </Button>
                    <Button
                      size="small"
                      color="error"
                      sx={{ minWidth: 0, px: 1, fontWeight: 600 }}
                      onClick={(x) => {
                        x.stopPropagation();
                        setEndpointDelete(e);
                      }}
                    >
                      {t("Delete")}
                    </Button>
                  </Stack>}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
        </TableContainer>
        <PaginationFooter total={endpointTotal} page={endpointQuery.page} size={endpointQuery.size} onChange={(page, size) => setEndpointQuery({ page, size })} />
      </Paper>
      <EndpointDialog
        protocol={server.protocol}
        value={endpoint}
        close={() => setEndpoint(undefined)}
        save={(v: any) =>
          notify(
            v.id
              ? endpointApi.update(v.id, endpointBody(v, server.protocol))
              : endpointApi.create(id, endpointBody(v, server.protocol)),
            () => {
              setEndpoint(undefined);
              load();
            },
            notifyError,
          )
        }
      />
      <ConfirmDialog
        open={Boolean(endpointDelete)}
        destructive
        pending={deletingEndpoint}
        title={t("Delete endpoint")}
        confirmLabel={t("Delete")}
        onClose={() => setEndpointDelete(undefined)}
        onConfirm={() => {
          if (!endpointDelete) return;
          setDeletingEndpoint(true);
          notify(
            endpointApi.remove(endpointDelete.id),
            () => {
              setEndpointDelete(undefined);
              // 删除当前页最后一条时回退一页，避免停留在空页
              if (ends.length === 1 && endpointQuery.page > 1) setEndpointQuery({ ...endpointQuery, page: endpointQuery.page - 1 });
              else load();
            },
            notifyError,
          ).finally(() => setDeletingEndpoint(false));
        }}
      >
        {t("Delete {name}?", { name: endpointDelete?.name })}
      </ConfirmDialog>
      </>}
    </Page>
  );
}
export function EndpointDetail() {
  const { locale, t } = useI18n();
  const id = Number(useParams().id);
  const { isAdmin, canWrite } = useAuth();
  const nav = useNavigate();
  const [endpoint, setEndpoint] = useState<any>();
  const [server, setServer] = useState<any>();
  const [metrics, setMetrics] = useState<any>();
  const [scenes, setScenes] = useState<any[]>([]);
  const [sceneQuery, setSceneQuery] = useState({ page: 1, size: 10 });
  const [sceneTotal, setSceneTotal] = useState(0);
  const [scene, setScene] = useState<any>();
  const [sceneDelete, setSceneDelete] = useState<any>();
  const [moreAnchor, setMoreAnchor] = useState<HTMLElement | null>(null);
  const [deletingScene, setDeletingScene] = useState(false);
  const { notifyError } = useNotification();
  const [loadFailed, setLoadFailed] = useState(false);
  const requestSequence = useRef(0);
  const load = () => {
    const sequence = ++requestSequence.current;
    setLoadFailed(false);
    notify(
    endpointApi.get(id).then(async (loadedEndpoint: any) => {
      const [loadedServer, loadedScenes, loadedMetrics] = await Promise.all([
        serverApi.get(loadedEndpoint.serverId), sceneApi.page(id, sceneQuery), endpointApi.dashboard(id),
      ]);
      if (sequence !== requestSequence.current) return;
      setEndpoint(loadedEndpoint);
      setServer(loadedServer);
       setScenes(loadedScenes.records);
       setSceneTotal(loadedScenes.total);
      setMetrics(loadedMetrics);
    }),
    () => {},
    (message) => { if (sequence === requestSequence.current) notifyError(message); },
    () => { if (sequence === requestSequence.current) setLoadFailed(true); },
    );
  };
  useEffect(() => { load(); }, [id, sceneQuery]);
  useEffect(() => { setSceneQuery((q) => (q.page === 1 && q.size === 10 ? q : { page: 1, size: 10 })); }, [id]);
  if (!endpoint || !server) {
    return loadFailed
      ? <LoadError title={t("Endpoint")} onRetry={load} />
      : <Box className="page-loader"><CircularProgress size={28} /></Box>;
  }
  return <Page title={endpoint.name} action={<Button onClick={() => nav(`/servers/${server.id}`)}>{t("Back to server")}</Button>}>
    <Stack direction="row" spacing={1} mb={2} flexWrap="wrap">
      <Chip label={t("Server: {name}", { name: server.name })} />
      <Chip color="secondary" label={<code>{routeSummary(server.protocol, endpoint.route)}</code>} />
    </Stack>
    {metrics && <MetricsStrip items={[
      [t("Requests"), metrics.requests ?? 0], [t("Hit rate"), `${hitRate(metrics)}%`],
      [t("Scenes"), metrics.scenes ?? scenes.length], [t("Failed"), metrics.failedRequests ?? 0],
      [t("Last request"), metrics.lastRequestAt ? new Date(metrics.lastRequestAt).toLocaleString(locale) : t("None")],
    ]} />}
    <Paper variant="outlined" className="section">
      <Stack direction={{ xs: "column", sm: "row" }} justifyContent="space-between" alignItems={{ xs: "flex-start", sm: "center" }} spacing={1} mb={2}>
        <Typography fontWeight={700}>{t("Scenes")}</Typography>
        <Stack direction="row" spacing={0.5}>
          {!isAdmin && canWrite && <Button startIcon={<SmartToyOutlined />} onClick={() => nav(`/conversations?serverId=${server.id}&endpointId=${id}&target=scene`)}>{t("AI design scenes")}</Button>}
          {canWrite && <Button variant="contained" startIcon={<Add />} onClick={() => setScene({ name: "", priority: 0, isDefault: false, condition: server.protocol === "HTTP" ? { query_params: {}, headers: {}, body: {} } : {}, responsePayload: payloadTemplate(server.protocol) })}>{t("New scene")}</Button>}
        </Stack>
      </Stack>
      {scenes.some((item) => !Object.keys(item.condition || {}).length) && <Alert severity="warning" sx={{ mb: 2 }}>{t("Default scenes match every request. Runtime order is priority descending, then creation order.")}</Alert>}
      <TableContainer component={Box} className="data-table embedded-table">
      <Table>
        <TableHead><TableRow><TableCell>{t("Priority")}</TableCell><TableCell>{t("Name")}</TableCell><TableCell>{t("Match")}</TableCell><TableCell /></TableRow></TableHead>
        <TableBody>
          {!scenes.length && <EmptyRow columns={4} message={t("Create a scene to return a response for this endpoint.")} />}
          {scenes.map((item) => <TableRow key={item.id}>
            <TableCell><Chip size="small" variant="outlined" label={item.priority ?? 0} /></TableCell>
            <TableCell>{item.name}</TableCell>
            <TableCell sx={{ whiteSpace: "normal", maxWidth: 420 }}>
              <code style={{ wordBreak: "break-all", whiteSpace: "normal" }}>{Object.keys(item.condition || {}).length ? JSON.stringify(item.condition) : t("Default scene")}</code>
            </TableCell>
            <TableCell>
              {canWrite && <Button size="small" onClick={() => setScene({ ...item, isDefault: !Object.keys(item.condition || {}).length })}>{t("Edit")}</Button>}
              {canWrite && <Button size="small" color="error" onClick={() => setSceneDelete(item)}>{t("Delete")}</Button>}
            </TableCell>
          </TableRow>)}
        </TableBody>
      </Table>
      </TableContainer>
      <PaginationFooter total={sceneTotal} page={sceneQuery.page} size={sceneQuery.size} onChange={(page, size) => setSceneQuery({ page, size })} />
    </Paper>
    <SceneDialog protocol={server.protocol} value={scene} requestSchema={endpoint.requestSchema} responseSchema={endpoint.responseSchema} close={() => setScene(undefined)} save={(value: any) => notify(
      value.id ? sceneApi.update(value.id, sceneBody(value, server.protocol)) : sceneApi.create(id, sceneBody(value, server.protocol)),
      () => { setScene(undefined); load(); }, notifyError,
    )} />
    <ConfirmDialog
      open={Boolean(sceneDelete)}
      destructive
      pending={deletingScene}
      title={t("Delete scene")}
      confirmLabel={t("Delete")}
      onClose={() => setSceneDelete(undefined)}
      onConfirm={() => {
        if (!sceneDelete) return;
        setDeletingScene(true);
        notify(
          sceneApi.remove(sceneDelete.id),
          () => {
            setSceneDelete(undefined);
            if (scenes.length === 1 && sceneQuery.page > 1) setSceneQuery({ ...sceneQuery, page: sceneQuery.page - 1 });
            else load();
          },
          notifyError,
        ).finally(() => setDeletingScene(false));
      }}
    >
      {t("Delete {name}?", { name: sceneDelete?.name })}
    </ConfirmDialog>
  </Page>;
}
const hitRate = (data: any) => data?.requests ? Math.round(((data.matchedRequests ?? 0) * 10000) / data.requests) / 100 : 0;

const routeTemplate = (p: string) =>
  p === "HTTP"
    ? { method: "GET", path: "/api/demo" }
    : p === "WEBSOCKET"
      ? { path: "/events" }
      : p === "SNMP"
        ? { pdu_type: "GET", oid: "1.3.6.1.2.1.1.1.0" }
        : p === "COAP"
          ? { method: "GET", path: "/sensors/temperature" }
          : p === "SMPP"
            ? { command_id: "submit_sm" }
            : p === "LDAP"
              ? { operation: "bind" }
              : p === "RADIUS"
                ? { code: "Access-Request" }
                : { command_code: 272, application_id: 4 };
const payloadTemplate = (p: string) =>
  p === "HTTP"
    ? {
        status_code: 200,
        headers: { "Content-Type": "application/json" },
        body: {},
      }
    : p === "WEBSOCKET"
      ? { payload: { event: "update" }, broadcast: false }
      : p === "SNMP"
        ? { type: "string", value: "MockX Agent", error_status: "noError" }
        : p === "COAP"
          ? { status_code: 205, body: { value: 22.5 } }
          : p === "SMPP"
            ? { command_status: 0, message_id: "", tlvs: {}, deliver_sm: [] }
            : p === "LDAP"
              ? { result_code: 0, entries: [] }
              : p === "RADIUS"
                ? { code: "Access-Accept", reply_message: "", session_timeout: 3600, attributes: {} }
                : { "Result-Code": 2001, avps: {} };
const routeSummary = (p: string, r: any) =>
  p === "HTTP"
    ? `${r?.method} ${r?.path}`
    : p === "WEBSOCKET"
      ? `WS ${r?.path}`
      : p === "SNMP"
        ? `${r?.pdu_type} ${r?.oid}`
        : p === "COAP"
          ? `${r?.method} ${r?.path}`
          : p === "SMPP"
            ? r?.command_id
            : p === "LDAP"
              ? r?.operation
              : p === "RADIUS"
                ? r?.code
                : `cmd=${r?.command_code} app=${r?.application_id}`;
export const endpointBody = (v: any, protocol?: string) => ({
  name: v.name.trim(),
  route: v.route,
  requestSchema: protocol === "HTTP" ? {
    queryParams: Array.isArray(v.requestSchema?.queryParams) ? v.requestSchema.queryParams : [],
    headers: Array.isArray(v.requestSchema?.headers) ? v.requestSchema.headers : [],
    body: {
      type: "object",
      required: Boolean(v.requestSchema?.body?.required),
      properties: Array.isArray(v.requestSchema?.body?.properties) ? v.requestSchema.body.properties : [],
    },
  } : v.requestSchema,
  responseSchema: v.responseSchema,
  responseMode: v.responseMode,
  scriptLanguage: v.scriptLanguage,
  scriptContent: v.scriptContent,
});
export const sceneBody = (v: any, protocol?: string) => ({
  name: v.name.trim(),
  priority: Number(v.priority ?? 0),
  condition: v.isDefault ? {} : protocol === "HTTP" ? {
    ...(v.condition || {}),
    query_params: v.condition?.query_params || {},
    headers: v.condition?.headers || {},
    body: v.condition?.body || {},
  } : v.condition,
  responsePayload: v.responsePayload,
});

const statusChip = (value: string, t: (key: string) => string) => <Chip size="small" color={value === "RUNNING" ? "success" : value === "ERROR" ? "error" : value === "STARTING" ? "info" : "default"} label={value === "RUNNING" ? t("Running") : value === "STARTING" ? t("Starting") : value === "ERROR" ? t("Error") : t("Stopped")} />;
const statusLabel = (value: string) => value === "RUNNING" ? "Running" : value === "STARTING" ? "Starting" : value === "ERROR" ? "Error" : "Stopped";
const diagnosticText = (code: string, t: (key: string) => string) => {
  const messages: Record<string, string> = {
    CONFIGURED_RUNNING_RUNTIME_STOPPED: "Configured as running, but no runtime instance is registered.",
    CONFIGURED_STOPPED_RUNTIME_RUNNING: "A runtime instance exists while the configured status is not running.",
    CONFIGURED_ERROR: "The last server start or configuration apply failed. Review connection and TLS settings.",
    NO_ENDPOINTS: "This server has no endpoints and cannot match requests.",
    NO_SCENES: "Endpoints exist, but no scenes are configured to produce responses.",
    RESTART_REQUIRED: "Endpoint changes are waiting for a listener restart.",
    COAP_ENDPOINT_CHANGES_REQUIRE_RESTART: "CoAP endpoint additions, deletions, and route changes require a restart; scene changes apply immediately.",
  };
  return t(messages[code] || code);
};
const diagnosticActionLabel = (action: string, t: (key: string) => string) => {
  const labels: Record<string, string> = {
    START: "Start",
    STOP: "Stop",
    RESTART: "Restart",
    ADD_ENDPOINT: "New endpoint",
    ADD_SCENE: "Open endpoint",
    REVIEW_CONFIGURATION: "Review configuration",
  };
  return t(labels[action] || action);
};
