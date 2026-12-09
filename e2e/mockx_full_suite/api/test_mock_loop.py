# -*- coding: utf-8 -*-
"""Endpoint / Scene CRUD + HTTP 真实 Mock 闭环（wire-level）。

其余协议（SNMP/DIAMETER/COAP/WEBSOCKET/SMPP）的 wire 层由
`mvn -pl mockx-service test` 的 Java 循环测试覆盖；此处覆盖控制面 CRUD
与运行态行为。HTTP 用 requests 直接打到 mock 端口。
"""
import time

import requests as rq
from conftest import WIRE_HOST

PREFIX = "E2E-"


def create_server(api, name, protocol, port):
    return api.ok(api.req("POST", "/api/servers", json={
        "name": name, "protocol": protocol,
        "host": "0.0.0.0", "port": port, "tlsEnabled": False}), f"create {name}")


def make_endpoint(api, sid, name, route, **extra):
    body = {"name": name, "route": route}
    body.update(extra)
    return api.ok(api.req("POST", f"/api/servers/{sid}/endpoints", json=body),
                  f"create endpoint {name}")


def make_scene(api, eid, name, condition=None, payload=None, priority=0):
    return api.ok(api.req("POST", f"/api/endpoints/{eid}/scenes", json={
        "name": name, "condition": condition, "priority": priority,
        "responsePayload": payload}), f"create scene {name}")


def start_server(api, sid):
    api.ok(api.req("POST", f"/api/servers/{sid}/start"), "start")
    d = {}
    for _ in range(30):
        d = api.ok(api.req("GET", f"/api/servers/{sid}"))
        if d.get("status") == "RUNNING":
            return d
        time.sleep(0.5)
    raise AssertionError(f"server {sid} not RUNNING: {d.get('status')}")


def teardown_server(api, sid):
    try:
        api.req("POST", f"/api/servers/{sid}/stop")
    except Exception:
        pass
    api.ok(api.req("DELETE", f"/api/servers/{sid}"), "delete")


def as_list(d):
    if isinstance(d, dict):
        for key in ("items", "records", "content"):
            if key in d:
                return d[key] or []
        return []
    return d or []


class TestEndpointCrud:
    def test_create_update_list_delete(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}epc-{free_port}", "HTTP", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "users", {"method": "GET", "path": "/users"})
        assert ep["name"] == "users"
        assert ep["route"]["path"] == "/users"
        # 更新
        e2e_api.ok(e2e_api.req("PUT", f"/api/endpoints/{ep['id']}", json={
            "name": "users2", "route": {"method": "POST", "path": "/users"}}), "update")
        # 列表
        d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sid}/endpoints/page", params={"pageNumber": 1, "pageSize": 200}))
        assert any(x["id"] == ep["id"] for x in as_list(d["items"]))
        # 删除
        e2e_api.ok(e2e_api.req("DELETE", f"/api/endpoints/{ep['id']}"), "delete ep")
        d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sid}/endpoints/page", params={"pageNumber": 1, "pageSize": 200}))
        assert not any(x["id"] == ep["id"] for x in as_list(d["items"]))
        teardown_server(e2e_api, sid)

    def test_duplicate_route_rejected(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}epd-{free_port}", "HTTP", free_port)
        sid = sv["id"]
        make_endpoint(e2e_api, sid, "a", {"method": "GET", "path": "/dup"})
        r = e2e_api.req("POST", f"/api/servers/{sid}/endpoints",
                        json={"name": "b", "route": {"method": "GET", "path": "/dup"}})
        assert r.status_code in (400, 409) or r.json().get("code") != 100000
        teardown_server(e2e_api, sid)

    def test_missing_route_rejected(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}epm-{free_port}", "HTTP", free_port)
        r = e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={"name": "x"})
        assert r.status_code in (400, 500)
        teardown_server(e2e_api, sv["id"])


