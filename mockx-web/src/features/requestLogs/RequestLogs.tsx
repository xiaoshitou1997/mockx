import { EllipsisText } from "../../shared/components/EllipsisText";
import { copyText } from "../../shared/utils/clipboard";
import {
  Alert, Box, Button, Chip, Divider, Drawer, FormControl, InputAdornment, InputLabel,
  MenuItem, Paper, Select, Stack, Tab, Table, TableBody, TableCell, TableContainer, TableRow, Tabs, TextField, Tooltip, Typography,
} from "@mui/material";
import { FiberManualRecord } from "@mui/icons-material";
import { useRequestSequence } from "../../shared/hooks/useRequestSequence";
import { Iconify } from "../../components/iconify";
import { useEffect, useMemo, useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { RequestLog, requestLogApi, RequestLogStatus, serverApi } from "../../api";
import { useAuth } from "../../auth";
import { useI18n } from "../../i18n";
import { useNotification } from "../../shared/components/Notification";
import { dateTime, LoadError, Page, EmptyRow } from "../../shared/components/Page";
import { ToolbarSearch, ToolbarSelect } from "../../shared/components/Toolbar";
import { useGlobalDense } from "../../shared/useGlobalDense";
import { TableHeadSortable } from "../../shared/components/table/TableHeadSortable";
import { applySort, getComparator } from "../../shared/components/table/table-utils";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { ListSkeleton } from "../../shared/components/ListSkeleton";
import { usePageTitle } from "../../shared/usePageTitle";
import { useDictValues } from "../../shared/useDictValues";
import { COL } from "../../shared/table-columns";
import { requestStatusMeta } from "../../shared/mappings";
import { CellText } from "../../shared/components/CellText";
import { LocalizationProvider } from "@mui/x-date-pickers/LocalizationProvider";
import { DateTimePicker } from "@mui/x-date-pickers/DateTimePicker";
import { AdapterDayjs } from "@mui/x-date-pickers/AdapterDayjs";
import dayjs from "dayjs";
import "dayjs/locale/zh-cn";
import { FilterTabs } from "../../shared/components/FilterTabs";
import type { FilterTabItem, FilterTabTone } from "../../shared/components/FilterTabs";

/** 状态色唯一来源=mappings（统一规范 §3.3，2026-12-22 D1 裁决）：日志页与仪表盘环形图同色。 */
const statusColor = (status: RequestLogStatus) => requestStatusMeta(status).mui;

/** 筛选 Tabs 徽标色调：与 mappings 四态同语义（tone 词表无 primary，命中绿→success；场景未命中蓝→info，D1 裁决撤橙） */
const STATUS_TONES: Record<string, FilterTabTone> = { MATCHED: "success", ENDPOINT_MISS: "warning", SCENE_MISS: "info", ERROR: "error" };

/** 请求定位符：HTTP 方法+路径 / CoAP path / SNMP OID……让未匹配记录也能一眼看出打的是什么（topic 仅为历史日志兜底）。 */
const requestLocator = (log: RequestLog): string => {
  const payload = log.requestPayload || {};
  const method = payload.method;
  const path = payload.path;
  if (typeof method === "string" && method && typeof path === "string" && path) return `${method} ${path}`;
  const fallback = payload.path || payload.topic || payload.oid;
  return typeof fallback === "string" && fallback ? fallback : "";
};

export function RequestLogs() {
  const { locale, t } = useI18n();
  // 筛选下拉的取值全集来自后端枚举字典（唯一来源）
  const protocols = useDictValues("protocol");
  const requestLogStatuses = useDictValues("request_log_status");
  usePageTitle(t("Request logs"));
  const { workspace, canWrite } = useAuth();
  const { notifyError, notifySuccess } = useNotification();
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const [filters, setFilters] = useState({
    keyword: "", traceId: "", protocol: "", status: "",
    serverId: searchParams.get("serverId") || "", from: "", to: "",
  });
  const [page, setPage] = useState(1);
  const [size, setSize] = useState(20);
  const [total, setTotal] = useState(0);
// Dense 紧凑行：全局配置（useGlobalDense，跨页生效）
const [dense, applyDense] = useGlobalDense();
  const [logs, setLogs] = useState<RequestLog[]>([]);
  // 排序（默认时间倒序；服务端分页语境下作用于当前页，参考开源版 order-list 交互）
  const [sort, setSort] = useState<{ order: "asc" | "desc"; orderBy: string }>({ order: "desc", orderBy: "createdAt" });
  const handleSort = (id: string) => {
    setSort((cur) => (cur.orderBy === id ? { orderBy: id, order: cur.order === "asc" ? "desc" : "asc" } : { orderBy: id, order: "asc" }));
  };
  const sortedLogs = useMemo(() => applySort(logs, getComparator(sort.order, sort.orderBy as keyof RequestLog)), [logs, sort]);
  const [servers, setServers] = useState<any[]>([]);
  const [selected, setSelected] = useState<RequestLog>();
  const [tab, setTab] = useState(0);
  const [loading, setLoading] = useState(true);
  const [retention, setRetention] = useState<number>();
  // 状态分组计数（筛选 Tabs 徽标）：与列表同筛选条件去掉状态维度，随 load 并行刷新
  const [counts, setCounts] = useState<Record<string, number>>();
  const [loadFailed, setLoadFailed] = useState(false);
  // 查询状态同步到 URL（replace，不堆历史）：刷新/分享/回退可复原
  useEffect(() => {
    const next = new URLSearchParams();
    if (page !== 1) next.set("page", String(page));
    if (size !== 20) next.set("size", String(size));
    (["keyword", "traceId", "protocol", "status", "serverId", "from", "to"] as const).forEach((key) => {
      const value = filters[key];
      if (value) next.set(key, String(value));
    });
    setSearchParams(next, { replace: true });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, size, filters]);
  const requestLogsSyncParams = true;
  const { begin, isCurrent } = useRequestSequence();
  const filtersInitialized = useRef(false);

  const load = () => {
    // 筛选连续变化时只接受最后一次响应，避免慢请求覆盖新结果
    const sequence = begin();
    setLoading(true);
    setLoadFailed(false);
    // 起止时间控件产出浏览器本地墙钟时间；后端 from/to 现为绝对时刻（Instant），发送前转成 UTC ISO 串
    const toInstant = (value: string) => value ? new Date(value).toISOString() : undefined;
    requestLogApi.page({ page, size, ...filters, serverId: filters.serverId || undefined, from: toInstant(filters.from), to: toInstant(filters.to) })
      .then((result) => {
        if (!isCurrent(sequence)) return;
        setLogs(result.items);
        setTotal(result.total);
      })
      .catch((error) => {
        if (!isCurrent(sequence)) return;
        notifyError(error.message);
        setLoadFailed(true);
      })
      .finally(() => { if (isCurrent(sequence)) setLoading(false); });
    requestLogApi.stats({ keyword: filters.keyword || undefined, traceId: filters.traceId || undefined, protocol: filters.protocol || undefined, serverId: filters.serverId || undefined, from: toInstant(filters.from), to: toInstant(filters.to) })
      .then((result) => { if (isCurrent(sequence)) setCounts(result); })
      .catch(() => { if (isCurrent(sequence)) setCounts(undefined); });
  };

  useEffect(load, [page, size, workspace?.id]);
  // 防抖自动应用筛选（与其他列表页一致）；首屏由上方 effect 负责，不重复请求
  useEffect(() => {
    if (!filtersInitialized.current) { filtersInitialized.current = true; return; }
    const timer = window.setTimeout(() => { if (page !== 1) { setPage(1); } else { load(); } }, 250);
    return () => window.clearTimeout(timer);
  }, [filters]);
  useEffect(() => {
    serverApi.page({ page: 1, size: 100 }).then((result) => setServers(result.items)).catch(() => setServers([]));
    requestLogApi.settings().then((value) => setRetention(value.retentionHours)).catch(() => {});
  }, [workspace?.id]);

  const openDetail = (log: RequestLog) => requestLogApi.get(log.id)
    .then((detail) => { setSelected(detail); setTab(0); })
    .catch((error) => notifyError(error.message));
  const copy = (value: string) => copyText(value).then((ok) => (ok ? notifySuccess(t("Copied")) : notifyError(t("Unable to copy."))));
  const record = () => selected && requestLogApi.record(selected.serverId, selected.id)
    .then((result) => {
      // 落地后给出口：toast 带「查看端点」直达新端点详情（拦截器已解包 data，单一契约 RecordedStub.endpointId）
      const endpointId = result.endpointId;
      notifySuccess(t("Mock created from request"), endpointId ? { label: t("View endpoint"), onClick: () => navigate(`/endpoints/${endpointId}`) } : undefined);
    })
    .catch((error) => notifyError(error.message));
  const exportPage = () => {
    const content = JSON.stringify(logs, null, 2);
    const url = URL.createObjectURL(new Blob([content], { type: "application/json" }));
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = `mockx-request-logs-${new Date().toISOString()}.json`;
    anchor.click();
    URL.revokeObjectURL(url);
  };

  // 列表加载失败（且没有任何已加载数据）时给出整页重试入口，而非只弹一条 toast
  if (loadFailed && !logs.length) return <LoadError title={t("Request logs")} onRetry={load} />;

  return <Page title={t("Request logs")} action={<Stack direction="row" spacing={1}>
    <Button startIcon={<Iconify icon="eva:download-outline" size={20} />} onClick={exportPage} disabled={!logs.length}>{t("Export page")}</Button>
    <Button variant="contained" startIcon={<Iconify icon="eva:refresh-outline" size={20} />} onClick={load}>{t("Refresh")}</Button>
  </Stack>}>
    <Paper variant="outlined" className="log-filter-rail">
        <ToolbarSearch placeholder={t("Search resources or errors")} value={filters.keyword} onChange={(v) => setFilters({ ...filters, keyword: v })} ariaLabel={t("Search resources or errors")} />
        <TextField label={t("Trace ID")} value={filters.traceId} onChange={(event) => setFilters({ ...filters, traceId: event.target.value })} />
        <ToolbarSelect label={t("Server")} value={filters.serverId} onChange={(v) => setFilters({ ...filters, serverId: v })} renderValue={(v) => { const hit = servers.find((sv) => String(sv.id) === v); return <EllipsisText>{v && hit ? hit.name : t("All servers")}</EllipsisText>; }}>
          <MenuItem value="">{t("All servers")}</MenuItem>{servers.map((server) => <MenuItem value={server.id} key={server.id}><EllipsisText sx={{ maxWidth: 300 }}>{server.name}</EllipsisText></MenuItem>)}
        </ToolbarSelect>
        <ToolbarSelect label={t("Protocol")} value={filters.protocol} onChange={(v) => setFilters({ ...filters, protocol: v })}>
          <MenuItem value="">{t("All protocols")}</MenuItem>{protocols.map((protocol) => <MenuItem value={protocol} key={protocol}>{protocol}</MenuItem>)}
        </ToolbarSelect>
        <LocalizationProvider dateAdapter={AdapterDayjs} adapterLocale={locale === "zh-CN" ? "zh-cn" : "en"}>
          <Box sx={{ flex: "0 1 200px", maxWidth: "none" }}>
            <DateTimePicker ampm={false} value={filters.from ? dayjs(filters.from) : null}
              onChange={(value) => setFilters({ ...filters, from: value ? value.format("YYYY-MM-DDTHH:mm") : "" })}
              slotProps={{ field: { clearable: true }, textField: { fullWidth: true, placeholder: t("From") } }} />
          </Box>
          <Box sx={{ flex: "0 1 200px", maxWidth: "none" }}>
            <DateTimePicker ampm={false} value={filters.to ? dayjs(filters.to) : null}
              onChange={(value) => setFilters({ ...filters, to: value ? value.format("YYYY-MM-DDTHH:mm") : "" })}
              slotProps={{ field: { clearable: true }, textField: { fullWidth: true, placeholder: t("To") } }} />
          </Box>
        </LocalizationProvider>
        {[15, 60, 1440].map((minutes) => (
          <Button key={minutes} variant="outlined" onClick={() => {
            const to = new Date();
            const from = new Date(to.getTime() - minutes * 60_000);
            const fmt = (d: Date) => new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
            setFilters({ ...filters, from: fmt(from), to: fmt(to) });
          }}>{t("Last {range}", { range: minutes >= 60 ? `${minutes / 60} h` : `${minutes} min` })}</Button>
        ))}
    </Paper>
    <Paper className="log-stream" sx={{ border: 0, borderRadius: "16px", boxShadow: (t) => t.customShadows.card }}>
      <FilterTabs
        value={filters.status}
        onChange={(next) => setFilters({ ...filters, status: next })}
        sx={{ px: 2, pt: 1 }}
        items={[
          { value: "", label: t("All"), count: counts ? Object.values(counts).reduce((sum, n) => sum + n, 0) : undefined, tone: "default" },
          ...requestLogStatuses.map((status) => ({ value: status, label: t(status), count: counts ? (counts?.[status] ?? 0) : undefined, tone: STATUS_TONES[status] ?? "neutral" })),
        ] satisfies FilterTabItem[]}
      />
      {loading && !logs.length ? <ListSkeleton rows={8} /> : !logs.length ? <Box className="state-panel">
        <Typography variant="h6">{t("No requests match these filters")}</Typography>
        <Typography color="text.secondary">{t("Send traffic to a running server or broaden the filters.")}</Typography>
        {/* 空态行动出口（规范 2.4）：筛选空态一键复原 */}
        <Button color="inherit" onClick={() => { setFilters({ keyword: "", traceId: "", protocol: "", status: "", serverId: "", from: "", to: "" }); setPage(1); }} sx={{ mt: 1.5 }}>{t("Clear filters")}</Button>
      </Box> : <TableContainer className="embedded-table-wrap">
        <Table sx={{ tableLayout: "fixed" }} size={dense ? "small" : "medium"}>
          <TableHeadSortable
            order={sort.order}
            orderBy={sort.orderBy}
            onSort={handleSort}
            headCells={[
              { id: "createdAt", label: t("Time"), width: COL.DATETIME },
              { id: "protocol", label: t("Protocol"), width: COL.ENUM },
              { id: "serverName", label: t("Server"), width: COL.NAME },
              { id: "status", label: t("Status"), width: COL.ENUM },
              { id: "durationMs", label: t("Duration"), align: "right", width: COL.METRIC },
              { id: "traceId", label: t("Trace ID") },
            ]}
          />
          <TableBody>
            {!logs.length && <EmptyRow columns={6} message={t("No requests match these filters")} />}
            {sortedLogs.map((log) => (
              <TableRow key={log.id} className="log-event" hover onClick={() => openDetail(log)} sx={{ cursor: "pointer" }}>
                <TableCell>
                  <Stack direction="row" spacing={1} alignItems="center">
                    <FiberManualRecord className={`log-dot log-dot-${log.status.toLowerCase()}`} sx={{ color: requestStatusMeta(log.status).hex }} />
                    <Box minWidth={0}>
                      <Typography variant="body2">{new Date(log.createdAt).toLocaleTimeString(locale) /* time-gate: allow 请求日志秒级两行制既定特例 */}</Typography>
                      <Typography variant="caption" color="text.secondary">{new Date(log.createdAt).toLocaleDateString(locale) /* time-gate: allow */}</Typography>
                    </Box>
                  </Stack>
                </TableCell>
                <TableCell><Chip size="small" label={log.protocol} /></TableCell>
                <TableCell>
                  <Box minWidth={0}>
                    <CellText sx={{ fontWeight: 700 }}>{log.serverName || t("Deleted server")}</CellText>
                    <Typography variant="caption" color="text.secondary" noWrap sx={{ maxWidth: 460, display: "block" }}>{requestLocator(log) && <Box component="span" className="log-locator">{requestLocator(log)} · </Box>}{log.endpointName || t("No endpoint matched")} {log.sceneName ? ` / ${log.sceneName}` : ""}</Typography>
                  </Box>
                </TableCell>
                <TableCell><Chip size="small" color={statusColor(log.status)} label={t(log.status)} /></TableCell>
                <TableCell align="right"><Typography variant="body2" className="log-duration">{log.durationMs} ms</Typography></TableCell>
                <TableCell><Typography variant="caption" className="log-trace" noWrap sx={{ maxWidth: 180 }}>{log.traceId}</Typography></TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </TableContainer>}
      <PaginationFooter total={total} page={page} size={size} onChange={(nextPage, nextSize) => { setPage(nextPage); setSize(nextSize); }} />
    </Paper>
    <Drawer anchor="right" open={Boolean(selected)} onClose={() => setSelected(undefined)} PaperProps={{ className: "log-inspector" }}>
      {selected && <Box>
        <Box className="log-inspector-head"><Box><Typography variant="overline">{t("Request inspection")}</Typography><Typography variant="h5">{selected.serverName || t("Deleted server")}</Typography></Box><Chip color={statusColor(selected.status)} label={t(selected.status)} /></Box>
        {!selected.serverAvailable && <Alert severity="info">{t("The server was deleted. This retained snapshot remains available for debugging.")}</Alert>}
        <Stack direction="row" spacing={1} className="log-inspector-actions">
          <Tooltip title={t("Copy trace ID")}><Button startIcon={<Iconify icon="eva:copy-outline" size={20} />} onClick={() => copy(selected.traceId)}>{selected.traceId}</Button></Tooltip>
          {selected.serverAvailable && <Button onClick={() => navigate(`/servers/${selected.serverId}`)}>{t("Open server")}</Button>}
          {selected.serverAvailable && canWrite && <Button variant="contained" onClick={record}>{t("Record as mock")}</Button>}
        </Stack>
        <Divider />
        <Box className="log-inspector-meta"><span>{t("Protocol")}<strong>{selected.protocol}</strong></span><span>{t("Duration")}<strong>{selected.durationMs} ms</strong></span><span>{t("Created")}<strong>{dateTime(selected.createdAt, locale)}</strong></span></Box>
        {selected.errorMessage && <Alert severity="error" sx={{ m: 2 }}>{selected.errorMessage}</Alert>}
        <Tabs value={tab} onChange={(_, value) => setTab(value)}><Tab label={t("Request")} /><Tab label={t("Response")} /></Tabs>
        <Box component="pre" className="payload-viewer">{JSON.stringify(tab === 0 ? selected.requestPayload : selected.responsePayload, null, 2) || t("No payload")}</Box>
      </Box>}
    </Drawer>
  </Page>;
}