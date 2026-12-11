# -*- coding: utf-8 -*-
"""UI：服务器列表（卡片/表格视图）/详情页/端点/生命周期/克隆导出删除全交互。

注：行操作按钮是纯图标 IconButton 无 aria-label（可访问性缺口，已上报），
测试通过卡片容器 + 按钮序号定位，并依赖 Tooltip 文案顺序：
配置(文字) | 启动/停止 | 编辑 | 克隆 | 导出 | 删除
"""
import time

import pytest

from conftest import WIRE_HOST, WEB, login_via_ui

PREFIX = "E2E-UI-"


def seed_server(api, name, port, protocol="HTTP"):
    return api.ok(api.req("POST", "/api/servers", json={
        "name": name, "protocol": protocol,
        "host": "0.0.0.0", "port": port, "tlsEnabled": False}))


def drop_server(api, sid):
    try:
        api.req("POST", f"/api/servers/{sid}/stop")
    except Exception:
        pass
    api.req("DELETE", f"/api/servers/{sid}")


def server_card(page, name):
    """按名称定位服务器卡片（卡片视图）。"""
    return page.locator(".server-card").filter(has_text=name)


def refresh_list(page):
    page.goto(f"{WEB}/servers", wait_until="networkidle")
    page.wait_for_timeout(1200)


class TestServersListPage:
    def test_create_via_dialog(self, ui, e2e_api, free_port):
        page = ui
        name = f"{PREFIX}created-{free_port}"
        page.get_by_role("button", name="新建服务器").first.click()
        dlg = page.locator("[role=dialog]")
        dlg.wait_for(timeout=5000)
        inputs = dlg.locator("input")
        inputs.nth(0).fill(name)          # 名称
        # 端口输入框按 type=number 定位（对话框输入序：名称/环境/协议/主机/端口/标签/TLS，
        # 环境与协议是 Select 的隐藏 input，端口是唯一 number 输入，勿按序号硬编码）
        dlg.locator("input[type=number]").fill(str(free_port))  # 端口
        dlg.get_by_role("button", name="保存").click()
        for _ in range(20):
            page.wait_for_timeout(500)
            if page.get_by_text(name).count():
                break
        assert page.get_by_text(name).count() >= 1
        # 通过 API 按名清理，避免响应对象误用
        lst = e2e_api.ok(e2e_api.req("GET", "/api/servers", params={"keyword": name, "pageSize": 10}))
        for row in (lst.get("items") or []):
            drop_server(e2e_api, row["id"])

    def test_create_dialog_save_disabled_without_name(self, ui):
        page = ui
        page.get_by_role("button", name="新建服务器").first.click()
        dlg = page.locator("[role=dialog]")
        dlg.wait_for(timeout=5000)
        save = dlg.get_by_role("button", name="保存")
        assert save.is_disabled(), "保存必须在前端禁用直到必填项完整"
        page.keyboard.press("Escape")

    def test_search_by_label(self, ui, e2e_api, free_port):
        page = ui
        marker = f"uiseek{free_port}"
        seed_server(e2e_api, f"{PREFIX}{marker}", free_port)
        refresh_list(page)
        page.get_by_label("搜索服务器").fill(marker)
        page.wait_for_timeout(1200)
        assert server_card(page, marker).count() == 1
        page.get_by_label("搜索服务器").fill("")
        page.wait_for_timeout(1000)

    def test_protocol_filter(self, ui, e2e_api, free_port):
        page = ui
        seed_server(e2e_api, f"{PREFIX}pflt-http", free_port, "HTTP")
        seed_server(e2e_api, f"{PREFIX}pflt-snmp", free_port + 1, "SNMP")
        refresh_list(page)
        # 协议筛选是工具栏第一个 Select
        page.locator(".server-toolbar .MuiSelect-select").first.click()
        page.get_by_role("option", name="SNMP").click()
        page.wait_for_timeout(1200)
        body = page.inner_text("body")
        assert f"{PREFIX}pflt-snmp" in body
        assert f"{PREFIX}pflt-http" not in body

    def test_switch_to_table_view(self, ui, e2e_api, free_port):
        page = ui
        seed_server(e2e_api, f"{PREFIX}tbl-{free_port}", free_port)
        refresh_list(page)
        page.locator("button[aria-label='表格视图']").click()
        page.wait_for_timeout(1000)
        assert page.locator("table").count() >= 1
        assert page.get_by_text("名称").first.is_visible()

    def test_pagination_footer_present(self, ui):
        page = ui
        assert page.get_by_text("每页行数").first.is_visible()

    def test_empty_search_shows_hint(self, ui):
        page = ui
        page.get_by_label("搜索服务器").fill("zzz-no-such-server-xyz")
        page.wait_for_timeout(1500)
        assert "没有符合筛选条件的服务器" in page.inner_text("body")
        page.get_by_label("搜索服务器").fill("")
        page.wait_for_timeout(1000)


