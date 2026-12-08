"""Comprehensive MockX browser acceptance suite.

Requires the API on port 9878 and the Vite frontend on port 9879.
Run with: python mockx-service/src/test/python/full_ui_suite.py
"""
from __future__ import annotations

import json
import os
import re
import socket
import sys
import time
import traceback
from contextlib import contextmanager
from datetime import datetime
from pathlib import Path
from typing import Any, Callable, Optional

import requests
from playwright.sync_api import BrowserContext, Dialog, Locator, Page, sync_playwright


API_BASE = os.environ.get("MOCKX_API_BASE", "http://127.0.0.1:9878").rstrip("/")
API = f"{API_BASE}/api"
WEB = os.environ.get("MOCKX_WEB", "http://127.0.0.1:9879").rstrip("/")
USER = os.environ.get("MOCKX_E2E_USERNAME", "e2e")
PASSWORD = os.environ.get("MOCKX_E2E_PASSWORD", "changeme123")
ADMIN = os.environ.get("MOCKX_ADMIN_USERNAME", "admin")
ADMIN_PASSWORD = os.environ.get("MOCKX_ADMIN_PASSWORD", "changeme123")
TIMEOUT = int(float(os.environ.get("MOCKX_TEST_TIMEOUT", "25")) * 1000)
RUN_ID = datetime.now().strftime("%Y%m%d-%H%M%S")
EVIDENCE = Path(__file__).with_name("full_ui_suite_evidence") / RUN_ID


class Suite:
    def __init__(self) -> None:
        self.passed: list[str] = []
        self.failed: list[dict[str, str]] = []
        self.skipped: list[dict[str, str]] = []
        self.console_errors: list[dict[str, str]] = []
        self.http_errors: list[dict[str, Any]] = []
        self.expected_http_depth = 0
        self.current_case = "startup"
        self.page: Optional[Page] = None
        self.created_server_ids: set[int] = set()
        self.created_workspace_id: Optional[int] = None
        self.created_fixture_workspace_id: Optional[int] = None
        self.created_username: Optional[str] = None
        self.token: Optional[str] = None
        self.admin_token: Optional[str] = None
        self.workspace_id: Optional[int] = None

    def case(self, name: str, action: Callable[[], None]) -> None:
        self.current_case = name
        print(f"\n[CASE] {name}")
        try:
            action()
            self.passed.append(name)
            print(f"  PASS {name}")
        except Exception as error:  # Keep independent areas running for a complete report.
            detail = f"{type(error).__name__}: {error}"
            self.failed.append({"name": name, "detail": detail, "traceback": traceback.format_exc()})
            print(f"  FAIL {name}: {detail}")
            self.screenshot(f"FAIL-{name}")
            if self.page and not self.page.is_closed():
                try:
                    self.page.keyboard.press("Escape")
                    self.page.keyboard.press("Escape")
                except Exception:
                    pass

    def skip(self, name: str, reason: str) -> None:
        self.skipped.append({"name": name, "reason": reason})
        print(f"  SKIP {name}: {reason}")

    def screenshot(self, name: str) -> None:
        if not self.page or self.page.is_closed():
            return
        safe = re.sub(r"[^a-zA-Z0-9_.-]+", "-", name).strip("-")[:100]
        try:
            self.page.screenshot(path=str(EVIDENCE / f"{safe}.png"), full_page=True)
        except Exception as error:
            print(f"  Evidence screenshot failed: {error}")

    @contextmanager
    def expected_http(self):
        self.expected_http_depth += 1
        try:
            yield
        finally:
            self.expected_http_depth -= 1

    def attach_page(self, page: Page) -> None:
        self.page = page
        page.set_default_timeout(TIMEOUT)

        def on_console(message) -> None:
            if message.type == "error":
                self.console_errors.append({"case": self.current_case, "text": message.text[:1000]})

        def on_response(response) -> None:
            if response.status >= 400:
                self.http_errors.append({
                    "case": self.current_case,
                    "status": response.status,
                    "url": response.url,
                    "method": response.request.method,
                    "expected": self.expected_http_depth > 0,
                })

        page.on("console", on_console)
        page.on("response", on_response)

    def api(self, method: str, path: str, token: Optional[str] = None, workspace: bool = True, **kwargs):
        headers = kwargs.pop("headers", {})
        headers.setdefault("Content-Type", "application/json")
        if token:
            headers["Authorization"] = f"Bearer {token}"
            if workspace and self.workspace_id:
                headers["X-Workspace-Id"] = str(self.workspace_id)
        return requests.request(method, f"{API}{path}", headers=headers, timeout=TIMEOUT / 1000, **kwargs)

    @staticmethod
    def data(response) -> Any:
        response.raise_for_status()
        body = response.json()
        if body.get("code") != 0:
            raise AssertionError(f"API code {body.get('code')}: {body.get('message')}")
        return body.get("data")


suite = Suite()


def expect(condition: bool, detail: str) -> None:
    if not condition:
        raise AssertionError(detail)


def free_port() -> int:
    with socket.socket() as server:
        server.bind(("127.0.0.1", 0))
        return int(server.getsockname()[1])


