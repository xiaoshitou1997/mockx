"""Exhaustive acceptance suite for the already-running MockX API.

Run with:
  python mockx-service/src/test/python/full_api_suite.py

The suite creates uniquely named resources and only deletes resources it owns.
External LLM, OSS, and Redis success paths are intentionally reported as skips.
"""
import os
import socket
import sys
import time
import uuid

import requests


BASE = os.environ.get("MOCKX_API_BASE", "http://127.0.0.1:9878").rstrip("/") + "/api"
ADMIN_USER = os.environ.get("MOCKX_ADMIN_USERNAME", "admin")
ADMIN_PASS = os.environ.get("MOCKX_ADMIN_PASSWORD", "changeme123")
TIMEOUT = float(os.environ.get("MOCKX_TEST_TIMEOUT", "15"))
PASSWORD = "Accept123!"
RUN = f"full-{int(time.time())}-{uuid.uuid4().hex[:8]}"

passed = []
failed = []
skipped = []
tokens = {}
owned_servers = []
owned_templates = []
owned_conversations = []
owned_workspaces = []


def section(name):
    print(f"\n=== {name} ===")


def result(kind, name, detail=""):
    target = {"PASS": passed, "FAIL": failed, "SKIP": skipped}[kind]
    message = f"{name}: {detail}" if detail else name
    target.append(message)
    print(f"  {kind:<4}  {message}")


def skip(name, reason):
    result("SKIP", name, reason)


def headers(actor=None, workspace=None, api_key=None, json_content=True):
    value = {"Content-Type": "application/json"} if json_content else {}
    if actor and tokens.get(actor):
        value["Authorization"] = f"Bearer {tokens[actor]}"
    if api_key:
        value["X-API-Key"] = api_key
    if workspace:
        value["X-Workspace-Id"] = str(workspace)
    return value


def call(method, path, actor=None, workspace=None, api_key=None, **kwargs):
    json_content = "files" not in kwargs
    return requests.request(method, BASE + path, headers=headers(actor, workspace, api_key, json_content),
                            timeout=TIMEOUT, **kwargs)


def body(response):
    try:
        return response.json()
    except ValueError:
        return {}


def expect(name, response, status=200, code=0, predicate=None):
    payload = body(response)
    ok = response.status_code == status and payload.get("code") == code
    if ok and predicate:
        try:
            ok = bool(predicate(payload.get("data")))
        except (KeyError, TypeError, ValueError) as exc:
            ok = False
            payload = {"predicateError": str(exc), "response": payload}
    detail = ""
    if not ok:
        detail = f"expected HTTP/code {status}/{code}, got {response.status_code}/{payload.get('code')}: {response.text[:300]}"
    result("PASS" if ok else "FAIL", name, detail)
    return payload.get("data") if ok else None


def login(actor, username, password, expected=(200, 0)):
    response = call("POST", "/auth/login", json={"username": username, "password": password})
    data = expect(f"auth: login {actor}", response, *expected)
    if data:
        tokens[actor] = data["token"]
    return data


def register(actor, username, name=None):
    data = expect(f"auth: register {actor}", call("POST", "/auth/register", json={
        "username": username, "password": PASSWORD, "name": name or actor.title()
    }))
    if data:
        tokens[actor] = data["token"]
    return data


def free_port():
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def create_server(actor, workspace, name, port=None):
    data = expect(f"servers: create {name}", call("POST", "/servers", actor, workspace, json={
        "name": name, "description": "full API suite", "environment": "DEVELOPMENT", "tags": [RUN],
        "protocol": "HTTP", "host": "127.0.0.1", "port": port or free_port(), "tlsEnabled": False
    }))
    if data:
        owned_servers.append((actor, workspace, data["id"]))
    return data


def create_endpoint(actor, workspace, server_id, name, path, mode="SCENE", **extra):
    payload = {"name": name, "route": {"method": "GET", "path": path}, "responseMode": mode}
    payload.update(extra)
    return expect(f"endpoints: create {name}", call("POST", f"/servers/{server_id}/endpoints",
                                                     actor, workspace, json=payload))


def create_scene(actor, workspace, endpoint_id, name, condition=None, priority=0, status=200):
    return expect(f"scenes: create {name}", call("POST", f"/endpoints/{endpoint_id}/scenes",
                                                  actor, workspace, json={
        "name": name, "condition": condition if condition is not None else {}, "priority": priority,
        "responsePayload": {"status_code": status, "headers": {"X-Suite": RUN}, "body": {"suite": RUN}}
    }))


def wait_logs(actor, workspace, server_id, minimum=1):
    deadline = time.time() + 8
    while time.time() < deadline:
        response = call("GET", f"/servers/{server_id}/requests?pageNumber=1&pageSize=100", actor, workspace)
        data = body(response).get("data") or {}
        if response.status_code == 200 and len(data.get("records", [])) >= minimum:
            return data["records"]
        time.sleep(0.25)
    return []


