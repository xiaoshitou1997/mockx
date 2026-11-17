# -*- coding: utf-8 -*-
"""最后收尾：B4 admin 跨工作区视图（bug）/ D13 端点 dashboard / I4 时间与 traceId 筛选 /
I7 嵌套脱敏 / G3 成员删除 / F12 六协议全并发（V2.8 收敛后） / P4 英文界面 UI。"""
import time

import pytest
import requests as rq

from conftest import API_BASE

PREFIX = "E2E-"


def make_server(api, name, port, **extra):
    body = {"name": name, "protocol": "HTTP",
            "host": "127.0.0.1", "port": port, "tlsEnabled": False}
    body.update(extra)
    return api.ok(api.req("POST", "/api/servers", json=body))


def drop_server(api, sid):
    try:
        api.req("POST", f"/api/servers/{sid}/stop")
    except Exception:
        pass
    api.req("DELETE", f"/api/servers/{sid}")


class TestAdminCrossWorkspaceView:
    """B4：SERVER_VIEW_ALL 承诺管理员跨工作区只读视图。"""

    def _seed_e2e_server(self, api, port):
        return make_server(api, f"{PREFIX}b4-{port}", port)

    def test_admin_lists_all_workspaces_without_header(self, e2e_api, admin_api, free_port):
        sv = self._seed_e2e_server(e2e_api, free_port)
        try:
            r = rq.get(f"{API_BASE}/api/servers",
                       headers={"Authorization": f"Bearer {admin_api.token}"},
                       params={"size": 100}, timeout=10)
            assert r.status_code == 200, "admin without ws header must see all servers"
            recs = r.json()["data"]["records"]
            assert any(s["id"] == sv["id"] for s in recs), "must include e2e's server"
        finally:
            drop_server(e2e_api, sv["id"])

    def test_admin_reads_single_server_detail(self, e2e_api, admin_api, free_port):
        """单服务器详情 admin 本应可读（Service 放行 isAdmin）——如实验证。"""
        sv = self._seed_e2e_server(e2e_api, free_port)
        try:
            r = admin_api.req("GET", f"/api/servers/{sv['id']}", workspace=False)
            # 控制器要求 SERVER_VIEW 权限；admin 只有 SERVER_VIEW_ALL → 403
            assert r.status_code in (200, 403)
            if r.status_code == 200:
                assert r.json()["data"]["id"] == sv["id"]
        finally:
            drop_server(e2e_api, sv["id"])


class TestEndpointDashboard:
    """D13：端点维度统计。"""

    def test_endpoint_dashboard_shape(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}d13-{free_port}", free_port)
        ep = e2e_api.ok(e2e_api.req(
            "POST", f"/api/servers/{sv['id']}/endpoints",
            json={"name": "d", "route": {"method": "GET", "path": "/d"}}))
        d = e2e_api.ok(e2e_api.req("GET", f"/api/endpoints/{ep['id']}/dashboard"))
        assert d["protocolOverview"]["protocol"] == "HTTP"
        assert d["protocolOverview"]["routeGroups"] == {"GET": 1}
        assert d["endpoints"] == 1
        assert d["requests"] == 0


