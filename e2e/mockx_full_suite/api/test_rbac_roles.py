# -*- coding: utf-8 -*-
"""RBAC 端到端回归：角色 CRUD、ADMIN 系统锁、删除引用保护、用户角色分配。
对应 RoleService/RoleController RBAC 改造的最终验证（重启后以新代码跑通全链路）。"""
import random
import string

import pytest
import requests as rq

from conftest import API_BASE, data_of

# 持久化数据库下测试需可重复执行：角色名带随机后缀，避免历史残留触发重名
SUFFIX = "".join(random.choices(string.ascii_uppercase + string.digits, k=6))
VIEWER_ROLE = f"E2E-VIEWER-{SUFFIX}"
VIEWER_ROLE_RENAMED = f"E2E-VIEWER2-{SUFFIX}"
INUSE_ROLE = f"E2E-INUSE-{SUFFIX}"
TEMP_ROLE = f"E2E-TEMP-{SUFFIX}"


def _login(username, password):
    tok = data_of(rq.post(f"{API_BASE}/api/auth/login", json={"username": username, "password": password}, timeout=30))["token"]
    return {"Authorization": f"Bearer {tok}"}


@pytest.fixture(scope="module")
def admin_h():
    return _login("admin", "changeme123")


@pytest.fixture(scope="module")
def user_h():
    return _login("e2e", "changeme123")


@pytest.fixture(scope="module", autouse=True)
def purge_stale_e2e_roles(admin_h):
    """持久化库下清理历史运行残留的非系统 E2E-* 角色，保证重复运行幂等。"""
    roles = rq.get(f"{API_BASE}/api/roles", headers=admin_h, timeout=30).json().get("data", {}).get("items") or []
    for role in roles:
        if not role.get("system") and str(role.get("name", "")).startswith("E2E-"):
            rq.delete(f"{API_BASE}/api/roles/{role['id']}", headers=admin_h, timeout=30)
    yield


