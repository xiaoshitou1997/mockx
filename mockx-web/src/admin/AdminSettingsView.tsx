import { useCallback, useEffect, useState } from 'react'
import { Button, Paper, Radio, RadioGroup, FormControlLabel, Skeleton, Stack, Switch, Typography } from '@mui/material'
import { settingsGet, settingsUpdate } from './adminApi'
import { useAuth } from '../auth'
import { useI18n } from '../i18n'
import { LoadError, notify, Page } from '../shared/components/Page'
import { useNotification } from '../shared/components/Notification'

/**
 * 系统设置（平台设计 D2 批）：运行时可变配置——DB 行为准、无行回落初始缺省。
 * 首个键：开放自助注册（Switch 行：状态提示用 Switch 规范，绝不用按钮样式）。
 * 权限双层：前端 canWrite（SUPER/OPS）禁用控件，后端 /admin-api/settings requireWriteRole 同口径。
 */
export default function AdminSettingsView() {
  const { t } = useI18n()
  const { user } = useAuth()
  const canWrite = user?.role === 'SUPER' || user?.role === 'OPS'
  const { notifyError } = useNotification()
  const [registrationEnabled, setRegistrationEnabled] = useState<boolean | null>(null)
  const [mcpToolSurface, setMcpToolSurface] = useState<string | null>(null)
  const [savedSurface, setSavedSurface] = useState<string | null>(null)
  const [savedValue, setSavedValue] = useState<boolean | null>(null)
  const [loadFailed, setLoadFailed] = useState(false)
  const [busy, setBusy] = useState(false)

  const load = useCallback(() => {
    settingsGet()
      .then((data) => { setRegistrationEnabled(data.registrationEnabled); setSavedValue(data.registrationEnabled); setMcpToolSurface(data.mcpToolSurface); setSavedSurface(data.mcpToolSurface); setLoadFailed(false) })
      .catch(() => setLoadFailed(true))
  }, [])
  useEffect(() => { load() }, [load])

  const dirty = (savedValue !== null && registrationEnabled !== savedValue) || (savedSurface !== null && mcpToolSurface !== savedSurface)

  const save = () => {
    if (busy || !dirty || !canWrite) return
    setBusy(true)
    notify(
      settingsUpdate({ registrationEnabled: !!registrationEnabled, mcpToolSurface: mcpToolSurface || 'fine_grained' }).then(() => { setSavedValue(registrationEnabled); setSavedSurface(mcpToolSurface || 'fine_grained') }),
      () => notifyError(t('Settings saved.')),
      notifyError,
    ).finally(() => setBusy(false))
  }

  if (loadFailed) return <LoadError title={t('Settings')} onRetry={load} />

  return (
    <Page
      title={t('Settings')}
      action={dirty && canWrite ? (
        <Button variant="contained" disabled={busy} onClick={save}>
          {t('Save')}
        </Button>
      ) : undefined}
    >
      {/* 同构骨架（统一规范 §3.2）：两张设置卡同构（标题/说明/控件三行） */}
      {registrationEnabled === null ? (
        <Stack spacing={2}>
          <Paper className="settings-card" sx={{ p: 3 }}>
            <Skeleton width={180} height={32} />
            <Skeleton width={320} height={24} sx={{ mt: 1 }} />
            <Skeleton width={220} height={40} sx={{ mt: 2 }} />
          </Paper>
          <Paper className="settings-card" sx={{ p: 3 }}>
            <Skeleton width={200} height={32} />
            <Skeleton width={360} height={24} sx={{ mt: 1 }} />
            <Skeleton width={240} height={28} sx={{ mt: 2 }} />
          </Paper>
        </Stack>
      ) : (
        <>
        <Paper className="settings-card" sx={{ p: 3 }}>
          <Stack spacing={1} mb={2}>
            <Typography variant="h6">{t('Registration')}</Typography>
            <Typography variant="body2" sx={{ color: 'text.secondary' }}>
              {t('Allow visitors to create accounts from the sign-in page; existing accounts are unaffected.')}
            </Typography>
          </Stack>
          <Stack direction="row" spacing={1.5} alignItems="center">
            <Switch
              checked={registrationEnabled}
              disabled={!canWrite || busy}
              onChange={(e) => setRegistrationEnabled(e.target.checked)}
              aria-label={t('Registration switch')}
              slotProps={{ input: { role: 'switch' } }}
            />
            <Typography variant="body2">{t('Open self-service registration')}</Typography>
          </Stack>
          {!canWrite && (
            <Typography variant="caption" sx={{ display: 'block', mt: 1.5, color: 'text.secondary' }}>
              {t('View only. SUPER or OPS can modify settings.')}
            </Typography>
          )}
        </Paper>
        <Paper className="settings-card" sx={{ p: 3 }}>
          <Stack spacing={1} mb={2}>
            <Typography variant="h6">{t('MCP tool surface')}</Typography>
            <Typography variant="body2" sx={{ color: 'text.secondary' }}>
              {t('Choose how AI clients use MockX via MCP: fine-grained CRUD tools for self-design, or delegate to the MockX agent.')}
            </Typography>
          </Stack>
          <RadioGroup value={mcpToolSurface || 'fine_grained'} onChange={(e) => setMcpToolSurface(e.target.value)} aria-label={t('MCP tool surface radios')}>
            <FormControlLabel value="fine_grained" control={<Radio disabled={!canWrite || busy} />} label={t('Fine-grained tools (design yourself)')} />
            <FormControlLabel value="delegate" control={<Radio disabled={!canWrite || busy} />} label={t('Delegate to MockX agent')} />
          </RadioGroup>
        </Paper>
        </>
      )}
    </Page>
  )
}
