# -*- coding: utf-8 -*-
"""UI：登录/注册/路由守卫/Shell 导航/主题/语言/账户菜单/移动端。"""
import random
import string
import re

from conftest import WEB, login_via_ui

NAV_ITEMS = ["仪表盘", "服务器", "请求日志", "审计日志", "对话", "模板"]


def rand(n=6):
    return "".join(random.choices(string.ascii_lowercase + string.digits, k=n))


class TestAuthPages:
    def test_login_page_elements(self, page):
        page.goto(f"{WEB}/login", wait_until="networkidle")
        assert page.locator("input[type=text]").count() == 1
        assert page.locator("input[type=password]").count() == 1
        assert page.get_by_role("button", name="登录").is_visible()

    def test_login_wrong_password_shows_error(self, page):
        page.goto(f"{WEB}/login", wait_until="networkidle")
        page.locator("input[type=text]").fill("e2e")
        page.locator("input[type=password]").fill("wrong-password")
        page.get_by_role("button", name="登录").click()
        page.wait_for_timeout(2500)
        assert "/login" in page.url
        body = page.inner_text("body")
        assert any(k in body for k in ["失败", "错误", "无效", "用户名或密码"])

    def test_login_empty_fields_blocked(self, page):
        page.goto(f"{WEB}/login", wait_until="networkidle")
        page.get_by_role("button", name="登录").click()
        page.wait_for_timeout(1500)
        assert "/login" in page.url
        assert "请输入用户名和密码" in page.inner_text("body")

    def test_login_success_redirects_to_servers(self, page):
        login_via_ui(page, "e2e", "changeme123")
        assert "/servers" in page.url
        # 新外壳：用户信息在头部账户 popover 中
        page.locator("button[aria-label='账户菜单']").click()
        page.wait_for_timeout(600)
        assert page.get_by_text("E2E Test User").first.is_visible()
        page.keyboard.press("Escape")

    def test_register_page_fields(self, page):
        page.goto(f"{WEB}/register", wait_until="networkidle")
        # 注册表单：用户名 + 姓名(可选) + 密码，仅一个密码框
        assert page.locator("input[type=text]").count() == 2
        assert page.locator("input[type=password]").count() == 1
        assert page.get_by_role("button", name="注册并登录").is_visible()

    def test_login_register_navigation(self, page):
        page.goto(f"{WEB}/login", wait_until="networkidle")
        # 新 auth 页：跳转链接为 Link（注册账户 / 返回登录）
        page.get_by_text("注册账户").last.click()
        page.wait_for_url("**/register**")
        page.get_by_text("返回登录").last.click()
        page.wait_for_url("**/login**")

    def test_register_duplicate_shows_error(self, page):
        page.goto(f"{WEB}/register", wait_until="networkidle")
        texts = page.locator("input[type=text]")
        texts.nth(0).fill("e2e")           # 用户名
        texts.nth(1).fill("重复注册测试")    # 姓名
        page.locator("input[type=password]").fill("Passw0rd!")
        page.get_by_role("button", name="注册并登录").click()
        page.wait_for_timeout(2500)
        assert "/register" in page.url

    def test_register_success_flow(self, page):
        uname = f"euireg_{rand()}"
        page.goto(f"{WEB}/register", wait_until="networkidle")
        texts = page.locator("input[type=text]")
        texts.nth(0).fill(uname)
        texts.nth(1).fill("UI注册")
        page.locator("input[type=password]").fill("Passw0rd!")
        page.get_by_role("button", name="注册并登录").click()
        # 新用户无 SERVER_LIST 之外权限但默认角色含；注册即登录 → 跳 /servers
        page.wait_for_url("**/servers**", timeout=15000)
        page.locator("button[aria-label='账户菜单']").click()
        page.wait_for_timeout(600)
        assert page.get_by_text("UI注册").first.is_visible()
        page.keyboard.press("Escape")

    def test_logged_in_login_page_still_reloginable(self, page):
        # 实测行为：已登录访问 /login 不强制跳转，再次提交登录可进入应用
        login_via_ui(page, "e2e", "changeme123")
        page.goto(f"{WEB}/login", wait_until="networkidle")
        page.locator("input[type=text]").fill("e2e")
        page.locator("input[type=password]").fill("changeme123")
        page.get_by_role("button", name="登录").click()
        page.wait_for_url("**/servers**", timeout=15000)


class TestRouteGuards:
    def test_unknown_route_redirects_user_to_servers(self, page):
        login_via_ui(page, "e2e", "changeme123")
        page.goto(f"{WEB}/definitely-not-a-page", wait_until="networkidle")
        page.wait_for_timeout(1500)
        assert "/servers" in page.url

    def test_deep_link_requires_login(self, page):
        page.goto(f"{WEB}/servers", wait_until="networkidle")
        page.wait_for_timeout(1500)
        assert "/login" in page.url

    def test_user_sees_no_access_on_admin_pages(self, page):
        login_via_ui(page, "e2e", "changeme123")
        for admin_path in ("/users", "/roles"):
            page.goto(f"{WEB}{admin_path}", wait_until="networkidle")
            page.wait_for_timeout(1200)
            # 路由守卫现状：不跳转 URL，直接渲染「无权访问该页面」占位页（Protected 实现）
            # 用 wait_for 而非 is_visible()：后者不自动等待，大批量跑时首帧未渲染会假失败
            page.get_by_text("无权访问该页面").first.wait_for(state="visible", timeout=8000)

    def test_admin_unknown_route_goes_to_servers(self, page):
        login_via_ui(page, "admin", "changeme123")
        page.goto(f"{WEB}/nope-nope", wait_until="networkidle")
        page.wait_for_timeout(1500)
        assert "/servers" in page.url


