# -*- coding: utf-8 -*-
"""B3 越权 / D6 SCRIPT 模式 / E10-E12 录制验证 / G 工作区协作 / 快赢项。

所有断言先经实测校准（见每条注释）。新发现 bug：
- logout 后 JWT 仍有效（无服务端失效机制）
- 录制 stub 记录的是当时的服务端响应（404 miss 也录成 404 场景）——行为如实记录
"""
import random
import string
import time

import pytest
import requests as rq

from conftest import WIRE_HOST, API_BASE, data_of

PREFIX = "E2E-"


def rand(n=6):
    return "".join(random.choices(string.ascii_lowercase + string.digits, k=n))


def mk_user(admin_api, username):
    admin_api.ok(admin_api.req("POST", "/api/users", json={
        "username": username, "password": "Passw0rd!", "name": username}), "create user")
    # 管理员建号（带初始密码）后走正常口令登录签发令牌
    from conftest import e2e_token_for
    return e2e_token_for(username)


def disable_user(admin_api, uid):
    admin_api.req("POST", f"/api/users/{uid}/disable")


def uid_of(admin_api, username):
    """轮询用户列表直到新用户可见（批量运行时创建有延迟）。"""
    import time as _t
    for _ in range(10):
        d = admin_api.ok(admin_api.req("GET", "/api/users", params={"pageSize": 100, "pageNumber": 1}))
        recs = d.get("items") or []
        hit = next((u["id"] for u in recs if u["username"] == username), None)
        if hit:
            return hit
        if d.get("total", 0) > len(recs):
            # 深分页兜底：按关键字找到所在页
            pages = (d["total"] + 199) // 200
            for pg in range(1, pages + 1):
                dd = admin_api.ok(admin_api.req("GET", "/api/users",
                                                params={"pageSize": 100, "pageNumber": pg}))
                hit = next((u["id"] for u in dd.get("items") or []
                            if u["username"] == username), None)
                if hit:
                    return hit
        _t.sleep(0.5)
    raise AssertionError(f"user {username} not found in user list")


class TestIdorProtection:
    """B3：用户 B 按 ID 访问用户 A 的全部资源必须 403。"""

    def test_cross_user_access_all_blocked(self, e2e_api, admin_api, free_port):
        # B 用户 + 自己的工作区
        bname = f"idor_{rand()}"
        btok = mk_user(admin_api, bname)
        bw = admin_api.ok(admin_api.req("POST", "/api/workspaces", token=btok,
                                        json={"name": "bws"}))["id"]
        bh = {"Authorization": f"Bearer {btok}",
              "Content-Type": "application/json",
              "X-Workspace-Id": str(bw)}
        # A（e2e）种资源
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}idor-A", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                                    json={"name": "ep", "route": {"method": "GET", "path": "/i"}}))
        sc = e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "s", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {}}}))
        conv = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/conversations",
                                      json={"title": "idor"}))
        att = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/attachments/upload",
                                     files={"file": ("a.txt", b"x", "text/plain")}))
        try:
            attacks = [
                ("GET", f"/api/servers/{sv['id']}", None),
                ("PUT", f"/api/servers/{sv['id']}",
                 {"name": "hacked", "protocol": "HTTP", "host": "0.0.0.0",
                  "port": free_port + 50, "tlsEnabled": False}),
                ("DELETE", f"/api/servers/{sv['id']}", None),
                ("POST", f"/api/servers/{sv['id']}/start", None),
                ("GET", f"/api/servers/{sv['id']}/endpoints/page?pageNumber=1&pageSize=5", None),
                ("PUT", f"/api/endpoints/{ep['id']}",
                 {"name": "hacked", "route": {"method": "GET", "path": "/hacked"}}),
                ("DELETE", f"/api/endpoints/{ep['id']}", None),
                ("GET", f"/api/endpoints/{ep['id']}/scenes/page?pageNumber=1&pageSize=5", None),
                ("PUT", f"/api/scenes/{sc['id']}",
                 {"name": "hacked", "priority": 0, "condition": None,
                  "responsePayload": {"status_code": 200, "body": {"pwn": True}}}),
                ("DELETE", f"/api/scenes/{sc['id']}", None),
                ("GET", f"/api/conversations/{conv['id']}", None),
                ("GET", f"/api/conversations/{conv['id']}/messages/page?pageNumber=1&pageSize=5", None),
                ("DELETE", f"/api/conversations/{conv['id']}", None),
                ("GET", f"/api/attachments/{att['id']}/content", None),
                ("GET", f"/api/servers/{sv['id']}/requests", None),
                ("GET", f"/api/servers/{sv['id']}/dashboard", None),
                ("POST", f"/api/servers/{sv['id']}/clone", None),
                ("GET", f"/api/servers/{sv['id']}/export", None),
            ]
            for method, path, body in attacks:
                r = rq.request(method, f"{API_BASE}{path}", headers=bh, json=body, timeout=10)
                assert r.status_code == 403, \
                    f"IDOR LEAK: {method} {path} returned {r.status_code} for cross-user"
                # 各资源归属拒绝一资源一码（无工作区 Server/附件/会话/请求日志各自业务码）
                assert r.json()["code"] in (102007, 107002,
                                            105003, 119002, 101003)
        finally:
            e2e_api.req("DELETE", f"/api/servers/{sv['id']}")
            disable_user(admin_api, uid_of(admin_api, bname))


