import { FormEvent, useState } from 'react'
import { Alert, Box, Button, Card, CardContent, Stack, TextField, Typography } from '@mui/material'
import { Iconify } from '../components/iconify'

export default function AdminLoginPage({ onLogin, notice }: {
  onLogin: (username: string, password: string) => Promise<void>
  notice?: string
}) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (!username.trim() || !password || busy) return
    setBusy(true)
    setError(null)
    try {
      await onLogin(username.trim(), password)
    } catch {
      setError('登录失败：账号或密码不正确')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Box sx={{ minHeight: '100dvh', display: 'grid', placeItems: 'center', bgcolor: 'background.default', px: 2 }}>
      <Card sx={{ width: '100%', maxWidth: 400 }}>
        <CardContent sx={{ p: 4 }}>
          <Stack spacing={0.5} sx={{ mb: 3 }}>
            <Stack direction="row" spacing={1.5} alignItems="center">
              <Iconify icon="eva:shield-outline" sx={{ color: 'primary.main', width: 28, height: 28 }} />
              <Typography variant="h4">管理控制台</Typography>
            </Stack>
            <Typography variant="body2" color="text.secondary">平台管理员专用入口，与业务账号完全隔离。</Typography>
          </Stack>
          {notice && <Alert severity="warning" sx={{ mb: 2 }}>{notice}</Alert>}
          {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
          <form onSubmit={submit}>
            <Stack spacing={2}>
              <TextField label="管理员账号" value={username} onChange={(e) => setUsername(e.target.value)} fullWidth autoFocus />
              <TextField label="密码" type="password" value={password} onChange={(e) => setPassword(e.target.value)} fullWidth />
              <Button type="submit" variant="contained" size="large" disabled={!username.trim() || !password || busy}>
                {busy ? '登录中…' : '登录'}
              </Button>
            </Stack>
          </form>
        </CardContent>
      </Card>
    </Box>
  )
}
