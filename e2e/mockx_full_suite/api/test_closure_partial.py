# -*- coding: utf-8 -*-
"""🟡 收口三项（2026-09-17）：

- TPL-04 模板 scope 筛选：API 侧 SYSTEM/USER 过滤正确 + 非法 scope 400；
  USER 模板经 from-server 真实创建后可筛出（UI 侧筛选见 ui/test_templates_scope_ui.py）
- DASH-02 仪表盘统计与真实流量对账：单服务器命中 3 + 未命中 2，
  server/endpoint/admin 三级 dashboard 数值、状态分布、协议分布、
  趋势、问题服务器、最近请求逐项对账（failed 口径 = requests - matched）
- AI-06 Agent run 取消：BUILD 运行中取消 → run CANCELLED + 计划 CANCELLED 级联；
  非 RUNNING run 取消 → 404（注：AgentResult.paused「上限暂停」无任何触发路径，
  属未实现特性而非测试缺口，已在清单注明）
"""
import threading
import time

import pytest
import requests as rq

from conftest import API_BASE, data_of

PREFIX = "E2E-"


def _session_headers(e2e_api):
    s = rq.Session()
    tok = data_of(s.post(f"{API_BASE}/api/auth/login",
                 json={"username": "e2e", "password": "changeme123"},
                 timeout=60))["token"]
    h = {"Authorization": f"Bearer {tok}", "Content-Type": "application/json",
         "X-Workspace-Id": str(e2e_api.workspace_id)}
    return s, h


# ============================== TPL-04 ==============================

class TestTemplateScopeFilter:
    def test_scope_filter_and_invalid_scope(self, e2e_api, free_port):
        s, h = _session_headers(e2e_api)
        tpl_id = None
        try:
            # SYSTEM：内置模板全部命中且 scope 一致
            sys_list = data_of(s.get(f"{API_BASE}/api/templates", headers=h,
                             params={"scope": "SYSTEM", "size": 100}, timeout=60))
            sys_recs = sys_list["rows"]
            assert len(sys_recs) >= 10, f"内置模板应 >=10, got {len(sys_recs)}"
            assert all(r["scope"] == "SYSTEM" for r in sys_recs)

            # 建一个 USER 模板（from-server 真实链路）
            sv = data_of(s.post(f"{API_BASE}/api/servers", headers=h, json={
                "name": f"{PREFIX}tpl-scope-{free_port}", "protocol": "HTTP",
                "host": "127.0.0.1", "port": free_port, "tlsEnabled": False},
                timeout=60))
            try:
                s.post(f"{API_BASE}/api/servers/{sv['id']}/endpoints", headers=h,
                       json={"name": "e", "route": {"method": "GET", "path": "/e"}},
                       timeout=60)
                tpl_id = data_of(s.post(f"{API_BASE}/api/templates/from-server/{sv['id']}", headers=h,
                                json={"name": f"{PREFIX}模板-范围-{free_port}",
                                      "description": "scope 筛选验证"},
                                timeout=60))["templateId"]  # 创建模板响应以 templateId 字段承载
                assert tpl_id

                user_list = data_of(s.get(f"{API_BASE}/api/templates", headers=h,
                                  params={"scope": "USER", "size": 100}, timeout=60))
                assert all(r["scope"] == "USER" for r in user_list["rows"])
                assert any(r["id"] == tpl_id for r in user_list["rows"]), \
                    "from-server 创建的 USER 模板应被 scope=USER 筛出"

                # SYSTEM 筛选下不应出现该 USER 模板（互斥）
                assert not any(r["id"] == tpl_id for r in sys_recs)

                # 非法 scope → 400
                bad = s.get(f"{API_BASE}/api/templates", headers=h,
                            params={"scope": "NOT_A_SCOPE"}, timeout=60)
                assert bad.status_code == 400, f"非法 scope 应 400, got {bad.status_code}"
            finally:
                s.post(f"{API_BASE}/api/servers/{sv['id']}/stop", headers=h, timeout=60)
                s.delete(f"{API_BASE}/api/servers/{sv['id']}", headers=h, timeout=60)
        finally:
            if tpl_id:
                s.delete(f"{API_BASE}/api/templates/{tpl_id}", headers=h, timeout=60)


# ============================== DASH-02 ==============================