def auth_tests(owner_name):
    section("Auth")
    expect("auth: unauthenticated me", call("GET", "/auth/me"), 401, 40100)
    expect("auth: malformed login", call("POST", "/auth/login", json={"username": "", "password": ""}), 400, 40000)
    login("bad", owner_name, "wrong-password", (401, 40104))
    expect("auth: duplicate username", call("POST", "/auth/register", json={
        "username": owner_name, "password": PASSWORD, "name": "duplicate"
    }), 409, 41001)
    expect("auth: me", call("GET", "/auth/me", "owner"), predicate=lambda d: d["username"] == owner_name)
    expect("auth: wrong old password", call("POST", "/auth/change-password", "owner", json={
        "oldPassword": "wrong", "newPassword": PASSWORD
    }), 400, 40307)
    expect("auth: logout", call("POST", "/auth/logout", "owner"))


def user_and_role_tests(owner_name):
    section("Users And Roles")
    expect("users: non-admin list denied", call("GET", "/users", "owner"), 403, 40300)
    users = expect("users: admin list filters", call("GET", "/users?pageNumber=1&pageSize=5&status=ENABLED", "admin"),
                   predicate=lambda d: d["page"] == 1 and len(d["records"]) <= 5)
    username = f"managed-{RUN}"
    managed = expect("users: admin create", call("POST", "/users", "admin", json={
        "username": username, "password": PASSWORD, "name": "Managed User"
    }))
    expect("users: duplicate create", call("POST", "/users", "admin", json={
        "username": username, "password": PASSWORD, "name": "Duplicate"
    }), 409, 41001)
    if managed:
        uid = managed["id"]
        expect("users: update", call("PUT", f"/users/{uid}", "admin", json={"name": "Managed Updated"}))
        expect("users: reset password", call("POST", f"/users/{uid}/reset-password", "admin",
                                              json={"newPassword": "Reset123!"}))
        expect("users: disable", call("POST", f"/users/{uid}/disable", "admin"))
        login("managed-disabled", username, "Reset123!", (403, 40302))
        expect("users: enable", call("POST", f"/users/{uid}/enable", "admin"))
        login("managed", username, "Reset123!")
    roles = expect("roles: list", call("GET", "/roles", "admin"), predicate=lambda d: len(d) >= 2)
    permissions = expect("roles: permissions", call("GET", "/roles/permissions", "admin"),
                         predicate=lambda d: "SERVER_VIEW" in d)
    expect("roles: non-admin denied", call("GET", "/roles", "owner"), 403, 40300)
    if roles and permissions:
        role = roles[0]
        expect("roles: no-op permission update", call("PUT", f"/roles/{role['id']}/permissions", "admin",
                                                        json={"permissionCodes": role["permissionCodes"]}),
               predicate=lambda d: sorted(d["permissionCodes"]) == sorted(role["permissionCodes"]))
        expect("roles: reject invalid permission", call("PUT", f"/roles/{role['id']}/permissions", "admin",
                                                         json={"permissionCodes": ["NOT_A_PERMISSION"]}), 400, 40000)
    return users


def workspace_tests(owner_name, viewer_name, outsider_name):
    section("Workspace Lifecycle And Authorization")
    workspace = expect("workspaces: create", call("POST", "/workspaces", "owner", json={"name": RUN}))
    if not workspace:
        return None
    wid = workspace["id"]
    owned_workspaces.append(("owner", wid))
    expect("workspaces: mine", call("GET", "/workspaces", "owner"),
           predicate=lambda d: any(w["id"] == wid for w in d))
    expect("workspaces: rename", call("PUT", f"/workspaces/{wid}", "owner", json={"name": RUN + "-renamed"}))
    expect("workspaces: empty name", call("PUT", f"/workspaces/{wid}", "owner", json={"name": ""}), 400, 40002)
    expect("workspaces: add viewer", call("POST", f"/workspaces/{wid}/members", "owner", json={
        "username": viewer_name, "role": "VIEWER"
    }))
    expect("workspaces: invalid member role", call("POST", f"/workspaces/{wid}/members", "owner", json={
        "username": outsider_name, "role": "INVALID"
    }), 400, 40004)
    members = expect("workspaces: list members", call("GET", f"/workspaces/{wid}/members", "owner"),
                     predicate=lambda d: any(m["username"] == viewer_name and m["role"] == "VIEWER" for m in d))
    expect("workspaces: viewer cannot list members", call("GET", f"/workspaces/{wid}/members", "viewer"), 403, 40300)
    expect("workspaces: outsider cannot read servers", call("GET", "/servers", "outsider", wid), 403, 40300)
    expect("workspaces: admin cannot create", call("POST", "/workspaces", "admin", json={"name": RUN + "-admin"}),
           403, 40300)
    expect("workspaces: admin cannot manage members", call("POST", f"/workspaces/{wid}/members", "admin", json={
        "username": outsider_name, "role": "EDITOR"
    }), 403, 40300)
    transfer = expect("workspaces: create transfer fixture", call("POST", "/workspaces", "owner",
                                                                   json={"name": RUN + "-transfer"}))
    if transfer:
        twid = transfer["id"]
        expect("workspaces: add transfer recipient", call("POST", f"/workspaces/{twid}/members", "owner", json={
            "username": outsider_name, "role": "EDITOR"
        }))
        expect("workspaces: reject transfer to self", call("POST", f"/workspaces/{twid}/transfer", "owner",
                                                            json={"username": owner_name}), 400, 40012)
        expect("workspaces: transfer ownership", call("POST", f"/workspaces/{twid}/transfer", "owner",
                                                       json={"username": outsider_name}))
        expect("workspaces: new owner deletes transferred workspace", call("DELETE", f"/workspaces/{twid}", "outsider"))
    if members:
        viewer_id = next(m["userId"] for m in members if m["username"] == viewer_name)
        owner_id = next(m["userId"] for m in members if m["username"] == owner_name)
        expect("workspaces: cannot remove owner", call("DELETE", f"/workspaces/{wid}/members/{owner_id}",
                                                       "owner"), 400, 40011)
        # Keep the viewer until authorization tests complete.
        return wid, viewer_id
    return wid, None