def goto(page: Page, path: str, heading: Optional[str] = None) -> None:
    page.goto(f"{WEB}{path}", wait_until="domcontentloaded")
    if heading:
        page.get_by_role("heading", name=heading, exact=True).wait_for(state="visible")


def pick(page: Page, label: str, option: str, root: Optional[Locator] = None, exact: bool = True) -> None:
    scope = root or page
    control = scope.get_by_label(label, exact=exact)
    if not control.count():
        control = scope.locator(".MuiFormControl-root", has=scope.get_by_text(label, exact=True)).get_by_role("combobox")
    control.first.click()
    page.get_by_role("option", name=option, exact=exact).click()


def row(page: Page, text: str) -> Locator:
    result = page.get_by_role("row", name=re.compile(re.escape(text), re.I)).first
    result.wait_for(state="visible")
    return result


def dialog(page: Page, title: str) -> Locator:
    value = page.get_by_role("dialog").filter(has=page.get_by_role("heading", name=title, exact=True))
    value.wait_for(state="visible")
    return value


def login_ui(page: Page, username: str, password: str, destination: str) -> None:
    goto(page, "/login")
    page.get_by_label("Username").fill(username)
    page.get_by_label("Password").fill(password)
    page.get_by_role("button", name="Sign in", exact=True).click()
    page.wait_for_url(f"**{destination}")
    page.locator(".locale-select").wait_for(state="visible")
    if "English" not in page.locator(".locale-select").inner_text():
        page.locator(".locale-select").click()
        page.get_by_role("option", name="English", exact=True).click()


def wait_snackbar(page: Page, text: str) -> None:
    page.get_by_text(text, exact=False).last.wait_for(state="visible")


def wait_any_snackbar(page: Page) -> None:
    page.locator(".MuiSnackbar-root").wait_for(state="visible")


def pagination_size(page: Page, value: str = "10") -> None:
    page.get_by_label("Rows per page").click()
    page.get_by_role("option", name=value, exact=True).click()


def setup_api() -> None:
    for label, username, password in (("user", USER, PASSWORD), ("admin", ADMIN, ADMIN_PASSWORD)):
        response = suite.api("POST", "/auth/login", workspace=False, json={"username": username, "password": password})
        token = suite.data(response)["token"]
        if label == "user":
            suite.token = token
        else:
            suite.admin_token = token
    workspaces = suite.data(suite.api("GET", "/workspaces", suite.token, workspace=False))
    if not workspaces:
        workspace = suite.data(suite.api("POST", "/workspaces", suite.token, workspace=False,
                                         json={"name": f"ui-fixture-{RUN_ID}"}))
        suite.created_fixture_workspace_id = int(workspace["id"])
        workspaces = [workspace]
    suite.workspace_id = int(workspaces[0]["id"])


def auth_routes(page: Page) -> None:
    goto(page, "/login")
    page.get_by_role("button", name="Sign in", exact=True).click()
    wait_snackbar(page, "Enter username and password")
    expect(page.url.endswith("/login"), "empty login must remain on /login")
    page.get_by_role("button", name="Create an account", exact=True).click()
    page.wait_for_url("**/register")
    expect(page.get_by_label("Name (optional)").is_visible(), "register name field missing")
    page.get_by_role("button", name="Register and sign in", exact=True).click()
    wait_snackbar(page, "Enter username and password")
    page.get_by_role("button", name="Back to sign in", exact=True).click()
    page.wait_for_url("**/login")
    login_ui(page, USER, PASSWORD, "/servers")


def shell_desktop(page: Page) -> None:
    original_name = suite.data(suite.api("GET", "/workspaces", suite.token, workspace=False))[0]["name"]
    created = suite.data(suite.api("POST", "/workspaces", suite.token, workspace=False, json={"name": f"ui-switch-{RUN_ID}"}))
    suite.created_workspace_id = int(created["id"])
    page.reload(wait_until="domcontentloaded")
    workspace_select = page.locator(".workspace-switcher").get_by_role("combobox")
    workspace_select.click()
    page.get_by_role("option", name=created["name"], exact=True).click()
    page.wait_for_load_state("domcontentloaded")
    page.locator(".workspace-switcher").get_by_role("combobox").click()
    page.get_by_role("option", name=original_name, exact=True).click()
    page.wait_for_load_state("domcontentloaded")
    page.get_by_role("button", name="Switch to dark mode").click()
    expect(page.locator("html").get_attribute("data-color-scheme") == "dark", "dark theme not applied")
    page.get_by_role("button", name="Switch to light mode").click()
    page.locator(".locale-select").click()
    page.get_by_role("option", name="中文", exact=True).click()
    expect(page.get_by_text("服务器", exact=True).first.is_visible(), "Chinese locale not applied")
    page.locator(".locale-select").click()
    page.get_by_role("option", name="English", exact=True).click()
    page.get_by_role("button", name="Account menu").first.click()
    page.get_by_role("menuitem", name="Change password").click()
    password_dialog = dialog(page, "Change password")
    expect(password_dialog.get_by_role("button", name="Update password").is_disabled(), "empty password update should be disabled")
    password_dialog.get_by_role("button", name="Cancel").click()
    for name, path in (("Dashboard", "/dashboard"), ("Servers", "/servers"), ("Request logs", "/requests"),
                       ("Audit trail", "/audit"), ("Conversations", "/conversations"), ("Templates", "/templates")):
        page.get_by_role("button", name=name, exact=True).first.click()
        page.wait_for_url(f"**{path}")


