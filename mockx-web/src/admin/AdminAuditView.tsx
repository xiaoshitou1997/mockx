import { useCallback, useEffect, useState } from 'react'
import { Box, Button, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography } from '@mui/material'
import { AdminAuditItem, auditLogsPage, Page } from './adminApi'

/**
 * 平台审计（AUDITOR 主场，页面天然只读）：全平台审计事件分页表。
 * 字段映射对齐用户面审计页（AuditLog 同源字段）；筛选行=操作者关键词 + 动作关键词；
 * 契约 GET /admin-api/audit-logs/page?pageNumber&pageSize&actorUsername&workspaceId&action。
 */
export default function AdminAuditView() {
  const [page, setPage] = useState<Page<AdminAuditItem>>({ total: 0, items: [] })
  const [pageNumber, setPageNumber] = useState(1)
  const [actorKeyword, setActorKeyword] = useState('')
  const [actionKeyword, setActionKeyword] = useState('')
  const [applied, setApplied] = useState<{ actor: string; action: string }>({ actor: '', action: '' })
  const [error, setError] = useState<string | null>(null)

  const load = useCallback((pn: number, f: { actor: string; action: string }) => {
    auditLogsPage({ pageNumber: pn, pageSize: 20, actorUsername: f.actor || undefined, action: f.action || undefined })
      .then(setPage).catch(() => setError('加载失败'))
  }, [])
  useEffect(() => { load(pageNumber, applied) }, [pageNumber, applied, load])

  return (
    <Stack spacing={2}>
      <Stack direction="row" spacing={1.5} alignItems="center" useFlexGap flexWrap="wrap">
        <TextField size="small" label="操作者关键词" aria-label="操作者关键词" value={actorKeyword}
          onChange={(e) => setActorKeyword(e.target.value)}
          onKeyDown={(e) => { if (e.key === 'Enter') { setPageNumber(1); setApplied({ actor: actorKeyword.trim(), action: actionKeyword.trim() }) } }}
          sx={{ width: 220 }} />
        <TextField size="small" label="动作关键词" aria-label="动作关键词" value={actionKeyword}
          onChange={(e) => setActionKeyword(e.target.value)}
          onKeyDown={(e) => { if (e.key === 'Enter') { setPageNumber(1); setApplied({ actor: actorKeyword.trim(), action: actionKeyword.trim() }) } }}
          sx={{ width: 220 }} />
        <Button variant="text" onClick={() => { setPageNumber(1); setApplied({ actor: actorKeyword.trim(), action: actionKeyword.trim() }) }}>搜索</Button>
        <Box sx={{ flex: 1 }} />
      </Stack>
      {error && <Typography variant="body2" color="error">{error}</Typography>}
      <TableContainer component={Paper} className="admin-audit-table" sx={{ border: '1px solid', borderColor: 'divider', borderRadius: '16px' }}>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>时间</TableCell>
              <TableCell>操作者</TableCell>
              <TableCell>动作</TableCell>
              <TableCell>工作区</TableCell>
              <TableCell>IP</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {page.items.map((row) => (
              <TableRow key={row.id}>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>{(row.createdAt || '').replace('T', ' ').slice(0, 19)}</TableCell>
                <TableCell>{row.actorName || (row.actorId != null ? `#${row.actorId}` : '—')}</TableCell>
                <TableCell>{row.action}</TableCell>
                <TableCell>{row.workspaceName || (row.workspaceId != null ? `#${row.workspaceId}` : '—')}</TableCell>
                <TableCell>{row.ip || '—'}</TableCell>
              </TableRow>
            ))}
            {page.items.length === 0 && (
              <TableRow><TableCell colSpan={5} align="center" sx={{ py: 4, color: 'text.secondary' }}>暂无审计事件</TableCell></TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>
      <Stack direction="row" spacing={1.5} alignItems="center">
        <Button size="small" disabled={pageNumber <= 1} onClick={() => setPageNumber(pageNumber - 1)}>上一页</Button>
        <Typography variant="body2" color="text.secondary">第 {pageNumber} 页 / 共 {page.total} 条</Typography>
        <Button size="small" disabled={pageNumber * 20 >= page.total} onClick={() => setPageNumber(pageNumber + 1)}>下一页</Button>
      </Stack>
    </Stack>
  )
}
