# -*- coding: utf-8 -*-
"""Server 全生命周期：创建/编辑/查询/启停/克隆/导入导出/删除 + 校验与边界。"""
import time

import pytest

from conftest import MOCK_PROTOCOLS, alloc_port

PREFIX = "E2E-"


def make_server(api, name, protocol="HTTP", port=None, **extra):
    body = {
        "name": name,
        "description": "e2e auto",
        "environment": "DEVELOPMENT",
        "tags": ["e2e"],
        "protocol": protocol,
        "host": "127.0.0.1",
        "port": port,
        "tlsEnabled": False,
    }
    body.update(extra)
    r = api.req("POST", "/api/servers", json=body)
    return api.ok(r, f"create server {name}")


def get_server(api, sid):
    return api.ok(api.req("GET", f"/api/servers/{sid}"), f"get {sid}")


def delete_server(api, sid):
    try:
        api.req("POST", f"/api/servers/{sid}/stop")
    except Exception:
        pass
    return api.ok(api.req("DELETE", f"/api/servers/{sid}"), f"delete {sid}")


def wait_status(api, sid, want, tries=30, delay=0.5):
    d = {}
    for _ in range(tries):
        d = get_server(api, sid)
        if d.get("status") == want:
            return d
        time.sleep(delay)
    return d


def list_items(api, **params):
    d = api.ok(api.req("GET", "/api/servers", params=params or None), "list servers")
    items = d.get("rows") if isinstance(d, dict) else d
    return items or []


class TestServerCrud:
    def test_create_http_server(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}crud-http-{free_port}", port=free_port)
        assert sv["protocol"] == "HTTP"
        assert sv["port"] == free_port
        delete_server(e2e_api, sv["id"])

    @pytest.mark.parametrize("protocol", MOCK_PROTOCOLS)
    def test_create_each_protocol(self, e2e_api, free_port, protocol):
        sv = make_server(e2e_api, f"{PREFIX}crud-{protocol.lower()}-{free_port}",
                         protocol=protocol, port=free_port)
        assert sv["protocol"] == protocol
        delete_server(e2e_api, sv["id"])

    def test_create_removed_protocol_mqtt_rejected(self, e2e_api, free_port):
        # V2.8 协议范围收敛：MQTT 已移出白名单，创建须显式 400（PROTOCOL_NOT_SUPPORTED）
        r = e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}mqtt-reject-{free_port}", "protocol": "MQTT",
            "host": "127.0.0.1", "port": free_port, "tlsEnabled": False})
        assert r.status_code == 400
        assert r.json()["code"] == "PROTOCOL_NOT_SUPPORTED"

    def test_create_unknown_protocol_rejected(self, e2e_api, free_port):
        r = e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}unknown-proto-{free_port}", "protocol": "X400",
            "host": "127.0.0.1", "port": free_port, "tlsEnabled": False})
        assert r.status_code == 400
        assert r.json()["code"] == "PROTOCOL_NOT_SUPPORTED"

    def test_create_duplicate_name_rejected_409(self, e2e_api, free_port):
        name = f"{PREFIX}dup-{free_port}"
        sv = make_server(e2e_api, name, port=free_port)
        r = e2e_api.req("POST", "/api/servers", json={
            "name": name, "protocol": "HTTP", "host": "127.0.0.1",
            "port": free_port + 100, "tlsEnabled": False
        })
        assert r.status_code == 409
        assert r.json()["code"] == "SERVER_NAME_EXISTS"
        delete_server(e2e_api, sv["id"])

    def test_create_duplicate_port_rejected_409(self, e2e_api, free_port):
        s1 = make_server(e2e_api, f"{PREFIX}dport-a-{free_port}", port=free_port)
        r = e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}dport-b-{free_port}", "protocol": "HTTP",
            "host": "127.0.0.1", "port": free_port, "tlsEnabled": False
        })
        assert r.status_code == 409
        assert r.json()["code"] == "PORT_IN_USE"
        delete_server(e2e_api, s1["id"])

    def test_create_invalid_protocol_rejected(self, e2e_api, free_port):
        r = e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}badproto", "protocol": "GOPHER",
            "host": "127.0.0.1", "port": free_port
        })
        assert r.status_code in (400, 403, 404, 500)

    def test_create_port_out_of_range_rejected(self, e2e_api):
        rejected = False
        for bad in (0, 65536, -1, 99999999):
            r = e2e_api.req("POST", "/api/servers", json={
                "name": f"{PREFIX}badport", "protocol": "HTTP",
                "host": "127.0.0.1", "port": bad
            })
            if r.status_code != 200 or r.json().get("code") != "OK":
                rejected = True
            else:
                delete_server(e2e_api, r.json()["data"]["id"])
        assert rejected, "at least one invalid port must be rejected"

    def test_update_server(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}upd-{free_port}", port=free_port)
        r = e2e_api.req("PUT", f"/api/servers/{sv['id']}", json={
            "name": f"{PREFIX}upd2-{free_port}", "description": "updated",
            "environment": "TEST", "tags": ["e2e", "upd"],
            "protocol": "HTTP", "host": "127.0.0.1",
            "port": free_port, "tlsEnabled": False
        })
        e2e_api.ok(r, "update")
        got = get_server(e2e_api, sv["id"])
        assert got["name"] == f"{PREFIX}upd2-{free_port}"
        assert got["description"] == "updated"
        assert got["environment"] == "TEST"
        delete_server(e2e_api, sv["id"])

    def test_get_missing_server(self, e2e_api):
        r = e2e_api.req("GET", "/api/servers/999999")
        assert r.status_code == 404 or (r.status_code == 200 and r.json()["code"] != "OK")

    def test_delete_missing_server(self, e2e_api):
        r = e2e_api.req("DELETE", "/api/servers/999999")
        assert r.status_code in (200, 404)
        if r.status_code == 200:
            assert r.json()["code"] != "OK"