def dashboard(page: Page) -> None:
    goto(page, "/dashboard", "Workspace dashboard")
    pick(page, "Time range", "Last 24 hours")
    recent_selects = page.locator(".insight-panel").first.locator(".MuiSelect-select")
    recent_selects.nth(0).click()
    page.get_by_role("option", name="All statuses", exact=True).click()
    recent_selects.nth(1).click()
    page.get_by_role("option", name="All protocols", exact=True).click()
    page.get_by_role("button", name="Refresh", exact=True).click()
    page.get_by_role("button", name="Browse templates", exact=True).click()
    page.wait_for_url("**/templates")
    goto(page, "/dashboard", "Workspace dashboard")
    page.get_by_role("button", name="View servers", exact=True).click()
    page.wait_for_url("**/servers")


def create_server(page: Page, name: str, port: int) -> None:
    goto(page, "/servers", "Servers")
    page.get_by_role("button", name="Card view").click()
    page.get_by_role("button", name="Table view").click()
    page.get_by_role("button", name="New server", exact=True).first.click()
    form = dialog(page, "New server")
    expect(form.get_by_role("button", name="Save", exact=True).is_disabled(), "blank server save must be disabled")
    form.get_by_label("TLS enabled").check()
    expect(form.get_by_label("Certificate PEM").is_visible(), "TLS certificate field missing")
    form.get_by_role("button", name="Cancel").click()
    page.get_by_role("button", name="New server", exact=True).first.click()
    form = dialog(page, "New server")
    form.get_by_label("Name", exact=True).fill(name)
    form.get_by_label("Description").fill("Playwright full UI acceptance server")
    form.get_by_label("Tags (comma-separated)").fill("acceptance, playwright")
    form.get_by_label("Host").fill("127.0.0.1")
    form.get_by_label("Port").fill(str(port))
    with page.expect_response(lambda r: r.url.endswith("/api/servers") and r.request.method == "POST") as info:
        form.get_by_role("button", name="Save", exact=True).click()
    created = suite.data(requests.Response()) if False else info.value.json()["data"]
    suite.created_server_ids.add(int(created["id"]))
    row(page, name)


def server_list_controls(page: Page, name: str) -> None:
    page.get_by_label("Search servers").fill(name)
    page.wait_for_timeout(400)
    row(page, name)
    selects = page.locator(".server-toolbar").get_by_role("combobox")
    selects.nth(0).click(); page.get_by_role("option", name="HTTP", exact=True).click()
    selects.nth(1).click(); page.get_by_role("option", name="Stopped", exact=True).click()
    selects.nth(2).click(); page.get_by_role("option", name="DEVELOPMENT", exact=True).click()
    page.get_by_label("Filter by tag").fill("acceptance")
    page.wait_for_timeout(400)
    selects.nth(3).click(); page.get_by_role("option", name="Name A-Z", exact=True).click()
    expect(row(page, name).is_visible(), "server missing after matching filters")
    page.get_by_label("Search servers").fill("no-such-server")
    page.wait_for_timeout(400)
    page.get_by_text("No servers match these filters.", exact=True).wait_for(state="visible")
    page.get_by_label("Search servers").fill(name)
    page.wait_for_timeout(400)
    pagination_size(page)
    expect(page.get_by_label("Next page").is_disabled() or page.get_by_label("Next page").is_enabled(), "pagination controls missing")


def edit_server(page: Page, name: str, updated: str) -> None:
    target = row(page, name)
    target.get_by_label("Edit").click()
    form = dialog(page, "Edit server")
    form.get_by_label("Name", exact=True).fill(updated)
    form.get_by_label("Description").fill("Edited by Playwright")
    form.get_by_role("button", name="Save", exact=True).click()
    row(page, updated)


def server_detail_endpoint(page: Page, server_name: str) -> None:
    target = row(page, server_name)
    target.get_by_role("button", name="Configure", exact=True).click()
    page.wait_for_url("**/servers/*")
    page.get_by_text("Health and diagnostics", exact=True).wait_for(state="visible")
    expect(page.get_by_text("Configured", exact=False).first.is_visible(), "health configured state missing")
    copy_buttons = page.get_by_label("Copy")
    if copy_buttons.count():
        copy_buttons.first.click()
        wait_snackbar(page, "Copied")
    page.get_by_role("tab", name="Management", exact=True).click()
    page.get_by_role("tab", name="Configuration", exact=True).click()
    page.get_by_role("button", name="New endpoint", exact=True).click()
    form = dialog(page, "New endpoint")
    expect(form.get_by_role("button", name="Save", exact=True).is_disabled(), "blank endpoint save must be disabled")
    form.get_by_role("button", name="Quick JSON", exact=True).click()
    form.get_by_label("Paste Create request JSON").fill("not json")
    form.get_by_role("button", name="Load JSON into form").click()
    wait_any_snackbar(page)
    form.get_by_label("Name", exact=True).fill("health-ui")
    form.get_by_label("Path").fill("/health-ui")
    form.get_by_role("button", name="Save", exact=True).click()
    endpoint_row = row(page, "health-ui")
    endpoint_row.get_by_role("button", name="Edit", exact=True).click()
    form = dialog(page, "Edit endpoint")
    form.get_by_label("Name", exact=True).fill("health-ui-edited")
    form.get_by_role("button", name="Save", exact=True).click()
    row(page, "health-ui-edited").click()
    page.wait_for_url("**/endpoints/*")


