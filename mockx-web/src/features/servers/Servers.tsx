import {
  Add, ContentCopy, DeleteOutline, DownloadOutlined, EditOutlined, GridView, MoreVertOutlined,
  KeyboardArrowDown, PlayArrow, PowerSettingsNew, SearchOutlined, TableRowsOutlined, UploadFile,
} from "@mui/icons-material";
import {
  Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, FormControl,
  FormControlLabel, IconButton, InputAdornment, InputLabel, Menu, MenuList, MenuItem, menuItemClasses, Paper, Popover, Select, Stack, Switch,
  Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField,
  ToggleButton, ToggleButtonGroup, Tooltip, Typography,
} from "@mui/material";
import { ChangeEvent, useEffect, useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { useGridPageSize } from "../../shared/useGridPageSize";
import { usePageTitle } from "../../shared/usePageTitle";
import { serverApi, Server } from "../../api";
import { useAuth } from "../../auth";
import { useI18n } from "../../i18n";
import { ConfirmDialog } from "../../shared/components/ConfirmDialog";
import { EmptyRow, LoadError, notify, Page, status } from "../../shared/components/Page";
import { CardGridSkeleton, ListSkeleton } from "../../shared/components/ListSkeleton";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { useNotification } from "../../shared/components/Notification";
import { useDictValues } from "../../shared/useDictValues";

type ViewMode = "cards" | "table";

/** 服务器状态取值：后端枚举（status.server_status.*）在前端 i18n 中的文案键 */
const SERVER_STATUS_LABEL_KEYS: Record<string, string> = {
  RUNNING: "Running",
  STARTING: "Starting",
  STOPPED: "Stopped",
  ERROR: "Error",
};

/** 列表查询条件（筛选/页码/排序同步进 URL，刷新与回退不丢；只含非敏感筛选） */
interface ServerQuery {
  page: number; size: number; protocol: string; status: string;
  environment: string; tag: string; keyword: string; sort: string; direction: string;
}
const DEFAULT_QUERY: ServerQuery = { page: 1, size: 12, protocol: "", status: "", environment: "", tag: "", keyword: "", sort: "createdAt", direction: "desc" };
const SORT_FIELDS = ["createdAt", "name", "status"] as const;

const queryFromParams = (params: URLSearchParams): ServerQuery => {
  const num = (key: string, fallback: number) => {
    const value = Number(params.get(key));
    return Number.isInteger(value) && value > 0 ? value : fallback;
  };
  const sort = params.get("sort");
  const direction = params.get("direction");
  return {
    ...DEFAULT_QUERY,
    page: num("page", 1),
    size: num("size", DEFAULT_QUERY.size),
    protocol: params.get("protocol") || "",
    status: params.get("status") || "",
    environment: params.get("environment") || "",
    tag: params.get("tag") || "",
    keyword: params.get("keyword") || "",
    sort: sort && (SORT_FIELDS as readonly string[]).includes(sort) ? sort : DEFAULT_QUERY.sort,
    direction: direction === "asc" ? "asc" : "desc",
  };
};

const queryToParams = (query: ServerQuery): URLSearchParams => {
  const params = new URLSearchParams();
  const sortIsDefault = query.sort === DEFAULT_QUERY.sort && query.direction === DEFAULT_QUERY.direction;
  const entries: [string, string | number][] = [
    ["page", query.page],
    ["size", query.size],
    ["protocol", query.protocol],
    ["status", query.status],
    ["environment", query.environment],
    ["tag", query.tag],
    ["keyword", query.keyword],
    ["sort", sortIsDefault ? "" : query.sort],
    ["direction", sortIsDefault ? "" : query.direction],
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
  const [search, setSearch] = useState(() => queryFromParams(searchParams).keyword);
  const [tagSearch, setTagSearch] = useState(() => queryFromParams(searchParams).tag);
  const [view, setView] = useState<ViewMode>(() => localStorage.getItem("mockx_server_view") === "table" ? "table" : "cards");
  const [query, setQuery] = useState<ServerQuery>(() => queryFromParams(searchParams));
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
        <EditOutlined sx={{ fontSize: 18, mr: 1.5 }} />{t("Edit")}
      </MenuItem>}
      {can("server:detail:clone") && canOperate(server) && <MenuItem onClick={() => { setMenuTarget(undefined); clone(server); }}>
        <ContentCopy sx={{ fontSize: 18, mr: 1.5 }} />{t("Clone")}
      </MenuItem>}
      {can("server:detail:export") && canOperate(server) && <MenuItem onClick={() => { setMenuTarget(undefined); exportServer(server); }}>
        <DownloadOutlined sx={{ fontSize: 18, mr: 1.5 }} />{t("Export")}
      </MenuItem>}
      {can("server:detail:delete") && canOperate(server) && <MenuItem onClick={() => { setMenuTarget(undefined); setDeleteTarget(server); }} sx={{ color: "error.main" }}>
        <DeleteOutline sx={{ fontSize: 18, mr: 1.5 }} />{t("Delete")}
      </MenuItem>}
    </>;
    return <Stack direction="row" spacing={0.5} alignItems="center" flexWrap="wrap">
      {/* 「打开详情」语义的行内入口：灰字 600 权重（hover 主色），不用主按钮样式（Account.tsx 同款） */}
      <Button size="small" color="inherit" sx={{ minWidth: 0, px: 1, fontWeight: 600 }} onClick={() => nav(`/servers/${server.id}`)}>{t("Configure")}</Button>
      {can(server.status === "RUNNING" ? "server:detail:stop" : "server:detail:start") && canOperate(server) && <Tooltip title={server.status === "RUNNING" ? t("Stop") : t("Start")}>
        <IconButton size="small" aria-label={server.status === "RUNNING" ? t("Stop") : t("Start")} color={server.status === "RUNNING" ? "default" : "success"} onClick={() => lifecycle(server)}>
          {server.status === "RUNNING" ? <PowerSettingsNew /> : <PlayArrow />}
        </IconButton>
      </Tooltip>}
      {(can("server:detail:update") || can("server:detail:clone") || can("server:detail:export") || can("server:detail:delete")) && canOperate(server) && (
        <IconButton size="small" aria-label={t("More")} aria-haspopup="menu" onClick={(event) => setMenuTarget({ server, anchor: event.currentTarget })}>
          <MoreVertOutlined />
        </IconButton>
      )}
      {!compact && isAdmin && server.userName && <Typography variant="caption" color="text.secondary">{t("Owner")}: {server.userName}</Typography>}
      <Popover open={Boolean(menuTarget && menuTarget.server?.id === server.id)} anchorEl={menuTarget?.anchor} onClose={() => setMenuTarget(undefined)}
        anchorOrigin={{ vertical: "bottom", horizontal: "right" }} transformOrigin={{ vertical: "top", horizontal: "right" }}>
        <MenuList disablePadding sx={{ p: 0.75, gap: 0.5, display: "flex", flexDirection: "column", [`& .${menuItemClasses.root}`]: { px: 1.5, gap: 1.5, borderRadius: 0.75 } }}>
          {menuTarget?.server?.id === server.id ? menuItems : null}
        </MenuList>
      </Popover>
    </Stack>;
  };

  const toolbar = (
      <Paper variant="outlined" className="server-toolbar">
        <TextField
          size="small"
          placeholder={t("Search servers")}
          value={search}
          onChange={(event) => setSearch(event.target.value)}
          className="toolbar-search"
          slotProps={{
            input: { startAdornment: (
              <InputAdornment position="start"><SearchOutlined sx={{ color: "text.disabled", fontSize: 20 }} /></InputAdornment>
            ) },
            htmlInput: { "aria-label": t("Search servers") },
          }}
        />
        <TextField select size="small" className="toolbar-select" label={t("Protocol")} value={query.protocol} onChange={(event) => setQuery({ ...query, protocol: event.target.value, page: 1 })}>
          <MenuItem value="">{t("All protocols")}</MenuItem>{protocols.map((protocol) => <MenuItem value={protocol} key={protocol}>{protocol}</MenuItem>)}
        </TextField>
        <TextField select size="small" className="toolbar-select" label={t("Status")} value={query.status} onChange={(event) => setQuery({ ...query, status: event.target.value, page: 1 })}>
          <MenuItem value="">{t("All states")}</MenuItem>{serverStatuses.map((serverStatus) => <MenuItem value={serverStatus} key={serverStatus}>{t(SERVER_STATUS_LABEL_KEYS[serverStatus] ?? serverStatus)}</MenuItem>)}
        </TextField>
        <TextField select size="small" className="toolbar-select" label={t("Environment")} value={query.environment} onChange={(event) => setQuery({ ...query, environment: event.target.value, page: 1 })}>
          <MenuItem value="">{t("All environments")}</MenuItem>{environments.map((environment) => <MenuItem value={environment} key={environment}>{t(environment)}</MenuItem>)}
        </TextField>
        <TextField size="small" className="toolbar-select" label={t("Filter by tag")} value={tagSearch} onChange={(event) => setTagSearch(event.target.value)} />
        <ServerSortButton
          value={`${query.sort}:${query.direction}`}
          onChange={(next) => {
            const [sort, direction] = next.split(":");
            setQuery({ ...query, sort, direction, page: 1 });
          }}
        />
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
          <ToggleButton value="cards" aria-label={t("Card view")}><GridView /></ToggleButton>
          <ToggleButton value="table" aria-label={t("Table view")}><TableRowsOutlined /></ToggleButton>
        </ToggleButtonGroup>
      </Paper>
  );

  return <Page title={t("Servers")} action={<Stack direction="row" spacing={1}>
    {can("server:list:import") && canWrite && <Button component="label" variant="outlined" startIcon={<UploadFile />}>
      {t("Import")}<input hidden type="file" accept="application/json,.json" onChange={importServer} />
    </Button>}
    {can("server:list:create") && canWrite && <Button variant="contained" color="inherit" startIcon={<Add />} onClick={create}>{t("New server")}</Button>}
  </Stack>}>
    {view !== "table" && toolbar}


    {rows === undefined && !loadFailed ? (view === "table"
      ? <Paper variant="outlined" className="list-card"><ListSkeleton rows={6} /></Paper>
      : <CardGridSkeleton />)
      : rows === undefined && loadFailed ? <LoadError title={t("Servers")} onRetry={load} />
      : !rows?.length ? <Paper variant="outlined" className="server-empty">
      <Typography variant="h6">{query.keyword || query.protocol || query.status || query.environment || query.tag ? t("No servers match these filters.") : t("Create your first mock server")}</Typography>
      <Typography color="text.secondary">{query.keyword || query.protocol || query.status || query.environment || query.tag ? t("Try clearing search or filters.") : t("Choose a protocol, define endpoints, and start sending traffic.")}</Typography>
      {!query.keyword && !query.protocol && !query.status && !query.environment && !query.tag && can("server:list:create") && canWrite && <Button variant="contained" color="inherit" startIcon={<Add />} onClick={create}>{t("New server")}</Button>}
    </Paper> : view === "cards" ? <Box className="server-grid" ref={gridRef}>
      {(rows || []).map((server) => <Paper variant="outlined" className="server-card" key={server.id}>
        <Stack direction="row" justifyContent="space-between" alignItems="flex-start" spacing={2}>
          <Box minWidth={0}><Typography variant="h6" noWrap>{server.name}</Typography><Stack direction="row" spacing={0.75} mt={0.75} flexWrap="wrap"><Chip size="small" label={server.protocol} /><Chip size="small" variant="outlined" label={t(server.environment || "DEVELOPMENT")} />{server.tlsEnabled && <Chip size="small" variant="outlined" label="TLS" />}</Stack></Box>
          {status(server.status, t)}
        </Stack>
        <Box className="server-address"><Typography variant="caption" color="text.secondary">{t("Connection")}</Typography><code>{server.host}:{server.port}</code></Box>
        {server.description && <Typography variant="body2" color="text.secondary" className="server-description">{server.description}</Typography>}
        {!!server.tags?.length && <Stack direction="row" spacing={0.5} flexWrap="wrap">{server.tags.map((tag: string) => <Chip key={tag} size="small" label={tag} />)}</Stack>}
        <Box className="server-card-actions">{actions(server)}</Box>
      </Paper>)}
    </Box> : <Paper variant="outlined" className="list-card">
      <div className="list-card-toolbar">{toolbar}</div>
      <TableContainer className="embedded-table-wrap"><Table><TableHead><TableRow>
      {[t("Name"), t("Environment"), t("Protocol"), t("Address"), t("Tags"), t("Status"), ...(isAdmin ? [t("Owner")] : []), t("Actions")].map((label) => <TableCell key={label}>{label}</TableCell>)}
    </TableRow></TableHead><TableBody>
      {!rows?.length && <EmptyRow columns={isAdmin ? 8 : 7} message={t("No servers match these filters.")} />}
      {(rows || []).map((server) => <TableRow key={server.id}><TableCell><Typography fontWeight={600}>{server.name}</Typography>{server.description && <Typography variant="caption" color="text.secondary">{server.description}</Typography>}</TableCell><TableCell>{t(server.environment || "DEVELOPMENT")}</TableCell><TableCell><Chip size="small" label={server.protocol} /></TableCell><TableCell>{server.host}:{server.port}{server.tlsEnabled ? " TLS" : ""}</TableCell><TableCell>{server.tags?.join(", ") || "-"}</TableCell><TableCell>{status(server.status, t)}</TableCell>{isAdmin && <TableCell>{server.userName}</TableCell>}<TableCell>{actions(server, true)}</TableCell></TableRow>)}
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
  const canSave = Boolean(form.name?.trim()) && Boolean(String(form.host || "").trim()) && portValid && tlsReady;
  const field = (key: keyof ServerFormValue, label: string, props: Record<string, unknown> = {}) => {
    const { number, ...inputProps } = props;
    return <TextField label={label} value={form[key] ?? ""} onChange={(event) => setForm({ ...form, [key]: number ? Number(event.target.value) : event.target.value })} fullWidth {...inputProps} />;
  };
  return <Dialog open onClose={saving ? undefined : () => setForm(undefined)} fullWidth maxWidth="sm">
    <DialogTitle>{form.id ? t("Edit server") : t("New server")}</DialogTitle><DialogContent><Stack spacing={2} mt={1}>
      {field("name", t("Name"))}
      {/* 语义配对双列：短字段成行，避免单列拉长（表单宽度分档见 HLD §6.1） */}
      <Box sx={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 2 }}>
        <FormControl><InputLabel>{t("Environment")}</InputLabel><Select label={t("Environment")} value={form.environment || "DEVELOPMENT"} onChange={(event) => setForm({ ...form, environment: event.target.value })}>{environments.map((environment) => <MenuItem value={environment} key={environment}>{t(environment)}</MenuItem>)}</Select></FormControl>
        <FormControl><InputLabel>{t("Protocol")}</InputLabel><Select label={t("Protocol")} value={form.protocol} onChange={(event) => setForm({ ...form, protocol: event.target.value, port: !form.id && event.target.value === "SMPP" ? 2775 : !form.id && event.target.value === "LDAP" ? 389 : !form.id && event.target.value === "RADIUS" ? 1812 : form.port })}>{protocols.map((protocol) => <MenuItem value={protocol} key={protocol}>{protocol}</MenuItem>)}</Select></FormControl>
      </Box>
      <Box sx={{ display: "grid", gridTemplateColumns: "2fr 1fr", gap: 2 }}>
        {field("host", t("Host"), { onBlur: () => setHostTouched(true), error: hostMissing, helperText: hostMissing ? t("Host is required.") : undefined })}
        {field("port", t("Port"), { type: "number", number: true, error: !portValid, helperText: portValid ? undefined : t("Port must be an integer between 1 and 65535.") })}
      </Box>
      <TextField label={t("Tags (comma-separated)")} value={form.tagsText || ""} onChange={(event) => setForm({ ...form, tagsText: event.target.value })} fullWidth />
      {field("description", t("Description"), { multiline: true, minRows: 2 })}
      <FormControlLabel control={<Switch checked={form.tlsEnabled} onChange={(event) => setForm({ ...form, tlsEnabled: event.target.checked })} />} label={t("TLS enabled")} />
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


/** 排序按钮（minimal ProductSort 模式）：「排序: 最新优先 ▾」文字按钮 + Popover 菜单。 */
function ServerSortButton({ value, onChange }: { value: string; onChange: (next: string) => void }) {
  const { t } = useI18n();
  const [anchorEl, setAnchorEl] = useState<HTMLButtonElement | null>(null);
  const options = [
    { value: "createdAt:desc", label: t("Newest first") },
    { value: "createdAt:asc", label: t("Oldest first") },
    { value: "name:asc", label: t("Name A-Z") },
    { value: "name:desc", label: t("Name Z-A") },
    { value: "status:asc", label: t("Status") },
  ];
  const current = options.find((option) => option.value === value);
  return (
    <>
      <Button
        disableRipple
        color="inherit"
        className="toolbar-sort"
        onClick={(event) => setAnchorEl(event.currentTarget)}
        endIcon={<KeyboardArrowDown sx={{ fontSize: 18 }} />}
        aria-label={t("Sort")}
      >
        {t("Sort by")}:&nbsp;
        <Typography component="span" variant="body2" sx={{ color: "text.secondary" }}>
          {current?.label || ""}
        </Typography>
      </Button>
      <Popover open={!!anchorEl} anchorEl={anchorEl} onClose={() => setAnchorEl(null)}
        anchorOrigin={{ vertical: "bottom", horizontal: "left" }}
        transformOrigin={{ vertical: "top", horizontal: "left" }}>
        <MenuList sx={{ [`& .${menuItemClasses.root}`]: { px: 1.5, borderRadius: 0.75, fontSize: 14 } }}>
          {options.map((option) => (
            <MenuItem
              key={option.value}
              selected={option.value === value}
              onClick={() => { onChange(option.value); setAnchorEl(null); }}
            >
              {option.label}
            </MenuItem>
          ))}
        </MenuList>
      </Popover>
    </>
  );
}
