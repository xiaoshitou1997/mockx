import { Iconify } from "../../components/iconify";
import { useRequestSequence } from "../../shared/hooks/useRequestSequence";
import {
  Box, Button, Card, CardHeader, Divider, FormControl, Grid2 as Grid, IconButton, MenuItem, Paper, Select, Skeleton, Stack,
  Typography, useMediaQuery, useTheme,
} from "@mui/material";
import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { DashboardResponse, dashboardApi, RequestLogStatus, TemplateSummary, templateApi } from "../../api";
import { useAuth } from "../../auth";
import { Chart, ChartLegends, useChart } from "../../components/chart";
import { useI18n } from "../../i18n";
import { LoadError, Metric, notify, shortDateTime, type MetricTrend } from "../../shared/components/Page";
import { useNotification } from "../../shared/components/Notification";
import { usePageTitle } from "../../shared/usePageTitle";
import { sparkFrom, type TrendPoint } from "./spark";
import { varAlpha } from "../../theme";

const RANGE_OPTIONS = [24, 168, 720];
/** 状态 → 系列色：跟实体走而非跟下标走（命中=主色，与趋势图「已命中」同色；其余依次为警示/信息/错误色）。 */
const STATUS_COLORS: Record<RequestLogStatus, "primary" | "warning" | "info" | "error"> = {
  MATCHED: "primary",
  ENDPOINT_MISS: "warning",
  SCENE_MISS: "info",
  ERROR: "error",
};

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
  // 精选模板（pro app-featured 位）：取前三条列表头数据，点击跳模板中心
  const [featured, setFeatured] = useState<TemplateSummary[]>();
  const [featuredIndex, setFeaturedIndex] = useState(0);
  const featuredCount = featured?.length || 0;
  const currentFeatured = featured?.[Math.min(featuredIndex, Math.max(featuredCount - 1, 0))];
  const handleFeaturedPrev = () => setFeaturedIndex((prev) => (featuredCount ? (prev === 0 ? featuredCount - 1 : prev - 1) : 0));
  const handleFeaturedNext = () => setFeaturedIndex((prev) => (featuredCount ? (prev === featuredCount - 1 ? 0 : prev + 1) : 0));
  useEffect(() => {
    templateApi.page({ page: 1, size: 3 }).then((page) => setFeatured(page.items)).catch(() => setFeatured([]));
  }, []);
  const { begin, isCurrent } = useRequestSequence();
  const load = () => {
    if (!isAdmin && !workspace) return;
    const sequence = begin();
    setLoadFailed(false);
    notify(
      (isAdmin ? dashboardApi.admin(rangeHours) : dashboardApi.mine(rangeHours)).then((next) => {
        if (isCurrent(sequence)) setData(next);
      }),
      () => {},
      (message) => { if (isCurrent(sequence)) notifyError(message); },
      () => { if (isCurrent(sequence)) setLoadFailed(true); },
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
    return loadFailed ? (
      <LoadError title={t("Dashboard")} onRetry={load} />
    ) : (
      <Grid container spacing={2}>
        {[0, 1, 2, 3].map((i) => <Grid key={i} size={{ xs: 12, sm: 6, md: 3 }}><Skeleton variant="rounded" height={120} /></Grid>)}
        <Grid size={12}><Skeleton variant="rounded" height={340} /></Grid>
      </Grid>
    );
  }

  const rate = data.requests ? Math.round((data.matchedRequests * 10000) / data.requests) / 100 : 0;
  const maxProtocol = Math.max(...data.protocolBreakdown.map((item) => item.count), 1);
  const filteredRecent = data.recentRequests.filter((item) =>
    (statusFilter === "ALL" || item.status === statusFilter)
    && (protocolFilter === "ALL" || item.protocol === protocolFilter));
  const rangeLabel = rangeHours === 24 ? t("Last 24 hours") : rangeHours === 168 ? t("Last 7 days") : t("Last 30 days");
  // 趋势徽标参数：环比率 + 周期文案（跟随时间范围选择器）+ 读屏标签；inverted=语义反转（未命中与失败：上涨=红色）
  const metricTrend = (changeRate: number | null | undefined, inverted = false): MetricTrend => ({
    rate: changeRate ?? null,
    periodLabel: rangeLabel,
    inverted,
    ariaLabel: `${changeRate != null ? (changeRate >= 0 ? "+" : "") + changeRate.toFixed(1) + "% " : ""}${t("vs previous period")}`,
  });

  return (
    <Box className="dashboard-overview" sx={{ "&&": { mt: 0 } }}>
      {/* 首排（规格 §四）：welcome 深色渐变卡（lg4）+ 指标卡 2×2（lg8） */}
      <Grid container spacing={3}>
        {/* pro app-overview：welcome 横幅 md8（灰 900→#161C24 渐变 + 主色径向光晕，2026-12-12 对齐） */}
        <Grid size={{ xs: 12, md: 8 }}>
          <Box
            className="dashboard-hero"
            sx={(theme) => ({
              p: { xs: 3, md: 5 }, borderRadius: 2, position: "relative", overflow: "hidden",
              minHeight: { md: 280 }, height: "100%", display: "flex", alignItems: "center",
              color: "common.white",
              backgroundImage: `linear-gradient(135deg, ${theme.palette.grey[900]} 0%, #161C24 100%)`,
            })}
          >
            <Box sx={(theme) => ({ top: 0, left: 0, width: 1, height: 1, position: "absolute", background: `radial-gradient(circle at 80% 20%, ${theme.palette.primary.dark} 0%, transparent 60%)`, opacity: 0.4, pointerEvents: "none" })} />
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
                      <Button color="inherit" variant="outlined" onClick={() => navigate("/roles")} endIcon={<Iconify icon="eva:arrow-forward-outline" size={20} />}
                        sx={{ color: "common.white", borderColor: "rgba(255,255,255,0.48)", "&:hover": { borderColor: "common.white", bgcolor: "rgba(255,255,255,0.08)" } }}>
                        {t("Roles")}
                      </Button>
                    </>
                  ) : (
                    <>
                      <Button color="inherit" variant="outlined" onClick={() => navigate("/templates")} endIcon={<Iconify icon="eva:arrow-forward-outline" size={20} />}
                        sx={{ color: "common.white", borderColor: "rgba(255,255,255,0.48)", "&:hover": { borderColor: "common.white", bgcolor: "rgba(255,255,255,0.08)" } }}>
                        {t("Browse templates")}
                      </Button>
                      <Button variant="contained" onClick={() => navigate("/servers")}>{t("View servers")}</Button>
                    </>
                  )}
                </Stack>
              </Box>
              <Box aria-hidden="true" sx={{ position: "absolute", right: -24, top: -24, bottom: -24, width: 280, pointerEvents: "none", display: { xs: "none", lg: "block" }} }>
                  <Iconify icon="eva:hard-drive-outline" size={116} sx={{ position: "absolute", right: 130, top: 28, color: "rgba(255,255,255,0.10)" }} />
                  <Iconify icon="eva:map-outline" size={96} sx={{ position: "absolute", right: 28, top: 96, color: "rgba(255,255,255,0.14)" }} />
                  <Iconify icon="eva:code-outline" size={72} sx={{ position: "absolute", right: 150, bottom: 20, color: "rgba(255,255,255,0.12)" }} />
                </Box>
            </Stack>
          </Box>
        </Grid>
        {/* pro app-featured 位（md4）：单条轮播——封面+灰 900 渐变遮罩+dots+箭头（对齐 app-featured.tsx，2026-12-12） */}
        <Grid size={{ xs: 12, md: 4 }}>
          <Card sx={{ height: 1, minHeight: 280, position: "relative", overflow: "hidden" }}>
            <Box sx={(theme) => ({ position: "absolute", inset: 0, background: `linear-gradient(160deg, ${varAlpha(theme.palette.primary.main, 0.32)} 0%, ${varAlpha(theme.palette.primary.dark, 0.10)} 100%)` })} />
            <Box sx={(theme) => ({ position: "absolute", inset: 0, background: `linear-gradient(to top, ${theme.palette.grey[900]} 0%, ${varAlpha(theme.palette.grey[900], 0.2)} 100%)` })} />
            <Typography sx={{ position: "absolute", left: 20, top: 10, zIndex: 9, fontSize: 44, fontWeight: 800, color: "common.white", opacity: 0.85 }}>
              {(currentFeatured?.protocol || "API").slice(0, 4)}
            </Typography>
            {/* pro 实测（2026-12-15）：指示点在左上、6px 圆点（激活=主绿），箭头仍在右上 */}
            <Box sx={{ position: "absolute", top: 16, left: 16, zIndex: 9, display: "flex", gap: 0.5 }}>
              {(featured || []).map((_, index) => (
                <Box key={index} onClick={() => setFeaturedIndex(index)} sx={{ width: 6, height: 6, borderRadius: "50%", cursor: "pointer", bgcolor: index === featuredIndex ? "primary.main" : "common.white", opacity: index === featuredIndex ? 1 : 0.4, transition: (t) => t.transitions.create(["background-color", "opacity"], { duration: t.transitions.duration.standard }) }} />
              ))}
            </Box>
            <Box sx={{ position: "absolute", top: 16, right: 16, zIndex: 9, display: "flex", alignItems: "center", gap: 1 }}>
              <IconButton size="small" aria-label={t("Previous")} onClick={handleFeaturedPrev} sx={{ color: "common.white", bgcolor: "rgba(0,0,0,0.3)", "&:hover": { bgcolor: "rgba(0,0,0,0.5)" } }}>
                <Iconify icon="eva:arrow-ios-back-outline" size={16} />
              </IconButton>
              <IconButton size="small" aria-label={t("Next")} onClick={handleFeaturedNext} sx={{ color: "common.white", bgcolor: "rgba(0,0,0,0.3)", "&:hover": { bgcolor: "rgba(0,0,0,0.5)" } }}>
                <Iconify icon="eva:arrow-ios-forward-outline" size={16} />
              </IconButton>
            </Box>
            <Box onClick={() => navigate("/templates")} sx={{ p: 3, left: 0, bottom: 0, zIndex: 9, width: 1, position: "absolute", color: "common.white", cursor: "pointer" }}>
              <Typography variant="caption" sx={{ color: "primary.light", fontWeight: 700, lineHeight: "18px" }}>{t("Featured templates")}</Typography>
              <Typography variant="subtitle1" sx={{ mt: 1, mb: 1, fontWeight: 700, fontSize: 19, lineHeight: 1.5 }} noWrap>{currentFeatured?.name || t("No templates.")}</Typography>
              <Typography variant="body2" sx={{ opacity: 0.8, color: "grey.300" }} noWrap>
                {currentFeatured?.description || t("No description provided.")}
              </Typography>
            </Box>
          </Card>
        </Grid>
      </Grid>
      {/* 指标部件行（pro app-widget 同排；白名单卡 lg3 一行） */}
      <Grid container spacing={3} sx={{ mt: 3 }}>
        <Grid size={{ xs: 12 }}>
          <Grid container spacing={3}>
{([
              ...(isAdmin ? [{ label: t("Users"), value: data.users, note: t("Login accounts"), color: "secondary" as const, to: "/users" }] : []),
              // 非 admin 第四卡=请求总量（2026-12-15 裁决）：值=全量计数、徽标=窗口环比、迷你图=趋势桶，直达请求日志
              ...(isAdmin ? [] : [{ label: t("Total requests"), value: data.requests, note: t("{count} requests in this range", { count: data.trendComparison?.requests ?? 0 }), color: "primary" as const, to: "/requests",
                spark: sparkFrom(data.requestTrend, "requests", locale), trend: metricTrend(data.trendComparison?.requestsChangeRate) }]),
              { label: t("Servers"), value: data.servers, note: t("{count} running", { count: data.runningServers }), color: "primary" as const, to: "/servers" },
              { label: t("Missed or failed requests"), value: data.failedRequests, note: t("Open request logs to investigate"), color: "warning" as const, to: "/requests",
                spark: sparkFrom(data.requestTrend, "failed", locale), trend: metricTrend(data.trendComparison?.failedChangeRate, true) },
              { label: t("Hit rate"), value: `${rate}%`, note: t("{matched} / {requests} matched", { matched: data.matchedRequests, requests: data.requests }), color: "info" as const, to: "/requests",
                spark: sparkFrom(data.requestTrend, "rate", locale), trend: metricTrend(data.trendComparison?.hitRateChangeRate) },
            ]).map((card) => (
              <Grid size={{ xs: 12, sm: 6, lg: 3 }} key={String(card.label)}>
                <Metric {...card} />
              </Grid>
            ))}

          
          </Grid>
        </Grid>
      </Grid>
      {/* 第二排：状态分布环形图（lg4）+ 请求趋势堆叠柱图（lg8）——与付费版「环形 + 柱图」同排的版式一致。
          上下相接的 Grid 容器之间没有行距，每排显式给出 24（同卡片间距） */}
      <Grid container spacing={3} sx={{ mt: 3 }}>
        <Grid size={{ xs: 12, lg: 4 }}>
          <StatusDonutCard data={data} rangeLabel={rangeLabel} locale={locale} />
        </Grid>
        <Grid size={{ xs: 12, lg: 8 }}>
          <TrendCard trend={data.requestTrend} rangeHours={rangeHours} rangeLabel={rangeLabel} locale={locale}
            value={rangeHours} onChange={setRangeHours} />
        </Grid>
      </Grid>

      {/* 第三排：最近活动（lg7）+ 右列上下两张（问题服务器 / 协议分布，lg5） */}
      <Grid container spacing={3} sx={{ mt: 3 }}>
        <Grid size={{ xs: 12, lg: 8 }}>
          <Card className="insight-panel" sx={{ height: 1 }}>
            <CardHeader
              title={t("Recent activity")}
              subheader={t("Latest requests in this range")}
              sx={{
                // 窄屏：筛选行落到标题下方（与标题并排会把标题挤成竖排）
                flexDirection: { xs: "column", sm: "row" },
                "& .MuiCardHeader-content": { minWidth: 0, alignSelf: { xs: "stretch", sm: "auto" } },
                "& .MuiCardHeader-action": { mt: { xs: 1.5, sm: 0 }, mb: { xs: 2, sm: 0 } },
              }}
              action={
                <Stack direction="row" spacing={1} sx={{ pt: 0.25 }}>
                  <FormControl size="small">
                    <Select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value as RequestLogStatus | "ALL")} aria-label={t("Status")} sx={{ height: 34, "& .MuiSelect-select": { pt: "4px", pb: "4px", fontWeight: 600, fontSize: 14 } }}>
                      <MenuItem value="ALL">{t("All statuses")}</MenuItem>
                      {data.statusBreakdown.map((item) => <MenuItem key={item.status} value={item.status}>{statusLabel(item.status, t)}</MenuItem>)}
                    </Select>
                  </FormControl>
                  <FormControl size="small">
                    <Select value={protocolFilter} onChange={(event) => setProtocolFilter(event.target.value)} aria-label={t("Protocol")} sx={{ height: 34, "& .MuiSelect-select": { pt: "4px", pb: "4px", fontWeight: 600, fontSize: 14 } }}>
                      <MenuItem value="ALL">{t("All protocols")}</MenuItem>
                      {data.protocolBreakdown.map((item) => <MenuItem key={item.protocol} value={item.protocol}>{item.protocol}</MenuItem>)}
                    </Select>
                  </FormControl>
                </Stack>
              }
            />
            <Box className="activity-list" sx={{ px: 2.5, pb: 1.5 }}>
              {!filteredRecent.length && <Typography color="text.secondary">{t("No requests in this range")}</Typography>}
              {filteredRecent.map((item) => <Button className="activity-row" key={item.id} onClick={() => navigate(`/requests?serverId=${item.serverId}`)}>
                <Box className={`activity-state ${item.status === "MATCHED" ? "is-match" : "is-problem"}`}>
                  {item.status === "MATCHED" ? <Iconify icon="eva:checkmark-circle-2-outline" size={20} /> : <Iconify icon="eva:alert-triangle-outline" size={20} />}
                </Box>
                <Box className="activity-main">
                  <Typography variant="subtitle2">{item.serverName || t("Server #{id}", { id: item.serverId })}</Typography>
                  <Typography variant="caption">{item.protocol} · {statusLabel(item.status, t)}</Typography>
                </Box>
                <Box className="activity-meta">
                  <Typography variant="caption">{item.durationMs} ms</Typography>
                  <Typography variant="caption">{shortDateTime(item.createdAt, locale)}</Typography>
                </Box>
                <Iconify icon="eva:arrow-forward-outline" size={20} />
              </Button>)}
            </Box>
          </Card>
        </Grid>
        <Grid size={{ xs: 12, lg: 4 }}>
          <Stack spacing={3} sx={{ height: 1 }}>
            <Card className="insight-panel" sx={{ flex: "1 1 auto" }}>
              <CardHeader title={t("Problem servers")} subheader={rangeLabel} />
              <Box className="problem-list" sx={{ px: 2.5, pb: 1.5 }}>
                {!data.problemServers.length && <Box className="healthy-state"><Iconify icon="eva:checkmark-circle-2-outline" size={20} /><Typography>{t("All healthy")}</Typography></Box>}
                {data.problemServers.map((server) => <Button key={server.serverId} onClick={() => navigate(`/servers/${server.serverId}`)}>
                  <Box><Typography variant="subtitle2">{server.serverName || t("Server #{id}", { id: server.serverId })}</Typography><Typography variant="caption">{t("{failed} of {requests} need attention", { failed: server.failedRequests, requests: server.requests })}</Typography></Box>
                  <Iconify icon="eva:arrow-forward-outline" size={20} />
                </Button>)}
              </Box>
            </Card>
            <Card className="breakdown-panel" sx={{ flex: "1 1 auto" }}>
              <CardHeader title={t("Protocol breakdown")} />
              <Stack spacing={1.5} sx={{ p: 3, pt: 2 }}>
                {!data.protocolBreakdown.length && <Typography color="text.secondary">{t("No requests in this range")}</Typography>}
                {data.protocolBreakdown.map((item) => <Box className="protocol-row" key={item.protocol}>
                  <Typography variant="body2">{item.protocol}</Typography>
                  <Box className="protocol-track"><Box sx={{ width: `${(item.count / maxProtocol) * 100}%` }} /></Box>
                  <Typography variant="body2" fontWeight={700}>{item.count}</Typography>
                </Box>)}
              </Stack>
            </Card>
          </Stack>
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

