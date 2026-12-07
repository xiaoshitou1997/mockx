import { ChangeEvent, useEffect, useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, Divider, IconButton, InputAdornment, MenuItem, Paper, Stack, TextField, Typography } from "@mui/material";
import { DeleteOutline, DownloadOutlined, PlayArrowOutlined, SearchOutlined, UploadFileOutlined } from "@mui/icons-material";
import { serverApi, templateApi, TemplateDetail, TemplateSummary } from "../../api";
import { useAuth } from "../../auth";
import { useI18n } from "../../i18n";
import { useGridPageSize } from "../../shared/useGridPageSize";
import { useDictValues } from "../../shared/useDictValues";
import { usePageTitle } from "../../shared/usePageTitle";
import { LoadError, notify, Page } from "../../shared/components/Page";
import { CardGridSkeleton } from "../../shared/components/ListSkeleton";
import { useNotification } from "../../shared/components/Notification";
import { ConfirmDialog } from "../../shared/components/ConfirmDialog";
import { PaginationFooter } from "../../shared/components/PaginationFooter";

const protocolColor: Record<string, "default" | "primary" | "secondary" | "success" | "warning" | "info" | "error"> = {
  HTTP: "success",
  COAP: "info",
  SNMP: "warning",
  DIAMETER: "secondary",
  SMPP: "primary",
  LDAP: "error",
  RADIUS: "info",
};

const DEFAULT_TEMPLATE_QUERY = { page: 1, size: 20, keyword: "", protocol: "", category: "", scope: "" };
/** 模板作用域取值：后端枚举（status.template_scope.*）在前端 i18n 中的文案键 */
const TEMPLATE_SCOPE_LABEL_KEYS: Record<string, string> = {
  SYSTEM: "System",
  WORKSPACE: "Workspace",
  USER: "Personal",
};
type TemplateQuery = typeof DEFAULT_TEMPLATE_QUERY;
const templateQueryFromParams = (params: URLSearchParams): TemplateQuery => {
  const num = (key: string, fallback: number) => { const value = Number(params.get(key)); return Number.isInteger(value) && value > 0 ? value : fallback; };
  return { page: num("page", 1), size: num("size", 20), keyword: params.get("keyword") || "",
    protocol: params.get("protocol") || "", category: params.get("category") || "", scope: params.get("scope") || "" };
};
const templateQueryToParams = (query: TemplateQuery): URLSearchParams => {
  const params = new URLSearchParams();
  if (query.page !== 1) params.set("page", String(query.page));
  if (query.size !== 20) params.set("size", String(query.size));
  if (query.keyword) params.set("keyword", query.keyword);
  if (query.protocol) params.set("protocol", query.protocol);
  if (query.category) params.set("category", query.category);
  if (query.scope) params.set("scope", query.scope);
  return params;
};