def api_key_tests(workspace):
    section("API Keys")
    created = expect("api keys: create", call("POST", "/api-keys", "owner", workspace, json={"name": RUN}))
    expect("api keys: list", call("GET", "/api-keys", "owner", workspace),
           predicate=lambda d: created is not None and any(k["id"] == created["id"] for k in d))
    expect("api keys: viewer lists own keys only", call("GET", "/api-keys", "viewer", workspace),
           predicate=lambda d: isinstance(d, list) and not d)
    if created:
        key = created.get("key") or created.get("apiKey") or created.get("token")
        expect("api keys: X-API-Key authentication", call("GET", "/auth/me", api_key=key),
               predicate=lambda d: bool(d.get("username")))
        expect("api keys: revoke", call("DELETE", f"/api-keys/{created['id']}", "owner", workspace))
        expect("api keys: revoked key rejected", call("GET", "/auth/me", api_key=key), 401, 40100)
        expect("api keys: revoke missing", call("DELETE", "/api-keys/999999999", "owner", workspace), 404, 40410)


def server_endpoint_scene_tests(workspace):
    section("Servers Endpoints Scenes")
    port = free_port()
    server = create_server("owner", workspace, RUN + "-http", port)
    if not server:
        return None
    sid = server["id"]
    expect("servers: duplicate name", call("POST", "/servers", "owner", workspace, json={
        "name": server["name"], "protocol": "HTTP", "host": "127.0.0.1", "port": free_port()
    }), 409, 42001)
    expect("servers: duplicate port", call("POST", "/servers", "owner", workspace, json={
        "name": RUN + "-port-conflict", "protocol": "HTTP", "host": "127.0.0.1", "port": port
    }), 409, 42002)
    expect("servers: validation", call("POST", "/servers", "owner", workspace,
                                       json={"name": "", "protocol": "HTTP", "port": 0}), 400, 40000)
    expect("servers: detail", call("GET", f"/servers/{sid}", "owner", workspace), predicate=lambda d: d["id"] == sid)
    expect("servers: connection", call("GET", f"/servers/{sid}/connection", "owner", workspace))
    expect("servers: health stopped", call("GET", f"/servers/{sid}/health", "owner", workspace))
    expect("servers: management", call("GET", f"/servers/{sid}/management?logLimit=3", "owner", workspace))
    expect("servers: filtered page", call("GET", f"/servers?pageNumber=1&pageSize=5&protocol=HTTP&status=STOPPED&environment=DEVELOPMENT&tag={RUN}&keyword={RUN}&sort=name&direction=asc", "owner", workspace),
           predicate=lambda d: any(x["id"] == sid for x in d["records"]))
    expect("servers: viewer list", call("GET", "/servers?pageNumber=1&pageSize=5", "viewer", workspace))
    expect("servers: viewer create denied", call("POST", "/servers", "viewer", workspace, json={
        "name": RUN + "-viewer", "protocol": "HTTP", "port": free_port()
    }), 403, 40300)
    expect("servers: admin business view denied by global permissions", call("GET", f"/servers/{sid}", "admin", workspace),
           403, 40300)
    expect("servers: admin update denied", call("PUT", f"/servers/{sid}", "admin", workspace, json={
        "name": server["name"], "host": "127.0.0.1", "port": port
    }), 403, 40300)

    endpoint = create_endpoint("owner", workspace, sid, RUN + "-ping", "/ping", responseSchema={
        "body": {"type": "object", "properties": [{"name": "suite", "type": "string"}]}
    })
    if not endpoint:
        return server
    eid = endpoint["id"]
    expect("endpoints: list", call("GET", f"/servers/{sid}/endpoints", "owner", workspace),
           predicate=lambda d: any(x["id"] == eid for x in d))
    expect("endpoints: page", call("GET", f"/servers/{sid}/endpoints/page?pageNumber=1&pageSize=1", "owner", workspace),
           predicate=lambda d: d["total"] >= 1)
    expect("endpoints: get", call("GET", f"/endpoints/{eid}", "owner", workspace), predicate=lambda d: d["id"] == eid)
    expect("endpoints: update", call("PUT", f"/endpoints/{eid}", "owner", workspace, json={
        "name": RUN + "-ping-updated", "route": {"method": "GET", "path": "/ping"}, "responseMode": "SCENE",
        "responseSchema": {"body": {"type": "object", "properties": [{"name": "suite", "type": "string"}]}}
    }))
    expect("endpoints: get after update", call("GET", f"/endpoints/{eid}", "owner", workspace), predicate=lambda d: d["name"] == RUN + "-ping-updated")
    expect("endpoints: route conflict", call("POST", f"/servers/{sid}/endpoints", "owner", workspace, json={
        "name": RUN + "-conflict", "route": {"method": "GET", "path": "/ping"}, "responseMode": "SCENE"
    }), 409, 43001)
    expect("endpoints: script missing language/content", call("POST", f"/servers/{sid}/endpoints", "owner", workspace,
                                                              json={"name": RUN + "-script", "route": {"method": "GET", "path": "/script"}, "responseMode": "SCRIPT"}),
           400, 40019)
    expect("endpoints: unavailable script language", call("POST", f"/servers/{sid}/endpoints", "owner", workspace,
                                                           json={"name": RUN + "-script2", "route": {"method": "GET", "path": "/script2"}, "responseMode": "SCRIPT", "scriptLanguage": "not-real", "scriptContent": "1"}),
           400, 40020)
    expect("endpoints: viewer update denied", call("PUT", f"/endpoints/{eid}", "viewer", workspace, json={
        "name": "denied", "route": {"method": "GET", "path": "/ping"}, "responseMode": "SCENE"
    }), 403, 40300)

    scene = create_scene("owner", workspace, eid, RUN + "-default", priority=10)
    if scene:
        scid = scene["id"]
        expect("scenes: list", call("GET", f"/endpoints/{eid}/scenes", "owner", workspace),
               predicate=lambda d: any(x["id"] == scid for x in d))
        expect("scenes: page", call("GET", f"/endpoints/{eid}/scenes/page?pageNumber=1&pageSize=1", "owner", workspace),
               predicate=lambda d: d["total"] >= 1)
        expect("scenes: get", call("GET", f"/scenes/{scid}", "owner", workspace), predicate=lambda d: d["priority"] == 10)
        expect("scenes: update priority", call("PUT", f"/scenes/{scid}", "owner", workspace, json={
            "name": RUN + "-default-updated", "condition": {}, "priority": 99,
            "responsePayload": {"status_code": 200, "headers": {}, "body": {"suite": RUN}}
        }))
        expect("scenes: get after update", call("GET", f"/scenes/{scid}", "owner", workspace), predicate=lambda d: d["priority"] == 99)
        expect("scenes: duplicate condition", call("POST", f"/endpoints/{eid}/scenes", "owner", workspace, json={
            "name": RUN + "-duplicate", "condition": {}, "priority": 1,
            "responsePayload": {"status_code": 201, "headers": {}, "body": {}}
        }), 409, 43003)
        expect("scenes: schema violation", call("POST", f"/endpoints/{eid}/scenes", "owner", workspace, json={
            "name": RUN + "-bad-schema", "condition": {"query_params": {"x": "1"}},
            "responsePayload": {"status_code": 200, "headers": {}, "body": {"undefined": True}}
        }), 400, 43004)
        expect("scenes: viewer delete denied", call("DELETE", f"/scenes/{scid}", "viewer", workspace), 403, 40300)
    temporary = create_endpoint("owner", workspace, sid, RUN + "-delete-ep", "/delete")
    if temporary:
        temp_scene = create_scene("owner", workspace, temporary["id"], RUN + "-delete-scene")
        if temp_scene:
            expect("scenes: delete", call("DELETE", f"/scenes/{temp_scene['id']}", "owner", workspace))
            expect("scenes: deleted get", call("GET", f"/scenes/{temp_scene['id']}", "owner", workspace), 404, 40403)
        expect("endpoints: delete", call("DELETE", f"/endpoints/{temporary['id']}", "owner", workspace))
        expect("endpoints: deleted get", call("GET", f"/endpoints/{temporary['id']}", "owner", workspace), 404, 40402)
    return server, endpoint


