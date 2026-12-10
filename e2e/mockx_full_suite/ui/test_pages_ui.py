# -*- coding: utf-8 -*-
"""UI：仪表盘/请求日志/审计/模板/对话/设置 + 管理端用户与角色页。"""
import time

import pytest

from conftest import ADMIN_PASS, WIRE_HOST, WEB, login_via_ui

PREFIX = "E2E-UI-"


def seed_http_server(api, name, port):
    return api.ok(api.req("POST", "/api/servers", json={
        "name": name, "protocol": "HTTP",
        "host": "0.0.0.0", "port": port, "tlsEnabled": False}))


class TestDashboardPage:
    def test_dashboard_cards_and_trend(self, ui):
        page = ui
        page.get_by_role("button", name="仪表盘").first.click()
        page.wait_for_url("**/dashboard**", timeout=10000)
        # 新布局（minimal 页头 + 渐变指标卡 + apex 趋势图）
        for _ in range(20):
            page.wait_for_timeout(500)
            body = page.inner_text("body")
            if all(t in body for t in ["你好，欢迎回来", "服务器", "未命中与失败请求", "请求趋势", "最近活动"]):
                break
        for text in ["你好，欢迎回来", "服务器", "未命中与失败请求", "请求趋势", "最近活动"]:
            assert text in body, f"dashboard missing {text}"

    def test_dashboard_links(self, ui, e2e_api, free_port):
        page = ui
        page.get_by_role("button", name="仪表盘").first.click()
        page.wait_for_url("**/dashboard**")
        page.wait_for_timeout(1000)
        page.get_by_role("button", name="查看服务器").first.click()
        page.wait_for_url("**/servers**", timeout=8000)

    def test_dashboard_range_switch(self, ui):
        page = ui
        page.goto(f"{WEB}/dashboard", wait_until="networkidle")
        page.wait_for_timeout(1200)
        # 时间范围 Select（aria-label=时间范围）
        select = page.locator("[aria-label='时间范围']")
        select.click()
        page.wait_for_timeout(500)
        page.get_by_role("option", name="最近 30 天").click()
        # MUI Select 的选中值渲染在 input value 中，body.inner_text() 不含 input 值，
        # 必须断言 Select 自身文本；轮询等待 React 回写选中值
        for _ in range(10):
            page.wait_for_timeout(500)
            if "最近 30 天" in select.inner_text():
                break
        assert "最近 30 天" in select.inner_text()


