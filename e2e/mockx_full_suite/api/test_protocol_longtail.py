# -*- coding: utf-8 -*-
"""协议 wire 级长尾（PROTO-03/05/08/09，对照 TEST_CASES.md）。

旧套件只做非 HTTP 协议的控制面 CRUD；本文件用真实协议客户端打 wire 层：
- SNMP（pysnmp 7）：GET / GETNEXT / GETBULK / SET（路由键为 pdu_type）
- CoAP（aiocoap）：GET/POST/PUT/DELETE + Observe 周期通知（responsePayload.observe）
- LDAP（ldap3）：bind 成功/失败（result_code 0/49）、search 返回 entries
- RADIUS（pyrad，shared secret 默认 testing123）：Access-Accept/Reject、Accounting-Response

前置依赖：pip install pysnmp aiocoap ldap3 pyrad
"""
import asyncio
import json
import threading
import time

import pytest
import requests as rq

from conftest import WIRE_HOST, API_BASE

PREFIX = "E2E-"


# ---------------- 复用套件约定的助手 ----------------

def create_server(api, name, protocol, port):
    return api.ok(api.req("POST", "/api/servers", json={
        "name": name, "protocol": protocol,
        "host": "0.0.0.0", "port": port, "tlsEnabled": False}), f"create {name}")


def make_endpoint(api, sid, name, route, **extra):
    body = {"name": name, "route": route}
    body.update(extra)
    return api.ok(api.req("POST", f"/api/servers/{sid}/endpoints", json=body),
                  f"create endpoint {name}")


def make_scene(api, eid, name, condition=None, payload=None, priority=0):
    return api.ok(api.req("POST", f"/api/endpoints/{eid}/scenes", json={
        "name": name, "condition": condition, "priority": priority,
        "responsePayload": payload}), f"create scene {name}")


def start_server(api, sid):
    api.ok(api.req("POST", f"/api/servers/{sid}/start"), "start")
    for _ in range(30):
        d = api.ok(api.req("GET", f"/api/servers/{sid}"))
        if d.get("status") == "RUNNING":
            return d
        time.sleep(0.5)
    raise AssertionError("server not RUNNING after start")


def teardown_server(api, sid):
    try:
        api.req("POST", f"/api/servers/{sid}/stop")
    except Exception:
        pass
    try:
        api.req("DELETE", f"/api/servers/{sid}")
    except Exception:
        pass


def wait_port_listening(port, timeout=10):
    import socket
    for _ in range(timeout * 2):
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
            s.settimeout(0.5)
            if s.connect_ex((WIRE_HOST, port)) == 0:
                return True
        time.sleep(0.5)
    return False


# ---------------- SNMP ----------------
# pysnmp 7.x 仅保留 asyncio API；同步用 asyncio.run 包装。

def _snmp_engine_deps():
    from pysnmp.hlapi.v3arch.asyncio.auth import CommunityData
    from pysnmp.hlapi.v3arch.asyncio.cmdgen import SnmpEngine, ObjectType, bulk_cmd, get_cmd, set_cmd
    from pysnmp.hlapi.v3arch.asyncio.context import ContextData
    from pysnmp.hlapi.v3arch.asyncio.transport import UdpTransportTarget
    from pysnmp.smi.rfc1902 import ObjectIdentity
    return CommunityData, ContextData, ObjectIdentity, ObjectType, SnmpEngine, UdpTransportTarget, get_cmd, set_cmd, bulk_cmd