def lifecycle_logs_and_imports(workspace, server, endpoint):
    section("Lifecycle Health Logs Record Clone Export Import")
    sid, eid, port = server["id"], endpoint["id"], server["port"]
    expect("servers: verify stopped", call("POST", f"/servers/{sid}/requests/verify", "owner", workspace,
                                           json={"exactly": 0}), predicate=lambda d: d["matches"] is True)
    expect("servers: start", call("POST", f"/servers/{sid}/start", "owner", workspace))
    time.sleep(0.4)
    expect("servers: restart", call("POST", f"/servers/{sid}/restart", "owner", workspace))
    time.sleep(0.4)
    expect("servers: health running", call("GET", f"/servers/{sid}/health", "owner", workspace))
    try:
        mock = requests.get(f"http://127.0.0.1:{port}/ping", timeout=TIMEOUT)
        result("PASS" if mock.status_code == 200 else "FAIL", "servers: real mock request",
               "" if mock.status_code == 200 else f"HTTP {mock.status_code}: {mock.text[:200]}")
        requests.get(f"http://127.0.0.1:{port}/unmatched-record", timeout=TIMEOUT)
        requests.get(f"http://127.0.0.1:{port}/unmatched-all", timeout=TIMEOUT)
    except requests.RequestException as exc:
        result("FAIL", "servers: real mock request", str(exc))
    logs = wait_logs("owner", workspace, sid, 3)
    expect("server logs: page and status filter", call("GET", f"/servers/{sid}/requests?pageNumber=1&pageSize=20&status=ENDPOINT_MISS", "owner", workspace),
           predicate=lambda d: d["total"] >= 2)
    expect("request logs: global all filters", call("GET", f"/request-logs?pageNumber=1&pageSize=20&serverId={sid}&endpointId={eid}&protocol=HTTP&status=MATCHED&keyword={RUN}", "owner", workspace))
    expect("request logs: date/trace filters empty", call("GET", "/request-logs?pageNumber=1&pageSize=5&traceId=does-not-exist&from=2020-01-01T00:00:00&to=2030-01-01T00:00:00", "owner", workspace),
           predicate=lambda d: d["total"] == 0)
    expect("request logs: settings", call("GET", "/request-logs/settings", "owner", workspace))
    matched = next((x for x in logs if x.get("status") == "MATCHED"), None)
    unmatched = [x for x in logs if x.get("status") in ("ENDPOINT_MISS", "SCENE_MISS")]
    if matched:
        expect("server logs: detail", call("GET", f"/servers/{sid}/requests/{matched['id']}", "owner", workspace))
        expect("request logs: global detail", call("GET", f"/request-logs/{matched['id']}", "owner", workspace))
    if unmatched:
        expect("server logs: record one", call("POST", f"/servers/{sid}/requests/{unmatched[0]['id']}/record", "owner", workspace))
        expect("server logs: record wrong server", call("POST", f"/servers/999999999/requests/{unmatched[0]['id']}/record", "owner", workspace), 404, 40401)
    expect("server logs: record all", call("POST", f"/servers/{sid}/requests/record-all?maxScenes=10", "owner", workspace),
           predicate=lambda d: d["created"] >= 0)
    expect("servers: verify exact count", call("POST", f"/servers/{sid}/requests/verify", "owner", workspace,
                                               json={"condition": {}, "minCount": 1, "sinceMinutes": 10}),
           predicate=lambda d: d["matches"] is True)
    expect("servers: invalid verify schema", call("POST", f"/servers/{sid}/requests/verify", "owner", workspace,
                                                  json={"minCount": -1}), 400, 40000)
    exported = expect("servers: export", call("GET", f"/servers/{sid}/export", "owner", workspace))
    clone = expect("servers: clone", call("POST", f"/servers/{sid}/clone?name={RUN}-clone", "owner", workspace))
    if clone:
        owned_servers.append(("owner", workspace, clone["id"]))
    if exported:
        exported["server"]["name"] = RUN + "-import"
        exported["server"]["port"] = free_port()
        imported = expect("servers: import", call("POST", "/servers/import", "owner", workspace, json=exported))
        if imported:
            owned_servers.append(("owner", workspace, imported["id"]))
        expect("servers: import name conflict", call("POST", "/servers/import", "owner", workspace, json=exported),
               409, 42001)
    expect("servers: update", call("PUT", f"/servers/{sid}", "owner", workspace, json={
        "name": RUN + "-http-updated", "description": "updated", "environment": "TEST", "tags": [RUN, "updated"],
        "protocol": "HTTP", "host": "127.0.0.1", "port": port, "tlsEnabled": False
    }))
    expect("servers: detail after update", call("GET", f"/servers/{sid}", "owner", workspace), predicate=lambda d: d["environment"] == "TEST")
    expect("servers: stop", call("POST", f"/servers/{sid}/stop", "owner", workspace))


