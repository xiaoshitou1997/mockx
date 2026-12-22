import { useMemo, useState } from "react";
import { Box, Chip, Grid, InputAdornment, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, TextFieldProps, Typography } from "@mui/material";
import { Iconify } from "../../components/iconify";
import { currentLocale, useI18n } from "../../i18n";

type CacheEntry = { key: string; value: unknown; ttlSeconds: number };
type Panel = {
  title: string;
  type: "table" | "stat" | "list";
  cachePrefix?: string;
  source?: { type: "cache" | "store" | "sessions"; collection?: string; prefix?: string; limit?: number };
  metric?: string;
  unit?: string;
  columns?: Array<{ label: string; from: string; type?: string }>;
};

type Props = {
  panels: Panel[];
  cache: CacheEntry[];
  store: Record<string, unknown[]>;
  sessions: Array<Record<string, unknown>>;
};

/** 解析 a.b.c[0].d */
function resolvePath(obj: unknown, path: string): unknown {
  if (obj == null) return undefined;
  if (!path) return obj;
  return path.split(".").reduce<unknown>((acc, seg) => {
    if (acc == null || typeof acc !== "object") return undefined;
    const record = acc as Record<string, unknown>;
    const m = /^([^\[]+)(?:\[(\d+)\])?$/.exec(seg);
    if (!m) return record[seg];
    const v = record[m[1]];
    return m[2] != null ? (Array.isArray(v) ? v[Number(m[2])] : undefined) : v;
  }, obj);
}

function formatValue(value: unknown, type?: string, t: (key: string, params?: Record<string, string | number>) => string = (key) => key): string {
  if (value === undefined || value === null) return "-";
  if (type === "duration") {
    if (typeof value !== "number") return String(value);
    if (value < 60) return value + "s";
    if (value < 3600) return Math.floor(value / 60) + "m " + (value % 60) + "s";
    return Math.floor(value / 3600) + "h " + Math.floor((value % 3600) / 60) + "m";
  }
  if (type === "datetime") {
    const n = Number(value);
    if (!isNaN(n) && n > 1e12) return new Date(n).toLocaleString(currentLocale()); // time-gate: allow 面板动态数据渲染
    if (!isNaN(n) && n > 1e9) return new Date(n * 1000).toLocaleString(currentLocale()); // time-gate: allow
    return String(value);
  }
  if (Array.isArray(value)) return "[" + t("{count} items", { count: value.length }) + "]";
  if (typeof value === "object") return JSON.stringify(value);
  return String(value);
}

/** 从 panel 声明取出数据条目，统一成行列表（store 文档 / cache 条目 / 会话记录）供渲染。 */
function selectRows(panel: Panel, cache: CacheEntry[], store: Record<string, unknown[]>, sessions: Array<Record<string, unknown>>): unknown[] {
  const src = panel.source;
  // 显式声明 source
  if (src) {
    if (src.type === "sessions") {
      return sessions;
    }
    if (src.type === "store" && src.collection) {
      return store[src.collection] || [];
    }
    if (src.type === "cache" && src.prefix != null) {
      return cache.filter((e) => e.key.startsWith(src.prefix!));
    }
  }
  // 兼容老声明：cachePrefix
  if (panel.cachePrefix) {
    return cache.filter((e) => e.key.startsWith(panel.cachePrefix!));
  }
  // 默认：store 的第一个 collection（若没有则空）
  const keys = Object.keys(store);
  return keys.length ? store[keys[0]] : [];
}

/** 从数据条目按 from 取字段。store 文档 from 直接是字段名；cache 条目 from 是 key/value.xxx/ttlSeconds。 */
function resolveField(row: unknown, from: string, isStore: boolean): unknown {
  if (isStore) return resolvePath(row, from);
  // cache entry
  const entry = (row && typeof row === "object" ? row : {}) as Record<string, unknown>;
  if (from === "key") return entry.key;
  if (from === "ttlSeconds") return entry.ttlSeconds;
  if (from === "value") return entry.value;
  if (from.startsWith("value.")) return resolvePath(entry.value, from.slice(6));
  return resolvePath(entry, from);
}

/** 自动推断列（从所有 row 的字段合并）。 */
function inferColumns(rows: unknown[], isStore: boolean): Array<{ label: string; from: string; type?: string }> {
  const seen = new Set<string>();
  for (const row of rows) {
    const obj = isStore ? row : resolveField(row, "value", false);
    if (obj && typeof obj === "object") {
      for (const k of Object.keys(obj)) seen.add(k);
    }
  }
  return Array.from(seen).slice(0, 8).map((k) => ({ label: k, from: isStore ? k : "value." + k }));
}

export function ManagementPanelsGrid({ panels, cache, store, sessions }: Props) {
  const stats = panels.filter((p) => p.type === "stat");
  const others = panels.filter((p) => p.type !== "stat");
  return (
    <Stack spacing={2}>
      {stats.length > 0 && (
        <Grid container spacing={2}>
          {stats.map((s, i) => (
            <Grid item xs={6} sm={4} md={3} key={i}>
              <StatPanel panel={s} cache={cache} store={store} sessions={sessions} />
            </Grid>
          ))}
        </Grid>
      )}
      {others.map((p, i) => (
        <DataPanel key={i} panel={p} cache={cache} store={store} sessions={sessions} />
      ))}
    </Stack>
  );
}

function StatPanel({ panel, cache, store, sessions }: { panel: Panel } & Omit<Props, "panels">) {
  const rows = selectRows(panel, cache, store, sessions);
  const direct = panel.source?.type === "store" || panel.source?.type === "sessions";
  let value: number | string = rows.length;
  if (panel.metric && panel.metric !== "count") {
    const [op, path] = panel.metric.split(":");
    const nums = rows
      .map((r) => Number(resolveField(r, path || "value", direct)))
      .filter((n) => !isNaN(n));
    if (op === "sum") value = nums.reduce((a, b) => a + b, 0);
    else if (op === "avg") value = nums.length ? Math.round(nums.reduce((a, b) => a + b, 0) / nums.length) : 0;
    else if (op === "max") value = nums.length ? Math.max(...nums) : 0;
    else if (op === "min") value = nums.length ? Math.min(...nums) : 0;
  }
  return (
    <Paper variant="outlined" sx={{ p: 2.5 }}>
      <Typography variant="caption" color="text.secondary">{panel.title}</Typography>
      <Typography variant="h4" fontWeight={800} sx={{ mt: 0.5 }}>
        {typeof value === "number" ? value.toLocaleString(currentLocale()) : value}
        {panel.unit && <Typography component="span" variant="body2" color="text.secondary" sx={{ ml: 1, fontWeight: 400 }}>{panel.unit}</Typography>}
      </Typography>
    </Paper>
  );
}

function DataPanel({ panel, cache, store, sessions }: { panel: Panel } & Omit<Props, "panels">) {
  const { t } = useI18n();
  const [search, setSearch] = useState("");
  const [sortKey, setSortKey] = useState<string>("");
  const [sortDir, setSortDir] = useState<1 | -1>(1);

  const isStore = panel.source?.type === "store" || panel.source?.type === "sessions";
  const allRows = useMemo(() => selectRows(panel, cache, store, sessions), [panel, cache, store, sessions]);

  const columns = useMemo(() => {
    if (panel.columns && panel.columns.length) return panel.columns;
    return inferColumns(allRows, isStore);
  }, [panel.columns, allRows, isStore]);

  const filtered = useMemo(() => {
    let r = allRows;
    if (search.trim()) {
      const kw = search.trim().toLowerCase();
      r = r.filter((row) =>
        columns.some((c) => {
          const v = resolveField(row, c.from, isStore);
          return String(v).toLowerCase().includes(kw);
        })
      );
    }
    if (sortKey) {
      const col = columns.find((c) => c.from === sortKey);
      r = [...r].sort((a, b) => {
        const va = resolveField(a, sortKey, isStore);
        const vb = resolveField(b, sortKey, isStore);
        const na = Number(va), nb = Number(vb);
        const cmp = (!isNaN(na) && !isNaN(nb)) ? na - nb : String(va).localeCompare(String(vb));
        return cmp * sortDir;
      });
    }
    return r;
  }, [allRows, search, sortKey, sortDir, columns, isStore]);

  const toggleSort = (from: string) => {
    if (sortKey === from) setSortDir(sortDir === 1 ? -1 : 1);
    else { setSortKey(from); setSortDir(1); }
  };

  if (panel.type === "list") {
    const from = columns[0]?.from || (isStore ? "id" : "key");
    return (
      <Paper variant="outlined" sx={{ p: 0, overflow: "hidden" }}>
        <Header title={panel.title} count={allRows.length} />
        <Box sx={{ p: allRows.length ? 1.5 : 2 }}>
          {!allRows.length && <Typography color="text.secondary" sx={{ fontStyle: "italic" }}>{t("No data")}</Typography>}
          <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap">
            {allRows.map((row, i) => (
              <Chip key={i} variant="outlined" label={formatValue(resolveField(row, from, isStore), columns[0]?.type, t)} />
            ))}
          </Stack>
        </Box>
      </Paper>
    );
  }

  // table
  return (
    <Paper variant="outlined" sx={{ p: 0, overflow: "hidden" }}>
      <Header title={panel.title} count={allRows.length} />
      {allRows.length > 5 && (
        <Box sx={{ px: 2, py: 1.5, borderBottom: 1, borderColor: "divider" }}>
          <TextField
            size="small" fullWidth placeholder={t("Search")} value={search}
            onChange={(e) => setSearch(e.target.value)}
            slotProps={{ htmlInput: { "aria-label": t("Search") } }}
            InputProps={{ startAdornment: <InputAdornment position="start"><Iconify icon="eva:search-outline" size={20} /></InputAdornment> }}
          />
        </Box>
      )}
      <TableContainer>
        <Table size="small">
          <TableHead>
            <TableRow>
              {columns.map((c, i) => (
                <TableCell key={i} onClick={() => toggleSort(c.from)} sx={{ cursor: "pointer", userSelect: "none" }}>
                  {c.label}
                  {sortKey === c.from && (sortDir === 1 ? " ↑" : " ↓")}
                </TableCell>
              ))}
            </TableRow>
          </TableHead>
          <TableBody>
            {!filtered.length && (
              <TableRow><TableCell colSpan={columns.length} sx={{ color: "text.secondary", fontStyle: "italic" }}>{t("No data")}</TableCell></TableRow>
            )}
            {filtered.slice(0, 200).map((row, i) => (
              <TableRow key={i} hover>
                {columns.map((c, ci) => (
                  <TableCell key={ci}>{formatValue(resolveField(row, c.from, isStore), c.type, t)}</TableCell>
                ))}
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </TableContainer>
      {filtered.length > 200 && <Typography variant="caption" color="text.secondary" sx={{ p: 1, display: "block", textAlign: "center" }}>{t("Showing first 200 of {n}", { n: filtered.length })}</Typography>}
    </Paper>
  );
}

function Header({ title, count }: { title: string; count: number }) {
  return (
    <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ px: 2, py: 1.5, borderBottom: 1, borderColor: "divider" }}>
      <Typography variant="subtitle1">{title}</Typography>
      <Chip size="small" label={count} />
    </Stack>
  );
}
