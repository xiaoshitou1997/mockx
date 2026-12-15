import { describe, expect, it } from "vitest";
import { sparkFrom } from "./spark";

const point = (requests: number, failed: number) => ({ bucketStart: "2026-12-10T00:00:00Z", requests, matched: requests - failed, failed });

describe("sparkFrom", () => {
  it("不足 2 桶或全空时不画迷你图", () => {
    expect(sparkFrom([], "failed", "zh-CN")).toBeUndefined();
    expect(sparkFrom([point(5, 1)], "failed", "zh-CN")).toBeUndefined();
    expect(sparkFrom([point(0, 0), point(0, 0), point(0, 0)], "rate", "zh-CN")).toBeUndefined();
  });

  it("≤12 桶时逐桶对应：未命中卡画逐桶失败数", () => {
    expect(sparkFrom([point(10, 2), point(4, 0), point(7, 3)], "failed", "zh-CN")?.data).toEqual([2, 0, 3]);
  });

  it("命中率卡画逐桶命中率（保留一位小数）", () => {
    expect(sparkFrom([point(3, 1), point(8, 0)], "rate", "zh-CN")?.data).toEqual([66.7, 100]);
  });

  it("没有请求的桶留缺口（null），不画成 0", () => {
    expect(sparkFrom([point(0, 0), point(5, 5), point(0, 0)], "failed", "zh-CN")?.data).toEqual([null, 5, null]);
  });

  it("桶多于 12 个时按相邻桶聚合：24 桶压到 12 个点、30 桶压到 10 个点", () => {
    const day = Array.from({ length: 24 }, (_, i) => point(i % 2 ? 1 : 3, 1));
    const month = Array.from({ length: 30 }, (_, i) => point(i + 1, i + 1));
    const daySpark = sparkFrom(day, "failed", "zh-CN")?.data;
    const monthSpark = sparkFrom(month, "failed", "zh-CN")?.data;
    expect(daySpark).toHaveLength(12);
    expect(daySpark?.every((value) => value === 2)).toBe(true);
    expect(monthSpark).toHaveLength(10);
    expect(monthSpark?.slice(0, 2)).toEqual([6, 15]);
  });

  it("聚合后的命中率按请求量加权，而不是各桶百分比的算术平均", () => {
    // 逐桶：1/1 = 100%、1/9 ≈ 11.1%；算术平均 ≈ 55.6%，加权 = 2/10 = 20%
    const trend = Array.from({ length: 24 }, (_, i) => point(i % 2 ? 1 : 9, i % 2 ? 0 : 8));
    expect(sparkFrom(trend, "rate", "zh-CN")?.data?.every((value) => value === 20)).toBe(true);
  });

  it("数值格式随语言与卡片语义", () => {
    expect(sparkFrom([point(1234, 1), point(2, 0)], "failed", "en-US")?.format(1234)).toBe("1,234");
    expect(sparkFrom([point(1234, 1), point(2, 0)], "rate", "en-US")?.format(87.5)).toBe("87.5%");
  });

  it("请求总量卡画逐桶请求总数（逐桶与聚合路径）", () => {
    expect(sparkFrom([point(10, 2), point(4, 0), point(7, 3)], "requests", "zh-CN")?.data).toEqual([10, 4, 7]);
    // 24 桶每桶 1 请求 → 聚合压到 12 点，每点=Σ组内请求
    const day = Array.from({ length: 24 }, () => point(1, 0));
    expect(sparkFrom(day, "requests", "zh-CN")?.data).toEqual(Array(12).fill(2));
  });
});
