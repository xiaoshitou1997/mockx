import { Search as SearchIcon, ExpandMore } from "@mui/icons-material";
import {
  Avatar, Box, ButtonBase, Divider, IconButton, Input, InputAdornment, MenuItem, menuItemClasses,
  MenuList, Paper, Popover, Stack, Typography,
} from "@mui/material";
import { useEffect, useMemo, useState } from "react";
import ClickAwayListener from "@mui/material/ClickAwayListener";
import Slide from "@mui/material/Slide";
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
        <Avatar sx={{ width: 24, height: 24, fontSize: 12, bgcolor: "primary.lighter", color: "primary.dark", fontWeight: 700 }}>
          {(workspace?.name || "M").slice(0, 1).toUpperCase()}
        </Avatar>
        <Box sx={{ gap: 1, flexGrow: 1, display: { xs: "none", sm: "flex" }, alignItems: "center", typography: "body2", fontWeight: 600 }}>
          {workspace?.name || t("No workspace")}
        </Box>
        {workspace?.role && (
          <Box
            component="span"
            sx={(theme) => ({
              px: 0.75, py: 0.25, borderRadius: 0.75, typography: "caption", fontWeight: 700,
              color: "primary.dark", bgcolor: varAlpha(theme.palette.primary.main, 0.16),
              display: { xs: "none", sm: "inline" },
            })}
          >
            {t(workspace.role === "OWNER" ? "Owner" : workspace.role === "EDITOR" ? "Editor" : "Viewer")}
          </Box>
        )}
        <ExpandMore sx={{ color: "text.disabled", fontSize: 18 }} />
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
              <Avatar sx={{ width: 24, height: 24, fontSize: 12, bgcolor: "primary.lighter", color: "primary.dark", fontWeight: 700 }}>
                {option.name.slice(0, 1).toUpperCase()}
              </Avatar>
              <Box component="span" sx={{ flexGrow: 1 }}>{option.name}</Box>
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

/* ---------------- Searchbar（minimal searchbar 原版形态：图标 → 整页下拉遮罩） ---------------- */

export function Searchbar() {
  const { t } = useI18n();
  const [open, setOpen] = useState(false);
  const nav = useNavigate();
  const [query, setQuery] = useState("");
  const { workspaces, can } = useAuth();

  const handleOpen = () => setOpen((prev) => !prev);
  const handleClose = () => { setOpen(false); setQuery(""); };

  // 快捷键与按钮上的 ⌘K 提示保持一致（macOS ⌘K / Windows/Linux Ctrl+K）
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        setOpen(true);
      } else if (event.key === "Escape") {
        setOpen(false);
        setQuery("");
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);

  const hits = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return [];
    const pages = [
      { label: t("Dashboard"), to: "/dashboard", ok: true },
      { label: t("Servers"), to: "/servers", ok: true },
      { label: t("Request logs"), to: "/requests", ok: can("REQUEST_LOG_VIEW") },
      { label: t("Audit logs"), to: "/audit", ok: can("AUDIT_VIEW") },
      { label: t("Conversations"), to: "/conversations", ok: can("CONVERSATION_VIEW") },
      { label: t("Templates"), to: "/templates", ok: true },
    ].filter((item) => item.ok && item.label.toLowerCase().includes(q));
    const ws = workspaces
      .filter((item) => item.name.toLowerCase().includes(q))
      .map((item) => ({ label: item.name, to: "/servers" }));
    return [...ws, ...pages].slice(0, 6);
  }, [query, t, workspaces]);

  return (
    <ClickAwayListener onClickAway={handleClose}>
      {/* position: relative 让搜索结果面板锚定在搜索入口下方，而不是头部左缘 */}
      <Box sx={{ display: { xs: "none", sm: "block" }, position: "relative" }}>
        {!open && (
          <ButtonBase
            onClick={handleOpen}
            aria-label={t("Search…")}
            title={t("Search…")}
            sx={(theme) => ({
              height: 40, px: 1.25, gap: 0.75, borderRadius: 1,
              border: `1px solid ${varAlpha(theme.palette.grey[500], 0.24)}`,
              color: "text.disabled",
            })}
          >
            <SearchIcon sx={{ fontSize: 20 }} />
            <Box component="kbd" sx={{ px: 0.5, py: 0.25, border: 1, borderColor: "divider", borderRadius: 0.5, fontSize: 12, fontFamily: "inherit", bgcolor: "background.paper" }}>⌘K</Box>
          </ButtonBase>
        )}
        <Slide direction="down" in={open} mountOnEnter unmountOnExit>
          <Input
            autoFocus
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder={t("Search…")}
            disableUnderline
            startAdornment={
              <InputAdornment position="start">
                <SearchIcon sx={{ color: "text.disabled", fontSize: 20 }} />
              </InputAdornment>
            }
            sx={{ fontWeight: 700, width: 260 }}
          />
        </Slide>
        {open && hits.length > 0 && (
          <Paper sx={{ position: "absolute", top: 48, left: 0, zIndex: 99, p: 0.5, minWidth: 260 }}>
            <MenuList sx={{ [`& .${menuItemClasses.root}`]: { px: 1, gap: 2, borderRadius: 0.75, fontSize: 14 } }}>
              {hits.map((hit) => (
                <MenuItem key={hit.to + hit.label} onClick={() => { nav(hit.to); handleClose(); }}>
                  <Box component="span" sx={{ flexGrow: 1 }}>{hit.label}</Box>
                </MenuItem>
              ))}
            </MenuList>
          </Paper>
        )}
      </Box>
    </ClickAwayListener>
  );
}

/* ---------------- Account popover（minimal account-popover） ---------------- */

export function AccountPopover({
  onPassword, onLogout,
}: { onPassword: () => void; onLogout: () => void }) {
  const { t } = useI18n();
  const { user, isAdmin } = useAuth();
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
          <Typography variant="subtitle2" noWrap>{user?.name || user?.username}</Typography>
          <Typography variant="body2" sx={{ color: "text.secondary" }} noWrap>
            {user?.username}{isAdmin ? ` · ${t("Administrator")}` : ""}
          </Typography>
        </Box>
        <Divider sx={{ borderStyle: "dashed" }} />
        <MenuList
          disablePadding
          sx={{
            p: 1, gap: 0.5, display: "flex", flexDirection: "column",
            [`& .${menuItemClasses.root}`]: {
              px: 1, gap: 2, borderRadius: 0.75, color: "text.secondary",
              "&:hover": { color: "text.primary" },
            },
          }}
        >
          <MenuItem onClick={() => { setAnchorEl(null); onPassword(); }}>{t("Change password")}</MenuItem>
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
              <Box sx={{ width: 26, height: 20, borderRadius: 0.5, display: "grid", placeItems: "center", bgcolor: "action.selected", fontSize: 10, fontWeight: 700 }}>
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
