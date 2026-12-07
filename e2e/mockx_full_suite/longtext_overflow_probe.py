# -*- coding: utf-8 -*-
"""长文本溢出抽查（组件矩阵批次 3 遗留 ⬜）：超长服务器名/描述/端点路径/场景名/对话标题
在各页面（卡片、表格、抽屉、Tab、面包屑）下不破坏布局、不横向撑破容器。"""
import io
import sys
import time

import requests
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

from playwright.sync_api import sync_playwright

FRONT = "http://127.0.0.1:9879"
API = "http://127.0.0.1:9878"
LONG_NAME = "超长名称压测-" + "很长的服务器名称" * 12
LONG_DESC = "超长描述压测-" + "这是一段非常长的描述文本" * 20
LONG_PATH = "/very/long/path/" + "segment" * 15
ISSUES = []


def headers():
    tok = requests.post(f"{API}/api/auth/login", json={"username": "e2e", "password": "changeme123"}, timeout=10).json()["data"]["token"]
    wss = requests.get(f"{API}/api/workspaces", headers={"Authorization": f"Bearer {tok}"}, timeout=10).json()["data"]["items"]
    return {"Authorization": f"Bearer {tok}", "X-Workspace-Id": str(wss[0]["id"])}


def check_overflow(page, label):
    """横向溢出检测：body 滚动宽度不应超过视口太多（>40px 视为撑破）。"""
    over = page.evaluate("document.documentElement.scrollWidth - document.documentElement.clientWidth")
    if over > 40:
        ISSUES.append(f"{label}: 横向溢出 {over}px")
        print(f"  ✗ {label} 横向溢出 {over}px")
    else:
        print(f"  ✓ {label} 无横向溢出 (delta={over}px)")


def cleanup(h):
    svs = requests.get(f"{API}/api/servers", headers=h, params={"size": 100}, timeout=10).json()["data"]["items"]
    for s in svs:
        if s["name"].startswith("超长名称压测"):
            if s["status"] == "RUNNING":
                requests.post(f"{API}/api/servers/{s['id']}/stop", headers=h, timeout=10)
            requests.delete(f"{API}/api/servers/{s['id']}", headers=h, timeout=10)


def run():
    h = headers()
    cleanup(h)
    # 造长文本数据：服务器 + 端点 + 场景
    sv = requests.post(f"{API}/api/servers", headers=h, json={
        "name": LONG_NAME, "description": LONG_DESC, "protocol": "HTTP",
        "host": "127.0.0.1", "port": 18660, "tlsEnabled": False}, timeout=15).json()["data"]
    ep = requests.post(f"{API}/api/servers/{sv['id']}/endpoints", headers=h, json={
        "name": "超长端点名" * 10, "route": {"method": "GET", "path": LONG_PATH}}, timeout=15).json()["data"]
    requests.post(f"{API}/api/endpoints/{ep['id']}/scenes", headers=h, json={
        "name": "超长场景名" * 12, "condition": None, "priority": 0,
        "responsePayload": {"status_code": 200, "body": {"ok": True}}}, timeout=15).json()
    requests.post(f"{API}/api/servers/{sv['id']}/start", headers=h, timeout=15)
    import socket
    for _ in range(20):
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
            s.settimeout(0.5)
            if s.connect_ex(("127.0.0.1", 18660)) == 0:
                break
        time.sleep(0.5)

    with sync_playwright() as p:
        b = p.chromium.launch(headless=True)
        pg = b.new_context(viewport={"width": 1600, "height": 900}, locale="zh-CN").new_page()
        pg.goto(f"{FRONT}/login", wait_until="networkidle")
        pg.locator("input[type=text]").first.fill("e2e")
        pg.locator("input[type=password]").first.fill("changeme123")
        pg.get_by_role("button", name="登录").click()
        pg.wait_for_url("**/servers**", timeout=20000)
        pg.wait_for_timeout(1500)

        pg.screenshot(path="audit2/longtext_servers.png")
        check_overflow(pg, "服务器页·长名卡片")
        # 服务器详情页（面包屑+Tab+描述）
        pg.goto(f"{FRONT}/servers/{sv['id']}", wait_until="networkidle")
        pg.wait_for_timeout(1200)
        pg.screenshot(path="audit2/longtext_server_detail.png")
        check_overflow(pg, "服务器详情·长描述")
        # 端点详情（长路径）
        pg.goto(f"{FRONT}/servers/{sv['id']}/endpoints/{ep['id']}", wait_until="networkidle")
        pg.wait_for_timeout(1200)
        pg.screenshot(path="audit2/longtext_endpoint.png")
        check_overflow(pg, "端点详情·长路径")
        # 请求日志页（长定位符行）
        import requests as rq
        rq.get("http://127.0.0.1:18660" + LONG_PATH, timeout=5)
        pg.goto(f"{FRONT}/requests", wait_until="networkidle")
        pg.wait_for_timeout(1500)
        pg.screenshot(path="audit2/longtext_logs.png")
        check_overflow(pg, "请求日志·长定位符行")
        b.close()

    cleanup(headers())
    print("\n===== 长文本溢出抽查 =====")
    for i in ISSUES:
        print(" -", i)
    if not ISSUES:
        print("全部通过：无横向溢出")


if __name__ == "__main__":
    run()
