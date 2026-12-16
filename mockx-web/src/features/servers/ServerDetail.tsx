import { ListSkeleton } from "../../shared/components/ListSkeleton";
import { FiberManualRecordOutlined } from "@mui/icons-material";
import { Iconify } from "../../components/iconify";
import { varAlpha } from "../../theme";
import { Alert, Box, Button, Chip, CircularProgress, Dialog, DialogActions, DialogContent, DialogTitle, IconButton, MenuItem, menuItemClasses, MenuList, Paper, Popover, Stack, Tab, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, Tabs, TextField, Tooltip, Typography } from "@mui/material";
import { useEffect, useRef, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { ConnectionInfo, DashboardResponse, Endpoint, Scene, Server, ServerHealth, endpointApi, sceneApi, serverApi, templateApi } from "../../api";
import { useAuth } from "../../auth";
import { useI18n } from "../../i18n";
import { ConfirmDialog } from "../../shared/components/ConfirmDialog";
import { dateTime, EmptyRow, LoadError, MetricsStrip, notify, Page, status, statusLabel, hitRate } from "../../shared/components/Page";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { useNotification } from "../../shared/components/Notification";
import { EndpointDialog, SceneDialog } from "../endpoints/Dialogs";
import { ManagementPanel } from "./ManagementPanel";
import { asRecord, diagnosticActionLabel, diagnosticText, endpointBody, EndpointFormValue, isSnapshotProtocol, payloadTemplate, routeSummary, routeTemplate, sceneBody, SceneFormValue } from "./protocolMapping";
import { usePageTitle } from "../../shared/usePageTitle";

const PROTOCOL_ICONS: Record<string, string> = {
  HTTP: "eva:globe-2-outline",
  COAP: "eva:radio-outline",
  SNMP: "eva:wifi-outline",
  DIAMETER: "eva:sync-outline",
  SMPP: "eva:message-square-outline",
  LDAP: "eva:folder-outline",
  RADIUS: "eva:shield-outline",
  WEBSOCKET: "eva:share-outline",
};

const PROTOCOL_COLORS: Record<string, "primary" | "info" | "warning" | "secondary" | "success" | "error"> = {
  HTTP: "success",
  COAP: "info",
  SNMP: "warning",
  DIAMETER: "secondary",
  SMPP: "primary",
  LDAP: "error",
  RADIUS: "info",
  WEBSOCKET: "primary",
};

export function ServerDetail() {
  const { locale, t } = useI18n();
  const id = Number(useParams().id);
  const { isAdmin, can, canWrite } = useAuth();
  const nav = useNavigate();
  const [server, setServer] = useState<Server>();
  usePageTitle(server?.name);
  const [serverMetrics, setServerMetrics] = useState<DashboardResponse>();
  const [connection, setConnection] = useState<ConnectionInfo>();
  const [health, setHealth] = useState<ServerHealth>();
  const [ends, setEnds] = useState<Endpoint[]>([]);
  const [endpointQuery, setEndpointQuery] = useState({ page: 1, size: 10 });
  const [endpointTotal, setEndpointTotal] = useState(0);
  const [endpoint, setEndpoint] = useState<EndpointFormValue>();
  const [endpointDelete, setEndpointDelete] = useState<Endpoint>();
  const [moreAnchor, setMoreAnchor] = useState<HTMLElement | null>(null);
  const [deletingEndpoint, setDeletingEndpoint] = useState(false);
  // 分区降级：端点列表单块失败（如跨工作区无权限 403）只置本旗标，不拖垮整页
  const [endpointsFailed, setEndpointsFailed] = useState(false);
  const [tab, setTab] = useState(0);
  const { notifyError, notifySuccess } = useNotification();
  const [loadFailed, setLoadFailed] = useState(false);
  // 请求序号：翻页/切换服务器时丢弃过期响应，避免旧结果覆盖新结果。
  const requestSequence = useRef(0);
  const load = () => {
    const sequence = ++requestSequence.current;
    setLoadFailed(false);
    notify(
      // 分区降级：仅服务器本体失败才整页报错；单块失败只影响对应分区
      Promise.all([
        serverApi.get(id),
        endpointApi.page(id, endpointQuery).catch(() => null),
        serverApi.dashboard(id).catch(() => null),
        serverApi.connection(id).catch(() => null),
        serverApi.health(id).catch(() => null),
      ]).then(([s, e, metrics, connectionInfo, healthInfo]) => {
        if (sequence !== requestSequence.current) return;
        setServer(s);
        setEnds(e ? e.items : []);
        setEndpointTotal(e ? e.total : 0);
        setEndpointsFailed(!e);
        setServerMetrics(metrics ?? undefined);
        setConnection(connectionInfo ?? undefined);
        setHealth(healthInfo ?? undefined);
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
  const newEndpoint = () => {
    if (!server) return;
    setEndpoint({
      name: "",
      route: routeTemplate(server.protocol),
      requestSchema: server.protocol === "HTTP" ? { queryParams: [], headers: [], body: { type: "object", required: false, properties: [] } } : null,
      responseSchema: null,
      responseMode: "SCENE",
      scriptLanguage: null,
      scriptContent: null,
    });
  };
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
      : <Paper variant="outlined" className="section"><ListSkeleton rows={6} /></Paper>;
  }
  return (
    <Page
      title={server.name}
      breadcrumbs={[{ name: t("Dashboard"), href: "/dashboard" }, { name: t("Servers"), href: "/servers" }, { name: server.name }] }
      action={
        <Stack direction="row" spacing={0.5} alignItems="center" flexWrap="wrap">
          {can("request_log:list") && <Button onClick={() => nav(`/requests?serverId=${id}`)}>{t("Request logs")}</Button>}
          {can(server.status === "RUNNING" ? "server:detail:stop" : "server:detail:start") && canWrite && <Button variant={server.status === "RUNNING" ? "outlined" : "contained"} onClick={() => notify(server.status === "RUNNING" ? serverApi.stop(id) : serverApi.start(id), load, notifyError)}>{server.status === "RUNNING" ? t("Stop") : t("Start")}</Button>}
          {can("server:detail:restart") && canWrite && server.status === "RUNNING" && <Tooltip title={t("Rebind the listener and reload all endpoints.")}><Button startIcon={<Iconify icon="eva:refresh-outline" size={20} />} onClick={() => notify(serverApi.restart(id), load, notifyError)}>{t("Restart")}</Button></Tooltip>}
          <IconButton aria-label={t("More")} aria-haspopup="menu" onClick={(event) => setMoreAnchor(event.currentTarget)}>
            <Iconify icon="eva:more-vertical-fill" size={24} />
          </IconButton>
          <Popover open={Boolean(moreAnchor)} anchorEl={moreAnchor} onClose={() => setMoreAnchor(null)}
            anchorOrigin={{ vertical: "bottom", horizontal: "right" }} transformOrigin={{ vertical: "top", horizontal: "right" }}>
          <MenuList disablePadding sx={{ p: 0.75, gap: 0.5, display: "flex", flexDirection: "column", [`& .${menuItemClasses.root}`]: { px: 1.5, gap: 1.5, borderRadius: 0.75 } }}>
            {can("request_log:list") && <MenuItem onClick={() => { setMoreAnchor(null); notify(serverApi.verify(id, { minCount: 1, sinceMinutes: 5, condition: {} }), (result) => notifySuccess(result.matches ? t("Traffic received in the last 5 minutes.") : t("No traffic received in the last 5 minutes.")), notifyError); }}>
              <Iconify icon="eva:checkmark-square-outline" size={18} sx={{ mr: 1.5 }} />{t("Verify traffic")}
            </MenuItem>}
            {can("scene:page:create") && canWrite && <MenuItem onClick={() => { setMoreAnchor(null); notify(serverApi.recordAll(id, 20), (result) => { notifySuccess(t("Created {count} scenes from requests.", { count: result.created })); load(); }, notifyError); }}>
              <FiberManualRecordOutlined sx={{ fontSize: 18, mr: 1.5 }} />{t("Record requests")}
            </MenuItem>}
            {can("template:list:create") && canWrite && <MenuItem onClick={() => { setMoreAnchor(null); notify(templateApi.fromServer(id, { name: `${server.name.slice(0, 119)} template`, description: server.description, category: server.environment, version: "1.0" }), () => notifySuccess(t("Server saved as template")), notifyError); }}>
              <Iconify icon="eva:bookmark-outline" size={18} sx={{ mr: 1.5 }} />{t("Save as template")}
            </MenuItem>}
            {!isAdmin && canWrite && <MenuItem onClick={() => { setMoreAnchor(null); nav(`/conversations?serverId=${id}&target=endpoint`); }}>
              <Iconify icon="eva:cube-outline" size={18} sx={{ mr: 1.5 }} />{t("AI create endpoint")}
            </MenuItem>}
          </MenuList>
          </Popover>
        </Stack>
      }
    >
      <Paper variant="outlined" className="invoice-card">
        {(() => {
          const ProtoIcon = PROTOCOL_ICONS[server.protocol] || "eva:share-outline";
          const protoColor = PROTOCOL_COLORS[server.protocol] || "primary";
          return (
            <Box className="server-detail-hero">
              <Stack direction="row" spacing={2.5} alignItems="center">
                <Box
                  sx={(theme) => ({
                    width: 56,
                    height: 56,
                    borderRadius: 2,
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "center",
                    flexShrink: 0,
                    bgcolor: varAlpha(theme.palette[protoColor].main, 0.12),
                    color: theme.palette[protoColor].main,
                  })}
                >
                  <Iconify icon={ProtoIcon} size={32} />
                </Box>
                <Box minWidth={0} flexGrow={1}>
                  <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" mb={0.75}>
                    <Typography variant="h4" fontWeight={700} noWrap>{server.name}</Typography>
                    {status(server.status, t)}
                    <Chip size="small" color="primary" label={server.protocol} />
                  </Stack>
                  {server.description ? (
                    <Typography variant="body2" color="text.secondary">{server.description}</Typography>
                  ) : (
                    <Typography variant="caption" color="text.disabled">{t("No description provided.")}</Typography>
                  )}
                </Box>
              </Stack>
            </Box>
          );
        })()}
        <Box className="invoice-info-grid">
          <Box className="invoice-info-col">
            <Typography variant="overline" sx={{ color: "text.secondary", fontWeight: 700, letterSpacing: ".06em" }}>{t("Connection")}</Typography>
            <Stack direction="row" spacing={1} alignItems="center" className="connection-inline">
              <Typography variant="caption" color="text.secondary">{t("Listening address")}</Typography>
              <Typography component="code" className="connection-value">{server.host}:{server.port}</Typography>
              <Tooltip title={t("Copy")}><IconButton aria-label={t("Copy")} size="small" sx={{ width: 26, height: 26 }} onClick={() => navigator.clipboard.writeText(`${connection?.host ?? server.host}:${server.port}`).then(() => notifySuccess(t("Copied"))).catch(() => notifyError(t("Unable to copy.")))}><Iconify icon="eva:copy-outline" size={18} /></IconButton></Tooltip>
            </Stack>
            {connection && <Stack direction="row" spacing={1} alignItems="center" className="connection-inline">
              <Typography variant="caption" color="text.secondary">{t("Connection example")}</Typography>
              <code>{connection.example}</code>
              <Tooltip title={t("Copy")}><IconButton aria-label={t("Copy")} size="small" sx={{ width: 26, height: 26 }} onClick={() => navigator.clipboard.writeText(connection.example).then(() => notifySuccess(t("Copied"))).catch(() => notifyError(t("Unable to copy.")))}><Iconify icon="eva:copy-outline" size={18} /></IconButton></Tooltip>
            </Stack>}
          </Box>
          <Box className="invoice-info-col">
            <Typography variant="overline" sx={{ color: "text.secondary", fontWeight: 700, letterSpacing: ".06em" }}>{t("Ownership")}</Typography>
            <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap">
              <Chip size="small" variant="outlined" label={t(server.environment || "DEVELOPMENT")} />
              {server.tlsEnabled && <Chip size="small" variant="outlined" label="TLS" />}
              {server.tags?.map((tag: string) => <Chip size="small" key={tag} label={tag} />)}
            </Stack>
            {isAdmin && server.userName && <Typography variant="body2" color="text.secondary">{t("Owner")}: {server.userName}</Typography>}
            <Typography variant="body2" color="text.secondary">{t("Created")}: {dateTime(server.createdAt, locale)}</Typography>
          </Box>
        </Box>
        {serverMetrics && <Box className="invoice-metrics"><MetricsStrip
          items={[
            [t("Requests"), serverMetrics.requests ?? 0],
            [t("Hit rate"), `${hitRate(serverMetrics)}%`],
            [t("Endpoints"), serverMetrics.endpoints ?? ends.length],
            [t("Scenes"), serverMetrics.scenes ?? 0],
            [t("Failed"), serverMetrics.failedRequests ?? 0],
          ]}
        /></Box>}
        <Box className="invoice-table-head">
          <Typography variant="subtitle1">{t("Endpoints")}</Typography>
          {canWrite && <Button
            startIcon={<Iconify icon="eva:plus-outline" size={20} />}
            variant="contained"
            onClick={newEndpoint}
          >
             {t("New endpoint")}
          </Button>}
        </Box>
        {endpointsFailed && <Alert severity="info" sx={{ mx: 3, my: 2 }}>{t("Endpoint list is unavailable for this workspace.")}</Alert>}
        {!endpointsFailed && <>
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
                <TableCell><Typography variant="body2" noWrap sx={{ maxWidth: 200 }}>{e.name}</Typography></TableCell>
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
        </>}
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
        {health.limitations.map((limitation: string) => <Alert key={limitation} severity="info" sx={{ mb: 1 }}>{t(diagnosticText(limitation))}</Alert>)}
        {health.diagnostics.map((diagnostic) => <Alert key={diagnostic.code} severity={diagnostic.severity === "ERROR" ? "error" : diagnostic.severity === "WARNING" ? "warning" : "info"} sx={{ mb: 1 }} action={canWrite ? <Button color="inherit" size="small" onClick={() => diagnosticAction(diagnostic.action)}>{t(diagnosticActionLabel(diagnostic.action))}</Button> : undefined}>{t(diagnosticText(diagnostic.code))}</Alert>)}
        {!health.diagnostics.length && <Alert severity="success">{t("Configured and runtime state are consistent.")}</Alert>}
      </Paper>}
      {server.status === "RUNNING" && server.protocol === "COAP" && <Alert severity="info" className="restart-guidance">{t("CoAP endpoint additions and route changes require Restart to re-register resources. Scene changes apply immediately.")}</Alert>}
      <Tabs value={tab} onChange={(_, v) => setTab(v)} className="section-tabs">
        <Tab label={t("Configuration")} />
        <Tab label={t("Management")} />
      </Tabs>
      {tab === 1 && <ManagementPanel serverId={id} />}
      {tab === 0 && <>
      <EndpointDialog
        protocol={server.protocol}
        restartHint={server.status === "RUNNING" && isSnapshotProtocol(server.protocol)}
        value={endpoint}
        close={() => setEndpoint(undefined)}
        save={(v) =>
          notify(
            v.id
              ? endpointApi.update(v.id, endpointBody(v, server.protocol)).then(() => undefined)
              : endpointApi.create(id, endpointBody(v, server.protocol)).then(() => undefined),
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
        {t("Delete {name}?", { name: endpointDelete?.name ?? "" })}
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
  const [endpoint, setEndpoint] = useState<EndpointFormValue>();
  usePageTitle(endpoint?.name);
  const [server, setServer] = useState<any>();
  const [metrics, setMetrics] = useState<DashboardResponse>();
  const [scenes, setScenes] = useState<Scene[]>([]);
  const [sceneQuery, setSceneQuery] = useState({ page: 1, size: 10 });
  const [sceneTotal, setSceneTotal] = useState(0);
  const [scene, setScene] = useState<SceneFormValue>();
  const [sceneDelete, setSceneDelete] = useState<Scene>();
  const [moreAnchor, setMoreAnchor] = useState<HTMLElement | null>(null);
  const [deletingScene, setDeletingScene] = useState(false);
  // 分区降级：场景列表单块失败只置本旗标（场景对话框仍可用，服务端数据为准）
  const [scenesFailed, setScenesFailed] = useState(false);
  // 试匹配（dry-run）：按运行态同一语义（SceneResolver）评估样例请求，不产生真实流量
  const [dryOpen, setDryOpen] = useState(false);
  const [dryPayload, setDryPayload] = useState("");
  const [dryRunning, setDryRunning] = useState(false);
  const [dryResult, setDryResult] = useState<{ matched: boolean; sceneName?: string } | null>(null);
  const { notifyError, notifySuccess } = useNotification();
  const [loadFailed, setLoadFailed] = useState(false);
  const requestSequence = useRef(0);
  const load = () => {
    const sequence = ++requestSequence.current;
    setLoadFailed(false);
    notify(
    endpointApi.get(id).then(async (loadedEndpoint) => {
      const [loadedServer, loadedScenes, loadedMetrics] = await Promise.all([
        serverApi.get(loadedEndpoint.serverId),
        sceneApi.page(id, sceneQuery).catch(() => null),
        endpointApi.dashboard(id).catch(() => null),
      ]);
      if (sequence !== requestSequence.current) return;
      setEndpoint(loadedEndpoint);
      setServer(loadedServer);
       setScenes(loadedScenes ? loadedScenes.items : []);
       setSceneTotal(loadedScenes ? loadedScenes.total : 0);
      setScenesFailed(!loadedScenes);
      setMetrics(loadedMetrics ?? undefined);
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
      : <Paper variant="outlined" className="section"><ListSkeleton rows={6} /></Paper>;
  }
  const routeRecord = asRecord(endpoint.route);
  const curlSample = `curl -X ${String(routeRecord.method || "GET").toUpperCase()} "${server.tlsEnabled ? "https" : "http"}://${server.host}:${server.port}${String(routeRecord.path || "")}"`;
  const copyCurl = () => navigator.clipboard.writeText(curlSample).then(() => notifySuccess(t("Copied"))).catch(() => notifyError(t("Unable to copy.")));
  const drySample = server.protocol === "HTTP"
    ? { method: String(routeRecord.method || "GET").toUpperCase(), path: String(routeRecord.path || "/"), headers: {}, query_params: {}, body: {} }
    : server.protocol === "COAP"
      ? { method: String(routeRecord.method || "GET").toUpperCase(), path: String(routeRecord.path || "/"), body: {} }
      : server.protocol === "WEBSOCKET" ? { payload: {} } : {};
  const openDryRun = () => { setDryResult(null); setDryPayload(JSON.stringify(drySample, null, 2)); setDryOpen(true); };
  const runDryRun = () => {
    let parsed: unknown;
    try { parsed = JSON.parse(dryPayload); } catch { notifyError(t("Sample payload must be a JSON object.")); return; }
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) { notifyError(t("Sample payload must be a JSON object.")); return; }
    setDryRunning(true);
    sceneApi.dryRun(id, parsed)
      .then((result) => setDryResult({ matched: result.matched, sceneName: result.sceneName }))
      .catch((error) => notifyError(error instanceof Error ? error.message : String(error)))
      .finally(() => setDryRunning(false));
  };
  return <Page title={endpoint.name} breadcrumbs={[{ name: t("Dashboard"), href: "/dashboard" }, { name: t("Servers"), href: "/servers" }, { name: server.name, href: `/servers/${server.id}` }, { name: endpoint.name }]} action={<Button onClick={() => nav(`/servers/${server.id}`)}>{t("Back to server")}</Button>}>
    <Stack direction="row" spacing={1} mb={2} flexWrap="wrap">
      <Chip label={t("Server: {name}", { name: server.name })} />
      <Chip color="secondary" label={<code>{routeSummary(server.protocol, endpoint.route)}</code>} />
      {server.protocol === "HTTP" && <Button startIcon={<Iconify icon="eva:copy-outline" size={20} />} onClick={copyCurl}>{t("Copy curl")}</Button>}
    </Stack>
    {metrics && <MetricsStrip items={[
      [t("Requests"), metrics.requests ?? 0], [t("Hit rate"), `${hitRate(metrics)}%`],
      [t("Scenes"), metrics.scenes ?? scenes.length], [t("Failed"), metrics.failedRequests ?? 0],
      [t("Last request"), metrics.lastRequestAt ? dateTime(metrics.lastRequestAt, locale) : t("None")],
    ]} />}
    <Paper variant="outlined" className="section">
      <Stack direction={{ xs: "column", sm: "row" }} justifyContent="space-between" alignItems={{ xs: "flex-start", sm: "center" }} spacing={1} mb={2}>
        <Typography variant="subtitle1">{t("Scenes")}</Typography>
        <Stack direction="row" spacing={0.5}>
          <Button startIcon={<Iconify icon="eva:checkmark-square-outline" size={20} />} onClick={openDryRun}>{t("Try match")}</Button>
          {!isAdmin && canWrite && <Button startIcon={<Iconify icon="eva:cube-outline" size={20} />} onClick={() => nav(`/conversations?serverId=${server.id}&endpointId=${id}&target=scene`)}>{t("AI design scenes")}</Button>}
          {canWrite && <Button variant="contained" startIcon={<Iconify icon="eva:plus-outline" size={20} />} onClick={() => setScene({ name: "", priority: 0, isDefault: false, condition: server.protocol === "HTTP" ? { query_params: {}, headers: {}, body: {} } : {}, responsePayload: payloadTemplate(server.protocol) })}>{t("New scene")}</Button>}
        </Stack>
      </Stack>
      {scenes.some((item) => !Object.keys(item.condition || {}).length) && <Alert severity="warning" sx={{ mb: 2 }}>{t("Default scenes match every request. Runtime order is priority descending, then creation order.")}</Alert>}
      {scenesFailed && <Alert severity="info" sx={{ mb: 2 }}>{t("Scene list is unavailable for this workspace.")}</Alert>}
      {!scenesFailed && <>
      <TableContainer component={Box} className="data-table embedded-table">
      <Table>
        <TableHead><TableRow><TableCell>{t("Priority")}</TableCell><TableCell>{t("Name")}</TableCell><TableCell>{t("Match")}</TableCell><TableCell /></TableRow></TableHead>
        <TableBody>
          {!scenes.length && <EmptyRow columns={4} message={t("Create a scene to return a response for this endpoint.")} />}
          {scenes.map((item) => <TableRow key={item.id}>
            <TableCell><Chip size="small" variant="outlined" label={item.priority ?? 0} /></TableCell>
            <TableCell><Typography variant="body2" noWrap sx={{ maxWidth: 200 }}>{item.name}</Typography></TableCell>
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
      </>}
    </Paper>
    <SceneDialog protocol={server.protocol} value={scene} requestSchema={endpoint.requestSchema} responseSchema={endpoint.responseSchema} restartHint={server.status === "RUNNING" && isSnapshotProtocol(server.protocol)} close={() => setScene(undefined)} save={(value) => notify(
      value.id ? sceneApi.update(value.id, sceneBody(value, server.protocol)).then(() => undefined) : sceneApi.create(id, sceneBody(value, server.protocol)).then(() => undefined),
      () => { setScene(undefined); load(); }, notifyError,
    )} />
    <Dialog open={dryOpen} onClose={() => setDryOpen(false)} fullWidth maxWidth="sm">
      <DialogTitle>{t("Try match")}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} mt={1}>
          <Typography variant="body2" color="text.secondary">{t("Dry run evaluates scenes in priority order without sending real traffic.")}</Typography>
          <TextField multiline minRows={6} fullWidth label={t("Sample request payload (JSON)")} value={dryPayload} onChange={(event) => setDryPayload(event.target.value)}
            sx={{ "& textarea": { fontFamily: "'SFMono-Regular', Consolas, monospace", fontSize: 13, lineHeight: 1.6 } }} />
          {dryResult && (dryResult.matched
            ? <Alert severity="success">{t("Matched scene: {name}", { name: dryResult.sceneName ?? "" })}</Alert>
            : <Alert severity="warning">{t("No scene matches this sample payload.")}</Alert>)}
        </Stack>
      </DialogContent>
      <DialogActions className="dialog-actions">
        <Button onClick={() => setDryOpen(false)}>{t("Close")}</Button>
        <Button variant="contained" disabled={dryRunning} onClick={runDryRun}>{dryRunning ? t("Running...") : t("Run dry run")}</Button>
      </DialogActions>
    </Dialog>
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
      {t("Delete {name}?", { name: sceneDelete?.name ?? "" })}
    </ConfirmDialog>
  </Page>;
}
