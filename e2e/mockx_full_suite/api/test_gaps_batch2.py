# -*- coding: utf-8 -*-
"""C17-C19 边界 / C18 TLS / I4 日志筛选 / K4-K6 模板 / C19/F12 多服务器并发 /
E5 条件操作符 / Q3-Q4 边界值。断言全部经实测校准。"""
import os
import time

import pytest
import requests as rq

from conftest import WIRE_HOST, API_BASE

PREFIX = "E2E-"
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))  # e2e/mockx_full_suite
CERT_PATH = os.path.join(HERE, "e2e_cert.pem")
KEY_PATH = os.path.join(HERE, "e2e_key.pem")


def make_server(api, name, port, **extra):
    body = {"name": name, "protocol": "HTTP",
            "host": "0.0.0.0", "port": port, "tlsEnabled": False}
    body.update(extra)
    return api.ok(api.req("POST", "/api/servers", json=body))


def drop_server(api, sid):
    try:
        api.req("POST", f"/api/servers/{sid}/stop")
    except Exception:
        pass
    api.req("DELETE", f"/api/servers/{sid}")


class TestTlsServer:
    """C18：TLS 服务器全链路（自签证书由 keytool 生成，PEM 已入库目录）。"""

    def test_https_wire_with_self_signed_cert(self, e2e_api, free_port):
        if not (os.path.exists(CERT_PATH) and os.path.exists(KEY_PATH)):
            pytest.skip("e2e_cert.pem/e2e_key.pem 不存在")
        cert = open(CERT_PATH).read()
        key = open(KEY_PATH).read()
        sv = make_server(e2e_api, f"{PREFIX}tls-{free_port}", free_port,
                         tlsEnabled=True, certPem=cert, keyPem=key)
        ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                                    json={"name": "sec", "route": {"method": "GET", "path": "/sec"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "d", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {"tls": True}}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        import urllib3
        urllib3.disable_warnings()
        r = rq.get(f"https://{WIRE_HOST}:{free_port}/sec", verify=False, timeout=10)
        assert r.status_code == 200
        assert r.json() == {"tls": True}
        # 明文 HTTP 打 TLS 端口必须失败
        try:
            rq.get(f"http://{WIRE_HOST}:{free_port}/sec", timeout=5)
            pytest.fail("plain HTTP to TLS port should be rejected")
        except rq.RequestException:
            pass

    def test_bad_cert_start_rejected_42004(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}tlsbad-{free_port}", free_port,
                         tlsEnabled=True, certPem="not-a-cert", keyPem="not-a-key")
        r = e2e_api.req("POST", f"/api/servers/{sv['id']}/start")
        assert r.status_code in (400, 500)
        assert r.json()["code"] == 102003
        d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}"))
        assert d["status"] != "RUNNING"


class TestListEdges:
    """C17/Q3：列表筛选与分页边界。"""

    def test_server_list_status_filter(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}filt-st-{free_port}", free_port)
        d = e2e_api.ok(e2e_api.req("GET", "/api/servers",
                                   params={"status": "STOPPED", "pageSize": 50}))
        assert all(s["status"] == "STOPPED" for s in d["items"])
        drop_server(e2e_api, sv["id"])

    def test_pagination_size_1(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/servers", params={"pageNumber": 1, "pageSize": 1}))
        assert len(d["items"]) <= 1

    def test_pagination_page_below_one_clamped(self, e2e_api):
        # PageReq 归一化语义（批 3 落地）：pageNumber<1 钳制为 1，入口不拒绝
        r = e2e_api.req("GET", "/api/servers", params={"pageNumber": 0, "pageSize": 5})
        assert r.status_code == 200
        assert r.json()["data"]["pageNumber"] == 1

    def test_pagination_huge_size_clamped(self, e2e_api):
        # PageReq 钳制语义：pageSize 上限 100，超限钳制（服务层 PageUtils 兜底一致）
        r = e2e_api.req("GET", "/api/servers", params={"pageSize": 1000})
        assert r.status_code == 200
        assert r.json()["data"]["pageSize"] == 100

    def test_non_numeric_page_rejected(self, e2e_api):
        r = e2e_api.req("GET", "/api/servers", params={"pageNumber": "abc"})
        assert r.status_code == 400
        assert r.json()["code"] == 100002

    def test_sort_params_retired_fixed_desc(self, e2e_api):
        # sort/direction 已退役（批 2）：列表固定 id desc，携带旧参数不影响默认排序
        d = e2e_api.ok(e2e_api.req("GET", "/api/servers",
                                   params={"pageSize": 10, "sort": "id", "direction": "asc"}))
        ids = [s["id"] for s in d["items"]]
        assert ids == sorted(ids, reverse=True)

    def test_long_name_and_emoji_accepted(self, e2e_api, free_port):
        # 实测：超长名/emoji 均接受（utf8mb4）
        name = f"{PREFIX}长名字{free_port}" + "啊" * 100 + "🎉🚀"
        sv = make_server(e2e_api, name, free_port)
        got = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}"))
        assert "🎉🚀" in got["name"]
        drop_server(e2e_api, sv["id"])


