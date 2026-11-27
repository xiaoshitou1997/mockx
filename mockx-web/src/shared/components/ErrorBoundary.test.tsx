import { Component } from "react";
import { describe, expect, it, vi, afterEach } from "vitest";
import { render, screen } from "@testing-library/react";
import { ErrorBoundary } from "./ErrorBoundary";
import { translate } from "../../i18n";

/** 渲染即抛错的子组件：模拟路由级渲染异常 */
class Boom extends Component {
  render(): never {
    throw new Error("boom");
  }
}

afterEach(() => {
  vi.restoreAllMocks();
});

describe("ErrorBoundary", () => {
  it("子组件渲染异常时展示品牌化兜底页，而不是白屏", () => {
    // React 会把未捕获渲染错误打到 console.error，测试里静音
    vi.spyOn(console, "error").mockImplementation(() => {});
    render(<ErrorBoundary><Boom /></ErrorBoundary>);
    expect(screen.getByText(translate("Something went wrong."))).toBeInTheDocument();
    expect(screen.getByText(translate("Try again in a moment."))).toBeInTheDocument();
    expect(screen.getByRole("button", { name: translate("Retry") })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: translate("Back to home") })).toBeInTheDocument();
  });

  it("子组件正常时不拦截渲染", () => {
    render(<ErrorBoundary><div>normal content</div></ErrorBoundary>);
    expect(screen.getByText("normal content")).toBeInTheDocument();
  });
});