def scenes(page: Page) -> None:
    page.get_by_role("heading", name="health-ui-edited", exact=True).wait_for(state="visible")
    page.get_by_role("button", name="New scene", exact=True).click()
    form = dialog(page, "New scene")
    expect(form.get_by_role("button", name="Save", exact=True).is_disabled(), "blank scene save must be disabled")
    form.get_by_label("Name", exact=True).fill("default-ui")
    form.get_by_label("Priority").fill("5")
    form.get_by_role("button", name="Default scene: No", exact=True).click()
    expect(form.get_by_text("Default scenes match every request", exact=False).is_visible(), "default warning missing in dialog")
    form.get_by_role("button", name="Save", exact=True).click()
    scene_row = row(page, "default-ui")
    expect(page.get_by_text("Default scenes match every request", exact=False).is_visible(), "default warning missing on detail")
    scene_row.get_by_role("button", name="Edit", exact=True).click()
    form = dialog(page, "Edit scene")
    form.get_by_label("Name", exact=True).fill("default-ui-edited")
    form.get_by_label("Priority").fill("9")
    form.get_by_role("button", name="Save", exact=True).click()
    expect(row(page, "default-ui-edited").get_by_text("9", exact=True).is_visible(), "edited priority not shown")
    delete_row = row(page, "default-ui-edited")
    delete_row.get_by_role("button", name="Delete", exact=True).click()
    confirm = dialog(page, "Delete scene")
    confirm.get_by_role("button", name="Cancel").click()
    expect(row(page, "default-ui-edited").is_visible(), "scene deleted after cancel")
    row(page, "default-ui-edited").get_by_role("button", name="Delete", exact=True).click()
    dialog(page, "Delete scene").get_by_role("button", name="Delete", exact=True).click()
    page.get_by_text("default-ui-edited", exact=True).wait_for(state="detached")
    page.get_by_role("button", name="New scene", exact=True).click()
    form = dialog(page, "New scene")
    form.get_by_label("Name", exact=True).fill("default-ui-final")
    form.get_by_label("Priority").fill("1")
    form.get_by_role("button", name="Default scene: No", exact=True).click()
    form.get_by_role("button", name="Save", exact=True).click()
    row(page, "default-ui-final")
    pagination_size(page)


def lifecycle_clone_export_import(page: Page, server_name: str, port: int) -> None:
    page.get_by_role("button", name="Back to server", exact=True).click()
    page.wait_for_url("**/servers/*")
    page.get_by_role("button", name="Start", exact=True).click()
    page.get_by_role("button", name="Stop", exact=True).wait_for(state="visible")
    page.get_by_role("button", name="Stop", exact=True).click()
    page.get_by_role("button", name="Start", exact=True).wait_for(state="visible")
    goto(page, "/servers", "Servers")
    page.get_by_role("button", name="Table view").click()
    page.get_by_label("Search servers").fill(server_name)
    page.wait_for_timeout(400)
    target = row(page, server_name)
    with page.expect_download() as download_info:
        target.get_by_label("Export").click()
    expect(download_info.value.suggested_filename.endswith(".mockx.json"), "server export filename invalid")
    target.get_by_label("Clone").click()
    clone_name = f"{server_name} (copy)"
    row(page, clone_name)
    servers = suite.data(suite.api("GET", "/servers?pageNumber=1&pageSize=100", suite.token))["records"]
    clone = next(item for item in servers if item["name"] == clone_name)
    suite.created_server_ids.add(int(clone["id"]))
    malformed = {"name": "bad.json", "mimeType": "application/json", "buffer": b"{broken"}
    page.get_by_role("button", name="Import", exact=True).locator("input[type=file]").set_input_files(malformed)
    wait_snackbar(page, "Invalid server configuration file")
    clone_row = row(page, clone_name)
    clone_row.get_by_label("Delete").click()
    dialog(page, "Delete server").get_by_role("button", name="Cancel").click()
    expect(row(page, clone_name).is_visible(), "clone deleted after cancel")
    clone_row = row(page, clone_name)
    clone_row.get_by_label("Start").click()
    time.sleep(0.8)
    requests.get(f"http://127.0.0.1:{clone['port']}/health-ui", timeout=5)
    clone_row = row(page, clone_name)
    clone_row.get_by_label("Stop").click()
    clone_row = row(page, clone_name)
    clone_row.get_by_label("Delete").click()
    dialog(page, "Delete server").get_by_role("button", name="Delete", exact=True).click()
    page.get_by_text(clone_name, exact=True).wait_for(state="detached")
    suite.created_server_ids.discard(int(clone["id"]))


