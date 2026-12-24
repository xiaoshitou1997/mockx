# -*- coding: utf-8 -*-
"""收尾 batch4：E5 剩余操作符 / G6 删工作区级联 / K7 实例化端口行为 /
J3 审计筛选 / I8 删服务器后日志快照 / Q5 附件类型与大小边界。"""
import random
import string
import time

import pytest
import requests as rq

from conftest import WIRE_HOST, API_BASE, data_of

PREFIX = "E2E-"


def rand(n=6):
    return "".join(random.choices(string.ascii_lowercase + string.digits, k=n))


def make_server(api, name, port):
    return api.ok(api.req("POST", "/api/servers", json={
        "name": name, "protocol": "HTTP",
        "host": "0.0.0.0", "port": port, "tlsEnabled": False}))


def drop_server(api, sid):
    try:
        api.req("POST", f"/api/servers/{sid}/stop")
    except Exception:
        pass
    api.req("DELETE", f"/api/servers/{sid}")


class TestRemainingConditionOperators:
    """E5 收尾：lessThan / doesNotMatch / equalToIgnoringCase / jsonPath。"""

    def test_operators(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}ops2-{free_port}", free_port)
        ep = e2e_api.ok(e2e_api.req(
            "POST", f"/api/servers/{sv['id']}/endpoints",
            json={"name": "o", "route": {"method": "POST", "path": "/o"}}))
        conds = [
            ({"body": {"age": {"lessThan": 18}}}, {"hit": "lt"}),
            ({"body": {"code": {"doesNotMatch": "^[A-Z]{2}\\d+$"}}}, {"hit": "nomatch"}),
            ({"body": {"city": {"equalToIgnoringCase": "SHANGHAI"}}}, {"hit": "case"}),
            ({"body": {"jsonPath": "$.items[0].sku", "equalTo": "A-1"}}, {"hit": "jsonpath"}),
            (None, {"hit": "default"}),
        ]
        for i, (cond, payload) in enumerate(conds):
            e2e_api.ok(e2e_api.req(
                "POST", f"/api/endpoints/{ep['id']}/scenes",
                json={"name": f"s{i}", "condition": cond, "priority": 100 - i,
                      "responsePayload": {"status_code": 200, "body": payload}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        url = f"http://{WIRE_HOST}:{free_port}/o"
        try:
            assert rq.post(url, json={"age": 9, "code": "AB12", "city": "x", "items": []},
                           timeout=10).json() == {"hit": "lt"}
            # code="AB12" 匹配 doesNotMatch 的模式 → nomatch 落空，走到后续条件
            assert rq.post(url, json={"age": 30, "code": "low", "city": "x", "items": []},
                           timeout=10).json() == {"hit": "nomatch"}
            assert rq.post(url, json={"age": 30, "code": "AB12", "city": "shanghai", "items": []},
                           timeout=10).json() == {"hit": "case"}
            assert rq.post(url, json={"age": 30, "code": "AB12", "city": "x",
                                      "items": [{"sku": "A-1"}]},
                           timeout=10).json() == {"hit": "jsonpath"}
            assert rq.post(url, json={"age": 30, "code": "AB12", "city": "x", "items": []},
                           timeout=10).json() == {"hit": "default"}
        finally:
            drop_server(e2e_api, sv["id"])


class TestWorkspaceDeletionCascade:
    """G6：删除含运行中服务器的工作区 → 级联停机、端口释放、成员清空。"""

    def test_delete_workspace_with_running_server(self, admin_api, free_port):
        uname = f"g6_{rand()}"
        admin_api.ok(admin_api.req("POST", "/admin-api/users", json={
            "username": uname, "password": "Passw0rd!", "name": "g6"}))
        from conftest import e2e_token_for
        tok = e2e_token_for(uname)
        ws = admin_api.ok(admin_api.req("POST", "/api/workspaces", token=tok,
                                        json={"name": "g6ws"}))
        h = {"Authorization": f"Bearer {tok}", "Content-Type": "application/json",
             "X-Workspace-Id": str(ws["id"])}
        sv = data_of(rq.post(f"{API_BASE}/api/servers", headers=h, json={
            "name": f"{PREFIX}g6", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}, timeout=60))
        rq.post(f"{API_BASE}/api/servers/{sv['id']}/start", headers=h, timeout=60)
        deadline = time.time() + 15
        while time.time() < deadline:
            st = data_of(rq.get(f"{API_BASE}/api/servers/{sv['id']}", headers=h, timeout=30))["status"]
            if st == "RUNNING":
                break
            time.sleep(0.5)
        assert st == "RUNNING"
        try:
            d = rq.delete(f"{API_BASE}/api/workspaces/{ws['id']}", headers=h, timeout=60)
            assert d.status_code == 200
            time.sleep(1.5)
            from conftest import port_listening
            # 远端栈发布段端口被 docker-proxy 常驻监听：以「服务器随工作区级联删除」为释放判据；
            # 本地栈仍可直接查端口
            from conftest import WIRE_HOST, port_listening
            if WIRE_HOST in ("127.0.0.1", "localhost"):
                assert not port_listening(free_port), "workspace delete must release port"
            else:
                gone = rq.get(f"{API_BASE}/api/servers/{sv['id']}", headers=h, timeout=30)
                assert gone.status_code in (403, 404) or gone.json().get("code") != 100000, "server must be cascade-deleted with workspace"
            w2 = data_of(rq.get(f"{API_BASE}/api/workspaces",
                        headers={"Authorization": f"Bearer {tok}"}, timeout=30))
            assert not any(x["id"] == ws["id"] for x in (w2.get("items") or [])), "workspace 应已删除"
        finally:
            uid = next(u["id"] for u in admin_api.ok(
                admin_api.req("GET", "/admin-api/users/page", params={"pageSize": 100}))["items"]
                if u["username"] == uname)
            admin_api.req("PUT", f"/admin-api/users/{uid}/disable")


class TestTemplateInstantiateEdgeCases:
    """K7：缺 workspaceId → 400；端口被占 → 自动改用可用端口。"""

    def test_missing_workspace_id_rejected(self, e2e_api):
        lst = e2e_api.ok(e2e_api.req("GET", "/api/templates", params={"scope": "SYSTEM", "pageSize": 100}))
        items = lst.get("items") if isinstance(lst, dict) else lst
        r = e2e_api.req("POST", f"/api/templates/{items[0]['id']}/instantiate", json={"name": "x"})
        assert r.status_code == 400
        # workspaceId 属入口必填字段：Bean Validation 统一映射 COMMON_PARAM_INVALID
        assert r.json()["code"] == 100002

    def test_occupied_port_falls_back_to_free(self, e2e_api, free_port):
        blocker = make_server(e2e_api, f"{PREFIX}k7blk-{free_port}", free_port)
        try:
            lst = e2e_api.ok(e2e_api.req("GET", "/api/templates", params={"scope": "SYSTEM", "pageSize": 100}))
            items = lst.get("items") if isinstance(lst, dict) else lst
            d = e2e_api.ok(e2e_api.req(
                "POST", f"/api/templates/{items[0]['id']}/instantiate",
                json={"workspaceId": e2e_api.workspace_id,
                      "serverName": f"{PREFIX}k7inst-{free_port}", "port": free_port}))
            sid = d["serverId"]
            got = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sid}"))
            assert got["port"] != free_port, "occupied port hint must be replaced"
            assert got["port"] > 0
            drop_server(e2e_api, sid)
        finally:
            drop_server(e2e_api, blocker["id"])


class TestAuditFilters:
    """J3：审计按资源类型与操作筛选。"""

    def test_filter_by_event(self, e2e_api, free_port):
        """J3：审计按事件筛选（事件目录模型：一个事件=一类可审写操作）。"""
        make_server(e2e_api, f"{PREFIX}aud-{free_port}", free_port)  # 产生 SERVER_CREATE 审计
        d = e2e_api.ok(e2e_api.req("GET", "/api/audit-logs",
            params={"eventKeyword": "SERVER_CREATE", "pageSize": 3}))
        recs = d.get("items") if isinstance(d, dict) else d
        assert recs, "SERVER_CREATE audit records must exist"
        d2 = e2e_api.ok(e2e_api.req("GET", "/api/audit-logs",
            params={"eventKeyword": "SERVER_DELETE", "pageSize": 3}))
        recs2 = d2.get("items") if isinstance(d2, dict) else d2
        assert all(r["event"] == "SERVER_DELETE" for r in (recs2 or []))

    def test_user_face_excludes_governance_events(self, e2e_api, free_port):
        """category 消费链（2026-12-23 用户令）：用户面只下发 BUSINESS——
        治理事件（如 WORKSPACE_TRANSFER）与治理资源族（SETTING/ANNOUNCEMENT 字典）不出现在用户面。"""
        d = e2e_api.ok(e2e_api.req("GET", "/api/audit-logs", params={"pageSize": 50}))
        rows = d.get("items") if isinstance(d, dict) else d
        assert rows, "audit rows must exist"
        for r in rows:
            assert r.get("category") == "BUSINESS", f"user face leaked {r.get('event')} category={r.get('category')}"
            assert r.get("resource"), "resource field must be derived"
        # 字典按面下发：治理专属族不下发
        dd = e2e_api.ok(e2e_api.req("GET", "/api/dicts/audit_resource", params={"scope": "user"}))
        opts = dd.get("options") if isinstance(dd, dict) else dd
        vals = {o["value"] for o in opts}
        assert "SETTING" not in vals and "ANNOUNCEMENT" not in vals, f"governance families leaked: {vals}"
        assert "USER" in vals and "WORKSPACE" in vals, "mixed families must stay"

    def test_audit_detail_payloads_and_redaction(self, e2e_api, free_port):
        """V35：审计详情含请求/响应载荷；敏感字段不落审计（API key 明文只出现一次）。"""
        name = f"{PREFIX}audpay-{free_port}"
        make_server(e2e_api, name, free_port)
        d = e2e_api.ok(e2e_api.req("GET", "/api/audit-logs",
            params={"eventKeyword": "SERVER_CREATE", "pageSize": 1}))
        row = (d.get("items") if isinstance(d, dict) else d)[0]
        det = e2e_api.ok(e2e_api.req("GET", f"/api/audit-logs/{row['id']}"))
        assert det.get("requestPayload"), "request payload must be captured"
        assert det.get("responsePayload"), "response payload must be captured"
        assert name in det["requestPayload"], "server name must appear in request payload"
        # 脱敏：建 key 后审计响应载荷不得含明文 key（掩码 ***）
        kd = e2e_api.ok(e2e_api.req("POST", "/api/api-keys", json={"name": f"{PREFIX}audkey-{free_port}"}))
        key_val = kd.get("key")
        assert key_val, "create response must carry the key once"
        d2 = e2e_api.ok(e2e_api.req("GET", "/api/audit-logs",
            params={"eventKeyword": "API_KEY_CREATE", "pageSize": 1}))
        row2 = (d2.get("items") if isinstance(d2, dict) else d2)[0]
        det2 = e2e_api.ok(e2e_api.req("GET", f"/api/audit-logs/{row2['id']}"))
        assert key_val not in (det2.get("responsePayload") or ""), "plaintext key must not leak into audit"
        assert "***" in (det2.get("responsePayload") or ""), "masked marker expected"


class TestLogSnapshotAfterServerDelete:
    """I8：删除服务器后请求日志保留（serverName 快照）。"""

    def test_logs_survive_server_deletion(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}logsnap-{free_port}", free_port)
        ep = e2e_api.ok(e2e_api.req(
            "POST", f"/api/servers/{sv['id']}/endpoints",
            json={"name": "s", "route": {"method": "GET", "path": "/s"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "d", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {}}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        rq.get(f"http://{WIRE_HOST}:{free_port}/s", timeout=10)
        log = None
        for _ in range(20):
            time.sleep(0.5)
            d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/requests"))
            recs = d.get("items") or []
            if recs:
                log = recs[0]
                break
        assert log, "log must exist before deletion"
        drop_server(e2e_api, sv["id"])
        # 跨服务器日志列表仍可查到该记录（serverName 快照）
        d2 = e2e_api.ok(e2e_api.req("GET", "/api/request-logs",
                                    params={"traceId": log["traceId"], "pageSize": 5}))
        recs = d2["items"]
        assert recs and recs[0]["serverName"], "snapshot must keep server name"


class TestAttachmentEdgeCases:
    """Q5：附件类型边界（支持 text/image/pdf，拒绝其他二进制）。"""

    def test_unsupported_binary_rejected(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}attbin-{free_port}", free_port)
        r = e2e_api.req("POST", f"/api/servers/{sv['id']}/attachments/upload",
                        files={"file": ("x.exe", b"MZ\x90\x00", "application/x-msdownload")})
        assert r.status_code == 400
        assert r.json()["code"] == 107006

    def test_png_image_accepted(self, e2e_api, free_port):
        # 1x1 PNG（最小合法头）
        png = bytes.fromhex("89504e470d0a1a0a0000000d4948445200000001000000010806000000"
                            "1f15c4890000000d49444154789c626001000000ffff030000060005"
                            "57bfabd40000000049454e44ae426082")
        sv = make_server(e2e_api, f"{PREFIX}attpng-{free_port}", free_port)
        att = e2e_api.ok(e2e_api.req(
            "POST", f"/api/servers/{sv['id']}/attachments/upload",
            files={"file": ("p.png", png, "image/png")}))
        # 回执只带 id（批 4 平铺载体）：图片字节可原样下载即闭环
        assert att["id"]
        dl = e2e_api.req("GET", f"/api/attachments/{att['id']}/content")
        assert dl.status_code == 200 and dl.content == png