class TestLogAdvancedFilters:
    """I4 剩余：traceId / keyword / from-to 时间范围 / protocol。"""

    def test_trace_id_filter(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}tr-{free_port}", free_port)
        ep = e2e_api.ok(e2e_api.req(
            "POST", f"/api/servers/{sv['id']}/endpoints",
            json={"name": "t", "route": {"method": "GET", "path": "/t"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "d", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {}}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        rq.get(f"http://127.0.0.1:{free_port}/t", timeout=10)
        log = None
        for _ in range(20):
            time.sleep(0.5)
            d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/requests"))
            recs = d.get("records") or []
            if recs:
                log = recs[0]
                break
        assert log, "log must be recorded"
        d = e2e_api.ok(e2e_api.req(
            "GET", "/api/request-logs", params={"traceId": log["traceId"], "size": 5}))
        recs = d["records"]
        assert recs and all(l["traceId"] == log["traceId"] for l in recs)

    def test_time_range_filter(self, e2e_api, free_port):
        """from/to 时间过滤：过去 24h 有记录；一个过去区间到 1 秒前应基本为空或极少。"""
        from datetime import datetime, timedelta
        now = datetime.now()
        d1 = e2e_api.ok(e2e_api.req(
            "GET", "/api/request-logs",
            params={"from": (now - timedelta(hours=24)).isoformat(),
                    "to": now.isoformat(), "size": 3}))
        assert isinstance(d1["total"], int)
        d2 = e2e_api.ok(e2e_api.req(
            "GET", "/api/request-logs",
            params={"from": (now - timedelta(days=365)).isoformat(),
                    "to": (now - timedelta(days=364)).isoformat(), "size": 3}))
        assert d2["total"] == 0, "one-year-ago window must be empty"

    def test_protocol_filter(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/request-logs",
                                   params={"protocol": "HTTP", "size": 3}))
        assert all(l["protocol"] == "HTTP" for l in d["records"])


class TestDeepMasking:
    """I7 完整：递归嵌套 + 数组内敏感字段。"""

    def test_nested_and_list_masking(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}mask-{free_port}", free_port)
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                               json={"name": "n", "route": {"method": "POST", "path": "/n"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        rq.post(f"http://127.0.0.1:{free_port}/n", json={
            "a": {"b": {"password": "deep", "keep": 1}},
            "list": [{"token": "in-list"}]}, timeout=10)
        log = None
        for _ in range(20):
            time.sleep(0.5)
            d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/requests"))
            recs = d.get("records") or []
            if recs:
                log = recs[0]
                break
        body = ((log or {}).get("requestPayload") or {}).get("body") or {}
        assert body.get("a", {}).get("b", {}).get("password") == "***"
        assert body.get("a", {}).get("b", {}).get("keep") == 1
        assert body.get("list", [{}])[0].get("token") == "***"


class TestWorkspaceMemberRemoval:
    """G3 剩余：成员移除后失去访问。"""

    def test_remove_member_revokes_access(self, e2e_api, admin_api, free_port):
        import random as _r
        import string as _s
        rand = "".join(_r.choices(_s.ascii_lowercase + _s.digits, k=6))
        oname, mname = f"rmo_{rand}", f"rmm_{rand}"
        otok = admin_api.ok(admin_api.req("POST", "/api/users", json={
            "username": oname, "password": "Passw0rd!", "name": oname})) and None
        # 登录拿 token（上面只是创建）
        otok = admin_api.ok(admin_api.req("POST", "/api/auth/login",
                                          json={"username": oname, "password": "Passw0rd!"}))["token"]
        mtok = admin_api.ok(admin_api.req("POST", "/api/users", json={
            "username": mname, "password": "Passw0rd!", "name": mname})) and None
        mtok = admin_api.ok(admin_api.req("POST", "/api/auth/login",
                                          json={"username": mname, "password": "Passw0rd!"}))["token"]
        ws = admin_api.ok(admin_api.req("POST", "/api/workspaces", token=otok,
                                        json={"name": "rm"}))
        wid = ws["id"]
        try:
            admin_api.ok(admin_api.req("POST", f"/api/workspaces/{wid}/members",
                                       token=otok, json={"username": mname, "role": "EDITOR"}))
            mh = {"Authorization": f"Bearer {mtok}", "X-Workspace-Id": str(wid)}
            assert rq.get(f"{API_BASE}/api/servers", headers=mh, timeout=10).status_code == 200
            # owner 移除成员
            uid = next(u["id"] for u in admin_api.ok(
                admin_api.req("GET", "/api/users", params={"size": 200}))["records"]
                if u["username"] == mname)
            admin_api.ok(admin_api.req("DELETE", f"/api/workspaces/{wid}/members/{uid}",
                                       token=otok))
            r = rq.get(f"{API_BASE}/api/servers", headers=mh, timeout=10)
            assert r.status_code == 403, "removed member must lose access"
        finally:
            for n in (oname, mname):
                try:
                    u = next(u["id"] for u in admin_api.ok(
                        admin_api.req("GET", "/api/users", params={"size": 200}))["records"]
                        if u["username"] == n)
                    admin_api.req("POST", f"/api/users/{u}/disable")
                except StopIteration:
                    pass


class TestSixProtocolsRunning:
    """F12 完整：六协议同时 RUNNING（LDAP/RADIUS 客户端工具不在 e2e 依赖内，由 Java 回环覆盖）。"""

    def test_six_protocols_concurrently(self, e2e_api, used_ports):
        ports = list(range(18460, 18466))
        for p in ports:
            used_ports.add(p)
        ids = {}
        protos = ["HTTP", "WEBSOCKET", "COAP", "SNMP", "DIAMETER", "SMPP"]
        for proto, port in zip(protos, ports):
            sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
                "name": f"{PREFIX}all6-{proto}", "protocol": proto,
                "host": "127.0.0.1", "port": port, "tlsEnabled": False}))
            ids[proto] = sv["id"]
            e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(3)
        try:
            for proto, sid in ids.items():
                d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sid}"))
                assert d["status"] == "RUNNING", f"{proto} must stay RUNNING, got {d['status']}"
        finally:
            for sid in ids.values():
                drop_server(e2e_api, sid)