class TestScriptResponseMode:
    """D6：SCRIPT 响应模式真实执行（Nashorn/Groovy）。"""

    def test_javascript_response(self, e2e_api, free_port):
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}script-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={
            "name": "calc", "route": {"method": "GET", "path": "/calc"},
            "responseMode": "SCRIPT", "scriptLanguage": "javascript",
            "scriptContent": "var r={status_code:200, body:{answer:6*7}}; r;"}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        r = rq.get(f"http://{WIRE_HOST}:{free_port}/calc", timeout=10)
        assert r.status_code == 200
        assert r.json() == {"answer": 42}

    def test_script_reads_request_context(self, e2e_api, free_port):
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}sctx-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={
            "name": "ctx", "route": {"method": "POST", "path": "/ctx"},
            "responseMode": "SCRIPT", "scriptLanguage": "javascript",
            "scriptContent":
                "var r={status_code:200, body:{got:request.body, "
                "qp:request.query_params, meth:request.method}}; r;"}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        r = rq.post(f"http://{WIRE_HOST}:{free_port}/ctx",
                    json={"a": 1}, params={"q": "v"}, timeout=10)
        body = r.json()
        assert body["got"] == {"a": 1}
        assert body["qp"] == {"q": "v"}
        assert body["meth"] == "POST"

    def test_script_exception_returns_500_mock_error(self, e2e_api, free_port):
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}sboom-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={
            "name": "boom", "route": {"method": "POST", "path": "/boom"},
            "responseMode": "SCRIPT", "scriptLanguage": "javascript",
            "scriptContent": "throw 'kaboom';"}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        r = rq.post(f"http://{WIRE_HOST}:{free_port}/boom", json={}, timeout=10)
        assert r.status_code == 500

    def test_script_infinite_loop_is_interrupted_not_fatal(self, e2e_api, free_port):
        """死循环脚本被引擎中断（500），服务器进程存活。"""
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}sloop-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={
            "name": "loop", "route": {"method": "POST", "path": "/loop"},
            "responseMode": "SCRIPT", "scriptLanguage": "javascript",
            "scriptContent": "while(true){}"}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        try:
            r = rq.post(f"http://{WIRE_HOST}:{free_port}/loop", json={}, timeout=15)
            assert r.status_code == 500
        except rq.Timeout:
            pytest.fail("infinite loop was NOT interrupted in 15s")
        # 服务器仍可服务其他请求
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={
            "name": "ok", "route": {"method": "GET", "path": "/ok"},
            "responseMode": "SCRIPT", "scriptLanguage": "javascript",
            "scriptContent": "var r={status_code:200, body:{fine:true}}; r;"}))
        time.sleep(1)
        r2 = rq.get(f"http://{WIRE_HOST}:{free_port}/ok", timeout=10)
        assert r2.status_code == 200