class TestSnmpWire:
    def _setup(self, e2e_api, free_port, scenes):
        sv = create_server(e2e_api, f"{PREFIX}snmp-wire-{free_port}", "SNMP", free_port)
        # SNMP 路由键为 pdu_type（SnmpCommandResponder.accepts 检查 route.pdu_type）
        ep = make_endpoint(e2e_api, sv["id"], "sys", {"pdu_type": "GET", "oid": "1.3.6.1.2.1.1.5.0"})
        for name, cond, payload in scenes:
            make_scene(e2e_api, ep["id"], name, cond, payload)
        start_server(e2e_api, sv["id"])
        return sv

    def test_snmp_get_wire(self, e2e_api, free_port):
        # 响应契约：单 varbind {type, value}（SnmpCommandResponder:256-257；旧套件 control-plane 的
        # "varbinds" 键是死配置，wire 层从不读取）
        sv = self._setup(e2e_api, free_port, [
            ("name", None, {"type": "octetstring", "value": "mock-device"})])
        try:
            CommunityData, ContextData, ObjectIdentity, ObjectType, SnmpEngine, UdpTransportTarget, get_cmd, _, _ = \
                _snmp_engine_deps()

            async def _get():
                tgt = await UdpTransportTarget.create((WIRE_HOST, free_port), timeout=3, retries=1)
                ei, es, eidx, binds = await get_cmd(
                    SnmpEngine(), CommunityData("public"), tgt,
                    ContextData(), ObjectType(ObjectIdentity("1.3.6.1.2.1.1.5.0")))
                return ei, es, eidx, binds

            ei, es, eidx, binds = asyncio.run(_get())
            assert not ei and not es, f"snmp get error: {ei or es}"
            oid, val = binds[0]
            assert str(oid) == "1.3.6.1.2.1.1.5.0"
            assert str(val) == "mock-device"
        finally:
            teardown_server(e2e_api, sv["id"])

    def test_snmp_set_wire(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}snmp-set-{free_port}", "SNMP", free_port)
        try:
            ep = make_endpoint(e2e_api, sv["id"], "set", {"pdu_type": "SET", "oid": "1.3.6.1.2.1.1.5.0"})
            make_scene(e2e_api, ep["id"], "ok", None,
                       {"type": "octetstring", "value": "renamed"})
            start_server(e2e_api, sv["id"])
            CommunityData, ContextData, ObjectIdentity, ObjectType, SnmpEngine, UdpTransportTarget, _, set_cmd, _ = \
                _snmp_engine_deps()
            from pysnmp.proto import rfc1902

            async def _set():
                tgt = await UdpTransportTarget.create((WIRE_HOST, free_port), timeout=3, retries=1)
                ei, es, eidx, binds = await set_cmd(
                    SnmpEngine(), CommunityData("public"), tgt,
                    ContextData(), ObjectType(ObjectIdentity("1.3.6.1.2.1.1.5.0"), rfc1902.OctetString("renamed")))
                return ei, es, eidx, binds

            ei, es, eidx, binds = asyncio.run(_set())
            assert not ei and not es, f"snmp set error: {ei or es}"
            assert str(binds[0][1]) == "renamed"
        finally:
            teardown_server(e2e_api, sv["id"])

    def test_snmp_getbulk_wire(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}snmp-bulk-{free_port}", "SNMP", free_port)
        try:
            ep = make_endpoint(e2e_api, sv["id"], "walk", {"pdu_type": "GETBULK", "oid": "1.3.6.1.2.1.1"})
            make_scene(e2e_api, ep["id"], "bulk", None,
                       {"type": "octetstring", "value": "b1"})
            start_server(e2e_api, sv["id"])
            CommunityData, ContextData, ObjectIdentity, ObjectType, SnmpEngine, UdpTransportTarget, _, _, bulk_cmd = \
                _snmp_engine_deps()

            async def _bulk():
                tgt = await UdpTransportTarget.create((WIRE_HOST, free_port), timeout=3, retries=1)
                # pysnmp 7 bulk_cmd 返回 4 元组（v6 为 5 元组，末位为重复请求 binds）
                res = await bulk_cmd(
                    SnmpEngine(), CommunityData("public"), tgt,
                    ContextData(), 0, 2, ObjectType(ObjectIdentity("1.3.6.1.2.1.1")))
                ei, es, eidx, binds = res[0], res[1], res[2], res[3]
                return ei, es, eidx, binds

            ei, es, eidx, binds = asyncio.run(_bulk())
            assert not ei and not es, f"snmp bulk error: {ei or es}"
            values = {str(oid): str(val) for oid, val in binds}
            assert len(values) >= 1, f"bulk binds: {values}"
        finally:
            teardown_server(e2e_api, sv["id"])