class TestServerLifecycleUi:
    def test_start_stop_from_card(self, ui, e2e_api, free_port):
        page = ui
        name = f"{PREFIX}cycle-{free_port}"
        seed_server(e2e_api, name, free_port)
        refresh_list(page)
        card = server_card(page, name)
        # 启动/停止按钮：aria-label 定位（批次 D 卡片地址行新增复制钮后，nth 序不可靠）
        lifecycle = card.locator("button[aria-label='启动'], button[aria-label='停止']").first
        lifecycle.click()
        for _ in range(24):
            page.wait_for_timeout(500)
            if "运行中" in card.inner_text():
                break
        assert "运行中" in card.inner_text()
        card.locator("button[aria-label='停止']").first.click()
        for _ in range(24):
            page.wait_for_timeout(500)
            if "已停止" in card.inner_text():
                break
        assert "已停止" in card.inner_text()

    def test_clone_from_card(self, ui, e2e_api, free_port):
        page = ui
        name = f"{PREFIX}cln-{free_port}"
        seed_server(e2e_api, name, free_port)
        refresh_list(page)
        base_count = page.locator(".server-card").count()
        card = server_card(page, name)
        card.locator("button[aria-label='更多']").click()
        page.locator(".MuiPopover-root .MuiMenuItem-root").filter(has_text="克隆").click()
        for _ in range(20):
            page.wait_for_timeout(500)
            if page.locator(".server-card").count() > base_count:
                break
        assert page.locator(".server-card").count() > base_count, "克隆后卡片数应 +1"

    def test_export_downloads_json(self, ui, e2e_api, free_port):
        page = ui
        name = f"{PREFIX}exp-{free_port}"
        seed_server(e2e_api, name, free_port)
        refresh_list(page)
        card = server_card(page, name)
        with page.expect_download(timeout=10000) as dl:
            card.locator("button[aria-label='更多']").click()
            page.locator(".MuiPopover-root .MuiMenuItem-root").filter(has_text="导出").click()
        fname = dl.value.suggested_filename
        assert fname.endswith(".json")

    def test_delete_with_confirmation(self, ui, e2e_api, free_port):
        page = ui
        name = f"{PREFIX}del-{free_port}"
        sv = seed_server(e2e_api, name, free_port)
        refresh_list(page)
        card = server_card(page, name)
        card.locator("button[aria-label='更多']").click()
        page.locator(".MuiPopover-root .MuiMenuItem-root").filter(has_text="删除").click()
        dlg = page.locator("[role=dialog]")
        dlg.wait_for(timeout=5000)
        assert "删除" in dlg.inner_text()
        dlg.get_by_role("button", name="删除").click()
        for _ in range(20):
            page.wait_for_timeout(500)
            if server_card(page, name).count() == 0:
                break
        assert server_card(page, name).count() == 0


