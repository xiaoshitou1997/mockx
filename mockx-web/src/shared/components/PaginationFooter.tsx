import { TablePagination } from "@mui/material";
import { useI18n } from "../../i18n";

/** 卡片网格按每行列数决定可选条数：2/4/6/10 行，保证任何选项都不会出现半行。 */
const GRID_ROWS_OPTIONS = [2, 4, 6, 10];

export function PaginationFooter({ total, page, size, onChange, columns }: {
  total: number;
  page: number;
  size: number;
  onChange: (page: number, size: number) => void;
  /** 卡片网格的每行列数；不传表示表格视图，沿用通用档位。 */
  columns?: number;
}) {
  const { t } = useI18n();
  const baseOptions = columns && columns > 0
    ? GRID_ROWS_OPTIONS.map((rows) => rows * columns)
    : [10, 12, 25, 50];
  const rowsPerPageOptions = Array.from(new Set([...baseOptions, size])).sort((a, b) => a - b);
  return <TablePagination
    component="div"
    count={total}
    page={Math.max(0, page - 1)}
    rowsPerPage={size}
    rowsPerPageOptions={rowsPerPageOptions}
    labelRowsPerPage={t("Rows per page")}
    labelDisplayedRows={({ from, to, count }) => t("{from}-{to} of {count}", { from, to, count })}
    onPageChange={(_, nextPage) => onChange(nextPage + 1, size)}
    onRowsPerPageChange={(event) => onChange(1, Number(event.target.value))}
  />;
}
