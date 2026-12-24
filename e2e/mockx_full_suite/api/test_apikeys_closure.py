# -*- coding: utf-8 -*-
"""API Key 闭环重造（APIKEYS-DESIGN.md，V37）+ 模板重命名（T1）。
口径：名称必填；同用户 active 域内唯一（已吊销不占名）；重命名仅 ACTIVE；
吊销=终态（POST /revoke）；物理删除仅 REVOKED（DELETE）；lastUsedAt 鉴权命中即记。
前提：服务部署含 V37 迁移；模板：SYSTEM 内置不可变（TEMPLATE_IMMUTABLE）。"""
import random
import string
import time

import pytest
import requests as rq

from conftest import API_BASE, Api, ensure_user, e2e_token_for, USER_PASS

PREFIX = "E2E-"
AK = "AK-"


def rand(n=6):
    return "".join(random.choices(string.ascii_lowercase + string.digits, k=n))


def make_key(api, name):
    return api.ok(api.req("POST", "/api/api-keys", json={"name": name}))


class TestApiKeyClosure:
    def test_blank_name_rejected(self, e2e_api):
        """名称必填：空名 400 且字段定位 name（@NotBlank，V37 废 default 默认名）。"""
        r = e2e_api.req("POST", "/api/api-keys", json={"name": "   "})
        assert r.status_code == 400, f"blank name 应 400，实际 {r.status_code}"
        body = r.json()
        assert body.get("code") == 100002, f"应走参数校验通道，实际 {body.get('code')}"

    def test_duplicate_name_conflict(self, e2e_api):
        """同用户 active 域内同名：创建撞名 409（code 118003）。"""
        name = f"{AK}dup-{rand()}"
        make_key(e2e_api, name)
        r = e2e_api.req("POST", "/api/api-keys", json={"name": name})
        assert r.status_code == 409, f"同名应 409，实际 {r.status_code}"
        assert r.json().get("code") == 118003

    def test_revoked_frees_name(self, e2e_api):
        """吊销腾名：REVOKED 不占 active 唯一域，同名可重建。"""
        name = f"{AK}free-{rand()}"
        d = make_key(e2e_api, name)
        e2e_api.ok(e2e_api.req("POST", f"/api/api-keys/{d['id']}/revoke"))
        d2 = make_key(e2e_api, name)
        assert d2["id"] != d["id"]

    def test_rename_reflected(self, e2e_api):
        """重命名成功且列表反映（仅 ACTIVE）。"""
        d = make_key(e2e_api, f"{AK}rn-{rand()}")
        new_name = f"{AK}rn2-{rand()}"
        e2e_api.ok(e2e_api.req("PATCH", f"/api/api-keys/{d['id']}", json={"name": new_name}))
        lst = e2e_api.ok(e2e_api.req("GET", "/api/api-keys/page", params={"pageNumber": 1, "pageSize": 100}))["items"]
        row = next(x for x in lst if x["id"] == d["id"])
        assert row["name"] == new_name

    def test_rename_conflict(self, e2e_api):
        """重命名撞已有 active 名：409 118003。"""
        n1, n2 = f"{AK}a-{rand()}", f"{AK}b-{rand()}"
        d1 = make_key(e2e_api, n1)
        d2 = make_key(e2e_api, n2)
        r = e2e_api.req("PATCH", f"/api/api-keys/{d2['id']}", json={"name": n1})
        assert r.status_code == 409 and r.json().get("code") == 118003

    def test_rename_revoked_immutable(self, e2e_api):
        """终态不可变：REVOKED 行重命名 409（code 118004）。"""
        d = make_key(e2e_api, f"{AK}ri-{rand()}")
        e2e_api.ok(e2e_api.req("POST", f"/api/api-keys/{d['id']}/revoke"))
        r = e2e_api.req("PATCH", f"/api/api-keys/{d['id']}", json={"name": f"{AK}x-{rand()}"})
        assert r.status_code == 409 and r.json().get("code") == 118004

    def test_purge_active_rejected(self, e2e_api):
        """ACTIVE 行不可物理删除（防误删，先吊销）：409（code 118005）。"""
        d = make_key(e2e_api, f"{AK}pa-{rand()}")
        r = e2e_api.req("DELETE", f"/api/api-keys/{d['id']}")
        assert r.status_code == 409 and r.json().get("code") == 118005

    def test_purge_after_revoke(self, e2e_api):
        """吊销→物理删除→列表消失。"""
        d = make_key(e2e_api, f"{AK}pg-{rand()}")
        e2e_api.ok(e2e_api.req("POST", f"/api/api-keys/{d['id']}/revoke"))
        e2e_api.ok(e2e_api.req("DELETE", f"/api/api-keys/{d['id']}"))
        lst = e2e_api.ok(e2e_api.req("GET", "/api/api-keys/page", params={"pageNumber": 1, "pageSize": 100}))["items"]
        assert all(x["id"] != d["id"] for x in lst)

    def test_cross_user_forbidden(self, e2e_api, admin_api):
        """跨用户隔离：他人 key 的 rename/revoke/purge 全 403。"""
        other = f"{PREFIX}ako-{rand()}"
        ensure_user(admin_api, other)
        api2 = Api()
        api2.login(other, USER_PASS)
        d = make_key(e2e_api, f"{AK}cu-{rand()}")
        try:
            assert api2.req("PATCH", f"/api/api-keys/{d['id']}", json={"name": f"{AK}h-{rand()}"}).status_code == 403
            assert api2.req("POST", f"/api/api-keys/{d['id']}/revoke").status_code == 403
            assert api2.req("DELETE", f"/api/api-keys/{d['id']}").status_code == 403
        finally:
            e2e_api.ok(e2e_api.req("POST", f"/api/api-keys/{d['id']}/revoke"))

    def test_last_used_tracked(self, e2e_api):
        """lastUsedAt：X-API-Key 鉴权命中后异步落库（60s 节流不影响首次）。"""
        d = make_key(e2e_api, f"{AK}lu-{rand()}")
        h = {"X-API-Key": d["key"], "X-Workspace-Id": str(e2e_api.workspace_id)}
        assert rq.get(f"{API_BASE}/api/servers", headers=h, timeout=10).status_code == 200
        deadline = time.time() + 20
        last = None
        while time.time() < deadline:
            lst = e2e_api.ok(e2e_api.req("GET", "/api/api-keys/page", params={"pageNumber": 1, "pageSize": 100}))["items"]
            last = next((x.get("lastUsedAt") for x in lst if x["id"] == d["id"]), None)
            if last:
                break
            time.sleep(1)
        assert last, "lastUsedAt should be set within 20s of key use"