/** 请求趋势：已命中 + 未命中或失败 堆叠柱图（口径同仪表盘指标：failed = requests - matched）。 */
function TrendCard({ trend, rangeHours, rangeLabel, locale, value, onChange }: {
  trend: TrendPoint[]; rangeHours: number; rangeLabel: string; locale: string; value: number; onChange: (hours: number) => void;
}) {
  const { t } = useI18n();
  const theme = useTheme();
  const narrow = useMediaQuery(theme.breakpoints.down("sm"));
  const matchedLabel = t("Matched");
  const failedLabel = t("Missed or failed");
  const format = (amount: number) => amount.toLocaleString(locale);
  const categories = trend.map((point) => new Date(point.bucketStart).toLocaleString(locale, rangeHours === 24 // time-gate: allow 图表轴标签
    ? { hour: "2-digit", minute: "2-digit" }
    : { month: "short", day: "numeric" }));
  const matched = trend.map((point) => point.requests - point.failed);
  const failed = trend.map((point) => point.failed);
  // 桶多时稀疏轴标（24 桶显示 12 个、30 桶显示 10 个；窄屏再收一档为 6 / 4 个）。
  // 桌面宽度同时关掉斜排——apexcharts 按「全部桶的标签宽度」判断是否斜排，与 tickAmount 无关，不关会空着位置却斜排；
  // 窄屏保留它默认的斜排兜底
  const count = categories.length;
  const tickAmount = count > 24 ? (narrow ? 6 : 10) : count > 12 ? (narrow ? 4 : 12) : undefined;
  const options = useChart({
    chart: { stacked: true },
    // 填充类图形不描边（付费版预览实测：柱图 stroke.width = 0）
    stroke: { width: 0 },
    plotOptions: { bar: { columnWidth: "40%" } },
    xaxis: { categories, tickAmount, ...(tickAmount && !narrow ? { labels: { rotate: 0 } } : {}) },
    tooltip: { y: { formatter: (amount: number) => format(amount) } },
  });
  const series = [{ name: matchedLabel, data: matched }, { name: failedLabel, data: failed }];
  return (
    <Card className="dashboard-signal" sx={{ height: 1, display: "flex", flexDirection: "column" }}>
      <CardHeader
        title={t("Request trend")}
        subheader={rangeLabel}
        action={
          <FormControl size="small">
            <Select value={value} onChange={(event) => onChange(Number(event.target.value))} aria-label={t("Time range")} sx={{ height: 34, "& .MuiSelect-select": { pt: "4px", pb: "4px", fontWeight: 600, fontSize: 14 } }}>
              {RANGE_OPTIONS.map((hours) => <MenuItem key={hours} value={hours}>{hours === 24 ? t("Last 24 hours") : hours === 168 ? t("Last 7 days") : t("Last 30 days")}</MenuItem>)}
            </Select>
          </FormControl>
        }
      />
      <ChartLegends labels={[matchedLabel, failedLabel]} colors={options.colors as string[]}
        values={[format(matched.reduce((sum, amount) => sum + amount, 0)), format(failed.reduce((sum, amount) => sum + amount, 0))]}
        sx={{ px: 3, mt: 3, gap: 3 }} />
      <Chart type="bar" series={series} options={options} description={`${t("Request trend")}，${rangeLabel}`}
        sx={{ flexGrow: 1, minHeight: 320, py: 2.5, pl: 1, pr: 2.5 }} />
    </Card>
  );
}

