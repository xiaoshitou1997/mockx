import { Iconify } from "../../components/iconify";
import { useRequestSequence } from "../../shared/hooks/useRequestSequence";
import { Alert, Box, Button, Chip, CircularProgress, Dialog, Skeleton, DialogActions, DialogContent, DialogTitle, FormControl, ToggleButton, ToggleButtonGroup, IconButton, InputAdornment, InputLabel, Link, Menu, MenuItem, Paper, Select, Stack, TextField, Typography } from "@mui/material";
import { useEffect, useRef, useState } from "react";
import { useLocation, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { AgentRun, attachmentApi, conversationApi, Endpoint, endpointApi, MockPlan, serverApi, Server, UserConversation } from "../../api";
import { useAuth } from "../../auth";
import { useI18n } from "../../i18n";
import { shortDateTime, LoadError, notify, Page } from "../../shared/components/Page";
import { ListSkeleton } from "../../shared/components/ListSkeleton";
import { EmptyContent } from "../../shared/components/EmptyContent";
import { varAlpha } from "../../theme";
import { useNotification } from "../../shared/components/Notification";
import { ConfirmDialog } from "../../shared/components/ConfirmDialog";
import { usePageTitle } from "../../shared/usePageTitle";
import { useDictValues } from "../../shared/useDictValues";
import { useUnsavedGuard } from "../../shared/useUnsavedGuard";

type StoredAttachment = { id: number; name: string; contentType?: string; sizeBytes?: number };
type StoredMessage = {
  id: number;
  role: "user" | "assistant";
  content: string;
  attachments?: StoredAttachment[];
};
type PendingMessage = {
  id: string;
  role: "user";
  content: string;
  files: File[];
  pending: true;
  failed?: boolean;
};
type ChatMessage = StoredMessage | PendingMessage;

type AttachmentPreviewProps = {
  attachment: StoredAttachment | File;
  pending?: boolean;
};

const isImage = (contentType: string) => contentType.startsWith("image/");
const isPdf = (contentType: string, name: string) => contentType === "application/pdf" || name.toLowerCase().endsWith(".pdf");
const attachmentType = (attachment: StoredAttachment | File) => attachment instanceof File ? attachment.type : attachment.contentType || "";
const attachmentSize = (attachment: StoredAttachment | File) => attachment instanceof File ? attachment.size : attachment.sizeBytes;
const readableSize = (size: number | undefined) => {
  if (size === undefined) return "";
  if (size < 1024) return `${size} B`;
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(size < 10 * 1024 ? 1 : 0)} KB`;
  return `${(size / (1024 * 1024)).toFixed(1)} MB`;
};

function AttachmentPreview({ attachment, pending = false }: AttachmentPreviewProps) {
  const { t } = useI18n();
  const { notifyError } = useNotification();
  const notifyErrorRef = useRef(notifyError);
  const previewErrorShown = useRef(false);
  const [url, setUrl] = useState<string>();
  const [previewFailed, setPreviewFailed] = useState(false);
  const [imageOpen, setImageOpen] = useState(false);
  const contentType = attachmentType(attachment);
  const image = isImage(contentType);
  const pdf = isPdf(contentType, attachment.name);

  useEffect(() => { notifyErrorRef.current = notifyError; }, [notifyError]);

  useEffect(() => {
    if (!image && !pdf) return;
    previewErrorShown.current = false;
    setUrl(undefined);
    setPreviewFailed(false);
    let objectUrl: string | undefined;
    let active = true;
    const createPreview = async () => {
      try {
        const blob = pending ? attachment as File : await attachmentApi.content((attachment as StoredAttachment).id);
        const nextUrl = URL.createObjectURL(blob);
        if (active) {
          objectUrl = nextUrl;
          setUrl(nextUrl);
        } else {
          URL.revokeObjectURL(nextUrl);
        }
      } catch (error) {
        if (active) {
          setPreviewFailed(true);
          if (!previewErrorShown.current) {
            previewErrorShown.current = true;
            notifyErrorRef.current(error instanceof Error ? error.message : String(error));
          }
        }
      }
    };
    createPreview();
    return () => {
      active = false;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [attachment, image, pdf, pending]);

  const download = async () => {
    try {
      const blob = pending ? attachment as File : await attachmentApi.content((attachment as StoredAttachment).id);
      const objectUrl = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = objectUrl;
      link.download = attachment.name;
      link.click();
      URL.revokeObjectURL(objectUrl);
    } catch (error) {
      notifyError(error instanceof Error ? error.message : String(error));
    }
  };
  const meta = [contentType || t("File"), readableSize(attachmentSize(attachment))].filter(Boolean).join(" · ");
  if (image) return <>
    <button type="button" className="attachment-card attachment-image" onClick={() => url ? setImageOpen(true) : undefined} disabled={!url} aria-label={t("Open image {name}", { name: attachment.name })}>
      {url ? <img src={url} alt={attachment.name} /> : <Box className="attachment-preview-loading"><CircularProgress size={18} /></Box>}
      <span className="attachment-name">{attachment.name}</span>
    </button>
    <Dialog open={imageOpen} onClose={() => setImageOpen(false)} maxWidth="lg" aria-labelledby={`attachment-image-${attachment.name}`}>
      <DialogTitle id={`attachment-image-${attachment.name}`}>{attachment.name}</DialogTitle>
      <DialogContent className="attachment-image-dialog-content">{url && <img className="attachment-image-full" src={url} alt={attachment.name} />}</DialogContent>
    </Dialog>
  </>;
  if (pdf) return <div className="attachment-card attachment-pdf" aria-label={t("PDF attachment {name}", { name: attachment.name })}>
    <div className="attachment-pdf-preview">
      {url ? <object data={`${url}#page=1&view=FitH`} type="application/pdf" aria-label={t("PDF preview for {name}", { name: attachment.name })}><span>{t("PDF preview unavailable")}</span></object> : <Box className="attachment-preview-loading">{previewFailed ? <Typography variant="caption">{t("PDF preview unavailable")}</Typography> : <CircularProgress size={18} />}</Box>}
    </div>
    <div className="attachment-details"><Iconify icon="eva:file-text-outline" size={24} sx={{ color: "error.main" }} /><span className="attachment-name">{attachment.name}</span><span className="attachment-meta">{meta}</span></div>
    <Button size="small" onClick={download}>{t("Download attachment")}</Button>
  </div>;
  return <button type="button" className="attachment-card attachment-document" onClick={download} aria-label={t("Download attachment {name}", { name: attachment.name })}>
    {contentType.startsWith("text/") ? <Iconify icon="eva:file-text-outline" size={24} /> : <Iconify icon="eva:file-outline" size={24} />}
    <span className="attachment-details"><span className="attachment-name">{attachment.name}</span><span className="attachment-meta">{meta}</span></span>
  </button>;
}

