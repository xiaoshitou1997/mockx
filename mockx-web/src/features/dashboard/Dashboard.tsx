import {
  Box, Button, Chip, CircularProgress, FormControl, Grid2 as Grid, MenuItem, Paper, Select, Stack, Typography,
  useTheme,
} from "@mui/material";
import {
  ApiOutlined, ArrowForward, CheckCircleOutline, HubOutlined, PeopleAltOutlined, RouteOutlined,
  StorageOutlined, TimelineOutlined, WarningAmberOutlined,
} from "@mui/icons-material";
import { useEffect, useRef, useState } from "react";
import Chart from "react-apexcharts";
import { useNavigate } from "react-router-dom";
import { DashboardResponse, dashboardApi, RequestLogStatus } from "../../api";
import { useAuth } from "../../auth";
import { useColorMode, varAlpha } from "../../theme";
import { useI18n } from "../../i18n";
import { LoadError, Metric, notify } from "../../shared/components/Page";
import { useNotification } from "../../shared/components/Notification";
import { usePageTitle } from "../../shared/usePageTitle";

const RANGE_OPTIONS = [24, 168, 720];

export function Dashboard() {
  const { locale, t } = useI18n();
  usePageTitle(t("Dashboard"));
  const { isAdmin, user, workspace } = useAuth();
  const navigate = useNavigate();
  const [data, setData] = useState<DashboardResponse>();
  const [rangeHours, setRangeHours] = useState(168);
  const [statusFilter, setStatusFilter] = useState<RequestLogStatus | "ALL">("ALL");
  const [protocolFilter, setProtocolFilter] = useState("ALL");
  const { notifyError } = useNotification();
  const [loadFailed, setLoadFailed] = useState(false);
  const requestSequence = useRef(0);
  const load = () => {
    if (!isAdmin && !workspace) return;
    const sequence = ++requestSequence.current;
    setLoadFailed(false);
    notify(
      (isAdmin ? dashboardApi.admin(rangeHours) : dashboardApi.mine(rangeHours)).then((next) => {
        if (sequence === requestSequence.current) setData(next);
      }),
      () => {},
      (message) => { if (sequence === requestSequence.current) notifyError(message); },
      () => { if (sequence === requestSequence.current) setLoadFailed(true); },
    );
  };
  useEffect(() => {
    setData(undefined);
    load();
  }, [isAdmin, workspace?.id, rangeHours]);

  if (!isAdmin && !workspace) {
    return <Paper className="dashboard-empty"><Typography variant="h6">{t("No workspace")}</Typography></Paper>;
  }
  if (!data) {
    return loadFailed
      ? <LoadError title={t("Dashboard")} onRetry={load} />
      : <Box className="page-loader"><CircularProgress size={28} /></Box>;
  }

  const rate = data.requests ? Math.round((data.matchedRequests * 10000) / data.requests) / 100 : 0;
  const maxTrend = Math.max(...data.requestTrend.map((point) => point.requests), 1);
  const maxProtocol = Math.max(...data.protocolBreakdown.map((item) => item.count), 1);
  const filteredRecent = data.recentRequests.filter((item) =>
    (statusFilter === "ALL" || item.status === statusFilter)
    && (protocolFilter === "ALL" || item.protocol === protocolFilter));
  const rangeLabel = rangeHours === 24 ? t("Last 24 hours") : rangeHours === 168 ? t("Last 7 days") : t("Last 30 days");

  return (
    <Box className="dashboard-overview" sx={{ "&&": { mt: 0 } }}>
      {/* 首排双列（规格 §四）：welcome 深色渐变卡（lg4）+ 指标卡 2×2（lg8）；趋势图回全宽次行 */}
      <Grid container spacing={3}>
      <Grid size={{ xs: 12, lg: 4 }}>
      <Box
        className="dashboard-hero"
        sx={(theme) => ({
          p: { xs: 3, md: 4 }, borderRadius: 4, position: "relative", overflow: "hidden",
          minHeight: { md: 288 }, height: "100%", display: "flex", alignItems: "center",
          color: "common.white",
          bgcolor: theme.palette.mode === "light" ? theme.palette.text.primary : theme.palette.background.paper,
          backgroundImage: `linear-gradient(200deg, ${varAlpha(theme.palette.primary.main, 0.32)} 0%, ${varAlpha(theme.palette.primary.dark, 0.24)} 78%)`,
        })}
      >
        <Stack direction={{ xs: "column", sm: "row" }} alignItems={{ xs: "flex-start", sm: "center" }} justifyContent="space-between" spacing={3} sx={{ width: 1 }}>
          <Box sx={{ position: "relative", zIndex: 1 }}>
            <Typography variant="h4" gutterBottom sx={{ color: "common.white" }}>{t("Hi, Welcome back")} 👋</Typography>
            <Typography variant="h6" sx={{ color: "common.white", mb: 1 }}>
              {user?.name || user?.username} · {isAdmin ? t("All workspaces") : workspace?.name}
            </Typography>
            {/* 介绍性文案不进工作界面；CTA = 各自角色的高频下一步：admin 开账号管权限，用户造桩 */}
            <Stack direction="row" spacing={1} mt={3} flexWrap="wrap" useFlexGap>
              {isAdmin ? (
                <>
                  <Button variant="contained" onClick={() => navigate("/users")}>{t("Users")}</Button>
                  <Button color="inherit" variant="outlined" onClick={() => navigate("/roles")} endIcon={<ArrowForward />}
                    sx={{ color: "common.white", borderColor: "rgba(255,255,255,0.48)", "&:hover": { borderColor: "common.white", bgcolor: "rgba(255,255,255,0.08)" } }}>
                    {t("Roles")}
                  </Button>
                </>
              ) : (
                <>
                  <Button color="inherit" variant="outlined" onClick={() => navigate("/templates")} endIcon={<ArrowForward />}
                    sx={{ color: "common.white", borderColor: "rgba(255,255,255,0.48)", "&:hover": { borderColor: "common.white", bgcolor: "rgba(255,255,255,0.08)" } }}>
                    {t("Browse templates")}
                  </Button>
                  <Button variant="contained" onClick={() => navigate("/servers")}>{t("View servers")}</Button>
                </>
              )}
            </Stack>
          </Box>
          <Box aria-hidden="true" sx={{ position: "absolute", right: -24, top: -24, bottom: -24, width: 280, pointerEvents: "none", display: { xs: "none", xl: "block" } }}>
            <StorageOutlined sx={{ position: "absolute", right: 130, top: 28, fontSize: 116, color: "rgba(255,255,255,0.10)" }} />
            <RouteOutlined sx={{ position: "absolute", right: 28, top: 96, fontSize: 96, color: "rgba(255,255,255,0.14)" }} />
            <ApiOutlined sx={{ position: "absolute", right: 150, bottom: 20, fontSize: 72, color: "rgba(255,255,255,0.12)" }} />
          </Box>
        </Stack>
      </Box>
      </Grid>
      <Grid size={{ xs: 12, lg: 8 }}>
      <Grid container spacing={3}>
        {/* 指标白名单：每张卡必须回答「看到之后做什么」——规模计数没有动作出口，不上仪表盘 */}
        {([
            ...(isAdmin ? [{ label: t("Users"), value: data.users, note: t("Login accounts"), icon: <PeopleAltOutlined />, color: "secondary" as const, to: "/users", spark: undefined as number[] | undefined }] : []),
            { label: t("Servers"), value: data.servers, note: t("{count} running", { count: data.runningServers }), icon: <StorageOutlined />, color: "primary" as const, to: "/servers", spark: undefined as number[] | undefined },
            { label: t("Missed or failed requests"), value: data.failedRequests, note: t("Open request logs to investigate"), icon: <WarningAmberOutlined />, color: "warning" as const, to: "/requests", spark: undefined as number[] | undefined },
            { label: t("Hit rate"), value: `${rate}%`, note: t("{matched} / {requests} matched", { matched: data.matchedRequests, requests: data.requests }), icon: <ApiOutlined />, color: "info" as const, to: "/requests", spark: (data.requestTrend || []).map((point) => point.matched || 0) as number[] | undefined },
          ])
            .map((card) => (
            <Grid size={{ xs: 12, sm: 6, lg: 6 }} key={String(card.label)}>
              <Metric label={card.label} value={card.value} note={card.note} icon={card.icon} color={card.color}
                spark={card.spark} onClick={() => navigate(card.to)} />
            </Grid>
          ))}
      </Grid>
      </Grid>
      </Grid>

      <Paper className="section dashboard-signal">
        <Stack direction={{ xs: "column", sm: "row" }} justifyContent="space-between" alignItems={{ xs: "flex-start", sm: "center" }} spacing={2}>
          <Box>
            <Typography variant="h6" color="text.primary">{t("Request trend")}</Typography>
            <Typography variant="body2" color="text.secondary">{rangeLabel}</Typography>
          </Box>
          <FormControl size="small">
            <Select value={rangeHours} onChange={(event) => setRangeHours(Number(event.target.value))} aria-label={t("Time range")}>
              {RANGE_OPTIONS.map((hours) => <MenuItem key={hours} value={hours}>{hours === 24 ? t("Last 24 hours") : hours === 168 ? t("Last 7 days") : t("Last 30 days")}</MenuItem>)}
            </Select>
          </FormControl>
        </Stack>
        <TrendChart trend={data.requestTrend} rangeHours={rangeHours} locale={locale} ariaLabel={t("Request trend")} />
        <Stack direction="row" spacing={2} className="trend-legend">
          <Typography variant="caption"><i className="legend-match" />{t("Matched")}</Typography>
          <Typography variant="caption"><i className="legend-failed" />{t("Missed or failed")}</Typography>
        </Stack>
      </Paper>

      <Grid container spacing={3}>
        <Grid size={{ xs: 12, lg: 7 }}>
          <Paper className="section insight-panel">
            <Stack direction={{ xs: "column", sm: "row" }} justifyContent="space-between" spacing={2}>
              <Box>
                <Typography variant="h6" color="text.primary">{t("Recent activity")}</Typography>
                <Typography variant="body2" color="text.secondary">{t("Latest requests in this range")}</Typography>
              </Box>
              <Stack direction="row" spacing={1}>
                <FormControl size="small">
                  <Select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value as RequestLogStatus | "ALL")} aria-label={t("Status")}>
                    <MenuItem value="ALL">{t("All statuses")}</MenuItem>
                    {data.statusBreakdown.map((item) => <MenuItem key={item.status} value={item.status}>{statusLabel(item.status, t)}</MenuItem>)}
                  </Select>
                </FormControl>
                <FormControl size="small">
                  <Select value={protocolFilter} onChange={(event) => setProtocolFilter(event.target.value)} aria-label={t("Protocol")}>
                    <MenuItem value="ALL">{t("All protocols")}</MenuItem>
                    {data.protocolBreakdown.map((item) => <MenuItem key={item.protocol} value={item.protocol}>{item.protocol}</MenuItem>)}
                  </Select>
                </FormControl>
              </Stack>
            </Stack>
            <Box className="activity-list">
              {!filteredRecent.length && <Typography color="text.secondary">{t("No requests in this range")}</Typography>}
              {filteredRecent.map((item) => <Button className="activity-row" key={item.id} onClick={() => navigate(`/requests?serverId=${item.serverId}`)}>
                <Box className={`activity-state ${item.status === "MATCHED" ? "is-match" : "is-problem"}`}>
                  {item.status === "MATCHED" ? <CheckCircleOutline /> : <WarningAmberOutlined />}
                </Box>
                <Box className="activity-main">
                  <Typography fontWeight={700}>{item.serverName || t("Server #{id}", { id: item.serverId })}</Typography>
                  <Typography variant="caption">{item.protocol} · {statusLabel(item.status, t)}</Typography>
                </Box>
                <Box className="activity-meta">
                  <Typography variant="caption">{item.durationMs} ms</Typography>
                  <Typography variant="caption">{new Date(item.createdAt).toLocaleString(locale)}</Typography>
                </Box>
                <ArrowForward />
              </Button>)}
            </Box>
          </Paper>
        </Grid>

        <Grid size={{ xs: 12, lg: 5 }}>
          <Paper className="section insight-panel">
            <Typography variant="h6" color="text.primary">{t("Problem servers")}</Typography>
            <Typography variant="body2" color="text.secondary">{rangeLabel}</Typography>
            <Box className="problem-list">
              {!data.problemServers.length && <Box className="healthy-state"><CheckCircleOutline /><Typography>{t("All healthy")}</Typography></Box>}
              {data.problemServers.map((server) => <Button key={server.serverId} onClick={() => navigate(`/servers/${server.serverId}`)}>
                <Box><Typography fontWeight={700}>{server.serverName || t("Server #{id}", { id: server.serverId })}</Typography><Typography variant="caption">{t("{failed} of {requests} need attention", { failed: server.failedRequests, requests: server.requests })}</Typography></Box>
                <ArrowForward />
              </Button>)}
            </Box>
          </Paper>
        </Grid>
      </Grid>

      <Grid container spacing={3}>
        <Grid size={{ xs: 12, md: 6 }}>
          <Paper className="section breakdown-panel">
            <Typography variant="h6" color="text.primary">{t("Status breakdown")}</Typography>
            <Stack direction="row" flexWrap="wrap" useFlexGap spacing={1} mt={2}>
              {data.statusBreakdown.map((item) => <Chip key={item.status} label={`${statusLabel(item.status, t)} · ${item.count}`} color={item.status === "MATCHED" ? "success" : item.count ? "warning" : "default"} variant="outlined" />)}
            </Stack>
          </Paper>
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <Paper className="section breakdown-panel">
            <Typography variant="h6" color="text.primary">{t("Protocol breakdown")}</Typography>
            <Stack spacing={1.5} mt={2}>
              {!data.protocolBreakdown.length && <Typography color="text.secondary">{t("No requests in this range")}</Typography>}
              {data.protocolBreakdown.map((item) => <Box className="protocol-row" key={item.protocol}>
                <Typography variant="body2">{item.protocol}</Typography>
                <Box className="protocol-track"><Box sx={{ width: `${(item.count / maxProtocol) * 100}%` }} /></Box>
                <Typography variant="body2" fontWeight={700}>{item.count}</Typography>
              </Box>)}
            </Stack>
          </Paper>
        </Grid>
      </Grid>
    </Box>
  );
}