class TestServerLifecycle:
    def test_start_stop_http(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}life-http-{free_port}", port=free_port)
        sid = sv["id"]
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sid}/start"), "start")
        d = wait_status(e2e_api, sid, "RUNNING")
        assert d["status"] == "RUNNING", f"expected RUNNING, got {d.get('status')}"
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sid}/health"), "health noop") \
            if False else None
        h = e2e_api.req("GET", f"/api/servers/{sid}/health")
        assert h.status_code == 200
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sid}/stop"), "stop")
        d = wait_status(e2e_api, sid, "STOPPED")
        assert d["status"] == "STOPPED", f"expected STOPPED, got {d.get('status')}"
        delete_server(e2e_api, sid)

    def test_restart_http(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}restart-{free_port}", port=free_port)
        sid = sv["id"]
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sid}/start"), "start")
        wait_status(e2e_api, sid, "RUNNING")
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sid}/restart"), "restart")
        d = wait_status(e2e_api, sid, "RUNNING")
        assert d["status"] == "RUNNING"
        delete_server(e2e_api, sid)

    def test_stop_idle_server(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}idle-{free_port}", port=free_port)
        r = e2e_api.req("POST", f"/api/servers/{sv['id']}/stop")
        assert r.status_code in (200, 400, 409)
        delete_server(e2e_api, sv["id"])

    def test_start_conflicting_port_rejected_at_create(self, e2e_api, free_port):
        # 同端口第二个 Server 在创建时即被拒绝（409/42002），同端口不可能并存
        s1 = make_server(e2e_api, f"{PREFIX}conf-a-{free_port}", port=free_port)
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{s1['id']}/start"), "start first")
        wait_status(e2e_api, s1["id"], "RUNNING")
        r = e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}conf-b-{free_port}", "protocol": "HTTP",
            "host": "127.0.0.1", "port": free_port, "tlsEnabled": False
        })
        assert r.status_code == 409
        assert r.json()["code"] == "PORT_IN_USE"
        delete_server(e2e_api, s1["id"])


