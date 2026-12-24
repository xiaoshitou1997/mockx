import { describe, expect, it } from "vitest";
import { conditionToRows, rowsToCondition, validateRows, schemaPathHints } from "./conditionRows";

describe("conditionRows round-trip", () => {
  it("flat map", () => {
    const src: Record<string, unknown> = { token: "abc", flag: "on" };
    const rows = conditionToRows(src);
    expect(rows).toEqual([
      { path: "token", op: "equalTo", value: "abc" },
      { path: "flag", op: "equalTo", value: "on" },
    ]);
    expect(rowsToCondition(rows)).toEqual(src);
  });

  it("nested map", () => {
    const src: Record<string, unknown> = { a: { b: { c: "x" } } };
    const rows = conditionToRows(src);
    expect(rows).toEqual([{ path: "a.b.c", op: "equalTo", value: "x" }]);
    expect(rowsToCondition(rows)).toEqual(src);
  });

  it("operator leaf", () => {
    const src: Record<string, unknown> = { token: { matches: "^x$" }, age: { greaterThan: 18 } };
    const rows = conditionToRows(src);
    expect(rows).toEqual([
      { path: "token", op: "matches", value: "^x$" },
      { path: "age", op: "greaterThan", value: "18" },
    ]);
    expect(rowsToCondition(rows)).toEqual(src);
  });

  it("jsonPath section", () => {
    const src: Record<string, unknown> = { jsonPath: "$.a[0].b", equalTo: "v" };
    const rows = conditionToRows(src);
    expect(rows).toEqual([{ path: "$.a[0].b", op: "jsonPath", value: "v" }]);
    expect(rowsToCondition(rows)).toEqual(src);
  });

  it("type preservation", () => {
    const src: Record<string, unknown> = { n: 30, list: [1, 2], nest: { b: { c: true } }, code: "007" };
    expect(rowsToCondition(conditionToRows(src))).toEqual(src);
  });

  it("jsonPath exclusivity", () => {
    const rows = [
      { path: "$.a", op: "jsonPath", value: "v" },
      { path: "token", op: "equalTo", value: "x" },
    ];
    expect(validateRows(rows)).toBe("JSONPATH_EXCLUSIVE");
    expect(rowsToCondition(rows)).toEqual({ jsonPath: "$.a", equalTo: "v" });
  });

  it("schema hints", () => {
    const schema = {
      queryParams: [{ name: "page", type: "integer" }],
      headers: [{ name: "X-Req-Id", type: "string" }],
      body: { properties: [{ name: "btid", type: "object", properties: [{ name: "reqId", type: "string" }] }] },
    };
    expect(schemaPathHints(schema)).toEqual({
      query: ["page"],
      header: ["X-Req-Id"],
      body: ["btid", "btid.reqId"],
    });
  });
});