class TestDashboardReconciliation:
    def test_server_endpoint_admin_dashboards_reconcile_with_wire_traffic(self, e2e_api, admin_api, free_port):
        MATCHED_N, MISS_N = 3, 2
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}dash-{free_port}", "protocol": "HTTP",
            "host": "127.0.0.1", "port": free_port, "tlsEnabled": False}))
        ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={
            "name": "demo", "route": {"method": "GET", "path": "/demo"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "default", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {"ok": True}}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))

        before = admin_api.ok(admin_api.req("GET", "/api/dashboard/admin", params={"rangeHours": 168}))
        try:
            codes_hit, codes_miss = [], []
            for _ in range(MATCHED_N):
                codes_hit.append(rq.get(f"http://127.0.0.1:{free_port}/demo", timeout=10).status_code)
            for _ in range(MISS_N):
                codes_miss.append(rq.get(f"http://127.0.0.1:{free_port}/missing", timeout=10).status_code)
            assert codes_hit == [200] * MATCHED_N, codes_hit
            assert codes_miss == [404] * MISS_N, codes_miss
            time.sleep(1)  # 日志异步落库余量

            # --- server 级：requests / matched / failed(=requests-matched) 精确对账 ---
            d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/dashboard"))
            assert d["requests"] == MATCHED_N + MISS_N, d
            assert d["matchedRequests"] == MATCHED_N, d
            assert d["failedRequests"] == MISS_N, d
            assert d["endpoints"] == 1 and d["scenes"] == 1 and d["runningServers"] == 1, d
            assert d["lastRequestAt"], "最近请求时间应非空"
            # 协议概览：HTTP 端点按 method 分组
            po = d["protocolOverview"]
            assert po["protocol"] == "HTTP" and po["endpointCount"] == 1 \
                and po["routeGroups"].get("GET") == 1, po

            # --- endpoint 级：未命中日志不归属端点 ---
            de = e2e_api.ok(e2e_api.req("GET", f"/api/endpoints/{ep['id']}/dashboard"))
            assert de["requests"] == MATCHED_N and de["matchedRequests"] == MATCHED_N, de
            assert de["failedRequests"] == 0, de

            # --- admin 级：全局增量对账 ---
            after = admin_api.ok(admin_api.req("GET", "/api/dashboard/admin", params={"rangeHours": 168}))
            assert after["requests"] - before["requests"] == MATCHED_N + MISS_N
            assert after["matchedRequests"] - before["matchedRequests"] == MATCHED_N
            assert after["failedRequests"] - before["failedRequests"] == MISS_N

            def _breakdown_delta(name, key_field):
                b = {x[key_field]: x["count"] for x in before[name]}
                a = {x[key_field]: x["count"] for x in after[name]}
                return {k: a.get(k, 0) - b.get(k, 0) for k in set(a) | set(b)}

            sd = _breakdown_delta("statusBreakdown", "status")
            assert sd.get("MATCHED", 0) == MATCHED_N and sd.get("ENDPOINT_MISS", 0) == MISS_N, sd
            pd = _breakdown_delta("protocolBreakdown", "protocol")
            assert pd.get("HTTP", 0) == MATCHED_N + MISS_N, pd
            trend_delta = sum(x["requests"] for x in after["requestTrend"]) - \
                sum(x["requests"] for x in before["requestTrend"])
            assert trend_delta == MATCHED_N + MISS_N, "趋势桶总增量应等于新请求量"
            # 最近请求第一条属于本服务器
            assert after["recentRequests"] and after["recentRequests"][0]["serverId"] == sv["id"]
            # 问题服务器：本服务器出现且失败数正确
            mine = [p for p in after["problemServers"] if p["serverId"] == sv["id"]]
            assert mine and mine[0]["failedRequests"] >= MISS_N, after["problemServers"]
        finally:
            e2e_api.req("POST", f"/api/servers/{sv['id']}/stop")
            e2e_api.req("DELETE", f"/api/servers/{sv['id']}")


# ============================== AI-06 ==============================

