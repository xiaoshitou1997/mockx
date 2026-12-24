# -*- coding: utf-8 -*-
"""MCP server e2e（2026-12-19 立项）：Streamable HTTP 直连 /mcp，
initialize → tools/list → tools/call 全链 + 鉴权正反例 + 工作区语义。
前提：服务已部署 m1-1219a+；API Key 经 /api/api-keys 现场创建（明文仅回一次）。
"""
import asyncio
import json
import time

import pytest
import requests as rq

from conftest import API_BASE, Api, data_of

MCP_URL = f"{API_BASE}/mcp"


def _new_key(api: Api) -> str:
    r = api.ok(api.req("POST", "/api/api-keys", json={"name": f"mcp-e2e-{int(time.time())}"}))
    return r["key"]


def _payload(r):
    """工具结果解包：isError 时抛可读文本，避免 json.loads 吃到非 JSON 诊断串。"""
    text = r.content[0].text if r.content else ""
    if getattr(r, "isError", False):
        raise RuntimeError(f"tool error: {text[:300]}")
    return json.loads(text)


def _mcp_streams(key: str):
    """mcp SDK 1.x（2025-06-18 规范）：headers 直参，流为 (read, write, session_id_getter) 三元组。"""
    from mcp.client.streamable_http import streamablehttp_client
    return streamablehttp_client(MCP_URL, headers={"X-API-Key": key}, timeout=30)


