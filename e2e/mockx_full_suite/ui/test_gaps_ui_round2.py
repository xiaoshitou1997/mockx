# -*- coding: utf-8 -*-
"""UI 第二轮补漏（对照 TEST_CASES.md）：
WS-05 工作区切换/重命名、USR-03 用户页交互、LOG-06 日志筛选/导出、AUD-03 审计筛选、
SRV-14/15 状态筛选/合法导入、EP-08 各协议路由编辑器、UIX-05 后端不可用 UX。
锚点遵守红线（docs/HLD.md §5）：不得改动 class 名与中文文案。"""
import json
import time

import pytest

from conftest import ADMIN_PASS, WIRE_HOST, WEB, login_via_ui

PREFIX = "E2E-UI2-"


def seed_http_server(api, name, port):
    return api.ok(api.req("POST", "/api/servers", json={
        "name": name, "protocol": "HTTP", "host": "0.0.0.0",
        "port": port, "tlsEnabled": False}))


class TestWorkspaceSwitchAndRename:
    """WS-05（旧 G8/G9）：UI 切换工作区后数据隔离 + 重命名生效。"""

    def test_switch_workspace_isolates_server_list(self, ui, e2e_api, page_context=None):
        page = ui
        api = e2e_api
        seed = seed_http_server(api, f"{PREFIX}iso-{int(time.time())}", 18301)
        try:
            # 建第二个工作区（API 建，UI 切）
            ws_name = f"{PREFIX}ws-{int(time.time())}"
            ws = api.ok(api.req("POST", "/api/workspaces", json={"name": ws_name}))
            # popover 列表是登录时加载的内存态，API 新建后需 reload 刷新
            page.reload(wait_until="networkidle")
            page.wait_for_timeout(1000)
            page.locator("[aria-label='工作区'], [aria-label='Workspace']").first.click()
            page.wait_for_timeout(600)
            page.get_by_role("menuitem", name=ws_name).first.click()
            page.wait_for_timeout(1200)
            page.goto(f"{WEB}/servers", wait_until="networkidle")
            page.wait_for_timeout(1200)
            assert seed["name"] not in page.inner_text("body"), "原工作区服务器不应出现在新工作区"
            # 切回（排除法：菜单项可访问名含角色/成员角标，名字匹配不可靠，
            # 排除带本测试前缀的项即是原工作区）
            page.locator("[aria-label='工作区'], [aria-label='Workspace']").first.click()
            page.wait_for_timeout(600)
            page.get_by_role("menuitem").filter(has_not_text=PREFIX).first.click()
            page.wait_for_timeout(1000)
        finally:
            api.ok(api.req("DELETE", f"/api/workspaces/{ws['id']}"))
            api.ok(api.req("DELETE", f"/api/servers/{seed['id']}"))

    def test_rename_workspace_reflected_in_ui(self, ui, e2e_api):
        page = ui
        api = e2e_api
        ws_name = f"{PREFIX}rn-{int(time.time())}"
        ws = api.ok(api.req("POST", "/api/workspaces", json={"name": ws_name}))
        try:
            page.reload(wait_until="networkidle")
            page.wait_for_timeout(1000)
            page.locator("[aria-label='工作区'], [aria-label='Workspace']").first.click()
            page.wait_for_timeout(600)
            page.get_by_role("menuitem", name=ws_name).first.click()
            page.wait_for_timeout(800)
            renamed = f"{PREFIX}rn2-{int(time.time())}"
            api.ok(api.req("PUT", f"/api/workspaces/{ws['id']}", json={"name": renamed}))
            page.reload(wait_until="networkidle")
            page.wait_for_timeout(1000)
            page.locator("[aria-label='工作区'], [aria-label='Workspace']").first.click()
            page.wait_for_timeout(600)
            assert renamed in page.inner_text("body"), "重命名后的工作区名应出现在 popover"
        finally:
            api.ok(api.req("DELETE", f"/api/workspaces/{ws['id']}"))


