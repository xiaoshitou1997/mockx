# -*- coding: utf-8 -*-
"""UI：仪表盘/请求日志/审计/模板/对话/设置 + 管理台治理视图（R1' 合表：/admin 路由，侧栏两组）。"""
import time

import pytest

from conftest import WIRE_HOST, WEB, admin_login_via_ui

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
            if all(t in body for t in ["你好，欢迎回来", "服务器", "请求总量", "未命中与失败请求", "请求趋势", "协议分布"]):
                break
        for text in ["你好，欢迎回来", "服务器", "请求总量", "未命中与失败请求", "请求趋势", "协议分布"]:
            assert text in body, f"dashboard missing {text}"
        # 业务列表回归断言：仪表盘不得再出现「最近活动」业务列表（2026-12-22 裁决）
        assert "最近活动" not in body, "dashboard should not carry business lists"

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
        # 2026-12-24：start 返回≠Netty 绑定完成（生产实测可拖 ~40s），重试窗 10s→60s
        for _ in range(60):
            try:
                if rq.get(f"http://{WIRE_HOST}:{free_port}/h", timeout=5).status_code == 200:
                    break
            except Exception:
                pass
            time.sleep(1)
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
        for _ in range(60):
            try:
                if rq.get(f"http://{WIRE_HOST}:{free_port}/h2", timeout=5).status_code == 200:
                    break
            except Exception:
                pass
            time.sleep(1)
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
        # 造一条审计（创建服务器）。V35 行语义（2026-12-23 定稿）：列表行=时间·操作人·事件，
        # 资源身份在载荷详情——行上断言服务器名是旧口径，改为断言事件行+按操作者搜索。
        seed_http_server(e2e_api, f"{PREFIX}aud-{free_port}", free_port)
        page.goto(f"{WEB}/audit", wait_until="networkidle")
        page.wait_for_timeout(1500)
        body = page.inner_text("body")
        assert "操作者" in body
        assert "创建服务器" in body, "V35 行叙事：事件列可见"
        page.get_by_label("操作者关键词").fill("e2e")
        page.wait_for_timeout(1200)
        assert "创建服务器" in page.inner_text("body"), "按操作者搜索仍命中事件行"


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
    """R1' 合表：用户面 /users、/roles 页已摘除——治理迁入 /admin 管理台（侧栏两组），只做对应视图的轻断言；
    建户/禁用 UI 流退役（API 层 test_platform 已覆盖建号与启停治理动作）。"""

    def test_admin_console_accounts_view_switchable(self, page):
        # 原 /users 页遍历 → 管理台「用户」视图可切换进入
        admin_login_via_ui(page)
        page.get_by_text("用户", exact=True).first.click()
        page.wait_for_timeout(1000)
        body = page.inner_text("body")
        assert any(k in body for k in ["用户", "用户名"]), "账号治理视图应可见"

    def test_admin_console_workspace_governance_ui(self, page):
        # 工作区监管 UI（深度缺口批）：计数列在场、成员对话框开合、删除对话框级联警示与取消（不真删）
        admin_login_via_ui(page)
        page.get_by_text("工作区", exact=True).first.click()
        page.wait_for_timeout(900)
        body = page.inner_text("body")
        assert "成员" in body and "服务" in body, "成员/服务计数列应在场"
        page.locator(".admin-ws-members-btn").first.click()
        page.wait_for_timeout(700)
        assert page.locator(".admin-members-dialog").count() == 1, "成员对话框应打开"
        assert "所有者" in page.inner_text("body"), "OWNER 行应可见"
        page.get_by_role("button", name="关闭").click()
        page.wait_for_timeout(400)
        page.locator(".admin-ws-delete-btn").first.click()
        page.wait_for_timeout(700)
        assert page.locator(".admin-delete-dialog").count() == 1, "删除对话框应打开"
        assert "级联删除" in page.inner_text("body"), "级联警示应可见"
        page.get_by_role("button", name="取消").click()
        page.wait_for_timeout(400)
        assert page.locator(".admin-delete-dialog").count() == 0, "取消应关闭删除对话框"

    # R1' RBAC 退役：原 test_admin_console_roles_table_visible（.admin-roles-table 视图断言）随角色权限视图删除。
    # M1：原 test_admin_users_status_filter（/users 页状态 Tabs 筛选 UI 流）随页面摘除退役；
    # 建号与启停治理动作由 API 层 test_platform.test_admin_create_update_disable_enable_delete_cycle 覆盖。


class TestSettingsPage:
    """系统设置（平台设计 D2 批）：设置条目可达、注册开关 Switch 形态在场。"""

    def test_admin_settings_registration_switch(self, page):
        admin_login_via_ui(page)
        page.get_by_text("设置", exact=True).first.click()
        # settingsGet 返回前是 Skeleton 分支（无 Switch），等待数据态而非固定时长
        page.wait_for_selector(".settings-card .MuiSwitch-root", timeout=8000)
        # 注册 + MCP 工具面两张设置卡（2026-12-22 统一批：骨架同构两卡，断言对齐真实 DOM）
        assert page.locator(".settings-card").count() == 2, "设置卡片应在场（注册+MCP）"
        # MUI Switch input 默认无 role（D2 批已补 slotProps input role=switch），双通道断言
        assert page.locator(".settings-card [role='switch']").count() == 1 or \
            page.locator(".settings-card .MuiSwitch-root").count() == 1, "注册开关应在场"


class TestRegisterPage:
    """注册页（平台设计 D2 批）：登录页辅助链接互跳、表单字段与主按钮禁用态。"""

    def test_register_page_renders_with_link_from_login(self, page):
        page.goto(f"{WEB}/login", wait_until="networkidle")
        # 点链接本体（a），不是含提示文本的段落 P——get_by_text 会命中段落中心（非链接区）
        page.locator('a[href="/register"]').click()
        page.wait_for_url("**/register", timeout=5000)
        assert "/register" in page.url, "辅助链接应跳注册页"
        assert page.get_by_text("创建账号").first.is_visible(), "注册页标题应在场"
        assert page.get_by_label("确认密码").count() == 1, "确认密码字段应在场"
        submit = page.get_by_role("button", name="注册")
        assert submit.count() == 1, "主按钮应在场"
        assert submit.is_disabled(), "必填未满足时主按钮应禁用"
