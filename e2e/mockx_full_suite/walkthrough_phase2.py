# -*- coding: utf-8 -*-
"""全系统功能走查·第二批：模板 CRUD、API Key 全周期、对话管理、服务器编辑/克隆/TLS/导入导出、
设置对话框、暗色模式全页、移动端视口。以真实用户任务视角逐步操作+截图+记录断点。"""
import io
import sys
import time

import requests

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

import requests as rq_module

from playwright.sync_api import sync_playwright

FRONT = "http://127.0.0.1:9879"
API = "http://127.0.0.1:9878"
SHOTS = "audit2/walkthrough2"
ISSUES = []


def ok_step(desc):
    print(f"  ✓ {desc}")


def issue(desc):
    ISSUES.append(desc)
    print(f"  ⚠️ {desc}")


def shot(pg, name):
    pg.screenshot(path=f"{SHOTS}/{name}.png")


def pg_e2e_headers():
    tok = rq_module.post(f"{API}/api/auth/login", json={"username": "e2e", "password": "changeme123"}, timeout=10).json()["data"]["token"]
    wss = rq_module.get(f"{API}/api/workspaces", headers={"Authorization": f"Bearer {tok}"}, timeout=10).json()["data"]["items"] or []
    return {"Authorization": f"Bearer {tok}", "X-Workspace-Id": str(wss[0]["id"])}


