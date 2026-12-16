import {
  Avatar, Box, Button, Chip, Divider, Drawer, IconButton, InputAdornment, MenuItem, Paper,
  Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography,
} from "@mui/material";
import { Iconify } from "../../components/iconify";
import { useRequestSequence } from "../../shared/hooks/useRequestSequence";
import { useEffect, useMemo, useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { AuditLog, auditApi } from "../../api";
import { useI18n } from "../../i18n";
import { usePageTitle } from "../../shared/usePageTitle";
import { dateTime, notify, Page, EmptyRow, shortDateTime } from "../../shared/components/Page";
import { useGlobalDense } from "../../shared/useGlobalDense";
import { ListSkeleton } from "../../shared/components/ListSkeleton";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { TableHeadSortable } from "../../shared/components/table/TableHeadSortable";
import { FilterFeedback } from "../../shared/components/table/FilterFeedback";
import { applySort, getComparator } from "../../shared/components/table/table-utils";
import { useNotification } from "../../shared/components/Notification";
import { useDictValues } from "../../shared/useDictValues";
import { JsonViewer } from "../../shared/components/JsonViewer";

const DEFAULT_AUDIT_QUERY = { page: 1, size: 20, action: "", resourceType: "", keyword: "" };
type AuditQuery = typeof DEFAULT_AUDIT_QUERY;

/** 查询条件回读自 URL：刷新/分享/浏览器回退都不丢（只含非敏感筛选项）。 */
const auditQueryFromParams = (params: URLSearchParams): AuditQuery => {
  const num = (key: string, fallback: number) => {
    const value = Number(params.get(key));
    return Number.isInteger(value) && value > 0 ? value : fallback;
  };
  const action = params.get("action") || "";
  const resourceType = params.get("resourceType") || "";
  return {
    page: num("page", DEFAULT_AUDIT_QUERY.page),
    size: num("size", DEFAULT_AUDIT_QUERY.size),
    action,
    resourceType,
    keyword: params.get("keyword") || "",
  };
};

const auditQueryToParams = (query: AuditQuery): URLSearchParams => {
  const params = new URLSearchParams();
  if (query.page !== DEFAULT_AUDIT_QUERY.page) params.set("page", String(query.page));
  if (query.size !== DEFAULT_AUDIT_QUERY.size) params.set("size", String(query.size));
  if (query.action) params.set("action", query.action);
  if (query.resourceType) params.set("resourceType", query.resourceType);
  if (query.keyword) params.set("keyword", query.keyword);
  return params;
};

export function AuditLogs() {
  // 筛选下拉的取值全集来自后端枚举字典（唯一来源）
  const actions = useDictValues("audit_action");
  const resourceTypes = useDictValues("audit_resource_type");
  const { locale, t } = useI18n();
  const nav = useNavigate();
  usePageTitle(t("Audit logs"));
  const { notifyError } = useNotification();
  const [rows, setRows] = useState<AuditLog[]>([]);
  const [total, setTotal] = useState(0);
  const [search, setSearch] = useState("");
// Dense 紧凑行：全局配置（useGlobalDense，跨页生效）
const [dense, applyDense] = useGlobalDense();
  const [query, setQuery] = useState({ page: 1, size: 20, action: "", resourceType: "", keyword: "" });

  // 排序状态（上游 order-list 同款交互；审计默认按时间倒序）
  const [sort, setSort] = useState<{ order: "asc" | "desc"; orderBy: string }>({ order: "desc", orderBy: "createdAt" });
  const handleSort = (id: string) => {
    setSort((cur) => (cur.orderBy === id ? { orderBy: id, order: cur.order === "asc" ? "desc" : "asc" } : { orderBy: id, order: "asc" }));
  };
  const sortedRows = useMemo(() => applySort(rows || [], getComparator(sort.order, sort.orderBy as keyof AuditLog)), [rows, sort]);
  const [loading, setLoading] = useState(true);
  const [selectedLog, setSelectedLog] = useState<AuditLog | undefined>();
  const { begin, isCurrent } = useRequestSequence();

  useEffect(() => {
    // 连续筛选时只接受最后一次响应
    const sequence = begin();
    setLoading(true);
    notify(
      auditApi.page(query).then((data) => {
        if (!isCurrent(sequence)) return;
        setRows(data.items);
        setTotal(data.total);
      }),
      () => {},
      (message) => { if (isCurrent(sequence)) notifyError(message); },
    ).finally(() => { if (isCurrent(sequence)) setLoading(false); });
  }, [query]);
  useEffect(() => {
    const timer = window.setTimeout(() => {
      const keyword = search.trim();
      setQuery((current) => current.keyword === keyword ? current : { ...current, page: 1, keyword });
    }, 250);
    return () => window.clearTimeout(timer);
  }, [search]);

  const actionColor = (action: string) => {
    switch (action) {
      case "CREATE": return "success";
      case "DELETE": return "error";
      case "UPDATE": return "info";
      case "START": return "success";
      case "STOP": return "default";
      case "RESTART": return "warning";
      default: return "default";
    }
  };

  return <Page title={t("Audit logs")} breadcrumbs={[{ name: t("Dashboard"), href: "/dashboard" }, { name: t("Audit logs"), href: "/audit" }, { name: t("List") }]}>
    <Paper variant="outlined" className="list-card">
      <Box className="list-card-toolbar">
        <Box className="server-toolbar">
      <TextField className="toolbar-search" placeholder={t("Search actor or resource")} value={search} onChange={(event) => setSearch(event.target.value)}
        slotProps={{
          input: { startAdornment: <InputAdornment position="start"><Iconify icon="eva:search-outline" size={20} sx={{ color: "text.disabled" }} /></InputAdornment> },
          htmlInput: { "aria-label": t("Search actor or resource") },
        }} />
      <TextField select className="toolbar-select" label={t("Resource type")} value={query.resourceType} onChange={(event) => setQuery({ ...query, resourceType: event.target.value, page: 1 })}>
        <MenuItem value="">{t("All resource types")}</MenuItem>
        {resourceTypes.map((type) => <MenuItem value={type} key={type}>{t(type)}</MenuItem>)}
      </TextField>
      <TextField select className="toolbar-select" label={t("Action")} value={query.action} onChange={(event) => setQuery({ ...query, action: event.target.value, page: 1 })}>
        <MenuItem value="">{t("All actions")}</MenuItem>
        {actions.map((action) => <MenuItem value={action} key={action}>{t(action)}</MenuItem>)}
      </TextField>
      </Box>
    </Box>
      <FilterFeedback
        count={total}
        filters={[
          ...(query.action ? [{ label: `${t("Action")}: ${t(query.action)}`, onDelete: () => setQuery({ ...query, action: "", page: 1 }) }] : []),
          ...(query.resourceType ? [{ label: `${t("Resource")}: ${t(query.resourceType)}`, onDelete: () => setQuery({ ...query, resourceType: "", page: 1 }) }] : []),
          ...(query.keyword ? [{ label: `${t("Search")}: ${query.keyword}`, onDelete: () => setQuery({ ...query, keyword: "", page: 1 }) }] : []),
        ]}
        onClear={() => setQuery({ ...query, action: "", resourceType: "", keyword: "", page: 1 })}
      />
      <TableContainer className="embedded-table-wrap"><Table size={dense ? "small" : "medium"}><TableHeadSortable
        order={sort.order}
        orderBy={sort.orderBy}
        onSort={handleSort}
        headCells={[
          { id: "createdAt", label: t("Time") },
          { id: "actorName", label: t("Actor") },
          { id: "action", label: t("Action") },
          { id: "resourceType", label: t("Resource") },
          { id: "resourceName", label: t("Snapshot name") },
        ]}
      /><TableBody>
        {loading ? <TableRow><TableCell colSpan={5}><ListSkeleton rows={6} /></TableCell></TableRow> :
          !rows.length ? <EmptyRow columns={5} message={(query.keyword || query.action || query.resourceType) ? t("Try clearing search or filters.") : t("No audit events match these filters.")} /> :
          sortedRows.map((row) => (
        <TableRow
          key={row.id}
          hover
          selected={selectedLog?.id === row.id}
          sx={{ cursor: "pointer" }}
          onClick={() => setSelectedLog(row)}
        >
          <TableCell><span title={new Date(row.createdAt).toLocaleString(locale)}>{shortDateTime(row.createdAt, locale)}</span></TableCell>
          <TableCell>
            <Stack direction="row" alignItems="center" spacing={1}>
              <Avatar sx={{ width: 36, height: 36, fontSize: 16, bgcolor: "primary.lighter", color: (theme) => theme.palette.mode === "dark" ? "primary.lighter" : "primary.dark", fontWeight: 700 }}>
                {(row.actorName || "U").slice(0, 1).toUpperCase()}
              </Avatar>
              <Typography variant="subtitle2" noWrap sx={{ maxWidth: 140 }}>{row.actorName}</Typography>
            </Stack>
          </TableCell>
          <TableCell><Chip size="small" label={t(row.action)} color={actionColor(row.action)} /></TableCell>
          <TableCell><Stack direction="row" spacing={0.75} alignItems="center"><span>{t(row.resourceType)}</span><Typography variant="caption" color="text.secondary">#{row.resourceId}</Typography></Stack></TableCell>
          <TableCell><Typography variant="body2" noWrap sx={{ maxWidth: 160 }}>{row.resourceName}</Typography></TableCell>
        </TableRow>
      ))}</TableBody></Table></TableContainer>
    <PaginationFooter total={total} page={query.page} size={query.size} onChange={(page, size) => setQuery({ ...query, page, size })} />
    </Paper>

    {/* 审计事件下钻抽屉 */}
    <Drawer
      anchor="right"
      open={Boolean(selectedLog)}
      onClose={() => setSelectedLog(undefined)}
      PaperProps={{ sx: { width: { xs: "100%", sm: 480 }, p: 3, display: "flex", flexDirection: "column" } }}
    >
      {selectedLog && (
        <Stack spacing={2.5}>
          <Stack direction="row" justifyContent="space-between" alignItems="center">
            <Typography variant="h6">
              {t("Audit event details")}
            </Typography>
            <IconButton size="small" onClick={() => setSelectedLog(undefined)} aria-label={t("Close")}>
              <Iconify icon="eva:close-outline" size={20} />
            </IconButton>
          </Stack>

          <Paper variant="outlined" sx={{ p: 2, bgcolor: (theme) => theme.palette.mode === "dark" ? "grey.900" : "grey.50" }}>
            <Stack spacing={1.5}>
              <Stack direction="row" justifyContent="space-between" alignItems="center">
                <Typography variant="caption" color="text.secondary">{t("Time")}</Typography>
                <Typography variant="body2" fontWeight={600}>{dateTime(selectedLog.createdAt, locale)}</Typography>
              </Stack>
              <Stack direction="row" justifyContent="space-between" alignItems="center">
                <Typography variant="caption" color="text.secondary">{t("Action")}</Typography>
                <Chip size="small" label={t(selectedLog.action)} color={actionColor(selectedLog.action)} />
              </Stack>
              <Stack direction="row" justifyContent="space-between" alignItems="center">
                <Typography variant="caption" color="text.secondary">{t("Actor")}</Typography>
                <Stack direction="row" alignItems="center" spacing={1}>
                  <Avatar sx={{ width: 22, height: 22, fontSize: 11, bgcolor: "primary.lighter", color: (theme) => theme.palette.mode === "dark" ? "primary.lighter" : "primary.dark", fontWeight: 700 }}>
                    {(selectedLog.actorName || "U").slice(0, 1).toUpperCase()}
                  </Avatar>
                  <Typography variant="body2" fontWeight={600}>{selectedLog.actorName}</Typography>
                  <Typography variant="caption" color="text.secondary">#{selectedLog.actorId}</Typography>
                </Stack>
              </Stack>
            </Stack>
          </Paper>

          <Box>
            <Typography variant="subtitle2" mb={1}>
              {t("Target resource")}
            </Typography>
            <Paper variant="outlined" sx={{ p: 2 }}>
              <Stack spacing={1.5}>
                <Stack direction="row" justifyContent="space-between" alignItems="center">
                  <Typography variant="caption" color="text.secondary">{t("Resource")}</Typography>
                  <Chip size="small" variant="outlined" label={t(selectedLog.resourceType)} />
                </Stack>
                <Stack direction="row" justifyContent="space-between" alignItems="center">
                  <Typography variant="caption" color="text.secondary">{t("Snapshot name")}</Typography>
                  <Typography variant="body2" fontWeight={600}>{selectedLog.resourceName}</Typography>
                </Stack>
                <Stack direction="row" justifyContent="space-between" alignItems="center">
                  <Typography variant="caption" color="text.secondary">{t("Resource ID")}</Typography>
                  <Typography variant="body2">#{selectedLog.resourceId}</Typography>
                </Stack>
              </Stack>

              {selectedLog.resourceType === "SERVER" && (
                <Box mt={2}>
                  <Button
                    size="small"
                    variant="outlined"
                    startIcon={<Iconify icon="eva:external-link-outline" size={20} />}
                    onClick={() => {
                      setSelectedLog(undefined);
                      nav(`/servers/${selectedLog.resourceId}`);
                    }}
                  >
                    {t("Open resource")}
                  </Button>
                </Box>
              )}
            </Paper>
          </Box>

          <Box>
            <Typography variant="subtitle2" mb={1}>
              {t("Event payload")}
            </Typography>
            <JsonViewer
              title="AuditLog"
              data={selectedLog}
              maxHeight={320}
            />
          </Box>
        </Stack>
      )}
    </Drawer>
  </Page>;
}