# ---------------- CoAP ----------------
# 2026-12-22 48（Windows+WSL relay）定性：relay 改写 UDP 回包源端口（18119→65281），
# aiocoap 按对端地址匹配请求上下文而丢响应（同 ctx 三连发也超时）；原始 socket 不校验
# 源端口（token/MID 在包内），与 libcoap CLI 等宽松客户端同口径，故 CoAP 断言走原始 socket。

_COAP_METHOD_CODE = {"GET": 1, "POST": 2, "PUT": 3, "DELETE": 4}


def _coap_encode(method_code, path_parts, payload=None, observe=False, token=b""):
    import struct
    mid = int(time.time() * 1000) & 0xFFFF
    options = b""
    delta_acc = 0
    if observe:
        options += bytes([0x61, 0x00])   # Observe(6)=0：delta=6 len=1
        delta_acc = 6
    for part in path_parts:              # Uri-Path(11)
        pb = part.encode()
        d = 11 - delta_acc
        options += bytes([(d << 4) | len(pb)]) + pb
        delta_acc = 11
    body = bytes([0x40 | len(token), method_code]) + struct.pack(">H", mid) + token + options
    if payload is not None:
        body += b"\xff" + json.dumps(payload).encode()
    return body


def _coap_decode(data):
    import struct
    b0, code, mid = data[0], data[1], struct.unpack(">H", data[2:4])[0]
    tkl = b0 & 0x0F
    token = data[4:4 + tkl]
    pos = 4 + tkl
    observe_val = None
    delta_acc = 0
    while pos < len(data) and data[pos] != 0xFF:
        byte = data[pos]
        pos += 1
        d, l = byte >> 4, byte & 0x0F
        if d == 13:
            d = data[pos] + 13
            pos += 1
        elif d == 14:
            d = struct.unpack(">H", data[pos:pos + 2])[0] + 269
            pos += 2
        if l == 13:
            l = data[pos] + 13
            pos += 1
        elif l == 14:
            l = struct.unpack(">H", data[pos:pos + 2])[0] + 269
            pos += 2
        delta_acc += d
        val = data[pos:pos + l]
        pos += l
        if delta_acc == 6:
            observe_val = int.from_bytes(val, "big") if val else 0
    payload = data[pos + 1:].decode("utf-8", "replace") if pos < len(data) and data[pos] == 0xFF else ""
    return {"type": b0 >> 4, "code": code, "mid": mid, "token": token,
            "observe": observe_val, "payload": payload}


def _coap_request(port, method, path, payload=None, timeout=6):
    import socket
    parts = [p for p in path.split("/") if p]
    req = _coap_encode(_COAP_METHOD_CODE[method], parts, payload=payload)
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.settimeout(2)
    try:
        s.sendto(req, (WIRE_HOST, port))
        deadline = time.time() + timeout
        while time.time() < deadline:
            try:
                data, _ = s.recvfrom(4096)
            except socket.timeout:
                continue
            resp = _coap_decode(data)
            if resp["code"] >= 0x40:   # 携带响应码的包（ACK/NON/CON 均可）
                return resp["code"], resp["payload"]
        raise TimeoutError(f"no coap response for {method} {path}")
    finally:
        s.close()


def _coap_observe(port, path, seconds=4):
    import socket
    parts = [p for p in path.split("/") if p]
    token = b"\x01"
    req = _coap_encode(1, parts, observe=True, token=token)
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.settimeout(2)
    notes = []
    code0 = None
    try:
        s.sendto(req, (WIRE_HOST, port))
        deadline = time.time() + seconds
        while time.time() < deadline:
            try:
                data, _ = s.recvfrom(4096)
            except socket.timeout:
                continue
            resp = _coap_decode(data)
            if resp["token"] != token or resp["code"] < 0x40:
                continue
            if code0 is None:
                code0 = resp["code"]
            notes.append(resp["payload"])
            if len(notes) >= 2:
                break
    finally:
        s.close()
    return (code0 if code0 is not None else 0), notes


