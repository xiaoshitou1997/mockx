import { CellText } from '../../shared/components/CellText';
import { copyText } from "../../shared/utils/clipboard";
import { Iconify } from "../../components/iconify";
import {
  Alert, Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, IconButton, Paper, Stack,
  Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Tooltip, Typography,
} from "@mui/material";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useUrlPaging } from "../../shared/hooks/useUrlPaging";
import { apiKeyApi, ErrorCode } from "../../api";
import { useI18n } from "../../i18n";
import { usePageTitle } from "../../shared/usePageTitle";
import { LoadError, Page } from "../../shared/components/Page";
import { DateTimeCell } from "../../shared/components/DateTimeCell";
import { ConfirmDialog } from "../../shared/components/ConfirmDialog";
import { COL } from "../../shared/table-columns";
import { EmptyContent } from "../../shared/components/EmptyContent";
import { useGlobalDense } from "../../shared/useGlobalDense";
import { PaginationFooter } from "../../shared/components/PaginationFooter";
import { TableHeadSortable } from "../../shared/components/table/TableHeadSortable";
import { applySort, getComparator } from "../../shared/components/table/table-utils";
import { ListSkeleton } from "../../shared/components/ListSkeleton";
import { useNotification } from "../../shared/components/Notification";

type KeyRow = { id: number; name: string; keyPrefix: string; active: boolean; createdAt: string; lastUsedAt: string | null };
type CreatedKey = { id: number; name: string; key: string; message: string };

/** API 密钥页（US-13）：自助生成/查看/吊销调用平台开放 API 的凭证。
 *  安全语义：明文仅创建时展示一次；列表仅显示前缀掩码。 */