class TestRoleCrud:
    def test_list_contains_builtin_roles(self, admin_h):
        roles = data_of(rq.get(f"{API_BASE}/api/roles", headers=admin_h, timeout=30))["items"]
        names = {r["name"] for r in roles}
        assert "ADMIN" in names and "USER" in names
        for r in roles:
            if r["name"] in ("ADMIN", "USER"):
                assert r.get("system") is True, f"{r['name']} 应为系统内置"
        admin = next(r for r in roles if r["name"] == "ADMIN")
        # 2026-09-20 裁决：ADMIN 为纯管理角色（管理运营 + 只读浏览），无业务写权限；
        # 权限点改为权限树后按节点计数：用户 6 + 角色 4 + 平台 4 + 服务器 3 + 模板 1 + 日志审计 2 + 字典 1 = 20
        # （字典 manage 写点随 V16 退役：AVP 字典改为版本化种子数据，无运行时管理入口）
        assert len(admin["permissionCodes"]) == 20, f"ADMIN 应 20 权限，实际 {len(admin['permissions'])}"
        assert "server:list:create" not in admin["permissionCodes"] and "workspace:page:create" not in admin["permissionCodes"]

    def test_create_rename_delete_custom_role(self, admin_h):
        # 创建（权限码必须是权限树中已播种的真实节点；未知码 → 400）
        r = rq.post(f"{API_BASE}/api/roles", headers=admin_h,
                    json={"name": VIEWER_ROLE, "description": "只读角色", "permissionCodes": ["server:detail", "request_log:list"]}, timeout=30)
        assert r.status_code == 200, r.text[:200]
        created = data_of(r)
        rid = created["id"]
        try:
            assert created["system"] is False
            assert set(created["permissionCodes"]) == {"server:detail", "request_log:list"}
            # 重命名
            r2 = rq.put(f"{API_BASE}/api/roles/{rid}", headers=admin_h, json={"name": VIEWER_ROLE_RENAMED}, timeout=30)
            assert r2.status_code == 200, r2.text[:200]
            assert data_of(r2)["name"] == VIEWER_ROLE_RENAMED
            # 未知权限码创建 → 400
            rbad = rq.post(f"{API_BASE}/api/roles", headers=admin_h,
                           json={"name": "E2E-BADCODE", "permissionCodes": ["NOT_A_PERMISSION"]}, timeout=30)
            assert rbad.status_code == 400, f"未知权限码应 400，实际 {rbad.status_code}"
        finally:
            # 删除（无引用，应成功）
            r3 = rq.delete(f"{API_BASE}/api/roles/{rid}", headers=admin_h, timeout=30)
            assert r3.status_code == 200, r3.text[:200]
        names = {x["name"] for x in data_of(rq.get(f"{API_BASE}/api/roles", headers=admin_h, timeout=30))["items"]}
        assert VIEWER_ROLE_RENAMED not in names

    def test_delete_role_in_use_rejected(self, admin_h):
        """删除保护双语义：系统内置角色删除 → 403 锁；非系统角色被用户引用 → 400。"""
        roles = data_of(rq.get(f"{API_BASE}/api/roles", headers=admin_h, timeout=30))["items"]
        user_role = next(r for r in roles if r["name"] == "USER")
        r = rq.delete(f"{API_BASE}/api/roles/{user_role['id']}", headers=admin_h, timeout=30)
        assert r.status_code == 403, f"系统内置角色删除应 403，实际 {r.status_code}"
        # 非系统角色：先分配给 e2e 用户再删 → 400 引用保护
        rid = data_of(rq.post(f"{API_BASE}/api/roles", headers=admin_h,
                      json={"name": INUSE_ROLE, "permissionCodes": ["server:detail"]}, timeout=30))["id"]
        try:
            users = data_of(rq.get(f"{API_BASE}/api/users", headers=admin_h, params={"size": 100}, timeout=30))["items"]
            e2e_user = next(u for u in users if u["username"] == "e2e")
            rq.put(f"{API_BASE}/api/users/{e2e_user['id']}", headers=admin_h,
                   json={"name": e2e_user.get("name") or "e2e", "role": INUSE_ROLE}, timeout=30)
            r2 = rq.delete(f"{API_BASE}/api/roles/{rid}", headers=admin_h, timeout=30)
            assert r2.status_code == 400, f"被引用角色删除应 400，实际 {r2.status_code}"
        finally:
            # 恢复 e2e 为 USER 后该角色即可删除（验证保护解除）
            users = data_of(rq.get(f"{API_BASE}/api/users", headers=admin_h, params={"size": 100}, timeout=30))["items"]
            e2e_user = next(u for u in users if u["username"] == "e2e")
            rq.put(f"{API_BASE}/api/users/{e2e_user['id']}", headers=admin_h,
                   json={"name": e2e_user.get("name") or "e2e", "role": "USER"}, timeout=30)
            rdel = rq.delete(f"{API_BASE}/api/roles/{rid}", headers=admin_h, timeout=30)
            assert rdel.status_code == 200, "引用解除后应可删除"

    def test_admin_role_permission_lock(self, admin_h):
        """ADMIN 系统角色权限锁定：updatePermissions/rename/delete 都 403。"""
        roles = data_of(rq.get(f"{API_BASE}/api/roles", headers=admin_h, timeout=30))["items"]
        admin_role = next(r for r in roles if r["name"] == "ADMIN")
        r1 = rq.put(f"{API_BASE}/api/roles/{admin_role['id']}/permissions", headers=admin_h,
                    json={"permissionCodes": ["DASHBOARD_VIEW"]}, timeout=30)
        assert r1.status_code == 403, f"ADMIN 权限修改应 403，实际 {r1.status_code}"
        r2 = rq.put(f"{API_BASE}/api/roles/{admin_role['id']}", headers=admin_h, json={"name": "HACKED"}, timeout=30)
        assert r2.status_code == 403, f"ADMIN 重命名应 403，实际 {r2.status_code}"
        r3 = rq.delete(f"{API_BASE}/api/roles/{admin_role['id']}", headers=admin_h, timeout=30)
        assert r3.status_code == 403, f"ADMIN 删除应 403，实际 {r3.status_code}"
        # 锁后 ADMIN 权限未被破坏（与列表口径一致：20 个节点）
        roles_after = data_of(rq.get(f"{API_BASE}/api/roles", headers=admin_h, timeout=30))["items"]
        admin_after = next(r for r in roles_after if r["name"] == "ADMIN")
        assert len(admin_after["permissionCodes"]) == 20

    def test_user_role_change_takes_effect(self, admin_h):
        """管理员改用户角色 → 落库生效（e2e: USER → 新角色 → USER）。"""
        r = rq.post(f"{API_BASE}/api/roles", headers=admin_h,
                    json={"name": TEMP_ROLE, "permissionCodes": ["server:detail"]}, timeout=30)
        rid = data_of(r)["id"]
        try:
            users = data_of(rq.get(f"{API_BASE}/api/users", headers=admin_h, params={"size": 100}, timeout=30))["items"]
            e2e_user = next(u for u in users if u["username"] == "e2e")
            upd = rq.put(f"{API_BASE}/api/users/{e2e_user['id']}", headers=admin_h,
                         json={"name": e2e_user.get("name") or "e2e", "role": TEMP_ROLE}, timeout=30)
            assert upd.status_code == 200, upd.text[:200]
            me = data_of(rq.get(f"{API_BASE}/api/auth/me", headers=_login("e2e", "changeme123"), timeout=30))
            assert me["role"] == TEMP_ROLE, f"角色应已切换，实际 {me['role']}"
        finally:
            users = data_of(rq.get(f"{API_BASE}/api/users", headers=admin_h, params={"size": 100}, timeout=30))["items"]
            e2e_user = next(u for u in users if u["username"] == "e2e")
            rq.put(f"{API_BASE}/api/users/{e2e_user['id']}", headers=admin_h,
                   json={"name": e2e_user.get("name") or "e2e", "role": "USER"}, timeout=30)
            rq.delete(f"{API_BASE}/api/roles/{rid}", headers=admin_h, timeout=30)