class TestCoapWire:
    def test_coap_get_post_put_delete(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}coap-wire-{free_port}", "COAP", free_port)
        try:
            for m, body in [("GET", {"t": 22.5}), ("POST", {"created": True}),
                            ("PUT", {"updated": True}), ("DELETE", {"gone": True})]:
                ep = make_endpoint(e2e_api, sv["id"], f"res-{m.lower()}", {"method": m, "path": f"/res/{m.lower()}"})
                make_scene(e2e_api, ep["id"], "default", None, {"body": body})
            start_server(e2e_api, sv["id"])
            wait_port_listening(free_port)
            code, text = _coap_request(free_port, "GET", "/res/get")
            assert 2 == code // 32 and "22.5" in text, f"GET: {code} {text}"
            code, text = _coap_request(free_port, "POST", "/res/post", {"x": 1})
            assert 2 == code // 32 and "created" in text, f"POST: {code} {text}"
            code, text = _coap_request(free_port, "PUT", "/res/put", {"x": 2})
            assert 2 == code // 32 and "updated" in text, f"PUT: {code} {text}"
            code, text = _coap_request(free_port, "DELETE", "/res/delete")
            assert 2 == code // 32, f"DELETE: {code} {text}"
        finally:
            teardown_server(e2e_api, sv["id"])

    def test_coap_observe_notifications(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}coap-obs-{free_port}", "COAP", free_port)
        try:
            ep = make_endpoint(e2e_api, sv["id"], "obs", {"method": "GET", "path": "/live"})
            make_scene(e2e_api, ep["id"], "default", None,
                       {"body": {"alive": True}, "observe": True, "observe_interval": 500})
            start_server(e2e_api, sv["id"])
            wait_port_listening(free_port)
            code, notes = _coap_observe(free_port, "/live", seconds=4)
            assert 2 == code // 32, f"initial response: {code}"
            assert len(notes) >= 2, f"expected >=2 observe notifications, got {len(notes)}"
        finally:
            teardown_server(e2e_api, sv["id"])


# ---------------- LDAP ----------------

class TestLdapWire:
    def test_ldap_bind_accept_and_reject(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}ldap-wire-{free_port}", "LDAP", free_port)
        try:
            ep = make_endpoint(e2e_api, sv["id"], "bind", {"operation": "bind"})
            # 优先级 DESC：具体场景 priority=10 先于兜底（priority=0）
            make_scene(e2e_api, ep["id"], "ok", {"password": "secret"}, {"result_code": 0}, priority=10)
            make_scene(e2e_api, ep["id"], "fail", {}, {"result_code": 49})
            start_server(e2e_api, sv["id"])
            wait_port_listening(free_port)

            from ldap3 import Server, Connection
            ok = Connection(Server(WIRE_HOST, port=free_port), user="cn=alice,dc=mockx,dc=io",
                            password="secret", raise_exceptions=False)
            assert ok.bind(), f"bind with secret should succeed: {ok.result}"
            bad = Connection(Server(WIRE_HOST, port=free_port), user="cn=alice,dc=mockx,dc=io",
                             password="wrong", raise_exceptions=False)
            assert not bad.bind(), "bind with wrong password should be rejected (49)"
        finally:
            teardown_server(e2e_api, sv["id"])

    def test_ldap_search_returns_entries(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}ldap-srch-{free_port}", "LDAP", free_port)
        try:
            bind_ep = make_endpoint(e2e_api, sv["id"], "bind", {"operation": "bind"})
            make_scene(e2e_api, bind_ep["id"], "ok", None, {"result_code": 0})
            ep = make_endpoint(e2e_api, sv["id"], "search", {"operation": "search"})
            make_scene(e2e_api, ep["id"], "alice", {"filter": "(uid=alice)"},
                       {"result_code": 0, "entries": [{
                           "dn": "uid=alice,ou=people,dc=mockx,dc=io",
                           "attributes": {"cn": "Alice", "mail": "alice@mockx.io"}}]})
            start_server(e2e_api, sv["id"])
            wait_port_listening(free_port)

            from ldap3 import Server, Connection
            c = Connection(Server(WIRE_HOST, port=free_port), user="cn=any,dc=mockx,dc=io",
                           password="any", raise_exceptions=False)
            assert c.bind()
            found = c.search("dc=mockx,dc=io", "(uid=alice)", attributes=["cn", "mail"])
            assert found, f"search failed: {c.result}"
            assert any("uid=alice" in str(e.entry_dn) for e in c.entries), \
                f"entries: {[str(e.entry_dn) for e in c.entries]}"
        finally:
            teardown_server(e2e_api, sv["id"])


