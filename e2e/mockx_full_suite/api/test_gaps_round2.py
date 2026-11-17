# -*- coding: utf-8 -*-
"""第二轮补漏（对照 TEST_CASES.md）：
SRV-04/05 connection/management、EP-04 responseSchema、EDGE-01 畸形 JSON 扫描、
EDGE-04 并发、EDGE-05 注入面、DICT-02 Diameter 自定义 AVP 注册。

前置：后端 (9878) 已启动；本地 infra 可用 MOCKX_DB_* 指向。
"""
import json
import time
from concurrent.futures import ThreadPoolExecutor

import pytest
import requests as rq

from conftest import API_BASE

PREFIX = "E2E-"


def create_server(api, name, protocol, port, **extra):
    body = {"name": name, "protocol": protocol, "host": "127.0.0.1", "port": port, "tlsEnabled": False}
    body.update(extra)
    return api.ok(api.req("POST", "/api/servers", json=body), f"create {name}")


def make_endpoint(api, sid, name, route, **extra):
    body = {"name": name, "route": route}
    body.update(extra)
    return api.ok(api.req("POST", f"/api/servers/{sid}/endpoints", json=body), f"ep {name}")


def make_scene(api, eid, name, condition=None, payload=None, priority=0):
    return api.ok(api.req("POST", f"/api/endpoints/{eid}/scenes", json={
        "name": name, "condition": condition, "priority": priority,
        "responsePayload": payload}), f"scene {name}")


def start_server(api, sid):
    api.ok(api.req("POST", f"/api/servers/{sid}/start"), "start")
    for _ in range(30):
        if api.ok(api.req("GET", f"/api/servers/{sid}")).get("status") == "RUNNING":
            return
        time.sleep(0.5)
    raise AssertionError("server not RUNNING")


def teardown_server(api, sid):
    try:
        api.req("POST", f"/api/servers/{sid}/stop")
    except Exception:
        pass
    try:
        api.req("DELETE", f"/api/servers/{sid}")
    except Exception:
        pass


class TestConnectionManagement:
    """SRV-04/05：旧清单 C8/C9（长期 ❌）。"""

    def test_connection_info_on_running_server(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}conn-{free_port}", "HTTP", free_port)
        try:
            start_server(e2e_api, sv["id"])
            d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/connection"), "connection")
            assert d["protocol"] == "HTTP"
            assert d["port"] == free_port
            assert f":{free_port}/" in d.get("example", ""), f"example: {d}"
        finally:
            teardown_server(e2e_api, sv["id"])

    def test_management_overview_on_running_server(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}mgmt-{free_port}", "HTTP", free_port)
        try:
            start_server(e2e_api, sv["id"])
            d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/management"), "management")
            assert d["server"]["id"] == sv["id"]
            assert d["server"]["status"] == "RUNNING"
            assert "cache" in d and "recentRequests" in d
        finally:
            teardown_server(e2e_api, sv["id"])


class TestResponseSchema:
    """EP-04：responseSchema 在场景保存时校验（SceneService.validateSchemaFields）。
    真实契约：properties 为 [{name, type}] 列表，校验语义=拒绝 schema 之外的未知字段
    （不做值类型校验，SceneService.validateFields:216-229）。"""

    def test_scene_response_unknown_field_rejected(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}rschema-{free_port}", "HTTP", free_port)
        try:
            ep = make_endpoint(
                e2e_api, sv["id"], "health", {"method": "GET", "path": "/health"},
                responseSchema={"body": {"properties": [{"name": "ok", "type": "string"}]}})
            # 响应 body 含 schema 之外的字段 → 400 SCHEMA_VIOLATION
            r = e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
                "name": "bad", "condition": None, "priority": 0,
                "responsePayload": {"status_code": 200, "body": {"ok": "yes", "extra": 1}}})
            assert 400 <= r.status_code < 500, f"should reject unknown field, got {r.status_code} {r.text[:120]}"
            # 仅 schema 内字段 → 通过
            e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
                "name": "good", "condition": None, "priority": 0,
                "responsePayload": {"status_code": 200, "body": {"ok": "yes"}}}), "good scene")
        finally:
            teardown_server(e2e_api, sv["id"])


