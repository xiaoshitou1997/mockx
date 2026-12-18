import { useCallback, useEffect, useState } from 'react'
import { Box, Button, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography } from '@mui/material'
import { Page, AdminWorkspaceItem, workspacesPage } from './adminApi'

/** 工作区监管视图：全平台工作区只读总览（红线：不做治理写动作）。 */
export default function AdminWorkspacesView() {
  const [page, setPage] = useState<Page<AdminWorkspaceItem>>({ total: 0, items: [] })
  const [pageNumber, setPageNumber] = useState(1)
  const [keyword, setKeyword] = useState('')
  const [applied, setApplied] = useState('')
  const [error, setError] = useState<string | null>(null)

  const load = useCallback((pn: number, kw: string) => {
    workspacesPage(pn, kw).then(setPage).catch(() => setError('加载失败'))
  }, [])
  useEffect(() => { load(pageNumber, applied) }, [pageNumber, applied, load])

  return (
    <Stack spacing={2}>
      <Stack direction="row" spacing={1.5} alignItems="center">
        <TextField size="small" label="搜索工作区名" aria-label="搜索工作区名" value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
          onKeyDown={(e) => { if (e.key === 'Enter') { setPageNumber(1); setApplied(keyword.trim()) } }}
          sx={{ width: 260 }} />
        <Button variant="text" onClick={() => { setPageNumber(1); setApplied(keyword.trim()) }}>搜索</Button>
        <Box sx={{ flex: 1 }} />
      </Stack>
      {error && <Typography variant="body2" color="error">{error}</Typography>}
      <TableContainer component={Paper} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: '16px' }}>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>ID</TableCell>
              <TableCell>工作区名</TableCell>
              <TableCell>归属用户</TableCell>
              <TableCell>显示名</TableCell>
              <TableCell>创建时间</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {page.items.map((w) => (
              <TableRow key={w.id}>
                <TableCell>{w.id}</TableCell>
                <TableCell>{w.name}</TableCell>
                <TableCell>{w.ownerUsername}</TableCell>
                <TableCell>{w.ownerName || '—'}</TableCell>
                <TableCell>{(w.createdAt || '').slice(0, 10)}</TableCell>
              </TableRow>
            ))}
            {page.items.length === 0 && (
              <TableRow><TableCell colSpan={5} align="center" sx={{ py: 4, color: 'text.secondary' }}>暂无工作区</TableCell></TableRow>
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
