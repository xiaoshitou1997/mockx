import { useEffect, useMemo, useState } from 'react'
import { Box, Card, CardHeader, Paper, Skeleton, Stack, ToggleButton, ToggleButtonGroup, Typography, useTheme } from '@mui/material'
import { getPlatformStats, getPlatformTrend, PlatformStats, PlatformTrendPoint } from './adminApi'
import { Chart, ChartLegends, useChart } from '../components/chart'
import { LoadError, Metric, Page } from '../shared/components/Page'
import { useI18n } from '../i18n'
import { PROTOCOL_CHART_COLORS, REQUEST_STATUS_KEYS, requestStatusMeta } from '../shared/mappings'

const RANGE_OPTIONS: Array<{ hours: number; labelKey: string }> = [
  { hours: 24, labelKey: 'Last 24 hours' },
  { hours: 168, labelKey: 'Last 7 days' },
  { hours: 720, labelKey: 'Last 30 days' },
]

/**
 * 平台仪表盘（2026-12-22 V2 运营驾驶舱）：按业务三问组织——
 * 一问增长（用户/请求/命中率/未命中与失败，窗口口径+环比）、二问配置健康（工作区/服务器/端点/场景）、
 * 三问流量结构（注册趋势+调用趋势双图、状态+协议双扇形）。范围选择器联动请求类卡；趋势图固定 30 天看长期走向。
 * 业务列表不进仪表盘（2026-12-22 用户裁决）：用户/审计明细各有列表页承载。
 */
