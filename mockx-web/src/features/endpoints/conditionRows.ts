// 场景条件行编辑模型（方案 A，2026-12-24 裁决：条件驱动回显）。
// 回显不再投影端点 schema：直接把 condition 反序列化为「路径 + 匹配方式 + 期望值」行，
// 编辑后序列化回 condition；语法与后端 mockx-common MatchUtils 对齐：
//   - 嵌套 map 点路径递归匹配（a.b.c → {a:{b:{c:v}}}）；
//   - 叶子操作符 map（matches/contains/...）；
//   - jsonPath 操作符要求整节为纯操作符 map（isOperatorMap 全有全无），故每节至多一行 jsonPath；
//   - 空串值 = 忽略该条（isBlankValue 跳过），与既有 KeyValueFields 行为一致。
// 值统一以字符串编辑：后端 scalarEquals 对 字符串vs数字/布尔 做 String.valueOf 比较宽容；
// 形如 JSON 的值（数字/数组/对象）在序列化时尝试 JSON.parse 还原原类型，解析失败保持字符串。

export const MATCH_OPERATORS = [
  "equalTo",
  "equalToIgnoringCase",
  "matches",
  "contains",
  "doesNotContain",
  "doesNotMatch",
  "greaterThan",
  "lessThan",
  "before",
  "after",
] as const;

const OPERATOR_KEYS = new Set<string>([...MATCH_OPERATORS, "absent", "jsonPath"]);

export interface ConditionRow {
  /** 点路径（body: a.b.c）；jsonPath 行存 JSONPath 表达式（$.a[0].b）；query/headers 存键名 */
  path: string;
  /** 匹配方式：equalTo = 纯值相等；其余为后端操作符；absent/jsonPath 特殊 */
  op: string;
  /** 期望值（字符串编辑；序列化时尝试 JSON.parse 还原类型） */
  value: string;
}

function isPlainObject(v: unknown): v is Record<string, unknown> {
  return v !== null && typeof v === "object" && !Array.isArray(v);
}

function isOperatorMap(map: Record<string, unknown>): boolean {
  const keys = Object.keys(map);
  return keys.length > 0 && keys.every((k) => OPERATOR_KEYS.has(k));
}

/** 尝试 JSON 还原（数字/布尔/数组/对象）；失败保持字符串。 */
function reviveValue(raw: string): unknown {
  const trimmed = raw.trim();
  if (trimmed === "") return "";
  try {
    return JSON.parse(trimmed);
  } catch {
    return raw;
  }
}

/** condition 节 → 行。嵌套 map 展开点路径；叶子操作符 map 还原操作符；纯操作符节（jsonPath）成单行。 */
export function conditionToRows(section: unknown): ConditionRow[] {
  if (!isPlainObject(section)) return [];
  if (isOperatorMap(section)) {
    const jp = section.jsonPath;
    return [{ path: jp === undefined || jp === null ? "" : String(jp), op: "jsonPath", value: section.equalTo === undefined ? "" : String(section.equalTo) }];
  }
  const rows: ConditionRow[] = [];
  const walk = (node: Record<string, unknown>, prefix: string) => {
    for (const [key, value] of Object.entries(node)) {
      const path = prefix ? `${prefix}.${key}` : key;
      if (isPlainObject(value)) {
        if (isOperatorMap(value)) {
          const op = Object.keys(value).find((k) => k !== "jsonPath") ?? "equalTo";
          rows.push({ path, op, value: value[op] === undefined ? "" : String(value[op]) });
        } else {
          walk(value, path);
        }
      } else if (Array.isArray(value)) {
        rows.push({ path, op: "equalTo", value: JSON.stringify(value) });
      } else {
        rows.push({ path, op: "equalTo", value: value === undefined || value === null ? "" : String(value) });
      }
    }
  };
  walk(section, "");
  return rows;
}

function setDeep(target: Record<string, unknown>, path: string, value: unknown): void {
  const parts = path.split(".").filter((p) => p !== "");
  if (parts.length === 0) return;
  let node = target;
  for (let i = 0; i < parts.length - 1; i += 1) {
    const key = parts[i];
    if (!isPlainObject(node[key])) node[key] = {};
    node = node[key] as Record<string, unknown>;
  }
  node[parts[parts.length - 1]] = value;
}

/** 行 → condition 节。jsonPath 行独占整节（后端 isOperatorMap 语义）；其余按点路径构建嵌套 map。 */
export function rowsToCondition(rows: ConditionRow[]): Record<string, unknown> {
  const jsonPathRow = rows.find((row) => row.op === "jsonPath");
  if (jsonPathRow) {
    const section: Record<string, unknown> = { jsonPath: jsonPathRow.path };
    if (jsonPathRow.value !== "") section.equalTo = reviveValue(jsonPathRow.value);
    return section;
  }
  const section: Record<string, unknown> = {};
  for (const row of rows) {
    if (row.path.trim() === "") continue;
    if (row.op === "equalTo") {
      setDeep(section, row.path, reviveValue(row.value));
    } else {
      setDeep(section, row.path, { [row.op]: reviveValue(row.value) });
    }
  }
  return section;
}

/** 校验：返回问题描述；null = 合法。 */
export function validateRows(rows: ConditionRow[]): string | null {
  const jsonPathCount = rows.filter((row) => row.op === "jsonPath").length;
  if (jsonPathCount > 1) return "JSONPATH_MULTI";
  if (jsonPathCount === 1 && rows.length > 1) return "JSONPATH_EXCLUSIVE";
  return null;
}

/** 端点 schema → 各节路径提示（schema 降级为提示，不再是行来源）。object 字段递归展开点路径。 */
export function schemaPathHints(schema: unknown): { query: string[]; header: string[]; body: string[] } {
  const rec = isPlainObject(schema) ? schema : {};
  const names = (fields: unknown, prefix = ""): string[] =>
    Array.isArray(fields)
      ? fields.flatMap((field) => {
          if (!isPlainObject(field) || typeof field.name !== "string" || !field.name) return [];
          const path = prefix ? `${prefix}.${field.name}` : field.name;
          const nested = field.type === "object" && Array.isArray(field.properties) ? names(field.properties, path) : [];
          return [path, ...nested];
        })
      : [];
  return {
    query: names(rec.queryParams),
    header: names(rec.headers),
    body: names(isPlainObject(rec.body) ? (rec.body as Record<string, unknown>).properties : undefined),
  };
}
