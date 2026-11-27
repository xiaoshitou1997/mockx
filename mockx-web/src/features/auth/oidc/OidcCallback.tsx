import { useEffect, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { Alert, Box, CircularProgress, Typography } from '@mui/material'
import { authApi } from '../../../api'
import { useAuth } from '../../../auth'
import { useI18n } from '../../../i18n'

/**
 * OIDC（Logto）授权码流程回调落点：
 * 后端成功后 302 到 /oidc-callback?code=<一次性码>，本组件持码调
 * /api/auth/oidc/exchange 换取 HttpOnly 会话 Cookie——token 不经 URL 持久化、不落本地存储。
 */
export function OidcCallback() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const { t } = useI18n()
  const { completeOidcLogin } = useAuth()
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const errorParam = searchParams.get('error')
    if (errorParam) {
      setError(errorParam === 'disabled'
        ? t('SSO account is disabled.')
        : t('SSO sign-in failed: {reason}', { reason: errorParam }))
      return
    }
    const code = searchParams.get('code')
    if (!code) {
      setError(t('Missing authorization code parameter.'))
      return
    }
    authApi.exchangeOidc(code)
      .then(async (data) => { await completeOidcLogin(data) })
      .then(() => navigate('/', { replace: true }))
      .catch((e: Error) => setError(t('SSO sign-in failed: {reason}', { reason: e.message })))
  }, [searchParams, completeOidcLogin, navigate, t])

  if (error) {
    return (
      <Box sx={{ maxWidth: 440, mx: 'auto', mt: 10 }}>
        <Alert severity='error'>{t('SSO sign-in failed')}：{error}</Alert>
      </Box>
    )
  }
  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', alignItems: 'center', mt: 12, gap: 2 }}>
      <CircularProgress />
      <Typography variant='body2' color='text.secondary'>{t('SSO sign-in in progress — entering the console…')}</Typography>
    </Box>
  )
}
