import { Iconify } from "../components/iconify";
import { EllipsisText } from "../shared/components/EllipsisText";
import {
  Avatar, Box, ButtonBase, Dialog, Divider, IconButton, Input, InputAdornment, MenuItem, menuItemClasses,
  MenuList, Popover, Typography,
} from "@mui/material";
import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../auth";
import { useI18n } from "../i18n";
import { varAlpha } from "../theme";

/** 布局组件移植自 minimal-ui-kit (MIT) layouts/components/，接 MockX 真实数据。 */

/* ---------------- Workspaces popover（minimal workspaces-popover） ---------------- */

export function WorkspacesPopover({ onManage }: { onManage?: () => void }) {
  const { t } = useI18n();
  const { workspace, workspaces, setWorkspace } = useAuth();
  const [anchorEl, setAnchorEl] = useState<HTMLButtonElement | null>(null);

  const handleSelect = (id: number) => {
    const next = workspaces.find((item) => item.id === id);
    if (next && next.id !== workspace?.id) {
      setWorkspace(next);
      window.location.reload();
    }
    setAnchorEl(null);
  };

  return (
    <>
      <ButtonBase
        disableRipple
        onClick={(event) => setAnchorEl(event.currentTarget)}
        sx={{
          pl: 2, py: 1, gap: 1.5, pr: 1.5, borderRadius: 1.5, minHeight: 44, maxWidth: 240,
          textAlign: "left", justifyContent: "flex-start",
          bgcolor: "action.hover",
        }}
        aria-label={t("Workspace")}
        aria-haspopup="menu"
      >
        <Avatar sx={{ width: 24, height: 24, fontSize: 12, bgcolor: "primary.lighter", color: (theme) => (theme.palette.mode === "dark" ? "primary.lighter" : "primary.dark"), fontWeight: 700 }}>
          {(workspace?.name || "M").slice(0, 1).toUpperCase()}
        </Avatar>
        <Box sx={{ gap: 1, flexGrow: 1, minWidth: 0, display: { xs: "none", sm: "flex" }, alignItems: "center", typography: "body2", fontWeight: 600 }}>
          <EllipsisText sx={{ fontWeight: 600 }}>{workspace?.name || t("No workspace")}</EllipsisText>
        </Box>
        {workspace?.role && (
          <Box
            component="span"
            sx={(theme) => ({
              px: 0.75, py: 0.25, borderRadius: 0.75, typography: "caption", fontWeight: 700, flexShrink: 0, whiteSpace: "nowrap",
              color: (theme) => (theme.palette.mode === "dark" ? "primary.lighter" : "primary.dark"), bgcolor: varAlpha(theme.palette.primary.main, 0.16),
              display: { xs: "none", sm: "inline" },
            })}
          >
            {t(workspace.role === "OWNER" ? "Owner" : workspace.role === "EDITOR" ? "Editor" : "Viewer")}
          </Box>
        )}
        <Iconify icon="eva:arrow-ios-downward-outline" size={18} sx={{ color: "text.disabled" }} />
      </ButtonBase>

      <Popover
        open={!!anchorEl}
        anchorEl={anchorEl}
        onClose={() => setAnchorEl(null)}
        anchorOrigin={{ vertical: "bottom", horizontal: "left" }}
        transformOrigin={{ vertical: "top", horizontal: "left" }}
      >
        <MenuList
          disablePadding
          sx={{
            p: 0.5, gap: 0.5, width: 260, display: "flex", flexDirection: "column",
            [`& .${menuItemClasses.root}`]: {
              p: 1.5, gap: 1.5, borderRadius: 0.75,
              [`&.${menuItemClasses.selected}`]: { bgcolor: "action.selected", fontWeight: 600 },
            },
          }}
        >
          {workspaces.map((option) => (
            <MenuItem key={option.id} selected={option.id === workspace?.id} onClick={() => handleSelect(option.id)}>
              <Avatar sx={{ width: 24, height: 24, fontSize: 12, bgcolor: "primary.lighter", color: (theme) => (theme.palette.mode === "dark" ? "primary.lighter" : "primary.dark"), fontWeight: 700 }}>
                {option.name.slice(0, 1).toUpperCase()}
              </Avatar>
              <EllipsisText sx={{ flexGrow: 1 }}>{option.name}</EllipsisText>
            </MenuItem>
          ))}
          {!workspaces.length && (
            <MenuItem disabled>{t("No workspace")}</MenuItem>
          )}
        </MenuList>
      </Popover>
    </>
  );
}

/* ---------------- Searchbar（minimals ⌘K 搜索：头部胶囊触发 + 600px 模态对话框） ---------------- */

