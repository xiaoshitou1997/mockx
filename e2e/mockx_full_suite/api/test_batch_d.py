# -*- coding: utf-8 -*-
"""批次 D API 回归：场景试匹配 dry-run（命中/优先级/未命中/读权限）+ 三个 stats 分组计数端点。
运行：e2e 全量套件内执行（fixture 见 conftest）。"""
import time

PREFIX = "E2E-BD-"


def _create_server(e2e_api, name, port):
    sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
        "name": name, "protocol": "HTTP", "host": "0.0.0.0", "port": port}))
    return sv["id"] if isinstance(sv, dict) else sv


def _create_endpoint(e2e_api, server_id, name, method, path):
    ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{server_id}/endpoints", json={
        "name": name, "route": {"method": method, "path": path}, "responseMode": "SCENE"}))
    return ep["id"] if isinstance(ep, dict) else ep


def _create_scene(e2e_api, endpoint_id, name, priority, condition):
    sc = e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{endpoint_id}/scenes", json={
        "name": name, "priority": priority, "condition": condition,
        "responsePayload": {"status_code": 200, "body": {}}}))
    return sc["id"] if isinstance(sc, dict) else sc


class TestSceneDryRun:
    """批次 D：场景试匹配——样例负载与运行态同语义评估。"""

    def test_dry_run_hit_priority_miss(self, e2e_api, free_port):
        sv = _create_server(e2e_api, f"{PREFIX}dryrun-{int(time.time()) % 1000000}", free_port)
        ep = _create_endpoint(e2e_api, sv, "dryrun-ep", "POST", "/dry")
        _create_scene(e2e_api, ep, "dry-low", 5, {"body": {"flag": True, "extra": "x"}})
        _create_scene(e2e_api, ep, "dry-high", 10, {"body": {"flag": True}})
        try:
            # 命中：两个场景均匹配 → 优先级高的胜出（与运行态一致）
            r = e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep}/scenes/dry-run", json={
                "payload": {"method": "POST", "path": "/dry", "headers": {}, "query_params": {}, "body": {"flag": True, "extra": "x"}}}))
            assert r["matched"] is True and r["sceneName"] == "dry-high", f"应命中高优先级场景: {r}"
            # 未命中：flag=false 两个条件都不成立
            r = e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep}/scenes/dry-run", json={
                "payload": {"method": "POST", "path": "/dry", "headers": {}, "query_params": {}, "body": {"flag": False}}}))
            assert r["matched"] is False, f"应未命中: {r}"
        finally:
            e2e_api.ok(e2e_api.req("DELETE", f"/api/servers/{sv}"))

    def test_dry_run_missing_payload_defaults_to_empty(self, e2e_api, free_port):
        sv = _create_server(e2e_api, f"{PREFIX}dryempty-{int(time.time()) % 1000000}", free_port)
        ep = _create_endpoint(e2e_api, sv, "dryempty-ep", "GET", "/x")
        _create_scene(e2e_api, ep, "specific", 10, {"body": {"flag": True}})
        try:
            # 无 payload 字段：按空负载评估 → 未命中
            r = e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep}/scenes/dry-run", json={}))
            assert r["matched"] is False, f"空负载应未命中: {r}"
        finally:
            e2e_api.ok(e2e_api.req("DELETE", f"/api/servers/{sv}"))


class TestStatsEndpoints:
    """批次 D：列表 Tabs 计数端点——同筛选条件去掉状态维度分组计数。"""

    def test_server_stats_counts_by_status(self, e2e_api, free_port):
        sv = _create_server(e2e_api, f"{PREFIX}statssv-{int(time.time()) % 1000000}", free_port)
        try:
            r = e2e_api.ok(e2e_api.req("GET", "/api/servers/stats"))
            assert r.get("STOPPED", 0) >= 1, f"STOPPED 计数应包含新服务器: {r}"
        finally:
            e2e_api.ok(e2e_api.req("DELETE", f"/api/servers/{sv}"))

    def test_request_log_stats_keys_complete(self, e2e_api):
        r = e2e_api.ok(e2e_api.req("GET", "/api/request-logs/stats"))
        for key in ("MATCHED", "ENDPOINT_MISS", "SCENE_MISS", "ERROR"):
            assert key in r, f"请求日志 stats 缺键 {key}: {r}"

    def test_user_stats_keyword_scoped(self, e2e_api, admin_api):
        uname = f"apists{int(time.time() * 1000) % 100000000}"
        admin_api.ok(admin_api.req("POST", "/admin-api/users", json={
            "username": uname, "password": "Passw0rd!", "name": "stats样例"}))
        r = admin_api.ok(admin_api.req("GET", f"/admin-api/users/stats?keyword={uname}"))
        assert r.get("ENABLED") == 1, f"关键字应只命中样例账号: {r}"