class TestServerDetailPage:
    def test_detail_shows_config_and_health(self, ui, e2e_api, free_port):
        page = ui
        name = f"{PREFIX}dt-{free_port}"
        sv = seed_server(e2e_api, name, free_port)
        page.goto(f"{WEB}/servers/{sv['id']}", wait_until="networkidle")
        page.wait_for_timeout(1200)
        assert page.get_by_text(name).first.is_visible()
        assert "健康与诊断" in page.inner_text("body")
        assert "监听地址" in page.inner_text("body")

    def test_detail_start_stop_buttons(self, ui, e2e_api, free_port):
        page = ui
        sv = seed_server(e2e_api, f"{PREFIX}dtc-{free_port}", free_port)
        page.goto(f"{WEB}/servers/{sv['id']}", wait_until="networkidle")
        page.wait_for_timeout(1000)
        page.get_by_role("button", name="启动").first.click()
        for _ in range(24):
            page.wait_for_timeout(500)
            if "运行中" in page.inner_text("body"):
                break
        assert "运行中" in page.inner_text("body")
        page.get_by_role("button", name="停止").first.click()
        for _ in range(24):
            page.wait_for_timeout(500)
            if "已停止" in page.inner_text("body"):
                break
        assert "已停止" in page.inner_text("body")

    def test_detail_endpoint_table(self, ui, e2e_api, free_port):
        page = ui
        sv = seed_server(e2e_api, f"{PREFIX}dtep-{free_port}", free_port)
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                               json={"name": "ui-ep", "route": {"method": "GET", "path": "/ui"}}))
        page.goto(f"{WEB}/servers/{sv['id']}", wait_until="networkidle")
        page.wait_for_timeout(1200)
        assert page.get_by_text("ui-ep").first.is_visible()
        assert "GET /ui" in page.inner_text("body")

    def test_endpoint_edit_opens_dialog_prefilled(self, ui, e2e_api, free_port):
        page = ui
        sv = seed_server(e2e_api, f"{PREFIX}eped-{free_port}", free_port)
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                               json={"name": "ep2", "route": {"method": "GET", "path": "/e2"}}))
        page.goto(f"{WEB}/servers/{sv['id']}", wait_until="networkidle")
        page.wait_for_timeout(1200)
        page.get_by_role("button", name="编辑").first.click()
        dlg = page.locator("[role=dialog]")
        dlg.wait_for(timeout=5000)
        # 名称在 input 值里（对话框标题为「编辑端点」）
        assert "编辑端点" in dlg.inner_text()
        assert dlg.locator("input").first.input_value() == "ep2"
        page.keyboard.press("Escape")

    def test_endpoint_delete_with_confirmation(self, ui, e2e_api, free_port):
        page = ui
        sv = seed_server(e2e_api, f"{PREFIX}epdel-{free_port}", free_port)
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                               json={"name": "ep3", "route": {"method": "GET", "path": "/e3"}}))
        page.goto(f"{WEB}/servers/{sv['id']}", wait_until="networkidle")
        page.wait_for_timeout(1200)
        row = page.locator("tr").filter(has_text="ep3")
        row.get_by_role("button", name="删除").click()
        dlg = page.locator("[role=dialog]")
        dlg.wait_for(timeout=5000)
        assert "删除端点" in dlg.inner_text()
        dlg.get_by_role("button", name="删除").click()
        for _ in range(20):
            page.wait_for_timeout(500)
            if page.get_by_text("ep3").count() == 0:
                break
        assert page.get_by_text("ep3").count() == 0


class TestServerImportUi:
    def test_import_malformed_shows_error(self, ui, tmp_path):
        page = ui
        bad = tmp_path / "bad.json"
        bad.write_text('{"garbage": true}', encoding="utf-8")
        refresh_list(page)
        before = page.locator(".server-card").count()
        # 隐藏的 file input 直接注入文件
        chooser = page.locator("input[type=file][accept*='json']").first
        with page.expect_response("**/api/servers/import*", timeout=15000):
            chooser.set_input_files(str(bad))
        page.wait_for_timeout(1500)
        # 畸形导入被拒绝：不新增卡片、不崩溃
        assert page.locator(".server-card").count() == before
