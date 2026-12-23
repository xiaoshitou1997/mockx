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
import { dateTime, notify, Page, EmptyRow, LoadError } from "../../shared/components/Page";
import { DateTimeCell } from "../../shared/components/DateTimeCell";
import { CellText } from "../../shared/components/CellText";
import { auditEventColor } from "../../shared/mappings";
import { COL } from "../../shared/table-columns";
import { ToolbarSearch, ToolbarSelect } from "../../shared/components/Toolbar";
import { useGlobalDense } from "../../shared/useGlobalDense";
import { ListSkeleton } from "../../shared/components/ListSkeleton";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { TableHeadSortable } from "../../shared/components/table/TableHeadSortable";
import { FilterFeedback } from "../../shared/components/table/FilterFeedback";
import { applySort, getComparator } from "../../shared/components/table/table-utils";
import { useNotification } from "../../shared/components/Notification";
import { useDictOptions } from "../../shared/useDictValues";
import { JsonViewer } from "../../shared/components/JsonViewer";

const DEFAULT_AUDIT_QUERY = { page: 1, size: 20, event: "", keyword: "" };
type AuditQuery = typeof DEFAULT_AUDIT_QUERY;

/** 查询条件回读自 URL：刷新/分享/浏览器回退都不丢（只含非敏感筛选项）。 */
const auditQueryFromParams = (params: URLSearchParams): AuditQuery => {
  const num = (key: string, fallback: number) => {
    const value = Number(params.get(key));
    return Number.isInteger(value) && value > 0 ? value : fallback;
  };
  return {
  page: num("page", DEFAULT_AUDIT_QUERY.page),
  size: num("size", DEFAULT_AUDIT_QUERY.size),
  event: params.get("event") || "",
  keyword: params.get("keyword") || "",
  };
  };

const auditQueryToParams = (query: AuditQuery): URLSearchParams => {
  const params = new URLSearchParams();
  if (query.page !== DEFAULT_AUDIT_QUERY.page) params.set("page", String(query.page));
  if (query.size !== DEFAULT_AUDIT_QUERY.size) params.set("size", String(query.size));
  if (query.event) params.set("event", query.event);
  if (query.keyword) params.set("keyword", query.keyword);
  return params;
};