export default function AdminDashboardView() {
  const { t } = useI18n()
  const [rangeHours, setRangeHours] = useState(168)
  const [stats, setStats] = useState<PlatformStats | null>(null)
  const [trend, setTrend] = useState<PlatformTrendPoint[] | null>(null)
  const [loadFailed, setLoadFailed] = useState(false)
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let current = true
    setLoadFailed(false)
    Promise.all([getPlatformStats(rangeHours), getPlatformTrend(30)])
      .then(([s, tr]) => {
        if (!current) return
        setStats(s)
        setTrend(tr)
      })
      .catch(() => { if (current) setLoadFailed(true) })
    return () => { current = false }
  }, [reload, rangeHours])

  const dates = useMemo(() => trend?.map((p) => p.date.slice(5)) ?? [], [trend])
  const regs = useMemo(() => trend?.map((p) => p.registrations) ?? [], [trend])
  const hits = useMemo(() => trend?.map((p) => p.hits) ?? [], [trend])
  const misses = useMemo(() => trend?.map((p) => p.missesAndErrors) ?? [], [trend])

  const theme = useTheme()
  const regOptions = useChart({
    chart: { toolbar: { show: false }, zoom: { enabled: false } },
    stroke: { width: 2, curve: 'smooth' },
    xaxis: { categories: dates, tickAmount: 10, labels: { rotate: 0 } },
    colors: [theme.palette.primary.main],
  })
  const reqOptions = useChart({
    chart: { stacked: true, toolbar: { show: false }, zoom: { enabled: false } },
    stroke: { width: 0 },
    plotOptions: { bar: { columnWidth: '38%' } },
    xaxis: { categories: dates, tickAmount: 10, labels: { rotate: 0 } },
    colors: [theme.palette.primary.main, theme.palette.warning.main],
  })
  const statusLabels = REQUEST_STATUS_KEYS.map((k) => t(requestStatusMeta(k).labelKey))
  const statusOptions = useChart({
    stroke: { width: 0 },
    labels: statusLabels,
    legend: { show: false },
    dataLabels: { enabled: false },
    colors: REQUEST_STATUS_KEYS.map((k) => requestStatusMeta(k).hex),
  })
  const protocolLabels = useMemo(() => stats?.protocolBreakdown.map((p) => p.protocol) ?? [], [stats])
  const protocolOptions = useChart({
    stroke: { width: 0 },
    labels: protocolLabels,
    legend: { show: false },
    dataLabels: { enabled: false },
    colors: PROTOCOL_CHART_COLORS,
  })

  const cardSkeletons = (count: number) =>
    Array.from({ length: count }, (_, idx) => (
      <Paper key={idx} variant="outlined" sx={{ p: 3, borderRadius: 2 }}>
        <Skeleton width="40%" height={22} />
        <Skeleton width="55%" height={44} sx={{ mt: 1.5 }} />
      <Skeleton width="70%" height={20} sx={{ mt: 1 }} />
      </Paper>
    ))

  if (loadFailed) return <LoadError title={t('Dashboard')} onRetry={() => setReload((n) => n + 1)} />

  const periodLabel = t('vs previous window')
  const statusCounts = stats ? REQUEST_STATUS_KEYS.map((k) => stats.statusBreakdown.find((s) => s.status === k)?.count ?? 0) : []
  // 空态语义修正（统一规范 §3.2 禁令）：Skeleton 只表示加载中；数据已加载且全零=真空态文案
  const statusEmpty = stats !== null && statusCounts.every((c) => c === 0)
  const protocolEmpty = stats !== null && stats.protocolBreakdown.length === 0

  return (
    <Page
      title={t('Dashboard')}
      action={
        <ToggleButtonGroup
          exclusive
          size="small"
          value={rangeHours}
          onChange={(_, v) => { if (v !== null) setRangeHours(v) }}
          aria-label={t('Stats range')}
        >
          {RANGE_OPTIONS.map((r) => (
            <ToggleButton key={r.hours} value={r.hours} sx={{ px: 1.25, py: 0.5, fontSize: 13, fontWeight: 600 }}>
              {t(r.labelKey)}
            </ToggleButton>
          ))}
        </ToggleButtonGroup>
      }
    >
      <Stack spacing={3}>

      <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, 1fr)', lg: 'repeat(4, 1fr)' } }}>
        {stats === null
          ? cardSkeletons(4)
          : (
            <>
              <Metric label={t('Users')} value={stats.totalUsers} note={t('Registered users on the platform')} />
              <Metric
                label={t('Requests')}
                value={stats.rangeRequests}
                trend={{ rate: stats.requestsChangeRate, periodLabel, ariaLabel: t('Requests') }}
              />
              <Metric
                label={t('Hit rate')}
                value={stats.hitRate === null ? '—' : stats.hitRate + '%'}
                note={t('Hits {hits} · misses and errors {misses}', { hits: stats.rangeHits, misses: stats.rangeMissesAndErrors })}
              />
              <Metric
                label={t('Misses and errors')}
                value={stats.rangeMissesAndErrors}
                trend={{ rate: stats.missesChangeRate, periodLabel, inverted: true, ariaLabel: t('Misses and errors') }}
              />
            </>
          )}
      </Box>

      <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, 1fr)', lg: 'repeat(4, 1fr)' } }}>
        {stats === null
          ? cardSkeletons(4)
          : (
            <>
              <Metric label={t('Workspaces')} value={stats.totalWorkspaces} note={t('All workspaces')} />
              <Metric
                label={t('Servers')}
                value={stats.totalServers}
                note={t('{running} running · {stopped} stopped', { running: stats.runningServers, stopped: stats.stoppedServers })}
              />
              <Metric label={t('Endpoints')} value={stats.totalEndpoints} note={t('Total mock endpoints')} />
              <Metric label={t('Scenes')} value={stats.totalScenes} note={t('Total mock scenes')} />
            </>
          )}
      </Box>

      <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, alignItems: 'stretch' }}>
        <Card sx={{ minWidth: 0, display: 'flex', flexDirection: 'column' }}>
          <CardHeader title={t('User registrations')} subheader={t('Last 30 days')} />
          {trend === null ? (
            <Box sx={{ p: 3 }}><Skeleton variant="rounded" height={240} /></Box>
          ) : (
            <Chart
              type="area"
              description={t('User registrations')}
              series={[{ name: t('Registrations'), data: regs }]}
              options={regOptions}
              sx={{ minHeight: 260 }}
            />
          )}
        </Card>
        <Card sx={{ minWidth: 0, display: 'flex', flexDirection: 'column' }}>
          <CardHeader title={t('API requests')} subheader={t('Last 30 days')} />
          {trend === null ? (
            <Box sx={{ p: 3 }}><Skeleton variant="rounded" height={240} /></Box>
          ) : (
            <Chart
              type="bar"
              description={t('API requests')}
              series={[
                { name: t('Matched'), data: hits },
                { name: t('Misses and errors'), data: misses },
              ]}
              options={reqOptions}
              sx={{ minHeight: 260 }}
            />
          )}
        </Card>
      </Box>

      <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, alignItems: 'stretch' }}>
        <Card sx={{ minWidth: 0, display: 'flex', flexDirection: 'column' }}>
          <CardHeader title={t('Status breakdown')} />
          {stats === null ? (
            <Box sx={{ p: 3 }}><Skeleton variant="rounded" height={200} /></Box>
          ) : statusEmpty ? (
            <Box sx={{ p: 3, minHeight: 200, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
              <Typography variant="body2" color="text.secondary">{t('No requests in this range')}</Typography>
            </Box>
          ) : (
            <>
              <Chart
                type="donut"
                description={t('Status breakdown')}
                series={statusCounts}
                options={statusOptions}
                sx={{ minHeight: 200 }}
              />
              <ChartLegends
                labels={statusLabels}
                colors={REQUEST_STATUS_KEYS.map((k) => requestStatusMeta(k).hex)}
                values={statusCounts.map((c) => String(c))}
                sx={{ px: 3, pb: 2.5 }}
              />
            </>
          )}
        </Card>
        <Card sx={{ minWidth: 0, display: 'flex', flexDirection: 'column' }}>
          <CardHeader title={t('Protocol distribution')} />
          {stats === null ? (
            <Box sx={{ p: 3 }}><Skeleton variant="rounded" height={200} /></Box>
          ) : protocolEmpty ? (
            <Box sx={{ p: 3, minHeight: 200, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
              <Typography variant="body2" color="text.secondary">{t('No requests in this range')}</Typography>
            </Box>
          ) : (
            <>
              <Chart
                type="donut"
                description={t('Protocol distribution')}
                series={stats.protocolBreakdown.map((p) => p.count)}
                options={protocolOptions}
                sx={{ minHeight: 200 }}
              />
              <ChartLegends
                labels={protocolLabels}
                colors={PROTOCOL_CHART_COLORS.slice(0, stats.protocolBreakdown.length)}
                values={stats.protocolBreakdown.map((p) => String(p.count))}
                sx={{ px: 3, pb: 2.5 }}
              />
            </>
          )}
        </Card>
      </Box>
      </Stack>
    </Page>
  )
}