def conversations(page: Page, server_name: str) -> None:
    goto(page, "/conversations", "Conversations")
    page.get_by_role("button", name="New conversation", exact=True).click()
    form = dialog(page, "New conversation")
    expect(form.get_by_role("button", name="Create", exact=True).is_disabled(), "incomplete conversation must be disabled")
    form.get_by_label("Title").fill("UI acceptance conversation")
    form.locator(".MuiSelect-select").nth(0).click()
    page.get_by_role("option", name=server_name, exact=True).click()
    form.get_by_role("button", name="Create", exact=True).click()
    page.wait_for_url("**/conversations/*")
    page.get_by_label("Describe the mock endpoint").wait_for(state="visible")
    page.get_by_role("button", name="Back to conversations").click()
    page.get_by_label("Search conversations").fill("UI acceptance")
    page.get_by_role("button", name="Search", exact=True).click()
    conv_row = row(page, "UI acceptance conversation")
    conv_row.get_by_role("button", name="Rename").click()
    rename = dialog(page, "Rename conversation")
    rename.get_by_label("Title").fill("UI acceptance renamed")
    rename.get_by_role("button", name="Save").click()
    conv_row = row(page, "UI acceptance renamed")
    conv_row.get_by_role("button", name="Archive").click()
    row(page, "UI acceptance renamed").get_by_text("Archived", exact=True).wait_for(state="visible")
    page.locator("form").get_by_role("combobox").click()
    page.get_by_role("option", name="Archived", exact=True).click()
    archived = row(page, "UI acceptance renamed")
    archived.get_by_role("button", name="Open").click()
    page.wait_for_url("**/conversations/*")
    expect(page.get_by_label("This conversation is archived.").is_disabled(), "archived composer should be disabled")
    page.get_by_role("button", name="Back to conversations").click()
    archived = row(page, "UI acceptance renamed")
    archived.get_by_role("button", name="Restore").click()
    page.locator("form").get_by_role("combobox").click()
    page.get_by_role("option", name="All states", exact=True).click()
    restored = row(page, "UI acceptance renamed")
    restored.get_by_role("button", name="Delete").click()
    dialog(page, "Delete conversation").get_by_role("button", name="Cancel").click()
    restored = row(page, "UI acceptance renamed")
    restored.get_by_role("button", name="Delete").click()
    dialog(page, "Delete conversation").get_by_role("button", name="Delete", exact=True).click()
    page.get_by_text("UI acceptance renamed", exact=True).wait_for(state="detached")


def templates(page: Page, server_name: str) -> None:
    goto(page, "/servers", "Servers")
    page.get_by_role("button", name="Table view").click()
    page.get_by_label("Search servers").fill(server_name)
    page.wait_for_timeout(400)
    row(page, server_name).get_by_role("button", name="Configure").click()
    page.get_by_role("button", name="Save as template", exact=True).click()
    wait_snackbar(page, "Server saved as template")
    goto(page, "/templates", "Templates")
    page.get_by_label("Search templates").fill(f"{server_name} template")
    page.wait_for_timeout(500)
    page.get_by_label("Protocol").select_option("HTTP")
    page.get_by_label("Category").fill("DEVELOPMENT")
    page.get_by_label("Scope").select_option("USER")
    card = page.locator(".MuiPaper-root", has_text=f"{server_name} template").filter(has=page.get_by_role("button", name="View")).first
    card.wait_for(state="visible")
    card.get_by_role("button", name="View").click()
    detail = page.locator('[role="dialog"]:visible')
    detail.wait_for(state="visible")
    detail.get_by_text("health-ui-edited", exact=True).wait_for(state="visible")
    detail.get_by_role("button", name="Close").click()
    with page.expect_download() as download_info:
        card.get_by_label("Export template").click()
    expect(download_info.value.suggested_filename.endswith(".json"), "template export filename invalid")
    card.get_by_role("button", name="Instantiate").click()
    instantiate = dialog(page, "Instantiate template")
    instance_name = f"ui-inst-{RUN_ID}"
    instantiate.get_by_label("Server name").fill(instance_name)
    instantiate.get_by_label("Port").fill(str(free_port()))
    instantiate.get_by_role("button", name="Create", exact=True).click()
    page.wait_for_url("**/servers/*")
    server_id = int(page.url.rstrip("/").split("/")[-1])
    suite.created_server_ids.add(server_id)
    goto(page, "/templates", "Templates")
    malformed = {"name": "bad-template.json", "mimeType": "application/json", "buffer": b"not-json"}
    page.locator('input[type="file"][accept*="application/json"]').set_input_files(malformed)
    wait_any_snackbar(page)
    page.get_by_label("Search templates").fill(f"{server_name} template")
    page.wait_for_timeout(500)
    page.get_by_label("Scope").select_option("USER")
    pagination_size(page)
    card = page.locator(".MuiPaper-root", has_text=f"{server_name} template").filter(has=page.get_by_label("Delete")).first
    card.get_by_label("Delete").click()
    with page.expect_response(lambda r: f"/api/templates/" in r.url and r.request.method == "DELETE") as delete_info:
        dialog(page, "Delete template").get_by_role("button", name="Delete", exact=True).click()
    expect(delete_info.value.status == 200, f"personal template delete returned HTTP {delete_info.value.status}")


