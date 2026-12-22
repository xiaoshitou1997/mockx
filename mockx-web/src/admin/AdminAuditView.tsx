import { useCallback, useEffect, useState, useRef } from 'react'
import { Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Button, MenuItem, Typography } from '@mui/material'
import { ToolbarSearch } from '../shared/components/Toolbar'
import { EmptyRow, LoadError, notify, Page } from '../shared/components/Page'
import { DateTimeCell } from '../shared/components/DateTimeCell'
import { ListSkeleton } from '../shared/components/ListSkeleton'
import { PaginationFooter } from '../shared/components/PaginationFooter'
import { AdminAuditItem, auditLogsPage, Page as ApiPage } from './adminApi'
import { COL } from '../shared/table-columns';
import { useDictValues } from '../shared/useDictValues'
import { usePageParams } from '../shared/usePageParams'
import { useGlobalDense } from '../shared/useGlobalDense'
import { useI18n } from '../i18n'

/**
 * 平台审计（AUDITOR 主场，页面天然只读；HLD §6.12 状态族）。
 * 筛选行=操作者关键词 + 动作关键词；契约 GET /admin-api/audit-logs/page。
 * 动作枚举经 t() 中文化（键=枚举名，与用户面审计页同约定）。
 */
export default function AdminAuditView() {
  const { t } = useI18n()
  const [page, setPage] = useState<ApiPage<AdminAuditItem> | undefined>(undefined)
  // URL 同步（骨架纪律 §5-2）：分页/筛选参数落 URL（replace），浏览器前进后退跟随
  const { searchParams, getNum, set } = usePageParams()
  const [pageNumber, setPageNumber] = useState(() => getNum('page', 1))
  const [pageSize, setPageSize] = useState(() => getNum('size', 20))
  const [actorKeyword, setActorKeyword] = useState('')
  const [actionKeyword, setActionKeyword] = useState('')
  // 字典驱动下拉（骨架纪律 §5-4）：动作枚举来自 /api/dicts，选中值仍走 actionKeyword 模糊匹配（契约不变）
  const actions = useDictValues('audit_action')
  const [applied, setApplied] = useState<{ actor: string; action: string }>({ actor: '', action: '' })
  // 搜索即滤（ToolbarSearch 规范）：300ms 防抖
  const mountedRef = useRef(true)
  useEffect(() => {
    if (mountedRef.current) { mountedRef.current = false; return }
    const timer = setTimeout(() => { setPageNumber(1); setApplied({ actor: actorKeyword.trim(), action: actionKeyword.trim() }) }, 300)
    return () => clearTimeout(timer)
  }, [actorKeyword, actionKeyword])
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
  // 浏览器前进后退：URL → state 回读
  useEffect(() => {
    const p = getNum('page', 1)
    const s = getNum('size', 20)
    if (p !== pageNumber) setPageNumber(p)
    if (s !== pageSize) setPageSize(s)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams])
  useEffect(() => { load(pageNumber, pageSize, applied) }, [pageNumber, pageSize, applied, load])

  // Dense 紧凑行：全局偏好（useGlobalDense，跨页生效）
  const [dense] = useGlobalDense()

  if (loadFailed) return <LoadError title={t('Audit logs')} onRetry={() => load(pageNumber, pageSize, applied)} />

  return (
    <Stack spacing={2}>
      <Page
        title={t('Audit logs')}
        action={
          <Stack direction="row" spacing={1.5} alignItems="center" useFlexGap flexWrap="wrap">
            <ToolbarSearch placeholder={t('Actor keyword')} ariaLabel={t('Actor keyword')} value={actorKeyword} onChange={setActorKeyword} />
            <TextField select size="small" label={t('Action')} value={actionKeyword}
              onChange={(e) => setActionKeyword(e.target.value)} sx={{ minWidth: 140 }} aria-label={t('Action')}>
              <MenuItem value="">{t('All')}</MenuItem>
              {actions.map((a) => <MenuItem key={a} value={a}>{t(a)}</MenuItem>)}
            </TextField>
          </Stack>
        }
      >
      {page === undefined ? (
        <ListSkeleton rows={8} />
      ) : (
        <>
          <TableContainer component={Paper} className="admin-audit-table" sx={{ border: '1px solid', borderColor: 'divider', borderRadius: '16px' }}>
            <Table sx={{ tableLayout: "fixed" }} size={dense ? "small" : "medium"}>
              <TableHead>
                <TableRow>
                  <TableCell width={COL.DATETIME}>{t('Created at')}</TableCell>
                  <TableCell width={COL.NAME_SUB}>{t('Actor')}</TableCell>
                  <TableCell width={COL.ENUM}>{t('Action')}</TableCell>
                  <TableCell width={COL.NAME}>{t('Workspaces')}</TableCell>
                  <TableCell>{t('IP')}</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {page.items.map((row) => (
                  <TableRow key={row.id}>
                    <TableCell><DateTimeCell value={row.createdAt} /></TableCell>
                    <TableCell><Typography variant="body2" noWrap>{row.actorName || (row.actorId != null ? '#' + row.actorId : '—')}</Typography></TableCell>
                    <TableCell>{t(row.action)}</TableCell>
                    <TableCell><Typography variant="body2" noWrap>{row.workspaceName || (row.workspaceId != null ? '#' + row.workspaceId : '—')}</Typography></TableCell>
                    <TableCell><Typography variant="body2" noWrap>{row.ip || '—'}</Typography></TableCell>
                  </TableRow>
                ))}
                {page.items.length === 0 && <EmptyRow columns={5} message={t('No audit events.')} />}
              </TableBody>
            </Table>
          </TableContainer>
          <PaginationFooter total={page.total} page={pageNumber} size={pageSize} onChange={(p, s) => { setPageNumber(p); setPageSize(s); set({ page: p, size: s }) }} />
        </>
      )}
      </Page>
    </Stack>
  )
}
