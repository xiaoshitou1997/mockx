/**
 * 表格工具函数——移植自 material-kit-react (MIT) sections/user/utils.ts，
 * 泛化到任意行类型；MockX 表格为服务端分页，排序作用于当前页（上游为全量数据）。
 */

export const visuallyHidden = {
  border: 0,
  margin: -1,
  padding: 0,
  width: "1px",
  height: "1px",
  overflow: "hidden",
  position: "absolute",
  whiteSpace: "nowrap",
  clip: "rect(0 0 0 0)",
} as const;

// ----------------------------------------------------------------------

export function emptyRows(page: number, rowsPerPage: number, arrayLength: number) {
  return page ? Math.max(0, (1 + page) * rowsPerPage - arrayLength) : 0;
}

// ----------------------------------------------------------------------

function descendingComparator<T>(a: T, b: T, orderBy: keyof T) {
  // 行字段可缺省（接口可选属性）：undefined 沉底，其余按原始值比较
  const av = a[orderBy] as string | number | null | undefined;
  const bv = b[orderBy] as string | number | null | undefined;
  if (av === bv) return 0;
  if (av === undefined || av === null) return 1;
  if (bv === undefined || bv === null) return -1;
  // 降序语义：大者在前（上游 material-kit 原版为 b[orderBy] < a[orderBy] ? -1，移植时勿翻转操作数）
  return av < bv ? 1 : av > bv ? -1 : 0;
}

// ----------------------------------------------------------------------

export function getComparator<Key extends keyof any>(
  order: "asc" | "desc",
  orderBy: Key,
): (a: any, b: any) => number {
  return order === "desc"
    ? (a, b) => descendingComparator(a, b, orderBy)
    : (a, b) => -descendingComparator(a, b, orderBy);
}

// ----------------------------------------------------------------------

/** 稳定排序（同值保持原序）——上游 applyFilter 的排序骨架，过滤逻辑留给页面。 */
export function applySort<T>(inputData: T[], comparator: (a: T, b: T) => number): T[] {
  const stabilizedThis = inputData.map((el, index) => [el, index] as const);

  stabilizedThis.sort((a, b) => {
    const order = comparator(a[0], b[0]);
    if (order !== 0) return order;
    return a[1] - b[1];
  });

  return stabilizedThis.map((el) => el[0]);
}