def request_logs(page: Page, server_name: str, port: int) -> None:
    goto(page, "/servers", "Servers")
    page.get_by_role("button", name="Table view").click()
    page.get_by_label("Search servers").fill(server_name)
    page.wait_for_timeout(400)
    row(page, server_name).get_by_label("Start").click()
    row(page, server_name).get_by_label("Stop").wait_for(state="visible")
    response = requests.get(f"http://127.0.0.1:{port}/health-ui", timeout=5)
    expect(response.status_code == 200, f"mock traffic returned {response.status_code}")
    goto(page, "/requests", "Request logs")
    page.get_by_label("Search resources or errors").fill(server_name)
    page.get_by_label("Trace ID").fill("")
    pick(page, "Server", server_name)
    pick(page, "Protocol", "HTTP")
    pick(page, "Status", "MATCHED")
    page.get_by_role("textbox", name="From", exact=True).fill("")
    page.get_by_role("textbox", name="To", exact=True).fill("")
    page.get_by_role("button", name="Apply filters").click()
    event = page.locator("button.log-event").first
    event.wait_for(state="visible")
    with page.expect_download() as download_info:
        page.get_by_role("button", name="Export page").click()
    expect(download_info.value.suggested_filename.endswith(".json"), "request export filename invalid")
    event.click()
    inspector = page.locator(".log-inspector")
    inspector.get_by_role("tab", name="Response").click()
    inspector.get_by_role("tab", name="Request").click()
    inspector.get_by_role("button", name="Record as mock").click()
    wait_snackbar(page, "Mock created from request")
    inspector.get_by_role("button", name="Copy trace ID", exact=True).click()
    wait_snackbar(page, "Copied")
    page.keyboard.press("Escape")
    page.get_by_role("button", name="Refresh").click()
    pagination_size(page)


def deleted_snapshot(page: Page) -> None:
    goto(page, "/requests", "Request logs")
    pick(page, "Server", "All servers")
    pick(page, "Protocol", "All protocols")
    pick(page, "Status", "All statuses")
    page.get_by_label("Search resources or errors").fill("(copy)")
    page.get_by_role("button", name="Apply filters").click()
    event = page.locator("button.log-event").first
    event.wait_for(state="visible")
    event.click()
    inspector = page.locator(".log-inspector")
    inspector.get_by_text("retained snapshot", exact=False).wait_for(state="visible")
    expect(inspector.get_by_role("button", name="Record as mock").count() == 0, "deleted snapshot should not be recordable")
    expect(inspector.get_by_role("button", name="Open server").count() == 0, "deleted snapshot should not link to a server")
    page.keyboard.press("Escape")


def audit(page: Page, server_name: str) -> None:
    goto(page, "/audit", "Audit trail")
    page.get_by_label("Search actor or resource").fill(server_name)
    page.wait_for_timeout(400)
    selects = page.locator(".server-toolbar").get_by_role("combobox")
    selects.nth(0).click(); page.get_by_role("option", name="SERVER", exact=True).click()
    selects.nth(1).click(); page.get_by_role("option", name="UPDATE", exact=True).click()
    expect(page.get_by_text("No audit events match these filters.").is_visible() or page.get_by_role("row").count() > 1, "audit filter did not render a result state")
    pagination_size(page)


def users_admin(page: Page) -> None:
    goto(page, "/users", "Users")
    page.get_by_role("button", name="New user", exact=True).click()
    form = dialog(page, "New user")
    suite.created_username = f"ui-user-{RUN_ID}"
    form.get_by_label("Username").fill(suite.created_username)
    form.get_by_label("Name", exact=True).fill("UI Acceptance User")
    form.get_by_label("Password").fill("changeme123")
    form.get_by_role("button", name="Save").click()
    target = row(page, suite.created_username)
    target.get_by_role("button", name="Edit").click()
    form = dialog(page, "Edit user")
    form.get_by_label("Name", exact=True).fill("UI Acceptance Edited")
    form.get_by_role("button", name="Save").click()
    target = row(page, suite.created_username)
    target.get_by_role("button", name="Reset password").click()
    reset = dialog(page, "Reset password")
    reset.get_by_label("New password").fill("changeme456")
    reset.get_by_role("button", name="Reset", exact=True).click()
    target = row(page, suite.created_username)
    target.get_by_role("button", name="Disable").click()
    row(page, suite.created_username).get_by_role("button", name="Enable").wait_for(state="visible")
    row(page, suite.created_username).get_by_role("button", name="Enable").click()
    row(page, suite.created_username).get_by_role("button", name="Disable").wait_for(state="visible")
    pagination_size(page)


