"""
MockX API and Playwright scenario suite.

Requires: requests and playwright with Chromium installed.
Start the local API and web applications first, then run from the repository root:
  python mockx-service/src/test/python/test_suite.py

Configuration (local defaults shown):
  MOCKX_API_BASE=http://127.0.0.1:9878
  MOCKX_WEB=http://127.0.0.1:9879
  MOCKX_E2E_USERNAME=e2e
  MOCKX_E2E_PASSWORD=changeme123
  MOCKX_ADMIN_USERNAME=admin
  MOCKX_ADMIN_PASSWORD=changeme123
"""
import os
import sys
import time

import requests
from playwright.sync_api import sync_playwright


API_BASE = os.environ.get("MOCKX_API_BASE", "http://127.0.0.1:9878").rstrip("/")
API = f"{API_BASE}/api"
WEB = os.environ.get("MOCKX_WEB", "http://127.0.0.1:9879").rstrip("/")
E2E_USER = os.environ.get("MOCKX_E2E_USERNAME", "e2e")
E2E_PASS = os.environ.get("MOCKX_E2E_PASSWORD", "changeme123")
ADMIN_USER = os.environ.get("MOCKX_ADMIN_USERNAME", "admin")
ADMIN_PASS = os.environ.get("MOCKX_ADMIN_PASSWORD", "changeme123")
TIMEOUT = float(os.environ.get("MOCKX_TEST_TIMEOUT", "20"))
FAIL = []
PASS = []
WORKSPACES = {}


def check(condition, name, detail=""):
    if condition:
        PASS.append(name)
        print(f"  PASS  {name}")
    else:
        message = f"{name}: {detail}" if detail else name
        FAIL.append(message)
        print(f"  FAIL  {message}")


