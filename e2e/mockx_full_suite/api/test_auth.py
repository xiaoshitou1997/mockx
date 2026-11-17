# -*- coding: utf-8 -*-
"""认证与账号：登录/注册/me/改密/登出/权限边界（401/403）。"""
import random
import string

import requests

from conftest import API_BASE, TIMEOUT


def rand_suffix(n=6):
    return "".join(random.choices(string.ascii_lowercase + string.digits, k=n))


class TestLogin:
    def test_login_success_returns_token_and_role(self, e2e_api):
        d = e2e_api.login("e2e", "changeme123")
        assert d["token"].count(".") == 2  # JWT 三段
        assert d["role"] == "USER"

    def test_login_admin_role_and_permissions(self, admin_api):
        # 2026-09-20 裁决：admin 为纯管理角色——只有管理运营 + 只读浏览权限，无业务写权限
        d = admin_api.login("admin", "changeme123")
        assert d["role"] == "ADMIN"
        perms = d.get("permissions", [])
        assert "USER_VIEW" in perms
        assert "SERVER_VIEW_ALL" in perms
        for business in ("SERVER_CREATE", "SERVER_START_STOP", "WORKSPACE_CREATE",
                         "CONVERSATION_CREATE", "TEMPLATE_INSTANTIATE", "API_KEY_MANAGE"):
            assert business not in perms

    def test_login_wrong_password(self, e2e_api):
        r = e2e_api.req("POST", "/api/auth/login",
                        json={"username": "e2e", "password": "definitely-wrong"})
        assert r.status_code in (400, 401)
        assert r.json()["code"] != 0

    def test_login_unknown_user(self, e2e_api):
        r = e2e_api.req("POST", "/api/auth/login",
                        json={"username": "ghost_user_x", "password": "x"})
        assert r.status_code in (400, 401)

    def test_login_missing_password(self, e2e_api):
        r = e2e_api.req("POST", "/api/auth/login", json={"username": "e2e"})
        assert r.status_code in (400, 401, 403)

    def test_missing_workspace_header_gets_400(self, e2e_api):
        # /api/servers 强制要求 X-Workspace-Id（code 40001）
        r = e2e_api.req("GET", "/api/servers", workspace=False)
        assert r.status_code == 400
        assert r.json()["code"] == 40001

    def test_no_token_gets_401_with_code(self, e2e_api):
        # 用裸 requests 避开客户端自动附加的 token
        import requests as _r
        resp = _r.get(f"{API_BASE}/api/servers", timeout=TIMEOUT)
        assert resp.status_code == 401
        assert resp.json()["code"] == 40100

    def test_garbage_token_gets_401(self, e2e_api):
        r = e2e_api.req("GET", "/api/servers", token="garbage.token.here")
        assert r.status_code == 401

    def test_malformed_jwt_shape_gets_401(self, e2e_api):
        r = e2e_api.req("GET", "/api/servers", token="a.b.c")
        assert r.status_code == 401

    def test_me_returns_current_user(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/auth/me"), "me")
        assert d["username"] == "e2e"

    def test_me_requires_auth(self, e2e_api):
        r = e2e_api.req("GET", "/api/auth/me", token="bad")
        assert r.status_code == 401


class TestRegister:
    def test_register_then_login(self, e2e_api):
        uname = f"e2ereg_{rand_suffix()}"
        r = e2e_api.req("POST", "/api/auth/register", json={
            "username": uname, "password": "Passw0rd!", "name": "注册测试"
        })
        d = e2e_api.ok(r, "register")
        assert d["token"]
        # 新用户可登录
        r2 = e2e_api.req("POST", "/api/auth/login",
                         json={"username": uname, "password": "Passw0rd!"})
        e2e_api.ok(r2, "login as new user")

    def test_register_duplicate_username_rejected(self, e2e_api):
        r = e2e_api.req("POST", "/api/auth/register", json={
            "username": "e2e", "password": "Passw0rd!", "name": "dup"
        })
        assert r.status_code in (400, 409)
        assert r.json()["code"] != 0

    def test_register_short_password_rejected(self, e2e_api):
        r = e2e_api.req("POST", "/api/auth/register", json={
            "username": f"e2eshort_{rand_suffix()}", "password": "123", "name": "x"
        })
        assert r.status_code in (400, 401, 403)

    def test_register_blank_username_rejected(self, e2e_api):
        r = e2e_api.req("POST", "/api/auth/register", json={
            "username": "", "password": "Passw0rd!", "name": "x"
        })
        assert r.status_code in (400, 401, 403)


class TestChangePassword:
    def test_change_password_flow(self, e2e_api):
        # 用临时账号走完整改密闭环，不污染共享的 e2e 账号
        uname = f"e2epwd_{rand_suffix()}"
        e2e_api.ok(e2e_api.req("POST", "/api/auth/register", json={
            "username": uname, "password": "Passw0rd!", "name": "改密测试"
        }), "register temp")
        tok = e2e_api.ok(e2e_api.req("POST", "/api/auth/login",
                                     json={"username": uname, "password": "Passw0rd!"}),
                         "login temp")["token"]
        # 改密
        r2 = e2e_api.req("POST", "/api/auth/change-password", token=tok, json={
            "oldPassword": "Passw0rd!", "newPassword": "NewPassw0rd!"
        })
        e2e_api.ok(r2, "change password")
        # 旧密码失败
        r3 = e2e_api.req("POST", "/api/auth/login",
                         json={"username": uname, "password": "Passw0rd!"})
        assert r3.status_code in (400, 401)
        # 新密码成功
        e2e_api.ok(e2e_api.req("POST", "/api/auth/login",
                               json={"username": uname, "password": "NewPassw0rd!"}),
                   "login with new password")

    def test_change_password_wrong_old_rejected(self, e2e_api):
        uname = f"e2epwd_{rand_suffix()}"
        e2e_api.ok(e2e_api.req("POST", "/api/auth/register", json={
            "username": uname, "password": "Passw0rd!", "name": "x"
        }), "register")
        tok = e2e_api.ok(e2e_api.req("POST", "/api/auth/login",
                                     json={"username": uname, "password": "Passw0rd!"}))["token"]
        r = e2e_api.req("POST", "/api/auth/change-password", token=tok, json={
            "oldPassword": "WRONG", "newPassword": "NewPassw0rd!"
        })
        assert r.status_code in (400, 401, 403)


class TestPermissionBoundary:
    """USER 角色访问管理端接口必须被拒（403/40300）。"""

    def test_user_cannot_list_users(self, e2e_api):
        r = e2e_api.req("GET", "/api/users")
        assert r.status_code == 403
        assert r.json()["code"] == 40300

    def test_user_cannot_access_platform_dashboard(self, e2e_api):
        r = e2e_api.req("GET", "/api/dashboard/admin")
        assert r.status_code == 403

    def test_user_cannot_create_user(self, e2e_api):
        r = e2e_api.req("POST", "/api/users", json={
            "username": f"hax_{rand_suffix()}", "password": "Passw0rd!", "name": "x"
        })
        assert r.status_code == 403

    def test_unknown_path_returns_404_shape(self, e2e_api):
        r = e2e_api.req("GET", "/api/definitely-not-a-resource")
        assert r.status_code in (401, 403, 404)