def switch_to_admin_and_test_users(page: Page) -> None:
    if not page.url.endswith("/login"):
        page.get_by_role("button", name="Account menu").first.click()
        page.get_by_role("menuitem", name="Sign out").click()
        page.wait_for_url("**/login")
    login_ui(page, ADMIN, ADMIN_PASSWORD, "/users")
    users_admin(page)


def roles_admin(page: Page) -> None:
    goto(page, "/roles", "Roles & permissions")
    page.get_by_role("button", name="ADMIN", exact=True).wait_for(state="visible")
    role_buttons = page.get_by_role("button", name=re.compile("^(ADMIN|USER)$"))
    role_buttons.first.click()
    boxes = page.get_by_role("checkbox")
    expect(boxes.count() > 0, "no permissions available")
    checkbox = boxes.first
    original = checkbox.is_checked()
    try:
        checkbox.click()
        page.get_by_role("button", name="Save permissions", exact=True).click()
        wait_snackbar(page, "Role permissions saved")
    finally:
        current = page.get_by_role("checkbox").first
        if current.is_checked() != original:
            current.click()
            page.get_by_role("button", name="Save permissions", exact=True).click()
            wait_snackbar(page, "Role permissions saved")


def mobile_navigation(context: BrowserContext) -> None:
    mobile = context.new_page()
    suite.attach_page(mobile)
    mobile.set_viewport_size({"width": 390, "height": 844})
    mobile.goto(WEB, wait_until="domcontentloaded")
    mobile.evaluate("localStorage.clear()")
    mobile.evaluate("localStorage.setItem('mockx_locale', 'en')")
    login_ui(mobile, USER, PASSWORD, "/servers")
    for label, path in (("Dashboard", "/dashboard"), ("Servers", "/servers"), ("Request logs", "/requests"),
                        ("Audit trail", "/audit"), ("Conversations", "/conversations"), ("Templates", "/templates")):
        mobile.get_by_role("button", name="Open navigation").click()
        drawer = mobile.get_by_role("presentation").filter(has=mobile.get_by_text("mockx", exact=False)).first
        drawer.get_by_role("button", name=label, exact=True).click()
        mobile.wait_for_url(f"**{path}")
    mobile.get_by_role("button", name="Open navigation").click()
    mobile.get_by_role("button", name="Account menu").last.click()
    expect(mobile.get_by_role("menuitem", name="Sign out").is_visible(), "mobile account menu missing")
    suite.screenshot("mobile-navigation")
    mobile.keyboard.press("Escape")
    mobile.close()


def cleanup() -> None:
    print("\n[CLEANUP]")
    if suite.token:
        try:
            servers = suite.data(suite.api("GET", "/servers?pageNumber=1&pageSize=100", suite.token))["records"]
            for server in servers:
                if int(server["id"]) in suite.created_server_ids or str(server["name"]).startswith(("ui-full-", "ui-inst-")):
                    suite.api("POST", f"/servers/{server['id']}/stop", suite.token)
                    suite.api("DELETE", f"/servers/{server['id']}", suite.token)
                    print(f"  removed server {server['id']} {server['name']}")
        except Exception as error:
            print(f"  server cleanup failed: {error}")
        try:
            templates = suite.data(suite.api("GET", "/templates?pageNumber=1&pageSize=100&scope=USER", suite.token))["records"]
            owned = [template for template in templates if str(template["name"]).startswith("ui-full-")]
            if owned and suite.admin_token:
                roles = suite.data(suite.api("GET", "/roles", suite.admin_token, workspace=False))
                user_role = next(role for role in roles if role["name"] == "USER")
                original_permissions = list(user_role["permissions"])
                try:
                    if "TEMPLATE_DELETE" not in original_permissions:
                        suite.data(suite.api("PUT", f"/roles/{user_role['id']}/permissions", suite.admin_token,
                                             workspace=False, json={"permissions": original_permissions + ["TEMPLATE_DELETE"]}))
                    cleanup_login = suite.data(suite.api("POST", "/auth/login", workspace=False,
                                                         json={"username": USER, "password": PASSWORD}))
                    cleanup_token = cleanup_login["token"]
                    for template in owned:
                        response = suite.api("DELETE", f"/templates/{template['id']}", cleanup_token)
                        print(f"  template {template['id']} cleanup: HTTP {response.status_code}")
                finally:
                    suite.api("PUT", f"/roles/{user_role['id']}/permissions", suite.admin_token,
                              workspace=False, json={"permissions": original_permissions})
                    print("  restored USER role permissions after template cleanup")
        except Exception as error:
            print(f"  template cleanup failed: {error}")
        if suite.created_workspace_id:
            try:
                response = suite.api("DELETE", f"/workspaces/{suite.created_workspace_id}", suite.token, workspace=False)
                print(f"  temporary workspace cleanup: HTTP {response.status_code}")
            except Exception as error:
                print(f"  workspace cleanup failed: {error}")
        if suite.created_fixture_workspace_id:
            try:
                response = suite.api("DELETE", f"/workspaces/{suite.created_fixture_workspace_id}", suite.token,
                                     workspace=False)
                print(f"  fixture workspace cleanup: HTTP {response.status_code}")
            except Exception as error:
                print(f"  fixture workspace cleanup failed: {error}")
    if suite.admin_token and suite.created_username:
        try:
            users = suite.data(suite.api("GET", "/users?pageNumber=1&pageSize=100", suite.admin_token, workspace=False))["records"]
            created = next((item for item in users if item["username"] == suite.created_username), None)
            if created and created["status"] == "ENABLED":
                suite.api("POST", f"/users/{created['id']}/disable", suite.admin_token, workspace=False)
                print(f"  disabled retained test user {suite.created_username} (user deletion is not supported)")
        except Exception as error:
            print(f"  user cleanup failed: {error}")