export function Searchbar() {
  const { t } = useI18n();
  const [open, setOpen] = useState(false);
  const nav = useNavigate();
  const [query, setQuery] = useState("");
  const { workspaces } = useAuth();

  const handleClose = () => { setOpen(false); setQuery(""); };

  // 快捷键与按钮上的 ⌘K 提示保持一致（macOS ⌘K / Windows/Linux Ctrl+K）；Esc 由对话框原生处理
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        setOpen(true);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);

  // R1' RBAC 退役：⌘K 页面搜索不再按权限点过滤（导航固定 7 页，由后端 navigation 下发）
  const pages = [
    { label: t("Dashboard"), to: "/dashboard" },
    { label: t("Servers"), to: "/servers" },
    { label: t("Request logs"), to: "/requests" },
    { label: t("Audit logs"), to: "/audit" },
    { label: t("Conversations"), to: "/conversations" },
    { label: t("Templates"), to: "/templates" },
    { label: t("Account settings"), to: "/account" },
  ];

  const q = query.trim().toLowerCase();
  const pageHits = pages.filter((item) => !q || item.label.toLowerCase().includes(q));
  const wsHits = workspaces.filter((item) => item.name.toLowerCase().includes(q));
  const hasHits = pageHits.length + wsHits.length > 0;

  const go = (to: string) => { nav(to); handleClose(); };

  return (
    <>
      <ButtonBase
        onClick={() => setOpen(true)}
        aria-label={t("Search…")}
        title={t("Search…")}
        sx={(theme) => ({
          height: 36, px: 1.25, gap: 1, borderRadius: 1,
          bgcolor: "action.hover",
          color: "text.disabled",
          display: { xs: "none", sm: "flex" },
        })}
      >
        <Iconify icon="eva:search-outline" size={20} />
        <Box component="span" sx={{ typography: "body2", display: { xs: "none", md: "inline" } }}>{t("Search…")}</Box>
        <Box component="kbd" sx={{ px: 0.5, py: 0.25, border: 1, borderColor: "divider", borderRadius: 0.5, fontSize: 12, fontFamily: "inherit" }}>⌘K</Box>
      </ButtonBase>

      <Dialog open={open} onClose={handleClose} fullWidth maxWidth="sm" disableRestoreFocus>
        <Box sx={(theme) => ({ p: 1, pt: 1.5, bgcolor: varAlpha(theme.palette.grey[500], 0.04) })}>
          <Input
            autoFocus
            fullWidth
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder={t("Search…")}
            disableUnderline
            startAdornment={
              <InputAdornment position="start">
                <Iconify icon="eva:search-outline" size={20} sx={{ color: "text.disabled" }} />
              </InputAdornment>
            }
            endAdornment={
              <InputAdornment position="end">
                <Box component="kbd" sx={{ px: 0.5, py: 0.25, border: 1, borderColor: "divider", borderRadius: 0.5, fontSize: 12, fontFamily: "inherit" }}>ESC</Box>
              </InputAdornment>
            }
            sx={{ fontWeight: 700, fontSize: 16 }}
          />
        </Box>
        <Divider sx={{ borderStyle: "dashed" }} />
        {hasHits ? (
          <Box sx={{ p: 1, maxHeight: 420, overflowY: "auto" }}>
            {pageHits.length > 0 && (
              <>
                <Typography variant="caption" sx={{ px: 1, color: "text.secondary", fontWeight: 700 }}>{t("Pages")}</Typography>
                <MenuList sx={{ [`& .${menuItemClasses.root}`]: { px: 1, gap: 1.5, borderRadius: 0.75, fontSize: 14 } }}>
                  {pageHits.map((hit) => (
                    <MenuItem key={hit.to} onClick={() => go(hit.to)}>
                      <Box component="span" sx={{ flexGrow: 1 }}>{hit.label}</Box>
                      <Box component="span" sx={{ typography: "caption", color: "text.disabled" }}>{hit.to}</Box>
                    </MenuItem>
                  ))}
                </MenuList>
              </>
            )}
            {wsHits.length > 0 && (
              <>
                <Typography variant="caption" sx={{ px: 1, color: "text.secondary", fontWeight: 700 }}>{t("Workspaces")}</Typography>
                <MenuList sx={{ [`& .${menuItemClasses.root}`]: { px: 1, gap: 1.5, borderRadius: 0.75, fontSize: 14 } }}>
                  {wsHits.map((item) => (
                    <MenuItem key={item.id} onClick={() => go("/servers")}>
                      <Box component="span" sx={{ flexGrow: 1 }}>{item.name}</Box>
                    </MenuItem>
                  ))}
                </MenuList>
              </>
            )}
          </Box>
        ) : (
          <Box sx={{ p: 3, textAlign: "center" }}>
            <Typography variant="body2" color="text.secondary">{t("No results found")}</Typography>
          </Box>
        )}
      </Dialog>
    </>
  );
}

/* ---------------- Account popover（minimal account-popover） ---------------- */

