import { useCallback, useEffect, useState } from 'react'
import { Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Button } from '@mui/material'
import { EmptyRow, LoadError, notify, Page } from '../shared/components/Page'
import { ListSkeleton } from '../shared/components/ListSkeleton'
import { PaginationFooter } from '../shared/components/PaginationFooter'
import { AdminAuditItem, auditLogsPage, Page as ApiPage } from './adminApi'
import { useI18n } from '../i18n'

/**
 * 平台审计（AUDITOR 主场，页面天然只读；HLD §6.12 状态族）。
 * 筛选行=操作者关键词 + 动作关键词；契约 GET /admin-api/audit-logs/page。
 * 动作枚举经 t() 中文化（键=枚举名，与用户面审计页同约定）。
 */
export default function AdminAuditView() {
  const { t } = useI18n()
  const [page, setPage] = useState<ApiPage<AdminAuditItem> | undefined>(undefined)
  const [pageNumber, setPageNumber] = useState(1)
  const [pageSize, setPageSize] = useState(20)
  const [actorKeyword, setActorKeyword] = useState('')
  const [actionKeyword, setActionKeyword] = useState('')
  const [applied, setApplied] = useState<{ actor: string; action: string }>({ actor: '', action: '' })
  const [loadFailed, setLoadFailed] = useState(false)

  const load = useCallback((pn: number, ps: number, f: { actor: string; action: string }) => {
    setLoadFailed(false)
    notify(
      auditLogsPage({ pageNumber: pn, pageSize: ps, actorUsername: f.actor || undefined, action: f.action || undefined })
        .then((data) => setPage(data)),
      () => {},
      () => setLoadFailed(true),
      () => setLoadFailed(true),
    )
  }, [])
  useEffect(() => { load(pageNumber, pageSize, applied) }, [pageNumber, pageSize, applied, load])

  if (loadFailed) return <LoadError title={t('Audit logs')} onRetry={() => load(pageNumber, pageSize, applied)} />

  return (
    <Stack spacing={2}>
      <Page
        title={t('Audit logs')}
        action={
          <Stack direction="row" spacing={1.5} alignItems="center" useFlexGap flexWrap="wrap">
            <TextField size="small" label={t('Actor keyword')} aria-label={t('Actor keyword')} value={actorKeyword}
              onChange={(e) => setActorKeyword(e.target.value)}
              onKeyDown={(e) => { if (e.key === 'Enter') { setPageNumber(1); setApplied({ actor: actorKeyword.trim(), action: actionKeyword.trim() }) } }}
              sx={{ width: 220 }} />
            <TextField size="small" label={t('Action keyword')} aria-label={t('Action keyword')} value={actionKeyword}
              onChange={(e) => setActionKeyword(e.target.value)}
              onKeyDown={(e) => { if (e.key === 'Enter') { setPageNumber(1); setApplied({ actor: actorKeyword.trim(), action: actionKeyword.trim() }) } }}
              sx={{ width: 220 }} />
            <Button variant="text" onClick={() => { setPageNumber(1); setApplied({ actor: actorKeyword.trim(), action: actionKeyword.trim() }) }}>{t('Search')}</Button>
          </Stack>
        }
      >
      {page === undefined ? (
        <ListSkeleton rows={8} />
      ) : (
        <>
          <TableContainer component={Paper} className="admin-audit-table" sx={{ border: '1px solid', borderColor: 'divider', borderRadius: '16px' }}>
            <Table sx={{ tableLayout: "fixed" }} size="small">
              <TableHead>
                <TableRow>
                  <TableCell width={170}>{t('Created at')}</TableCell>
                  <TableCell width={140}>{t('Actor')}</TableCell>
                  <TableCell width={140}>{t('Action')}</TableCell>
                  <TableCell width={160}>{t('Workspaces')}</TableCell>
                  <TableCell>{t('IP')}</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {page.items.map((row) => (
                  <TableRow key={row.id}>
                    <TableCell sx={{ whiteSpace: 'nowrap' }}>{(row.createdAt || '').replace('T', ' ').slice(0, 19)}</TableCell>
                    <TableCell>{row.actorName || (row.actorId != null ? '#' + row.actorId : '—')}</TableCell>
                    <TableCell>{t(row.action)}</TableCell>
                    <TableCell>{row.workspaceName || (row.workspaceId != null ? '#' + row.workspaceId : '—')}</TableCell>
                    <TableCell>{row.ip || '—'}</TableCell>
                  </TableRow>
                ))}
                {page.items.length === 0 && <EmptyRow columns={5} message={t('No audit events.')} />}
              </TableBody>
            </Table>
          </TableContainer>
          <PaginationFooter total={page.total} page={pageNumber} size={pageSize} onChange={(p, s) => { setPageNumber(p); setPageSize(s) }} />
        </>
      )}
      </Page>
    </Stack>
  )
}
