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

    def test_full_chain(self, e2e_api):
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
                        "host": "0.0.0.0", "port": 18101})
                    payload = _payload(r)
                    server_id = payload["serverId"]
                    assert server_id, "create_server 应返回 serverId"
                    r2 = await session.call_tool("add_endpoint", {
                        "serverId": server_id, "name": "health",
                        "path": "/health", "method": "GET",
                        "statusCode": 200, "responseBody": '{"ok":true}'})
                    ep = _payload(r2)
                    assert ep["endpointId"], "add_endpoint 应返回 endpointId"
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

    def test_generate_mock_tool(self, e2e_api, free_port):
        """generateMock 工具：真实 LLM（10-60s），方案落地为端点。模型/上游不稳时跳过。"""
        from mcp import ClientSession
        from mcp.client.streamable_http import streamable_http_client

        key = _new_key(e2e_api)
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"mcp-gen-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        sid = sv["id"] if isinstance(sv, dict) else sv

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
            e2e_api.req("DELETE", f"/api/servers/{sid}")