export function AccountPopover({
  onLogout,
}: { onLogout: () => void }) {
  const { t } = useI18n();
  const { user, isAdmin } = useAuth();
  const nav = useNavigate();
  const [anchorEl, setAnchorEl] = useState<HTMLButtonElement | null>(null);

  return (
    <>
      <IconButton
        onClick={(event) => setAnchorEl(event.currentTarget)}
        aria-label={t("Account menu")}
        aria-haspopup="menu"
        sx={{
          p: "2px", width: 40, height: 40,
          background: (theme) =>
            `conic-gradient(${theme.palette.primary.light}, ${theme.palette.warning.light}, ${theme.palette.primary.light})`,
        }}
      >
        <Avatar sx={{ width: 1, height: 1, bgcolor: "background.paper", color: "primary.main", fontWeight: 700, fontSize: 14 }}>
          {(user?.name || user?.username || "M").slice(0, 1).toUpperCase()}
        </Avatar>
      </IconButton>

      <Popover
        open={!!anchorEl}
        anchorEl={anchorEl}
        onClose={() => setAnchorEl(null)}
        anchorOrigin={{ vertical: "bottom", horizontal: "right" }}
        transformOrigin={{ vertical: "top", horizontal: "right" }}
        slotProps={{ paper: { sx: { width: 200 } } }}
      >
        <Box sx={{ p: 2, pb: 1.5 }}>
          <EllipsisText variant="subtitle2">{user?.name || user?.username}</EllipsisText>
          <Typography variant="body2" sx={{ color: "text.secondary" }} noWrap>
            {user?.username}{isAdmin ? ` · ${t("Administrator")}` : ""}
          </Typography>
        </Box>
        <Divider sx={{ borderStyle: "dashed" }} />
        <MenuList
          disablePadding
          sx={{
            p: 0.5,
            gap: 0.5,
            display: "flex",
            flexDirection: "column",
            [`& .${menuItemClasses.root}`]: {
              px: 1.5,
              gap: 1.5,
              borderRadius: 0.75,
              typography: "body2",
              fontWeight: 500,
            },
          }}
        >
          <MenuItem onClick={() => { setAnchorEl(null); nav("/account"); }}>
            <Iconify icon="eva:person-outline" size={20} sx={{ color: "text.secondary" }} />
            {t("Account settings")}
          </MenuItem>
        </MenuList>
        <Divider sx={{ borderStyle: "dashed" }} />
        <Box sx={{ p: 1 }}>
          <ButtonBase
            onClick={() => { setAnchorEl(null); onLogout(); }}
            sx={{ width: 1, borderRadius: 0.75, py: 0.75, typography: "body2", fontWeight: 600, color: "error.main" }}
          >
            {t("Sign out")}
          </ButtonBase>
        </Box>
      </Popover>
    </>
  );
}

/* ---------------- Language popover（minimal language-popover，复用 i18n） ---------------- */

export function LanguagePopover() {
  const { locale, setLocale, t } = useI18n();
  const [anchorEl, setAnchorEl] = useState<HTMLButtonElement | null>(null);
  const options = [
    { value: "zh-CN" as const, label: "中文", flag: "中" },
    { value: "en" as const, label: "English", flag: "EN" },
  ];
  const current = options.find((option) => option.value === locale);

  return (
    <>
      <IconButton
        onClick={(event) => setAnchorEl(event.currentTarget)}
        aria-label={t("Language")}
        sx={{ typography: "subtitle2", fontWeight: 700, fontSize: 13, color: "text.primary", width: 40, height: 40, borderRadius: 1 }}
      >
        {current?.flag}
      </IconButton>
      <Popover
        open={!!anchorEl}
        anchorEl={anchorEl}
        onClose={() => setAnchorEl(null)}
        anchorOrigin={{ vertical: "bottom", horizontal: "right" }}
        transformOrigin={{ vertical: "top", horizontal: "right" }}
      >
        <MenuList
          sx={{
            p: 0.5, gap: 0.5, width: 160, minHeight: 72, display: "flex", flexDirection: "column",
            [`& .${menuItemClasses.root}`]: {
              px: 1, gap: 2, borderRadius: 0.75,
              [`&.${menuItemClasses.selected}`]: { bgcolor: "action.selected", fontWeight: 600 },
            },
          }}
        >
          {options.map((option) => (
            <MenuItem key={option.value} selected={option.value === current?.value} onClick={() => { setLocale(option.value); setAnchorEl(null); }}>
              <Box sx={{ width: 26, height: 20, borderRadius: 0.5, display: "grid", placeItems: "center", bgcolor: "action.selected", fontSize: 12, fontWeight: 700 }}>
                {option.flag}
              </Box>
              {option.label}
            </MenuItem>
          ))}
        </MenuList>
      </Popover>
    </>
  );
}
