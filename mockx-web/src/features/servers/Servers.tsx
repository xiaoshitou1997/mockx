import { Iconify } from "../../components/iconify";
import {
  Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, FormControl,
  FormControlLabel, IconButton, InputAdornment, InputLabel, Menu, MenuList, MenuItem, menuItemClasses, Paper, Popover, Select, Stack, Switch,
  Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField,
  ToggleButton, ToggleButtonGroup, Tooltip, Typography,
} from "@mui/material";
import { ChangeEvent, useEffect, useMemo, useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { useGridPageSize } from "../../shared/useGridPageSize";
import { usePageTitle } from "../../shared/usePageTitle";
import { serverApi, Server } from "../../api";
import { useAuth } from "../../auth";
import { useI18n } from "../../i18n";
import { ConfirmDialog } from "../../shared/components/ConfirmDialog";
import { EmptyRow, LoadError, notify, Page, status } from "../../shared/components/Page";
import { EmptyContent } from "../../shared/components/EmptyContent";
import { useGlobalDense } from "../../shared/useGlobalDense";
import { CardGridSkeleton, ListSkeleton } from "../../shared/components/ListSkeleton";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { TableHeadSortable } from "../../shared/components/table/TableHeadSortable";
import { FilterFeedback } from "../../shared/components/table/FilterFeedback";
import { applySort, getComparator } from "../../shared/components/table/table-utils";
import { useNotification } from "../../shared/components/Notification";
import { useDictValues } from "../../shared/useDictValues";
import { FilterTabs } from "../../shared/components/FilterTabs";
import { varAlpha } from "../../theme";
import type { FilterTabItem, FilterTabTone } from "../../shared/components/FilterTabs";

type ViewMode = "cards" | "table";

/** 服务器状态取值：后端枚举（status.server_status.*）在前端 i18n 中的文案键 */
const SERVER_STATUS_LABEL_KEYS: Record<string, string> = {
  RUNNING: "Running",
  STARTING: "Starting",
  STOPPED: "Stopped",
  ERROR: "Error",
};

/** 筛选 Tabs 徽标色调：与卡片状态色语义一致（pro order-list 实测形态） */
const STATUS_TONES: Record<string, FilterTabTone> = { RUNNING: "success", STARTING: "info", STOPPED: "neutral", ERROR: "error" };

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

/** 拨测地址：按协议补全 scheme（SNMP/LDAP/SMPP/RADIUS 等非 URL 协议仅 host:port） */
const probeAddress = (server: Server): string => {
  const base = `${server.host}:${server.port}`;
  switch (server.protocol) {
    case "HTTP": return `${server.tlsEnabled ? "https" : "http"}://${base}/`;
    case "COAP": return `coap://${base}/`;
    case "WEBSOCKET": return `${server.tlsEnabled ? "wss" : "ws"}://${base}/`;
    default: return base;
  }
};

/** 列表查询条件（筛选/页码/排序同步进 URL，刷新与回退不丢；只含非敏感筛选） */
interface ServerQuery {
  page: number; size: number; protocol: string; status: string;
  environment: string; tag: string; keyword: string;
}
const DEFAULT_QUERY: ServerQuery = { page: 1, size: 12, protocol: "", status: "", environment: "", tag: "", keyword: "" };
// 表格视图统一档位：行无网格物理约束，按常用密度取整十档（卡片网格档=列数×行数，另算）
const TABLE_PAGE_SIZES = [10, 20, 50, 100];

const queryFromParams = (params: URLSearchParams): ServerQuery => {
  const num = (key: string, fallback: number) => {
    const value = Number(params.get(key));
    return Number.isInteger(value) && value > 0 ? value : fallback;
  };
  return {
    ...DEFAULT_QUERY,
    page: num("page", 1),
    size: num("size", DEFAULT_QUERY.size),
    protocol: params.get("protocol") || "",
    status: params.get("status") || "",
    environment: params.get("environment") || "",
    tag: params.get("tag") || "",
    keyword: params.get("keyword") || "",
  };
};

const queryToParams = (query: ServerQuery): URLSearchParams => {
  const params = new URLSearchParams();
  const entries: [string, string | number][] = [
    ["page", query.page],
    ["size", query.size],
    ["protocol", query.protocol],
    ["status", query.status],
    ["environment", query.environment],
    ["tag", query.tag],
    ["keyword", query.keyword],
  ];
  for (const [key, value] of entries) {
    if (String(value) !== "" && !(key === "page" && value === 1) && !(key === "size" && value === DEFAULT_QUERY.size)) {
      params.set(key, String(value));
    }
  }
  return params;
};

export function Servers() {
  const { t } = useI18n();
  usePageTitle(t("Servers"));
  // 筛选下拉的取值全集来自后端枚举字典（唯一来源）
  const protocols = useDictValues("protocol");
  const environments = useDictValues("server_environment");
  const serverStatuses = useDictValues("server_status");
  const { isAdmin, can, canWrite } = useAuth();
  // 2026-09-20 裁决：admin 为纯管理角色，无业务写权限（后端 requireWrite 同步拒绝）
  const canOperate = (_server: Server) => canWrite;
  const nav = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  // undefined=首次加载中（骨架屏）；[] 空态只在加载完成后展示，避免闪现
  const [rows, setRows] = useState<Server[]>();
  const [loadFailed, setLoadFailed] = useState(false);
  const [total, setTotal] = useState(0);
  // 状态分组计数（筛选 Tabs 徽标）：与列表同筛选条件去掉状态维度，随 load 并行刷新
  const [statusCounts, setStatusCounts] = useState<Record<string, number>>();
  const [search, setSearch] = useState(() => queryFromParams(searchParams).keyword);
  const [tagSearch, setTagSearch] = useState(() => queryFromParams(searchParams).tag);
  const [view, setView] = useState<ViewMode>(() => localStorage.getItem("mockx_server_view") === "table" ? "table" : "cards");
// Dense 紧凑行：全局配置（useGlobalDense，跨页生效）
const [dense, applyDense] = useGlobalDense();
  const [query, setQuery] = useState<ServerQuery>(() => queryFromParams(searchParams));


  // 排序状态（上游 order-list 同款交互：同列翻转方向，换列重置升序；服务端分页语境下作用于当前页）
  const [sort, setSort] = useState<{ order: "asc" | "desc"; orderBy: string }>({ order: "asc", orderBy: "name" });
  const handleSort = (id: string) => {
    setSort((cur) => (cur.orderBy === id ? { orderBy: id, order: cur.order === "asc" ? "desc" : "asc" } : { orderBy: id, order: "asc" }));
  };
  const sortedRows = useMemo(() => applySort(rows || [], getComparator(sort.order, sort.orderBy as keyof Server)), [rows, sort]);
  // 查询状态 → URL（replace，不打历史记录）；浏览器前进/后退 → URL 回写查询状态
  useEffect(() => {
    const next = queryToParams(query);
    if (next.toString() !== searchParams.toString()) setSearchParams(next, { replace: true });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [query]);
  useEffect(() => {
    const fromUrl = queryFromParams(searchParams);
    setQuery((current) => JSON.stringify(current) === JSON.stringify(fromUrl) ? current : fromUrl);
    setSearch(fromUrl.keyword);
    setTagSearch(fromUrl.tag);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams]);
  // 卡片分页尺寸自适应：size = 每行卡片数 × 4 行，避免末行右侧大片空白
  const { ref: gridRef, size: autoSize, cols: gridCols } = useGridPageSize(4);
  useEffect(() => {
    if (autoSize && autoSize !== query.size) setQuery((q) => ({ ...q, size: autoSize, page: 1 }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [autoSize]);
  // 表格档位吸附：卡片网格档（12/16/24/40 等）不得落进表格分页选项
  useEffect(() => {
    if (view === "table" && !TABLE_PAGE_SIZES.includes(query.size)) setQuery((q) => ({ ...q, size: TABLE_PAGE_SIZES[0], page: 1 }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [view]);
  const [form, setForm] = useState<any>();
  const [deleteTarget, setDeleteTarget] = useState<any>();
  const [deleting, setDeleting] = useState(false);
  const { notifyError, notifySuccess, notifyWarning } = useNotification();
  const requestSequence = useRef(0);
  const load = () => {
    // 连续筛选时只接受最后一次响应
    const sequence = ++requestSequence.current;
    setLoadFailed(false);
    notify(
      serverApi.page(query).then((data) => {
        if (sequence !== requestSequence.current) return;
        setRows(data.items);
        setTotal(data.total);
      }),
      () => {},
      (message) => { if (sequence === requestSequence.current) notifyError(message); },
      () => { if (sequence === requestSequence.current) setLoadFailed(true); },
    );
    serverApi.stats({ protocol: query.protocol || undefined, environment: query.environment || undefined, tag: query.tag || undefined, keyword: query.keyword || undefined })
      .then((result) => { if (sequence === requestSequence.current) setStatusCounts(result); })
      .catch(() => { if (sequence === requestSequence.current) setStatusCounts(undefined); });
  };

  useEffect(() => { load(); }, [query]);
  useEffect(() => {
    const timer = window.setTimeout(() => {
      const keyword = search.trim();
      setQuery((current) => current.keyword === keyword ? current : { ...current, keyword, page: 1 });
    }, 250);
    return () => window.clearTimeout(timer);
  }, [search]);
  useEffect(() => {
    const timer = window.setTimeout(() => {
      const tag = tagSearch.trim();
      setQuery((current) => current.tag === tag ? current : { ...current, tag, page: 1 });
    }, 250);
    return () => window.clearTimeout(timer);
  }, [tagSearch]);

  const create = () => setForm({ name: "", description: "", environment: "DEVELOPMENT", tags: [], tagsText: "", protocol: "HTTP", host: "0.0.0.0", port: 8081, tlsEnabled: false, certPem: "", keyPem: "" });
  const save = () => {
    const body = { ...form };
    body.tags = String(body.tagsText || "").split(",").map((tag: string) => tag.trim()).filter(Boolean);
    delete body.tagsText;
    delete body.id;
    delete body.certificateConfigured;
    delete body.status;
    delete body.restartRequired;
    delete body.userId;
    delete body.userName;
    delete body.createdAt;
    if (form.id && !body.certPem) delete body.certPem;
    if (form.id && !body.keyPem) delete body.keyPem;
    if (body.tlsEnabled && !form.certificateConfigured && (!body.certPem || !body.keyPem)) {
      notifyError(t("TLS requires both certificate and key."));
      return Promise.resolve();
    }
    return notify(form.id ? serverApi.update(form.id, body).then(() => undefined) : serverApi.create(body).then(() => undefined), () => {
      setForm(undefined);
      load();
    }, notifyError);
  };
  const lifecycle = (server: Server) => notify(
    server.status === "RUNNING" ? serverApi.stop(server.id) : serverApi.start(server.id),
    load, notifyError,
  );
  const clone = (server: Server) => notify(serverApi.clone(server.id), () => {
    notifySuccess(t("Server cloned."));
    load();
  }, notifyError);
  const exportServer = (server: Server) => notify(serverApi.export(server.id), (config) => {
    downloadJson(`${safeFileName(server.name)}.mockx.json`, config);
    notifySuccess(t("Server exported."));
  }, notifyError);
  const importServer = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    file.text().then((text) => JSON.parse(text)).then((config) =>
      notify(serverApi.import(config), () => {
        notifySuccess(t("Server imported."));
        load();
      }, notifyError),
    ).catch(() => notifyError(t("Invalid server configuration file.")));
  };
  const [menuTarget, setMenuTarget] = useState<any>();
  const actions = (server: Server, compact = false) => {
    const menuItems = <>
      {can("server:detail:update") && canOperate(server) && <MenuItem onClick={() => { setMenuTarget(undefined); setForm({ ...server, tagsText: (server.tags || []).join(", "), certPem: "", keyPem: "" }); }}>
        <Iconify icon="solar:pen-bold" size={18} sx={{ mr: 1.5 }} />{t("Edit")}
      </MenuItem>}
      {can("server:detail:clone") && canOperate(server) && <MenuItem onClick={() => { setMenuTarget(undefined); clone(server); }}>
        <Iconify icon="eva:copy-outline" size={18} sx={{ mr: 1.5 }} />{t("Clone")}
      </MenuItem>}
      {can("server:detail:export") && canOperate(server) && <MenuItem onClick={() => { setMenuTarget(undefined); exportServer(server); }}>
        <Iconify icon="eva:download-outline" size={18} sx={{ mr: 1.5 }} />{t("Export")}
      </MenuItem>}
      {can("server:detail:delete") && canOperate(server) && <MenuItem onClick={() => { setMenuTarget(undefined); setDeleteTarget(server); }} sx={{ color: "error.main" }}>
        <Iconify icon="eva:trash-2-outline" size={18} sx={{ mr: 1.5 }} />{t("Delete")}
      </MenuItem>}
    </>;
    return <Stack direction="row" spacing={0.5} alignItems="center" justifyContent="space-between" width="100%">
      <Box sx={{ minWidth: 0, overflow: "hidden" }}>
        {!compact && isAdmin && server.userName ? (
          <Typography variant="caption" color="text.secondary" noWrap sx={{ display: "block" }}>
            {t("Owner")}: <strong>{server.userName}</strong>
          </Typography>
        ) : (
          <Typography variant="caption" color="text.secondary">
            ID: #{server.id}
          </Typography>
        )}
      </Box>
      <Stack direction="row" spacing={0.5} alignItems="center">
        {/* 「打开详情」语义的行内入口：灰字 600 权重（hover 主色），不用主按钮样式（Account.tsx 同款） */}
        <Button color="inherit" sx={{ minWidth: 0, px: 1, fontWeight: 600 }} onClick={() => nav(`/servers/${server.id}`)}>{t("Configure")}</Button>
        {can(server.status === "RUNNING" ? "server:detail:stop" : "server:detail:start") && canOperate(server) && <Tooltip title={server.status === "RUNNING" ? t("Stop") : t("Start")}>
          <IconButton sx={{ width: 36, height: 36, borderRadius: "50%" }} aria-label={server.status === "RUNNING" ? t("Stop") : t("Start")} color={server.status === "RUNNING" ? "default" : "success"} onClick={() => lifecycle(server)}>
            {server.status === "RUNNING" ? <Iconify icon="eva:power-outline" size={24} /> : <Iconify icon="solar:play-bold" size={24} />}
          </IconButton>
        </Tooltip>}
        {(can("server:detail:update") || can("server:detail:clone") || can("server:detail:export") || can("server:detail:delete")) && canOperate(server) && (
          <IconButton sx={{ width: 36, height: 36, borderRadius: "50%", ...(compact ? { opacity: 0, pointerEvents: "none", "tr:hover &": { opacity: 1, pointerEvents: "auto" }, "@media (hover: none)": { opacity: 1, pointerEvents: "auto" } } : {}) /* 空间恒预留（批 A 同款）：display 切换会挤动配置/启动 */ }} aria-label={t("More")} aria-haspopup="menu" onClick={(event) => setMenuTarget({ server, anchor: event.currentTarget })}>
            <Iconify icon="eva:more-vertical-fill" size={24} />
          </IconButton>
        )}
      </Stack>
      <Popover open={Boolean(menuTarget && menuTarget.server?.id === server.id)} anchorEl={menuTarget?.anchor} onClose={() => setMenuTarget(undefined)}
        anchorOrigin={{ vertical: "bottom", horizontal: "right" }} transformOrigin={{ vertical: "top", horizontal: "right" }}>
        <MenuList disablePadding sx={{ p: 0.75, gap: 0.5, display: "flex", flexDirection: "column", [`& .${menuItemClasses.root}`]: { px: 1.5, gap: 1.5, borderRadius: 0.75 } }}>
          {menuTarget?.server?.id === server.id ? menuItems : null}
        </MenuList>
      </Popover>
    </Stack>;
  };

  const statusTabs: FilterTabItem[] = [
    { value: "", label: t("All"), count: statusCounts ? Object.values(statusCounts).reduce((sum, n) => sum + n, 0) : undefined, tone: "default" },
    ...serverStatuses.map((serverStatus) => ({ value: serverStatus, label: t(SERVER_STATUS_LABEL_KEYS[serverStatus] ?? serverStatus), count: statusCounts ? (statusCounts?.[serverStatus] ?? 0) : undefined, tone: STATUS_TONES[serverStatus] ?? "neutral" })),
  ];
  const statusTabsNode = <FilterTabs value={query.status} onChange={(next) => setQuery({ ...query, status: next, page: 1 })} items={statusTabs} sx={{ mb: 1.5 }} />;
  const copyProbe = (server: Server) => navigator.clipboard.writeText(probeAddress(server)).then(() => notifySuccess(t("Copied"))).catch(() => notifyError(t("Unable to copy.")));

  const toolbar = (
      <Paper variant="outlined" className="server-toolbar">
        <TextField
          placeholder={t("Search servers")}
          value={search}
          onChange={(event) => setSearch(event.target.value)}
          className="toolbar-search"
          slotProps={{
            input: { startAdornment: (
              <InputAdornment position="start"><Iconify icon="eva:search-outline" size={20} sx={{ color: "text.disabled" }} /></InputAdornment>
            ) },
            htmlInput: { "aria-label": t("Search servers") },
          }}
        />
        <TextField select className="toolbar-select" label={t("Protocol")} value={query.protocol} onChange={(event) => setQuery({ ...query, protocol: event.target.value, page: 1 })}>
          <MenuItem value="">{t("All protocols")}</MenuItem>{protocols.map((protocol) => <MenuItem value={protocol} key={protocol}>{protocol}</MenuItem>)}
        </TextField>
        <TextField select className="toolbar-select" label={t("Environment")} value={query.environment} onChange={(event) => setQuery({ ...query, environment: event.target.value, page: 1 })}>
          <MenuItem value="">{t("All environments")}</MenuItem>{environments.map((environment) => <MenuItem value={environment} key={environment}>{t(environment)}</MenuItem>)}
        </TextField>
        <TextField className="toolbar-select" label={t("Filter by tag")} value={tagSearch} onChange={(event) => setTagSearch(event.target.value)} />

        <ToggleButtonGroup className="toolbar-view" exclusive size="small" value={view} onChange={(_, next) => {
          if (!next) return;
          setView(next);
          localStorage.setItem("mockx_server_view", next);
          // 表格的条数档位与卡片网格不同：切回卡片时恢复「列数 × 4 行」，避免半行
          setQuery((current) => ({
            ...current,
            page: 1,
            size: next === "cards" && autoSize ? autoSize : current.size,
          }));
        }}>
          <ToggleButton value="cards" aria-label={t("Card view")}><Iconify icon="eva:grid-outline" size={24} /></ToggleButton>
          <ToggleButton value="table" aria-label={t("Table view")}><Iconify icon="eva:list-outline" size={24} /></ToggleButton>
        </ToggleButtonGroup>
      </Paper>
  );

  return <Page title={t("Servers")} breadcrumbs={[{ name: t("Dashboard"), href: "/dashboard" }, { name: t("Servers"), href: "/servers" }, { name: t("List") }]} action={<Stack direction="row" spacing={1}>
    {can("server:list:import") && canWrite && <Button component="label" variant="outlined" startIcon={<Iconify icon="eva:upload-outline" size={20} />}>
      {t("Import")}<input hidden type="file" accept="application/json,.json" onChange={importServer} />
    </Button>}
    {can("server:list:create") && canWrite && <Button variant="contained" color="inherit" startIcon={<Iconify icon="eva:plus-outline" size={20} />} onClick={create}>{t("New server")}</Button>}
  </Stack>}>
    {view !== "table" && <>{statusTabsNode}{toolbar}</>}


    {rows === undefined && !loadFailed ? (view === "table"
      ? <Paper variant="outlined" className="list-card"><ListSkeleton rows={6} /></Paper>
      : <CardGridSkeleton />)
      : rows === undefined && loadFailed ? <LoadError title={t("Servers")} onRetry={load} />
      : !rows?.length && view !== "table" ? <Paper variant="outlined" className="server-empty" sx={{ borderRadius: 2 }}>
      <EmptyContent
        title={query.keyword || query.protocol || query.status || query.environment || query.tag ? t("No servers match these filters.") : t("Create your first mock server")}
        description={query.keyword || query.protocol || query.status || query.environment || query.tag ? t("Try clearing search or filters.") : t("Choose a protocol, define endpoints, and start sending traffic.")}
        action={!query.keyword && !query.protocol && !query.status && !query.environment && !query.tag && can("server:list:create") && canWrite && (
          <Button variant="contained" color="inherit" startIcon={<Iconify icon="eva:plus-outline" size={20} />} onClick={create}>{t("New server")}</Button>
        )}
      />
    </Paper> : view === "cards" ? <Box className="server-grid" ref={gridRef}>
      {(rows || []).map((server) => {
        const ProtoIcon = PROTOCOL_ICONS[server.protocol] || "eva:share-outline";
        const protoColor = PROTOCOL_COLORS[server.protocol] || "primary";
        return (
          <Paper variant="outlined" className="server-card" key={server.id}>
            <Stack direction="row" spacing={2} alignItems="flex-start">
              <Box
                sx={(theme) => ({
                  width: 44,
                  height: 44,
                  borderRadius: 1.5,
                  display: "flex",
                  alignItems: "center",
                  justifyContent: "center",
                  flexShrink: 0,
                  bgcolor: varAlpha(theme.palette[protoColor].main, 0.12),
                  color: theme.palette[protoColor].main,
                })}
              >
                <Iconify icon={ProtoIcon} size={24} />
              </Box>
              <Box minWidth={0} flexGrow={1}>
                <Typography variant="subtitle2" noWrap>{server.name}</Typography>
                <Stack direction="row" spacing={0.75} mt={0.5} flexWrap="wrap">
                  <Chip size="small" label={server.protocol} />
                  <Chip size="small" variant="outlined" label={t(server.environment || "DEVELOPMENT")} />
                  {server.tlsEnabled && <Chip size="small" variant="outlined" label="TLS" />}
                </Stack>
              </Box>
              {status(server.status, t)}
            </Stack>
            <Box className="server-address"><Typography variant="caption" color="text.secondary">{t("Connection")}</Typography><Stack direction="row" alignItems="center" justifyContent="space-between" spacing={1}><Box component="code" sx={{ minWidth: 0, overflow: "hidden", textOverflow: "ellipsis" }}>{server.host}:{server.port}</Box><Tooltip title={t("Copy")}><IconButton size="small" aria-label={t("Copy")} onClick={() => copyProbe(server)} sx={{ width: 26, height: 26 }}><Iconify icon="eva:copy-outline" size={18} /></IconButton></Tooltip></Stack></Box>
            {server.description && <Typography variant="body2" color="text.secondary" className="server-description">{server.description}</Typography>}
            {!!server.tags?.length && <Stack direction="row" spacing={0.5} flexWrap="wrap">{server.tags.map((tag: string) => <Chip key={tag} size="small" label={tag} />)}</Stack>}
            <Box className="server-card-actions">{actions(server)}</Box>
          </Paper>
        );
      })}
    </Box> : <Paper variant="outlined" className="list-card">
      <div className="list-card-toolbar">{statusTabsNode}{toolbar}</div>
      <FilterFeedback
        count={total}
        filters={[
          ...(query.protocol ? [{ label: `${t("Protocol")}: ${query.protocol}`, onDelete: () => setQuery({ ...query, protocol: "", page: 1 }) }] : []),
          ...(query.status ? [{ label: `${t("Status")}: ${t(SERVER_STATUS_LABEL_KEYS[query.status] ?? query.status)}`, onDelete: () => setQuery({ ...query, status: "", page: 1 }) }] : []),
          ...(query.environment ? [{ label: `${t("Environment")}: ${query.environment}`, onDelete: () => setQuery({ ...query, environment: "", page: 1 }) }] : []),
          ...(query.tag ? [{ label: `${t("Tags")}: ${query.tag}`, onDelete: () => setQuery({ ...query, tag: "", page: 1 }) }] : []),
          ...(query.keyword ? [{ label: `${t("Search")}: ${query.keyword}`, onDelete: () => setQuery({ ...query, keyword: "", page: 1 }) }] : []),
        ]}
        onClear={() => setQuery({ page: 1, size: query.size, protocol: "", status: "", environment: "", tag: "", keyword: "" })}
      />
      <TableContainer className="embedded-table-wrap"><Table size={dense ? "small" : "medium"}><TableHeadSortable
      order={sort.order}
      orderBy={sort.orderBy}
      onSort={handleSort}
      headCells={[
        { id: "name", label: t("Name") },
        { id: "environment", label: t("Environment") },
        { id: "protocol", label: t("Protocol") },
        { id: "address", label: t("Address") },
        { id: "tags", label: t("Tags") },
        { id: "status", label: t("Status") },
        ...(isAdmin ? [{ id: "userName", label: t("Owner") }] : []),
        { id: "actions", label: t("Actions"), align: "right", sortable: false },
      ]}
    /><TableBody>
      {!rows?.length && <EmptyRow columns={isAdmin ? 8 : 7} message={t("No servers match these filters.")} />}
      {sortedRows.map((server) => <TableRow key={server.id}><TableCell><Typography fontWeight={600} noWrap sx={{ maxWidth: 240 }}>{server.name}</Typography>{server.description && <Typography variant="caption" color="text.secondary" noWrap sx={{ maxWidth: 240 }}>{server.description}</Typography>}</TableCell><TableCell>{t(server.environment || "DEVELOPMENT")}</TableCell><TableCell><Chip size="small" label={server.protocol} /></TableCell><TableCell><Stack direction="row" spacing={0.5} useFlexGap alignItems="center"><Typography variant="body2" noWrap sx={{ minWidth: 0, maxWidth: 180 }}>{server.host}:{server.port}{server.tlsEnabled ? " TLS" : ""}</Typography><Tooltip title={t("Copy")}><IconButton size="small" aria-label={t("Copy")} onClick={() => copyProbe(server)} sx={{ width: 26, height: 26 }}><Iconify icon="eva:copy-outline" size={18} /></IconButton></Tooltip></Stack></TableCell><TableCell><Typography variant="body2" noWrap sx={{ maxWidth: 120 }}>{server.tags?.join(", ") || "-"}</Typography></TableCell><TableCell>{status(server.status, t)}</TableCell>{isAdmin && <TableCell><Typography variant="body2" noWrap sx={{ maxWidth: 120 }}>{server.userName}</Typography></TableCell>}<TableCell align="right">{actions(server, true)}</TableCell></TableRow>)}
    </TableBody></Table></TableContainer>
      <PaginationFooter total={total} page={query.page} size={query.size} onChange={(page, size) => setQuery({ ...query, page, size })} />
    </Paper>}
    {view !== "table" && <PaginationFooter total={total} page={query.page} size={query.size} columns={gridCols}
      onChange={(page, size) => setQuery({ ...query, page, size })} />}
    <ServerDialog form={form} setForm={setForm} onSave={save} />
    <ConfirmDialog open={Boolean(deleteTarget)} destructive pending={deleting} title={t("Delete server")} confirmLabel={t("Delete")} onClose={() => setDeleteTarget(undefined)} onConfirm={() => {
      if (!deleteTarget) return;
      setDeleting(true);
      notify(serverApi.remove(deleteTarget.id), () => { setDeleteTarget(undefined); load(); }, notifyError).finally(() => setDeleting(false));
    }}>{t("Delete {name} and its endpoints?", { name: deleteTarget?.name })}</ConfirmDialog>
  </Page>;
}

type ServerFormValue = Partial<Omit<Server, "environment" | "protocol">> & {
  environment?: string; protocol?: string; port?: number | string; certPem?: string; keyPem?: string; tagsText?: string;
};
type ServerDialogProps = {
  form: ServerFormValue | undefined;
  setForm: (value: ServerFormValue | undefined) => void;
  onSave: () => unknown;
};

function ServerDialog({ form, setForm, onSave }: ServerDialogProps) {
  const { t } = useI18n();
  // 枚举取值来自后端字典（唯一来源，缓存共享同一请求）
  const protocols = useDictValues("protocol");
  const environments = useDictValues("server_environment");
  const [saving, setSaving] = useState(false);
  // 必填红字：host 在字段被触碰后未填才标红；port 一旦非法立即标红（初值恒合法，标红必然源于用户输入）
  const [hostTouched, setHostTouched] = useState(false);
  const dialogOpen = Boolean(form);
  const wasOpen = useRef(false);
  useEffect(() => {
    if (dialogOpen && !wasOpen.current) setHostTouched(false);
    wasOpen.current = dialogOpen;
  }, [dialogOpen]);
  if (!form) return null;
  const port = Number(form.port);
  const portValid = Number.isInteger(port) && port >= 1 && port <= 65535;
  const hostMissing = hostTouched && !String(form.host || "").trim();
  const tlsReady = !form.tlsEnabled || form.certificateConfigured || (Boolean(form.certPem) && Boolean(form.keyPem));
  // 标签三口径：API 限 32 个 / 单个 64 字符，前端同口径禁用保存（双层守卫）
  const tags = String(form.tagsText || "").split(",").map((tag) => tag.trim()).filter(Boolean);
  const tagTooLong = tags.some((tag) => tag.length > 64);
  const tooManyTags = tags.length > 32;
  const canSave = Boolean(form.name?.trim()) && Boolean(String(form.host || "").trim()) && portValid && tlsReady && !tagTooLong && !tooManyTags;
  const field = (key: keyof ServerFormValue, label: string, props: Record<string, unknown> = {}) => {
    const { number, ...inputProps } = props;
    return <TextField label={label} value={form[key] ?? ""} onChange={(event) => setForm({ ...form, [key]: number ? Number(event.target.value) : event.target.value })} fullWidth {...inputProps} />;
  };
  return <Dialog open onClose={saving ? undefined : () => setForm(undefined)} fullWidth maxWidth="sm">
    <DialogTitle>{form.id ? t("Edit server") : t("New server")}</DialogTitle><DialogContent><Stack spacing={2} mt={1}>
      {field("name", t("Name"), { inputProps: { maxLength: 128 } })}
      {/* 语义配对双列：短字段成行，避免单列拉长（表单宽度分档见 HLD §6.1） */}
      <Box sx={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 2 }}>
        <FormControl><InputLabel>{t("Environment")}</InputLabel><Select label={t("Environment")} value={form.environment || "DEVELOPMENT"} onChange={(event) => setForm({ ...form, environment: event.target.value })}>{environments.map((environment) => <MenuItem value={environment} key={environment}>{t(environment)}</MenuItem>)}</Select></FormControl>
        <FormControl><InputLabel>{t("Protocol")}</InputLabel><Select label={t("Protocol")} value={form.protocol} onChange={(event) => setForm({ ...form, protocol: event.target.value, port: !form.id && event.target.value === "SMPP" ? 2775 : !form.id && event.target.value === "LDAP" ? 389 : !form.id && event.target.value === "RADIUS" ? 1812 : form.port })}>{protocols.map((protocol) => <MenuItem value={protocol} key={protocol}>{protocol}</MenuItem>)}</Select></FormControl>
      </Box>
      <Box sx={{ display: "grid", gridTemplateColumns: "2fr 1fr", gap: 2 }}>
        {field("host", t("Host"), { onBlur: () => setHostTouched(true), error: hostMissing, helperText: hostMissing ? t("Host is required.") : undefined, inputProps: { maxLength: 255 } })}
        {field("port", t("Port"), { type: "number", number: true, error: !portValid, helperText: portValid ? undefined : t("Port must be an integer between 1 and 65535.") })}
      </Box>
      <TextField label={t("Tags (comma-separated)")} value={form.tagsText || ""} onChange={(event) => setForm({ ...form, tagsText: event.target.value })} fullWidth
        error={tagTooLong || tooManyTags} helperText={tagTooLong ? t("Each tag must be at most 64 characters.") : tooManyTags ? t("At most 32 tags are allowed.") : undefined} />
      {field("description", t("Description"), { multiline: true, minRows: 2, inputProps: { maxLength: 2000 } })}
      <FormControlLabel sx={{ ml: 0 }} control={<Switch checked={form.tlsEnabled} onChange={(event) => setForm({ ...form, tlsEnabled: event.target.checked })} />} label={t("Enable TLS")} />
      {form.tlsEnabled && <Stack spacing={2}>{field("certPem", t("Certificate PEM"), { multiline: true, minRows: 3 })}{field("keyPem", t("Private key PEM"), { multiline: true, minRows: 3 })}</Stack>}
      {form.id && form.status === "RUNNING" && <Typography variant="body2" color="warning.main">{t("Connection changes restart the running server automatically, including CoAP listeners.")}</Typography>}
    </Stack></DialogContent><DialogActions className="dialog-actions"><Button disabled={saving} onClick={() => setForm(undefined)}>{t("Cancel")}</Button><Button variant="contained" disabled={saving || !canSave} onClick={() => { setSaving(true); Promise.resolve(onSave()).catch(() => {}).finally(() => setSaving(false)); }}>{saving ? t("Saving...") : t("Save")}</Button></DialogActions>
  </Dialog>;
}

const safeFileName = (name: string) => name.replace(/[^a-z0-9._-]+/gi, "-").replace(/^-|-$/g, "") || "server";
const downloadJson = (name: string, value: unknown) => {
  const url = URL.createObjectURL(new Blob([JSON.stringify(value, null, 2)], { type: "application/json" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = name;
  link.click();
  URL.revokeObjectURL(url);
};