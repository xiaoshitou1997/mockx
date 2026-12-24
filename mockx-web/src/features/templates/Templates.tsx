import { ChangeEvent, useEffect, useRef, useState } from "react";
import { useRequestSequence } from "../../shared/hooks/useRequestSequence";
import { useNavigate, useSearchParams } from "react-router-dom";
import { Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, Divider, Drawer, IconButton, InputAdornment, MenuItem, Paper, Stack, TextField, Typography } from "@mui/material";
import { Iconify } from "../../components/iconify";
import { serverApi, templateApi, TemplateDetail, TemplateSummary } from "../../api";
import { useAuth } from "../../auth";
import { useI18n } from "../../i18n";
import { useGridPageSize } from "../../shared/useGridPageSize";
import { useDictValues } from "../../shared/useDictValues";
import { usePageTitle } from "../../shared/usePageTitle";
import { LoadError, notify, Page } from "../../shared/components/Page";
import { EmptyContent } from "../../shared/components/EmptyContent";
import { CardGridSkeleton } from "../../shared/components/ListSkeleton";
import { useNotification } from "../../shared/components/Notification";
import { ConfirmDialog } from "../../shared/components/ConfirmDialog";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { FilterFeedback } from "../../shared/components/table/FilterFeedback";
import { protocolChipColor } from "../../shared/mappings";
import { applySort } from "../../shared/components/table/table-utils";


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
  const { workspace, canWrite } = useAuth();
  const nav = useNavigate();
  const { notifyError, notifySuccess, notifyWarning, notifyDone } = useNotification();
  const [rows, setRows] = useState<TemplateSummary[]>();
  // 排序（product-sort 交互）：默认=服务端顺序；名称排序作用于当前页
  const [sortBy, setSortBy] = useState("featured");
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
  const [renameTarget, setRenameTarget] = useState<TemplateSummary | null>(null);
  const [renameName, setRenameName] = useState("");
  const [renameError, setRenameError] = useState("");
  const [renaming, setRenaming] = useState(false);
  const [instName, setInstName] = useState("");
  const [instPort, setInstPort] = useState("");
  const [busy, setBusy] = useState(false);
  const [removing, setRemoving] = useState(false);
  const [importing, setImporting] = useState(false);
  const [loadFailed, setLoadFailed] = useState(false);
  const importInput = useRef<HTMLInputElement>(null);

  const { begin, isCurrent } = useRequestSequence();
  const load = () => {
    const sequence = begin();
    setLoadFailed(false);
    notify(templateApi.page(query).then((result) => {
      if (!isCurrent(sequence)) return;
      setRows(result.items);
      setTotal(result.total);
    }), () => {}, (message) => {
      if (isCurrent(sequence)) notifyError(message);
    }, () => {
      if (isCurrent(sequence)) setLoadFailed(true);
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
  const submitRename = () => {
    if (!renameTarget || !renameName.trim() || renaming) return;
    setRenaming(true);
    setRenameError("");
    templateApi.rename(renameTarget.id, renameName.trim())
      .then(() => { notifyDone(t("Template renamed.")); setRenameTarget(null); load(); })
      .catch((e) => {
        const fe = (e?.fieldErrors || []).find((f: { field?: string }) => f?.field === "name");
        if (fe) setRenameError(fe?.message || String(e?.message ?? e));
        else notifyError(String(e?.message ?? e));
      })
      .finally(() => setRenaming(false));
  };
  const doRemove = () => {
    if (!removeTarget || removing) return;
    setRemoving(true);
    notify(
      templateApi.remove(removeTarget.id).then(() => { notifyDone(t("Template deleted.")); setRemoveTarget(null); load(); }),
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
    <Page title={t("Templates")} action={canWrite && <>
      <input ref={importInput} hidden type="file" accept="application/json,.json" onChange={doImport} />
      <Button variant="outlined" startIcon={<Iconify icon="eva:upload-outline" size={20} />} disabled={importing}
        onClick={() => importInput.current?.click()}>{importing ? t("Importing...") : t("Import template")}</Button>
    </>}>
      <Stack direction={{ xs: "column", md: "row" }} spacing={1} className="server-toolbar" sx={{ mb: 3, alignItems: { xs: "stretch", md: "center" } }}>
        <TextField placeholder={t("Search templates")} value={keyword} className="toolbar-search"
          onChange={(e) => setKeyword(e.target.value)} sx={{ bgcolor: "background.paper" }}
          slotProps={{
            input: { startAdornment: <InputAdornment position="start"><Iconify icon="eva:search-outline" size={20} sx={{ color: "text.disabled" }} /></InputAdornment> },
            htmlInput: { "aria-label": t("Search templates") },
          }} />
        <TextField select className="toolbar-select" label={t("Protocol")} value={query.protocol}
          onChange={(e) => setQuery({ ...query, page: 1, protocol: e.target.value })}>
          <MenuItem value="">{t("All protocols")}</MenuItem>
          {protocols.map((p) => <MenuItem key={p} value={p}>{p}</MenuItem>)}
        </TextField>
        <TextField label={t("Category")} value={category}
          onChange={(e) => setCategory(e.target.value)} sx={{ width: 200, flex: "0 0 auto" }} />
        <TextField select className="toolbar-select" label={t("Scope")} value={query.scope}
          onChange={(e) => setQuery({ ...query, page: 1, scope: e.target.value })}>
          <MenuItem value="">{t("All scopes")}</MenuItem>
          {templateScopes.map((scope) => <MenuItem value={scope} key={scope}>{t(TEMPLATE_SCOPE_LABEL_KEYS[scope] ?? scope)}</MenuItem>)}
        </TextField>
        {/* 排序（product-sort 同位）：客户端当前页排序，无 createdAt 字段不做时间序 */}
        <TextField select className="toolbar-select" label={t("Sort by")}
          value={sortBy}
          onChange={(e) => setSortBy(e.target.value)}>
          <MenuItem value="featured">{t("Default sort")}</MenuItem>
          <MenuItem value="nameAsc">{t("Name: A-Z")}</MenuItem>
          <MenuItem value="nameDesc">{t("Name: Z-A")}</MenuItem>
        </TextField>
      </Stack>

      {!rows.length && (
        <Paper variant="outlined" sx={{ p: 3, textAlign: "center", borderRadius: 2 }}>
          <EmptyContent
            title={t("No templates.")}
            description={t("Try clearing search or filters to explore more templates.")}
          />
        </Paper>
      )}

      <FilterFeedback
        count={total}
        filters={[
          ...(query.protocol ? [{ label: `${t("Protocol")}: ${query.protocol}`, onDelete: () => setQuery({ ...query, protocol: "", page: 1 }) }] : []),
          ...(query.scope ? [{ label: `${t("Scope")}: ${t(TEMPLATE_SCOPE_LABEL_KEYS[query.scope] ?? query.scope)}`, onDelete: () => setQuery({ ...query, scope: "", page: 1 }) }] : []),
          ...(category ? [{ label: `${t("Category")}: ${category}`, onDelete: () => setCategory("") }] : []),
          ...(keyword ? [{ label: `${t("Search")}: ${keyword}`, onDelete: () => setKeyword("") }] : []),
        ]}
        onClear={() => { setQuery({ ...query, protocol: "", scope: "", page: 1 }); setCategory(""); setKeyword(""); }}
      />
      <Box className="templates-grid" ref={gridRef} sx={{ display: "grid", gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr", md: "repeat(3, 1fr)", lg: "repeat(4, 1fr)" }, gap: 2 }}>
        {(sortBy === "featured" ? rows : applySort(rows || [], (a: TemplateSummary, b: TemplateSummary) => sortBy === "nameAsc" ? a.name.localeCompare(b.name) : b.name.localeCompare(a.name))).map((r) => (
          <Paper key={r.id} variant="outlined" sx={{ p: 0, display: "flex", flexDirection: "column", overflow: "hidden", transition: (t) => t.transitions.create(["box-shadow", "transform"], { duration: t.transitions.duration.shorter }), "&:hover": { boxShadow: 6, transform: "translateY(-2px)" } }}>
            <Box sx={{ p: 2.5, flex: 1, display: "flex", flexDirection: "column" }}>
              <Stack direction="row" justifyContent="space-between" alignItems="flex-start" mb={1}>
                <Typography variant="subtitle2" sx={{ pr: 1 }}>{r.name}</Typography>
                <Chip size="small" color={protocolChipColor(r.protocol)} label={r.protocol} />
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
            <Stack direction="row" spacing={0} alignItems="center" sx={{ px: 1, py: 0.5 }}>
              {/* 「打开详情 / 实例化」语义的行内入口：灰字 600 权重（hover 主色），不用主按钮样式（Account.tsx 同款） */}
              <Button color="inherit" sx={{ minWidth: 0, px: 1.25, fontWeight: 600, "&:hover": { color: "primary.main", bgcolor: "action.hover" } }} onClick={() => openDetail(r.id)}>{t("View")}</Button>
              {canWrite && <Button color="inherit" sx={{ minWidth: 0, px: 1.25, fontWeight: 600, "&:hover": { color: "primary.main", bgcolor: "action.hover" } }} onClick={() => openInstantiate(r)}>{t("Instantiate")}</Button>}
              {/* 重命名=行内灰字 600 hover 主色；SYSTEM 内置不可变（后端守卫 + 前端不渲染） */}
              {r.scope !== "SYSTEM" && canWrite && <Button color="inherit" sx={{ minWidth: 0, px: 1.25, fontWeight: 600, "&:hover": { color: "primary.main", bgcolor: "action.hover" } }}
                onClick={() => { setRenameTarget(r); setRenameName(r.name); setRenameError(""); }}>{t("Rename")}</Button>}
              <IconButton onClick={() => doExport(r)} aria-label={t("Export template")}><Iconify icon="eva:download-outline" size={20} /></IconButton>
              {r.scope !== "SYSTEM" && canWrite && <IconButton color="error" onClick={() => setRemoveTarget(r)} aria-label={t("Delete")}><Iconify icon="eva:trash-2-outline" size={20} /></IconButton>}
            </Stack>
          </Paper>
        ))}
      </Box>
      <PaginationFooter total={total} page={query.page} size={query.size} columns={gridCols}
        onChange={(page, size) => setQuery({ ...query, page, size })} />

      <Drawer
        anchor="right"
        open={Boolean(detail)}
        onClose={() => setDetail(undefined)}
        PaperProps={{
          sx: {
            width: { xs: "100%", md: 640 },
            p: 3,
            display: "flex",
            flexDirection: "column",
          },
        }}
      >
        {detail && (
          <Box sx={{ display: "flex", flexDirection: "column", height: "100%" }}>
            <Stack direction="row" justifyContent="space-between" alignItems="flex-start" spacing={2} mb={2}>
              <Box sx={{ minWidth: 0, overflow: "hidden" }}>
                <Typography variant="h5" fontWeight={700} noWrap sx={{ mb: 1 }}>
                  {detail.name}
                </Typography>
                <Stack direction="row" spacing={0.75} flexWrap="wrap">
                  <Chip size="small" color="primary" label={detail.protocol} />
                  {detail.category && <Chip size="small" variant="outlined" label={detail.category} />}
                  {detail.version && <Chip size="small" variant="outlined" label={"v" + detail.version} />}
                  <Chip size="small" label={detail.scope === "SYSTEM" ? t("System") : detail.scope === "USER" ? t("Personal") : detail.scope} />
                </Stack>
              </Box>
              <IconButton size="small" onClick={() => setDetail(undefined)} aria-label={t("Close")}>
                <Iconify icon="eva:close-outline" size={20} />
              </IconButton>
            </Stack>

            {detail.description && (
              <Typography variant="body2" color="text.secondary" sx={{ mb: 2.5, lineHeight: 1.6 }}>
                {detail.description}
              </Typography>
            )}

            <Divider sx={{ mb: 2.5 }} />

            <Box sx={{ flexGrow: 1, overflowY: "auto", pr: 0.5, mb: 2 }}>
              <Typography variant="subtitle2" fontWeight={700} sx={{ mb: 1.5 }}>
                {t("Endpoints")} ({detail.endpoints?.length || 0})
              </Typography>
              <Stack spacing={1.5}>
                {detail.endpoints?.map((e, idx) => {
                  const route = e.route && typeof e.route === "object" ? e.route : {};
                  return (
                    <Paper key={e.id ?? idx} variant="outlined" sx={{ p: 2, borderRadius: 1.5 }}>
                      <Stack direction="row" justifyContent="space-between" alignItems="center" mb={1}>
                        <Typography variant="subtitle2">{e.name}</Typography>
                        <Chip size="small" variant="outlined" label={e.responseMode === "SCENE" ? t("Scene") : e.responseMode === "SCRIPT" ? t("Script") : e.responseMode} />
                      </Stack>
                      {e.route && (
                        <Box sx={{ typography: "caption", color: "text.secondary", fontFamily: "monospace", mb: 0.5 }}>
                          {route.method ? `${String(route.method)} ` : ""}{route.path ? String(route.path) : JSON.stringify(route)}
                        </Box>
                      )}
                      {e.scriptContent && (
                        <Box component="pre" sx={{ mt: 1, p: 1.5, borderRadius: 1, bgcolor: (theme) => theme.palette.mode === "dark" ? "grey.900" : "grey.100", overflow: "auto", fontSize: 12, fontFamily: "monospace" }}>
                          {e.scriptContent}
                        </Box>
                      )}
                      {e.scenes?.length > 0 && (
                        <Typography variant="caption" color="text.secondary">
                          {t("Scenes")}: {e.scenes.length}
                        </Typography>
                      )}
                    </Paper>
                  );
                })}
              </Stack>
            </Box>

            <Stack direction="row" spacing={1.5} justifyContent="flex-end" pt={2} borderTop={1} borderColor="divider">
              <Button onClick={() => setDetail(undefined)}>{t("Close")}</Button>
              {canWrite && (
                <Button variant="outlined" startIcon={<Iconify icon="eva:download-outline" size={20} />} onClick={() => doExport(detail)}>
                  {t("Export")}
                </Button>
              )}
              <Button onClick={() => { const d = detail; setDetail(undefined); openInstantiate(d); }} variant="contained" startIcon={<Iconify icon="solar:play-bold" size={20} />}>
                {t("Instantiate")}
              </Button>
            </Stack>
          </Box>
        )}
      </Drawer>

      <Dialog open={!!instantiate} onClose={busy ? undefined : () => setInstantiate(null)} fullWidth maxWidth="xs">
        <DialogTitle>{t("Instantiate template")}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} mt={1}>
            <TextField fullWidth label={t("Server name")} value={instName} onChange={(e) => setInstName(e.target.value)} disabled={busy} inputProps={{ maxLength: 128 }} />
            <TextField fullWidth label={t("Port")} value={instPort} onChange={(e) => setInstPort(e.target.value)} disabled={busy}
              error={!portValid} inputProps={{ inputMode: "numeric" }} />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button color="inherit" disabled={busy} onClick={() => setInstantiate(null)}>{t("Cancel")}</Button>
          <Button variant="contained" disabled={busy || !instName.trim() || !portValid} onClick={doInstantiate}>{busy ? t("Creating...") : t("Create")}</Button>
        </DialogActions>
      </Dialog>

      <Dialog open={!!renameTarget} onClose={renaming ? undefined : () => setRenameTarget(null)} fullWidth maxWidth="xs">
        <DialogTitle>{t("Rename template")}</DialogTitle>
        <DialogContent>
          <TextField
            autoFocus fullWidth margin="dense"
            label={t("Name")}
            value={renameName}
            error={!!renameError}
            helperText={renameError}
            inputProps={{ maxLength: 128 }}
            onChange={(e) => { setRenameName(e.target.value); if (renameError) setRenameError(""); }}
            onKeyDown={(e) => { if (e.key === "Enter" && renameName.trim()) submitRename(); }}
          />
        </DialogContent>
        <DialogActions>
          <Button color="inherit" disabled={renaming} onClick={() => setRenameTarget(null)}>{t("Cancel")}</Button>
          <Button variant="contained" disabled={renaming || !renameName.trim()} onClick={submitRename}>{renaming ? t("Saving...") : t("Save")}</Button>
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