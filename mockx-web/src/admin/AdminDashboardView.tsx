import { useEffect, useState } from 'react'
import { Box, Card, Chip, Paper, Stack, Typography } from '@mui/material'
import { FONT_DISPLAY } from '../theme'
import { getPlatformStats, PlatformStats } from './adminApi'
import { useI18n } from '../i18n'

/**
 * 仪表盘（/admin 默认视图）：平台级聚合——计数卡行 + 服务状态分布。
 * 指标卡形态对齐用户面 Metric 视觉（label subtitle2 + Barlow 700 响应式数值 + 说明行灰字），
 * 管理台独立组件域自建（不 import 用户面组件）。字段=GET /admin-api/stats 契约（已固化）。
 */

/** 指标数值字档（Barlow 700，响应式 24/26/30/32）：与用户面 metricValueSx 同档，管理台域自建副本 */
const metricValueSx = {
  fontFamily: FONT_DISPLAY,
  fontWeight: 700,
  lineHeight: 1.5,
  fontSize: { xs: 24, sm: 26, md: 30, lg: 32 },
} as const

/** 服务状态 → Chip 色（未知状态回退 default） */
const STATUS_COLOR: Record<string, 'success' | 'info' | 'warning' | 'error' | 'default'> = {
  RUNNING: 'success',
  STARTING: 'info',
  ERROR: 'error',
  STOPPED: 'default',
}

/** 指标卡：形态对齐用户面 Metric（p3、标签上/数值中/说明行下，右侧无迷你图——平台级无趋势源） */
function MetricCard({ label, value, note }: { label: string; value: string | number; note?: string }) {
  return (
    <Card sx={{ p: 3, height: '100%', display: 'flex', alignItems: 'center' }}>
      <Box sx={{ flexGrow: 1, minWidth: 0 }}>
        <Box sx={{ typography: 'subtitle2' }}>{label}</Box>
        <Box sx={{ ...metricValueSx, mt: 1.5, mb: 1 }}>{value}</Box>
        {note != null && <Box sx={{ typography: 'body2', lineHeight: 24 / 14, color: 'text.secondary' }}>{note}</Box>}
      </Box>
    </Card>
  )
}

export default function AdminDashboardView() {
  const { t } = useI18n()
  const [stats, setStats] = useState<PlatformStats | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let current = true
    getPlatformStats()
      .then((data) => { if (current) setStats(data) })
      .catch(() => { if (current) setError('加载失败') })
    return () => { current = false }
  }, [])

  if (error) return <Typography variant="body2" color="error">{error}</Typography>
  if (!stats) return <Typography variant="body2" color="text.secondary">加载中…</Typography>

  // 后端契约（GetPlatformStatsResp）平字段，本地拼装状态分布（配额汇总随配额退役删除）
  const statusDist = Object.entries({
    RUNNING: stats.runningServers,
    STOPPED: stats.stoppedServers,
  })

  return (
    <Stack spacing={3}>
      <Typography variant="h4" sx={{ fontSize: 24, lineHeight: 36 / 24, fontWeight: 700 }}>{t('Dashboard')}</Typography>
      <Box
        className="admin-dashboard-cards"
        sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, 1fr)', md: 'repeat(5, 1fr)' } }}
      >
        <MetricCard label="用户" value={stats.totalUsers} note="平台注册用户" />
        <MetricCard label="工作区" value={stats.totalWorkspaces} note="全平台工作区" />
        <MetricCard label="服务" value={stats.totalServers} note="mock 服务实例" />
        <MetricCard label="端点" value={stats.totalEndpoints} note="mock 端点总数" />
        <MetricCard label="今日请求量" value={stats.todayRequests} note="自今日 0 点累计" />
      </Box>

      <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 2 }}>
        <Typography variant="subtitle2" sx={{ mb: 1.5 }}>服务状态分布</Typography>
        {statusDist.length === 0 ? (
          <Typography variant="body2" color="text.secondary">暂无数据</Typography>
        ) : (
          <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap">
            {statusDist.map(([statusName, count]) => (
              <Chip key={statusName} size="small" variant="outlined" label={`${statusName} · ${count}`} color={STATUS_COLOR[statusName] ?? 'default'} />
            ))}
          </Stack>
        )}
      </Paper>

    </Stack>
  )
}
