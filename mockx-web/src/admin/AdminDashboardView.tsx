import { useEffect, useState } from 'react'
import { Box, Chip, Paper, Skeleton, Stack, Typography } from '@mui/material'
import { getPlatformStats, PlatformStats } from './adminApi'
import { LoadError, Metric, statusLabel } from '../shared/components/Page'
import { useI18n } from '../i18n'

/**
 * 平台仪表盘（HLD §6.12 状态族）：共享 Metric 组件（禁自建副本）；骨架/LoadError；
 * 状态分布 Chip 走共享 status() 语义色。
 */
export default function AdminDashboardView() {
  const { t } = useI18n()
  const [stats, setStats] = useState<PlatformStats | null>(null)
  const [loadFailed, setLoadFailed] = useState(false)
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let current = true
    setLoadFailed(false)
    getPlatformStats()
      .then((data) => { if (current) setStats(data) })
      .catch(() => { if (current) setLoadFailed(true) })
    return () => { current = false }
  }, [reload])

  if (loadFailed) return <LoadError title={t('Dashboard')} onRetry={() => setReload((n) => n + 1)} />

  return (
    <Stack spacing={3}>
      <Typography variant="h4" sx={{ fontSize: 24, lineHeight: 36 / 24, fontWeight: 700 }}>{t('Dashboard')}</Typography>
      {stats === null ? (
        <Stack direction="row" spacing={2} useFlexGap flexWrap="wrap">
          {[0, 1, 2, 3, 4].map((idx) => (
            <Paper key={idx} variant="outlined" sx={{ p: 3, borderRadius: 2, flex: '1 1 180px' }}>
              <Skeleton width="40%" height={22} />
              <Skeleton width="55%" height={40} sx={{ mt: 1.5 }} />
              <Skeleton width="70%" height={20} sx={{ mt: 1 }} />
            </Paper>
          ))}
        </Stack>
      ) : (
        <>
          <Box
            className="admin-dashboard-cards"
            sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, 1fr)', md: 'repeat(5, 1fr)' } }}
          >
            <Metric label={t('Users')} value={stats.totalUsers} note={t('Registered users on the platform')} />
            <Metric label={t('Workspaces')} value={stats.totalWorkspaces} note={t('All workspaces')} />
            <Metric label={t('Servers')} value={stats.totalServers} note={t('Mock server instances')} />
            <Metric label={t('Endpoints')} value={stats.totalEndpoints} note={t('Total mock endpoints')} />
            <Metric label={t("Today's requests")} value={stats.todayRequests} note={t('Since midnight today')} />
          </Box>
          <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 2 }}>
            <Typography variant="subtitle2" sx={{ mb: 1.5 }}>{t('Server status breakdown')}</Typography>
            <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap">
              {(["RUNNING", "STOPPED"] as const).map((statusName) => (
                <Chip key={statusName} size="small" variant="outlined"
                  label={`${t(statusLabel(statusName))} · ${statusName === "RUNNING" ? stats.runningServers : stats.stoppedServers}`}
                  color={statusName === "RUNNING" ? "success" : "default"} />
              ))}
            </Stack>
          </Paper>
        </>
      )}
    </Stack>
  )
}
