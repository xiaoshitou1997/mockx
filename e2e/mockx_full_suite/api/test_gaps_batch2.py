# -*- coding: utf-8 -*-
"""C17-C19 边界 / C18 TLS / I4 日志筛选 / K4-K6 模板 / C19/F12 多服务器并发 /
E5 条件操作符 / Q3-Q4 边界值。断言全部经实测校准。"""
import os
import time

import pytest
import requests as rq

from conftest import API_BASE

PREFIX = "E2E-"
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))  # e2e/mockx_full_suite
CERT_PATH = os.path.join(HERE, "e2e_cert.pem")
KEY_PATH = os.path.join(HERE, "e2e_key.pem")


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
        r = rq.get(f"https://127.0.0.1:{free_port}/sec", verify=False, timeout=10)
        assert r.status_code == 200
        assert r.json() == {"tls": True}
        # 明文 HTTP 打 TLS 端口必须失败
        try:
            rq.get(f"http://127.0.0.1:{free_port}/sec", timeout=5)
            pytest.fail("plain HTTP to TLS port should be rejected")
        except rq.RequestException:
            pass

    def test_bad_cert_start_rejected_42004(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}tlsbad-{free_port}", free_port,
                         tlsEnabled=True, certPem="not-a-cert", keyPem="not-a-key")
        r = e2e_api.req("POST", f"/api/servers/{sv['id']}/start")
        assert r.status_code in (400, 500)
        assert r.json()["code"] == "SERVER_START_FAILED"
        d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}"))
        assert d["status"] != "RUNNING"


class TestListEdges:
    """C17/Q3：列表筛选与分页边界。"""

    def test_server_list_status_filter(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}filt-st-{free_port}", free_port)
        d = e2e_api.ok(e2e_api.req("GET", "/api/servers",
                                   params={"status": "STOPPED", "size": 50}))
        assert all(s["status"] == "STOPPED" for s in d["rows"])
        drop_server(e2e_api, sv["id"])

    def test_pagination_size_1(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/servers", params={"page": 1, "size": 1}))
        assert len(d["rows"]) <= 1

    def test_pagination_page_below_one_rejected(self, e2e_api):
        # 列表载体以约束注解声明分页下界（page>=1）：越界入参在入口即被拒，
        # 返回 400 COMMON_PARAM_INVALID + 字段级明细，不再静默钳制
        r = e2e_api.req("GET", "/api/servers", params={"page": 0, "size": 5})
        assert r.status_code == 400
        assert r.json().get("code") == "COMMON_PARAM_INVALID"

    def test_pagination_huge_size_rejected(self, e2e_api):
        # 规范对齐：size 上限 100 由列表载体的约束注解声明，超限入参在入口被拒（400），
        # 服务层 PageUtils 仍保留 ≤100 的钳制作为兜底，防止变相无界拖取
        r = e2e_api.req("GET", "/api/servers", params={"size": 1000})
        assert r.status_code == 400
        assert r.json().get("code") == "COMMON_PARAM_INVALID"

    def test_non_numeric_page_rejected(self, e2e_api):
        r = e2e_api.req("GET", "/api/servers", params={"page": "abc"})
        assert r.status_code == 400
        assert r.json()["code"] == "COMMON_PARAM_INVALID"

    def test_sort_direction_asc(self, e2e_api):
        d = e2e_api.ok(e2e_api.req("GET", "/api/servers",
                                   params={"size": 10, "sort": "id", "direction": "asc"}))
        ids = [s["id"] for s in d["rows"]]
        assert ids == sorted(ids)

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
                                   params={"status": "MATCHED", "size": 3}))
        assert all(l["status"] == "MATCHED" for l in d["rows"])

    def test_filter_by_endpoint(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}logf-{free_port}", free_port)
        ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                                    json={"name": "f", "route": {"method": "GET", "path": "/f"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "d", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {}}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        rq.get(f"http://127.0.0.1:{free_port}/f", timeout=10)
        time.sleep(1.5)
        d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/requests",
                                   params={"endpointId": ep["id"], "size": 10}))
        recs = d.get("rows") or []
        assert recs and all(l.get("endpointId") == ep["id"] for l in recs)
        d2 = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/requests",
                                    params={"status": "SCENE_MISS", "size": 10}))
        assert all(l["status"] == "SCENE_MISS" for l in (d2.get("rows") or []))


class TestTemplateManagement:
    """K4-K6：模板导入/保存为模板/删除。"""

    def test_save_server_as_template_and_delete(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}tplsrc-{free_port}", free_port)
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                               json={"name": "e", "route": {"method": "GET", "path": "/t"}}))
        d = e2e_api.ok(e2e_api.req("POST", f"/api/templates/from-server/{sv['id']}",
                                   json={"name": f"{PREFIX}模板-{free_port}"}))
        tid = d["templateId"]
        lst = e2e_api.ok(e2e_api.req("GET", "/api/templates", params={"size": 100}))
        items = lst.get("rows") if isinstance(lst, dict) else lst
        assert any(t["id"] == tid for t in items)
        e2e_api.ok(e2e_api.req("DELETE", f"/api/templates/{tid}"), "delete template")
        lst = e2e_api.ok(e2e_api.req("GET", "/api/templates", params={"size": 100}))
        items = lst.get("rows") if isinstance(lst, dict) else lst
        assert not any(t["id"] == tid for t in items)
        drop_server(e2e_api, sv["id"])

    def test_import_builtin_template_round_trip(self, e2e_api):
        lst = e2e_api.ok(e2e_api.req("GET", "/api/templates", params={"scope": "SYSTEM", "size": 100}))
        items = lst.get("rows") if isinstance(lst, dict) else lst
        builtin_id = items[0]["id"]
        exp = e2e_api.ok(e2e_api.req("GET", f"/api/templates/{builtin_id}/export"))
        d = e2e_api.ok(e2e_api.req("POST", "/api/templates/import", json={"template": exp}))
        tid = d.get("templateId") or d.get("id") or d.get("serverId")
        assert tid
        e2e_api.ok(e2e_api.req("DELETE", f"/api/templates/{tid}"))

    def test_import_malformed_rejected(self, e2e_api):
        r = e2e_api.req("POST", "/api/templates/import", json={"garbage": 1})
        assert r.status_code in (400, 500)
        assert r.json().get("code") != "0"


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
                "host": "127.0.0.1", "port": port, "tlsEnabled": False}))
            ids[proto] = sv["id"]
            e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        try:
            for proto, sid in ids.items():
                d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sid}"))
                assert d["status"] == "RUNNING", f"{proto} should stay RUNNING"
            # HTTP 的仍能服务
            r = rq.get(f"http://127.0.0.1:{ports[0]}/", timeout=5)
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
            futs = [ex.submit(rq.get, f"http://127.0.0.1:{free_port}/c", timeout=15)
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
            url = f"http://127.0.0.1:{free_port}/o"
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