def dashboard_audit_misc_tests(workspace, server_id, endpoint_id):
    section("Dashboards Audit Capabilities Scripts Diameter")
    for hours in (1, 24, 168, 720):
        expect(f"dashboard: mine range {hours}", call("GET", f"/dashboard/me?rangeHours={hours}", "owner", workspace))
    expect("dashboard: admin denied to user", call("GET", "/dashboard/admin", "owner", workspace), 403, 40300)
    expect("dashboard: admin", call("GET", "/dashboard/admin?rangeHours=24", "admin"))
    expect("dashboard: server", call("GET", f"/servers/{server_id}/dashboard", "owner", workspace))
    expect("dashboard: endpoint", call("GET", f"/endpoints/{endpoint_id}/dashboard", "owner", workspace))
    expect("audit: page", call("GET", "/audit-logs?pageNumber=1&pageSize=10", "owner", workspace))
    expect("audit: action/resource/keyword filters", call("GET", f"/audit-logs?pageNumber=1&pageSize=10&action=CREATE&resourceType=SERVER&keyword={RUN}", "owner", workspace))
    expect("audit: viewer can view workspace audit", call("GET", "/audit-logs", "viewer", workspace),
           predicate=lambda d: isinstance(d["records"], list))
    expect("scripts: languages", call("GET", "/scripts/languages", "owner", workspace), predicate=lambda d: isinstance(d, list))
    dictionary = expect("diameter: dictionary", call("GET", "/diameter/dictionary", "admin"), predicate=lambda d: len(d) > 0)
    code = 900000 + int(time.time()) % 9999
    expect("diameter: register AVP", call("POST", "/diameter/dictionary", "admin", json={
        "name": RUN + "-avp", "code": code, "type": "UTF8STRING", "vendorId": 4242
    }), predicate=lambda d: d["code"] == code)
    expect("diameter: user can manage dictionary", call("POST", "/diameter/dictionary", "owner", workspace, json={
        "name": RUN + "-user-avp", "code": code + 1, "type": "UTF8STRING"
    }), predicate=lambda d: d["code"] == code + 1)
    return dictionary