function ConversationScope({ conversation: c }: { conversation: UserConversation }) {
  const { t } = useI18n();
  // 范围 = 小标签（用户裁决 2026-12-14：列表项主=标题，serverName 至多小标签），单行省略；归档尾缀
  const isScene = Boolean(c.endpointId);
  const label = isScene ? (c.endpointName || t("Endpoint #{id}", { id: c.endpointId ?? 0 })) : c.serverName;
  return (
    <Stack direction="row" spacing={0.5} alignItems="center" sx={{ minWidth: 0, flexShrink: 1 }}>
      <Box sx={{
        maxWidth: "100%", px: 0.5, borderRadius: 0.5, fontSize: 12, lineHeight: "16px",
        bgcolor: (theme) => varAlpha(theme.palette.grey[500], 0.08), color: "text.secondary",
        whiteSpace: "nowrap", overflow: "hidden", textOverflow: "ellipsis",
      }}>{label}</Box>
      {c.status === "ARCHIVED" && <Box sx={{ fontSize: 12, lineHeight: "16px", color: "text.secondary", whiteSpace: "nowrap" }}>· {t("Archived")}</Box>}
    </Stack>
  );
}
/** 渐进式分页（ChatGPT 式历史列表）：每页固定 20 条，「加载更多」追加下一页；编号分页留给业务数据表。 */
const CONV_PAGE_SIZE = 20;
type ConversationListQuery = { keyword: string };
const conversationQueryFromParams = (params: URLSearchParams): ConversationListQuery => ({
  keyword: params.get("keyword") || "",
});

/** 对话双栏工作台（minimals chat 版式）：左栏会话列表 + 右栏消息线程。
 *  /conversations 与 /conversations/:id 共用同一实例（:id 即选中项），切换选中不重挂载、列表搜索/筛选/页码保留；
 *  md 以下回退单栏形态（列表 ⇄ 线程）。 */
