import { describe, expect, it, vi } from "vitest";
import { render, screen, fireEvent } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { I18nProvider } from "../../i18n";
import { NotificationProvider } from "../../shared/components/Notification";
import { EndpointDialog } from "./Dialogs";
import type { EndpointFormValue } from "../servers/protocolMapping";

// 不发真实请求：脚本语言列表来自服务层，直接 mock
vi.mock("../../api", () => ({
  scriptApi: { languages: vi.fn().mockResolvedValue(["javascript"]) },
  dictApi: { get: vi.fn().mockResolvedValue({ options: [{ value: "SCENE", label: "Scene" }, { value: "SCRIPT", label: "Script" }] }) },
}));

const renderDialog = (value: Partial<EndpointFormValue>) => {
  const fullValue: EndpointFormValue = {
    name: "",
    route: { method: "GET", path: "" },
    requestSchema: null,
    responseSchema: null,
    responseMode: "SCENE",
    scriptLanguage: null,
    scriptContent: null,
    ...value,
  };
  const save = vi.fn();
  render(
    <I18nProvider>
      <NotificationProvider>
        <EndpointDialog protocol="HTTP" value={fullValue} close={() => {}} save={save} />
      </NotificationProvider>
    </I18nProvider>,
  );
  return { save };
};

describe("EndpointDialog 表单规范（HLD §6：必填禁用主按钮 + 字段旁红字）", () => {
  it("name/path 均为空时禁用保存按钮（禁用态即拦截提交）", () => {
    const { save } = renderDialog({});
    const saveButton = screen.getByRole("button", { name: "Save" });
    expect(saveButton).toBeDisabled();
    // user-event 无法点击 disabled 按钮（pointer-events: none），禁用态本身即提交屏障
    expect(save).not.toHaveBeenCalled();
  });

  it("触碰后未填名称显示字段旁红字；填名称但路径为空仍禁用", async () => {
    const user = userEvent.setup();
    renderDialog({});
    const nameField = screen.getByLabelText("Name");
    fireEvent.blur(nameField);
    expect(screen.getByText("Name is required.")).toBeInTheDocument();

    const pathField = screen.getByLabelText("Path");
    fireEvent.blur(pathField);
    expect(screen.getByText("Path is required.")).toBeInTheDocument();

    await user.type(nameField, "demo");
    expect(screen.getByRole("button", { name: "Save" })).toBeDisabled();
  });

  it("非法路径（不以 / 开头）显示红字并禁用保存；修正后启用", async () => {
    const user = userEvent.setup();
    const { save } = renderDialog({ name: "demo", route: { method: "GET", path: "api/demo" } });
    expect(screen.getByRole("button", { name: "Save" })).toBeDisabled();
    const pathField = screen.getByLabelText("Path");
    fireEvent.blur(pathField);
    expect(screen.getByText("Path must start with /.")).toBeInTheDocument();

    await user.clear(pathField);
    await user.type(pathField, "/api/demo");
    expect(screen.getByRole("button", { name: "Save" })).toBeEnabled();
    await user.click(screen.getByRole("button", { name: "Save" }));
    expect(save).toHaveBeenCalledTimes(1);
  });

  it("合法名称+路径可直接保存", async () => {
    const user = userEvent.setup();
    const { save } = renderDialog({ name: "demo", route: { method: "GET", path: "/api/demo" } });
    await user.click(screen.getByRole("button", { name: "Save" }));
    expect(save).toHaveBeenCalledTimes(1);
    expect(save.mock.calls[0][0].name).toBe("demo");
  });
});