def template_tests(workspace, server_id):
    section("Templates")
    created = expect("templates: create from server", call("POST", f"/templates/from-server/{server_id}", "owner", workspace,
                                                            json={"name": RUN + "-template", "description": "suite", "category": "acceptance", "version": "1.0", "scope": "PRIVATE"}))
    if not created:
        return
    tid = created.get("serverId") or created.get("id")
    owned_templates.append(("owner", workspace, tid))
    expect("templates: filtered list", call("GET", f"/templates?pageNumber=1&pageSize=5&keyword={RUN}&protocol=HTTP&category=acceptance&scope=USER", "owner", workspace),
           predicate=lambda d: any(x["id"] == tid for x in d["records"]))
    expect("templates: detail", call("GET", f"/templates/{tid}", "owner", workspace), predicate=lambda d: d["id"] == tid)
    exported_response = call("GET", f"/templates/{tid}/export", "owner", workspace)
    exported = exported_response.json() if exported_response.ok else None
    result("PASS" if (exported_response.status_code == 200 and isinstance(exported, dict) and exported.get("name")) else "FAIL",
           "templates: export downloads JSON definition")
    instantiated = expect("templates: instantiate", call("POST", f"/templates/{tid}/instantiate", "owner", workspace,
                                                          json={"workspaceId": workspace, "serverName": RUN + "-instantiated", "port": free_port()}))
    if instantiated:
        instantiated_id = instantiated.get("serverId") or instantiated.get("id")
        owned_servers.append(("owner", workspace, instantiated_id))
    if exported:
        exported["name"] = RUN + "-template-import"
        imported = expect("templates: import", call("POST", "/templates/import", "owner", workspace, json=exported))
        if imported:
            imported_id = imported.get("serverId") or imported.get("id")
            owned_templates.append(("owner", workspace, imported_id))
    expect("templates: missing detail", call("GET", "/templates/999999999", "owner", workspace), 404, 40408)
    expect("templates: delete", call("DELETE", f"/templates/{tid}", "owner", workspace))
    owned_templates[:] = [x for x in owned_templates if x[2] != tid]


