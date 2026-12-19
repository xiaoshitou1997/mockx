# -*- coding: utf-8 -*-
"""UI：登录/路由守卫/Shell 导航/主题/语言/账户菜单/移动端（本地注册通道已移除；M1：治理迁管理台）。"""

from conftest import WEB, admin_login_via_ui, login_via_ui

NAV_ITEMS = ["仪表盘", "服务器", "请求日志", "审计日志", "对话", "模板"]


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
        # 必填未满足禁用主按钮（批次 A 规范落地）：空表单不可提交
        assert page.get_by_role("button", name="登录").is_disabled()
        assert "/login" in page.url

    def test_login_success_redirects_to_servers(self, page):
        login_via_ui(page, "e2e", "changeme123")
        assert "/servers" in page.url
        # 新外壳：用户信息在头部账户 popover 中
        page.locator("button[aria-label='账户菜单']").click()
        page.wait_for_timeout(600)
        assert page.get_by_text("E2E Test User").first.is_visible()
        page.keyboard.press("Escape")

    def test_register_route_removed_shows_not_found(self, page):
        # 本地自注册通道已移除（OIDC 联邦登录为唯一用户认证通道）
        page.goto(f"{WEB}/register", wait_until="networkidle")
        page.wait_for_timeout(1200)
        # 未登录访问下线路由 → 统一落登录页（品牌 404 只对已登录会话）
        assert "/login" in page.url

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
        # 未知路由落品牌化 404 页（不再重定向；路由守卫只拦未登录与越权）
        assert "/definitely-not-a-page" in page.url
        assert "404" in page.inner_text("body")

    def test_deep_link_requires_login(self, page):
        page.goto(f"{WEB}/servers", wait_until="networkidle")
        page.wait_for_timeout(1500)
        assert "/login" in page.url

    def test_user_pages_users_roles_removed(self, page):
        # M1：用户面 /users、/roles 页面已摘除（治理迁入管理台）——业务用户访问按未知路由落品牌化 404
        login_via_ui(page, "e2e", "changeme123")
        for admin_path in ("/users", "/roles"):
            page.goto(f"{WEB}{admin_path}", wait_until="networkidle")
            page.wait_for_timeout(1200)
            assert "404" in page.inner_text("body"), f"{admin_path} 页面应已摘除（404）"

    # M1：原 test_admin_unknown_route_goes_to_servers 退役——admin 无业务面身份，业务面登录直接失败；
    # 管理台自身的登录门与导航由 TestAdminConsole 用例覆盖。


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
        # 账户 popover：仅退出登录（改密入口已移除——管理员口令 = env 重启变更）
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
        ws_list = e2e_api.ok(e2e_api.req("GET", "/api/workspaces"))["items"]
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


class TestAdminConsole:
    """方案 A+（菜单按角色互斥）：admin 登录落平台仪表盘，侧栏拍扁五条目（纯名词）+「管理台」徽标、
    不含业务菜单；USER 无管理台条目；/admin 路由 RequireAdmin 守卫（USER 访问回 /dashboard）。"""

    def test_admin_login_lands_dashboard_and_nav_group(self, page):
        # admin 经 /login 落平台仪表盘；侧栏拍扁五条目+「管理台」徽标，业务菜单不出现
        admin_login_via_ui(page)
        page.wait_for_timeout(800)
        assert page.url.endswith("/admin/dashboard"), f"admin 应回 /admin/dashboard，实际 {page.url}"
        body = page.inner_text("body")
        for label in ("仪表盘", "用户", "工作区", "审计日志", "公告"):
            assert label in body, f"侧栏管理组缺 {label}"
        for biz in ("模板", "对话", "请求日志"):
            assert biz not in body, f"admin 侧栏不应出现业务菜单 {biz}"
        # 侧栏直接点击治理条目同页切换（零跳转：仍在主 Shell 布局内）
        page.get_by_text("用户", exact=True).first.click()
        page.wait_for_timeout(600)
        assert "用户" in page.inner_text("body")

    def test_user_nav_has_no_admin_group(self, ui):
        # USER 登录侧栏无「管理」组
        page = ui
        page.goto(f"{WEB}/dashboard", wait_until="networkidle")
        page.wait_for_timeout(1500)
        assert "管理台" not in page.inner_text("body"), "USER 侧栏不应出现管理台徽标或条目"

    def test_user_route_guard_on_admin_path(self, ui):
        # USER 访问 /admin 路由：RequireAdmin 回 /dashboard（不再有独立控制台）
        page = ui
        page.goto(f"{WEB}/admin", wait_until="networkidle")
        page.wait_for_timeout(1200)
        assert "管理台" not in page.inner_text("body") or page.url.endswith("/dashboard")

    def test_user_token_cannot_open_admin_console(self, ui):
        # R1'：管理台是前端路由守卫（role ∈ SUPER/OPS/AUDITOR）——USER 访问 /admin 被 RequireAdmin 回 /dashboard
        page = ui
        page.goto(f"{WEB}/admin", wait_until="networkidle")
        page.wait_for_timeout(1200)
        assert page.url.endswith("/dashboard"), f"USER 访问 /admin 应回 /dashboard，实际 {page.url}"
        assert "管理台" not in page.inner_text("body")
