# -*- coding: utf-8 -*-
"""认证与账号：登录/me/登出/权限边界（401/403）+ 本地注册与改密通道移除回归。

本地密码通道口径（严格对齐规范「认证与会话」）：多用户系统只走 OIDC 联邦登录，
不建本地密码账号体系；/api/auth/register 与 /api/auth/change-password 已移除，
本地登录仅保留给 env 播种的初始管理员与 e2e 账号（初始管理员条款）。"""
import random
import string

import requests

from conftest import API_BASE, TIMEOUT, E2E_PASS, ADMIN_PASS, E2E_USER, ADMIN_USER


def rand_suffix(n=6):
    return "".join(random.choices(string.ascii_lowercase + string.digits, k=n))


class TestLogin:
    def test_login_success_returns_token_and_role(self, e2e_api):
        d = e2e_api.login(E2E_USER, E2E_PASS)
        assert d["token"].count(".") == 2  # JWT 三段
        assert d["role"] == "USER"

    def test_login_admin_role_and_permissions(self, e2e_api):
        # R1' 合表：管理员并入 users 表，唯一登录入口 /api/auth/login，单登录单令牌
        r = e2e_api.req("POST", "/api/auth/login", json={"username": ADMIN_USER, "password": ADMIN_PASS})
        assert r.status_code == 200, f"admin login failed: {r.text[:200]}"
        d = r.json()["data"]
        assert d["role"] == "SUPER"
        # /api/auth/me 同一会话体系回执管理身份（navigation 固定 7 页，无 permissionCodes）
        me = e2e_api.req("GET", "/api/auth/me", token=d["token"]).json()["data"]
        assert me["role"] == "SUPER"
        assert me["username"] == ADMIN_USER

    def test_login_wrong_password(self, e2e_api):
        r = e2e_api.req("POST", "/api/auth/login",
                        json={"username": "e2e", "password": "definitely-wrong"})
        assert r.status_code in (400, 401)
        # 登录失败统一 COMMON_LOGIN_FAILED，不区分「用户不存在」与「密码错误」
        assert r.json()["code"] != 100000

    def test_login_unknown_user(self, e2e_api):
        r = e2e_api.req("POST", "/api/auth/login",
                        json={"username": "ghost_user_x", "password": "x"})
        assert r.status_code in (400, 401)
        assert r.json()["code"] == 100005

    def test_login_missing_password(self, e2e_api):
        r = e2e_api.req("POST", "/api/auth/login", json={"username": "e2e"})
        assert r.status_code in (400, 401, 403)

    def test_missing_workspace_header_gets_400(self, e2e_api):
        # /api/servers 强制要求 X-Workspace-Id（WORKSPACE_REQUIRED）
        r = e2e_api.req("GET", "/api/servers", workspace=False)
        assert r.status_code == 400
        assert r.json()["code"] == 101001

    def test_no_token_gets_401_with_code(self, e2e_api):
        # 用裸 requests 避开客户端自动附加的 token
        import requests as _r
        resp = _r.get(f"{API_BASE}/api/servers", timeout=TIMEOUT)
        assert resp.status_code == 401
        assert resp.json()["code"] == 100003

    def test_garbage_token_gets_401(self, e2e_api):
        r = e2e_api.req("GET", "/api/servers", token="garbage.token.here")
        assert r.status_code == 401

    def test_malformed_jwt_shape_gets_401(self, e2e_api):
        r = e2e_api.req("GET", "/api/servers", token="a.b.c")
        assert r.status_code == 401

    def test_me_returns_current_user(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/auth/me"), "me")
        assert d["username"] == E2E_USER

    def test_me_requires_auth(self, e2e_api):
        r = e2e_api.req("GET", "/api/auth/me", token="bad")
        assert r.status_code == 401


class TestRemovedPasswordChannels:
    """本地密码通道已移除的回归防线：注册端点消失，匿名建号请求按未认证拒绝。"""

    def test_register_channel_removed_anonymous_rejected(self, e2e_api):
        uname = f"e2ereg_{rand_suffix()}"
        r = e2e_api.req("POST", "/api/auth/register", json={
            "username": uname, "password": "Passw0rd!", "name": "注册测试"
        })
        assert r.status_code == 404, f"通道应已移除，实际 {r.status_code}"
        assert r.json()["code"] != 100000

    def test_register_channel_removed_authenticated_still_gone(self, e2e_api):
        uname = f"e2ereg_{rand_suffix()}"
        r = e2e_api.req("POST", "/api/auth/register", token=e2e_api.token, json={
            "username": uname, "password": "Passw0rd!", "name": "x"
        })
        # 端点已下线：带有效会话访问也不存在（404），不会创建任何账号
        assert r.status_code == 404
        assert r.json()["code"] != 100000


class TestRemovedChangePasswordChannel:
    """自助改密已移除：管理员口令 = env 重启变更（初始管理员条款），无运行时改密入口。"""

    def test_change_password_channel_removed_anonymous_rejected(self, e2e_api):
        r = e2e_api.req("POST", "/api/auth/change-password", json={
            "oldPassword": "Passw0rd!", "newPassword": "NewPassw0rd!"
        })
        assert r.status_code == 404, f"通道应已移除，实际 {r.status_code}"
        assert r.json()["code"] != 100000

    def test_change_password_channel_removed_authenticated_still_gone(self, e2e_api):
        r = e2e_api.req("POST", "/api/auth/change-password", token=e2e_api.token, json={
            "oldPassword": "Passw0rd!", "newPassword": "NewPassw0rd!"
        })
        assert r.status_code == 404


class TestPermissionBoundary:
    """业务令牌与治理面的边界（R1' 合表）：用户面治理端点已摘除 → 404；USER 令牌打 /admin-api/** 被角色守卫拒绝 → 403。"""

    def test_user_cannot_list_users(self, e2e_api):
        # M1：/api/users 治理端点已随用户面收口摘除，不再按权限拒绝而是端点不存在
        r = e2e_api.req("GET", "/api/users")
        assert r.status_code == 404
        assert r.json()["code"] != 100000

    def test_user_cannot_access_platform_dashboard(self, e2e_api):
        # R1'：/api/dashboard/admin 由 DashboardService.isAdmin（SUPER/OPS/AUDITOR）守卫 → USER 令牌 403
        r = e2e_api.req("GET", "/api/dashboard/admin")
        assert r.status_code == 403

    def test_user_cannot_create_user(self, e2e_api):
        # R1' 合表：/admin-api/** 由后端 hasAnyAuthority(ROLE_SUPER/OPS/AUDITOR) 守卫 → USER 令牌 403
        r = e2e_api.req("POST", "/admin-api/users", json={
            "username": f"hax_{rand_suffix()}", "password": "Passw0rd!", "name": "x"
        })
        assert r.status_code == 403

    def test_unknown_path_returns_404_shape(self, e2e_api):
        r = e2e_api.req("GET", "/api/definitely-not-a-resource")
        assert r.status_code in (401, 403, 404)