def attachment_conversation_tests(workspace, server_id, endpoint_id):
    section("Attachments And Conversations")
    expect("attachments: server list", call("GET", f"/servers/{server_id}/attachments", "owner", workspace))
    expect("attachments: user list", call("GET", "/attachments", "owner", workspace))
    expect("attachments: unauthenticated list", call("GET", "/attachments"), 401, 40100)
    expect("attachments: missing content", call("GET", "/attachments/999999999/content", "owner", workspace), 404, 40409)
    expect("attachments: metadata validation", call("POST", f"/servers/{server_id}/attachments", "owner", workspace,
                                                     json={"name": "", "objectKey": "", "contentType": "", "sizeBytes": -1}), 400, 40000)
    skip("attachments: metadata success", "requires an OSS object key owned by configured external object storage")
    skip("attachments: multipart upload/content success", "requires configured external OSS; safe missing-content boundary was tested")

    conversation = expect("conversations: server create", call("POST", f"/servers/{server_id}/conversations", "owner", workspace,
                                                                 json={"title": RUN + " server"}))
    endpoint_conversation = expect("conversations: endpoint create", call("POST", f"/endpoints/{endpoint_id}/conversations", "owner", workspace,
                                                                          json={"title": RUN + " endpoint"}))
    for data in (conversation, endpoint_conversation):
        if data:
            owned_conversations.append(("owner", workspace, data["id"]))
    expect("conversations: user list", call("GET", "/conversations", "owner", workspace),
           predicate=lambda d: conversation is not None and any(x["id"] == conversation["id"] for x in d))
    expect("conversations: user page filters", call("GET", f"/conversations/page?pageNumber=1&pageSize=5&keyword={RUN}&status=ACTIVE", "owner", workspace),
           predicate=lambda d: d["total"] >= 1)
    expect("conversations: server list", call("GET", f"/servers/{server_id}/conversations", "owner", workspace))
    expect("conversations: server page", call("GET", f"/servers/{server_id}/conversations/page?pageNumber=1&pageSize=5", "owner", workspace))
    if conversation:
        cid = conversation["id"]
        expect("conversations: get", call("GET", f"/conversations/{cid}", "owner", workspace))
        expect("conversations: rename", call("PUT", f"/conversations/{cid}", "owner", workspace,
                                             json={"title": RUN + " renamed"}))
        expect("conversations: get after rename", call("GET", f"/conversations/{cid}", "owner", workspace),
               predicate=lambda d: d["title"] == RUN + " renamed")
        expect("conversations: messages list", call("GET", f"/conversations/{cid}/messages", "owner", workspace),
               predicate=lambda d: isinstance(d, list))
        expect("conversations: latest run", call("GET", f"/conversations/{cid}/agent-runs/latest", "owner", workspace))
        expect("conversations: latest plan", call("GET", f"/conversations/{cid}/mock-plans/latest", "owner", workspace))
        expect("conversations: missing plan cancel", call("POST", f"/conversations/{cid}/mock-plans/999999999/cancel", "owner", workspace), 404, 40412)
        expect("conversations: missing plan validate", call("POST", f"/conversations/{cid}/mock-plans/999999999/validate", "owner", workspace), 404, 40412)
        expect("conversations: missing operation confirm", call("POST", f"/conversations/{cid}/agent-run-operations/999999999/confirm", "owner", workspace), 404, 40400)
        expect("conversations: archive", call("POST", f"/conversations/{cid}/archive", "owner", workspace))
        expect("conversations: get after archive", call("GET", f"/conversations/{cid}", "owner", workspace),
               predicate=lambda d: d["status"] == "ARCHIVED")
        expect("conversations: archived rename metadata", call("PUT", f"/conversations/{cid}", "owner", workspace,
                                                               json={"title": "blocked"}))
        expect("conversations: get after archived rename", call("GET", f"/conversations/{cid}", "owner", workspace),
               predicate=lambda d: d["status"] == "ARCHIVED" and d["title"] == "blocked")
        expect("conversations: archived chat error", call("POST", f"/conversations/{cid}/messages", "owner", workspace,
                                                          json={"content": "must fail before LLM"}), 400, 40027)
        expect("conversations: restore", call("POST", f"/conversations/{cid}/restore", "owner", workspace))
        expect("conversations: get after restore", call("GET", f"/conversations/{cid}", "owner", workspace),
               predicate=lambda d: d["status"] == "ACTIVE")
        skip("conversations: chat/continue success", "requires a live external LLM; archived and missing-conversation boundaries were tested")
    expect("conversations: missing chat boundary", call("POST", "/conversations/999999999/messages", "owner", workspace,
                                                        json={"content": "no external call"}), 404, 40406)
    expect("conversations: admin create denied", call("POST", f"/servers/{server_id}/conversations", "admin", workspace,
                                                       json={"title": "denied"}), 403, 40300)
    if endpoint_conversation:
        cid = endpoint_conversation["id"]
        expect("conversations: delete", call("DELETE", f"/conversations/{cid}", "owner", workspace))
        owned_conversations[:] = [x for x in owned_conversations if x[2] != cid]


