import { useCallback, useEffect, useState } from 'react'
import {
  Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, Paper, Stack, Switch,
  Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography,
} from '@mui/material'
import { Iconify } from '../components/iconify'
import { AdminAnnouncement, announcementCreate, announcementDelete, announcementsList, announcementUpdate } from './adminApi'

type DialogState = { kind: 'create' } | { kind: 'edit'; item: AdminAnnouncement } | null

/**
 * 公告管理：平台公告 CRUD——列表（标题/内容/启用 Switch/时间）+ 新建/编辑对话框 + 删除确认。
 * 启用 Switch 即时保存（状态提示用 Switch 规范，绝不用按钮样式）；AUDITOR 只读：写动作隐藏、Switch 禁用。
 */
export default function AdminAnnouncementsView({ readOnly = false }: { readOnly?: boolean }) {
  const [rows, setRows] = useState<AdminAnnouncement[]>([])
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [dialog, setDialog] = useState<DialogState>(null)
  const [pendingDelete, setPendingDelete] = useState<AdminAnnouncement | null>(null)

  const load = useCallback(() => {
    announcementsList().then(setRows).catch(() => setError('加载失败'))
  }, [])
  useEffect(() => { load() }, [load])

  const act = async (fn: () => Promise<void>, successMessage: string) => {
    setBusy(true)
    setError(null)
    setNotice(null)
    try {
      await fn()
      setNotice(successMessage)
      setDialog(null)
      setPendingDelete(null)
      load()
    } catch {
      setError('操作失败，请重试')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Stack spacing={2}>
      <Stack direction="row" spacing={1.5} alignItems="center">
        <Box sx={{ flex: 1 }} />
        {!readOnly && (
          <Button variant="contained" startIcon={<Iconify icon="eva:plus-outline" />} onClick={() => setDialog({ kind: 'create' })}>
            新建公告
          </Button>
        )}
      </Stack>
      {error && <Typography variant="body2" color="error">{error}</Typography>}
      {notice && <Typography variant="body2" color="success.main">{notice}</Typography>}
      <TableContainer component={Paper} className="admin-announcement-list" sx={{ border: '1px solid', borderColor: 'divider', borderRadius: '16px' }}>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>标题</TableCell>
              <TableCell>内容</TableCell>
              <TableCell>启用</TableCell>
              <TableCell>更新时间</TableCell>
              {!readOnly && <TableCell align="right">操作</TableCell>}
            </TableRow>
          </TableHead>
          <TableBody>
            {rows.map((item) => (
              <TableRow key={item.id}>
                <TableCell>{item.title}</TableCell>
                <TableCell sx={{ maxWidth: 320 }}>
                  <Typography variant="body2" noWrap>{item.content}</Typography>
                </TableCell>
                <TableCell>
                  <Switch
                    checked={item.enabled}
                    disabled={readOnly || busy}
                    onChange={(e) => act(
                      () => announcementUpdate(item.id, item.title, item.content, e.target.checked),
                      e.target.checked ? '公告已启用' : '公告已停用',
                    )}
                    inputProps={{ 'aria-label': `启用公告：${item.title}` }}
                  />
                </TableCell>
                <TableCell>{(item.updatedAt || item.createdAt || '').replace('T', ' ').slice(0, 19)}</TableCell>
                {!readOnly && (
                  <TableCell align="right">
                    <Button size="small" disabled={busy} onClick={() => setDialog({ kind: 'edit', item })}
                      sx={{ minWidth: 0, px: 1, fontWeight: 600, color: 'text.secondary', '&:hover': { color: 'primary.main', bgcolor: 'transparent' } }}>
                      编辑
                    </Button>
                    <Button size="small" disabled={busy} onClick={() => setPendingDelete(item)}
                      sx={{ minWidth: 0, px: 1, fontWeight: 600, color: 'error.main', '&:hover': { bgcolor: 'transparent' } }}>
                      删除
                    </Button>
                  </TableCell>
                )}
              </TableRow>
            ))}
            {rows.length === 0 && (
              <TableRow><TableCell colSpan={readOnly ? 4 : 5} align="center" sx={{ py: 4, color: 'text.secondary' }}>暂无公告</TableCell></TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>
      <AnnouncementDialog
        state={dialog}
        busy={busy}
        onClose={() => setDialog(null)}
        onSubmit={(title, content, enabled) => {
          if (dialog?.kind === 'create') act(() => announcementCreate(title, content, enabled), '公告已创建')
          else if (dialog?.kind === 'edit') act(() => announcementUpdate(dialog.item.id, title, content, enabled), '公告已保存')
        }}
      />
      <Dialog open={Boolean(pendingDelete)} onClose={() => setPendingDelete(null)} maxWidth="xs" fullWidth>
        <DialogTitle>删除公告</DialogTitle>
        <DialogContent>
          <Typography variant="body2">确定删除公告「{pendingDelete?.title}」？删除后用户面不再展示。</Typography>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setPendingDelete(null)}>取消</Button>
          <Button color="error" variant="contained" disabled={busy}
            onClick={() => { if (pendingDelete) act(() => announcementDelete(pendingDelete.id), '公告已删除') }}>
            删除
          </Button>
        </DialogActions>
      </Dialog>
    </Stack>
  )
}

/** 新建/编辑对话框：表单只含字段+主操作（必填未满足禁用主按钮） */
function AnnouncementDialog({ state, busy, onClose, onSubmit }: {
  state: DialogState
  busy: boolean
  onClose: () => void
  onSubmit: (title: string, content: string, enabled: boolean) => void
}) {
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [enabled, setEnabled] = useState(true)
  useEffect(() => {
    if (state?.kind === 'edit') {
      setTitle(state.item.title)
      setContent(state.item.content)
      setEnabled(state.item.enabled)
    } else {
      setTitle('')
      setContent('')
      setEnabled(true)
    }
  }, [state])
  if (!state) return null
  return (
    <Dialog open onClose={onClose} maxWidth="sm" fullWidth>
      <DialogTitle>{state.kind === 'create' ? '新建公告' : '编辑公告'}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }}>
          <TextField label="标题" value={title} onChange={(e) => setTitle(e.target.value)} fullWidth autoFocus />
          <TextField label="内容" value={content} onChange={(e) => setContent(e.target.value)} fullWidth multiline minRows={4} />
          <Stack direction="row" alignItems="center" justifyContent="space-between">
            <Box>
              <Typography variant="body2" fontWeight={600}>启用</Typography>
              <Typography variant="caption" color="text.secondary">启用后立即在用户面设置页展示</Typography>
            </Box>
            <Switch checked={enabled} onChange={(e) => setEnabled(e.target.checked)} inputProps={{ 'aria-label': '启用公告' }} />
          </Stack>
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>取消</Button>
        <Button variant="contained" disabled={busy || !title.trim() || !content.trim()}
          onClick={() => onSubmit(title.trim(), content.trim(), enabled)}>
          确定
        </Button>
      </DialogActions>
    </Dialog>
  )
}