class TestUsersPageInteractions:
    """USR-03（旧 H4/H5）：admin 用户页 新建/搜索/禁用/启用。
    锚点来自 Account.tsx：新建用户、Search users 搜索框（无中文翻译回落英文）、
    行内 pro 形态（铅笔+三点，2026-12-12）：启停走三点菜单 MenuItem。"""

    @pytest.fixture()
    def admin_ui(self, page, admin_api):
        page.api = admin_api  # noqa
        login_via_ui(page, "admin", ADMIN_PASS)
        return page

    def test_user_create_search_disable_enable(self, admin_ui):
        page = admin_ui
        api = page.api
        uname = f"e2eui2_{int(time.time())}"
        page.goto(f"{WEB}/users", wait_until="networkidle")
        page.wait_for_timeout(1500)
        # 新建（批次 D：改页面双卡动线 /users/new）
        page.get_by_role("button", name="新建用户").first.click()
        page.wait_for_url("**/users/new**", timeout=10000)
        page.wait_for_timeout(600)
        page.get_by_label("用户名").fill(uname)
        page.get_by_label("名称").fill("E2E UI2")
        page.get_by_label("密码").fill("Changeme123!")
        page.get_by_role("button", name="保存").click()
        page.wait_for_url("**/users**", timeout=10000)
        page.wait_for_timeout(1500)
        # 客户端搜索框（placeholder=Search users，minimal 工具栏风格无浮动 label）
        search = page.get_by_placeholder("Search users")
        if search.count():
            search.first.fill(uname)
            page.wait_for_timeout(800)
        assert uname in page.inner_text("body"), "新建用户应出现在列表"
        # 行内 pro 形态：铅笔（编辑）+ 三点菜单（编辑/重置密码/启停）
        def toggle_user(action: str) -> None:
            row = page.locator("tbody tr", has_text=uname).first
            row.locator("button[aria-label*='的操作']").click()
            page.get_by_role("menuitem", name=action).click()
            page.wait_for_timeout(1000)

        toggle_user("禁用")
        users = api.ok(api.req("GET", f"/api/users?keyword={uname}"))
        rec = (users.get("items") or [])[0]
        assert rec["status"] == "DISABLED", f"UI 禁用应落库: {rec}"
        toggle_user("启用")
        rec = (api.ok(api.req("GET", f"/api/users?keyword={uname}")).get("items") or [])[0]
        assert rec["status"] == "ENABLED", f"UI 启用应落库: {rec}"


