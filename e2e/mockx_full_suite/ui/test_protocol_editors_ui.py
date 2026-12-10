# -*- coding: utf-8 -*-
"""UI：8 协议端点路由编辑器 + 场景按协议分版编辑器（EP-08 / SCN-10 收口）。

批次 3 曾人工走查全部协议编辑器；本文件沉淀为自动化断言：
- 端点对话框（EP-08）：每协议专属路由字段出现；他协议专属字段互斥不出现；
  SNMP PDU 类型下拉含 TRAP/INFORM（2026-09-17 新能力，锁住选项集）
- 场景对话框（SCN-10）：每协议"匹配请求"区 + "响应"区编辑器标签与
  wire 层契约一一对应（以中文界面渲染出的可见文案为锚点；未收录 i18n 的
  按硬编码英文原文断言，如 "Response payload"）

锚点：标签均为可见文案（中文词条或硬编码英文原文），不依赖 class 名。
"""
import pytest

from conftest import WIRE_HOST, WEB

PREFIX = "E2E-ED-"

# 每协议：端点 route 种子 / 端点对话框应见标签 / 场景对话框应见标签
EDITORS = {
    "HTTP": {
        "route": {"method": "GET", "path": "/demo"},
        "endpoint": ["接口", "方法", "路径", "查询参数", "请求头", "请求体属性",
                     "响应体属性", "请求契约", "响应契约", "响应模式"],
        "scene": ["匹配请求", "查询参数", "请求体字段", "状态码", "响应头", "响应体字段"],
    },
    "SNMP": {
        "route": {"pdu_type": "GET", "oid": "1.3.6.1.2.1.1.3.0"},
        "endpoint": ["PDU 类型", "OID", "响应模式"],
        "scene": ["匹配请求", "请求字段", "值类型", "错误状态"],
    },
    "DIAMETER": {
        "route": {"command_code": 272, "application_id": 4},
        "endpoint": ["命令代码", "应用 ID", "响应模式"],
        "scene": ["匹配请求", "请求 AVP", "Result-Code", "AVPs"],
    },
    "COAP": {
        "route": {"method": "GET", "path": "/sensors"},
        "endpoint": ["路径", "响应模式"],
        "scene": ["匹配请求", "请求字段", "状态码", "响应体"],
    },
    "SMPP": {
        "route": {"command_id": "submit_sm"},
        "endpoint": ["SMPP 命令", "响应模式"],
        "scene": ["匹配请求", "SMPP 请求字段", "命令状态", "消息 ID", "TLVs",
                  "下行 deliver_sm 队列"],
    },
    "LDAP": {
        "route": {"operation": "search"},
        "endpoint": ["LDAP 操作", "响应模式"],
        # 匹配区已接线 LDAP 专用词条（2026-09-17 修复：此前回落英文 Request fields）
        "scene": ["匹配请求", "LDAP 请求字段", "结果码", "搜索条目"],
    },
    "RADIUS": {
        "route": {"code": "Access-Request"},
        "endpoint": ["RADIUS 报文类型", "响应模式"],
        "scene": ["匹配请求", "请求属性", "响应码", "回复消息", "响应属性"],
    },
    "WEBSOCKET": {
        "route": {"path": "/ws"},
        "endpoint": ["路径", "响应模式"],
        "scene": ["匹配请求", "载荷字段", "响应载荷", "回复发送者"],
    },
}

# 单协议专属的端点对话框标签 → 所属协议（互斥断言：当前协议对话框不得出现他协议专属标签）
EXCLUSIVE = {
    "接口": {"HTTP"}, "方法": {"HTTP", "COAP"}, "查询参数": {"HTTP"}, "请求体属性": {"HTTP"}, "响应体属性": {"HTTP"},
    "PDU 类型": {"SNMP"}, "OID": {"SNMP"},
    "命令代码": {"DIAMETER"}, "应用 ID": {"DIAMETER"},
    "SMPP 命令": {"SMPP"},
    "LDAP 操作": {"LDAP"},
    "RADIUS 报文类型": {"RADIUS"},
}


def seed_server(api, protocol, port):
    return api.ok(api.req("POST", "/api/servers", json={
        "name": f"{PREFIX}{protocol}-{port}", "protocol": protocol,
        "host": "0.0.0.0", "port": port, "tlsEnabled": False}))