export function Conversations() {
  const { locale, t } = useI18n();
  usePageTitle(t("Conversations"));
  // R1' RBAC 退役：对话写权限点已删，全部登录用户可对话（业务约束在 Service 层）
  const canConverse = true;
  const nav = useNavigate();
  const location = useLocation();
  const routeId = useParams().id;
  const selectedId = routeId ? Number(routeId) : undefined;
  const [rows, setRows] = useState<UserConversation[]>();
  const conversationQueryToParams = (q: ConversationListQuery): URLSearchParams => {
    const params = new URLSearchParams();
    if (q.keyword) params.set("keyword", q.keyword);
    return params;
  };
  const [listSearchParams, setListSearchParams] = useSearchParams();
  const [query, setQuery] = useState<ConversationListQuery>(() => conversationQueryFromParams(listSearchParams));
  // 查询状态同步到 URL（replace，不堆历史），刷新/分享可复原
  useEffect(() => { setListSearchParams(conversationQueryToParams(query), { replace: true }); }, [query, setListSearchParams]);
  const [search, setSearch] = useState("");
  const [total, setTotal] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [servers, setServers] = useState<Server[]>([]);
  const [endpoints, setEndpoints] = useState<Endpoint[]>([]);
  const [creating, setCreating] = useState(false);
  const [creatingConversation, setCreatingConversation] = useState(false);
  const [form, setForm] = useState({ title: "", serverId: "", target: "endpoint", endpointId: "" });
  const [renaming, setRenaming] = useState<{ id: number; title: string; original: string }>();
  const [deleting, setDeleting] = useState<UserConversation>();
  // 列表项行内操作菜单（规范 D2：与线程头菜单同构）
  const [itemMenu, setItemMenu] = useState<{ anchor: HTMLElement; conversation: UserConversation }>();
  const [mutating, setMutating] = useState(false);
  const { notifyError, notifySuccess, notifyDone } = useNotification();
  const [loadFailed, setLoadFailed] = useState(false);
  // 请求序号：连续筛选/翻页时丢弃过期响应，避免旧结果覆盖新结果（同 Servers 列表约定）
  const { begin, isCurrent } = useRequestSequence();
  // 右栏线程刷新序号：重命名/归档等列表侧操作完成后线程头部状态同步
  const [threadReload, setThreadReload] = useState(0);
  const load = () => {
    const sequence = begin();
    setLoadFailed(false);
    notify(conversationApi.page({ page: 1, size: CONV_PAGE_SIZE, keyword: query.keyword }).then((data) => {
      if (!isCurrent(sequence)) return;
      setRows(data.items);
      setTotal(data.total);
    }), () => {}, (message) => { if (isCurrent(sequence)) notifyError(message); }, () => { if (isCurrent(sequence)) setLoadFailed(true); });
  };
  // 渐进式「加载更多」：追加下一页并按请求序号丢弃过期响应
  const loadMore = () => {
    if (!rows || loadingMore) return;
    setLoadingMore(true);
    const sequence = begin();
    notify(conversationApi.page({ page: Math.floor(rows.length / CONV_PAGE_SIZE) + 1, size: CONV_PAGE_SIZE, keyword: query.keyword }).then((data) => {
      if (!isCurrent(sequence)) return;
      setRows((current) => [...(current || []), ...data.items]);
      setTotal(data.total);
    }).finally(() => setLoadingMore(false)), () => {}, (message) => { if (isCurrent(sequence)) notifyError(message); });
  };
  useEffect(() => { load(); }, [query]);
  useEffect(() => {
    const query = new URLSearchParams(location.search);
    const serverId = query.get("serverId") || "";
    const target = query.get("target") === "scene" ? "scene" : "endpoint";
    const endpointId = query.get("endpointId") || "";
    if (serverId) {
      setForm({
        title: target === "scene" ? t("Scene design") : t("Endpoint design"),
        serverId,
        target,
        endpointId,
      });
      setCreating(true);
    }
  }, [location.search]);
  useEffect(() => {
    if (creating) {
      notify(serverApi.page({ page: 1, size: 50 }).then((data) => setServers(data.items)), () => {}, notifyError);
    }
  }, [creating]);
  useEffect(() => {
    if (form.target === "scene" && form.serverId) {
      notify(endpointApi.page(Number(form.serverId), { page: 1, size: 50 }).then((data) => setEndpoints(data.items)), () => {}, notifyError);
    } else {
      setEndpoints([]);
    }
  }, [form.serverId, form.target]);
  const openCreate = () => {
    setForm({ title: t("Endpoint design"), serverId: "", target: "endpoint", endpointId: "" });
    setCreating(true);
  };
  const create = () => {
    if (!form.title.trim() || !form.serverId || (form.target === "scene" && !form.endpointId)) return;
    setCreatingConversation(true);
    const work = form.target === "scene"
      ? conversationApi.createEndpointConversation(Number(form.endpointId), { title: form.title.trim() })
      : conversationApi.createServerConversation(Number(form.serverId), { title: form.title.trim() });
    notify(work.then((conversation) => { setCreating(false); nav(`/conversations/${conversation.id}`); }).finally(() => setCreatingConversation(false)), () => {}, notifyError);
  };
  useEffect(() => {
    const timer = window.setTimeout(() => setQuery({ keyword: search.trim() }), 250);
    return () => window.clearTimeout(timer);
  }, [search]);
  const mutate = (work: Promise<unknown>, message: string, done?: () => void, tone: 'success' | 'done' = 'success') => {
    setMutating(true);
    notify(work.then(() => {
      tone === 'done' ? notifyDone(message) : notifySuccess(message);
      done?.();
      load();
    }).finally(() => setMutating(false)), () => {}, notifyError);
  };
  const commitRename = () => {
    if (!renaming) return;
    const next = renaming.title.trim();
    if (!next || next === renaming.original) { setRenaming(undefined); return; }
    mutate(conversationApi.rename(renaming.id, next), t("Conversation renamed."), () => {
      setRenaming(undefined);
      setThreadReload((n) => n + 1);
    });
  };
  const archive = (conversation: UserConversation) => mutate(
    conversation.status === "ACTIVE" ? conversationApi.archive(conversation.id) : conversationApi.restore(conversation.id),
    conversation.status === "ACTIVE" ? t("Conversation archived.") : t("Conversation restored."),
    () => setThreadReload((n) => n + 1),
  );
  const remove = (conversation: UserConversation) => {
    if (!conversation) return;
    mutate(conversationApi.remove(conversation.id), t("Conversation deleted."), () => {
      setDeleting(undefined);
      if (selectedId === conversation.id) nav("/conversations");
    }, 'done');
  };
  if (!rows) {
    return loadFailed ? (
      <LoadError title={t("Conversations")} onRetry={load} />
    ) : (
      <Paper variant="outlined" className="list-card" sx={{ p: 1.5 }}>
        <Skeleton variant="rounded" height={40} sx={{ mb: 1.5 }} />
        <ListSkeleton rows={7} />
      </Paper>
    );
  }
  return <Page title={t("Conversations")} action={<Stack direction="row" spacing={1}><Button onClick={load}>{t("Refresh")}</Button>{canConverse && <Button variant="contained" startIcon={<Iconify icon="eva:plus-outline" size={20} />} onClick={openCreate}>{t("New conversation")}</Button>}</Stack>}>
    <Box className="conversations-split" sx={{ display: "grid", gridTemplateColumns: { xs: "1fr", md: "340px minmax(0, 1fr)" }, gap: 2, height: { xs: "auto", md: "calc(100vh - 217px)" /* 217=头部73+main pt8+面包屑64+mb24+main pb48；200 旧值少 17px 致整页滚动 */ }, minHeight: { md: 620 } }}>
      {/* 左栏：搜索 + 状态 + 会话列表 + 分页（md 以下选中线程时让位给右栏） */}
      <Paper variant="outlined" className="list-card conversations-pane" sx={{ p: 1.5, display: { xs: selectedId ? "none" : "flex", md: "flex" }, flexDirection: "column", height: { xs: "auto", md: "100%" }, overflow: "hidden" }}>
        <TextField
          fullWidth
          placeholder={t("Search conversations")}
          value={search}
          onChange={(event) => setSearch(event.target.value)}
          slotProps={{
            input: { startAdornment: <InputAdornment position="start"><Iconify icon="eva:search-outline" size={20} sx={{ color: "text.disabled" }} /></InputAdornment> },
            htmlInput: { "aria-label": t("Search conversations") },
          }}
        />
        <Box className="conversations-list" sx={{ mt: 1, flex: "1 1 auto", overflowY: "auto", minHeight: 0 }}>
          {!rows.length && <Box sx={{ px: 2, py: 4, textAlign: "center" }}>
            <Typography variant="body2" color="text.secondary">{query.keyword ? t("No conversations match these filters.") : t("No conversations")}</Typography>
          </Box>}
          {rows.map((conversation) => {
            const selected = conversation.id === selectedId;
            return (
              <Box
                key={conversation.id}
                className={selected ? "conversation-item selected" : "conversation-item"}
                onClick={() => { if (!selected) nav(`/conversations/${conversation.id}`); }}
                sx={{
                  px: 1.5, py: 1, mb: 0.5, borderRadius: 1.5, cursor: "pointer",
                  opacity: conversation.status === "ARCHIVED" ? 0.6 : 1,
                  bgcolor: (theme) => selected ? (theme.palette.mode === "dark" ? varAlpha(theme.palette.primary.main, 0.16) : "primary.lighter") : "transparent",
                  "&:hover": { bgcolor: (theme) => selected ? (theme.palette.mode === "dark" ? varAlpha(theme.palette.primary.main, 0.24) : "primary.lighter") : "action.hover" },
                  // 行内操作（规范 D2/G6）：⋮ 绝对定位 hover 浮现（opacity 过渡，不改行几何）；时间淡出让位；触屏常显
                  "& .conversation-more": { position: "absolute", right: 0, top: "50%", transform: "translateY(-50%)", opacity: 0, pointerEvents: "none", transition: (t) => t.transitions.create("opacity", { duration: t.transitions.duration.shortest, easing: t.transitions.easing.easeOut }) },
                  "&:hover .conversation-more": { opacity: 1, pointerEvents: "auto" },
                  "& .conversation-time": { transition: (t) => t.transitions.create("opacity", { duration: t.transitions.duration.shortest, easing: t.transitions.easing.easeOut }) },
                  "&:hover .conversation-time": { opacity: 0 },
                  "@media (hover: none)": { "& .conversation-more": { opacity: 1, pointerEvents: "auto" } },
                }}
              >
                <Stack direction="row" alignItems="center" spacing={1}>
                  {renaming?.id === conversation.id ? (
                    <TextField autoFocus fullWidth size="small" value={renaming.title}
                      onChange={(event) => setRenaming({ id: conversation.id, title: event.target.value, original: renaming.original })}
                      onClick={(event) => event.stopPropagation()}
                      onKeyDown={(event) => { if (event.key === "Enter") commitRename(); if (event.key === "Escape") setRenaming(undefined); }}
                      onBlur={commitRename}
                      inputProps={{ maxLength: 128, "aria-label": t("Rename conversation") }}
                      sx={{ flex: 1, minWidth: 0, "& .MuiInputBase-input": { py: 0.25, fontWeight: 600 } }}
                    />
                  ) : (
                    <Typography variant="subtitle2" noWrap sx={{ flex: 1, minWidth: 0 }}>{conversation.title}</Typography>
                  )}
                  <Box sx={{ position: "relative", display: "flex", alignItems: "center", flexShrink: 0 }}>
                    <Typography variant="caption" color="text.secondary" className="conversation-time" sx={{ whiteSpace: "nowrap" }}>{shortDateTime(conversation.updatedAt, locale)}</Typography>
                    {canConverse && <IconButton size="small" className="conversation-more" aria-label={t("Actions for {name}", { name: conversation.title })}
                      onClick={(event) => { event.stopPropagation(); setItemMenu({ anchor: event.currentTarget, conversation }); }} sx={{ width: 26, height: 26 }}>
                      <Iconify icon="eva:more-vertical-fill" size={16} />
                    </IconButton>}
                  </Box>
                </Stack>
                <ConversationScope conversation={conversation} />
              </Box>
            );
          })}
          {rows.length < total && <Box sx={{ display: "flex", justifyContent: "center", py: 0.5 }}>
            <Button disabled={loadingMore} onClick={loadMore}>{loadingMore ? t("Loading…") : t("Load more")}</Button>
          </Box>}
        </Box>
        {itemMenu && (
          <Menu anchorEl={itemMenu.anchor} open onClose={() => setItemMenu(undefined)} disableRestoreFocus>
            <MenuItem onClick={() => { const c = itemMenu.conversation; setItemMenu(undefined); setRenaming({ id: c.id, title: c.title, original: c.title }); }}>{t("Rename")}</MenuItem>
            <MenuItem onClick={() => { const c = itemMenu.conversation; setItemMenu(undefined); archive(c); }}>{itemMenu.conversation.status === "ACTIVE" ? t("Archive") : t("Restore")}</MenuItem>
            <MenuItem onClick={() => { const c = itemMenu.conversation; setItemMenu(undefined); setDeleting(c); }} sx={{ color: "error.main" }}>{t("Delete")}</MenuItem>
          </Menu>
        )}
      </Paper>
      {/* 右栏：线程或空态引导（动线：主操作区在右） */}
      <Box sx={{ display: { xs: selectedId ? "block" : "none", md: "block" }, minWidth: 0, height: { xs: "auto", md: "100%" } }}>
        {selectedId
          ? <ConversationThread key={`${selectedId}-${threadReload}`} id={selectedId} canConverse={canConverse} />
          : <Paper variant="outlined" className="section" sx={{ display: "flex", flexDirection: "column", alignItems: "center", justifyContent: "center", height: "100%", minHeight: 420, p: 4 }}>
            <EmptyContent
              title={t("Select a conversation")}
              description={t("Start a conversation to create endpoints or design scenes.")}
              action={canConverse && <Button variant="contained" color="inherit" startIcon={<Iconify icon="eva:plus-outline" size={20} />} onClick={openCreate}>{t("New conversation")}</Button>}
            />
          </Paper>}
      </Box>
    </Box>
    <Dialog open={creating} onClose={creatingConversation ? undefined : () => setCreating(false)} fullWidth maxWidth="sm">
      <DialogTitle>{t("New conversation")}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} mt={1}>
          <TextField fullWidth label={t("Title")} value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} inputProps={{ maxLength: 128 }} />
          {/* 短字段配对双列（HLD §6.1 规则 5） */}
          <Box sx={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 2 }}>
            <FormControl>
              <InputLabel shrink>{t("Server")}</InputLabel>
              <Select label={t("Server")} value={form.serverId} displayEmpty disabled={!servers.length}
                renderValue={(value) => {
                  const picked = servers.find((server) => String(server.id) === value);
                  return picked
                    ? <Typography variant="body2" noWrap sx={{ maxWidth: 300 }}>{picked.name}</Typography>
                    : <Typography variant="body2" color="text.disabled">{t("Select a server")}</Typography>;
                }}
                onChange={(e) => setForm({ ...form, serverId: String(e.target.value), endpointId: "" })}>
                <MenuItem value="" disabled sx={{ display: "none" }} />
                {servers.map((server) => <MenuItem key={server.id} value={String(server.id)}><Typography variant="body2" noWrap sx={{ maxWidth: 300 }}>{server.name}</Typography></MenuItem>)}
              </Select>
            </FormControl>
            <FormControl>
              <InputLabel>{t("Target")}</InputLabel>
              <Select label={t("Target")} value={form.target} onChange={(e) => { const target = String(e.target.value); setForm({ ...form, target, endpointId: "", title: form.title || (target === "scene" ? t("Scene design") : t("Endpoint design")) }); }}>
                <MenuItem value="endpoint">{t("Create endpoint")}</MenuItem>
                <MenuItem value="scene">{t("Design scenes")}</MenuItem>
              </Select>
            </FormControl>
          </Box>
          {/* 冷启动指引：工作区无服务器时创建恒禁用，必须给出路（表单规范：辅助链接） */}
          {!servers.length && <Alert severity="info">{t("No servers in this workspace yet.")}{" "}<Link href="/servers" onClick={(event) => { event.preventDefault(); setCreating(false); nav("/servers"); }}>{t("Create a server first")}</Link></Alert>}
          {form.target === "scene" && <FormControl disabled={!form.serverId}>
            <InputLabel shrink>{t("Endpoint")}</InputLabel>
            <Select label={t("Endpoint")} value={form.endpointId} displayEmpty
              renderValue={(value) => {
                const picked = endpoints.find((endpoint) => String(endpoint.id) === value);
                return picked
                  ? <Typography variant="body2" noWrap>{picked.name}</Typography>
                  : <Typography variant="body2" color="text.disabled">{t("Select an endpoint")}</Typography>;
              }}
              onChange={(e) => setForm({ ...form, endpointId: String(e.target.value) })}>
              <MenuItem value="" disabled sx={{ display: "none" }} />
              {endpoints.map((endpoint) => <MenuItem key={endpoint.id} value={String(endpoint.id)}>{endpoint.name}</MenuItem>)}
            </Select>
          </FormControl>}
        </Stack>
      </DialogContent>
      <DialogActions className="dialog-actions">
        <Button disabled={creatingConversation} onClick={() => setCreating(false)}>{t("Cancel")}</Button>
        <Button variant="contained" disabled={creatingConversation || !form.title.trim() || !form.serverId || (form.target === "scene" && !form.endpointId)} onClick={create}>{creatingConversation ? t("Creating...") : t("Create")}</Button>
      </DialogActions>
    </Dialog>
    <ConfirmDialog open={Boolean(deleting)} title={t("Delete conversation")} destructive pending={mutating} confirmLabel={t("Delete")} onClose={() => setDeleting(undefined)} onConfirm={() => deleting && remove(deleting)}>
      {t("Delete conversation {name}? This cannot be undone.", { name: deleting?.title || "" })}
    </ConfirmDialog>
  </Page>;
}
const agentStatusText = (status: string, t: (key: string) => string) =>
  ({ RUNNING: t("Running"), BUILDING: t("Building"), COMPLETED: t("Completed"), FAILED: t("Failed"), CANCELLED: t("Cancelled"), BLOCKED: t("Blocked"), DRAFT: t("Draft"), APPLIED: t("Applied") } as Record<string, string>)[status] || status;