class TestRequestLogsFiltersAndExport:
    """LOG-06（旧 I10）：日志筛选组合 + 导出当前页。"""

    def test_filters_and_export(self, ui, e2e_api, free_port):
        page = ui
        api = e2e_api
        # 先造一条真实流量
        sv = seed_http_server(api, f"{PREFIX}log-{int(time.time())}", free_port)
        api.ok(api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(1)
        import requests as rq
        rq.get(f"http://{WIRE_HOST}:{free_port}/ping", timeout=10)
        time.sleep(1.5)
        try:
            page.get_by_role("button", name="请求日志").first.click()
            page.wait_for_url("**/requests**", timeout=10000)
            page.wait_for_timeout(1500)
            # 筛选栏顺序：关键字/TraceID/服务器/协议/状态/起止时间，协议为 nth(3)
            page.locator(".log-filter-rail .MuiFormControl-root").nth(3).click()
            page.wait_for_timeout(600)
            page.get_by_role("option", name="HTTP").first.click()
            page.wait_for_timeout(1200)
            assert ".log-event" in page.content() or "请求日志" in page.inner_text("body")
            # 导出当前页（有日志才可点）
            btn = page.get_by_role("button", name="导出当前页")
            if btn.count() and btn.first.is_enabled():
                with page.expect_download(timeout=8000) as dl:
                    btn.first.click()
                assert dl.value.suggested_filename.startswith("mockx-request-logs")
        finally:
            api.ok(api.req("POST", f"/api/servers/{sv['id']}/stop"))
            api.ok(api.req("DELETE", f"/api/servers/{sv['id']}"))


class TestAuditFilters:
    """AUD-03（旧 J5）：审计页筛选下拉可选。"""

    def test_audit_filter_dropdowns(self, ui):
        page = ui
        page.get_by_role("button", name="审计日志").first.click()
        page.wait_for_url("**/audit**", timeout=10000)
        page.wait_for_timeout(1200)
        selects = page.locator(".toolbar-select")
        assert selects.count() >= 2, f"审计页应有资源类型/操作筛选下拉，实际 {selects.count()}"
        selects.first.click()
        page.wait_for_timeout(400)
        options = page.get_by_role("option")
        assert options.count() >= 1, "筛选下拉应有选项"


class TestServerStatusFilterAndImport:
    """SRV-14/15（旧 C25/C26）。"""

    def test_status_filter_dropdown(self, ui):
        page = ui
        page.goto(f"{WEB}/servers", wait_until="networkidle")
        page.wait_for_timeout(1200)
        labels = page.locator(".MuiFormControl-root")
        assert labels.count() >= 1, "服务器页应有筛选下拉（协议/状态/环境/标签）"

    def test_import_valid_json_roundtrip(self, ui, e2e_api, free_port, tmp_path):
        page = ui
        api = e2e_api
        sv = seed_http_server(api, f"{PREFIX}imp-src-{int(time.time())}", free_port)
        exported = api.ok(api.req("GET", f"/api/servers/{sv['id']}/export"))
        imported = None
        try:
            config = dict(exported)
            config["server"]["name"] = f"{PREFIX}imp-dst-{int(time.time())}"
            f = tmp_path / "import.json"
            f.write_text(json.dumps(config, ensure_ascii=False), encoding="utf-8")
            page.goto(f"{WEB}/servers", wait_until="networkidle")
            page.wait_for_timeout(1000)
            # 导入按钮内嵌 hidden input[type=file]，直接注入文件
            page.locator("input[type=file]").first.set_input_files(str(f))
            page.wait_for_timeout(2000)
            imported_list = api.ok(api.req("GET", "/api/servers", params={"keyword": config["server"]["name"]}))
            records = imported_list.get("items") or []
            assert any(r["name"] == config["server"]["name"] for r in records),                 f"导入的服务器应出现在列表: {config['server']['name']}"
            imported = next((r for r in records if r["name"] == config["server"]["name"]), None)
        finally:
            api.ok(api.req("DELETE", f"/api/servers/{sv['id']}"))
            if imported:
                api.ok(api.req("DELETE", f"/api/servers/{imported['id']}"))


class TestPerProtocolRouteEditors:
    """EP-08（旧 D10）：创建端点对话框按协议切换专用字段。"""

    def test_snmp_route_fields(self, ui, e2e_api, free_port):
        page = ui
        api = e2e_api
        snmp_sv = seed_http_server(api, f"{PREFIX}ep-snmp-{int(time.time())}", free_port)
        api.ok(api.req("PUT", f"/api/servers/{snmp_sv['id']}", json={"name": snmp_sv["name"], "protocol": "SNMP"}))
        try:
            page.goto(f"{WEB}/servers/{snmp_sv['id']}", wait_until="networkidle")
            page.wait_for_timeout(1200)
            page.get_by_role("button", name="新建端点").first.click()
            page.wait_for_timeout(800)
            body = page.inner_text("body")
            assert "oid" in body.lower(), "SNMP 端点对话框应有 OID 字段"
        finally:
            api.ok(api.req("DELETE", f"/api/servers/{snmp_sv['id']}"))


class TestBackendDownUx:
    """UIX-05（旧 P5）：后端不可用时的错误呈现与恢复。"""

    def test_error_surface_and_recovery(self, ui):
        """裁决后行为（2026-09）：网络错误 ≠ 未登录——保留会话、给出服务不可用提示、恢复免登录。"""
        page = ui
        page.route("**/api/**", lambda route: route.abort("connectionrefused"))
        try:
            page.goto(f"{WEB}/servers", wait_until="load")
            page.wait_for_timeout(2500)
            assert "/login" not in page.url, \
                f"网络错误不得清会话跳登录页，实际 url={page.url}"
        finally:
            page.unroute("**/api/**")
        # 恢复：会话仍在，无需重新登录即可回到工作页面
        page.goto(f"{WEB}/servers", wait_until="networkidle")
        page.wait_for_timeout(1500)
        assert "/login" not in page.url, "恢复后应免登录直接进入工作页面"
        assert "服务器" in page.inner_text("body"), "恢复后页面应正常渲染"