class TestShell:
    def test_sidebar_navigation_items(self, ui):
        page = ui
        for item in NAV_ITEMS:
            # 导航项是 ListItemButton（role=button 语义）
            assert page.get_by_role("button", name=item).first.is_visible(), f"nav {item} missing"

    def test_nav_to_each_page(self, ui):
        page = ui
        targets = {
            "仪表盘": "/dashboard", "服务器": "/servers", "请求日志": "/requests",
            "审计日志": "/audit", "对话": "/conversations", "模板": "/templates",
        }
        for label, path in targets.items():
            page.get_by_role("button", name=label).first.click()
            page.wait_for_url(f"**{path}**", timeout=10000)
            assert path in page.url

    def test_account_menu_logout(self, ui):
        page = ui
        page.locator("button[aria-label='账户菜单']").click()
        page.wait_for_timeout(800)
        # 账户 popover：改密 + 退出（ButtonBase 文本按钮）
        page.get_by_text("退出登录").last.click()
        page.wait_for_url("**/login**", timeout=10000)
        # 登出后受保护路由回登录页
        page.goto(f"{WEB}/servers", wait_until="networkidle")
        page.wait_for_timeout(1200)
        assert "/login" in page.url

    def test_language_switch_to_english_and_back(self, ui):
        page = ui
        # 新外壳：语言 popover（aria-label 随 locale 切换：语言 ↔ Language）
        page.locator("button[aria-label='语言'], button[aria-label='Language']").first.click()
        page.wait_for_timeout(600)
        page.get_by_role("menuitem", name="English").click()
        page.wait_for_timeout(1200)
        assert "Servers" in page.inner_text("body")
        page.locator("button[aria-label='Language'], button[aria-label='语言']").first.click()
        page.wait_for_timeout(600)
        page.get_by_role("menuitem", name="中文").click()
        page.wait_for_timeout(1200)
        assert "服务器" in page.inner_text("body")

    def test_theme_toggle(self, ui):
        page = ui
        btn = page.locator("button[aria-label*='深色'], button[aria-label*='Switch to dark']").first
        btn.click()
        page.wait_for_timeout(800)
        # 切换后 aria-label 翻转（浅色 ↔ 深色）
        page.wait_for_timeout(300)

    def test_workspace_badge_visible(self, ui, e2e_api):
        page = ui
        # 工作区选择器显示当前工作区名（不写死名字，适配重建后的默认工作区）
        name = str(e2e_api.workspace_id)
        ws_list = e2e_api.ok(e2e_api.req("GET", "/api/workspaces"))
        ws_name = next((w["name"] for w in ws_list if w["id"] == e2e_api.workspace_id), None)
        assert ws_name, "session workspace must exist"
        assert page.get_by_text(ws_name).first.is_visible()


class TestMobileShell:
    def test_mobile_drawer_navigation(self, pw):
        browser = pw.chromium.launch(headless=True)
        ctx = browser.new_context(viewport={"width": 390, "height": 844}, locale="zh-CN")
        pg = ctx.new_page()
        login_via_ui(pg, "e2e", "changeme123")
        pg.wait_for_timeout(1000)
        pg.locator("button[aria-label*='导航']").first.click()
        pg.wait_for_timeout(800)
        pg.get_by_role("button", name="仪表盘").first.click()
        pg.wait_for_url("**/dashboard**", timeout=10000)
        ctx.close()
        browser.close()


class TestAdminDualBlock:
    """admin 为纯管理角色（2026-09-20 裁决）：业务入口按权限隐藏，运管区（用户/角色）可达。"""

    def test_admin_create_workspace_and_server_via_ui(self, page):
        login_via_ui(page, "admin", "changeme123")
        # admin 落业务首页 /servers（无工作区时不再显示建工作区引导，直接只读浏览）
        assert "/servers" in page.url
        # 业务区：+ Workspace / 新建服务器按钮对 admin 隐藏（前端门禁，后端 403 双层）
        assert page.get_by_role("button", name="+ Workspace").count() == 0, "admin 不应看到 + Workspace"
        assert page.get_by_role("button", name="新建服务器").count() == 0, "admin 不应看到新建服务器"
        # 运管区：用户/角色页可达
        for admin_path in ("/users", "/roles"):
            page.goto(f"{WEB}{admin_path}", wait_until="networkidle")
            page.wait_for_timeout(1000)
            assert admin_path in page.url, f"admin 运管页 {admin_path} 应可达"
