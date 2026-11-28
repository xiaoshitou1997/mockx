import { Chip, InputAdornment, MenuItem, Paper, Select, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography } from "@mui/material";
import { SearchOutlined } from "@mui/icons-material";
import { useEffect, useRef, useState } from "react";
import { AuditLog, auditApi } from "../../api";
import { useI18n } from "../../i18n";
import { usePageTitle } from "../../shared/usePageTitle";
import { useSearchParams } from "react-router-dom";
import { notify, Page } from "../../shared/components/Page";
import { ListSkeleton } from "../../shared/components/ListSkeleton";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { useNotification } from "../../shared/components/Notification";

const actions = ["CREATE", "UPDATE", "START", "STOP", "RESTART", "DELETE"] as const;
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
    action: (actions as readonly string[]).includes(action) ? action : "",
    resourceType: (resourceTypes as readonly string[]).includes(resourceType) ? resourceType : "",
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
const resourceTypes = ["SERVER", "ENDPOINT", "SCENE"] as const;

export function AuditLogs() {
  const { locale, t } = useI18n();
  usePageTitle(t("Audit logs"));
  const { notifyError } = useNotification();
  const [rows, setRows] = useState<AuditLog[]>([]);
  const [total, setTotal] = useState(0);
  const [search, setSearch] = useState("");
  const [query, setQuery] = useState({ page: 1, size: 20, action: "", resourceType: "", keyword: "" });
  const [loading, setLoading] = useState(true);
  const requestSequence = useRef(0);

  useEffect(() => {
    // 连续筛选时只接受最后一次响应
    const sequence = ++requestSequence.current;
    setLoading(true);
    notify(
      auditApi.page(query).then((data) => {
        if (sequence !== requestSequence.current) return;
        setRows(data.rows);
        setTotal(data.total);
      }),
      () => {},
      (message) => { if (sequence === requestSequence.current) notifyError(message); },
    ).finally(() => { if (sequence === requestSequence.current) setLoading(false); });
  }, [query]);
  useEffect(() => {
    const timer = window.setTimeout(() => {
      const keyword = search.trim();
      setQuery((current) => current.keyword === keyword ? current : { ...current, page: 1, keyword });
    }, 250);
    return () => window.clearTimeout(timer);
  }, [search]);

  return <Page title={t("Audit logs")}>
    <Paper variant="outlined" className="server-toolbar">
      <TextField size="small" className="toolbar-search" placeholder={t("Search actor or resource")} value={search} onChange={(event) => setSearch(event.target.value)}
        slotProps={{
          input: { startAdornment: <InputAdornment position="start"><SearchOutlined sx={{ color: "text.disabled", fontSize: 20 }} /></InputAdornment> },
          htmlInput: { "aria-label": t("Search actor or resource") },
        }} />
      <TextField select size="small" className="toolbar-select" label={t("Resource type")} value={query.resourceType} onChange={(event) => setQuery({ ...query, resourceType: event.target.value, page: 1 })}>
        <MenuItem value="">{t("All resource types")}</MenuItem>
        {resourceTypes.map((type) => <MenuItem value={type} key={type}>{t(type)}</MenuItem>)}
      </TextField>
      <TextField select size="small" className="toolbar-select" label={t("Action")} value={query.action} onChange={(event) => setQuery({ ...query, action: event.target.value, page: 1 })}>
        <MenuItem value="">{t("All actions")}</MenuItem>
        {actions.map((action) => <MenuItem value={action} key={action}>{t(action)}</MenuItem>)}
      </TextField>
    </Paper>
    {loading ? <Paper variant="outlined" className="list-card" sx={{ mt: 2 }}><ListSkeleton rows={6} /></Paper> :
      !rows.length ? <Paper variant="outlined" className="server-empty"><Typography variant="h6">{t("No audit events match these filters.")}</Typography></Paper> :
      <TableContainer component={Paper} variant="outlined" className="data-table" sx={{ mt: 2 }}><Table><TableHead><TableRow>
        <TableCell>{t("Time")}</TableCell><TableCell>{t("Actor")}</TableCell><TableCell>{t("Action")}</TableCell><TableCell>{t("Resource")}</TableCell><TableCell>{t("Snapshot name")}</TableCell>
      </TableRow></TableHead><TableBody>{rows.map((row) => <TableRow key={row.id}>
        <TableCell>{new Date(row.createdAt).toLocaleString(locale)}</TableCell>
        <TableCell>{row.actorName}</TableCell>
        <TableCell><Chip size="small" label={t(row.action)} color={row.action === "DELETE" ? "error" : "default"} /></TableCell>
        <TableCell><Stack direction="row" spacing={0.75} alignItems="center"><span>{t(row.resourceType)}</span><Typography variant="caption" color="text.secondary">#{row.resourceId}</Typography></Stack></TableCell>
        <TableCell>{row.resourceName}</TableCell>
      </TableRow>)}</TableBody></Table></TableContainer>}
    <PaginationFooter total={total} page={query.page} size={query.size} onChange={(page, size) => setQuery({ ...query, page, size })} />
  </Page>;
}