export default function ApiKeys() {
  const { t } = useI18n();
  usePageTitle(t("API keys"));
  const { notifySuccess, notifyDone, notifyError } = useNotification();
  // undefined=首帧加载中（骨架屏）；[] 仅表示加载完成后的真空态
  const [rows, setRows] = useState<KeyRow[] | undefined>(undefined);
  const [total, setTotal] = useState(0);
// Dense 紧凑行：全局配置（useGlobalDense，跨页生效）
const [dense, applyDense] = useGlobalDense();
  // 分页 ↔ URL 同步（统一规范 §3.9，2026-12-22）：刷新/分享不丢页
  const [paging, setPaging] = useUrlPaging();

  // 排序状态（密钥表：名称/创建时间）
  const [sort, setSort] = useState<{ order: "asc" | "desc"; orderBy: string }>({ order: "asc", orderBy: "name" });
  const handleSort = (id: string) => {
    setSort((cur) => (cur.orderBy === id ? { orderBy: id, order: cur.order === "asc" ? "desc" : "asc" } : { orderBy: id, order: "asc" }));
  };
  const sortedRows = useMemo(() => applySort(rows || [], getComparator(sort.order, sort.orderBy as keyof KeyRow)), [rows, sort]);
  const [createOpen, setCreateOpen] = useState(false);
  const [name, setName] = useState("");
  const [creating, setCreating] = useState(false);
  const [created, setCreated] = useState<CreatedKey | null>(null);
  const [copied, setCopied] = useState<"ok" | "manual" | null>(null);
  const keyInputRef = useRef<HTMLInputElement>(null);
  const [revokeTarget, setRevokeTarget] = useState<KeyRow | null>(null);
  const [revoking, setRevoking] = useState(false);
  const [purgeTarget, setPurgeTarget] = useState<KeyRow | null>(null);
  const [purging, setPurging] = useState(false);
  const [renameTarget, setRenameTarget] = useState<KeyRow | null>(null);
  const [renameName, setRenameName] = useState("");
  const [renameError, setRenameError] = useState("");
  const [renaming, setRenaming] = useState(false);
  const [createError, setCreateError] = useState("");
  const [loadFailed, setLoadFailed] = useState(false);

  const load = useCallback(() => {
    setLoadFailed(false);
    apiKeyApi.page(paging).then((d) => { setRows(d.items); setTotal(d.total); }).catch((e) => { setLoadFailed(true); notifyError(String(e?.message ?? e)); });
  }, [paging]);
  useEffect(() => { load(); }, [load]);

  const create = () => {
    if (!name.trim() || creating) return;
    setCreating(true);
    setCreateError("");
    apiKeyApi.create(name.trim())
      .then((created) => { setCreated(created); setName(""); load(); })
      .catch((e) => {
        const fe = (e?.fieldErrors || []).find((f: { field?: string }) => f?.field === "name");
        if (e?.code === ErrorCode.API_KEY_NAME_DUPLICATE || fe) setCreateError(fe?.message || String(e?.message ?? e));
        else notifyError(String(e?.message ?? e));
      })
      .finally(() => setCreating(false));
  };

  const submitRename = () => {
    if (!renameTarget || !renameName.trim() || renaming) return;
    setRenaming(true);
    setRenameError("");
    apiKeyApi.rename(renameTarget.id, renameName.trim())
      .then(() => { notifyDone(t("API key renamed.")); setRenameTarget(null); load(); })
      .catch((e) => {
        const fe = (e?.fieldErrors || []).find((f: { field?: string }) => f?.field === "name");
        if (e?.code === ErrorCode.API_KEY_NAME_DUPLICATE || fe) setRenameError(fe?.message || String(e?.message ?? e));
        else notifyError(String(e?.message ?? e));
      })
      .finally(() => setRenaming(false));
  };

  const doPurge = () => {
    if (!purgeTarget || purging) return;
    setPurging(true);
    apiKeyApi.purge(purgeTarget.id)
      .then(() => { notifyDone(t("API key deleted.")); setPurgeTarget(null); load(); })
      .catch((e) => notifyError(String(e?.message ?? e)))
      .finally(() => setPurging(false));
  };

  const copy = () => {
    if (!created) return;
    copyText(created.key).then((ok) => {
      if (ok) {
        setCopied("ok");
        setTimeout(() => setCopied(null), 2000);
        return;
      }
      // 剪贴板不可用（权限/焦点）：全选密钥让用户手动复制，绝不让「仅此一次」的密钥复制静默失败
      const range = document.createRange();
      if (keyInputRef.current) {
        range.selectNodeContents(keyInputRef.current);
        const sel = window.getSelection();
        sel?.removeAllRanges();
        sel?.addRange(range);
      }
      setCopied("manual");
    });
  };

  const revoke = () => {
    if (!revokeTarget || revoking) return;
    setRevoking(true);
    apiKeyApi.revoke(revokeTarget.id)
      .then(() => { notifyDone(t("API key revoked.")); setRevokeTarget(null); load(); })
      .catch((e) => notifyError(String(e?.message ?? e)))
      .finally(() => setRevoking(false));
  };

  return (
    <Page
      title={t("API keys")}

      action={
        <Button variant="contained" startIcon={<Iconify icon="eva:keypad-outline" size={20} />} onClick={() => { setCreateOpen(true); setCreated(null); setCopied(null); setCreateError(""); }}>
          {t("New API key")}
        </Button>
      }
    >
      <Stack spacing={2}>
        <Alert severity="info">
          {t("MCP: point your AI client (Claude Code, Cursor, ...) at <base>/mcp with header X-API-Key to use MockX tools")}
        {t("Keys authenticate scripts calling the platform API via the X-API-Key header. The full key is shown only once, right after creation.")}
        </Alert>
        {loadFailed && !rows?.length ? (
          <LoadError title={t("API keys")} onRetry={load} />
        ) : rows === undefined ? (
          <ListSkeleton rows={3} />
        ) : rows.length === 0 ? (
          <Paper variant="outlined" className="list-card">
            <EmptyContent
              title={t("No API keys yet")}
              description={t("Create a key to call the platform API from scripts or CI.")}
            />
          </Paper>
        ) : (
          <TableContainer component={Paper} variant="outlined" className="list-card">
            <Table size={dense ? "small" : "medium"} sx={{ tableLayout: "fixed" }}>
              <TableHeadSortable
                order={sort.order}
                orderBy={sort.orderBy}
                onSort={handleSort}
                headCells={[
                  { id: "name", label: t("Key name") },
                  { id: "keyPrefix", label: t("Key"), sortable: false },
                  { id: "active", label: t("Status"), width: COL.ENUM },
                  { id: "createdAt", label: t("Created at"), width: COL.DATETIME },
                  { id: "lastUsedAt", label: t("Last used"), sortable: false, width: COL.DATETIME },
                  { id: "actions", label: t("Actions"), align: "right", sortable: false },
                ]}
              />
              <TableBody>
                {sortedRows.map((row) => (
                  <TableRow key={row.id}>
                    <TableCell><CellText sx={{ fontWeight: 600 }}>{row.name}</CellText></TableCell>
                    <TableCell sx={{ fontFamily: "monospace" }}>{row.keyPrefix ? `${row.keyPrefix}***` : "mk_***"}</TableCell>
                    <TableCell>
                      <Chip size="small" label={row.active ? t("Active") : t("Revoked")} color={row.active ? "success" : "default"} />
                    </TableCell>
                    <TableCell><DateTimeCell value={row.createdAt} /></TableCell>
                    <TableCell>{row.lastUsedAt ? <DateTimeCell value={row.lastUsedAt} /> : <CellText sx={{ color: "text.secondary" }}>{t("Never used")}</CellText>}</TableCell>
                    <TableCell align="right">
                      {row.active ? (
                        <>
                          {/* 重命名=行内灰字 600 hover 主色（操作层级规范）；吊销/删除=危险操作 error */}
                          <Button size="small" sx={{ minWidth: 0, px: 1, fontWeight: 600, color: "text.secondary", "&:hover": { color: "primary.main", bgcolor: "action.hover" } }}
                            onClick={() => { setRenameTarget(row); setRenameName(row.name); setRenameError(""); }}>{t("Rename")}</Button>
                          <Button size="small" color="error" onClick={() => setRevokeTarget(row)}>{t("Revoke")}</Button>
                        </>
                      ) : (
                        <Button size="small" color="error" onClick={() => setPurgeTarget(row)}>{t("Delete")}</Button>
                      )}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </TableContainer>
        )}
        {rows !== undefined && rows.length > 0 && (
          <PaginationFooter total={total} page={paging.page} size={paging.size} onChange={(page, size) => setPaging({ page, size })} />
        )}
        <Paper className="list-card" sx={{ p: 2 }}>
          <Typography variant="subtitle2" gutterBottom>{t("Usage")}</Typography>
          <Typography component="pre" variant="body2" sx={{ fontFamily: "monospace", bgcolor: "action.hover", p: 1.5, borderRadius: 1, overflowX: "auto", m: 0 }}>
{`curl <base>/api/servers -H "X-API-Key: mk_***"`}
          </Typography>
        </Paper>
      </Stack>

      <Dialog open={createOpen} onClose={() => { setCreateOpen(false); }} fullWidth maxWidth="xs">
        <DialogTitle>{created ? t("API key created") : t("New API key")}</DialogTitle>
        <DialogContent>
          {created ? (
            <Stack spacing={2} sx={{ mt: 1 }}>
              <Alert severity="warning">{t("Copy it now. This key will not be shown again.")}</Alert>
              {/* 密钥展示=代码块形态（非输入框）：monospace 等宽、可换行、浅底、右上角行内复制（HLD §6 代码块语义） */}
              <Box
                sx={{
                  position: "relative", px: 1.75, py: 1.25, pr: 5.5, borderRadius: 1.5,
                  bgcolor: (theme) => (theme.palette.mode === "light" ? "grey.100" : "grey.800"),
                  fontFamily: "monospace", fontSize: 13, lineHeight: 1.8, wordBreak: "break-all",
                  userSelect: "all",
                }}
              >
                <span ref={keyInputRef as React.RefObject<HTMLSpanElement>}>{created.key}</span>
                <Tooltip title={copied === "ok" ? t("Copied!") : t("Copy key")}>
                  <IconButton
                    size="small"
                    onClick={copy}
                    aria-label={t("Copy key")}
                    sx={{ position: "absolute", top: 6, right: 6 }}
                  >
                    <Iconify icon={copied === "ok" ? "eva:checkmark-outline" : "eva:copy-outline"} size={18} />
                  </IconButton>
                </Tooltip>
              </Box>
              {copied === "manual" && <Alert severity="info">{t("Auto-copy failed. The key is selected — press Ctrl+C to copy.")}</Alert>}
              <Button variant="contained" startIcon={<Iconify icon="eva:copy-outline" size={20} />} onClick={copy}>
                {copied === "ok" ? t("Copied!") : t("Copy key")}
              </Button>
            </Stack>
          ) : (
            <TextField
              autoFocus margin="dense" fullWidth
              inputProps={{ maxLength: 64 }}
              label={t("Key name")}
              value={name}
              error={!!createError}
              helperText={createError}
              onChange={(e) => { setName(e.target.value); if (createError) setCreateError(""); }}
              onKeyDown={(e) => { if (e.key === "Enter" && name.trim()) create(); }}
            />
          )}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setCreateOpen(false)}>{created ? t("Close") : t("Cancel")}</Button>
          {!created && (
            <Button variant="contained" disabled={!name.trim() || creating} onClick={create}>
              {creating ? t("Creating...") : t("Create key")}
            </Button>
          )}
        </DialogActions>
      </Dialog>

      <ConfirmDialog
        open={!!revokeTarget}
        destructive
        pending={revoking}
        title={t("Revoke API key")}
        confirmLabel={t("Revoke")}
        onClose={() => setRevokeTarget(null)}
        onConfirm={revoke}
      >
        {`${t("Revoke this key? Scripts using it will stop working immediately.")}（${revokeTarget?.name}）`}
      </ConfirmDialog>

      <Dialog open={!!renameTarget} onClose={() => setRenameTarget(null)} fullWidth maxWidth="xs">
        <DialogTitle>{t("Rename API key")}</DialogTitle>
        <DialogContent>
          <TextField
            autoFocus margin="dense" fullWidth
            inputProps={{ maxLength: 64 }}
            label={t("Key name")}
            value={renameName}
            error={!!renameError}
            helperText={renameError}
            onChange={(e) => { setRenameName(e.target.value); if (renameError) setRenameError(""); }}
            onKeyDown={(e) => { if (e.key === "Enter" && renameName.trim()) submitRename(); }}
          />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setRenameTarget(null)}>{t("Cancel")}</Button>
          <Button variant="contained" disabled={!renameName.trim() || renaming} onClick={submitRename}>
            {renaming ? t("Saving...") : t("Save")}
          </Button>
        </DialogActions>
      </Dialog>

      <ConfirmDialog
        open={!!purgeTarget}
        destructive
        pending={purging}
        title={t("Delete API key")}
        confirmLabel={t("Delete")}
        onClose={() => setPurgeTarget(null)}
        onConfirm={doPurge}
      >
        {`${t("Deleting removes this key's record from the list. This cannot be undone.")}（${purgeTarget?.name}）`}
      </ConfirmDialog>
    </Page>
  );
}