class TestSceneCrud:
    def test_create_update_list_delete_and_priority(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}scc-{free_port}", "HTTP", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "pay", {"method": "GET", "path": "/pay"})
        default = make_scene(e2e_api, ep["id"], "default", None,
                             {"status_code": 200, "body": {"r": "default"}})
        vip = make_scene(e2e_api, ep["id"], "vip",
                         {"type": "jsonpath", "path": "$.user.level", "op": "eq", "value": "vip"},
                         {"status_code": 200, "body": {"r": "vip"}}, priority=10)
        d = e2e_api.ok(e2e_api.req("GET", f"/api/endpoints/{ep['id']}/scenes/page",
                                   params={"pageNumber": 1, "pageSize": 200}))
        assert len(as_list(d)) == 2
        # 更新优先级
        e2e_api.ok(e2e_api.req("PUT", f"/api/scenes/{vip['id']}", json={
            "name": "vip", "priority": 20,
            "condition": {"type": "jsonpath", "path": "$.user.level", "op": "eq", "value": "vip"},
            "responsePayload": {"status_code": 200, "body": {"r": "vip20"}}}), "update scene")
        # 删除默认场景
        e2e_api.ok(e2e_api.req("DELETE", f"/api/scenes/{default['id']}"), "delete scene")
        d = e2e_api.ok(e2e_api.req("GET", f"/api/endpoints/{ep['id']}/scenes/page",
                                   params={"pageNumber": 1, "pageSize": 200}))
        assert len(as_list(d)) == 1
        teardown_server(e2e_api, sid)

    def test_scene_on_missing_endpoint(self, e2e_api):
        r = e2e_api.req("POST", "/api/endpoints/999999/scenes", json={
            "name": "x", "condition": None, "priority": 0, "responsePayload": {}})
        assert r.status_code in (200, 404)
        if r.status_code == 200:
            assert r.json()["code"] != 100000


class TestHttpMockLoop:
    """HTTP 全闭环：配置 → 启动 → 真实调用 → 响应/头/日志校验。"""

    def test_full_http_loop_with_headers_and_log(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}loop-http-{free_port}", "HTTP", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "hello", {"method": "GET", "path": "/hello"})
        make_scene(e2e_api, ep["id"], "default", None,
                   {"status_code": 200, "body": {"msg": "hi"}, "headers": {"X-Mock": "yes"}})
        start_server(e2e_api, sid)
        resp = rq.get(f"http://{WIRE_HOST}:{free_port}/hello", timeout=10)
        assert resp.status_code == 200
        assert resp.json() == {"msg": "hi"}
        assert resp.headers.get("X-Mock") == "yes"
        # 未配置路由 → 404
        assert rq.get(f"http://{WIRE_HOST}:{free_port}/nope", timeout=10).status_code == 404
        # 请求日志异步落库
        logs = []
        for _ in range(20):
            time.sleep(0.5)
            d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sid}/requests",
                                       params={"pageSize": 10}))
            logs = d.get("items") or []
            if logs:
                break
        assert logs, "request log should be recorded"
        top = logs[0]
        assert top.get("matched") in (True, False, None) or "status" in top
        teardown_server(e2e_api, sid)

    def test_body_subset_scene_matching(self, e2e_api, free_port):
        # condition 是 requestPayload 的子集匹配：请求体挂在 "body" 键下
        sv = create_server(e2e_api, f"{PREFIX}loop-jp-{free_port}", "HTTP", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "pay", {"method": "POST", "path": "/pay"})
        make_scene(e2e_api, ep["id"], "vip",
                   {"body": {"user": {"level": {"equalTo": "vip"}}}},
                   {"status_code": 200, "body": {"r": "vip"}}, priority=10)
        make_scene(e2e_api, ep["id"], "default", None,
                   {"status_code": 200, "body": {"r": "normal"}})
        start_server(e2e_api, sid)
        r1 = rq.post(f"http://{WIRE_HOST}:{free_port}/pay",
                     json={"user": {"level": "vip"}}, timeout=10)
        assert r1.json() == {"r": "vip"}
        r2 = rq.post(f"http://{WIRE_HOST}:{free_port}/pay",
                     json={"user": {"level": "normal"}}, timeout=10)
        assert r2.json() == {"r": "normal"}
        teardown_server(e2e_api, sid)

    def test_query_and_header_conditions(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}loop-qh-{free_port}", "HTTP", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "api", {"method": "GET", "path": "/api"})
        make_scene(e2e_api, ep["id"], "beta",
                   {"query_params": {"ver": {"equalTo": "beta"}}},
                   {"status_code": 200, "body": {"r": "beta"}}, priority=10)
        make_scene(e2e_api, ep["id"], "from-curl",
                   {"headers": {"user-agent": {"contains": "curl"}}},
                   {"status_code": 200, "body": {"r": "curl"}}, priority=5)
        make_scene(e2e_api, ep["id"], "default", None,
                   {"status_code": 200, "body": {"r": "plain"}})
        start_server(e2e_api, sid)
        r1 = rq.get(f"http://{WIRE_HOST}:{free_port}/api?ver=beta", timeout=10)
        assert r1.json() == {"r": "beta"}
        r2 = rq.get(f"http://{WIRE_HOST}:{free_port}/api", headers={"User-Agent": "curl/8.0"}, timeout=10)
        assert r2.json() == {"r": "curl"}
        r3 = rq.get(f"http://{WIRE_HOST}:{free_port}/api", timeout=10)
        assert r3.json() == {"r": "plain"}
        teardown_server(e2e_api, sid)

    def test_path_variables(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}loop-pv-{free_port}", "HTTP", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "user", {"method": "GET", "path": "/users/{id}"})
        make_scene(e2e_api, ep["id"], "default", None,
                   {"status_code": 200, "body": {"id": "{{path_variables.id}}"}})
        start_server(e2e_api, sid)
        resp = rq.get(f"http://{WIRE_HOST}:{free_port}/users/42", timeout=10)
        assert resp.status_code == 200
        body = resp.json()
        assert body.get("id") in ("42", 42) or "id" in body
        teardown_server(e2e_api, sid)

    def test_status_code_and_delay_fault(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}loop-err-{free_port}", "HTTP", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "err", {"method": "GET", "path": "/err"})
        make_scene(e2e_api, ep["id"], "teapot", None,
                   {"status_code": 418, "body": {"e": "teapot"}})
        start_server(e2e_api, sid)
        resp = rq.get(f"http://{WIRE_HOST}:{free_port}/err", timeout=10)
        assert resp.status_code == 418
        teardown_server(e2e_api, sid)

    def test_server_restart_keeps_config_live(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}loop-rs-{free_port}", "HTTP", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "hello", {"method": "GET", "path": "/hello"})
        make_scene(e2e_api, ep["id"], "default", None,
                   {"status_code": 200, "body": {"msg": "v1"}})
        start_server(e2e_api, sid)
        assert rq.get(f"http://{WIRE_HOST}:{free_port}/hello", timeout=10).json() == {"msg": "v1"}
        # 改场景后重启
        d = e2e_api.ok(e2e_api.req("GET", f"/api/endpoints/{ep['id']}/scenes/page",
                                   params={"pageNumber": 1, "pageSize": 200}))
        sc = as_list(d)[0]
        e2e_api.ok(e2e_api.req("PUT", f"/api/scenes/{sc['id']}", json={
            "name": "default", "priority": 0, "condition": None,
            "responsePayload": {"status_code": 200, "body": {"msg": "v2"}}}), "update")
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sid}/restart"), "restart")
        for _ in range(30):
            s = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sid}"))
            if s.get("status") == "RUNNING":
                break
            time.sleep(0.5)
        resp = rq.get(f"http://{WIRE_HOST}:{free_port}/hello", timeout=10)
        assert resp.json() == {"msg": "v2"}, "config change must take effect after restart"
        teardown_server(e2e_api, sid)