function statusLabel(status: RequestLogStatus, t: (key: string) => string) {
  if (status === "MATCHED") return t("Matched");
  if (status === "ENDPOINT_MISS") return t("Endpoint miss");
  if (status === "SCENE_MISS") return t("Scene miss");
  return t("Error");
}


/** minimal apexcharts 柱状趋势图（虚线网格 + 圆角柱 + 轴标签），替代 CSS 手绘柱。 */
function TrendChart({ trend, rangeHours, locale, ariaLabel }: { trend: DashboardResponse["requestTrend"]; rangeHours: number; locale: string; ariaLabel: string }) {
  const { mode } = useColorMode();
  const theme = useTheme();
  // 图表色取自主题令牌（primary.light=dark 模式主色、warning.main、text.secondary），不硬编码（规范条款9）
  const matchedColor = theme.palette.primary.light;
  const failedColor = theme.palette.warning.main;
  const axisColor = theme.palette.text.secondary;
  const categories = (trend || []).map((point) => new Date(point.bucketStart).toLocaleString(locale, rangeHours === 24
    ? { hour: "2-digit", minute: "2-digit" }
    : { month: "short", day: "numeric" }));
  const matched = (trend || []).map((point) => (point.requests || 0) - (point.failed || 0));
  const failed = (trend || []).map((point) => point.failed || 0);
  return (
    <div role="img" aria-label={ariaLabel} style={{ marginTop: 24 }}>
      <Chart
        type="bar"
        height={280}
        series={[{ name: "matched", data: matched }, { name: "failed", data: failed }]}
        options={{
          chart: { type: "bar", stacked: true, toolbar: { show: false }, fontFamily: "inherit" },
          colors: [matchedColor, failedColor],
          plotOptions: { bar: { columnWidth: "40%", borderRadius: 4, borderRadiusApplication: "end" } },
          dataLabels: { enabled: false },
          legend: { show: false },
          grid: { strokeDashArray: 3, borderColor: axisColor },
          xaxis: { categories, axisBorder: { show: false }, axisTicks: { show: false }, labels: { style: { fontSize: "11px", colors: axisColor } } },
          yaxis: { labels: { style: { fontSize: "11px", colors: axisColor } } },
          tooltip: { theme: mode === "dark" ? "dark" : "light" },
        }}
      />
    </div>
  );
}
