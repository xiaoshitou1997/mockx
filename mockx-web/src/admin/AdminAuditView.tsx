import { useCallback, useEffect, useState, useRef } from 'react'
import { Avatar, Chip, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Button, MenuItem, Typography } from '@mui/material'
import { ToolbarSearch, ToolbarSelect } from '../shared/components/Toolbar'
import { EmptyRow, LoadError, notify, Page } from '../shared/components/Page'
import { DateTimeCell } from '../shared/components/DateTimeCell'
import { ListSkeleton } from '../shared/components/ListSkeleton'
import { PaginationFooter } from '../shared/components/PaginationFooter'
import { AdminAuditItem, auditLogsPage, Page as ApiPage } from './adminApi'
import { COL } from '../shared/table-columns';
import { CellText } from '../shared/components/CellText';
import { auditEventColor } from '../shared/mappings';
import { useDictOptions } from '../shared/useDictValues'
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
const FAMILIES_ADM = ["SERVER","ENDPOINT","SCENE","API_KEY","TEMPLATE","ATTACHMENT","CONVERSATION","WORKSPACE","USER","SETTING","ANNOUNCEMENT"];
const FAMILY_LABELS_ADM: Record<string, string> = {"SERVER":"Server","ENDPOINT":"Endpoint","SCENE":"Scene","API_KEY":"API key","TEMPLATE":"Template","ATTACHMENT":"Attachment","CONVERSATION":"Conversation","WORKSPACE":"Workspace","USER":"User","SETTING":"Setting","ANNOUNCEMENT":"Announcement"};

  const [pageNumber, setPageNumber] = useState(() => getNum('page', 1))
  const [pageSize, setPageSize] = useState(() => getNum('size', 20))
  const [actorKeyword, setActorKeyword] = useState('')
  const [eventKeyword, setEventKeyword] = useState('')
  // 事件目录下拉（骨架纪律 §5-4）：枚举+双语词条来自 /api/dicts/audit_event，选中值走 eventKeyword 模糊匹配
  const eventOptions = useDictOptions('audit_event')
  // 管理面=全量资源族（无 scope 过滤；用户面在 AuditLogs 用 scope=user 过滤治理族）
  const resourceOptions = useDictOptions('audit_resource')
  const [resourceFamily, setResourceFamily] = useState('')
  const shownEvents = resourceFamily ? eventOptions.filter((option) => option.value.startsWith(resourceFamily + '_')) : eventOptions
  const eventLabel = (value: string) => eventOptions.find((option) => option.value === value)?.label ?? value
  const [applied, setApplied] = useState<{ actor: string; event: string }>({ actor: '', event: '' })
  // 搜索即滤（ToolbarSearch 规范）：300ms 防抖
  const mountedRef = useRef(true)
  useEffect(() => {
    if (mountedRef.current) { mountedRef.current = false; return }
    const timer = setTimeout(() => { setPageNumber(1); setApplied({ actor: actorKeyword.trim(), event: eventKeyword.trim() }) }, 300)
    return () => clearTimeout(timer)
  }, [actorKeyword, eventKeyword])
  const [loadFailed, setLoadFailed] = useState(false)

  const load = useCallback((pn: number, ps: number, f: { actor: string; event: string }) => {
    setLoadFailed(false)
    notify(
      auditLogsPage({ pageNumber: pn, pageSize: ps, actorUsername: f.actor || undefined, eventKeyword: f.event || undefined })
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
            <ToolbarSelect label={t('Resource type')} value={resourceFamily} ariaLabel={t('Resource type')} onChange={(v) => { setResourceFamily(v); setEventKeyword(''); }}>
            <MenuItem value="">{t('All resource types')}</MenuItem>
            {resourceOptions.map((option) => <MenuItem key={option.value} value={option.value}>{option.label}</MenuItem>)}
            </ToolbarSelect>
            <ToolbarSelect label={t('Event')} value={eventKeyword} ariaLabel={t('Event')} disabled={!resourceFamily} onChange={(v) => setEventKeyword(v)}>
            {!resourceFamily && <MenuItem value="" disabled>{t('Select resource type first')}</MenuItem>}
            <MenuItem value="">{t('All events')}</MenuItem>
            {shownEvents.map((option) => <MenuItem key={option.value} value={option.value}>{option.label}</MenuItem>)}
            </ToolbarSelect>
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
                  <TableCell width={COL.NAME}>{t('Actor')}</TableCell>
                  <TableCell width={COL.ENUM}>{t('Event')}</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {page.items.map((row) => (
                  <TableRow key={row.id}>
                    <TableCell><DateTimeCell value={row.createdAt} /></TableCell>
                    <TableCell>
                      <Stack direction="row" spacing={1} alignItems="center">
                        <Avatar sx={{ width: 28, height: 28, fontSize: 13, bgcolor: 'primary.lighter', color: (theme) => theme.palette.mode === 'dark' ? 'primary.lighter' : 'primary.dark', fontWeight: 700 }}>
                          {(row.actorName || 'U').slice(0, 1).toUpperCase()}
                        </Avatar>
                        <CellText>{row.actorName || (row.actorId != null ? '#' + row.actorId : '—')}</CellText>
                      </Stack>
                    </TableCell>
                    <TableCell><Chip size="small" label={eventLabel(row.event)} color={auditEventColor(row.event)} /></TableCell>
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