class TestRequestVerificationAndRecording:
    """E10-E12 + I4/I5/I7：验证流量 / 单条录制 / 批量录制 / 脱敏 / 日志详情。"""

    def test_verify_counts_matched_traffic(self, e2e_api, free_port):
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}verify-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={
            "name": "v", "route": {"method": "GET", "path": "/v"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        rq.get(f"http://{WIRE_HOST}:{free_port}/v", timeout=10)
        time.sleep(1.5)
        d = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/requests/verify",
                                   json={"method": "GET", "path": "/v"}))
        assert d["matches"] is True
        assert d["matchedCount"] >= 1

    def test_sensitive_fields_masked_in_logs(self, e2e_api, free_port):
        """I7/Q7：body 中 token/password 类字段落库脱敏为 ***。"""
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}mask-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={
            "name": "m", "route": {"method": "POST", "path": "/m"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        rq.post(f"http://{WIRE_HOST}:{free_port}/m",
                json={"user": "bob", "password": "pw123", "token": "tk456",
                      "nested": {"secret": "s"}}, timeout=10)
        log = None
        for _ in range(20):
            time.sleep(0.5)
            d = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/requests"))
            recs = d.get("items") or []
            if recs:
                log = recs[0]
                break
        assert log, "log should be recorded"
        body = (log.get("requestPayload") or {}).get("body") or {}
        assert body.get("token") == "***"
        assert body.get("password") == "***"
        # 未命中也脱敏；user 字段保留
        assert body.get("user") == "bob"

    def test_record_single_creates_replayable_scene(self, e2e_api, free_port):
        """E11：单条录制生成 recorded-{id} 场景。注意：录制的是当时响应
        （未命中时为 404 文本），回放行为与原始响应一致。"""
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}rec-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={
            "name": "e", "route": {"method": "POST", "path": "/e"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "ok", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {"live": "data"}}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        r1 = rq.post(f"http://{WIRE_HOST}:{free_port}/e", json={"x": 1}, timeout=10)
        assert r1.status_code == 200
        time.sleep(1.5)
        logs = e2e_api.ok(e2e_api.req("GET", f"/api/servers/{sv['id']}/requests"))
        log = (logs.get("items") or [])[0]
        d = e2e_api.ok(e2e_api.req(
            "POST", f"/api/servers/{sv['id']}/requests/{log['id']}/record"))
        assert d["endpointId"] == ep["id"]
        assert d["sceneId"]
        # 新场景已存在（scenes/page 返回分页结构）
        scs = e2e_api.ok(e2e_api.req("GET", f"/api/endpoints/{ep['id']}/scenes/page",
                                     params={"pageNumber": 1, "pageSize": 10}))
        names = [s["name"] for s in (scs.get("items") or [])]
        assert any(n.startswith("recorded-") for n in names)

    def test_record_all_counts(self, e2e_api, free_port):
        """E12：record-all 批量录制返回创建数。"""
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}rall-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={
            "name": "a", "route": {"method": "GET", "path": "/a"}}))
        e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
        time.sleep(2)
        rq.get(f"http://{WIRE_HOST}:{free_port}/a", timeout=10)
        time.sleep(1.5)
        d = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/requests/record-all"))
        assert isinstance(d["created"], int)

    def test_request_log_settings_and_cross_list_and_detail(self, e2e_api, free_port):
        """I3/I5/I6：跨服务器日志列表、详情、保留设置。"""
        st = e2e_api.ok(e2e_api.req("GET", "/api/request-logs/settings"))
        assert st["retentionHours"] > 0
        assert st["maximumPageSize"] > 0
        lst = e2e_api.ok(e2e_api.req("GET", "/api/request-logs",
                                     params={"pageNumber": 1, "pageSize": 5}))
        assert "items" in lst and lst["items"]
        det = e2e_api.ok(e2e_api.req("GET", f"/api/request-logs/{lst['items'][0]['id']}"))
        assert det["traceId"]


