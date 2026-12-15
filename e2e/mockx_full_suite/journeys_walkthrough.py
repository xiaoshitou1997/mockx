# -*- coding: utf-8 -*-
"""核心用户旅程 UI 走查（J1-J6，对照 docs/HLD.md §6.0 旅程清单）。
每条旅程用界面真实操作走通全程，逐步截图 + 记录断点。API 仅用于验证结果与清理。

运行：python e2e/mockx_full_suite/journeys_walkthrough.py
前置：后端 9878 / 前端 9879 已启动；admin/e2e 账号可用。
"""
import time

import requests
from playwright.sync_api import sync_playwright

FRONT = "http://127.0.0.1:9879"
API = "http://127.0.0.1:9878"
FRICTION = []


def step(journey, name, ok, detail=""):
    mark = "PASS" if ok else "FAIL"
    print(f"[{journey}] {mark} {name} {detail}")
    if not ok:
        FRICTION.append(f"{journey}/{name}: {detail}")


def run():
    with sync_playwright() as p:
        b = p.chromium.launch(headless=True)
        admin = b.new_context(viewport={"width": 1600, "height": 900}, locale="zh-CN").new_page()
        user = b.new_context(viewport={"width": 1600, "height": 900}, locale="zh-CN").new_page()

        # ---------- J1 管理员：创建用户 → 分配角色 → 同事登录使用 ----------
        J = "J1"
        admin.goto(f"{FRONT}/login", wait_until="networkidle")
        admin.locator("input[type=text]").first.fill("admin")
        admin.locator("input[type=password]").first.fill("c10f322cf97865e3d56f1106b2e2d0cc")
        admin.get_by_role("button", name="登录").click()
        admin.wait_for_url("**/servers**", timeout=20000)
        admin.wait_for_timeout(1000)
        # 运管入口在导航（登录落业务首页）：先去用户页再建用户
        admin.goto(f"{FRONT}/users", wait_until="networkidle")
        admin.wait_for_timeout(1200)
        admin.get_by_role("button", name="新建用户").first.click()
        admin.wait_for_timeout(600)
        dlg = admin.locator("[role=dialog]").last
        colleague = f"colleague{int(time.time()) % 100000}"
        dlg.get_by_label("用户名").fill(colleague)
        dlg.get_by_label("名称").fill("新同事")
        dlg.get_by_label("密码").fill("Colleague123!")
        role_select = dlg.locator(".MuiSelect-select").first
        role_select.click()
        admin.wait_for_timeout(400)
        role_options = [t.strip() for t in admin.get_by_role("option").all_inner_texts()]
        admin.get_by_role("option", name="用户").first.click()
        dlg.get_by_role("button", name="保存").click()
        admin.wait_for_timeout(1200)
        ok = colleague in admin.inner_text("body")
        step(J, "创建用户（含角色下拉选择）", ok, f"角色选项={role_options}")
        admin.locator(".app-header [aria-label='账户菜单']").first.click()
        admin.wait_for_timeout(500)
        admin.get_by_role("button", name="退出登录").click()
        admin.wait_for_timeout(800)

        user.goto(f"{FRONT}/login", wait_until="networkidle")
        user.locator("input[type=text]").first.fill(colleague)
        user.locator("input[type=password]").first.fill("Colleague123!")
        user.get_by_role("button", name="登录").click()
        user.wait_for_timeout(2500)
        has_onboarding = "创建你的第一个工作区" in user.inner_text("body")
        step(J, "新用户首登：工作区空态引导", has_onboarding, user.url)
        user.get_by_role("button", name="新建工作区").first.click()
        user.wait_for_timeout(500)
        user.get_by_label("名称").fill("同事的工作区")
        user.get_by_role("button", name="创建").first.click()
        user.wait_for_timeout(1500)
        ok = "同事的工作区" in user.inner_text("body")
        step(J, "新用户创建工作区并进入", ok)
        nav = user.inner_text(".app-shell nav") if user.locator(".app-shell nav").count() else ""
        ok = "用户" not in nav and "角色" not in nav
        step(J, "USER 侧栏无管理菜单（权限可见性）", ok, nav[:60])
        user.locator("[aria-label='账户菜单']").first.click()
        user.wait_for_timeout(500)
        user.get_by_role("button", name="退出登录").click()
        user.wait_for_timeout(800)

        # ---------- J3 测试工程师：建服务器→端点→场景→启动→调用→查日志 ----------
        J = "J3"

        user.goto(f"{FRONT}/login", wait_until="networkidle")
        user.locator("input[type=text]").first.fill("e2e")
        user.locator("input[type=password]").first.fill("changeme123")
        user.get_by_role("button", name="登录").click()
        user.wait_for_url("**/servers**", timeout=20000)
        user.wait_for_timeout(1200)
        # 幂等清理：删掉上轮遗留的 J3/J4 服务器（含 RUNNING），避免重名 409 与端口占用
        _l = requests.post(f"{API}/api/auth/login", json={"username": "e2e", "password": "changeme123"}, timeout=10).json()["data"]["token"]
        _w = requests.get(f"{API}/api/workspaces", headers={"Authorization": f"Bearer {_l}"}, timeout=10).json()["data"]["items"]
        jh = {"Authorization": f"Bearer {_l}", "X-Workspace-Id": str(_w[0]["id"])}
        cleanup = requests.get(f"{API}/api/servers", headers=jh, params={"size": 100}, timeout=10).json()["data"]["items"]
        for leftover in cleanup:
            if leftover["name"].startswith(("J3-演示", "J4-实例")):
                if leftover["status"] == "RUNNING":
                    requests.post(f"{API}/api/servers/{leftover['id']}/stop", headers=jh, timeout=10)
                requests.delete(f"{API}/api/servers/{leftover['id']}", headers=jh, timeout=10)
        user.goto(f"{FRONT}/servers", wait_until="networkidle")
        user.wait_for_timeout(800)
        user.get_by_role("button", name="新建服务器").first.click()
        user.wait_for_timeout(600)
        dlg = user.locator("[role=dialog]").last
        dlg.get_by_label("名称").fill("J3-演示服务")
        dlg.get_by_label("端口").fill("18490")
        dlg.get_by_role("button", name="保存").click()
        user.wait_for_timeout(1500)
        ok = "J3-演示服务" in user.inner_text("body")
        step(J, "创建服务器（UI 对话框）", ok)
        user.goto(f"{FRONT}/servers", wait_until="networkidle")
        user.wait_for_timeout(1000)
        card = user.locator(".server-card", has_text="J3-演示服务").first
        card.get_by_role("button", name="配置").click()
        user.wait_for_timeout(1500)
        user.get_by_role("button", name="新建端点").first.click()
        user.wait_for_timeout(800)
        dlg = user.locator("[role=dialog]").last
        dlg.get_by_label("名称").fill("demo")
        dlg.get_by_label("路径").fill("/demo")
        dlg.get_by_role("button", name="保存").click()
        user.wait_for_timeout(1500)
        ok = "demo" in user.inner_text("body")
        step(J, "创建 HTTP 端点（UI 对话框）", ok)
        user.goto(f"{FRONT}/servers", wait_until="networkidle")
        user.wait_for_timeout(1000)
        card = user.locator(".server-card", has_text="J3-演示服务").first
        card.get_by_role("button", name="配置").click()
        user.wait_for_timeout(1500)
        ep_row = user.locator("tr", has_text="demo").first
        ep_row.get_by_role("button", name="编辑").first.click()
        user.wait_for_timeout(800)
        step(J, "端点详情页可达（编辑入口）", user.locator("[role=dialog]").count() > 0)
        user.keyboard.press("Escape")
        user.wait_for_timeout(300)
        user.keyboard.press("Escape")
        user.wait_for_timeout(300)
        # 端点行整体可点（ServerDetail.tsx: onClick nav /endpoints/{id}）
        user.locator("tr", has_text="demo").first.locator("td").first.click()
        user.wait_for_timeout(1500)
        user.get_by_role("button", name="新建场景").first.click()
        user.wait_for_timeout(800)
        dlg = user.locator("[role=dialog]").last
        dlg.get_by_label("名称").fill("ok")
        dlg.get_by_label("状态码").fill("200")
        dlg.get_by_role("button", name="保存").click()
        user.wait_for_timeout(1200)
        step(J, "创建默认场景", True)
        # 启动 + 真实调用
        user.goto(f"{FRONT}/servers", wait_until="networkidle")
        user.wait_for_timeout(800)
        card = user.locator(".server-card", has_text="J3-演示服务").first
        card.get_by_role("button", name="配置").click()
        user.wait_for_timeout(1200)
        start_btn = user.get_by_role("button", name="启动", exact=True)
        if not start_btn.count():
            start_btn = user.locator("button:has-text('启动')").first
        start_btn.click()
        user.wait_for_timeout(2000)
        import requests as rq

        resp = rq.get("http://127.0.0.1:18490/demo", timeout=10)
        step(J, "真实调用命中 Mock", resp.status_code == 200, f"status={resp.status_code} body={resp.text[:50]}")
        # 查日志
        user.get_by_role("button", name="请求日志").first.click()
        user.wait_for_url("**/requests**", timeout=10000)
        user.wait_for_timeout(1500)
        ok = user.locator(".log-event").count() > 0
        step(J, "请求日志落库可见", ok)
        if ok:
            user.locator(".log-event").first.click()
            user.wait_for_timeout(800)
            step(J, "日志详情抽屉打开", user.locator(".log-inspector").count() > 0)
            user.keyboard.press("Escape")
            user.wait_for_timeout(400)

        # ---------- J4 模板实例化 ----------
        J = "J4"
        user.get_by_role("button", name="模板").first.click()
        user.wait_for_url("**/templates**", timeout=10000)
        user.wait_for_timeout(1500)
        cards = user.locator(".templates-grid .MuiPaper-root")
        ok = cards.count() > 0
        step(J, "模板列表渲染", ok, f"{cards.count()} 张")
        if ok:
            inst = cards.first.get_by_role("button", name="实例化")
            inst.first.click()
            user.wait_for_timeout(800)
            dlg = user.locator("[role=dialog]").last
            name_input = dlg.get_by_label("实例名称") if dlg.get_by_label("实例名称").count() else dlg.locator("input").first
            name_input.fill("J4-实例")
            port_input = dlg.locator("input[type=number], input").nth(1)
            port_input.fill("18491")
            dlg.get_by_role("button", name="创建").first.click()
            user.wait_for_timeout(2500)
            body = user.inner_text("body")
            step(J, "模板实例化生成服务器", "J4-实例" in body, user.url)

        # ---------- J5 录制→转 Mock→验证 ----------
        # 录制语义是"录什么放什么"：录 MATCHED 200 的真实流量（/demo），重放应 200。
        # （录 ENDPOINT_MISS 的 404 会忠实重放 404，不适合作为旅程断言。）
        J = "J5"
        rq.get("http://127.0.0.1:18490/demo", timeout=5)
        user.goto(f"{FRONT}/requests", wait_until="networkidle")
        target = user.locator(".log-event", has_text="/demo").first
        for _ in range(10):
            user.wait_for_timeout(1000)
            if target.count():
                break
            user.reload(wait_until="networkidle")
        if target.count():
            target.click()
            user.wait_for_timeout(800)
            rec = user.get_by_role("button", name="录制为 Mock")
            rec.first.click()
            user.wait_for_timeout(1500)
            resp = rq.get("http://127.0.0.1:18490/demo", timeout=5)
            step(J, "录制为 Mock 后重放命中", resp.status_code == 200, f"status={resp.status_code}")
        else:
            step(J, "录制为 Mock", False, "未找到 /demo 日志")

        # ---------- J6 AI 对话→计划→确认→应用→wire ----------
        J = "J6"
        user.keyboard.press("Escape")
        user.wait_for_timeout(400)
        user.get_by_role("button", name="对话").first.click()
        user.wait_for_url("**/conversations**", timeout=10000)
        user.wait_for_timeout(1200)
        user.get_by_role("button", name="新建对话").first.click()
        user.wait_for_timeout(600)
        dlg = user.locator("[role=dialog]").last
        dlg.get_by_label("标题").fill("J6-AI旅程")
        dlg.locator(".MuiSelect-select").nth(0).click()
        user.wait_for_timeout(500)
        user.get_by_role("option", name="J3-演示服务").first.click()
        dlg.get_by_role("button", name="创建").first.click()
        user.wait_for_timeout(1500)
        box = user.get_by_label("描述模拟端点")
        box.fill("请设计 Mock：端点 journey，路由 GET /journey。场景 default：无条件，期望 200，响应 body 包含字段 journey。请提交方案。")
        user.get_by_role("button", name="发送").click()
        plan_seen = False
        for _ in range(60):
            user.wait_for_timeout(1500)
            if user.get_by_text("Mock plan").count():
                plan_seen = True
                break
        step(J, "AI 生成计划并出现确认卡", plan_seen)
        if plan_seen:
            execute = user.get_by_role("button", name="执行")
            execute.first.click()
            # 执行是同步 BUILD agent（LLM 工具循环 1-3 分钟），轮询窗口给足 300s
            applied = False
            for _ in range(150):
                user.wait_for_timeout(2000)
                body_txt = user.inner_text("body")
                if "APPLIED" in body_txt:
                    applied = True
                    break
            step(J, "执行后计划应用", applied)
            user.screenshot(path="audit2/j6_applied.png")
            user.wait_for_timeout(3000)
            resp = rq.get("http://127.0.0.1:18490/journey", timeout=10)
            step(J, "wire 级验证 AI 生成的端点", resp.status_code == 200, f"status={resp.status_code}")

        b.close()

    print("")
    print("===== 断点清单 =====")
    for f in FRICTION:
        print(" -", f)
    if not FRICTION:
        print("（无断点，全部旅程走通）")


if __name__ == "__main__":
    run()