# ---------------- RADIUS ----------------
# pyrad 依赖 select.poll（POSIX-only），Windows 不可用 → 按 RFC 2865 手搓 PDU
# （与 JUnit RadiusMockLoopTest 同思路：UDP 裸包 + Response Authenticator 校验）。

RADIUS_SECRET = b"testing123"
ACCESS_REQUEST, ACCESS_ACCEPT, ACCESS_REJECT = 1, 2, 3
ACCOUNTING_REQUEST, ACCOUNTING_RESPONSE = 4, 5
ATTR_USER_NAME, ATTR_USER_PASSWORD, ATTR_REPLY_MESSAGE, ATTR_ACCT_STATUS_TYPE = 1, 2, 18, 40


def _radius_attr(attr_type, value):
    if isinstance(value, int):
        value = value.to_bytes(4, "big")
    elif isinstance(value, str):
        value = value.encode("utf-8")
    return bytes([attr_type, 2 + len(value)]) + value


def _radius_packet(code, identifier, req_auth, attrs):
    body = bytes([code, identifier]) + (20 + sum(len(a) for a in attrs)).to_bytes(2, "big") + req_auth + b"".join(attrs)
    return body


def _radius_send(port, packet, timeout=5):
    import socket
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
        s.settimeout(timeout)
        s.sendto(packet, (WIRE_HOST, port))
        data, _ = s.recvfrom(4096)
        return data


def _verify_response_authenticator(data, req_auth):
    import hashlib
    body = data[:4] + req_auth + data[20:]
    expected = hashlib.md5(body + RADIUS_SECRET).digest()
    return data[4:20] == expected


def _radius_attrs(data):
    """解析响应属性 → {type: [values]}。"""
    out = {}
    i = 20
    while i + 2 <= len(data):
        attr_type, ln = data[i], data[i + 1]
        out.setdefault(attr_type, []).append(data[i + 2:i + ln])
        i += ln
    return out


class TestRadiusWire:
    def _setup(self, e2e_api, free_port):
        sv = create_server(e2e_api, f"{PREFIX}radius-wire-{free_port}", "RADIUS", free_port)
        acc = make_endpoint(e2e_api, sv["id"], "access", {"code": "Access-Request"})
        # 优先级 DESC：具体场景 priority=10 先于兜底（priority=0）
        make_scene(e2e_api, acc["id"], "alice", {"attributes": {"User-Name": "alice"}},
                   {"code": "Access-Accept", "reply_message": "Welcome alice"}, priority=10)
        make_scene(e2e_api, acc["id"], "reject", {}, {"code": "Access-Reject"})
        acct = make_endpoint(e2e_api, sv["id"], "acct", {"code": "Accounting-Request"})
        make_scene(e2e_api, acct["id"], "ok", None, {"code": "Accounting-Response"})
        start_server(e2e_api, sv["id"])
        return sv

    def test_radius_access_accept_reject_and_accounting(self, e2e_api, free_port):
        import os
        sv = self._setup(e2e_api, free_port)
        try:
            # Access-Request(alice) → Access-Accept + Reply-Message + 合法 Response Authenticator
            req_auth = os.urandom(16)
            packet = _radius_packet(ACCESS_REQUEST, 42, req_auth,
                                    [_radius_attr(ATTR_USER_NAME, "alice"),
                                     _radius_attr(ATTR_USER_PASSWORD, "whatever")])
            data = _radius_send(free_port, packet)
            assert data[0] == ACCESS_ACCEPT, f"expected Access-Accept, got code={data[0]}"
            assert data[1] == 42, "identifier should be echoed"
            assert _verify_response_authenticator(data, req_auth), "Response Authenticator mismatch"
            attrs = _radius_attrs(data)
            assert attrs.get(ATTR_REPLY_MESSAGE) == [b"Welcome alice"], f"attrs: {attrs}"

            # Access-Request(未知用户) → 命中兜底场景 Access-Reject
            req_auth2 = os.urandom(16)
            packet2 = _radius_packet(ACCESS_REQUEST, 43, req_auth2,
                                     [_radius_attr(ATTR_USER_NAME, "mallory"),
                                      _radius_attr(ATTR_USER_PASSWORD, "x")])
            data2 = _radius_send(free_port, packet2)
            assert data2[0] == ACCESS_REJECT, f"expected Access-Reject, got code={data2[0]}"

            # Accounting-Request → Accounting-Response
            req_auth3 = os.urandom(16)
            packet3 = _radius_packet(ACCOUNTING_REQUEST, 44, req_auth3,
                                     [_radius_attr(ATTR_USER_NAME, "alice"),
                                      _radius_attr(ATTR_ACCT_STATUS_TYPE, 1)])
            data3 = _radius_send(free_port, packet3)
            assert data3[0] == ACCOUNTING_RESPONSE, f"expected Accounting-Response, got code={data3[0]}"
        finally:
            teardown_server(e2e_api, sv["id"])