def write_report() -> None:
    unexpected_http = [item for item in suite.http_errors if not item["expected"]]
    report = {
        "runId": RUN_ID,
        "web": WEB,
        "api": API_BASE,
        "passed": suite.passed,
        "failed": suite.failed,
        "skipped": suite.skipped,
        "unexpectedHttpErrors": unexpected_http,
        "consoleErrors": suite.console_errors,
    }
    (EVIDENCE / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    print("\n" + "=" * 72)
    print(f"PASSED: {len(suite.passed)}  FAILED: {len(suite.failed)}  SKIPPED: {len(suite.skipped)}")
    print(f"UNEXPECTED HTTP >=400: {len(unexpected_http)}  CONSOLE ERRORS: {len(suite.console_errors)}")
    print(f"EVIDENCE: {EVIDENCE}")
    if suite.failed:
        print("FAILURES:")
        for item in suite.failed:
            print(f"  - {item['name']}: {item['detail']}")
    if unexpected_http:
        print("UNEXPECTED HTTP ERRORS:")
        for item in unexpected_http:
            print(f"  - [{item['case']}] {item['status']} {item['method']} {item['url']}")
    if suite.console_errors:
        print("CONSOLE ERRORS:")
        for item in suite.console_errors:
            print(f"  - [{item['case']}] {item['text']}")
    print("=" * 72)


def main() -> int:
    EVIDENCE.mkdir(parents=True, exist_ok=True)
    setup_api()
    server_name = f"ui-full-{RUN_ID}"
    edited_server_name = f"{server_name}-edited"
    port = free_port()
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch(headless=True)
        context = browser.new_context(viewport={"width": 1440, "height": 1000}, accept_downloads=True)
        context.add_init_script("localStorage.setItem('mockx_locale', 'en');")
        context.grant_permissions(["clipboard-read", "clipboard-write"], origin=WEB)
        context.tracing.start(screenshots=True, snapshots=True, sources=True)
        page = context.new_page()
        suite.attach_page(page)
        suite.skip("Conversation AI send/continue/attachments/agent confirmation", "Requires configured external LLM and optional OSS storage")
        try:
            suite.case("Login/register validation and navigation", lambda: auth_routes(page))
            suite.case("Desktop shell navigation, workspace, account, theme and locale", lambda: shell_desktop(page))
            suite.case("Dashboard range, filters, refresh and links", lambda: dashboard(page))
            suite.case("Servers views and create validation", lambda: create_server(page, server_name, port))
            suite.case("Servers search, filters, sort and pagination", lambda: server_list_controls(page, server_name))
            suite.case("Server edit", lambda: edit_server(page, server_name, edited_server_name))
            suite.case("Server detail, copy, tabs, health and endpoint create/edit", lambda: server_detail_endpoint(page, edited_server_name))
            suite.case("Endpoint detail scene CRUD, priority and default warning", lambda: scenes(page))
            suite.case("Server start/stop, clone, export, malformed import and delete", lambda: lifecycle_clone_export_import(page, edited_server_name, port))
            suite.case("Conversations create/search/rename/archive/restore/open/delete", lambda: conversations(page, edited_server_name))
            suite.case("Templates filters/view/export/instantiate/import/pagination/delete", lambda: templates(page, edited_server_name))
            suite.case("Request logs filters/drawer/tabs/export/record", lambda: request_logs(page, edited_server_name, port))
            suite.case("Request log retained deleted-server snapshot", lambda: deleted_snapshot(page))
            suite.case("Audit filters and pagination", lambda: audit(page, edited_server_name))
            suite.screenshot("desktop-final")
            suite.case("Admin users create/edit/reset/disable/enable", lambda: switch_to_admin_and_test_users(page))
            suite.case("Roles select/toggle/save and restore permissions", lambda: roles_admin(page))
            suite.case("Mobile drawer navigation at 390x844", lambda: mobile_navigation(context))
        finally:
            context.tracing.stop(path=str(EVIDENCE / "trace.zip"))
            browser.close()
            cleanup()
    unexpected_http = [item for item in suite.http_errors if not item["expected"]]
    suite.case("No unexpected HTTP responses >=400", lambda: expect(not unexpected_http, json.dumps(unexpected_http[:10])))
    suite.case("No browser console errors", lambda: expect(not suite.console_errors, json.dumps(suite.console_errors[:10])))
    write_report()
    return 1 if suite.failed else 0


if __name__ == "__main__":
    sys.exit(main())