export function Templates() {
  const { t } = useI18n();
  // 筛选下拉的取值全集来自后端枚举字典（唯一来源）
  const protocols = useDictValues("protocol");
  const templateScopes = useDictValues("template_scope");
  usePageTitle(t("Templates"));
  const { workspace, can, canWrite } = useAuth();
  const nav = useNavigate();
  const { notifyError, notifySuccess, notifyWarning } = useNotification();
  const [rows, setRows] = useState<TemplateSummary[]>();
  const [total, setTotal] = useState(0);
  const [searchParams, setSearchParams] = useSearchParams();
  const [query, setQuery] = useState<TemplateQuery>(() => templateQueryFromParams(searchParams));
  // 查询状态同步到 URL（replace，不堆历史），刷新/分享可复原
  useEffect(() => { setSearchParams(templateQueryToParams(query), { replace: true }); }, [query, setSearchParams]);
  const { ref: gridRef, size: autoSize, cols: gridCols } = useGridPageSize(4);
  useEffect(() => {
    if (autoSize && autoSize !== query.size) setQuery((q) => ({ ...q, size: autoSize, page: 1 }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [autoSize]);
  const [keyword, setKeyword] = useState("");
  // 分类为自由文本：与关键字一致做防抖，避免逐字触发请求
  const [category, setCategory] = useState("");
  const [detail, setDetail] = useState<TemplateDetail>();
  const [instantiate, setInstantiate] = useState<TemplateSummary | null>(null);
  const [removeTarget, setRemoveTarget] = useState<TemplateSummary | null>(null);
  const [instName, setInstName] = useState("");
  const [instPort, setInstPort] = useState("");
  const [busy, setBusy] = useState(false);
  const [removing, setRemoving] = useState(false);
  const [importing, setImporting] = useState(false);
  const [loadFailed, setLoadFailed] = useState(false);
  const importInput = useRef<HTMLInputElement>(null);

  const requestSequence = useRef(0);
  const load = () => {
    const sequence = ++requestSequence.current;
    setLoadFailed(false);
    notify(templateApi.page(query).then((result) => {
      if (sequence !== requestSequence.current) return;
      setRows(result.items);
      setTotal(result.total);
    }), () => {}, (message) => {
      if (sequence === requestSequence.current) notifyError(message);
    }, () => {
      if (sequence === requestSequence.current) setLoadFailed(true);
    });
  };
  useEffect(() => { load(); }, [query]);
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setQuery((current) => current.keyword === keyword.trim()
        ? current
        : { ...current, page: 1, keyword: keyword.trim() });
    }, 300);
    return () => window.clearTimeout(timer);
  }, [keyword]);
  useEffect(() => {
    const timer = window.setTimeout(() => {
      const value = category.trim();
      setQuery((current) => current.category === value ? current : { ...current, page: 1, category: value });
    }, 300);
    return () => window.clearTimeout(timer);
  }, [category]);

  const openDetail = (id: number) => {
    notify(templateApi.detail(id).then(setDetail), () => {}, notifyError);
  };
  const openInstantiate = (tpl: TemplateSummary) => {
    setInstName(tpl.name);
    setInstPort(tpl.port ? String(tpl.port) : "");
    setInstantiate(tpl);
  };
  const portNum = instPort.trim() ? Number(instPort.trim()) : undefined;
  const portValid = portNum === undefined || (Number.isInteger(portNum) && portNum >= 1 && portNum <= 65535);
  const doInstantiate = () => {
    if (!workspace || !instantiate || !instName.trim() || !portValid) return;
    setBusy(true);
    notify(
      templateApi.instantiate(instantiate.id, { workspaceId: workspace.id, serverName: instName.trim(), port: portNum })
        .then((r) => {
          notifySuccess(t("Server created."));
          setInstantiate(null);
          nav(`/servers/${r.serverId}`);
          // HLD §6.0 J4 断点：端口被占用时后端会静默改用其他端口，必须显式提示
          if (portNum) serverApi.get(r.serverId).then((s) => {
            if (s.port !== portNum) notifyWarning(t("Port {requested} is taken. The server was created with port {actual} instead.", { requested: portNum, actual: s.port }));
          }).catch(() => {});
        })
        .finally(() => setBusy(false)),
      () => {},
      notifyError,
    );
  };
  const doRemove = () => {
    if (!removeTarget || removing) return;
    setRemoving(true);
    notify(
      templateApi.remove(removeTarget.id).then(() => { notifySuccess(t("Template deleted.")); setRemoveTarget(null); load(); }),
      () => {}, notifyError,
    ).finally(() => setRemoving(false));
  };
  const doImport = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    if (!file) return;
    setImporting(true);
    file.text()
      .then((text) => JSON.parse(text))
      .then((body) => templateApi.import(body))
      .then(() => {
        notifySuccess(t("Template imported."));
        setQuery((current) => ({ ...current, page: 1 }));
      })
      .catch((error) => notifyError(error instanceof Error ? error.message : String(error)))
      .finally(() => {
        setImporting(false);
        event.target.value = "";
      });
  };
  const doExport = (template: TemplateSummary) => {
    notify(templateApi.export(template.id).then((body) => {
      const blob = new Blob([JSON.stringify(body, null, 2)], { type: "application/json" });
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `${template.name.replace(/[^a-z0-9._-]+/gi, "-") || "template"}.json`;
      link.click();
      URL.revokeObjectURL(url);
      notifySuccess(t("Template exported."));
    }), () => {}, notifyError);
  };

  if (!rows) {
    return loadFailed
      ? <LoadError title={t("Templates")} onRetry={load} />
      : <Page title={t("Templates")}><CardGridSkeleton cards={8} /></Page>;
  }

  return (
    <Page title={t("Templates")} action={can("template:list:import") && canWrite && <>
      <input ref={importInput} hidden type="file" accept="application/json,.json" onChange={doImport} />
      <Button variant="outlined" startIcon={<UploadFileOutlined />} disabled={importing}
        onClick={() => importInput.current?.click()}>{importing ? t("Importing...") : t("Import template")}</Button>
    </>}>
      <Stack direction={{ xs: "column", md: "row" }} spacing={1} className="server-toolbar" sx={{ mb: 3, alignItems: { xs: "stretch", md: "center" } }}>
        <TextField size="small" placeholder={t("Search templates")} value={keyword}
          onChange={(e) => setKeyword(e.target.value)} sx={{ minWidth: { md: 260 }, bgcolor: "background.paper" }}
          slotProps={{
            input: { startAdornment: <InputAdornment position="start"><SearchOutlined fontSize="small" sx={{ color: "text.disabled" }} /></InputAdornment> },
            htmlInput: { "aria-label": t("Search templates") },
          }} />
        <TextField select size="small" label={t("Protocol")} value={query.protocol}
          onChange={(e) => setQuery({ ...query, page: 1, protocol: e.target.value })} sx={{ width: 150, flex: "0 0 auto" }}>
          <MenuItem value="">{t("All protocols")}</MenuItem>
          {protocols.map((p) => <MenuItem key={p} value={p}>{p}</MenuItem>)}
        </TextField>
        <TextField size="small" label={t("Category")} value={category}
          onChange={(e) => setCategory(e.target.value)} sx={{ width: 150, flex: "0 0 auto" }} />
        <TextField select size="small" label={t("Scope")} value={query.scope}
          onChange={(e) => setQuery({ ...query, page: 1, scope: e.target.value })} sx={{ width: 150, flex: "0 0 auto" }}>
          <MenuItem value="">{t("All scopes")}</MenuItem>
          {templateScopes.map((scope) => <MenuItem value={scope} key={scope}>{t(TEMPLATE_SCOPE_LABEL_KEYS[scope] ?? scope)}</MenuItem>)}
        </TextField>
      </Stack>

      {!rows.length && <Paper variant="outlined" sx={{ p: 6, textAlign: "center" }}>
        <Typography color="text.secondary">{t("No templates.")}</Typography>
      </Paper>}

      <Box className="templates-grid" ref={gridRef} sx={{ display: "grid", gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr", md: "1fr 1fr 1fr" }, gap: 2 }}>
        {rows.map((r) => (
          <Paper key={r.id} variant="outlined" sx={{ p: 0, display: "flex", flexDirection: "column", overflow: "hidden", transition: "box-shadow .2s, transform .2s", "&:hover": { boxShadow: 6, transform: "translateY(-2px)" } }}>
            <Box sx={{ p: 2.5, flex: 1, display: "flex", flexDirection: "column" }}>
              <Stack direction="row" justifyContent="space-between" alignItems="flex-start" mb={1}>
                <Typography fontWeight={700} sx={{ pr: 1 }}>{r.name}</Typography>
                <Chip size="small" color={protocolColor[r.protocol] || "default"} label={r.protocol} />
              </Stack>
              <Typography variant="body2" color="text.secondary" sx={{
                mb: 2, flex: 1, display: "-webkit-box", WebkitLineClamp: 3, WebkitBoxOrient: "vertical", overflow: "hidden",
              }}>
                {r.description || t("No description")}
              </Typography>
              <Stack direction="row" spacing={0.5} mb={1} flexWrap="wrap" useFlexGap>
                {r.category && <Chip size="small" variant="outlined" label={r.category} />}
                {r.version && <Chip size="small" variant="outlined" label={"v" + r.version} />}
                {r.port && <Chip size="small" variant="outlined" label={":" + r.port} />}
                <Chip size="small" variant={r.scope === "SYSTEM" ? "outlined" : "filled"} label={r.scope === "SYSTEM" ? t("System") : t("Personal")} />
              </Stack>
            </Box>
            <Divider />
            <Stack direction="row" spacing={0} sx={{ px: 1, py: 0.5 }}>
              {/* 「打开详情 / 实例化」语义的行内入口：灰字 600 权重（hover 主色），不用主按钮样式（Account.tsx 同款） */}
              <Button size="small" color="inherit" sx={{ minWidth: 0, px: 1, fontWeight: 600 }} onClick={() => openDetail(r.id)}>{t("View")}</Button>
              {can("template:list:instantiate") && canWrite && <Button size="small" color="inherit" sx={{ minWidth: 0, px: 1, fontWeight: 600 }} onClick={() => openInstantiate(r)}>{t("Instantiate")}</Button>}
              <IconButton size="small" sx={{ width: 40, height: 40 }} onClick={() => doExport(r)} aria-label={t("Export template")}><DownloadOutlined fontSize="small" /></IconButton>
              {r.scope !== "SYSTEM" && can("template:list:delete") && canWrite && <IconButton size="small" sx={{ width: 40, height: 40 }} color="error" onClick={() => setRemoveTarget(r)} aria-label={t("Delete")}><DeleteOutline fontSize="small" /></IconButton>}
            </Stack>
          </Paper>
        ))}
      </Box>
      <PaginationFooter total={total} page={query.page} size={query.size} columns={gridCols}
        onChange={(page, size) => setQuery({ ...query, page, size })} />

      <Dialog open={!!detail} onClose={() => setDetail(undefined)} fullWidth maxWidth="md">
        <DialogTitle>{detail?.name}</DialogTitle>
        <DialogContent>
          {detail && <>
            {detail.description && <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>{detail.description}</Typography>}
            <Stack direction="row" spacing={1} mb={2}>
              <Chip size="small" label={detail.protocol} />
              {detail.category && <Chip size="small" label={detail.category} />}
              {detail.version && <Chip size="small" label={"v" + detail.version} />}
              <Chip size="small" label={detail.scope === "SYSTEM" ? t("System") : detail.scope === "USER" ? t("Personal") : detail.scope} />
            </Stack>
            <Divider sx={{ mb: 2 }} />
            {detail.endpoints?.map((e, idx) => {
              const route = e.route && typeof e.route === "object" ? e.route : {};
              return (
              <Paper key={e.id ?? idx} variant="outlined" sx={{ p: 2, mb: 1 }}>
                <Stack direction="row" justifyContent="space-between" alignItems="center">
                  <Typography fontWeight={700}>{e.name}</Typography>
                  <Chip size="small" label={e.responseMode === "SCENE" ? t("Scene") : e.responseMode === "SCRIPT" ? t("Script") : e.responseMode} />
                </Stack>
                <Typography variant="caption" color="text.secondary" component="div">
                  {e.route ? (route.method ? `${String(route.method)} ` : "") + (route.path ? String(route.path) : JSON.stringify(route)) : null}
                </Typography>
                {e.scriptContent && <Box component="pre" sx={{ mt: 1, p: 1, bgcolor: "action.hover", overflow: "auto", fontSize: 12 }}>{e.scriptContent}</Box>}
                {e.scenes?.length > 0 && <Typography variant="caption">{t("Scenes")}: {e.scenes.length}</Typography>}
              </Paper>
              );
            })}
          </>}
        </DialogContent>
        <DialogActions>
          {can("template:list:instantiate") && <Button onClick={() => detail && openInstantiate(detail)} variant="contained" startIcon={<PlayArrowOutlined />}>{t("Instantiate")}</Button>}
          <Button onClick={() => setDetail(undefined)}>{t("Close")}</Button>
        </DialogActions>
      </Dialog>

      <Dialog open={!!instantiate} onClose={busy ? undefined : () => setInstantiate(null)} fullWidth maxWidth="xs">
        <DialogTitle>{t("Instantiate template")}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} mt={1}>
            <TextField fullWidth label={t("Server name")} value={instName} onChange={(e) => setInstName(e.target.value)} disabled={busy} />
            <TextField fullWidth label={t("Port")} value={instPort} onChange={(e) => setInstPort(e.target.value)} disabled={busy}
              error={!portValid} inputProps={{ inputMode: "numeric" }} />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button color="inherit" disabled={busy} onClick={() => setInstantiate(null)}>{t("Cancel")}</Button>
          <Button variant="contained" disabled={busy || !instName.trim() || !portValid} onClick={doInstantiate}>{busy ? t("Creating...") : t("Create")}</Button>
        </DialogActions>
      </Dialog>

      <ConfirmDialog
        open={!!removeTarget}
        title={t("Delete template")}
        destructive
        confirmLabel={t("Delete")}
        pending={removing}
        onConfirm={doRemove}
        onClose={() => setRemoveTarget(null)}
      >
        {t("Delete template {name}?", { name: removeTarget?.name || "" })}
      </ConfirmDialog>
    </Page>
  );
}