# ---------------- 8 协议同时 RUNNING（PROTO-10） ----------------

class TestEightProtocolsRunning:
    """8 种协议服务器同时 RUNNING 稳定性：全部启动后逐个 wire 探活。
    DIAMETER/SMPP/WEBSOCKET 无轻量 Python 客户端，做 TCP 存活检查
    （其业务行为由 JUnit ProtocolLongtailLoopTest/DiameterMockLoopTest/SmppMockLoopTest/
    WebSocketMockLoopTest 覆盖）。"""

    def test_eight_protocols_running_and_pingable(self, e2e_api, used_ports):
        from conftest import alloc_port
        used = set(used_ports)
        ports = {proto: alloc_port(used) for proto in
                 ["HTTP", "WEBSOCKET", "COAP", "SNMP", "DIAMETER", "SMPP", "LDAP", "RADIUS"]}
        servers = {}
        try:
            # 1. 全部创建（各自最小端点+场景）
            specs = {
                "HTTP": ({"method": "GET", "path": "/ping"}, None, {"status_code": 200, "body": {"ok": True}}),
                "COAP": ({"method": "GET", "path": "/temp"}, None, {"body": {"t": 9}}),
                "SNMP": ({"pdu_type": "GET", "oid": "1.3.6.1.2.1.1.5.0"}, None,
                         {"type": "octetstring", "value": "n8"}),
                "LDAP": ({"operation": "bind"}, None, {"result_code": 0}),
                "RADIUS": ({"code": "Access-Request"}, None, {"code": "Access-Accept"}),
            }
            for proto in ["HTTP", "WEBSOCKET", "COAP", "SNMP", "DIAMETER", "SMPP", "LDAP", "RADIUS"]:
                sv = create_server(e2e_api, f"{PREFIX}n8-{proto.lower()}-{ports[proto]}", proto, ports[proto])
                if proto in specs:
                    route, cond, payload = specs[proto]
                    ep = make_endpoint(e2e_api, sv["id"], "n8", route)
                    make_scene(e2e_api, ep["id"], "n8", cond, payload)
                servers[proto] = sv
            # 2. 全部启动，断言 8 个同时 RUNNING
            for proto, sv in servers.items():
                start_server(e2e_api, sv["id"])
            for proto, sv in servers.items():
                d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}"))
                assert d["status"] == "RUNNING", f"{proto} not RUNNING: {d['status']}"
            # 3. wire 探活
            self._ping_http(ports["HTTP"])
            self._ping_coap(ports["COAP"])
            self._ping_snmp(ports["SNMP"])
            self._ping_ldap(ports["LDAP"])
            self._ping_radius(ports["RADIUS"])
            self._ping_tcp("WEBSOCKET", ports["WEBSOCKET"])
            self._ping_tcp("DIAMETER", ports["DIAMETER"])
            self._ping_tcp("SMPP", ports["SMPP"])
        finally:
            for sv in servers.values():
                teardown_server(e2e_api, sv["id"])

    def _ping_tcp(self, proto, port):
        import socket
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
            s.settimeout(3)
            assert s.connect_ex((WIRE_HOST, port)) == 0, f"{proto} TCP liveness failed on {port}"

    def _ping_http(self, port):
        r = rq.get(f"http://{WIRE_HOST}:{port}/ping", timeout=6)
        assert r.status_code == 200 and r.json() == {"ok": True}

    def _ping_coap(self, port):
        code, text = _coap_request(port, "GET", "/temp")
        assert 2 == code // 32 and "9" in text, f"COAP ping: {code} {text}"

    def _ping_snmp(self, port):
        CommunityData, ContextData, ObjectIdentity, ObjectType, SnmpEngine, UdpTransportTarget, get_cmd, _, _ =             _snmp_engine_deps()

        async def _get():
            tgt = await UdpTransportTarget.create((WIRE_HOST, port), timeout=3, retries=1)
            return await get_cmd(SnmpEngine(), CommunityData("public"), tgt,
                                 ContextData(), ObjectType(ObjectIdentity("1.3.6.1.2.1.1.5.0")))
        ei, es, _eidx, binds = asyncio.run(_get())
        assert not ei and not es and str(binds[0][1]) == "n8", f"SNMP ping: {ei or es}"

    def _ping_ldap(self, port):
        from ldap3 import Server, Connection
        c = Connection(Server(WIRE_HOST, port=port), user="cn=n9,dc=mockx,dc=io",
                       password="any", raise_exceptions=False)
        assert c.bind(), f"LDAP ping failed: {c.result}"

    def _ping_radius(self, port):
        import os
        auth = os.urandom(16)
        packet = _radius_packet(ACCESS_REQUEST, 9, auth,
                                [_radius_attr(ATTR_USER_NAME, "n8"), _radius_attr(ATTR_USER_PASSWORD, "x")])
        data = _radius_send(port, packet, timeout=5)
        assert data[0] == ACCESS_ACCEPT, f"RADIUS ping code={data[0]}"