export function AuditLogs() {
  // 筛选下拉的取值全集来自后端枚举字典（唯一来源）
  const eventOptions = useDictOptions("audit_event");
  const eventLabel = (value: string) => eventOptions.find((option) => option.value === value)?.label ?? value;
  const { locale, t } = useI18n();
  const nav = useNavigate();
  usePageTitle(t("Change history"));
  const { notifyError } = useNotification();
  const [rows, setRows] = useState<AuditLog[]>([]);
  const [total, setTotal] = useState(0);
  const [loadFailed, setLoadFailed] = useState(false);
  const [reload, setReload] = useState(0);
  const [search, setSearch] = useState("");
// Dense 紧凑行：全局配置（useGlobalDense，跨页生效）
const [dense, applyDense] = useGlobalDense();
  const [searchParams, setSearchParams] = useSearchParams();
  // 筛选/分页 ↔ URL 双向同步（统一规范 §3.9，2026-12-22 激活）：刷新/分享/回退不丢——此前助手已定义但从未接线
  const [query, setQuery] = useState<AuditQuery>(() => auditQueryFromParams(searchParams));
  useEffect(() => {
    setSearchParams(auditQueryToParams(query), { replace: true });
  }, [query, setSearchParams]);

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
        setLoadFailed(false);
      }),
      () => {},
      (message) => { if (isCurrent(sequence)) { setLoadFailed(true); notifyError(message); } },
    ).finally(() => { if (isCurrent(sequence)) setLoading(false); });
  }, [query, reload]);
  useEffect(() => {
    const timer = window.setTimeout(() => {
      const keyword = search.trim();
      setQuery((current) => current.keyword === keyword ? current : { ...current, page: 1, keyword });
    }, 250);
    return () => window.clearTimeout(timer);
  }, [search]);

  if (loadFailed && !rows.length) {
    // 失败=明确 LoadError（统一规范 §3.5）：此前只弹 toast，表格落「无匹配」假空态
    return <LoadError title={t("Change history")} onRetry={() => setReload((n) => n + 1)} />;
  }

  return <Page title={t("Change history")}>
    <Paper variant="outlined" className="list-card">
      <Box className="list-card-toolbar">
        <Box className="server-toolbar">
      <ToolbarSearch placeholder={t("Search actor or resource")} value={search} onChange={setSearch} ariaLabel={t("Search actor or resource")} />
      <ToolbarSelect label={t("Event")} value={query.event} onChange={(v) => setQuery({ ...query, event: v, page: 1 })}>
      <MenuItem value="">{t("All events")}</MenuItem>
      {eventOptions.map((option) => <MenuItem value={option.value} key={option.value}>{option.label}</MenuItem>)}
      </ToolbarSelect>
      </Box>
    </Box>
      <FilterFeedback
        count={total}
        filters={[
          ...(query.event ? [{ label: `${t("Event")}: ${eventLabel(query.event)}`, onDelete: () => setQuery({ ...query, event: "", page: 1 }) }] : []),
        ]}
        onClear={() => setQuery({ ...query, event: "", keyword: "", page: 1 })}
      />
      <TableContainer className="embedded-table-wrap"><Table size={dense ? "small" : "medium"} sx={{ tableLayout: "fixed" }}><TableHeadSortable
        order={sort.order}
        orderBy={sort.orderBy}
        onSort={handleSort}
        headCells={[
          { id: "createdAt", label: t("Time"), width: COL.DATETIME },
          { id: "actorName", label: t("Actor"), width: COL.NAME },
          { id: "event", label: t("Event"), width: COL.NAME },
          { id: "resourceName", label: t("Resource") },
        ]}
      /><TableBody>
        {loading && !rows.length ? <TableRow><TableCell colSpan={4}><ListSkeleton rows={6} /></TableCell></TableRow> :
          !rows.length ? <EmptyRow columns={4} message={(query.keyword || query.event) ? t("Try clearing search or filters.") : t("No audit events match these filters.")} /> :
          sortedRows.map((row) => (
        <TableRow
          key={row.id}
          hover
          selected={selectedLog?.id === row.id}
          sx={{ cursor: "pointer" }}
          onClick={() => setSelectedLog(row)}
        >
          <TableCell><DateTimeCell value={row.createdAt} /></TableCell>
          <TableCell>
            <Stack direction="row" alignItems="center" spacing={1}>
              <Avatar sx={{ width: 36, height: 36, fontSize: 16, bgcolor: "primary.lighter", color: (theme) => theme.palette.mode === "dark" ? "primary.lighter" : "primary.dark", fontWeight: 700 }}>
                {(row.actorName || "U").slice(0, 1).toUpperCase()}
              </Avatar>
              <CellText variant="subtitle2" sx={{ maxWidth: 140 }}>{row.actorName}</CellText>
            </Stack>
          </TableCell>
          <TableCell><Chip size="small" label={eventLabel(row.event)} color={auditEventColor(row.event)} /></TableCell>
          <TableCell><CellText sx={{ maxWidth: 160 }}>{row.resourceName || (row.resourceId != null ? "#" + row.resourceId : "—")}</CellText></TableCell>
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
                <Typography variant="caption" color="text.secondary">{t("Event")}</Typography>
                <Chip size="small" label={eventLabel(selectedLog.event)} color={auditEventColor(selectedLog.event)} />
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
                  <Typography variant="caption" color="text.secondary">{t("Snapshot name")}</Typography>
                  <Typography variant="body2" fontWeight={600}>{selectedLog.resourceName}</Typography>
                </Stack>
                <Stack direction="row" justifyContent="space-between" alignItems="center">
                  <Typography variant="caption" color="text.secondary">{t("Resource ID")}</Typography>
                  <Typography variant="body2">#{selectedLog.resourceId}</Typography>
                </Stack>
              </Stack>

              {selectedLog.event.startsWith("SERVER_") && (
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
