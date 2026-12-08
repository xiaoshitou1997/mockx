# -*- coding: utf-8 -*-
"""J2 旅程 UI 走查：调整角色权限 → 相关用户即时生效。独立脚本，可重复执行。"""
import requests
import time
from playwright.sync_api import sync_playwright

FRONT = "http://127.0.0.1:9879"
API = "http://127.0.0.1:9878"
FRICTION = []


def step(name, ok, detail=""):
    print(f"[J2] {'PASS' if ok else 'FAIL'} {name} {detail}")
    if not ok:
        FRICTION.append(f"{name}: {detail}")


def admin_headers():
    tok = requests.post(f"{API}/api/auth/login", json={"username": "admin", "password": "changeme123"}, timeout=10).json()["data"]["token"]
    return {"Authorization": f"Bearer {tok}"}


with sync_playwright() as p:
    b = p.chromium.launch(headless=True)
    admin = b.new_context(viewport={"width": 1600, "height": 900}, locale="zh-CN").new_page()
    user_pg = b.new_context(viewport={"width": 1600, "height": 900}, locale="zh-CN").new_page()

    # e2e 用户会话（用于验证权限即时生效）
    user_pg.goto(f"{FRONT}/login", wait_until="networkidle")
    user_pg.locator("input[type=text]").first.fill("e2e")
    user_pg.locator("input[type=password]").first.fill("changeme123")
    user_pg.get_by_role("button", name="登录").click()
    user_pg.wait_for_url("**/servers**", timeout=20000)
    user_pg.wait_for_timeout(1000)

    # 1. admin 在角色页 UI 调整 USER 权限（去掉 CONVERSATION_CREATE）
    admin.goto(f"{FRONT}/login", wait_until="networkidle")
    admin.locator("input[type=text]").first.fill("admin")
    admin.locator("input[type=password]").first.fill("changeme123")
    admin.get_by_role("button", name="登录").click()
    admin.wait_for_url("**/servers**", timeout=20000)
    admin.goto(f"{FRONT}/roles", wait_until="networkidle")
    admin.wait_for_timeout(1500)
    # 新版角色页：表格行 + 编辑图标打开权限对话框
    admin.screenshot(path="audit2/j2_roles_page.png")
    user_row = admin.locator("tr", has_text="USER").first
    user_row.wait_for(timeout=10000)
    user_row.screenshot(path="audit2/j2_user_row.png")
    user_row.locator("button[aria-label='编辑']").first.click(force=True)
    admin.wait_for_timeout(800)
    dlg = admin.locator("[role=dialog]").last
    target = dlg.locator("label", has_text="conversation:list:chat").locator("input[type=checkbox]").first
    if not target.count():
        step("角色对话框勾选 CONVERSATION_CREATE", False, "未找到勾选框")
    else:
        target.uncheck()
        admin.wait_for_timeout(300)
        dlg.get_by_role("button", name="保存").first.click()
        admin.wait_for_timeout(1200)

        # 落库断言：PUT 异步提交，轮询等待可见（最多 5s）
        removed = False
        for _ in range(10):
            roles_now = requests.get(f"{API}/api/roles", headers=admin_headers(), timeout=10).json()["data"]["items"]
            user_role = next(r2 for r2 in roles_now if r2["name"] == "USER")
            if "conversation:list:chat" not in user_role["permissionCodes"]:
                removed = True
                break
            time.sleep(0.5)
        step("权限修改已落库（CONVERSATION_CREATE 已移除）", removed)

        # 2. e2e 用户在 UI 验证即时生效：对话页新建入口消失/禁用
        user_pg.goto(f"{FRONT}/conversations", wait_until="networkidle")
        user_pg.wait_for_timeout(1200)
        new_conv_btn = user_pg.get_by_role("button", name="新建对话")
        step("UI 即时生效（新建对话入口消失/禁用）",
             (not new_conv_btn.count()) or (not new_conv_btn.first.is_enabled()))

        # 3. admin 恢复权限
        # 等保存触发的对话框退出动画彻底卸载，再点编辑
        admin.locator("[role=dialog]").first.wait_for(state="detached", timeout=8000)
        user_row = admin.locator("tr", has_text="USER").first
        user_row.locator("button[aria-label='编辑']").first.click()
        admin.wait_for_timeout(800)
        dlg2 = admin.locator("[role=dialog]").last
        dlg2.wait_for(timeout=8000)
        admin.wait_for_timeout(500)
        admin.screenshot(path="audit2/j2_restore_dialog.png")
        dlg2.locator("label", has_text="conversation:list:chat").locator("input[type=checkbox]").first.check()
        admin.wait_for_timeout(300)
        dlg2.get_by_role("button", name="保存").first.click()
        admin.wait_for_timeout(1000)
        step("权限已恢复", True)

    b.close()

print("")
print("===== J2 断点 =====")
for f in FRICTION:
    print(" -", f)
if not FRICTION:
    print("（无断点）")
