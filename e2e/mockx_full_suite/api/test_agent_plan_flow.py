# -*- coding: utf-8 -*-
"""L13：Agent Mock 计划正向闭环（真实 LLM）。

前置：submit_mock_plan schema 增强与 JsonUtils JSR310 修复后链路可用
（2026-08-21 实测首次跑通）。

链路：对话中提出需求 → 模型调用 get_server_info + submit_mock_plan →
计划落库 DRAFT、submit 操作以 COMPLETED 记录在 agent-run operations →
用户 validate + execute（POST /mock-plans/{id}/execute）→ 计划 APPLIED、
端点与场景真实生成 → （宽松）wire 级响应。

断言策略：模型输出内容不确定，只断言链路结构（工具被调用、计划状态流转、
资源被创建）。场景具体字段不断言。真实 LLM 调用约 10-40s。
"""
import time

import pytest
import requests as rq

from conftest import API_BASE, data_of

PREFIX = "E2E-"


def _login_session(e2e_api):
    s = rq.Session()
    tok = data_of(s.post(f"{API_BASE}/api/auth/login",
                 json={"username": "e2e", "password": "changeme123"},
                 timeout=60))["token"]
    h = {"Authorization": f"Bearer {tok}", "Content-Type": "application/json",
         "X-Workspace-Id": str(e2e_api.workspace_id)}
    return s, h


class TestAgentMockPlanFlow:
    def test_plan_submit_confirm_apply_end_to_end(self, e2e_api, free_port):
        s, h = _login_session(e2e_api)
        sv = data_of(s.post(f"{API_BASE}/api/servers", headers=h, json={
            "name": f"{PREFIX}plan-{free_port}", "protocol": "HTTP",
            "host": "127.0.0.1", "port": free_port, "tlsEnabled": False},
            timeout=60))
        conv = data_of(s.post(f"{API_BASE}/api/servers/{sv['id']}/conversations", headers=h,
                      json={"title": "plan e2e"}, timeout=60))
        try:
            # 1. 提需求（结构化指令降低模型发散）
            r = s.post(f"{API_BASE}/api/conversations/{conv['id']}/messages", headers=h,
                       json={"content": "请设计 Mock：端点 health，路由 GET /health。"
                                         "场景 default：无条件，期望 200，响应 body 包含字段 ok。"
                                         "请提交方案。"},
                       timeout=300)
            if r.status_code in (400, 429, 502, 504) and r.json().get("code") in (
                "LLM_API_KEY_MISSING", "LLM_UPSTREAM_RATE_LIMITED", "LLM_UPSTREAM_UNAVAILABLE",
                "LLM_UPSTREAM_TIMEOUT", "LLM_UPSTREAM_AUTH_FAILED", "LLM_INVALID_RESPONSE"):
                pytest.skip("LLM 不可用（未配置/上游限流），跳过")
            assert r.status_code == 200, f"chat failed: {r.text[:200]}"

            # 2. 计划展示态 DRAFT（派生：尚无 BUILD run）；submit_mock_plan 工具调用以 COMPLETED 记录在 agent-run operations
            #    （后端 AgentRunOperationStatus = RUNNING/COMPLETED/CANCELLED/FAILED）
            mp = data_of(s.get(f"{API_BASE}/api/conversations/{conv['id']}/mock-plans/latest",
                       headers=h, timeout=60))
            assert mp and mp["status"] == "DRAFT", f"plan should be DRAFT, got {mp}"
            ar = data_of(s.get(f"{API_BASE}/api/conversations/{conv['id']}/agent-runs/latest",
                       headers=h, timeout=60))
            ops = (ar or {}).get("operations") or []
            submitted = next((o for o in ops
                              if o.get("tool") == "submit_mock_plan"
                              and o.get("status") == "COMPLETED"), None)
            assert submitted, f"expected submit_mock_plan COMPLETED, ops={[(o['tool'], o['status']) for o in ops]}"

            # 3. execute（一键切 BUILD 直接落地；展示态由 BUILD run 派生）→ APPLIED
            ap = s.post(f"{API_BASE}/api/conversations/{conv['id']}/mock-plans/"
                        f"{mp['id']}/execute", headers=h, timeout=300)
            assert ap.status_code == 200, f"execute failed: {ap.text[:200]}"
            mp2 = data_of(s.get(f"{API_BASE}/api/conversations/{conv['id']}/mock-plans/latest",
                        headers=h, timeout=60))
            assert mp2["status"] == "APPLIED", f"plan should be APPLIED, got {mp2}"

            # 4. validate（L14）：随时可调，返回携带 validation 结果
            mv = s.post(f"{API_BASE}/api/conversations/{conv['id']}/mock-plans/"
                        f"{mp['id']}/validate", headers=h, timeout=120)
            assert mv.status_code == 200, f"validate failed: {mv.text[:200]}"
            mv_data = mv.json().get("data") or {}
            assert mv_data.get("validation") is not None, f"validation missing: {mv_data}"

            # 5. 端点真实生成（apply 创建资源的强验证；MockPlanView 无 applyResult 字段）
            eps = data_of(s.get(f"{API_BASE}/api/servers/{sv['id']}/endpoints", headers=h,
                        timeout=60))
            recs = eps.get("rows", eps) if isinstance(eps, dict) else eps
            assert any(e["route"].get("path") == "/health" for e in (recs or [])), \
                f"endpoint /health must exist, got {[(e['name'], e['route']) for e in (recs or [])]}"
        finally:
            s.post(f"{API_BASE}/api/servers/{sv['id']}/stop", headers=h, timeout=60)
            s.delete(f"{API_BASE}/api/servers/{sv['id']}", headers=h, timeout=60)
            s.delete(f"{API_BASE}/api/conversations/{conv['id']}", headers=h, timeout=60)