class TestWorkspaceCollaboration:
    """G3-G6：成员增删、EDITOR/VIEWER 差异、转让。"""

    def test_member_roles_and_permissions(self, e2e_api, admin_api, free_port):
        oname, mname, vname = (f"wso_{rand()}", f"wsm_{rand()}", f"wsv_{rand()}")
        otok = mk_user(admin_api, oname)
        mtok = mk_user(admin_api, mname)
        vtok = mk_user(admin_api, vname)
        ws = admin_api.ok(admin_api.req("POST", "/api/workspaces", token=otok,
                                        json={"name": "collab"}))
        wid = ws["id"]
        oh = {"Authorization": f"Bearer {otok}"}
        try:
            # 加成员：username + EDITOR/VIEWER（40004 若角色非法）
            admin_api.ok(admin_api.req("POST", f"/api/workspaces/{wid}/members",
                                       token=otok,
                                       json={"username": mname, "role": "EDITOR"}))
            admin_api.ok(admin_api.req("POST", f"/api/workspaces/{wid}/members",
                                       token=otok,
                                       json={"username": vname, "role": "VIEWER"}))
            r = admin_api.req("POST", f"/api/workspaces/{wid}/members", token=otok,
                              json={"username": "x", "role": "MEMBER"})
            assert r.status_code == 400
            # 成员列表
            ml = admin_api.ok(admin_api.req("GET", f"/api/workspaces/{wid}/members",
                                            token=otok))
            roles = {m["username"]: m["role"] for m in ml["items"]}
            assert roles[oname] == "OWNER"
            assert roles[mname] == "EDITOR"
            assert roles[vname] == "VIEWER"
            # EDITOR 能建服务器；VIEWER 不能建但能看
            mh = {"Authorization": f"Bearer {mtok}", "Content-Type": "application/json",
                  "X-Workspace-Id": str(wid)}
            vh = {"Authorization": f"Bearer {vtok}", "Content-Type": "application/json",
                  "X-Workspace-Id": str(wid)}
            sv = admin_api.ok(admin_api.req("POST", "/api/servers", token=mtok,
                                            workspace=wid, json={
                "name": f"{PREFIX}ed-sv", "protocol": "HTTP",
                "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
            r = rq.post(f"{API_BASE}/api/servers", headers=vh, json={
                "name": f"{PREFIX}vw-sv", "protocol": "HTTP",
                "host": "0.0.0.0", "port": free_port + 1, "tlsEnabled": False},
                timeout=10)
            assert r.status_code == 403
            # VIEWER 只读可列表；启动被拒
            lst = rq.get(f"{API_BASE}/api/servers", headers=vh, timeout=10)
            assert lst.status_code == 200
            assert any(s["id"] == sv["id"] for s in lst.json()["data"]["items"])
            st = rq.post(f"{API_BASE}/api/servers/{sv['id']}/start", headers=vh, timeout=10)
            assert st.status_code == 403
            # EDITOR 可启动
            st2 = rq.post(f"{API_BASE}/api/servers/{sv['id']}/start", headers=mh, timeout=15)
            assert st2.status_code == 200
            rq.post(f"{API_BASE}/api/servers/{sv['id']}/stop", headers=mh, timeout=10)
        finally:
            for n in (oname, mname, vname):
                disable_user(admin_api, uid_of(admin_api, n))

    def test_transfer_ownership(self, e2e_api, admin_api):
        oname, mname = f"wto_{rand()}", f"wtm_{rand()}"
        otok = mk_user(admin_api, oname)
        mtok = mk_user(admin_api, mname)
        ws = admin_api.ok(admin_api.req("POST", "/api/workspaces", token=otok,
                                        json={"name": "tr"}))
        wid = ws["id"]
        try:
            admin_api.ok(admin_api.req("POST", f"/api/workspaces/{wid}/members",
                                       token=otok,
                                       json={"username": mname, "role": "EDITOR"}))
            # 转让按 username
            admin_api.ok(admin_api.req("POST", f"/api/workspaces/{wid}/transfer",
                                       token=otok, json={"username": mname}))
            ml = admin_api.ok(admin_api.req("GET", f"/api/workspaces/{wid}/members",
                                            token=mtok))
            roles = {m["username"]: m["role"] for m in ml["items"]}
            assert roles[mname] == "OWNER"
            assert roles[oname] == "EDITOR", "old owner demoted to EDITOR"
        finally:
            for n in (oname, mname):
                disable_user(admin_api, uid_of(admin_api, n))


class TestQuickWins:
    """A15 logout / M4 API Key / L8 附件下载。"""

    def test_logout_invalidates_token(self, e2e_api):
        """logout 拉黑当前 token（Redis/进程内黑名单）。必须用独立 token，
        不得污染 session 级 e2e_api 的 token。"""
        login = rq.post(f"{API_BASE}/api/auth/login",
                        json={"username": "e2e", "password": "changeme123"}, timeout=10)
        tok = data_of(login)["token"]
        h = {"Authorization": f"Bearer {tok}",
             "X-Workspace-Id": str(e2e_api.workspace_id)}
        r = rq.post(f"{API_BASE}/api/auth/logout", headers=h, timeout=10)
        assert r.status_code == 200
        after = rq.get(f"{API_BASE}/api/servers", headers=h, timeout=10)
        assert after.status_code == 401, "token should be invalid after logout"
        # 其他 token 不受影响
        other = rq.get(f"{API_BASE}/api/servers",
                       headers={"Authorization": f"Bearer {e2e_api.token}",
                                "X-Workspace-Id": str(e2e_api.workspace_id)}, timeout=10)
        assert other.status_code == 200

    def test_api_key_authenticates_api(self, e2e_api):
        """M4：X-API-Key 头使用生成的 key 调 API 成功。"""
        d = e2e_api.ok(e2e_api.req("POST", "/api/api-keys",
                                   json={"name": f"{PREFIX}key-{rand()}"}))
        key = d["key"]
        h = {"X-API-Key": key, "X-Workspace-Id": str(e2e_api.workspace_id)}
        r = rq.get(f"{API_BASE}/api/servers", headers=h, timeout=10)
        assert r.status_code == 200
        assert r.json()["code"] == 100000
        # Bearer 方式不带 JWT 不行（key 不是 JWT）
        r2 = rq.get(f"{API_BASE}/api/servers",
                    headers={"Authorization": f"Bearer {key}",
                             "X-Workspace-Id": str(e2e_api.workspace_id)}, timeout=10)
        assert r2.status_code == 401
        e2e_api.ok(e2e_api.req("DELETE", f"/api/api-keys/{d['id']}"))

    def test_attachment_content_download(self, e2e_api, free_port):
        """L8：下载附件原始内容（支持类型 text/*）。"""
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}dl-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        payload = "download-me-42".encode("utf-8")
        att = e2e_api.ok(e2e_api.req(
            "POST", f"/api/servers/{sv['id']}/attachments/upload",
            files={"file": ("d.txt", payload, "text/plain")}))
        r = e2e_api.req("GET", f"/api/attachments/{att['id']}/content")
        assert r.status_code == 200
        assert r.content == payload
        e2e_api.req("DELETE", f"/api/servers/{sv['id']}")

    def test_attachment_unsupported_type_rejected(self, e2e_api, free_port):
        """40014：无法识别的二进制附件（octet-stream）被明确拒绝。"""
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": f"{PREFIX}dlbad-{free_port}", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        r = e2e_api.req("POST", f"/api/servers/{sv['id']}/attachments/upload",
                        files={"file": ("x.bin", b"\x00\x01", "application/octet-stream")})
        assert r.status_code == 400
        assert r.json()["code"] == 107006
        e2e_api.req("DELETE", f"/api/servers/{sv['id']}")

    def test_role_permission_update_takes_effect(self, admin_api, e2e_api):
        """B5：修改角色权限后即时生效（去掉 USER 的 SERVER_CREATE → USER 建服被拒）。
        2026-09 裁决后 admin 兼具普通用户身份（含 SERVER_CREATE），被拒断言改用 e2e（USER）。"""
        # 找 USER 角色与 e2e 用户
        roles = admin_api.ok(admin_api.req("GET", "/api/roles"))
        role_list = roles if isinstance(roles, list) else roles.get("items", [])
        user_role = next(r for r in role_list if str(r.get("name", "")).upper() == "USER")
        tree = admin_api.ok(admin_api.req("GET", "/api/permissions/tree"))
        all_ids = []
        def _walk(nodes):
            for n in nodes or []:
                if n.get("nodeType") != "DIRECTORY":
                    all_ids.append(n["code"])
                _walk(n.get("children"))
        _walk(tree.get("roots"))
        # 读取当前权限
        try:
            cur = user_role.get("permissionCodes") or []
            cur_ids = [p["id"] if isinstance(p, dict) else p for p in cur]
        except Exception:
            cur_ids = all_ids
        without_create = [p for p in cur_ids if p != "server:list:create"] \
            if all(isinstance(p, str) for p in cur_ids) else cur_ids
        try:
            r = admin_api.req("PUT", f"/api/roles/{user_role['id']}/permissions",
                              json={"permissionCodes": without_create})
            admin_api.ok(r, "update role perms")
            # USER（e2e）建服应 403/400
            rr = e2e_api.req("POST", "/api/servers", json={
                "name": f"{PREFIX}denied", "protocol": "HTTP",
                "host": "0.0.0.0", "port": 18390, "tlsEnabled": False})
            assert rr.status_code in (400, 403)
        finally:
            # 恢复
            admin_api.req("PUT", f"/api/roles/{user_role['id']}/permissions",
                          json={"permissionCodes": cur_ids})