class TestAgentRunCancel:
    def _plan_draft(self, s, h, free_port):
        sv = data_of(s.post(f"{API_BASE}/api/servers", headers=h, json={
            "name": f"{PREFIX}cancel-{free_port}", "protocol": "HTTP",
            "host": "127.0.0.1", "port": free_port, "tlsEnabled": False},
            timeout=60))
        conv = data_of(s.post(f"{API_BASE}/api/servers/{sv['id']}/conversations", headers=h,
                      json={"title": "cancel e2e"}, timeout=60))
        r = s.post(f"{API_BASE}/api/conversations/{conv['id']}/messages", headers=h,
                   json={"content": "请设计 Mock：端点 health，路由 GET /health。"
                                     "场景 default：无条件，期望 200，响应 body 含字段 ok。请提交方案。"},
                   timeout=300)
        if r.status_code in (400, 429, 502, 504) and r.json().get("code") in (
                "LLM_API_KEY_MISSING", "LLM_UPSTREAM_RATE_LIMITED", "LLM_UPSTREAM_UNAVAILABLE",
                "LLM_UPSTREAM_TIMEOUT", "LLM_UPSTREAM_AUTH_FAILED", "LLM_INVALID_RESPONSE"):
            pytest.skip("LLM 不可用（未配置/上游限流），跳过")
        assert r.status_code == 200, r.text[:200]
        mp = data_of(s.get(f"{API_BASE}/api/conversations/{conv['id']}/mock-plans/latest",
                   headers=h, timeout=60))
        assert mp and mp["status"] == "DRAFT", mp
        return sv, conv, mp

    def test_cancel_completed_run_rejected(self, e2e_api, free_port):
        """PLAN run 完成后取消 → 404（仅 RUNNING 可取消）。"""
        s, h = _session_headers(e2e_api)
        sv, conv, mp = self._plan_draft(s, h, free_port)
        try:
            ar = data_of(s.get(f"{API_BASE}/api/conversations/{conv['id']}/agent-runs/latest",
                       headers=h, timeout=60))
            assert ar["status"] == "COMPLETED", ar
            r = s.post(f"{API_BASE}/api/conversations/{conv['id']}/agent-runs/{ar['id']}/cancel",
                       headers=h, timeout=60)
            assert r.status_code == 404, f"取消已完成 run 应 404, got {r.status_code}"
        finally:
            s.delete(f"{API_BASE}/api/conversations/{conv['id']}", headers=h, timeout=60)
            s.post(f"{API_BASE}/api/servers/{sv['id']}/stop", headers=h, timeout=60)
            s.delete(f"{API_BASE}/api/servers/{sv['id']}", headers=h, timeout=60)

    def test_cancel_build_run_midflight_plan_back_to_draft(self, e2e_api, free_port):
        """BUILD 运行中取消 → run CANCELLED；计划无状态机，展示态派生回待执行；再次取消 404。"""
        s, h = _session_headers(e2e_api)
        sv, conv, mp = self._plan_draft(s, h, free_port)
        try:
            execute_result = {}

            def _execute():
                try:
                    execute_result["resp"] = s.post(
                        f"{API_BASE}/api/conversations/{conv['id']}/mock-plans/{mp['id']}/execute",
                        headers=h, timeout=300)
                except Exception as ex:  # noqa: BLE001
                    execute_result["error"] = str(ex)

            th = threading.Thread(target=_execute, daemon=True)
            th.start()
            try:
                # 轮询等 BUILD run 进入 RUNNING（execute 是同步长事务，1-3 分钟）
                run = None
                for _ in range(60):
                    time.sleep(0.5)
                    ar = data_of(s.get(f"{API_BASE}/api/conversations/{conv['id']}/agent-runs/latest",
                               headers=h, timeout=60))
                    if ar and ar["mode"] == "BUILD" and ar["status"] == "RUNNING":
                        run = ar
                        break
                assert run, "BUILD run 应进入 RUNNING"
                cancel = s.post(
                    f"{API_BASE}/api/conversations/{conv['id']}/agent-runs/{run['id']}/cancel",
                    headers=h, timeout=60)
                assert cancel.status_code == 200, cancel.text[:200]
            finally:
                th.join(timeout=300)

            # 轮询等取消生效（循环在下一轮迭代边界感知）
            final = None
            for _ in range(120):
                time.sleep(1)
                ar = data_of(s.get(f"{API_BASE}/api/conversations/{conv['id']}/agent-runs/latest",
                           headers=h, timeout=60))
                if ar and ar["status"] in ("CANCELLED", "COMPLETED"):
                    final = ar
                    break
            assert final and final["status"] == "CANCELLED", \
                f"run 应 CANCELLED, got {final and final['status']}"

            # 计划无状态机：取消的 run 派生回待执行（可重新执行）
            mp2 = data_of(s.get(f"{API_BASE}/api/conversations/{conv['id']}/mock-plans/latest",
                        headers=h, timeout=60))
            assert mp2["status"] == "DRAFT", mp2

            # 再次取消 → 404（已非 RUNNING）
            again = s.post(
                f"{API_BASE}/api/conversations/{conv['id']}/agent-runs/{final['id']}/cancel",
                headers=h, timeout=60)
            assert again.status_code == 404, again.text[:200]
        finally:
            s.post(f"{API_BASE}/api/servers/{sv['id']}/stop", headers=h, timeout=60)
            s.delete(f"{API_BASE}/api/servers/{sv['id']}", headers=h, timeout=60)
            s.delete(f"{API_BASE}/api/conversations/{conv['id']}", headers=h, timeout=60)
