import { Iconify } from "./iconify";
import { useRequestSequence } from "../shared/hooks/useRequestSequence";
import { Box, IconButton, MenuItem, menuItemClasses, MenuList, Paper, Popover, Typography } from "@mui/material";
import { useId, useRef, useState } from "react";
import SimpleBar from "simplebar-react";
import { useNavigate } from "react-router-dom";
import { auditApi } from "../api";
import { useI18n } from "../i18n";
import { useDictOptions } from "../shared/useDictValues";

/** Logo / Scrollbar / Notifications 移植自 minimal-ui-kit (MIT) src/components/；图表另见 components/chart。 */

/* ---------------- Logo（minimal logo.tsx 渐变标 + mockx 字标） ---------------- */

export function Logo({ sx, href, compact = false }: { sx?: object; href?: string; compact?: boolean }) {
  const id = useId().replace(/:/g, "");
  const mark = (
    <svg width="100%" height="100%" viewBox="0 0 512 512" fill="none" xmlns="http://www.w3.org/2000/svg">
      <defs>
        <linearGradient id={`${id}-1`} x1="152" y1="167.79" x2="65.523" y2="259.624" gradientUnits="userSpaceOnUse">
          <stop stopColor="#007B55" />
          <stop offset="1" stopColor="#00A76F" />
        </linearGradient>
        <linearGradient id={`${id}-2`} x1="86" y1="128" x2="86" y2="384" gradientUnits="userSpaceOnUse">
          <stop stopColor="#5BE49B" />
          <stop offset="1" stopColor="#00A76F" />
        </linearGradient>
        <linearGradient id={`${id}-3`} x1="402" y1="288" x2="402" y2="384" gradientUnits="userSpaceOnUse">
          <stop stopColor="#5BE49B" />
          <stop offset="1" stopColor="#00A76F" />
        </linearGradient>
      </defs>
      <path fill={`url(#${id}-1)`} d="M86.352 246.358C137.511 214.183 161.836 245.017 183.168 285.573C165.515 317.716 153.837 337.331 148.132 344.418C137.373 357.788 125.636 367.911 111.202 373.752C80.856 388.014 43.132 388.681 14 371.048L86.352 246.358Z" />
      <path fill={`url(#${id}-2)`} fillRule="evenodd" clipRule="evenodd" d="M444.31 229.726C398.04 148.77 350.21 72.498 295.267 184.382C287.751 198.766 282.272 226.719 270 226.719V226.577C257.728 226.577 252.251 198.624 244.735 184.24C189.79 72.356 141.96 148.628 95.689 229.584C92.207 235.69 88.862 241.516 86 246.58C192.038 179.453 183.11 382.247 270 383.858V384C356.891 382.389 347.962 179.595 454 246.72C451.139 241.658 447.794 235.832 444.31 229.726Z" />
      <path fill={`url(#${id}-3)`} fillRule="evenodd" clipRule="evenodd" d="M450 384C476.509 384 498 362.509 498 336C498 309.491 476.509 288 450 288C423.491 288 402 309.491 402 336C402 362.509 423.491 384 450 384Z" />
    </svg>
  );
  return (
    <Box
      component="a"
      href={href || "/"}
      aria-label="mockx"
      sx={{ display: "inline-flex", alignItems: "center", gap: 1.25, flexShrink: 0, textDecoration: "none", ...sx }}
    >
      <Box sx={{ width: 36, height: 36 }}>{mark}</Box>
      {!compact && (
        <Typography component="span" className="logo-wordmark" sx={{ fontFamily: "'Barlow', sans-serif", fontWeight: 800, fontSize: 22, letterSpacing: "-0.02em", color: "text.primary", lineHeight: 1 }}>
          mock<span style={{ color: "#00A76F" }}>x</span>
        </Typography>
      )}
    </Box>
  );
}

/* ---------------- Scrollbar（minimal scrollbar.tsx：simplebar 封装） ---------------- */

export function Scrollbar({ children, sx }: { children?: React.ReactNode; sx?: object }) {
  return (
    <Box sx={{ minHeight: 0, flex: "1 1 auto", overflow: "hidden", ...sx }}>
      <SimpleBar style={{ maxHeight: "100%", height: "100%" }}>{children}</SimpleBar>
    </Box>
  );
}

/* ---------------- Notifications popover（接真实审计事件） ---------------- */

type AuditRow = { id: number; event: string; resourceName: string | null; actorName: string; createdAt: string };

export function NotificationsPopover() {
  const { t, locale } = useI18n();
  const nav = useNavigate();
  const [anchorEl, setAnchorEl] = useState<HTMLButtonElement | null>(null);
  const [rows, setRows] = useState<AuditRow[]>([]);
  const eventOptions = useDictOptions("audit_event");
  // 请求序号：连续开关面板时只接受最后一次请求的响应
  const { begin, isCurrent } = useRequestSequence();

  const open = (event: React.MouseEvent<HTMLButtonElement>) => {
    setAnchorEl(event.currentTarget);
    const sequence = begin();
    auditApi.page({ page: 1, size: 5 })
      .then((page) => {
        if (!isCurrent(sequence)) return;
        setRows(page.items);
      })
      .catch(() => { if (isCurrent(sequence)) setRows([]); });
  };

  // 通知数据来自审计日志且点击跳转审计页（R1' RBAC 退役：入口不再按权限点隐藏）
  return (
    <>
      <IconButton onClick={open} aria-label={t("Notifications")}>
        <Iconify icon="eva:bell-outline" size={24} />
      </IconButton>
      <Popover
        open={!!anchorEl}
        anchorEl={anchorEl}
        onClose={() => setAnchorEl(null)}
        anchorOrigin={{ vertical: "bottom", horizontal: "right" }}
        transformOrigin={{ vertical: "top", horizontal: "right" }}
      >
        <Box sx={{ p: 2, display: "flex", alignItems: "center" }}>
          <Typography variant="h6">{t("Notifications")}</Typography>
        </Box>
        <MenuList
          disablePadding
          sx={{
            p: 1, gap: 0.5, display: "flex", flexDirection: "column", minWidth: 320,
            [`& .${menuItemClasses.root}`]: { px: 1, gap: 2, borderRadius: 0.75, alignItems: "flex-start" },
          }}
        >
          {rows.length === 0 && (
            <MenuItem disabled>
              <Typography variant="body2" sx={{ color: "text.secondary" }}>{t("No notifications")}</Typography>
            </MenuItem>
          )}
          {rows.map((row) => (
            <MenuItem key={row.id} onClick={() => { setAnchorEl(null); nav("/audit"); }}>
              <Iconify icon="eva:bell-off-outline" size={18} sx={{ mt: 0.5, color: "text.disabled" }} />
              <Box sx={{ minWidth: 0 }}>
                <Typography variant="body2" noWrap>
                  {eventOptions.find((option) => option.value === row.event)?.label ?? row.event} {row.resourceName ? `· ${row.resourceName}` : ""}
                </Typography>
                <Typography variant="caption" sx={{ color: "text.disabled" }}>
                  {row.actorName} · {new Date(row.createdAt).toLocaleString(locale)}
                </Typography>
              </Box>
            </MenuItem>
          ))}
        </MenuList>
      </Popover>
    </>
  );
}