class TestRequestLogsPage:
    def test_page_renders_with_filters(self, ui):
        page = ui
        page.get_by_role("button", name="请求日志").first.click()
        page.wait_for_url("**/requests**", timeout=10000)
        page.wait_for_timeout(1500)
        body = page.inner_text("body")
        assert "请求日志" in body

    def test_logs_listed_after_traffic(self, ui, e2e_api, free_port):
        import requests as rq
        page = ui
        name = f"{PREFIX}rlog-{free_port}"
        sv = seed_http_server(e2e_api, name, free_port)
        ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                                    json={"name": "h", "route": {"method": "GET", "path": "/h"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "d", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {"m": 1}}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        for _ in range(20):
            try:
                if rq.get(f"http://{WIRE_HOST}:{free_port}/h", timeout=5).status_code == 200:
                    break
            except Exception:
                pass
            time.sleep(0.5)
        page.goto(f"{WEB}/requests", wait_until="networkidle")
        # 日志流按服务器名显示；等异步落库
        ok = False
        for _ in range(20):
            page.wait_for_timeout(1000)
            if page.locator(".log-event").filter(has_text=name).count():
                ok = True
                break
            page.reload(wait_until="networkidle")
        assert ok, "request log should appear after real traffic"

    def test_log_drawer_detail(self, ui, e2e_api, free_port):
        import requests as rq
        page = ui
        name = f"{PREFIX}rdraw-{free_port}"
        sv = seed_http_server(e2e_api, name, free_port)
        ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                                    json={"name": "h2", "route": {"method": "GET", "path": "/h2"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "d", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {"m": 2}}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        for _ in range(20):
            try:
                if rq.get(f"http://{WIRE_HOST}:{free_port}/h2", timeout=5).status_code == 200:
                    break
            except Exception:
                pass
            time.sleep(0.5)
        page.goto(f"{WEB}/requests", wait_until="networkidle")
        evt = None
        for _ in range(20):
            page.wait_for_timeout(1000)
            evt = page.locator(".log-event").filter(has_text=name)
            if evt.count():
                break
            page.reload(wait_until="networkidle")
        assert evt and evt.count() >= 1
        evt.first.click()
        # Drawer 打开（轮询）
        drawer = page.locator(".MuiDrawer-root")
        for _ in range(20):
            page.wait_for_timeout(500)
            if drawer.count() and drawer.first.is_visible():
                break
        assert drawer.count() >= 1 and drawer.first.is_visible()
        assert any(k in page.inner_text("body") for k in ["载荷", "请求", "详情", "响应"])


class TestAuditPage:
    def test_audit_table_and_search(self, ui, e2e_api, free_port):
        page = ui
        # 造一条审计（创建服务器）
        seed_http_server(e2e_api, f"{PREFIX}aud-{free_port}", free_port)
        page.goto(f"{WEB}/audit", wait_until="networkidle")
        page.wait_for_timeout(1500)
        body = page.inner_text("body")
        assert "操作者" in body and "资源" in body
        assert f"{PREFIX}aud" in body
        page.get_by_label("搜索操作者或资源").fill(f"aud-{free_port}")
        page.wait_for_timeout(1200)
        assert f"{PREFIX}aud" in page.inner_text("body")


class TestTemplatesPage:
    def test_builtin_templates_listed(self, ui):
        page = ui
        page.goto(f"{WEB}/templates", wait_until="networkidle")
        page.wait_for_timeout(1500)
        body = page.inner_text("body")
        assert "模板" in body
        # 内置模板（至少几个行业模板名出现）
        assert any(k in body for k in ["SMS", "短信", "OAuth", "DRA", "传感器", "Echo"])

    def test_template_filter_by_protocol(self, ui):
        page = ui
        page.goto(f"{WEB}/templates", wait_until="networkidle")
        page.wait_for_timeout(1200)
        # 协议筛选已统一为 MUI Select（与其他列表页一致）
        page.get_by_label("协议").click()
        page.wait_for_timeout(500)
        page.get_by_role("option", name="HTTP", exact=True).first.click()
        page.wait_for_timeout(1200)
        assert "模板" in page.inner_text("body")  # 列表仍渲染

    def test_instantiate_template_via_ui(self, ui, e2e_api, free_port):
        page = ui
        page.goto(f"{WEB}/templates", wait_until="networkidle")
        page.wait_for_timeout(1500)
        page.get_by_role("button", name="实例化").first.click()
        dlg = page.locator("[role=dialog]")
        dlg.wait_for(timeout=5000)
        assert "实例化模板" in dlg.inner_text()
        dlg.locator("input[type=text]").first.fill(f"{PREFIX}tplui-{free_port}")
        dlg.get_by_role("button", name="创建", exact=True).click()
        # 成功后跳到新服务器详情页
        page.wait_for_url("**/servers/*", timeout=15000)
        # 清理：按 E2E 前缀名删除实例化产物，避免污染其他用例
        lst = e2e_api.ok(e2e_api.req("GET", "/api/servers", params={"keyword": f"{PREFIX}tplui", "pageSize": 20}))
        for row in (lst.get("items") or []):
            e2e_api.req("DELETE", f"/api/servers/{row['id']}")


class TestConversationsPage:
    def test_conversations_empty_state(self, ui):
        page = ui
        page.goto(f"{WEB}/conversations", wait_until="networkidle")
        page.wait_for_timeout(1500)
        assert "对话" in page.inner_text("body")


class TestSettingsDialog:
    def test_workspace_settings_opens(self, ui):
        page = ui
        page.get_by_role("button", name="设置").first.click()
        page.wait_for_timeout(800)
        # 设置是对话框（工作区重命名等）
        dlg = page.locator("[role=dialog]")
        assert dlg.count() >= 1
        if dlg.count():
            assert "设置" in dlg.inner_text() or "工作区" in dlg.inner_text()

    def test_create_workspace_dialog(self, ui):
        page = ui
        page.get_by_role("button", name="+ 工作区").first.click()
        page.wait_for_timeout(800)
        dlg = page.locator("[role=dialog]")
        assert dlg.count() >= 1
        page.keyboard.press("Escape")


class TestAdminPages:
    def test_admin_can_open_users_page(self, page):
        login_via_ui(page, "admin", ADMIN_PASS)
        page.goto(f"{WEB}/users", wait_until="networkidle")
        page.wait_for_timeout(1200)
        # 用户列表加载有快有慢（批量运行时首帧可能空表），轮询等待数据行
        body = ""
        for _ in range(20):
            page.wait_for_timeout(600)
            body = page.inner_text("body")
            if "admin" in body or "e2e" in body:
                break
        assert "admin" in body or "e2e" in body

    def test_admin_roles_page(self, page):
        login_via_ui(page, "admin", ADMIN_PASS)
        page.goto(f"{WEB}/roles", wait_until="networkidle")
        page.wait_for_timeout(1500)
        body = page.inner_text("body")
        assert any(k in body for k in ["角色", "权限", "ADMIN", "USER"])

    def test_admin_users_status_filter(self, page, admin_api, free_port):
        """账号状态筛选（业务审计 2026-12-10）：止血检查（禁用号）是管理员高频动作，不能靠翻页。"""
        import time as _t
        uname = f"e2eflt{int(_t.time() * 1000) % 100000000}"
        u = admin_api.ok(admin_api.req("POST", "/api/users", json={
            "username": uname, "password": "Passw0rd!", "name": "状态筛选样例"}))
        uid = u["id"] if isinstance(u, dict) else u
        admin_api.ok(admin_api.req("POST", f"/api/users/{uid}/disable"))
        try:
            login_via_ui(page, "admin", ADMIN_PASS)
            page.goto(f"{WEB}/users", wait_until="networkidle")
            page.wait_for_timeout(1200)
            # 选「已禁用」：样例账号可见
            page.get_by_label("账号状态").click()
            page.wait_for_timeout(400)
            page.get_by_role("option", name="已禁用").click()
            page.wait_for_timeout(1000)
            assert uname in page.inner_text("body"), "禁用筛选应包含刚禁用的账号"
            # 选「已启用」：样例账号不可见
            page.get_by_label("账号状态").click()
            page.wait_for_timeout(400)
            page.get_by_role("option", name="已启用").click()
            page.wait_for_timeout(1000)
            assert uname not in page.inner_text("body"), "启用筛选不应包含禁用账号"
        finally:
            # 用户域无删除（仅禁用）——样例账号留库，唯一用户名保证可重跑
            pass