class TestServerClone:
    def test_clone_copies_config(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}clone-src-{free_port}", port=free_port,
                         description="clone me")
        d = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/clone"), "clone")
        clone_id = d["id"] if isinstance(d, dict) and "id" in d else d
        got = get_server(e2e_api, clone_id)
        assert got["description"] == "clone me"
        assert got["protocol"] == sv["protocol"]
        delete_server(e2e_api, sv["id"])
        delete_server(e2e_api, clone_id)

    def test_clone_missing_server(self, e2e_api):
        r = e2e_api.req("POST", "/api/servers/999999/clone")
        assert r.status_code == 404 or (r.status_code == 200 and r.json()["code"] != "OK")


class TestServerExportImport:
    def test_export_shape(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}exp-{free_port}", port=free_port)
        d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/export"), "export")
        # ServerExportView = {server: {...}, endpoints: [...]}
        assert d["server"]["name"]
        assert d["server"]["protocol"] == "HTTP"
        assert isinstance(d["endpoints"], list)
        delete_server(e2e_api, sv["id"])

    def test_import_round_trip(self, e2e_api, free_port):
        sv = make_server(e2e_api, f"{PREFIX}imp-{free_port}", port=free_port,
                         description="to import")
        payload = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/export"))
        r2 = e2e_api.req("POST", "/api/servers/import", json=payload)
        if r2.status_code == 200 and r2.json().get("code") == "OK":
            imported = r2.json()["data"]
            iid = imported["id"] if isinstance(imported, dict) and "id" in imported else imported
            delete_server(e2e_api, iid)
        else:
            # 端口/名称冲突被拒绝也算合理行为，但必须是显式错误
            assert r2.json().get("code") != "OK"
        delete_server(e2e_api, sv["id"])

    def test_import_malformed_rejected(self, e2e_api):
        # 实测：畸形导入返回 500/50000（后端未做前置校验，行为如实记录）
        r = e2e_api.req("POST", "/api/servers/import", json={"garbage": True})
        assert r.status_code in (400, 500)
        assert r.json().get("code") != "OK"

    def test_import_removed_protocol_mqtt_rejected(self, e2e_api, free_port):
        # V2.8 协议范围收敛：MQTT 导入须显式 400（PROTOCOL_NOT_SUPPORTED），不得静默重建
        payload = {"server": {
            "name": f"{PREFIX}mqtt-imp-{free_port}", "protocol": "MQTT",
            "host": "127.0.0.1", "port": free_port, "tlsEnabled": False},
            "endpoints": []}
        r = e2e_api.req("POST", "/api/servers/import", json=payload)
        assert r.status_code == 400
        assert r.json()["code"] == "PROTOCOL_NOT_SUPPORTED"

    def test_import_empty_rejected(self, e2e_api):
        r = e2e_api.req("POST", "/api/servers/import", json={})
        assert r.status_code in (400, 500)
        assert r.json().get("code") != "OK"


class TestServerFilters:
    def test_list_filter_by_protocol(self, e2e_api, used_ports):
        # 端口从池中动态分配（规范「测试」规则 7：不硬编码端口，避免并行套件撞车）
        ids = []
        for proto in ("HTTP", "COAP"):
            port = alloc_port(used_ports)
            ids.append(make_server(e2e_api, f"{PREFIX}filt-{proto}",
                                   protocol=proto, port=port)["id"])
        items = list_items(e2e_api, protocol="COAP")
        assert items, "filtered list should not be empty"
        assert all(x["protocol"] == "COAP" for x in items)
        for i in ids:
            delete_server(e2e_api, i)

    def test_list_search_by_name(self, e2e_api, used_ports):
        tag_name = f"{PREFIX}searchme-xyz"
        sid = make_server(e2e_api, tag_name, port=alloc_port(used_ports))["id"]
        items = list_items(e2e_api, keyword="searchme-xyz")
        assert any(x["id"] == sid for x in items), "search should find created server"
        delete_server(e2e_api, sid)
