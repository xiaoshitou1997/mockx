import { useEffect, useMemo, useState } from 'react'
import { Box, Card, CardHeader, Chip, Link as MuiLink, Paper, Skeleton, Stack, Typography } from '@mui/material'
import { Link as RouterLink } from 'react-router-dom'
import { getPlatformStats, getPlatformTrend, usersPage, auditLogsPage, PlatformStats, PlatformTrendPoint, AdminUserItem, AdminAuditItem } from './adminApi'
import { Chart, ChartLegends, useChart } from '../components/chart'
import { LoadError, Metric, TableEmptyRow } from '../shared/components/Page'
import { useI18n } from '../i18n'

/**
 * 平台仪表盘（M3 丰富化 2026-12-21）：六指标卡 + 请求/注册趋势（30 天双视角）+ 服务器状态环形
 * + 最近注册/最近平台审计两表。数据四路并行；骨架镜像布局（延迟门防快数据闪烁）。
 */
export default function AdminDashboardView() {
  const { t } = useI18n()
  const [stats, setStats] = useState<PlatformStats | null>(null)
  const [trend, setTrend] = useState<PlatformTrendPoint[] | null>(null)
  const [recentUsers, setRecentUsers] = useState<AdminUserItem[] | null>(null)
  const [recentAudit, setRecentAudit] = useState<AdminAuditItem[] | null>(null)
  const [loadFailed, setLoadFailed] = useState(false)
  const [reload, setReload] = useState(0)
  const [trendView, setTrendView] = useState<'requests' | 'registrations'>('requests')

  useEffect(() => {
    let current = true
    setLoadFailed(false)
    Promise.all([
      getPlatformStats(),
      getPlatformTrend(30),
      usersPage(1, '', 8),
      auditLogsPage({ pageNumber: 1, pageSize: 8 } as never),
    ])
      .then(([s, tr, up, ap]) => {
        if (!current) return
        setStats(s)
        setTrend(tr)
        setRecentUsers(up.items)
        setRecentAudit(ap.items)
      })
      .catch(() => { if (current) setLoadFailed(true) })
    return () => { current = false }
  }, [reload])

  const dates = useMemo(() => trend?.map((p) => p.date.slice(5)) ?? [], [trend])
  const hits = useMemo(() => trend?.map((p) => p.hits) ?? [], [trend])
  const misses = useMemo(() => trend?.map((p) => p.missesAndErrors) ?? [], [trend])
  const regs = useMemo(() => trend?.map((p) => p.registrations) ?? [], [trend])
  const trendOptions = useChart({
    chart: { stacked: trendView === 'requests', toolbar: { show: false } },
    stroke: { width: 0 },
    plotOptions: { bar: { columnWidth: '38%' } },
    xaxis: { categories: dates, tickAmount: 10, labels: { rotate: 0 } },
  })
  const donutOptions = useChart({
    stroke: { width: 0 },
    labels: [t('Running'), t('Stopped')],
    legend: { show: false },
    dataLabels: { enabled: false },
  })
  const hitRate = stats && stats.todayHits + stats.todayMissesAndErrors > 0
    ? Math.round((stats.todayHits / (stats.todayHits + stats.todayMissesAndErrors)) * 100)
    : null

  if (loadFailed) return <LoadError title={t('Dashboard')} onRetry={() => setReload((n) => n + 1)} />

  return (
    <Stack spacing={3}>
      <Typography variant="h4" sx={{ fontSize: 24, lineHeight: 36 / 24, fontWeight: 700 }}>{t('Dashboard')}</Typography>

      <Box className="admin-dashboard-cards" sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, 1fr)', md: 'repeat(3, 1fr)', lg: 'repeat(6, 1fr)' } }}>
        {stats === null
          ? [0, 1, 2, 3, 4, 5].map((idx) => (
            <Paper key={idx} variant="outlined" sx={{ p: 3, borderRadius: 2 }}>
              <Skeleton width="40%" height={22} />
              <Skeleton width="55%" height={40} sx={{ mt: 1.5 }} />
            </Paper>
          ))
          : (
            <>
              <Metric label={t('Users')} value={stats.totalUsers} note={t('Registered users on the platform')} />
              <Metric label={t('Workspaces')} value={stats.totalWorkspaces} note={t('All workspaces')} />
              <Metric label={t('Servers')} value={stats.totalServers} note={t('Mock server instances')} />
              <Metric label={t('Endpoints')} value={stats.totalEndpoints} note={t('Total mock endpoints')} />
              <Metric label={t("Today's requests")} value={stats.todayRequests} note={t('Since midnight today')} />
              <Metric label={t('Today hit rate')} value={hitRate === null ? '—' : hitRate + '%'} note={t('Hits {hits} · misses and errors {misses}', { hits: stats.todayHits, misses: stats.todayMissesAndErrors })} />
            </>
          )}
      </Box>

      <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: '2fr 1fr' }, alignItems: 'stretch' }}>
        <Card className="admin-trend-card" sx={{ minWidth: 0, display: 'flex', flexDirection: 'column' }}>
          <CardHeader
            title={trendView === 'requests' ? t('Request trend (30 days)') : t('Registrations (30 days)')}
            action={
              <Stack direction="row" spacing={0.5} sx={{ bgcolor: 'action.hover', borderRadius: 1, p: 0.25 }}>
                {(['requests', 'registrations'] as const).map((v) => (
                  <Box
                    key={v}
                    component="button"
                    type="button"
                    onClick={() => setTrendView(v)}
                    aria-pressed={trendView === v}
                    sx={{
                      border: 0, borderRadius: 0.75, px: 1.25, py: 0.25, fontSize: 13, fontWeight: 600, cursor: 'pointer',
                      bgcolor: trendView === v ? 'background.paper' : 'transparent',
                      color: trendView === v ? 'text.primary' : 'text.secondary',
                    }}
                  >
                    {v === 'requests' ? t('Requests') : t('Registrations')}
                  </Box>
                ))}
              </Stack>
            }
          />
          {trend === null ? (
            <Box sx={{ p: 3, flex: 1 }}><Skeleton variant="rounded" height={280} /></Box>
          ) : (
            <>
              <Chart
                type="area"
                description={trendView === 'requests' ? t('Request trend (30 days)') : t('Registrations (30 days)')}
                series={trendView === 'requests'
                  ? [{ name: t('Hits'), data: hits }, { name: t('Misses and errors'), data: misses }]
                  : [{ name: t('Registrations'), data: regs }]}
                options={trendOptions}
              />
              {trendView === 'requests' && (
                <ChartLegends
                  labels={[t('Hits'), t('Misses and errors')]}
                  colors={trendOptions.colors as string[]}
                  values={[String(hits.reduce((a, b) => a + b, 0)), String(misses.reduce((a, b) => a + b, 0))]}
                  sx={{ px: 3, pb: 2.5 }}
                />
              )}
            </>
          )}
        </Card>
        <Card className="admin-status-card" sx={{ minWidth: 0, display: 'flex', flexDirection: 'column' }}>
          <CardHeader title={t('Server status breakdown')} subheader={t('Running and stopped mock servers')} />
          {stats === null ? (
            <Box sx={{ p: 3, flex: 1 }}><Skeleton variant="rounded" height={240} /></Box>
          ) : (
            <>
              <Chart type="donut" description={t('Server status breakdown')} sx={{ minHeight: 240, py: 2 }} series={[stats.runningServers, stats.stoppedServers]} options={donutOptions} />
              <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap" sx={{ px: 3, pb: 2.5 }}>
                <Chip size="small" color="success" variant="outlined" label={t('Running') + ' · ' + stats.runningServers} />
                <Chip size="small" variant="outlined" label={t('Stopped') + ' · ' + stats.stoppedServers} />
              </Stack>
            </>
          )}
        </Card>
      </Box>

      <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, alignItems: 'stretch' }}>
        <RecentPanel
          title={t('Recent registrations')}
          moreTo="/admin/users"
          loading={recentUsers === null}
          empty={t('No users yet.')}
          head={[t('Username'), t('Display name'), t('Created at')]}
          rows={(recentUsers ?? []).map((u) => [u.username, u.name || '—', (u.createdAt || '').slice(0, 10)])}
        />
        <RecentPanel
          title={t('Recent platform audit')}
          moreTo="/admin/audit"
          loading={recentAudit === null}
          empty={t('No audit events.')}
          head={[t('Created at'), t('Actor'), t('Action')]}
          rows={(recentAudit ?? []).map((a) => [(a.createdAt || '').replace('T', ' ').slice(0, 19), a.actorName || '—', a.action])}
        />
      </Box>
    </Stack>
  )
}