class TestTemplateRename:
    def _user_template(self, e2e_api, free_port):
        """从服务器沉淀一个 USER 模板（含 1 端点），返回 (模板, 服务器)。"""
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}tr-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        e2e_api.ok(e2e_api.req(
            "POST", f"/api/servers/{sv['id']}/endpoints",
            json={"name": "t", "route": {"method": "GET", "path": "/t"}}))
        tpl = e2e_api.ok(e2e_api.req(
            "POST", f"/api/templates/from-server/{sv['id']}", json={"name": f"{PREFIX}tpl-{rand()}"}))
        return tpl, sv

    def test_rename_user_template(self, e2e_api, free_port):
        """USER 模板重命名成功且列表反映。"""
        tpl, sv = self._user_template(e2e_api, free_port)
        try:
            new_name = f"{PREFIX}tpl2-{rand()}"
            tid = tpl["id"] if isinstance(tpl, dict) and "id" in tpl else tpl.get("templateId") or tpl.get("template", {}).get("id")
            e2e_api.ok(e2e_api.req("PATCH", f"/api/templates/{tid}", json={"name": new_name}))
            page = e2e_api.ok(e2e_api.req("GET", "/api/templates", params={"pageNumber": 1, "pageSize": 100}))
            items = page["items"] if isinstance(page, dict) and "items" in page else page
            assert any(x["name"] == new_name for x in items), "renamed template should appear in list"
        finally:
            try:
                e2e_api.req("DELETE", f"/api/templates/{tid}")
            except Exception:
                pass
            e2e_api.req("DELETE", f"/api/servers/{sv['id']}")

    def test_rename_system_immutable(self, e2e_api):
        """SYSTEM 内置模板不可变：409（code 108004）。"""
        page = e2e_api.ok(e2e_api.req("GET", "/api/templates", params={"pageNumber": 1, "pageSize": 100, "scope": "SYSTEM"}))
        items = page["items"] if isinstance(page, dict) and "items" in page else page
        assert items, "SYSTEM builtin templates must exist"
        sid = items[0]["id"]
        r = e2e_api.req("PATCH", f"/api/templates/{sid}", json={"name": f"{PREFIX}hack-{rand()}"})
        assert r.status_code == 409 and r.json().get("code") == 108004