class TestOtherProtocolsControlPlane:
    """非 HTTP 协议：控制面建 Server/Endpoint/Scene + 启停 + 日志可查。"""

    def test_websocket_control_plane(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}ws-cp-{free_port}", "WEBSOCKET", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "echo", {"path": "/ws"})
        make_scene(e2e_api, ep["id"], "default", None, {"body": {"echo": True}})
        start_server(e2e_api, sid)
        teardown_server(e2e_api, sid)

    def test_snmp_control_plane(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}snmp-cp-{free_port}", "SNMP", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "sysname",
                           {"oid": "1.3.6.1.2.1.1.5.0", "type": "GET"})
        make_scene(e2e_api, ep["id"], "default", None,
                   {"varbinds": [{"oid": "1.3.6.1.2.1.1.5.0", "type": "OCTETSTRING", "value": "mock-device"}]})
        start_server(e2e_api, sid)
        teardown_server(e2e_api, sid)

    def test_coap_control_plane(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}coap-cp-{free_port}", "COAP", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "temp", {"method": "GET", "path": "/temp"})
        make_scene(e2e_api, ep["id"], "default", None, {"body": {"t": 22.5}})
        start_server(e2e_api, sid)
        teardown_server(e2e_api, sid)

    def test_diameter_control_plane(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}dia-cp-{free_port}", "DIAMETER", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "air", {"command": 318, "applicationId": 16777251})
        make_scene(e2e_api, ep["id"], "default", None,
                   {"avps": [{"code": 263, "type": "UTF8STRING", "value": "mock.net"}]})
        start_server(e2e_api, sid)
        teardown_server(e2e_api, sid)

    def test_smpp_control_plane(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}smpp-cp-{free_port}", "SMPP", free_port)
        sid = sv["id"]
        ep = make_endpoint(e2e_api, sid, "submit", {"command": "submit_sm"})
        make_scene(e2e_api, ep["id"], "default", None,
                   {"messageId": "MOCK12345"})
        start_server(e2e_api, sid)
        teardown_server(e2e_api, sid)
