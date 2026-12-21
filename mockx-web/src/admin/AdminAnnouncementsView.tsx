import { useCallback, useEffect, useState } from 'react'
import {
  Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, Paper, Skeleton, Stack, Switch,
  Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography,
} from '@mui/material'
import { Iconify } from '../components/iconify'
import { useNotification } from '../shared/components/Notification'
import { EmptyRow, LoadError, notify, Page } from '../shared/components/Page'
import { ConfirmDialog } from '../shared/components/ConfirmDialog'
import { ListSkeleton } from '../shared/components/ListSkeleton'
import { AdminAnnouncement, announcementCreate, announcementDelete, announcementsList, announcementUpdate } from './adminApi'
import { useAuth } from '../auth'
import { useI18n } from '../i18n'

type DialogState = { kind: 'create' } | { kind: 'edit'; item: AdminAnnouncement } | null

/** 公告管理（HLD §6.12 状态族）：骨架/LoadError/toast/EmptyRow/ConfirmDialog；
 *  启用 Switch 即时保存（状态提示用 Switch 规范）；AUDITOR 只读（写动作隐藏、Switch 禁用）。 */
export default function AdminAnnouncementsView() {
  const { t } = useI18n()
  const { user } = useAuth()
  const canWrite = user?.role === 'SUPER' || user?.role === 'OPS'
  const { notifyError, notifySuccess, notifyDone } = useNotification()
  const [rows, setRows] = useState<AdminAnnouncement[] | undefined>(undefined)
  const [loadFailed, setLoadFailed] = useState(false)
  const [busy, setBusy] = useState(false)
  const [dialog, setDialog] = useState<DialogState>(null)
  const [pendingDelete, setPendingDelete] = useState<AdminAnnouncement | null>(null)

  const load = useCallback(() => {
    setLoadFailed(false)
    notify(
      announcementsList().then((data) => setRows(data)),
      () => {},
      notifyError,
      () => setLoadFailed(true),
    )
  }, [])
  useEffect(() => { load() }, [load])

  const act = async (fn: () => Promise<void>, successKey: string, tone: 'success' | 'done' = 'success') => {
    setBusy(true)
    try {
      await fn()
      tone === 'done' ? notifyDone(t(successKey)) : notifySuccess(t(successKey))
      setDialog(null)
      setPendingDelete(null)
      load()
    } finally {
      setBusy(false)
    }
  }

  if (loadFailed) return <LoadError title={t('Announcements')} onRetry={load} />

  return (
    <Stack spacing={2}>
      <Page
        title={t('Announcements')}
        action={canWrite && (
          <Button variant="contained" startIcon={<Iconify icon="eva:plus-outline" />} onClick={() => setDialog({ kind: 'create' })}>
            {t('New announcement')}
          </Button>
        )}
      >
      {rows === undefined ? (
        <ListSkeleton rows={5} />
      ) : (
        <TableContainer component={Paper} className="admin-announcement-list" sx={{ border: '1px solid', borderColor: 'divider', borderRadius: '16px' }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>{t('Title')}</TableCell>
                <TableCell>{t('Content')}</TableCell>
                <TableCell>{t('Enabled')}</TableCell>
                <TableCell>{t('Created at')}</TableCell>
                {canWrite && <TableCell align="right">{t('Actions')}</TableCell>}
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((row) => (
                <TableRow key={row.id}>
                  <TableCell>{row.title}</TableCell>
                  <TableCell sx={{ maxWidth: 360 }}>
                    <Typography variant="body2" noWrap title={row.content}>{row.content}</Typography>
                  </TableCell>
                  <TableCell>
                    <Switch checked={row.enabled} disabled={!canWrite || busy}
                      onChange={() => act(() => announcementUpdate(row.id, row.title, row.content, !row.enabled), 'Announcement saved.')}
                      slotProps={{ input: { 'aria-label': t('Enabled announcement') } }} />
                  </TableCell>
                  <TableCell>{(row.createdAt || '').slice(0, 10)}</TableCell>
                  {canWrite && (
                    <TableCell align="right">
                      <Button size="small" sx={{ minWidth: 0, px: 1, fontWeight: 600, color: 'text.secondary', '&:hover': { color: 'primary.main', bgcolor: 'transparent' } }}
                        onClick={() => setDialog({ kind: 'edit', item: row })}>{t('Edit')}</Button>
                      <Button size="small" sx={{ minWidth: 0, px: 1, fontWeight: 600, color: 'error.main', '&:hover': { bgcolor: 'transparent' } }}
                        onClick={() => setPendingDelete(row)}>{t('Delete')}</Button>
                    </TableCell>
                  )}
                </TableRow>
              ))}
              {rows.length === 0 && <EmptyRow columns={canWrite ? 5 : 4} message={t('No announcements yet.')} />}
            </TableBody>
          </Table>
        </TableContainer>
      )}
      </Page>
      <AnnouncementDialog
        state={dialog}
        busy={busy}
        onClose={() => setDialog(null)}
        onSubmit={(title, content, enabled) => {
          if (dialog?.kind === 'create') act(() => announcementCreate(title, content, enabled), 'Announcement created.')
          else if (dialog?.kind === 'edit') act(() => announcementUpdate(dialog.item.id, title, content, enabled), 'Announcement saved.')
        }}
      />
      <ConfirmDialog
        open={Boolean(pendingDelete)}
        title={t('Delete')}
        destructive
        pending={busy}
        confirmLabel={t('Delete')}
        onClose={() => setPendingDelete(null)}
        onConfirm={() => { if (pendingDelete) act(() => announcementDelete(pendingDelete.id), 'Announcement deleted.', 'done') }}
      >
        {t('Delete announcement "{name}"? It will no longer show on the user side.', { name: pendingDelete?.title || '' })}
      </ConfirmDialog>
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
  const { t } = useI18n()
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
    <Dialog open onClose={busy ? undefined : onClose} maxWidth="sm" fullWidth>
      <DialogTitle>{state.kind === 'create' ? t('New announcement') : t('Edit announcement')}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }}>
          <TextField label={t('Title')} value={title} onChange={(e) => setTitle(e.target.value)} fullWidth autoFocus />
          <TextField label={t('Content')} value={content} onChange={(e) => setContent(e.target.value)} fullWidth multiline minRows={4} />
          <Stack direction="row" alignItems="center" justifyContent="space-between">
            <Box>
              <Typography variant="body2" fontWeight={600}>{t('Enabled')}</Typography>
              <Typography variant="caption" color="text.secondary">{t('Once enabled it shows on the user-side settings page.')}</Typography>
            </Box>
            <Switch checked={enabled} onChange={(e) => setEnabled(e.target.checked)} slotProps={{ input: { 'aria-label': t('Enabled announcement') } }} />
          </Stack>
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>{t('Cancel')}</Button>
        <Button variant="contained" disabled={busy || !title.trim() || !content.trim()}
          onClick={() => onSubmit(title.trim(), content.trim(), enabled)}>
          {t('Confirm')}
        </Button>
      </DialogActions>
    </Dialog>
  )
}
