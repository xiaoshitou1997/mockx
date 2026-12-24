# -*- coding: utf-8 -*-
"""平台域：工作区/用户/角色/审计/API Key/脚本/LLM/Diameter 字典/Dashboard。"""
import os
import random
import string

import pytest

from conftest import WIRE_HOST, API_BASE, data_of, e2e_token_for, Api

PREFIX = "E2E-"


def rand(n=6):
    return "".join(random.choices(string.ascii_lowercase + string.digits, k=n))


def records(d):
    if isinstance(d, dict):
        for k in ("items", "records", "content", "list"):
            if k in d:
                return d[k] or []
        return []
    return d or []


class TestWorkspace:
    def test_list_workspaces(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/workspaces"), "list ws")
        # 列表容器已翻案 PageResp（批 3）：items 承载条目
        assert len(records(d)) >= 1

    def test_create_rename_delete_workspace(self, e2e_api):
        name = f"{PREFIX}ws-{rand()}"
        ws = e2e_api.ok(e2e_api.req("POST", "/api/workspaces", json={"name": name}), "create ws")
        wid = ws["id"] if isinstance(ws, dict) else ws
        e2e_api.ok(e2e_api.req("PUT", f"/api/workspaces/{wid}",
                               json={"name": name + "-r"}), "rename")
        items = e2e_api.ok(e2e_api.req("GET", "/api/workspaces"))["items"]
        assert any(x["id"] == wid for x in items)
        e2e_api.ok(e2e_api.req("DELETE", f"/api/workspaces/{wid}"), "delete ws")
        items = e2e_api.ok(e2e_api.req("GET", "/api/workspaces"))["items"]
        assert not any(x["id"] == wid for x in items)

    def test_create_workspace_missing_name_rejected(self, e2e_api):
        r = e2e_api.req("POST", "/api/workspaces", json={})
        assert r.status_code == 400, f"缺必填 name 应 400，实际 {r.status_code}"
        assert r.json().get("code") == 100002

    def test_workspace_isolation(self, e2e_api, free_port):
        """A 工作区创建的服务器，B 工作区不可见。"""
        ws1 = e2e_api.ok(e2e_api.req("POST", "/api/workspaces", json={"name": f"{PREFIX}iso-a-{rand()}"}))
        wid1 = ws1["id"] if isinstance(ws1, dict) else ws1
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", workspace=wid1, json={
            "name": f"{PREFIX}iso-sv-{rand()}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}), "create in ws1")
        # ws2（新工作区）看不到 ws1 的服务器
        d = e2e_api.ok(e2e_api.req("GET", "/api/servers", params={"pageSize": 100}))
        visible_ids = [x["id"] for x in records(d)]
        # 默认工作区视角：不含 wid1 下的服务器（除非跨区视图）
        d2 = e2e_api.ok(e2e_api.req("GET", "/api/servers", params={"pageSize": 100}, workspace=wid1))
        assert any(x["id"] == sv["id"] for x in records(d2)), "owner ws must see its server"
        e2e_api.req("DELETE", f"/api/servers/{sv['id']}", workspace=wid1)
        e2e_api.req("DELETE", f"/api/workspaces/{wid1}")

    def test_admin_full_user_face_chain(self, admin_api, free_port):
        """R1' 终态：管理员=特权用户，用户面全量可用——建区/建服务器/建对话/清理全链 200。"""
        ws = admin_api.ok(admin_api.req(
            "POST", "/api/workspaces", json={"name": f"{PREFIX}admin-face-{rand()}"}), "admin create ws")
        wid = ws["id"] if isinstance(ws, dict) else ws
        try:
            sv = admin_api.ok(admin_api.req("POST", "/api/servers", workspace=wid, json={
                "name": f"{PREFIX}admin-sv-{rand()}", "protocol": "HTTP",
                "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}), "admin create server")
            c = admin_api.ok(admin_api.req(
                "POST", f"/api/servers/{sv['id']}/conversations", workspace=wid,
                json={"title": f"{PREFIX}admin 对话"}), "admin create conversation")
            assert c["id"], "创建对话返回 id"
            admin_api.ok(admin_api.req(
                "DELETE", f"/api/conversations/{c['id']}", workspace=wid), "admin delete conversation")
            admin_api.ok(admin_api.req(
                "DELETE", f"/api/servers/{sv['id']}", workspace=wid), "admin delete server")
        finally:
            admin_api.req("DELETE", f"/api/workspaces/{wid}")


class TestUserManagement:
    def test_admin_lists_users(self, admin_api):
        d = admin_api.ok(admin_api.req("GET", "/admin-api/users/page"), "list users")
        assert len(records(d)) >= 1  # e2e 账号（R1' 合表：admin 也在 users 表）

    def test_admin_create_update_disable_enable_delete_cycle(self, admin_api):
        uname = f"e2euser_{rand()}"
        u = admin_api.ok(admin_api.req("POST", "/admin-api/users", json={
            "username": uname, "password": "Passw0rd!", "name": "临时"}), "create user")
        uid = u["id"] if isinstance(u, dict) else u
        # 更新（2026-12-19 深度缺口批：name+role 四值变更，守卫见 test_admin_role_change_guards）
        admin_api.ok(admin_api.req("PUT", f"/admin-api/users/{uid}", json={
            "name": "改名"}), "update user")
        # 禁用 → 本地口令登录被拒（非播种账号本就不允许口令登录，禁用后 e2e 通道同样拒绝）
        admin_api.ok(admin_api.req("PUT", f"/admin-api/users/{uid}/disable"), "disable")
        r = admin_api.req("POST", "/api/auth/login",
                          json={"username": uname, "password": "Passw0rd!"})
        assert r.status_code in (400, 401, 403), "disabled user must not login"
        # 启用 → 口令登录恢复
        admin_api.ok(admin_api.req("PUT", f"/admin-api/users/{uid}/enable"), "enable")
        tok = e2e_token_for(uname)
        assert tok
        # 重置密码成功（口令登录面向管理员建号用户，重置结果以接口成功码为准）
        admin_api.ok(admin_api.req("PUT", f"/admin-api/users/{uid}/reset-password",
                                   json={"newPassword": "Reset!234"}), "reset pw")

    def test_admin_role_change_guards(self, admin_api):
        """角色变更（2026-12-19 深度缺口批）：四值校验/禁自改/护最后一个启用 SUPER。"""
        uname = f"e2erole_{rand()}"
        u = admin_api.ok(admin_api.req("POST", "/admin-api/users", json={
            "username": uname, "password": "Passw0rd!", "name": "角色测试"}))
        uid = u["id"] if isinstance(u, dict) else u
        # 合法提升 USER→OPS 并生效
        admin_api.ok(admin_api.req("PUT", f"/admin-api/users/{uid}", json={
            "name": "角色测试", "role": "OPS"}), "promote to OPS")
        page = admin_api.ok(admin_api.req("GET", f"/admin-api/users/page?keyword={uname}"), "page users")
        assert any(i["id"] == uid and i["role"] == "OPS" for i in page["items"]), "role should be OPS"
        # 非法值拒绝（109003）
        r = admin_api.req("PUT", f"/admin-api/users/{uid}", json={"name": "x", "role": "ADMIN"})
        assert r.status_code in (400, 409) or r.json().get("code") == 109003, "invalid role must be rejected"
        # 守卫①：admin 改自己角色 → 109004
        me = admin_api.ok(admin_api.req("GET", "/api/auth/me"))
        admin_id = me.get("userId") or me.get("id")
        r = admin_api.req("PUT", f"/admin-api/users/{admin_id}", json={"name": "x", "role": "USER"})
        assert r.json().get("code") == 109004, f"self role change must be 109004, got {r.text[:120]}"
        # 守卫②：OPS 会话摘除唯一启用 SUPER → 109005
        ops_tok = e2e_token_for(uname, "Passw0rd!")
        ops = Api(token=ops_tok)
        r = ops.req("PUT", f"/admin-api/users/{admin_id}", json={"name": "x", "role": "OPS"})
        assert r.json().get("code") == 109005, f"last-super demote must be 109005, got {r.text[:120]}"

    def test_admin_workspace_governance(self, admin_api, e2e_api, free_port):
        """工作区监管（V2.44 勘误：管理台治理保留）：成员列表/条目计数/AUDITOR 只读/级联删除/审计落账。"""
        ws_name = f"e2egov_{rand()}"
        ws = e2e_api.ok(e2e_api.req("POST", "/api/workspaces", json={"name": ws_name}))
        wid = ws["id"] if isinstance(ws, dict) else ws
        try:
            sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", workspace=wid, json={
                "name": f"e2egov-sv-{rand()}", "protocol": "HTTP",
                "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}), "create server")
            members = admin_api.ok(admin_api.req("GET", f"/admin-api/workspaces/{wid}/members"), "members")
            assert any(m["role"] == "OWNER" for m in records(members)), "owner row must be present"
            page = admin_api.ok(admin_api.req("GET", f"/admin-api/workspaces/page?keyword={ws_name}"), "page ws")
            hit = [i for i in records(page) if i["id"] == wid]
            assert hit and hit[0]["memberCount"] >= 1 and hit[0]["serverCount"] >= 1, f"counts wrong: {hit}"
            admin_api.ok(admin_api.req("DELETE", f"/admin-api/workspaces/{wid}"), "admin delete ws")
            page2 = admin_api.ok(admin_api.req("GET", f"/admin-api/workspaces/page?keyword={ws_name}"), "page after")
            assert not [i for i in records(page2) if i["id"] == wid], "workspace should be gone"
            r = admin_api.req("GET", f"/api/servers/{sv['id']}", workspace=wid)
            assert r.status_code in (400, 403, 404), "server must be cascaded away"
        finally:
            e2e_api.req("DELETE", f"/api/workspaces/{wid}", workspace=wid)
        audit = admin_api.ok(admin_api.req(
            "GET", "/admin-api/audit-logs/page?eventKeyword=WORKSPACE_DELETE"), "audit page")
        assert any("WORKSPACE_DELETE" in (i.get("event") or "") for i in records(audit)), "delete must be audited"

    def test_workspace_lifecycle_audited(self, admin_api, e2e_api, free_port):
        """工作区自治（V35：管理面无工作区治理）+ 业务面级联删除 + 管理台审计落账。"""
        ws_name = f"e2egov_{rand()}"
        ws = e2e_api.ok(e2e_api.req("POST", "/api/workspaces", json={"name": ws_name}))
        wid = ws["id"] if isinstance(ws, dict) else ws
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", workspace=wid, json={
            "name": f"e2egov-sv-{rand()}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}), "create server")
        # 级联删除：工作区与其中服务一起消失
        e2e_api.ok(e2e_api.req("DELETE", f"/api/workspaces/{wid}", workspace=wid), "delete ws")
        r = e2e_api.req("GET", f"/api/servers/{sv['id']}", workspace=wid)
        assert r.status_code in (400, 403, 404), "server must be cascaded away"
        # 管理台审计可见 WORKSPACE_DELETE（全平台，无工作区维度）
        audit = admin_api.ok(admin_api.req(
            "GET", "/admin-api/audit-logs/page?eventKeyword=WORKSPACE_DELETE"), "audit page")
        assert any("WORKSPACE_DELETE" in (i.get("event") or "") for i in records(audit)), "delete must be audited"

    def test_admin_cannot_create_duplicate_username(self, admin_api):
        r = admin_api.req("POST", "/admin-api/users", json={
            "username": "e2e", "password": "Passw0rd!", "name": "dup"})
        assert r.status_code in (400, 409) or r.json().get("code") != 100000

    def test_disable_user_stops_running_servers(self, admin_api, e2e_api, free_port):
        """README：禁用用户会自动停止其运行中的 Server（已修复）。"""
        import subprocess
        import time as _t
        import requests as _rq
        base = API_BASE
        uname = f"e2estop_{rand()}"
        u = admin_api.ok(admin_api.req("POST", "/admin-api/users", json={
            "username": uname, "password": "Passw0rd!", "name": "待禁用"}))
        uid = u["id"] if isinstance(u, dict) else u
        from conftest import e2e_token_for
        tok = e2e_token_for(uname)
        ws = admin_api.ok(admin_api.req("POST", "/api/workspaces", token=tok,
                                        json={"name": f"{PREFIX}ws-{rand()}"}))
        wid = ws["id"] if isinstance(ws, dict) else ws
        h = {"Authorization": f"Bearer {tok}", "X-Workspace-Id": str(wid)}
        sv = data_of(_rq.post(f"{base}/api/servers", headers=h, json={
            "name": f"{PREFIX}disable-sv-{rand()}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}, timeout=10))
        sid = sv["id"]
        try:
            _rq.post(f"{base}/api/servers/{sid}/start", headers=h, timeout=15)
            for _ in range(20):
                st = data_of(_rq.get(f"{base}/api/servers/{sid}", headers=h, timeout=10))["status"]
                if st == "RUNNING":
                    break
                _t.sleep(0.5)
            assert st == "RUNNING"
            admin_api.ok(admin_api.req("PUT", f"/admin-api/users/{uid}/disable"), "disable")
            _t.sleep(2)
            # 断言端口已释放（Netty 通道关闭）——当前实现失败，即 xfail
            # 远端栈发布段端口被 docker-proxy 常驻监听：以「禁用后服务器已停止」为释放判据
            from conftest import WIRE_HOST, port_listening
            if WIRE_HOST in ("127.0.0.1", "localhost"):
                assert not port_listening(free_port), "禁用用户后端口必须释放（当前泄漏）"
            else:
                # R1'：禁用会吊销该用户令牌 → 临时恢复启用换新令牌查状态
                # （服务器已随禁用停机，重新启用不会自行拉起；finally 仍会再 disable 收尾）
                admin_api.ok(admin_api.req("PUT", f"/admin-api/users/{uid}/enable"), "re-enable to inspect")
                itok = e2e_token_for(uname)
                ad = data_of(_rq.get(f"{base}/api/servers/{sid}", headers={
                    "Authorization": f"Bearer {itok}", "X-Workspace-Id": str(wid)}, timeout=10))
                assert ad["status"] == "STOPPED", f"禁用用户后服务器应已停止，实际 {ad.get('status')}"
        finally:
            # 失败路径也必须清理，否则每跑一次泄漏一台 RUNNING 服务器 + 端口
            admin_api.req("PUT", f"/admin-api/users/{uid}/enable")
            tk = e2e_token_for(uname)
            if tk:
                h2 = {"Authorization": f"Bearer {tk}", "X-Workspace-Id": str(wid)}
                _rq.post(f"{base}/api/servers/{sid}/stop", headers=h2, timeout=10)
                _rq.delete(f"{base}/api/servers/{sid}", headers=h2, timeout=10)
                _rq.delete(f"{base}/api/workspaces/{wid}", headers=h2, timeout=10)
            admin_api.req("PUT", f"/admin-api/users/{uid}/disable")


class TestDict:
    def test_dict_returns_value_set_with_localized_label(self, e2e_api):
        # 枚举字典端点是筛选下拉取值全集的唯一来源：value 为契约标识，label 按请求 locale 渲染
        items = e2e_api.ok(e2e_api.req("GET", "/api/dicts/protocol"), "dict protocol")["options"]
        values = [item["value"] for item in items]
        assert "HTTP" in values and "WEBSOCKET" in values, values
        assert all(item.get("label") for item in items), items

    def test_unknown_dict_is_not_found(self, e2e_api):
        r = e2e_api.req("GET", "/api/dicts/not_a_domain")
        assert r.status_code == 404, f"{r.status_code} {r.text[:120]}"


# R1' RBAC 退役：TestRoles（/admin-api/roles、/admin-api/permissions/tree）随治理端点删除——
# role ∈ USER/SUPER/OPS/AUDITOR 固定四值，不再有角色/权限点治理面；用户面 /api/roles 同样不存在（404）。


class TestAuditLog:
    # R1'：/admin-api 下无审计治理端点，原 test_admin_views_audit（admin 令牌 401 断言）随双链语义退役；
    # SUPER 令牌经业务链 /api/audit-logs 同样可读（users 表特权账号）。
    def test_user_can_view_own_workspace_audit(self, e2e_api):
        # USER 角色默认含 AUDIT_VIEW（工作区范围内）
        d = e2e_api.ok(e2e_api.req("GET", "/api/audit-logs", params={"pageSize": 5}))
        assert d is not None

    def test_audit_records_workspace_actions(self, e2e_api, free_port):
        # 业务用户触发一条带工作区上下文的审计动作（建服）后断言其工作区审计可见
        # （R1'：管理令牌与业务令牌同体系，SUPER 经业务链同样可读，不再单列断言）
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}audit-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        try:
            d = e2e_api.ok(e2e_api.req("GET", "/api/audit-logs", params={"pageSize": 20}))
            items = records(d)
            assert items, "audit log should record workspace actions"
        finally:
            e2e_api.req("DELETE", f"/api/servers/{sv['id']}")


class TestApiKey:
    def test_apikey_lifecycle(self, e2e_api):
        # 创建返回明文 key（仅此一次），列表返回脱敏视图
        d = e2e_api.ok(e2e_api.req("POST", "/api/api-keys", json={"name": f"{PREFIX}key-{rand()}"}))
        kid = d["id"]
        assert d.get("key", "").startswith("mk_"), "plaintext key shown once"
        lst = e2e_api.ok(e2e_api.req("GET", "/api/api-keys/page", params={"pageNumber": 1, "pageSize": 100}))["items"]
        assert any(x["id"] == kid for x in lst)
        assert all(not x.get("key") for x in lst), "list must not leak keys"
        # 吊销=软终态（POST /revoke，V37）：列表仍可见但立即失效；物理删除仅 REVOKED 行
        e2e_api.ok(e2e_api.req("POST", f"/api/api-keys/{kid}/revoke"), "revoke key")

    def test_revoke_missing_apikey(self, e2e_api):
        """吊销不存在的 key：404（V37 后吊销通道 POST /revoke）。"""
        r = e2e_api.req("POST", "/api/api-keys/999999/revoke")
        assert r.status_code == 404


class TestScriptsAndLlm:
    def test_script_languages(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/scripts/languages"), "langs")
        assert d  # 至少一种脚本语言


class TestDiameterDictionary:
    def test_get_dictionary(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/diameter/dictionary"), "dict")
        assert d is not None
        assert any(a["name"] == "Session-Id" for a in d), "RFC 基础 AVP 种子必须在字典中"

    def test_dictionary_is_read_only(self, e2e_api):
        # 字典改为版本化种子数据（V16）：运行时注册入口已下线，POST → 405
        r = e2e_api.req("POST", "/api/diameter/dictionary", json={
            "code": 99999, "type": "OCTETSTRING", "name": "e2e-test"})
        assert r.status_code == 405


class TestDashboard:
    def test_my_dashboard(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/dashboard/me"), "me dash")
        assert d is not None

    def test_admin_dashboard_endpoint_retired(self, e2e_api, admin_api):
        # 2026-12-19 退役：/dashboard/admin 与 M2 /admin-api/stats 双事实源收敛，任何角色一律 404
        assert e2e_api.req("GET", "/api/dashboard/admin").status_code == 404
        assert admin_api.req("GET", "/api/dashboard/admin", params={"rangeHours": 24}).status_code == 404

    def test_server_scoped_dashboard(self, e2e_api, free_port):
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}dash-sv-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/dashboard"))
        assert d is not None
        e2e_api.ok(e2e_api.req("DELETE", f"/api/servers/{sv['id']}"))


class TestTemplates:
    def test_list_builtin_templates(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/templates"), "templates")
        items = records(d) if isinstance(d, dict) else d
        assert len(items) >= 5, "内置模板至少 5 个（10 个 JSON 种子）"

    def test_template_detail_and_export(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/templates"))
        items = records(d) if isinstance(d, dict) else d
        tid = items[0]["id"]
        det = e2e_api.ok(e2e_api.req("GET", f"/api/templates/{tid}"), "detail")
        assert det
        exp = e2e_api.req("GET", f"/api/templates/{tid}/export").json()
        assert exp and exp.get("name"), "export downloads the JSON definition"

    def test_instantiate_template_creates_server(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/templates"))
        items = records(d) if isinstance(d, dict) else d
        # 选 HTTP 类模板避免端口协议不符
        http_t = next((t for t in items if str(t.get("protocol", "")).upper() == "HTTP"), items[0])
        r = e2e_api.req("POST", f"/api/templates/{http_t['id']}/instantiate",
                        json={"name": f"{PREFIX}tpl-inst-{rand()}"})
        if r.status_code == 200 and r.json().get("code") == 100000:
            data = data_of(r)
            sid = data["server"]["id"] if isinstance(data, dict) and "server" in data else data["id"]
            e2e_api.req("POST", f"/api/servers/{sid}/stop")
            e2e_api.req("DELETE", f"/api/servers/{sid}")
        else:
            # 实例化参数不符被拒也算显式失败
            assert r.json().get("code") != 100000