type RecentPanelProps = {
  title: string
  moreTo: string
  loading: boolean
  empty: string
  head: string[]
  rows: string[][]
}

function RecentPanel({ title, moreTo, loading, empty, head, rows }: RecentPanelProps) {
  const { t } = useI18n()
  return (
    <Card className="admin-recent-card" sx={{ minWidth: 0, display: 'flex', flexDirection: 'column' }}>
      <CardHeader
        title={title}
        action={<MuiLink component={RouterLink} to={moreTo} underline="none" variant="caption" sx={{ fontWeight: 700 }}>{t('View all')}</MuiLink>}
      />
      {loading ? (
        <Box sx={{ p: 3 }}><Skeleton variant="rounded" height={180} /></Box>
      ) : rows.length === 0 ? (
        <TableEmptyRow columns={head.length} message={empty} />
      ) : (
        <Box sx={{ px: 2, pb: 2, overflowX: 'auto' }}>
          <Box component="table" sx={{ width: 1, borderCollapse: 'collapse', fontSize: 13 }}>
            <thead>
              <tr>
                {head.map((h) => (
                  <Box component="th" key={h} sx={{ textAlign: 'left', py: 1, px: 1.5, color: 'text.secondary', fontWeight: 600, fontSize: 12, borderBottom: 1, borderColor: 'divider' }}>{h}</Box>
                ))}
              </tr>
            </thead>
            <tbody>
              {rows.map((row, idx) => (
                <Box component="tr" key={idx} sx={{ '&:hover': { bgcolor: 'action.hover' } }}>
                  {row.map((cell, ci) => (
                    <Box component="td" key={ci} sx={{ py: 1, px: 1.5, borderBottom: 1, borderColor: 'divider', color: ci === 0 ? 'text.primary' : 'text.secondary', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis', maxWidth: 220 }}>{cell}</Box>
                  ))}
                </Box>
              ))}
            </tbody>
          </Box>
        </Box>
      )}
    </Card>
  )
}
