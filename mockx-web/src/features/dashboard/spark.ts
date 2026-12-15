import type { DashboardResponse } from "../../api";
import type { MetricSpark } from "../../shared/components/Page";

export type TrendPoint = DashboardResponse["requestTrend"][number];
export type SparkKind = "failed" | "rate" | "requests";

/** 指标卡迷你图最多 12 根柱（60px 宽度内每根都看得清；付费版预览为 8 根） */
const SPARK_MAX_BARS = 12;

/**
 * 指标卡迷你图数据：把趋势桶压到 ≤12 个点（桶多时相邻桶聚合），让 60px 宽度里每根柱都看得清。
 * - failed：组内「未命中或失败」数求和
 * - rate：组内命中率（Σ命中 / Σ请求，按请求量加权，不是各桶百分比的算术平均）
 * - requests：组内请求总数求和
 * 没有请求的组记 null——迷你图留缺口，不画成 0。
 * 没有任何数据点（不足 2 桶或全空）时返回 undefined，指标卡不画迷你图。
 */
export function sparkFrom(trend: TrendPoint[], kind: SparkKind, locale: string): MetricSpark | undefined {
  if (trend.length < 2) return undefined;
  const groupSize = Math.max(1, Math.ceil(trend.length / SPARK_MAX_BARS));
  const data: (number | null)[] = [];
  for (let start = 0; start < trend.length; start += groupSize) {
    const group = trend.slice(start, start + groupSize);
    const requests = group.reduce((sum, point) => sum + point.requests, 0);
    if (!requests) {
      data.push(null);
      continue;
    }
    const matched = group.reduce((sum, point) => sum + (point.requests - point.failed), 0);
    data.push(kind === "requests" ? requests : kind === "failed" ? requests - matched : Math.round((matched / requests) * 1000) / 10);
  }
  if (data.every((value) => value === null)) return undefined;
  return kind === "rate"
    ? { data, format: (value) => `${value}%` }
    : { data, format: (value) => value.toLocaleString(locale) };
}
