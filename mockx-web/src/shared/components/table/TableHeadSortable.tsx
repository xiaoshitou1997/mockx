import { Box, Checkbox, TableHead, TableCell, TableRow, TableSortLabel } from "@mui/material";
import type { ReactNode } from "react";
import { visuallyHidden } from "./table-utils";
/**
 * 可排序表头——移植自 material-kit-react (MIT) sections/user/user-table-head.tsx，
 * 泛化：checkbox 列可选、字段列表驱动、按字段开关排序。
 * pro 表头形态由主题 MuiTableCell head 档承载（grey-200 底/56px/灰 600 字）。
 */
export interface SortHeadCell {
  id: string;
  label: ReactNode;
  align?: "left" | "center" | "right";
  width?: number | string;
  minWidth?: number | string;
  /** false = 纯表头（如 操作 列），不渲染排序交互 */
  sortable?: boolean;
}

export interface TableHeadSortableProps {
  order: "asc" | "desc";
  orderBy: string;
  /** checkbox 列：传入即渲染全选列 */
  checkbox?: boolean;
  /** 当前页行数（全选 indeterminate 计算；checkbox 未传可省） */
  rowCount?: number;
  numSelected?: number;
  onSelectAllRows?: (checked: boolean) => void;
  onSort: (id: string) => void;
  headCells: SortHeadCell[];
}

export function TableHeadSortable({ order, orderBy, rowCount, numSelected, onSelectAllRows, onSort, headCells, checkbox }: TableHeadSortableProps) {
  return (
    <TableHead>
      <TableRow>
        {checkbox && (
          <TableCell padding="checkbox">
            <Checkbox
              indeterminate={numSelected! > 0 && numSelected! < (rowCount || 0)}
              checked={Boolean((rowCount || 0) > 0 && numSelected === rowCount)}
              onChange={(event) => onSelectAllRows?.(event.target.checked)}
            />
          </TableCell>
        )}
        {headCells.map((cell) => (
          <TableCell
            key={cell.id}
            align={cell.align || "left"}
            sortDirection={orderBy === cell.id ? order : false}
            sx={{ width: cell.width, minWidth: cell.minWidth }}
          >
            {cell.sortable === false ? (
              cell.label
            ) : (
              <TableSortLabel hideSortIcon active={orderBy === cell.id} direction={orderBy === cell.id ? order : "asc"} onClick={() => onSort(cell.id)}>
                {cell.label}
                {orderBy === cell.id ? <Box sx={{ ...visuallyHidden }}>{order === "desc" ? "sorted descending" : "sorted ascending"}</Box> : null}
              </TableSortLabel>
            )}
          </TableCell>
        ))}
      </TableRow>
    </TableHead>
  );
}