def seed_endpoint(api, sid, protocol, route):
    body = {"name": f"ep-{protocol.lower()}", "route": route}
    if protocol == "HTTP":
        # 场景对话框 SchemaValueFields 在无字段时只渲染占位文案 → 种上 schema 使分区标签可见
        body["requestSchema"] = {
            "queryParams": [{"name": "q", "type": "string"}],
            "headers": [],
            "body": {"required": False, "properties": [{"name": "amount", "type": "number"}]},
        }
        body["responseSchema"] = {
            "body": {"required": False, "properties": [{"name": "ok", "type": "boolean"}]},
        }
    return api.ok(api.req("POST", f"/api/servers/{sid}/endpoints", json=body))


class TestProtocolEditors:
    @pytest.mark.parametrize("protocol", list(EDITORS), ids=lambda p: p.lower())
    def test_endpoint_and_scene_editors_per_protocol(self, ui, e2e_api, free_port, protocol):
        page = ui
        spec = EDITORS[protocol]
        sv = seed_server(e2e_api, protocol, free_port)
        ep = seed_endpoint(e2e_api, sv["id"], protocol, spec["route"])

        # ---- 端点对话框（EP-08）----
        page.goto(f"{WEB}/servers/{sv['id']}", wait_until="networkidle")
        page.wait_for_timeout(1000)
        page.get_by_role("button", name="新建端点").first.click()
        dlg = page.locator("[role=dialog]")
        dlg.wait_for(timeout=5000)
        text = dlg.inner_text()
        missing = [x for x in spec["endpoint"] if x not in text]
        assert not missing, f"{protocol} 端点对话框缺字段标签: {missing}"
        leaked = [label for label, owners in EXCLUSIVE.items() if protocol not in owners and label in text]
        assert not leaked, f"{protocol} 端点对话框混入他协议字段: {leaked}"

        # SNMP PDU 类型选项集（含新能力 TRAP/INFORM）——点 Select 本体展开菜单
        if protocol == "SNMP":
            dlg.locator(".MuiSelect-select").first.click()
            page.wait_for_timeout(400)
            for pdu in ["GET", "GETNEXT", "SET", "GETBULK", "TRAP", "INFORM"]:
                assert page.get_by_role("option", name=pdu, exact=True).is_visible(), f"PDU 选项缺 {pdu}"
            page.keyboard.press("Escape")
            page.wait_for_timeout(400)
        page.keyboard.press("Escape")
        page.wait_for_timeout(400)

        # ---- 场景对话框（SCN-10）----
        page.goto(f"{WEB}/endpoints/{ep['id']}", wait_until="networkidle")
        page.wait_for_timeout(1000)
        page.get_by_role("button", name="新建场景").first.click()
        dlg = page.locator("[role=dialog]")
        dlg.wait_for(timeout=5000)
        text = dlg.inner_text()
        missing = [x for x in spec["scene"] if x not in text]
        assert not missing, f"{protocol} 场景对话框缺编辑器标签: {missing}"
        page.keyboard.press("Escape")

    def test_snapshot_protocol_restart_hint_while_running(self, ui, e2e_api, free_port):
        """快照协议（CoAP/SNMP）运行中编辑必须显式提示「需重启生效」；未运行不提示
        （业务审计 2026-12-10：改了配置不生效=用户以为平台坏了，头号「用不了」体验）。"""
        page = ui
        sv = seed_server(e2e_api, "COAP", free_port)
        seed_endpoint(e2e_api, sv["id"], "COAP", EDITORS["COAP"]["route"])
        try:
            # 未运行：无提示（改动即时生效语义，无需重启）
            page.goto(f"{WEB}/servers/{sv['id']}", wait_until="networkidle")
            page.wait_for_timeout(800)
            page.get_by_role("button", name="新建端点").first.click()
            dlg = page.locator("[role=dialog]")
            dlg.wait_for(timeout=5000)
            assert "需重启" not in dlg.inner_text(), "未运行时不应出现重启提示"
            page.keyboard.press("Escape")
            page.wait_for_timeout(400)
            # 运行中：显式提示
            e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
            page.wait_for_timeout(800)
            page.goto(f"{WEB}/servers/{sv['id']}", wait_until="networkidle")
            page.wait_for_timeout(1200)
            page.get_by_role("button", name="新建端点").first.click()
            dlg = page.locator("[role=dialog]")
            dlg.wait_for(timeout=5000)
            assert "需重启服务器后生效" in dlg.inner_text(), "运行中快照协议编辑必须提示需重启生效"
            page.keyboard.press("Escape")
        finally:
            e2e_api.req("DELETE", f"/api/servers/{sv['id']}")