# ---------------- SNMP Trap/Inform（PROTO-03）----------------

def _snmp_ntforg_deps():
    from pysnmp.hlapi.v3arch.asyncio.auth import CommunityData
    from pysnmp.hlapi.v3arch.asyncio.cmdgen import SnmpEngine
    from pysnmp.hlapi.v3arch.asyncio.context import ContextData
    from pysnmp.hlapi.v3arch.asyncio.ntforg import send_notification
    from pysnmp.hlapi.v3arch.asyncio.transport import UdpTransportTarget
    from pysnmp.smi.rfc1902 import ObjectIdentity, NotificationType
    return CommunityData, ContextData, NotificationType, ObjectIdentity, SnmpEngine, UdpTransportTarget, send_notification


class TestSnmpTrapInform:
    """PROTO-03：Trap Sink（v1/v2c 只落日志）+ Inform 应答。路由键 pdu_type=TRAP/INFORM + snmpTrapOID。"""

    def _notify(self, port, notify_type, trap_oid, timeout=3):
        CommunityData, ContextData, NotificationType, ObjectIdentity, SnmpEngine, UdpTransportTarget, send_notification = \
            _snmp_ntforg_deps()
        from pysnmp.hlapi.v3arch.asyncio.cmdgen import get_cmd
        from pysnmp.smi.rfc1902 import ObjectType

        async def _run():
            tgt = await UdpTransportTarget.create((WIRE_HOST, port), timeout=timeout, retries=1)
            eng = SnmpEngine()
            # 2026-12-22 48 实测：fresh SnmpEngine 首个请求若为 inform，引擎已按场景回
            # RESPONSE（request_logs MATCHED）但 pysnmp 不认（3/3 超时）；同 engine 先做
            # 一次 cmdgen GET 后必达（4/4 实证，间隔 3.5s 仍有效）。GET 探测同时打通
            # Windows↔WSL relay 的 UDP 回程映射。
            await get_cmd(eng, CommunityData("public"), tgt, ContextData(),
                          ObjectType(ObjectIdentity("1.3.6.1.2.1.1.1.0")))
            err_i, *_ = await send_notification(
                eng, CommunityData("public"), tgt, ContextData(),
                notify_type, NotificationType(ObjectIdentity(trap_oid)))
            return err_i

        return asyncio.run(_run())

    def _wait_log(self, e2e_api, server_id, expect_status, expect_oid, timeout=10):
        deadline = time.time() + timeout
        while time.time() < deadline:
            d = e2e_api.ok(e2e_api.req("GET", f"/api/request-logs?serverId={server_id}&size=20"))
            for r in d.get("items", []):
                payload = r.get("requestPayload") or {}
                if payload.get("pdu_type") == "TRAP" and payload.get("oid") == expect_oid \
                        and r.get("status") == expect_status:
                    return r
            time.sleep(0.5)
        return None

    def test_inform_answered(self, e2e_api, free_port):
        """Inform（带应答的 Trap）：MockX 按场景应答 RESPONSE，pysnmp 无超时错误。"""
        sv = create_server(e2e_api, f"{PREFIX}snmp-info-{free_port}", "SNMP", free_port)
        try:
            ep = make_endpoint(e2e_api, sv["id"], "cold-start",
                               {"pdu_type": "INFORM", "oid": "1.3.6.1.6.3.1.1.5.1"})
            make_scene(e2e_api, ep["id"], "ack", None, {"type": "integer", "value": 0})
            start_server(e2e_api, sv["id"])
            err = self._notify(free_port, "inform", "1.3.6.1.6.3.1.1.5.1")
            assert not err, f"inform 未在超时内收到 RESPONSE: {err}"
        finally:
            teardown_server(e2e_api, sv["id"])

    def test_v2c_trap_recorded_matched(self, e2e_api, free_port):
        """v2c Trap Sink：不应答（pysnmp trap 发送即返回），落日志 MATCHED 且主 OID=snmpTrapOID。"""
        trap_oid = "1.3.6.1.6.3.1.1.5.3"
        sv = create_server(e2e_api, f"{PREFIX}snmp-trap-{free_port}", "SNMP", free_port)
        try:
            ep = make_endpoint(e2e_api, sv["id"], "link-down", {"pdu_type": "TRAP", "oid": trap_oid})
            make_scene(e2e_api, ep["id"], "ack", None, {"type": "integer", "value": 0})
            start_server(e2e_api, sv["id"])
            err = self._notify(free_port, "trap", trap_oid)
            assert not err, f"trap 发送失败: {err}"
            rec = self._wait_log(e2e_api, sv["id"], "MATCHED", trap_oid)
            latest = e2e_api.ok(e2e_api.req("GET", f"/api/request-logs?serverId={sv['id']}"))
            assert rec, f"trap 未落 MATCHED 日志: {latest}"
            payload = rec["requestPayload"]
            assert payload["version"] == "2c" and payload["community"] == "public"
            assert "varbinds" in payload
        finally:
            teardown_server(e2e_api, sv["id"])

    def test_unmatched_trap_recorded_as_miss(self, e2e_api, free_port):
        """未命中端点的 Trap 落 ENDPOINT_MISS（排障可见性：不丢包不留痕）。"""
        sv = create_server(e2e_api, f"{PREFIX}snmp-miss-{free_port}", "SNMP", free_port)
        try:
            start_server(e2e_api, sv["id"])
            err = self._notify(free_port, "trap", "1.3.6.1.6.3.1.1.5.99")
            assert not err, f"trap 发送失败: {err}"
            rec = self._wait_log(e2e_api, sv["id"], "ENDPOINT_MISS", "1.3.6.1.6.3.1.1.5.99")
            assert rec, "未命中 trap 未落 ENDPOINT_MISS 日志"
        finally:
            teardown_server(e2e_api, sv["id"])