/** 右栏线程：头部（标题/作用域/操作菜单）+ 消息流 + composer。 */
function ConversationThread({ id, canConverse }: { id: number; canConverse: boolean }) {
  const { t } = useI18n();
  const nav = useNavigate();
  const [conversation, setConversation] = useState<UserConversation>();
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [agentRun, setAgentRun] = useState<AgentRun | null>();
  const runActive = agentRun?.status === "RUNNING";
  const [mockPlan, setMockPlan] = useState<MockPlan | null>();
  const [prompt, setPrompt] = useState("");
  // 未保存离开守卫（HLD §6.12 族 4）：草稿非空即脏
  useUnsavedGuard(Boolean(prompt.trim()));
  // Agent 执行中禁止再发消息：后端 43006 互斥守卫 + 前端同款约束（2026-09-15 走查裁决）
  const [agentMode, setAgentMode] = useState<'PLAN' | 'BUILD'>('PLAN');
  const [attachments, setAttachments] = useState<File[]>([]);
  const [sending, setSending] = useState(false);
  const { notifyError } = useNotification();
  const [loadFailed, setLoadFailed] = useState(false);
  // 消息分页：后端按 id 倒序（第 1 页 = 最新，size 上限 100），前端反转后按时间正序渲染
  const MSG_PAGE_SIZE = 50;
  // 挂载加载态：切会话重挂载时显示消息形骨架，避免右栏「白板→消息墙」硬切（2026-12-22 体验治理）
  const [threadLoading, setThreadLoading] = useState(true);
  const [msgTotal, setMsgTotal] = useState(0);
  const [msgPage, setMsgPage] = useState(1);
  const [loadingMore, setLoadingMore] = useState(false);
  usePageTitle(conversation?.title);
  const load = () => {
    setLoadFailed(false);
    notify(
      Promise.all([conversationApi.get(id), conversationApi.messages(id, 1, MSG_PAGE_SIZE), conversationApi.latestAgentRun(id), conversationApi.latestMockPlan(id)]).then(([loadedConversation, loadedMessages, loadedRun, loadedPlan]) => {
        setConversation(loadedConversation);
        setMessages([...loadedMessages.items].reverse());
        setMsgTotal(loadedMessages.total);
        setMsgPage(1);
        setAgentRun(loadedRun);
        setMockPlan(loadedPlan);
        setThreadLoading(false);
      }),
      () => {},
      notifyError,
      () => setLoadFailed(true),
    );
  };
  // 刷新：按已加载体积整窗重取（页界可能因新消息漂移，逐页合并不可靠），仍然反转归正序
  const reloadMessages = () => {
    const want = Math.max(messages.length, MSG_PAGE_SIZE);
    const pages = Math.ceil(want / 100);
    return Promise.all(Array.from({ length: pages }, (_, i) => conversationApi.messages(id, i + 1, 100)))
      .then((pagesData) => {
        setMsgTotal(pagesData[0]?.total ?? 0);
        setMessages([...pagesData.flatMap((d) => d.items)].reverse());
        setMsgPage(pages);
      });
  };
  const loadOlder = () => {
    if (loadingMore) return;
    setLoadingMore(true);
    notify(conversationApi.messages(id, msgPage + 1, MSG_PAGE_SIZE).then((d) => {
      setMessages((current) => [...[...d.items].reverse(), ...current]);
      setMsgPage((p) => p + 1);
      setMsgTotal(d.total);
    }).finally(() => setLoadingMore(false)), () => {}, notifyError);
  };
  useEffect(() => { load(); }, [id]);
  // RUNNING 轮询（2026-12-21 方案 A 裁决）：执行态实时步进，完成即整窗终刷并停表
  useEffect(() => {
    if (agentRun?.status !== "RUNNING") return;
    const timer = setInterval(() => {
      conversationApi.latestAgentRun(id).then((run) => {
        setAgentRun(run);
        if (!run || run.status !== "RUNNING") load();
      }).catch(() => {});
    }, 2000);
    return () => clearInterval(timer);
  }, [agentRun?.status, id]);
  const send = (temporaryMessage?: PendingMessage) => {
    if (sending) return;
    if (agentRun?.status === "RUNNING") { notifyError(t("Agent is running. Sending is disabled until it finishes.")); return; }
    const message = temporaryMessage || (() => {
      const content = prompt;
      const files = attachments;
      if (!content.trim() && !files.length) return undefined;
      return {
        id: `local-${Date.now()}-${Math.random().toString(36).slice(2)}`,
        role: "user" as const,
        content,
        files,
        pending: true as const,
      };
    })();
    if (!message) return;
    if (temporaryMessage) {
      setMessages((current) => current.map((currentMessage) => currentMessage.id === message.id ? { ...message, failed: false } : currentMessage));
    } else {
      setMessages((current) => [...current, message]);
      setPrompt("");
      setAttachments([]);
    }
    setSending(true);
    notify(
      conversationApi
        .chat(id, message.content, message.files, agentMode)
        .then(() => Promise.all([reloadMessages(), conversationApi.latestAgentRun(id), conversationApi.latestMockPlan(id)]).then(([, loadedRun, loadedPlan]) => { setAgentRun(loadedRun); setMockPlan(loadedPlan); }))
        .catch((error) => {
          setMessages((current) => current.map((currentMessage) => currentMessage.id === message.id ? { ...currentMessage, failed: true } : currentMessage));
          throw error;
        })
        .finally(() => setSending(false)),
      () => {},
      notifyError,
    );
  };
  const executeMockPlan = () => {
    if (!mockPlan || sending) return;
    setSending(true);
    notify(conversationApi.executeMockPlan(id, mockPlan.id).then(() => Promise.all([reloadMessages(), conversationApi.latestAgentRun(id), conversationApi.latestMockPlan(id)]).then(([, loadedRun, loadedPlan]) => { setAgentRun(loadedRun); setMockPlan(loadedPlan); })).finally(() => setSending(false)), () => {}, notifyError);
  };
  const cancelAgentRun = () => {
    if (!agentRun || sending) return;
    setSending(true);
    notify(conversationApi.cancelAgentRun(id, agentRun.id).then(() => conversationApi.latestAgentRun(id)).then(setAgentRun).finally(() => setSending(false)), () => {}, notifyError);
  };
  const validateMockPlan = () => {
    if (!mockPlan || sending) return;
    setSending(true);
    notify(conversationApi.validateMockPlan(id, mockPlan.id).then(setMockPlan).finally(() => setSending(false)), () => {}, notifyError);
  };
  if (!conversation && !loadFailed) return <Paper variant="outlined" className="section"><ListSkeleton rows={8} /></Paper>;
  if (!conversation) return <Paper variant="outlined" className="section"><LoadError title={t("Conversation")} onRetry={load} /></Paper>;
  const isSceneConversation = Boolean(conversation.endpointId);
  const archived = conversation.status === "ARCHIVED";
  return (
    <Paper variant="outlined" className="section conversation-thread" sx={{ height: { xs: "auto", md: "100%" }, display: "flex", flexDirection: "column", overflow: "hidden", p: 0 }}>
      {/* 线程头：移动端返回 + 标题 + 作用域 + 操作菜单 */}
      <Stack direction="row" spacing={1} alignItems="center" sx={{ px: 1.5, py: 1, borderBottom: 1, borderColor: "divider", flexWrap: "wrap", rowGap: 0.75 }}>
        <IconButton size="small" sx={{ display: { md: "none" } }} aria-label={t("Back to conversations")} onClick={() => nav("/conversations")}><Iconify icon="eva:arrow-back-outline" size={20} /></IconButton>
        <Typography variant="subtitle1" sx={{ mr: "auto", minWidth: 0 }} noWrap>{conversation.title}</Typography>
        <Chip size="small" label={t("Server: {name}", { name: conversation.serverName })} />
        {conversation.endpointId && <Chip size="small" color="secondary" label={t("Endpoint: {name}", { name: conversation.endpointName || `#${conversation.endpointId}` })} />}
        {archived && <Chip size="small" label={t("Archived")} />}
      </Stack>
      <Box className="messages" sx={{ flex: "1 1 auto", overflowY: "auto", minHeight: 0, p: 2, maxHeight: "none !important" }}>
          {threadLoading && (
            <Box sx={{ display: "flex", flexDirection: "column", gap: 1.5, pt: 1 }}>
              {[76, 60, 84, 56, 72].map((w, i) => (
                <Box key={i} sx={{ display: "flex", justifyContent: i % 2 ? "flex-end" : "flex-start" }}>
                  <Skeleton variant="rounded" width={Math.min(w * 4, 420)} height={46} sx={{ borderRadius: 2 }} />
                </Box>
              ))}
            </Box>
          )}
        {messages.length < msgTotal && (
          <Box px={1} pt={1}>
            <Button size="small" variant="text" disabled={loadingMore} onClick={loadOlder}>
              {t("Load earlier messages")}
            </Button>
          </Box>
        )}
        {/* PLAN 阶段模型可能只调工具不产出文本：空 assistant 气泡不渲染；
            pending（乐观插入）的用户消息必须渲染，否则发送后输入内容从界面消失、失败重试不可见 */}
        {messages.filter((m) => !(m.role === "assistant" && !(m.content || "").trim() && !m.attachments?.length)).map((m) => (
          <Box key={m.id} sx={{ display: "flex", flexDirection: "column", alignItems: m.role === "user" ? "flex-end" : "flex-start", minWidth: 0, maxWidth: "100%" }}>
            <Paper className={`message ${m.role}${"pending" in m && m.failed ? " failed" : ""}`}>
              {m.role !== "user" && <Typography variant="caption">{t("AI")}</Typography>}
              <pre>{m.content}</pre>
              {"pending" in m && m.files.length > 0 && <Stack direction="row" spacing={0.75} mt={1} flexWrap="wrap" className="attachment-list">
                {m.files.map((file, index) => <AttachmentPreview key={`${m.id}-${index}`} attachment={file} pending />)}
              </Stack>}
              {"pending" in m || (m.attachments && m.attachments.length > 0 && <Stack direction="row" spacing={0.75} mt={1} flexWrap="wrap" className="attachment-list">
                {m.attachments.map((attachment) => <AttachmentPreview key={attachment.id} attachment={attachment} />)}
              </Stack>)}
            </Paper>
            {"pending" in m && m.failed && <Box className="message-failed">
              <Iconify icon="eva:alert-triangle-fill" size={14} />
              <Typography variant="caption" color="error">{t("Failed")}</Typography>
              <Button size="small" color="inherit" disabled={sending || !canConverse} onClick={() => send(m)} sx={{ py: 0, px: 0.75, minHeight: 0, fontWeight: 600 }}>{t("Retry")}</Button>
            </Box>}
          </Box>
        ))}
        {/* agent 执行态（2026-12-21 方案 A 裁决）：顶部状态条退役，执行指示随消息流尾部呈现，RUNNING 时 2s 轮询步进 */}
        {agentRun && (agentRun.status === "RUNNING" || agentRun.operations.length > 0) && (
          <Box className="agent-run-indicator" sx={{ px: 1, py: 0.5 }}>
            {agentRun.status === "RUNNING" && (
              <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: agentRun.operations.length > 0 ? 0.5 : 0 }}>
                <CircularProgress size={14} sx={{ color: "primary.main" }} />
                <Typography variant="body2" color="text.secondary">
                  {t("Agent is running · {count} steps", { count: agentRun.completedOperations })}
                </Typography>
              </Stack>
            )}
            {agentRun.operations.length > 0 && (
              <Stack spacing={0.25} sx={{ pl: agentRun.status === "RUNNING" ? 3.25 : 0 }}>
                {agentRun.operations.slice(-8).map((operation) => (
                  <Typography key={`${agentRun.id}-${operation.sequence}`} variant="caption"
                    color={operation.status === "FAILED" ? "error" : "text.secondary"}>
                    {operation.sequence}. {operation.tool} ({agentStatusText(operation.status, t)})
                  </Typography>
                ))}
              </Stack>
            )}
          </Box>
        )}
        {sending && <Stack direction="row" spacing={1} alignItems="center" px={1} py={0.5}>
          <CircularProgress size={14} />
          <Typography variant="caption" color="text.secondary">{t("AI is replying...")}</Typography>
        </Stack>}
        {mockPlan && <Paper variant="outlined" sx={{ mx: 1, mb: 1, p: 1.5 }}>
          <Stack spacing={0.75}>
            <Stack direction="row" spacing={1} alignItems="center"><Typography variant="subtitle2">{t("Mock plan")}</Typography><Chip size="small" color={mockPlan.status === "APPLIED" ? "success" : "warning"} label={agentStatusText(mockPlan.status, t)} />{(mockPlan.status === "DRAFT" || mockPlan.status === "FAILED") && canConverse && <Button size="small" disabled={sending || archived} onClick={executeMockPlan}>{t("Execute")}</Button>}{mockPlan.status === "APPLIED" && canConverse && <Button size="small" disabled={sending || archived} onClick={validateMockPlan}>{t("Validate")}</Button>}</Stack>
            {mockPlan.plan.summary && <Typography variant="body2">{mockPlan.plan.summary}</Typography>}
            {mockPlan.plan.endpoints.map((endpoint, endpointIndex) => <Box key={`${endpoint.name || "endpoint"}-${endpointIndex}`}>
              <Typography variant="body2" fontWeight={600}>{endpoint.method && endpoint.path ? `${endpoint.method} ${endpoint.path}` : conversation.endpointName}</Typography>
              {endpoint.scenes.map((scene, sceneIndex) => <Typography key={`${scene.name}-${sceneIndex}`} variant="caption" display="block" color="text.secondary">{scene.name}{scene.purpose ? ` · ${scene.purpose}` : ""}{scene.expectedStatus ? ` · ${scene.expectedStatus}` : ""}</Typography>)}
            </Box>)}
            {mockPlan.validation && <Typography variant="caption" color={mockPlan.validation.status === "PASSED" ? "success.main" : "text.secondary"}>{t("Validation")}: {agentStatusText(mockPlan.validation.status, t)} ({mockPlan.validation.scenes.filter((scene) => scene.status === "PASSED").length}/{mockPlan.validation.scenes.length})</Typography>}
          </Stack>
        </Paper>}
      </Box>
      {/* PRD §4.5：无写权限（ADMIN）整个输入区不渲染，而非禁用态 */}
      {canConverse && <Box className="chat-composer" sx={{ mx: 1.5, mb: 1.5 }}>
        <TextField
          multiline
          minRows={4}
          fullWidth
          disabled={sending || archived || runActive || !canConverse}
          label={archived ? t("This conversation is archived.") : !canConverse ? t("No conversation write permission") : isSceneConversation ? t("Describe the scenes to add") : t("Describe the mock endpoint")}
          value={prompt}
          onChange={(e) => setPrompt(e.target.value)}
          helperText={runActive ? t("Agent is running. Sending is disabled until it finishes.") : undefined}
          onKeyDown={(event) => {
            if (event.key === "Enter" && !event.shiftKey) {
              event.preventDefault();
              if (canConverse) send();
            }
          }}
          slotProps={{
            input: {
              endAdornment: <InputAdornment position="end">{runActive ? (
              <IconButton aria-label={t("Stop")} onClick={() => cancelAgentRun()} sx={{ color: "error.main" }}><Iconify icon="eva:stop-circle-fill" size={24} /></IconButton>
            ) : (
              <IconButton aria-label={t("Send")} disabled={sending || archived || !canConverse || (!prompt.trim() && !attachments.length)} onClick={() => send()}><Iconify icon="eva:paper-plane-outline" size={24} /></IconButton>
            )}</InputAdornment>,
            },
          }}
        />
        {attachments.length > 0 && <Stack direction="row" spacing={0.75} mt={1} flexWrap="wrap" className="attachment-list attachment-composer-list">
          {attachments.map((file, index) => <Box className="attachment-composer-item" key={`${file.name}-${index}`}><AttachmentPreview attachment={file} pending /><IconButton size="small" className="attachment-remove" aria-label={t("Remove {name}", { name: file.name })} onClick={() => setAttachments((current) => current.filter((_, itemIndex) => itemIndex !== index))}><Iconify icon="eva:close-outline" size={20} /></IconButton></Box>)}
        </Stack>}
        <Stack direction="row" spacing={1} mt={1} alignItems="center" flexWrap="wrap" useFlexGap
          sx={{ "& .MuiButton-root": { flexShrink: 0 } }}>
          {/* 模式切换：两选项互斥用分段控件（2026-12-21 用户裁决：弹出菜单脱离工具行不协调，G4 修订） */}
          <ToggleButtonGroup
            exclusive size="small" value={agentMode}
            onChange={(_, next) => { if (next) setAgentMode(next as "PLAN" | "BUILD") }}
            disabled={sending || archived || !canConverse}
            aria-label={t("Agent mode")}
            sx={{ flexShrink: 0, bgcolor: "action.hover", borderRadius: 1, p: 0.25, "& .MuiToggleButton-root": { border: 0, borderRadius: 0.75, px: 1.5, py: 0.25, fontSize: 13, fontWeight: 600, bgcolor: "transparent", color: "text.secondary", "&.Mui-selected": { bgcolor: "background.paper", color: "text.primary", boxShadow: (theme) => `0 0 0 0.5px ${varAlpha(theme.palette.grey[500], 0.24)}` } } }}
          >
            <ToggleButton value="PLAN" title={t("Plan & confirm before changes")} aria-label={t("Plan")}>{t("Plan")}</ToggleButton>
            <ToggleButton value="BUILD" title={t("Apply changes directly")} aria-label={t("Build")}>{t("Build")}</ToggleButton>
          </ToggleButtonGroup>
          <Button component="label" startIcon={<Iconify icon="eva:attach-outline" size={20} />} disabled={sending || archived || !canConverse}>
            {t("Attach files")}
            <input hidden type="file" multiple accept="text/*,image/*,.pdf,.doc,.docx,.xlsx,.pptx,.csv,.json,.yaml,.yml,.xml,.md,.log" onChange={(event) => {
              setAttachments((current) => [...current, ...Array.from(event.target.files || [])]);
              event.currentTarget.value = "";
            }} />
          </Button>
        </Stack>
      </Box>}
    </Paper>
  );
}
