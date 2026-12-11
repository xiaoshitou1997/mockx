# -*- coding: utf-8 -*-
"""字段长度三口径回归防护：前端 maxLength = API @Size = 明文语义上限，DB 列宽独立。

2026-12-11 三口径全实体审计：server/endpoint/scene/conversation/template/attachment/
workspace/role 等建改 DTO 补齐 @Size 后，超长明文必须 400 校验错，而不是穿过校验层
落到 DB 异常 500。超限各取 1 例 + 边界整 1 例（必须放行），防止约束回潮。
"""
import time

from conftest import alloc_port

PREFIX = "E2E-FLEN-"


def make_server(api, name, port=None, **extra):
    body = {
        "name": name,
        "description": "e2e flen",
        "environment": "DEVELOPMENT",
        "tags": ["e2e"],
        "protocol": "HTTP",
        "host": "0.0.0.0",
        "port": port,
        "tlsEnabled": False,
    }
    body.update(extra)
    return api.req("POST", "/api/servers", json=body)


def make_endpoint(api, sid, name):
    return api.req("POST", f"/api/servers/{sid}/endpoints",
                   json={"name": name, "route": {"method": "GET", "path": "/flen"}})


def stamp():
    return str(int(time.time()))


def name_at(length):
    """唯一且恰好 length 字符的名称：时间戳保证重跑不撞唯一约束。"""
    suffix = f"{PREFIX}{stamp()}-"
    return suffix + "名" * (length - len(suffix))


class TestServerFieldLimits:
    def test_server_name_129_rejected(self, e2e_api, free_port):
        r = make_server(e2e_api, name_at(129), free_port)
        assert r.status_code == 400, f"129 字符名应 400，实际 {r.status_code}: {r.text[:160]}"

    def test_server_name_128_accepted(self, e2e_api, free_port):
        sv = e2e_api.ok(make_server(e2e_api, name_at(128), free_port), "128 字符名边界放行")
        e2e_api.req("DELETE", f"/api/servers/{sv['id']}")

    def test_server_description_2001_rejected(self, e2e_api, free_port):
        r = make_server(e2e_api, f"{PREFIX}desc-{stamp()}", free_port, description="d" * 2001)
        assert r.status_code == 400, f"description 2001 应 400，实际 {r.status_code}"

    def test_server_host_256_rejected(self, e2e_api, free_port):
        r = make_server(e2e_api, f"{PREFIX}host-{stamp()}", free_port, host="h" * 256)
        assert r.status_code == 400, f"host 256 应 400，实际 {r.status_code}"

    def test_server_tags_count_33_rejected(self, e2e_api, free_port):
        r = make_server(e2e_api, f"{PREFIX}tagcnt-{stamp()}", free_port,
                        tags=[f"t{i}" for i in range(33)])
        assert r.status_code == 400, f"33 个标签应 400，实际 {r.status_code}"

    def test_server_tag_length_65_rejected(self, e2e_api, free_port):
        r = make_server(e2e_api, f"{PREFIX}taglen-{stamp()}", free_port, tags=["长" * 65])
        assert r.status_code == 400, f"65 字符标签应 400，实际 {r.status_code}"


class TestEndpointSceneFieldLimits:
    def test_endpoint_name_129_rejected(self, e2e_api, free_port):
        sv = e2e_api.ok(make_server(e2e_api, f"{PREFIX}ep-{stamp()}", free_port))
        r = make_endpoint(e2e_api, sv["id"], "名" * 129)
        assert r.status_code == 400, f"端点名 129 应 400，实际 {r.status_code}"
        ok = e2e_api.ok(make_endpoint(e2e_api, sv["id"], "名" * 128), "端点名 128 边界放行")
        assert ok["name"] == "名" * 128
        e2e_api.req("DELETE", f"/api/servers/{sv['id']}")

    def test_scene_name_129_rejected(self, e2e_api, free_port):
        sv = e2e_api.ok(make_server(e2e_api, f"{PREFIX}sc-{stamp()}", free_port))
        ep = e2e_api.ok(make_endpoint(e2e_api, sv["id"], "flen-scene"))
        r = e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes",
                        json={"name": "名" * 129, "responsePayload": {"status": 200}})
        assert r.status_code == 400, f"场景名 129 应 400，实际 {r.status_code}"
        ok = e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes",
                                    json={"name": "名" * 128, "responsePayload": {"status": 200}}),
                        "场景名 128 边界放行")
        assert ok["name"] == "名" * 128
        e2e_api.req("DELETE", f"/api/servers/{sv['id']}")


class TestConversationTemplateFieldLimits:
    def test_conversation_title_129_rejected(self, e2e_api, free_port):
        sv = e2e_api.ok(make_server(e2e_api, f"{PREFIX}conv-{stamp()}", free_port))
        r = e2e_api.req("POST", f"/api/servers/{sv['id']}/conversations",
                        json={"title": "名" * 129})
        assert r.status_code == 400, f"对话标题 129 应 400，实际 {r.status_code}"
        c = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/conversations",
                                   json={"title": "名" * 128}), "对话标题 128 边界放行")
        e2e_api.req("POST", f"/api/conversations/{c['id']}/archive")
        e2e_api.req("DELETE", f"/api/servers/{sv['id']}")

    def test_role_description_256_rejected(self, admin_api):
        r = admin_api.req("POST", "/api/roles",
                          json={"name": f"{PREFIX}role-{stamp()}", "description": "d" * 256})
        assert r.status_code == 400, f"角色描述 256 应 400，实际 {r.status_code}"
        ok = admin_api.ok(admin_api.req("POST", "/api/roles",
                                        json={"name": f"{PREFIX}role-{stamp()}", "description": "d" * 255}),
                          "角色描述 255 边界放行")
        admin_api.req("DELETE", f"/api/roles/{ok['id']}")

    def test_api_key_name_65_rejected(self, admin_api):
        r = admin_api.req("POST", "/api/api-keys", json={"name": "k" * 65})
        assert r.status_code == 400, f"Key 名 65 应 400，实际 {r.status_code}"
