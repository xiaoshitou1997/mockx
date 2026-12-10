import { describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import { PaginationFooter } from "./PaginationFooter";
import { I18nProvider } from "../../i18n";

const renderFooter = (props: Partial<Parameters<typeof PaginationFooter>[0]> = {}) => {
  const onChange = vi.fn();
  render(
    <I18nProvider>
      <PaginationFooter total={57} page={1} size={10} onChange={onChange} {...props} />
    </I18nProvider>,
  );
  return { onChange };
};

/**
 * 分页组件的行为契约（不测渲染快照）：
 * - UI 页码是 0 基（MUI），业务页码是 1 基，换算是这里最容易出错的地方；
 * - 每页条数选项必须包含当前 size（否则 MUI 会告警且下拉显示空白）。
 */
describe("PaginationFooter", () => {
  it("业务页码 1 基 → MUI 0 基：第 1 页显示为 0", () => {
    renderFooter({ page: 1, size: 10 });
    // MUI 渲染 "1-10 of 57"
    expect(screen.getByText("1-10 of 57")).toBeInTheDocument();
  });

  it("翻页向上回调时把 0 基 UI 页码转回 1 基业务页码", () => {
    const { onChange } = renderFooter({ page: 1, size: 10 });
    fireEvent.click(screen.getByRole("button", { name: /next page/i }));
    expect(onChange).toHaveBeenCalledWith(2, 10);
  });

  it("表格档位（10/20/50/100）修改每页条数后回到第 1 页", () => {
    const { onChange } = renderFooter({ page: 3, size: 10 });
    fireEvent.mouseDown(screen.getByRole("combobox"));
    fireEvent.click(screen.getByRole("option", { name: "50" }));
    expect(onChange).toHaveBeenCalledWith(1, 50);
  });

  it("卡片网格模式按每行列数换算可选条数，且包含当前 size", () => {
    // columns=4 → 可选 8/16/24/40；当前 size=10 也必须出现在选项里
    renderFooter({ page: 1, size: 10, columns: 4 });
    fireEvent.mouseDown(screen.getByRole("combobox"));
    const options = screen.getAllByRole("option").map((option) => option.textContent);
    expect(options).toEqual(expect.arrayContaining(["10"]));
  });
});