class TestMalformedInputSweep:
    """EDGE-01：写接口喂畸形 JSON/错误类型字段，应 4xx 且服务存活（不允许 5xx 崩溃）。"""

    WRITE_TARGETS = [
        ("POST", "/api/servers", None),
        ("POST", "/api/workspaces", None),
        ("POST", "/api/templates/import", None),
        ("POST", "/api/diameter/dictionary", None),
        ("POST", "/api/auth/login", False),   # 免登录
        ("POST", "/api/auth/register", False),
    ]

    def test_malformed_json_returns_4xx(self, e2e_api):
        s = e2e_api.s
        base_headers = e2e_api._headers()
        for method, path, need_auth in self.WRITE_TARGETS:
            headers = dict(base_headers) if need_auth is not False else {"Content-Type": "application/json"}
            headers["Content-Type"] = "application/json"
            r = s.request(method, f"{API_BASE}{path}", headers=headers, data="{\"broken\":", timeout=15)
            assert r.status_code < 500, f"{method} {path} malformed JSON -> {r.status_code} {r.text[:120]}"
        # 服务存活
        assert e2e_api.ok(e2e_api.req("GET", "/api/auth/me"), "alive after malformed sweep")

    def test_wrong_type_fields_rejected(self, e2e_api, free_port):
        # port 用字符串数组 → 400；protocol 用数字 → 400；缺 name → 400
        for bad in [{"name": ["x"], "protocol": "HTTP", "host": "127.0.0.1", "port": free_port, "tlsEnabled": False},
                    {"name": "E2E-badtype", "protocol": 123, "host": "127.0.0.1", "port": free_port, "tlsEnabled": False},
                    {"protocol": "HTTP", "port": free_port, "tlsEnabled": False}]:
            r = e2e_api.req("POST", "/api/servers", json=bad)
            assert r.status_code == 400, f"bad payload {bad} -> {r.status_code}"

    def test_boundary_pagination(self, e2e_api):
        for q in ["page=0&size=1", "page=0&size=1000", "page=-1", "page=abc", "size=0"]:
            r = e2e_api.req("GET", f"/api/servers?{q}")
            assert r.status_code < 500, f"query {q} -> {r.status_code} {r.text[:120]}"


class TestConcurrency:
    """EDGE-04：并发建服务器 / 并发启停 / 并发请求打同一 mock。"""

    def test_parallel_server_creation(self, e2e_api, free_port):
        base = free_port // 10 * 10  # 找一段连续空闲端口
        def create(i):
            port = base + 100 + i
            r = e2e_api.req("POST", "/api/servers", json={
                "name": f"{PREFIX}par-{free_port}-{i}", "protocol": "HTTP",
                "host": "127.0.0.1", "port": port, "tlsEnabled": False})
            return r.status_code, (r.json().get("data") or {}).get("id")
        with ThreadPoolExecutor(max_workers=8) as ex:
            results = list(ex.map(create, range(8)))
        ok_ids = []
        for code, sid in results:
            if code == 200:
                ok_ids.append(sid)
            else:
                # 端口池可能撞上已占端口，允许 409 但不允许 5xx
                assert code < 500, f"parallel create -> {code}"
        assert len(ok_ids) >= 6, f"too many failures: {results}"
        for sid in ok_ids:
            teardown_server(e2e_api, sid)

    def test_parallel_start_stop_cycles(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}parss-{free_port}", "HTTP", free_port)
        try:
            def toggle(i):
                r1 = e2e_api.req("POST", f"/api/servers/{sv['id']}/start").status_code
                r2 = e2e_api.req("POST", f"/api/servers/{sv['id']}/stop").status_code
                return r1 < 500 and r2 < 500
            with ThreadPoolExecutor(max_workers=4) as ex:
                oks = list(ex.map(toggle, range(4)))
            assert all(oks), "concurrent start/stop must not 5xx"
            d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}"))
            assert d["status"] in ("STOPPED", "STOPPING")
        finally:
            teardown_server(e2e_api, sv["id"])

    def test_parallel_requests_single_mock(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}parq-{free_port}", "HTTP", free_port)
        try:
            ep = make_endpoint(e2e_api, sv["id"], "hi", {"method": "GET", "path": "/hi"})
            make_scene(e2e_api, ep["id"], "default", None, {"status_code": 200, "body": {"pong": True}})
            start_server(e2e_api, sv["id"])
            time.sleep(0.5)

            def hit(_):
                r = rq.get(f"http://127.0.0.1:{free_port}/hi", timeout=10)
                return r.status_code, r.json()
            with ThreadPoolExecutor(max_workers=10) as ex:
                res = list(ex.map(hit, range(30)))
            assert all(c == 200 and b == {"pong": True} for c, b in res), "all 30 parallel requests must match scene"
        finally:
            teardown_server(e2e_api, sv["id"])


