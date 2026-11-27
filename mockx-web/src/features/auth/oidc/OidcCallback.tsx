import { useEffect, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { Alert, Box, CircularProgress, Typography } from '@mui/material'

/**
 * OIDC（Logto）授权码流程回调落点：
 * 后端成功后 302 到 /oidc-callback?token=<MockX JWT>，本组件落库并进入应用。
 */
export function OidcCallback() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const [error, setError] = useState<string | null>(
    searchParams.get('error') || null,
  )

  useEffect(() => {
    if (error) return
    const token = searchParams.get('token')
    if (!token) {
      setError('缺少 token 参数')
      return
    }
    localStorage.setItem('mockx_token', token)
    navigate('/', { replace: true })
  }, [error, searchParams, navigate])

  if (error) {
    return (
      <Box sx={{ maxWidth: 440, mx: 'auto', mt: 10 }}>
        <Alert severity='error'>SSO 登录失败：{error}</Alert>
      </Box>
    )
  }
  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', alignItems: 'center', mt: 12, gap: 2 }}>
      <CircularProgress />
      <Typography variant='body2' color='text.secondary'>SSO 登录中，正在进入控制台…</Typography>
    </Box>
  )
}