/** 状态分布环形图：中心显示总量；悬停扇区时 apexcharts 自动把中心切为该状态名（扇区色）+ 数值。 */
function StatusDonutCard({ data, rangeLabel, locale }: { data: DashboardResponse; rangeLabel: string; locale: string }) {
  const { t } = useI18n();
  const theme = useTheme();
  const labels = data.statusBreakdown.map((item) => statusLabel(item.status, t));
  const counts = data.statusBreakdown.map((item) => item.count);
  const colors = data.statusBreakdown.map((item) => theme.palette[STATUS_COLORS[item.status]].main);
  const total = counts.reduce((sum, count) => sum + count, 0);
  const format = (amount: number) => amount.toLocaleString(locale);
  const options = useChart({
    chart: { sparkline: { enabled: true } },
    colors,
    labels,
    stroke: { width: 0 },
    plotOptions: {
      pie: {
        // 环形整体缩至 98%（付费版预览 2026-12-15 运行态实测 customScale=0.98）
        customScale: 0.98,
        donut: {
          size: "72%",
          labels: { total: { label: t("Total"), formatter: () => format(total) }, value: { formatter: (amount: number) => format(amount) } },
        },
      },
    },
    tooltip: { y: { formatter: (amount: number) => Number(amount).toLocaleString(locale) } },
  });
  return (
    <Card className="breakdown-panel" sx={{ height: 1 }}>
      {/* 付费版预览结构（2026-12-15 实测）：卡头 mb2 + 虚线分隔 + 环形 my3 + 图例区 pt4（原分隔线在图下方） */}
      <CardHeader title={t("Status breakdown")} subheader={rangeLabel} sx={{ mb: 2 }} />
      <Divider sx={{ borderStyle: "dashed" }} />
      {total > 0 ? (
        <Chart type="donut" series={counts} options={options} description={`${t("Status breakdown")}，${rangeLabel}`}
          sx={{ width: 240, height: 240, my: 3, mx: "auto" }} />
      ) : (
        <Box sx={{ width: 240, height: 240, my: 3, mx: "auto", display: "grid", placeItems: "center" }}>
          <Typography variant="body2" color="text.secondary">{t("No requests in this range")}</Typography>
        </Box>
      )}
      <Box sx={{ p: 3, pt: 4 }}>
        {/* 状态名带计数较长、一行放不下：按内容自适应列数的居中网格（1440 宽为 2×2、窄卡单列、宽卡一行） */}
        <ChartLegends labels={labels} colors={colors} sublabels={counts.map(format)}
          sx={{
            display: "grid",
            gridTemplateColumns: "repeat(auto-fit, minmax(min(100%, 7rem), max-content))",
            justifyContent: "center",
            justifyItems: "center",
            columnGap: 3,
            rowGap: 2,
          }} />
      </Box>
    </Card>
  );
}