class TestInjectionInputs:
    """EDGE-05：注入类输入应被按字面存储/返回，不触发 5xx 或副作用。"""

    PAYLOADS = [
        "'; DROP TABLE servers;--",
        "<script>alert(1)</script>",
        '{"$gt": ""}',
        "`cat /etc/passwd`",
        "../../etc/passwd",
    ]

    def test_injection_strings_stored_verbatim(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}inj-{free_port}", "HTTP", free_port)
        try:
            for i, p in enumerate(self.PAYLOADS):
                # PUT 为全量更新语义（缺 name → 400 名称不能为空）
                r = e2e_api.req("PUT", f"/api/servers/{sv['id']}",
                                json={"name": sv["name"], "description": p})
                assert r.status_code < 500, f"description={p!r} -> {r.status_code}"
                d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}"))
                assert d["description"] == p, f"payload must be stored verbatim, got {d['description']!r}"
            # 注入字符串作为 scene 条件值
            ep = make_endpoint(e2e_api, sv["id"], "inj", {"method": "POST", "path": "/inj"})
            make_scene(e2e_api, ep["id"], "injscene",
                       {"body": {"token": self.PAYLOADS[0]}}, {"status_code": 200, "body": {"hit": True}})
            start_server(e2e_api, sv["id"])
            time.sleep(0.3)
            r = rq.post(f"http://127.0.0.1:{free_port}/inj", json={"token": self.PAYLOADS[0]}, timeout=10)
            assert r.status_code == 200 and r.json() == {"hit": True}
        finally:
            teardown_server(e2e_api, sv["id"])

    def test_sql_injection_in_list_filter(self, e2e_api):
        for kw in ["'", "OR 1=1--", "1' UNION SELECT"]:
            r = e2e_api.req("GET", f"/api/servers?keyword={rq.utils.quote(kw)}")
            assert r.status_code < 500, f"keyword={kw!r} -> {r.status_code}"


class TestDiameterDictionary:
    """DICT-02：自定义 AVP 注册 + 使用；畸形请求 400（旧清单长期 ❌/🟡）。"""

    def test_register_avp_and_use_in_scene(self, e2e_api, free_port):
        name = f"E2E-AVP-{free_port}"
        r = e2e_api.req("POST", "/api/diameter/dictionary",
                        json={"name": name, "code": 91234, "type": "UTF8STRING", "vendorId": 0})
        e2e_api.ok(r, "register avp")
        # 字典中可见
        d = e2e_api.ok(e2e_api.req("GET", "/api/diameter/dictionary"))
        assert any(a["name"] == name for a in d), f"registered AVP must be listed"
        # 畸形：type 非法 / 缺 code → 400
        r2 = e2e_api.req("POST", "/api/diameter/dictionary", json={"name": "x", "code": 1, "type": "NOT_A_TYPE"})
        assert r2.status_code == 400, f"invalid type -> {r2.status_code}"
        r3 = e2e_api.req("POST", "/api/diameter/dictionary", json={"name": "y", "type": "UTF8STRING"})
        assert r3.status_code == 400, f"missing code -> {r3.status_code}"

    def test_avp_malformed_value_400(self, e2e_api):
        # 已知修复：registerAvp 畸形请求 400 而非 500
        r = e2e_api.req("POST", "/api/diameter/dictionary", json={"code": "not-a-number", "type": "UTF8STRING"})
        assert r.status_code == 400, f"-> {r.status_code} {r.text[:120]}"