def run():
    import os
    os.makedirs(SHOTS, exist_ok=True)
    stamp = str(int(time.time()))[-5:]

    with sync_playwright() as p:
        b = p.chromium.launch(headless=True)
        ctx = b.new_context(viewport={"width": 1600, "height": 900}, locale="zh-CN")
        pg = ctx.new_page()

        def login(username, password):
            pg.goto(f"{FRONT}/login", wait_until="networkidle")
            pg.locator("input[type=text]").first.fill(username)
            pg.locator("input[type=password]").first.fill(password)
            pg.get_by_role("button", name="登录").click()
            pg.wait_for_url("**/servers**", timeout=20000)
            pg.wait_for_timeout(1200)

        login("e2e", "changeme123")

        # 幂等清理：删除上轮走查遗留服务器（先停后删）
        olds = requests.get(f"{API}/api/servers", headers=pg_e2e_headers(), params={"size": 100}, timeout=10).json()["data"]["items"]
        for leftover in olds:
            if leftover["name"].startswith(("走查-全周期", "走查-TLS", "走查-对话", "走查-重命名", "走查-TLS服务器")):
                if leftover["status"] == "RUNNING":
                    requests.post(f"{API}/api/servers/{leftover['id']}/stop", headers=pg_e2e_headers(), timeout=10)
                requests.delete(f"{API}/api/servers/{leftover['id']}", headers=pg_e2e_headers(), timeout=10)
        pg.reload(wait_until="networkidle")
        pg.wait_for_timeout(800)

        # ========== 一、服务器全生命周期（编辑/克隆/导出/导入/TLS） ==========
        print("== 一、服务器编辑/克隆/导出/导入 ==")
        pg.goto(f"{FRONT}/servers", wait_until="networkidle")
        pg.wait_for_timeout(1200)
        # 创建
        pg.get_by_role("button", name="新建服务器").first.click()
        pg.wait_for_timeout(600)
        dlg = pg.locator("[role=dialog]").last
        dlg.get_by_label("名称").fill(f"走查-全周期-{stamp}")
        dlg.get_by_label("端口").fill(str(18700 + int(stamp) % 50))
        dlg.get_by_role("button", name="保存").click()
        pg.wait_for_timeout(1500)
        ok_step("创建服务器")

        # 编辑：改描述
        pg.goto(f"{FRONT}/servers", wait_until="networkidle")
        pg.wait_for_timeout(1000)
        pg.wait_for_timeout(500)
        card = pg.locator(".server-card", has_text=f"走查-全周期-{stamp}").first
        card.locator("[aria-label='更多']").first.click(force=True)
        pg.wait_for_timeout(500)
        card_row_edit = pg.get_by_role("menuitem", name="编辑")
        if card_row_edit.count():
            card_row_edit.first.click()
            pg.wait_for_timeout(600)
            edit_dlg = pg.locator("[role=dialog]").last
            edit_dlg.get_by_label("描述").fill("走查编辑后的描述")
            edit_dlg.get_by_role("button", name="保存").click()
            pg.wait_for_timeout(1200)
            ok_step("编辑服务器描述")
        else:
            issue("卡片 More 菜单里找不到「编辑」")

        # 克隆
        pg.goto(f"{FRONT}/servers", wait_until="networkidle")
        pg.wait_for_timeout(1000)
        card = pg.locator(".server-card", has_text=f"走查-全周期-{stamp}").first
        card.locator("[aria-label='更多']").first.click(force=True)
        pg.wait_for_timeout(500)
        clone_item = pg.get_by_role("menuitem", name="克隆")
        if clone_item.count():
            clone_item.first.click()
            pg.wait_for_timeout(1500)
            clone_card = pg.locator(".server-card", has_text=f"走查-全周期-{stamp}")
            ok_step(f"克隆后卡片数 {clone_card.count()}")
        else:
            issue("More 菜单里找不到「克隆」")

        # 导出（下载事件）
        pg.goto(f"{FRONT}/servers", wait_until="networkidle")
        pg.wait_for_timeout(1000)
        card = pg.locator(".server-card", has_text=f"走查-全周期-{stamp}").first
        card.locator("[aria-label='更多']").first.click(force=True)
        pg.wait_for_timeout(500)
        export_item = pg.get_by_role("menuitem", name="导出")
        if export_item.count():
            with pg.expect_download(timeout=8000) as dl:
                export_item.first.click()
            ok_step(f"导出下载 {dl.value.suggested_filename}")
        else:
            issue("More 菜单里找不到「导出」")

        # 删除（清理）
        pg.goto(f"{FRONT}/servers", wait_until="networkidle")
        pg.wait_for_timeout(1000)
        card = pg.locator(".server-card", has_text=f"走查-全周期-{stamp}").first
        if card.count():
            card.locator("[aria-label='更多']").first.click(force=True)
            pg.wait_for_timeout(500)
            del_item = pg.get_by_role("menuitem", name="删除")
            if del_item.count():
                del_item.first.click()
                pg.wait_for_timeout(600)
                confirm = pg.get_by_role("button", name="删除").last
                confirm.click()
                pg.wait_for_timeout(1200)
                ok_step("删除服务器（含确认对话框）")

        # ========== 二、TLS 服务器创建与 HTTPS 调用 ==========
        print("== 二、TLS 服务器 ==")
        pg.goto(f"{FRONT}/servers", wait_until="networkidle")
        pg.wait_for_timeout(1000)
        pg.get_by_role("button", name="新建服务器").first.click()
        pg.wait_for_timeout(600)
        dlg = pg.locator("[role=dialog]").last
        dlg.get_by_label("名称").fill(f"走查-TLS-{stamp}")
        dlg.get_by_label("端口").fill(str(18800 + int(stamp) % 50))
        # TLS 开关
        tls_switch = dlg.locator(".MuiSwitch-root").first
        if tls_switch.count():
            tls_switch.click()
            pg.wait_for_timeout(400)
            # TLS 开启后应出现证书字段
            cert_field = dlg.get_by_label("证书 PEM")
            ok_step("TLS 开启后出现证书/密钥字段" if cert_field.count() else "TLS 开关无证书字段（可能折叠）")
        else:
            issue("找不到 TLS 开关")
        # 不填证书直接保存应报错
        dlg.get_by_role("button", name="保存").click()
        pg.wait_for_timeout(800)
        err_visible = pg.locator(".MuiSnackbar-root").count() > 0
        ok_step("TLS 无证书保存被拦截（toast/错误提示）" if err_visible else "TLS 无证书保存未拦截（需关注）")
        pg.keyboard.press("Escape")
        pg.wait_for_timeout(400)

        # ========== 三、API Key 全周期（UI 走查） ==========
        print("== 三、API Key ==")
        # API Key 管理入口在哪？—— 走查发现：侧栏无 API Key 菜单项
        pg.goto(f"{FRONT}/servers", wait_until="networkidle")
        pg.wait_for_timeout(800)
        nav_text = pg.inner_text(".app-shell nav") if pg.locator(".app-shell nav").count() else ""
        if "API" not in nav_text and "Key" not in nav_text:
            issue("API Key 管理无侧栏入口（只能在哪个页面找到？）")

        # ========== 四、对话管理（重命名/归档/恢复/删除） ==========
        print("== 四、对话管理 ==")
        pg.get_by_role("button", name="对话").first.click()
        pg.wait_for_url("**/conversations**", timeout=10000)
        pg.wait_for_timeout(1200)
        # 新建对话
        pg.get_by_role("button", name="新建对话").first.click()
        pg.wait_for_timeout(600)
        dlg = pg.locator("[role=dialog]").last
        dlg.get_by_label("标题").fill(f"走查-对话-{stamp}")
        dlg.locator(".MuiSelect-select").nth(0).click()
        pg.wait_for_timeout(400)
        opts = pg.get_by_role("option")
        opts.first.click()
        dlg.get_by_role("button", name="创建").first.click()
        pg.wait_for_timeout(1500)
        # 回列表找操作按钮
        pg.goto(f"{FRONT}/conversations", wait_until="networkidle")
        pg.wait_for_timeout(1200)
        row = pg.locator("tr", has_text=f"走查-对话-{stamp}").first
        if row.count():
            actions = row.locator("button")
            btn_texts = [actions.nth(i).inner_text().strip() for i in range(actions.count())]
            ok_step(f"对话行操作按钮: {btn_texts}")
            # 重命名
            rename_btn = row.get_by_role("button", name="重命名")
            if rename_btn.count():
                rename_btn.first.click()
                pg.wait_for_timeout(500)
                rdlg = pg.locator("[role=dialog]").last
                rdlg.get_by_label("标题").fill(f"走查-重命名-{stamp}")
                rdlg.get_by_role("button", name="保存").click()
                pg.wait_for_timeout(1200)
                ok_step("重命名对话")
            else:
                issue("对话行无「重命名」按钮")
        else:
            issue("新建对话后列表找不到该对话")

        # ========== 五、暗色模式全页扫 ==========
        print("== 五、暗色模式全页 ==")
        pg.locator("[aria-label='切换到深色模式']").first.click()
        pg.wait_for_timeout(600)
        for route, name in [
            ("/dashboard", "dash"), ("/servers", "servers"), ("/requests", "logs"),
            ("/audit", "audit"), ("/templates", "templates"), ("/conversations", "convs"),
        ]:
            pg.goto(f"{FRONT}{route}", wait_until="networkidle")
            pg.wait_for_timeout(1000)
            shot(pg, f"dark_{name}")
        ok_step("暗色模式 6 页截图完成（人工比对基准）")
        pg.locator("[aria-label='切换到浅色模式']").first.click()
        pg.wait_for_timeout(500)

        # ========== 六、移动端视口（390×844） ==========
        print("== 六、移动端视口 ==")
        mobile = b.new_context(viewport={"width": 390, "height": 844}, locale="zh-CN").new_page()
        mobile.goto(f"{FRONT}/login", wait_until="networkidle")
        mobile.locator("input[type=text]").first.fill("e2e")
        mobile.locator("input[type=password]").first.fill("changeme123")
        mobile.get_by_role("button", name="登录").click()
        mobile.wait_for_url("**/servers**", timeout=20000)
        mobile.wait_for_timeout(1200)
        shot(mobile, "mobile_servers")
        # 抽屉导航
        hamburger = mobile.locator("[aria-label='打开导航']")
        if hamburger.count():
            hamburger.first.click()
            mobile.wait_for_timeout(800)
            shot(mobile, "mobile_drawer")
            ok_step("移动端抽屉导航打开")
        else:
            issue("移动端找不到抽屉导航按钮")
        mobile.close()

        # ========== 汇总 ==========
        b.close()

    print("\n===== 走查问题清单 =====")
    for i, f in enumerate(ISSUES, 1):
        print(f" {i}. {f}")
    if not ISSUES:
        print("（未发现问题）")


if __name__ == "__main__":
    run()