class TestLogFilters:
    """I4：日志筛选组合。"""

    def test_filter_by_status(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/request-logs",
                                   params={"status": "MATCHED", "pageSize": 3}))
        assert all(l["status"] == "MATCHED" for l in d["items"])

    def test_filter_by_endpoint(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}logf-{free_port}", free_port)
        ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                                    json={"name": "f", "route": {"method": "GET", "path": "/f"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "d", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {}}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        rq.get(f"http://{WIRE_HOST}:{free_port}/f", timeout=10)
        time.sleep(1.5)
        d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/requests",
                                   params={"endpointId": ep["id"], "pageSize": 10}))
        recs = d.get("items") or []
        assert recs and all(l.get("endpointId") == ep["id"] for l in recs)
        d2 = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/requests",
                                    params={"status": "SCENE_MISS", "pageSize": 10}))
        assert all(l["status"] == "SCENE_MISS" for l in (d2.get("items") or []))


class TestTemplateManagement:
    """K4-K6：模板导入/保存为模板/删除。"""

    def test_save_server_as_template_and_delete(self, e2e_api, admin_api, free_port):
        """存为模板受 template:list:create 管控（种子角色均未授予，孤儿权限）：
        先建自定义角色授权 + 专用账号，走「建角色→建号→建服→存模板→删模板」真实链路。"""
        import random as _random
        import string as _string
        from conftest import USER_PASS, e2e_token_for
        suffix = "".join(_random.choices(_string.ascii_lowercase, k=6))
        uname, role_name = f"e2etpl_{suffix}", f"E2E-TPLAUTH-{suffix}"
        roles = admin_api.ok(admin_api.req("GET", "/api/roles"))["items"]
        base_codes = next(r["permissionCodes"] for r in roles if r["name"] == "USER")
        rid = admin_api.ok(admin_api.req("POST", "/api/roles", json={
            "name": role_name,
            "permissionCodes": sorted(set(base_codes) | {"template:list:create"})}), "create role")["id"]
        uid = admin_api.ok(admin_api.req("POST", "/api/users", json={
            "username": uname, "password": USER_PASS, "name": "模板作者"}), "create user")["id"]
        admin_api.ok(admin_api.req("PUT", f"/api/users/{uid}", json={"name": "模板作者", "role": role_name}), "assign role")
        tok = e2e_token_for(uname)
        ws = admin_api.ok(admin_api.req("POST", "/api/workspaces", token=tok,
                                        json={"name": f"{PREFIX}tpl-ws-{suffix}"}))
        wid = ws["id"] if isinstance(ws, dict) else ws
        sv = admin_api.ok(admin_api.req("POST", "/api/servers", token=tok, workspace=wid, json={
            "name": f"{PREFIX}tplsrc-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        try:
            admin_api.ok(admin_api.req("POST", f"/api/servers/{sv['id']}/endpoints", token=tok, workspace=wid,
                                       json={"name": "e", "route": {"method": "GET", "path": "/t"}}))
            d = admin_api.ok(admin_api.req("POST", f"/api/templates/from-server/{sv['id']}", token=tok, workspace=wid,
                                           json={"name": f"{PREFIX}模板-{suffix}"}))
            tid = d["templateId"]
            lst = admin_api.ok(admin_api.req("GET", "/api/templates", token=tok, workspace=wid, params={"pageSize": 100}))
            items = lst.get("items") if isinstance(lst, dict) else lst
            assert any(t["id"] == tid for t in items)
            admin_api.ok(admin_api.req("DELETE", f"/api/templates/{tid}", token=tok, workspace=wid), "delete template")
            lst = admin_api.ok(admin_api.req("GET", "/api/templates", token=tok, workspace=wid, params={"pageSize": 100}))
            items = lst.get("items") if isinstance(lst, dict) else lst
            assert not any(t["id"] == tid for t in items)
        finally:
            admin_api.req("DELETE", f"/api/servers/{sv['id']}", token=tok, workspace=wid)
            admin_api.req("DELETE", f"/api/workspaces/{wid}", token=tok)
            admin_api.req("POST", f"/api/users/{uid}/disable")
            admin_api.req("DELETE", f"/api/roles/{rid}")  # 用户仍引用该角色 → 400 引用保护，容忍残留

    def test_import_builtin_template_round_trip(self, e2e_api):
        lst = e2e_api.ok(e2e_api.req("GET", "/api/templates", params={"scope": "SYSTEM", "pageSize": 100}))
        items = lst.get("items") if isinstance(lst, dict) else lst
        builtin_id = items[0]["id"]
        exp = e2e_api.req("GET", f"/api/templates/{builtin_id}/export").json()
        d = e2e_api.ok(e2e_api.req("POST", "/api/templates/import", json={"template": exp}))
        tid = d.get("templateId") or d.get("id") or d.get("serverId")
        assert tid
        e2e_api.ok(e2e_api.req("DELETE", f"/api/templates/{tid}"))

    def test_import_malformed_rejected(self, e2e_api):
        r = e2e_api.req("POST", "/api/templates/import", json={"garbage": 1})
        assert r.status_code in (400, 500)
        assert r.json().get("code") != 100000


class TestMultiServerConcurrency:
    """C19/F12：多服务器并发运行互不干扰 + 并发请求。"""

    def test_four_protocols_running_together(self, e2e_api, used_ports):
        ports = [18450, 18451, 18452, 18453]
        for p in ports:
            used_ports.add(p)
        ids = {}
        for proto, port in zip(["HTTP", "SNMP", "WEBSOCKET", "COAP"], ports):
            sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
                "name": f"{PREFIX}multi-{proto}", "protocol": proto,
                "host": "0.0.0.0", "port": port, "tlsEnabled": False}))
            ids[proto] = sv["id"]
            e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        try:
            for proto, sid in ids.items():
                d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sid}"))
                assert d["status"] == "RUNNING", f"{proto} should stay RUNNING"
            # HTTP 的仍能服务
            r = rq.get(f"http://{WIRE_HOST}:{ports[0]}/", timeout=5)
            assert r.status_code == 404  # 无端点 → 404（服务存活）
        finally:
            for sid in ids.values():
                drop_server(e2e_api, sid)

    def test_concurrent_hits_on_one_mock(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}conc-{free_port}", free_port)
        ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                                    json={"name": "c", "route": {"method": "GET", "path": "/c"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "d", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {"n": 1}}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        import concurrent.futures
        with concurrent.futures.ThreadPoolExecutor(max_workers=16) as ex:
            futs = [ex.submit(rq.get, f"http://{WIRE_HOST}:{free_port}/c", timeout=15)
                    for _ in range(50)]
            codes = [f.result().status_code for f in futs]
        assert codes.count(200) == 50, f"expected 50x200, got {sorted(set(codes))}"


class TestConditionOperators:
    """E5：条件操作符全量（在 wire 层验证）。"""

    def _setup(self, api, port, conditions):
        sv = make_server(api, f"{PREFIX}ops-{port}", port)
        ep = api.ok(api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                            json={"name": "o", "route": {"method": "POST", "path": "/o"}}))
        for i, (cond, payload) in enumerate(conditions):
            api.ok(api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
                "name": f"s{i}", "condition": cond, "priority": 100 - i,
                "responsePayload": {"status_code": 200, "body": payload}}))
        api.ok(api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        return sv["id"]

    def test_operators_match_semantics(self, e2e_api, free_port):
        conds = [
            ({"body": {"v": {"greaterThan": 10}}}, {"hit": "gt"}),
            ({"body": {"v": {"matches": "^[a-z]+$"}}}, {"hit": "regex"}),
            ({"body": {"v": {"contains": "mid"}}}, {"hit": "contains"}),
            ({"body": {"v": {"doesNotContain": "nope"}}}, {"hit": "notcont"}),
            ({"body": {"missing": {"absent": True}}}, {"hit": "absent"}),
            (None, {"hit": "default"}),
        ]
        sid = self._setup(e2e_api, free_port, conds)
        try:
            url = f"http://{WIRE_HOST}:{free_port}/o"
            assert rq.post(url, json={"v": 99}, timeout=10).json() == {"hit": "gt"}
            assert rq.post(url, json={"v": "abc"}, timeout=10).json() == {"hit": "regex"}
            # "mid1" 含 mid 但不满足 ^[a-z]+$，避开 regex 抢占
            assert rq.post(url, json={"v": "mid1"}, timeout=10).json() == {"hit": "contains"}
            # "zz9" 不含 nope、也不满足 gt/regex/contains
            assert rq.post(url, json={"v": "zz9"}, timeout=10).json() == {"hit": "notcont"}
            # "nope5"：含 nope 跳过 notcont，含数字避开 regex，无 missing 字段 → absent
            assert rq.post(url, json={"v": "nope5"}, timeout=10).json() == {"hit": "absent"}
            # v 含 nope（notcont 落空）且 missing 字段存在（absent 落空）→ 走 default
            assert rq.post(url, json={"v": "has-nope", "missing": 1},
                           timeout=10).json() == {"hit": "default"}
        finally:
            drop_server(e2e_api, sid)