def deleted_snapshot_test(workspace):
    section("Deleted Server Request Snapshot")
    fixture = create_server("owner", workspace, RUN + "-snapshot", free_port())
    if not fixture:
        return
    endpoint = create_endpoint("owner", workspace, fixture["id"], RUN + "-snapshot-ep", "/snapshot")
    if not endpoint:
        return
    create_scene("owner", workspace, endpoint["id"], RUN + "-snapshot-scene")
    expect("snapshot: start fixture", call("POST", f"/servers/{fixture['id']}/start", "owner", workspace))
    time.sleep(0.35)
    try:
        requests.get(f"http://127.0.0.1:{fixture['port']}/snapshot", timeout=TIMEOUT)
    except requests.RequestException as exc:
        result("FAIL", "snapshot: generate request", str(exc))
        return
    logs = wait_logs("owner", workspace, fixture["id"])
    expect("snapshot: stop fixture", call("POST", f"/servers/{fixture['id']}/stop", "owner", workspace))
    expect("snapshot: delete fixture", call("DELETE", f"/servers/{fixture['id']}", "owner", workspace))
    owned_servers[:] = [x for x in owned_servers if x[2] != fixture["id"]]
    if logs:
        log_id = logs[0]["id"]
        expect("snapshot: deleted server retained in global page", call("GET", f"/request-logs?serverId={fixture['id']}", "owner", workspace),
               predicate=lambda d: any(x["id"] == log_id and x.get("serverAvailable") is False for x in d["records"]))
        expect("snapshot: deleted server log detail", call("GET", f"/request-logs/{log_id}", "owner", workspace),
               predicate=lambda d: d.get("serverAvailable") is False)


def cleanup(workspace_info):
    section("Cleanup Owned Resources")
    for actor, workspace, cid in reversed(owned_conversations[:]):
        response = call("DELETE", f"/conversations/{cid}", actor, workspace)
        if response.status_code != 404:
            expect(f"cleanup: conversation {cid}", response)
    for actor, workspace, tid in reversed(owned_templates[:]):
        response = call("DELETE", f"/templates/{tid}", actor, workspace)
        if response.status_code != 404:
            expect(f"cleanup: template {tid}", response)
    for actor, workspace, sid in reversed(owned_servers[:]):
        call("POST", f"/servers/{sid}/stop", actor, workspace)
        response = call("DELETE", f"/servers/{sid}", actor, workspace)
        if response.status_code != 404:
            expect(f"cleanup: server {sid}", response)
    if workspace_info:
        workspace, viewer_id = workspace_info
        if viewer_id:
            expect("cleanup: remove viewer", call("DELETE", f"/workspaces/{workspace}/members/{viewer_id}", "owner"))
        expect("cleanup: workspace", call("DELETE", f"/workspaces/{workspace}", "owner"))


def main():
    owner_name = f"owner-{RUN}"
    viewer_name = f"viewer-{RUN}"
    outsider_name = f"outside-{RUN}"
    workspace_info = None
    try:
        health = requests.get(BASE + "/auth/me", timeout=5)
        if health.status_code not in (200, 401):
            raise RuntimeError(f"API health probe returned HTTP {health.status_code}")
        register("owner", owner_name)
        register("viewer", viewer_name)
        register("outsider", outsider_name)
        login("admin", ADMIN_USER, ADMIN_PASS)
        if not tokens.get("owner") or not tokens.get("admin"):
            raise RuntimeError("required owner/admin authentication could not be established")
        auth_tests(owner_name)
        user_and_role_tests(owner_name)
        workspace_info = workspace_tests(owner_name, viewer_name, outsider_name)
        if not workspace_info:
            raise RuntimeError("workspace fixture creation failed")
        workspace = workspace_info[0]
        api_key_tests(workspace)
        fixture = server_endpoint_scene_tests(workspace)
        if not fixture:
            raise RuntimeError("server fixture creation failed")
        server, endpoint = fixture
        lifecycle_logs_and_imports(workspace, server, endpoint)
        dashboard_audit_misc_tests(workspace, server["id"], endpoint["id"])
        template_tests(workspace, server["id"])
        attachment_conversation_tests(workspace, server["id"], endpoint["id"])
        deleted_snapshot_test(workspace)
        skip("management: Redis cache/store success", "requires an external Redis instance; management's non-Redis overview path was tested")
    except (requests.RequestException, RuntimeError, KeyError, TypeError) as exc:
        result("FAIL", "suite infrastructure", str(exc))
    finally:
        if tokens.get("owner"):
            cleanup(workspace_info)
    print("\n" + "=" * 72)
    print(f"PASSED: {len(passed)}  FAILED: {len(failed)}  SKIPPED: {len(skipped)}  TOTAL: {len(passed) + len(failed) + len(skipped)}")
    if failed:
        print("\nFAILURES:")
        for failure in failed:
            print(f"  - {failure}")
    if skipped:
        print("\nSKIPS:")
        for item in skipped:
            print(f"  - {item}")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