class TestMcpServer:
    """MCP 端到端：握手/工具清单/调用链/鉴权/工作区。"""

    def test_full_chain(self, e2e_api, free_port):
        from mcp import ClientSession
        from mcp.client.streamable_http import streamable_http_client

        key = _new_key(e2e_api)
        headers = {"X-API-Key": key}

        async def run():
            async with _mcp_streams(key) as (read, write, _):
                async with ClientSession(read, write) as session:
                    init = await session.initialize()
                    assert init.serverInfo.name.lower().find("mock") >= 0, f"server name: {init.serverInfo.name}"
                    tools = await session.list_tools()
                    names = {t.name for t in tools.tools}
                    expect = {"create_server", "list_servers", "delete_server",
                              "add_endpoint", "list_endpoints", "query_request_logs", "generate_mock"}
                    missing = expect - names
                    assert not missing, f"缺工具: {missing}，实际 {names}"
                    # 调用链：create → add endpoint → list → query logs
                    r = await session.call_tool("create_server", {
                        "name": f"mcp-sv-{int(time.time())}", "protocol": "HTTP",
                        "host": "0.0.0.0", "port": free_port})
                    payload = _payload(r)
                    server_id = payload["serverId"]
                    assert server_id, "create_server 应返回 serverId"
                    r2 = await session.call_tool("add_endpoint", {
                        "serverId": server_id, "name": "health",
                        "path": "/health", "method": "GET",
                        "statusCode": 200, "responseBody": '{"ok":true}'})
                    ep = _payload(r2)
                    assert ep["endpointId"], "add_endpoint 应返回 endpointId"
                    assert ep.get("sceneId"), "add_endpoint 应自动落默认场景并返回 sceneId"
                    # 场景工具链：create → list → update → delete（领域闭环）
                    r_sc = await session.call_tool("create_scene", {
                        "endpointId": ep["endpointId"], "name": "not-found-404",
                        "response": {"status_code": 404, "headers": {"Content-Type": "application/json"}, "body": {"error": "gone"}},
                        "condition": {"query_params": {"userId": "missing-user"}}, "priority": 5})
                    sc = _payload(r_sc)
                    assert sc["sceneId"], "create_scene 应返回 sceneId"
                    r_ls = await session.call_tool("list_scenes", {"endpointId": ep["endpointId"]})
                    scenes = _payload(r_ls)
                    names = {s["name"] for s in scenes}
                    assert {"health-default", "not-found-404"} <= names, f"场景应可见: {names}"
                    defaults = [s for s in scenes if s.get("isDefault")]
                    assert len(defaults) == 1, f"默认场景应恰一: {names}"
                    await session.call_tool("update_scene", {"sceneId": sc["sceneId"], "priority": 9})
                    await session.call_tool("delete_scene", {"sceneId": sc["sceneId"]})
                    after = {s["name"] for s in _payload(await session.call_tool("list_scenes", {"endpointId": ep["endpointId"]}))}
                    assert "not-found-404" not in after, "delete_scene 应生效"
                    r3 = await session.call_tool("list_endpoints", {"serverId": server_id})
                    eps = _payload(r3)
                    assert any(e["endpointId"] == ep["endpointId"] for e in eps), "端点应可见"
                    r4 = await session.call_tool("list_servers", {})
                    servers = _payload(r4)
                    assert any(s["serverId"] == server_id for s in servers), "服务应可见"
                    r5 = await session.call_tool("query_request_logs", {"serverId": server_id})
                    _payload(r5)  # 可为空列表，只验形状
                    # 清理
                    await session.call_tool("delete_server", {"serverId": server_id})
                    r6 = await session.call_tool("list_servers", {})
                    assert server_id not in [s["serverId"] for s in _payload(r6)], "删除应生效"

        asyncio.run(run())

    def test_unauthorized_rejected(self, e2e_api):
        """无密钥握手必须被拒（/mcp 在业务链 authenticated）。"""
        import httpx

        async def run():
            transport = httpx.AsyncHTTPTransport()
            async with httpx.AsyncClient(transport=transport, timeout=15) as client:
                r = await client.post(MCP_URL, json={"jsonrpc": "2.0", "id": 1, "method": "initialize",
                                                     "params": {"protocolVersion": "2025-06-18",
                                                                "capabilities": {},
                                                                "clientInfo": {"name": "anon", "version": "0"}}})
                assert r.status_code in (401, 403), f"匿名握手应 401/403，实际 {r.status_code}"

        asyncio.run(run())

    def test_tool_surface_guard(self, e2e_api, free_port, used_ports):
        from conftest import alloc_port
        rejected_port = alloc_port(used_ports)
        """mcp.tool_surface 全局形态切换（2026-12-21 裁决）：delegate 下细粒度工具被拒、只读可用；
        恢复 fine_grained 后 CRUD 即刻恢复——DB 实时生效无需重启。"""
        import os
        import psycopg2

        conn = psycopg2.connect(host=os.environ.get("MOCKX_DB_HOST", "127.0.0.1"),
                                port=int(os.environ.get("MOCKX_DB_PORT", "15432")),
                                user=os.environ.get("MOCKX_DB_USER", "infra"),
                                password=os.environ.get("MOCKX_DB_PASSWORD", ""),
                                dbname="mockx", connect_timeout=3)
        key = _new_key(e2e_api)

        async def run():
            from mcp import ClientSession
            from mcp.client.streamable_http import streamable_http_client
            async with _mcp_streams(key) as (read, write, _):
                async with ClientSession(read, write) as session:
                    await session.initialize()
                    # 细粒度常态：create_server 可用
                    sv = await session.call_tool("create_server", {
                        "name": f"mcp-surface-{int(time.time())}", "protocol": "HTTP",
                        "host": "0.0.0.0", "port": free_port})
                    sid = _payload(sv)["serverId"]
                    await session.call_tool("delete_server", {"serverId": sid})
                    # 切 delegate（DB 行，实时生效）
                    with conn, conn.cursor() as cur:
                        cur.execute("INSERT INTO system_settings (key, value, created_at, updated_at) "
                                    "VALUES ('mcp.tool_surface', 'delegate', now(), now()) "
                                    "ON CONFLICT (key) DO UPDATE SET value = 'delegate', updated_at = now()")
                    rejected = await session.call_tool("create_server", {
                        "name": "should-fail", "protocol": "HTTP", "host": "0.0.0.0", "port": rejected_port})
                    assert rejected.isError, "delegate 形态下 create_server 应被拒"
                    assert "tool surface" in " ".join(c.text for c in rejected.content if hasattr(c, "text"))
                    ok_read = await session.call_tool("list_servers", {})
                    assert not ok_read.isError, "只读工具两形态都应可用"
                    gen = await session.call_tool("generate_mock", {"serverId": sid, "requirement": "x"})
                    assert not gen.isError or "tool surface" not in " ".join(c.text for c in gen.content if hasattr(c, "text")), \
                        "delegate 形态下 generate_mock 不应被形态守卫拒绝"
                    # 恢复 fine_grained（删行回落缺省）
                    with conn, conn.cursor() as cur:
                        cur.execute("DELETE FROM system_settings WHERE key = 'mcp.tool_surface'")
                    ok = await session.call_tool("list_servers", {})
                    assert not ok.isError, "恢复后只读仍可用"

        try:
            asyncio.run(run())
        finally:
            conn.close()

    def test_generate_mock_tool(self, e2e_api, free_port):
        """generateMock 工具：真实 LLM（10-60s），方案落地为端点。模型/上游不稳时跳过。"""
        from mcp import ClientSession
        from mcp.client.streamable_http import streamable_http_client

        key = _new_key(e2e_api)
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"mcp-gen-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        sid = sv["id"] if isinstance(sv, dict) else sv

        # generate_mock 是 delegate 形态专属工具：用例自带形态状态（不依赖用例顺序，
        # 2026-12-23 实测依赖 tool_surface_guard 留行=顺序耦合、单独跑必挂）
        import os
        import psycopg2
        _conn = psycopg2.connect(host=os.environ.get("MOCKX_DB_HOST", "127.0.0.1"),
                                 port=int(os.environ.get("MOCKX_DB_PORT", "15432")),
                                 user=os.environ.get("MOCKX_DB_USER", "infra"),
                                 password=os.environ.get("MOCKX_DB_PASSWORD", ""),
                                 dbname="mockx", connect_timeout=3)
        with _conn, _conn.cursor() as _cur:
            _cur.execute("INSERT INTO system_settings (key, value, created_at, updated_at) "
                         "VALUES ('mcp.tool_surface', 'delegate', now(), now()) "
                         "ON CONFLICT (key) DO UPDATE SET value = 'delegate', updated_at = now()")

        async def run():
            async with _mcp_streams(key) as (read, write, _):
                async with ClientSession(read, write) as session:
                    await session.initialize()
                    r = await session.call_tool("generate_mock", {
                        "serverId": sid,
                        "requirement": '端点 health，路由 GET /health，场景 default 无条件返回 200，响应体 {"ok":true}'})
                    payload = _payload(r)
                    assert payload.get("planId") or payload.get("planStatus") == "NONE", payload

        try:
            asyncio.run(run())
        except Exception as exc:  # LLM 上游抖动不阻塞门禁：仅当真实 LLM 故障时跳过
            msg = str(exc)
            if any(word in msg for word in ("112001", "112004", "112005", "112006", "112007", "112008", "upstream-unavailable", "llm.upstream",
                                            "timeout", "timed out", "Connection", "429")):
                pytest.skip(f"LLM 上游不稳，跳过: {msg[:120]}")
            raise
        finally:
            with _conn, _conn.cursor() as _cur:
                _cur.execute("DELETE FROM system_settings WHERE key = 'mcp.tool_surface'")
            _conn.close()
            e2e_api.req("DELETE", f"/api/servers/{sid}")
