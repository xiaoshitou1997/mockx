import { describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import { EmptyRow, LoadError, dateTime, hitRate, Metric } from "./Page";
import type { MetricTrend } from "./Page";
import { I18nProvider } from "../../i18n";

/**
 * 列表页三态与展示工具的行为契约（规范「前端」条款 3/10：加载、错误、空三态显式建模；
 * 空态必须与「无匹配」区分，错误态必须可重试）。
 */
describe("Page 三态与工具函数", () => {
  it("LoadError 展示错误文案并提供可点击的重试入口", () => {
    const onRetry = vi.fn();
    render(
      <I18nProvider>
        <LoadError title="Servers" onRetry={onRetry} />
      </I18nProvider>,
    );
    expect(screen.getByText("Unable to load this page.")).toBeInTheDocument();
    // 两个「刷新」入口（页头 + 面板内）都应触发同一个回调
    const buttons = screen.getAllByRole("button", { name: "Refresh" });
    expect(buttons.length).toBeGreaterThanOrEqual(2);
    fireEvent.click(buttons[buttons.length - 1]);
    expect(onRetry).toHaveBeenCalledTimes(1);
  });

  it("EmptyRow 渲染空态文案并跨越整行", () => {
    render(
      <I18nProvider>
        <table><tbody><EmptyRow columns={5} message="没有匹配的服务器" /></tbody></table>
      </I18nProvider>,
    );
    expect(screen.getByText("Nothing here yet")).toBeInTheDocument();
    expect(screen.getByText("没有匹配的服务器")).toBeInTheDocument();
    expect(screen.getByRole("cell")).toHaveAttribute("colspan", "5");
  });

  it("dateTime 对空值返回占位符而不是 Invalid Date", () => {
    expect(dateTime(undefined, "zh-CN")).toBe("-");
    expect(dateTime("", "zh-CN")).toBe("-");
  });

  it("hitRate 分母为 0 时返回 0，避免 NaN%", () => {
    expect(hitRate({ requests: 0, matchedRequests: 0 })).toBe(0);
    expect(hitRate({})).toBe(0);
    expect(hitRate({ requests: 3, matchedRequests: 1 })).toBeCloseTo(33.33, 2);
  });
});

/**
 * 指标卡趋势徽标（2026-12-15 后端协同批）：徽标行替代说明行的分支契约——
 * 有基准渲染徽标（箭头+粗体百分比+周期文案），无基准回退说明行不硬造百分比。
 */
describe("Metric 趋势徽标", () => {
  const trend: MetricTrend = { rate: 12.3, periodLabel: "最近 7 天", ariaLabel: "+12.3% 较上一周期" };
  it("有基准时渲染徽标行：双箭头+粗体百分比+灰周期文案，说明行退场", () => {
    render(
      <I18nProvider>
        <Metric label="Servers" value={3} trend={trend} />
      </I18nProvider>,
    );
    expect(screen.getByText("+12.3%")).toBeInTheDocument();
    expect(screen.getByText("最近 7 天")).toBeInTheDocument();
    expect(screen.getByLabelText("+12.3% 较上一周期")).toBeInTheDocument();
    expect(screen.queryByText("Open request logs to investigate")).not.toBeInTheDocument();
  });

  it("rate 无基准（null）时回退说明行，不渲染徽标", () => {
    render(
      <I18nProvider>
        <Metric label="X" value={1} note="Open request logs to investigate" trend={{ rate: null, periodLabel: "最近 7 天" }} />
      </I18nProvider>,
    );
    expect(screen.getByText("Open request logs to investigate")).toBeInTheDocument();
    expect(screen.queryByText("+0.0%")).not.toBeInTheDocument();
  });
});