def api_headers(token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
        workspace_id = WORKSPACES.get(token)
        if workspace_id:
            headers["X-Workspace-Id"] = str(workspace_id)
    return headers


def request(method, path, token=None, **kwargs):
    return requests.request(method, f"{API}{path}", headers=api_headers(token), timeout=TIMEOUT, **kwargs)


def is_success(response):
    return response.status_code == 200 and response.json().get("code") == 0


def login(username, password):
    response = request("POST", "/auth/login", json={"username": username, "password": password})
    if is_success(response):
        return response.json().get("data", {}).get("token")
    return None


def create_server(token, name, protocol, port):
    response = request("POST", "/servers", token, json={
        "name": name, "protocol": protocol, "host": "127.0.0.1", "port": port, "tlsEnabled": False
    })
    check(is_success(response), f"Create {protocol} server")
    return response.json()["data"]["id"] if is_success(response) else None


def cleanup_servers(token, server_ids):
    print("\n-- Cleanup --")
    for server_id in reversed(server_ids):
        if not server_id:
            continue
        request("POST", f"/servers/{server_id}/stop", token)
        response = request("DELETE", f"/servers/{server_id}", token)
        check(is_success(response), f"Delete suite-owned server {server_id}")


def create_endpoint(token, server_id, protocol, timestamp):
    routes = {
        "HTTP": {"method": "GET", "path": "/ping"},
        "WEBSOCKET": {"path": "/ws"},
        "SNMP": {"pdu_type": "GET", "oid": "1.3.6.1.2.1.1.1.0"},
        "DIAMETER": {"command_code": 272, "application_id": 4},
    }
    body = {"name": f"{protocol.lower()}-endpoint-{timestamp}", "route": routes[protocol], "responseMode": "SCENE"}
    if protocol == "HTTP":
        body["responseSchema"] = {"body": {"type": "object", "properties": [{"name": "ok", "type": "boolean"}]}}
    response = request("POST", f"/servers/{server_id}/endpoints", token, json=body)
    check(is_success(response), f"Create {protocol} endpoint on {protocol} server")
    return response.json()["data"]["id"] if is_success(response) else None


def create_scene(token, endpoint_id, protocol, timestamp):
    payloads = {
        "HTTP": {"status_code": 200, "headers": {}, "body": {"ok": True}},
        "WEBSOCKET": {"body": {"echo": True}},
        "SNMP": {"type": "string", "value": "MockX SNMP Agent", "error_status": "noError"},
        "DIAMETER": {"Result-Code": 2001, "avps": {"CC-Request-Number": 0}},
    }
    response = request("POST", f"/endpoints/{endpoint_id}/scenes", token, json={
        "name": f"{protocol.lower()}-default-{timestamp}", "condition": {}, "responsePayload": payloads[protocol]
    })
    check(is_success(response), f"Create {protocol} scene on {protocol} endpoint")
    return response.json()["data"]["id"] if is_success(response) else None


def wait_for_http_status(url, expected_status):
    deadline = time.time() + TIMEOUT
    while time.time() < deadline:
        try:
            if requests.get(url, timeout=1).status_code == expected_status:
                return True
        except requests.RequestException:
            pass
        time.sleep(0.2)
    return False


def test_api():
    print("\n=== API Tests ===")
    timestamp = int(time.time() * 1000)
    server_ids = []
    token = login(E2E_USER, E2E_PASS)
    admin_token = login(ADMIN_USER, ADMIN_PASS)
    check(token is not None, "Login with valid user credentials")
    check(admin_token is not None, "Login with valid admin credentials")
    if not token:
        return
    workspace = request("POST", "/workspaces", token, json={"name": f"suite-workspace-{timestamp}"})
    check(is_success(workspace), "Create workspace")
    if is_success(workspace):
        WORKSPACES[token] = workspace.json()["data"]["id"]
        member_name = f"viewer-{timestamp}"
        member_password = "changeme123"
        registered = request("POST", "/auth/register", json={"username": member_name, "password": member_password, "name": "Workspace Viewer"})
        check(is_success(registered), "Register workspace viewer")
        invited = request("POST", f"/workspaces/{WORKSPACES[token]}/members", token, json={"username": member_name, "role": "VIEWER"})
        check(is_success(invited), "Owner invites workspace viewer")
        viewer_token = login(member_name, member_password)
        if viewer_token:
            WORKSPACES[viewer_token] = WORKSPACES[token]
            check(is_success(request("GET", "/servers?pageNumber=1&pageSize=10", viewer_token)), "Viewer can read workspace servers")
            check(request("POST", "/servers", viewer_token, json={"name": "viewer-denied", "protocol": "HTTP", "port": 29999}).status_code == 403, "Viewer cannot create server")
            owner_server = request("POST", "/servers", token, json={"name": "owner-server", "protocol": "HTTP", "host": "127.0.0.1", "port": 39000 + timestamp % 1000, "tlsEnabled": False})
            if is_success(owner_server):
                sid = owner_server.json()["data"]["id"]
                check(request("PUT", f"/servers/{sid}", viewer_token, json={"name": "hacked"}).status_code == 403, "Viewer cannot update server")
                check(request("POST", f"/servers/{sid}/start", viewer_token).status_code == 403, "Viewer cannot start server")
                check(request("POST", f"/servers/{sid}/stop", viewer_token).status_code == 403, "Viewer cannot stop server")
                ep = request("POST", f"/servers/{sid}/endpoints", token, json={"name": "ep", "route": {"method": "GET", "path": "/test"}, "responseMode": "SCENE"})
                if is_success(ep):
                    epid = ep.json()["data"]["id"]
                    check(request("PUT", f"/endpoints/{epid}", viewer_token, json={"name": "hacked", "route": {"method": "GET", "path": "/test"}, "responseMode": "SCENE"}).status_code == 403, "Viewer cannot update endpoint")
                    check(request("DELETE", f"/endpoints/{epid}", viewer_token).status_code == 403, "Viewer cannot delete endpoint")
                    sc = request("POST", f"/endpoints/{epid}/scenes", token, json={"name": "sc", "condition": {}, "responsePayload": {"status_code": 200, "headers": {}, "body": {}}})
                    if is_success(sc):
                        scid = sc.json()["data"]["id"]
                        check(request("PUT", f"/scenes/{scid}", viewer_token, json={"name": "hacked", "condition": {}, "responsePayload": {"status_code": 200, "headers": {}, "body": {}}}).status_code == 403, "Viewer cannot update scene")
                        check(request("DELETE", f"/scenes/{scid}", viewer_token).status_code == 403, "Viewer cannot delete scene")
                check(request("DELETE", f"/servers/{sid}", viewer_token).status_code == 403, "Viewer cannot delete server")
                check(request("POST", f"/servers/{sid}/endpoints", admin_token, json={"name": "admin-ep", "route": {"method": "GET", "path": "/no"}, "responseMode": "SCENE"}).status_code == 403, "ADMIN cannot create endpoint")
                request("POST", f"/servers/{sid}/stop", token)
                request("DELETE", f"/servers/{sid}", token)
            check(request("POST", "/workspaces", admin_token, json={"name": "admin-denied"}).status_code == 403, "ADMIN cannot create workspace")
            if WORKSPACES.get(token):
                check(request("POST", f"/workspaces/{WORKSPACES[token]}/members", admin_token, json={"username": E2E_USER, "role": "EDITOR"}).status_code == 403, "ADMIN cannot invite members")

    try:
        print("\n-- Auth and dashboards --")
        check(login(E2E_USER, "wrong-password") is None, "Login with invalid password rejected")
        check(is_success(request("GET", "/auth/me", token)), "Get authenticated user")
        check(is_success(request("GET", "/dashboard/me", token)), "User dashboard")
        check(request("GET", "/dashboard/admin", token).status_code >= 400, "Non-admin denied admin dashboard")
        if admin_token:
            check(is_success(request("GET", "/dashboard/admin", admin_token)), "Admin dashboard")

        print("\n-- Servers and HTTP mock --")
        http_port = 21000 + timestamp % 10000
        http_server_id = create_server(token, f"suite-http-{timestamp}", "HTTP", http_port)
        server_ids.append(http_server_id)
        check(request("POST", "/servers", token, json={
            "name": "", "protocol": "HTTP", "host": "127.0.0.1", "port": http_port + 20
        }).status_code >= 400, "Create server with empty name rejected")
        page = request("GET", "/servers?pageNumber=1&pageSize=1", token)
        check(is_success(page) and page.json()["data"].get("total", 0) >= 1 and len(page.json()["data"].get("records", [])) <= 1,
              "Paginate servers")

        if http_server_id:
            detail = request("GET", f"/servers/{http_server_id}", token)
            check(is_success(detail), "Get HTTP server detail")
            check(is_success(request("GET", f"/servers/{http_server_id}/connection", token)), "Get HTTP connection info")

            http_endpoint_id = create_endpoint(token, http_server_id, "HTTP", timestamp)
            check(request("POST", f"/servers/{http_server_id}/endpoints", token, json={
                "name": "", "route": {"method": "GET", "path": "/fail"}, "responseMode": "SCENE"
            }).status_code >= 400, "Create endpoint with empty name rejected")
            if http_endpoint_id:
                http_scene_id = create_scene(token, http_endpoint_id, "HTTP", timestamp)
                duplicate = request("POST", f"/endpoints/{http_endpoint_id}/scenes", token, json={
                    "name": "duplicate-default", "condition": {}, "responsePayload": {"status_code": 200, "body": {}}
                })
                check(duplicate.status_code >= 400 or duplicate.json().get("code") != 0, "Duplicate default HTTP scene rejected")
                endpoints_page = request("GET", f"/servers/{http_server_id}/endpoints/page?pageNumber=1&pageSize=1", token)
                check(is_success(endpoints_page) and endpoints_page.json()["data"].get("total", 0) >= 1, "Paginate endpoints")
                scenes_page = request("GET", f"/endpoints/{http_endpoint_id}/scenes/page?pageNumber=1&pageSize=1", token)
                check(is_success(scenes_page) and scenes_page.json()["data"].get("total", 0) >= 1, "Paginate scenes")
                check(is_success(request("GET", f"/endpoints/{http_endpoint_id}/dashboard", token)), "Endpoint dashboard")
                check(is_success(request("PUT", f"/scenes/{http_scene_id}", token, json={
                    "name": "http-default-updated", "condition": {}, "responsePayload": {"status_code": 200, "headers": {}, "body": {"ok": True}}
                })), "Update HTTP scene")
                check(request("POST", f"/endpoints/{http_endpoint_id}/scenes", token, json={
                    "name": "undefined-response-field", "condition": {"query_params": {}, "headers": {}, "body": {}},
                    "responsePayload": {"status_code": 200, "headers": {}, "body": {"extra": True}}
                }).status_code == 400, "Reject undefined HTTP scene response field")

            schema_endpoint = request("POST", f"/servers/{http_server_id}/endpoints", token, json={
                "name": "validated", "route": {"method": "POST", "path": "/validated"}, "responseMode": "SCENE",
                "requestSchema": {"queryParams": [{"name": "page", "type": "integer", "required": True}], "headers": [],
                                  "body": {"type": "object", "required": True, "properties": [{"name": "name", "type": "string", "required": True}]}},
                "responseSchema": {"body": {"type": "object", "properties": [{"name": "ok", "type": "boolean"}]}}
            })
            check(is_success(schema_endpoint), "Create HTTP endpoint with request schema")
            if is_success(schema_endpoint):
                schema_endpoint_id = schema_endpoint.json()["data"]["id"]
                create_scene(token, schema_endpoint_id, "HTTP", timestamp)

            check(is_success(request("POST", f"/servers/{http_server_id}/start", token)), "Start HTTP server")
            time.sleep(0.5)
            mock_response = requests.get(f"http://127.0.0.1:{http_port}/ping", timeout=TIMEOUT)
            check(mock_response.status_code == 200 and mock_response.json().get("ok") is True, "HTTP mock response correct")
            check(requests.get(f"http://127.0.0.1:{http_port}/missing", timeout=TIMEOUT).status_code == 404, "Unknown HTTP path returns 404")
            valid_response = requests.post(f"http://127.0.0.1:{http_port}/validated?page=1", json={"name": "test"}, timeout=TIMEOUT)
            check(valid_response.status_code == 200, "Valid request passes HTTP schema validation")
            invalid_response = requests.post(f"http://127.0.0.1:{http_port}/validated", json={"wrong": "field"}, timeout=TIMEOUT)
            check(invalid_response.status_code == 400, "Invalid HTTP request rejected by schema validation")

            update = request("PUT", f"/servers/{http_server_id}", token, json={
                "name": f"suite-http-{timestamp}-restarted", "host": "0.0.0.0", "port": http_port, "tlsEnabled": False
            })
            check(is_success(update), "Update running server configuration", update.text[:200])
            check(wait_for_http_status(f"http://127.0.0.1:{http_port}/ping", 200), "Running server restarts after configuration update")
            check(is_success(request("POST", f"/servers/{http_server_id}/stop", token)), "Stop HTTP server")
            check(is_success(request("GET", f"/servers/{http_server_id}/dashboard", token)), "Server dashboard")

        print("\n-- Protocol-specific control planes --")
        for offset, protocol in enumerate(("WEBSOCKET", "SNMP", "DIAMETER"), start=10):
            server_id = create_server(token, f"suite-{protocol.lower()}-{timestamp}", protocol, http_port + offset)
            server_ids.append(server_id)
            if server_id:
                endpoint_id = create_endpoint(token, server_id, protocol, timestamp)
                if endpoint_id:
                    create_scene(token, endpoint_id, protocol, timestamp)

        print("\n-- Conversations and attachments --")
        conversation = request("POST", f"/servers/{http_server_id}/conversations", token, json={"title": "Suite conversation"})
        check(is_success(conversation), "Create conversation")
        if is_success(conversation):
            conversation_id = conversation.json()["data"]["id"]
            check(is_success(request("GET", f"/conversations/{conversation_id}", token)), "Get conversation")
            check(is_success(request("GET", f"/conversations/{conversation_id}/messages", token)), "List conversation messages")
        conversations_page = request("GET", "/conversations/page?pageNumber=1&pageSize=1", token)
        check(is_success(conversations_page) and conversations_page.json()["data"].get("total", 0) >= 1, "Paginate user conversations")
        check(request("GET", "/conversations/999999", token).status_code >= 400, "Get non-existent conversation rejected")
        check(request("POST", "/conversations/999999/messages", token, json={"content": "no LLM call"}).status_code >= 400,
              "Chat invalid-conversation boundary rejects before LLM call")
        check(is_success(request("GET", f"/servers/{http_server_id}/attachments", token)), "List server attachments")
        check(is_success(request("GET", "/attachments", token)), "List user attachments")
        check(request("GET", f"/servers/{http_server_id}/attachments").status_code >= 400, "Unauthenticated attachment listing rejected")

        print("\n-- Administration and authorization --")
        if admin_token:
            check(is_success(request("GET", "/users", admin_token)), "Admin list users")
        check(request("GET", "/users", token).status_code >= 400, "Non-admin denied user list")
        check(request("GET", "/servers").status_code >= 400, "No-token request rejected")
        check(request("GET", "/servers", "invalid-token").status_code >= 400, "Invalid token rejected")
        check(request("DELETE", "/servers/999999", token).status_code >= 400, "Delete non-existent server rejected")
    finally:
        cleanup_servers(token, server_ids)


def test_ui():
    print("\n=== UI Tests ===")
    timestamp = int(time.time() * 1000)
    ui_server_name = f"suite-ui-{timestamp}"
    token = login(E2E_USER, E2E_PASS)
    console_errors = []
    http_errors = []
    try:
        with sync_playwright() as playwright:
            browser = playwright.chromium.launch(headless=True)
            page = browser.new_page(viewport={"width": 1440, "height": 1000})
            page.on("console", lambda message: console_errors.append(message.text[:200]) if message.type == "error" else None)
            page.on("response", lambda response: http_errors.append(f"{response.status} {response.url}") if response.status >= 400 else None)
            page.goto(f"{WEB}/login", wait_until="domcontentloaded")
            page.locator('input[type="text"]').fill(E2E_USER)
            page.locator('input[type="password"]').fill(E2E_PASS)
            page.locator('button[type="submit"]').click()
            page.wait_for_url("**/servers")
            page.wait_for_load_state("domcontentloaded")
            page.locator(".locale-select").click()
            page.get_by_role("option", name="English").click()
            check(True, "User login and redirect to servers")

            for path, title in (("/dashboard", "Workspace dashboard"), ("/servers", "Servers"), ("/conversations", "Conversations")):
                page.goto(f"{WEB}{path}", wait_until="domcontentloaded")
                page.get_by_role("heading", name=title).wait_for(state="visible", timeout=10000)
                check(page.get_by_role("heading", name=title).is_visible(), f"Page {path} renders")

            page.goto(f"{WEB}/servers", wait_until="domcontentloaded")
            page.get_by_role("button", name="Table view").click()
            page.get_by_role("button", name="New server").first.wait_for(state="visible", timeout=10000)
            page.get_by_role("button", name="New server").first.click()
            dialog = page.get_by_role("dialog")
            dialog.get_by_label("Name").fill(ui_server_name)
            dialog.get_by_label("Port").fill(str(40000 + timestamp % 10000))
            with page.expect_response("**/servers**", timeout=15000):
                dialog.get_by_role("button", name="Save").click()
            page.locator("tr", has_text=ui_server_name).wait_for(state="visible", timeout=15000)
            check(page.locator("tr", has_text=ui_server_name).is_visible(), "Server created via UI")

            page.locator("tr", has_text=ui_server_name).locator("button", has_text="Configure").first.click()
            page.get_by_role("button", name="New endpoint").wait_for(state="visible", timeout=10000)
            page.get_by_role("button", name="New endpoint").click()
            page.wait_for_timeout(500)
            dialog = page.get_by_role("dialog")
            dialog.get_by_label("Name").fill("health")
            dialog.get_by_label("Path").fill("/health")
            with page.expect_response("**/endpoints**", timeout=15000):
                dialog.get_by_role("button", name="Save").click()
            page.get_by_role("cell", name="health", exact=True).wait_for(state="visible", timeout=10000)
            check(page.get_by_role("cell", name="health", exact=True).is_visible(), "Endpoint created via UI")

            page.locator("tr", has_text="health").click()
            page.wait_for_url("**/endpoints/**")
            page.get_by_role("button", name="New scene").wait_for(state="visible", timeout=20000)
            page.get_by_role("button", name="New scene").click()
            dialog = page.get_by_role("dialog")
            dialog.get_by_label("Name").fill("default")
            dialog.get_by_role("button", name="Default scene: no").click()
            with page.expect_response(lambda r: "/scenes" in r.url and r.request.method == "POST", timeout=15000):
                dialog.get_by_role("button", name="Save").click()
            page.get_by_role("cell", name="default", exact=True).wait_for(state="visible", timeout=20000)
            check(page.get_by_role("cell", name="default", exact=True).is_visible(), "Scene created via UI")

            page.locator(".locale-select").click()
            page.get_by_role("option", name="中文").click()
            check(page.get_by_text("服务器", exact=True).first.is_visible(), "Switch to Chinese")
            page.locator(".locale-select").click()
            page.get_by_role("option", name="English").click()
            page.get_by_role("button", name="Switch to dark mode").click()
            check(page.locator("html").get_attribute("data-color-scheme") == "dark", "Dark mode activated")
            page.get_by_role("button", name="Switch to light mode").click()
            check(page.locator("html").get_attribute("data-color-scheme") == "light", "Light mode restored")
            browser.close()
    finally:
        if token:
            ws_response = request("GET", "/workspaces", token)
            ws_id = WORKSPACES.get(token)
            if not ws_id and is_success(ws_response) and ws_response.json()["data"]:
                ws_id = ws_response.json()["data"][0]["id"]
                WORKSPACES[token] = ws_id
            if ws_id:
                response = request("GET", "/servers?pageNumber=1&pageSize=100", token)
                if is_success(response):
                    for server in response.json()["data"].get("records", []):
                        if server.get("name") == ui_server_name:
                            request("POST", f"/servers/{server['id']}/stop", token)
                            check(is_success(request("DELETE", f"/servers/{server['id']}", token)), "Delete UI suite-owned server")
            if http_errors:
                print("  HTTP errors captured:", http_errors[:5])
            if console_errors:
                print("  Console errors captured:", console_errors[:5])
    check(not http_errors, "No failed UI HTTP requests", str(http_errors[:3]))
    check(not console_errors, "No UI console errors", str(console_errors[:3]))


if __name__ == "__main__":
    test_api()
    test_ui()
    print(f"\n{'=' * 50}\n  PASSED: {len(PASS)}  FAILED: {len(FAIL)}")
    if FAIL:
        print("\n  FAILURES:")
        for failure in FAIL:
            print(f"    - {failure}")
    print("=" * 50)
    sys.exit(1 if FAIL else 0)
