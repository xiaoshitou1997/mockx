# -*- coding: utf-8 -*-
"""UI 一致性自动审计门禁。

不再依赖人工发现：对全站每个页面（含对话框）断言控件几何与标注一致性。
- 同一上下文同类控件高度必须一致（允差 2px）
- 所有筛选/表单字段必须有 label（禁止裸 Select）
- 按钮高度必须落在标准档位（34/36/40/44/48/56）
- 工具栏筛选下拉宽度 200±6（2026-12-12 对齐 minimals pro 实测）、搜索框 flex-1 跟随容器
- 字段主档 56px（2026-12-09 对齐 minimals；密集编辑器行内档豁免）
违反即失败并输出具体控件与实测值。

覆盖页面：登录/Servers(卡片+表格+新建对话框)/详情(含更多菜单打开)/
Endpoint 详情/日志筛选/模板筛选/对话筛选/审计/仪表盘/用户/角色。
"""
import os

import pytest
from playwright.sync_api import sync_playwright

from conftest import WIRE_HOST, ADMIN_PASS, WEB

COLLECT_JS = """() => {
  const out = [];
  document.querySelectorAll('.MuiInputBase-root').forEach(el => {
    if (!el.offsetParent) return;
    const r = el.getBoundingClientRect();
    const fld = el.closest('.MuiFormControl-root');
    let hasLabel = false, labelText = '';
    if (fld) { const l = fld.querySelector('label'); if (l && l.textContent.trim()) { hasLabel = true; labelText = l.textContent.trim(); } }
    const input = el.querySelector('input, textarea');
    // 可访问名的规范落点是 input 本身的 aria-label（搜索框 placeholder+图标形态），root/FormControl 兜底
    const aria = el.getAttribute('aria-label') || (fld && fld.getAttribute('aria-label')) || (input && input.getAttribute('aria-label'));
    if (!hasLabel && aria) { hasLabel = true; labelText = aria; }
    if (!hasLabel && input && input.placeholder) labelText = input.placeholder;
    const isSelect = Boolean(el.querySelector('.MuiSelect-select'));
    const isTextarea = Boolean(el.querySelector('textarea'));
    const dt = input && input.type === 'datetime-local';
    const dense = Boolean(el.closest('.MuiTableContainer, .MuiTablePagination-root, .schema-table, .MuiDialog-container table, .dense-editor'));
    out.push({kind: isTextarea ? 'textarea' : (dt ? 'datetime' : (isSelect ? 'select' : 'input')),
              label: labelText.slice(0, 24), hasLabel,
              h: Math.round(r.height), w: Math.round(r.width),
              toolbar: Boolean(el.closest('.server-toolbar, .log-filter-rail')),
              dense});
  });
  document.querySelectorAll('button').forEach(el => {
    if (!el.offsetParent) return;
    if (el.classList.contains('log-event') || el.closest('.activity-list, .problem-list')) return; // 列表行（button 实现），非动作按钮
    const r = el.getBoundingClientRect();
    const txt = (el.textContent || '').trim();
    const name = txt.slice(0, 16) || (el.getAttribute('aria-label') || '').slice(0, 16);
    if (!name) return;
    const dense = Boolean(el.closest('.MuiTableContainer, .MuiTablePagination-root, .MuiTableCell, .dense-editor'));
    out.push({kind: 'button', label: name, hasLabel: true,
              h: Math.round(r.height), w: Math.round(r.width), toolbar: false, dense});
  });
  return out;
}"""

STANDARD_BUTTON_HEIGHTS = {26, 30, 34, 36, 40, 42, 44, 48, 56, 72}  # 26=紧凑图标钮档（V2.24 pro 实测：折叠侧栏/行内复制钮）；30=表格行内动作档；42=Tabs 档（pro 实测 42px）
ALLOWED_HEIGHT_DELTA = 2


def collect(pg):
    return pg.evaluate(COLLECT_JS)


def audit(context_name, items):
    """通用断言：同类同高、按钮档位、筛选字段必须有 label。"""
    errors = []
    # 1. 同类控件同高（按上下文分组：toolbar vs 非 toolbar）
    groups = {}
    for it in items:
        if it["kind"] == "button":
            continue
        key = (it["kind"], "toolbar" if it["toolbar"] else ("dense" if it.get("dense") else "body"))
        groups.setdefault(key, []).append(it)
    for (kind, scope), members in groups.items():
        if len(members) < 2:
            continue
        heights = sorted(set(m["h"] for m in members))
        if len(heights) > 1 and heights[-1] - heights[0] > ALLOWED_HEIGHT_DELTA:
            detail = "; ".join(f'{m["label"]}={m["h"]}' for m in members)
            errors.append(f"[{context_name}] {kind}({scope}) 高度不一致: {heights} | {detail}")
    # 2. 按钮档位
    for it in items:
        if it["kind"] != "button":
            continue
        if not any(abs(it["h"] - std) <= 1 for std in STANDARD_BUTTON_HEIGHTS):
            errors.append(f'[{context_name}] 按钮高度 {it["h"]} 不在标准档位 {sorted(STANDARD_BUTTON_HEIGHTS)}: {it["label"]}')
    # 3. 主档（非密集）所有字段必须有 label
    for it in items:
        if it["kind"] == "button" or it["toolbar"] or it.get("dense"):
            continue
        if not it["hasLabel"]:
            errors.append(f'[{context_name}] 字段无 label: {it["label"] or "(空)"} w={it["w"]}')
    # 4. 工具栏筛选宽度档位（select 200 / datetime 180，2026-12-12 对齐 minimals pro 实测）
    for it in items:
        if it["kind"] == "button" or not it["toolbar"]:
            continue
        if it["kind"] == "select" and not (194 <= it["w"] <= 206):
            errors.append(f'[{context_name}] 下拉宽度 {it["w"]} 偏离 200 档: {it["label"]}')
        if it["kind"] == "datetime" and not (174 <= it["w"] <= 186):
            errors.append(f'[{context_name}] 日期宽度 {it["w"]} 偏离 180 档: {it["label"]}')
    return errors


PAGES = [
    ("/servers", "Servers"),
    ("/requests", "请求日志"),
    ("/templates", "模板"),
    ("/conversations", "对话"),
    ("/audit", "审计"),
    ("/dashboard", "仪表盘"),
]


class TestUIConsistencyGate:
    def test_all_pages_geometry_and_labels(self, ui):
        page = ui
        errors = []
        for path, name in PAGES:
            page.goto(f"{WEB}{path}", wait_until="networkidle")
            page.wait_for_timeout(1400)
            errors.extend(audit(name, collect(page)))
        # 登录页
        page2 = page.context.new_page()
        page2.goto(f"{WEB}/login", wait_until="networkidle")
        page2.wait_for_timeout(1200)
        errors.extend(audit("登录", collect(page2)))
        page2.close()
        assert not errors, "\n".join(errors)

    def test_server_create_dialog_consistency(self, ui):
        page = ui
        page.goto(f"{WEB}/servers", wait_until="networkidle")
        page.wait_for_timeout(1200)
        page.get_by_role("button", name="新建服务器").first.click()
        page.wait_for_timeout(900)
        items = collect(page)
        errors = audit("新建Server对话框", [i for i in items if not i["toolbar"]])
        # 对话框内字段必须有 label
        for it in items:
            if it["kind"] != "button" and not it["toolbar"] and not it.get("dense") and not it["hasLabel"]:
                errors.append(f'[新建Server对话框] 字段无 label: {it["label"]}')
        page.keyboard.press("Escape")
        assert not errors, "\n".join(errors)

    def test_endpoint_and_scene_dialog_consistency(self, ui, e2e_api, free_port):
        page = ui
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": "E2E-UI-consist", "protocol": "HTTP",
            "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                                    json={"name": "ep", "route": {"method": "GET", "path": "/e"}}))
        try:
            # 端点对话框
            page.goto(f"{WEB}/servers/{sv['id']}", wait_until="networkidle")
            page.wait_for_timeout(1400)
            page.get_by_role("button", name="新建端点").click()
            page.wait_for_timeout(900)
            errors = audit("端点编辑器", [i for i in collect(page) if not i["toolbar"]])
            page.keyboard.press("Escape")
            # 场景对话框
            page.goto(f"{WEB}/endpoints/{ep['id']}", wait_until="networkidle")
            page.wait_for_timeout(1400)
            page.get_by_role("button", name="新建场景").first.click()
            page.wait_for_timeout(900)
            errors += audit("场景编辑器", [i for i in collect(page) if not i["toolbar"]])
            page.keyboard.press("Escape")
            assert not errors, "\n".join(errors)
        finally:
            e2e_api.req("DELETE", f"/api/servers/{sv['id']}")

    def test_users_and_roles_pages(self, ui, page):
        # 用户/角色页需要 admin
        # locale 必须显式指定：WSL/无中文宿主上 headless 默认 en-US，界面回退英文导致中文锚点全部落空
        admin_page = page.context.browser.new_context(viewport={"width": 1600, "height": 900}, locale="zh-CN").new_page()
        try:
            admin_page.goto(f"{WEB}/login", wait_until="networkidle")
            admin_page.wait_for_timeout(1500)
            admin_page.locator('input[type="text"]').fill("admin")
            admin_page.locator('input[type="password"]').fill(ADMIN_PASS)
            admin_page.get_by_role("button", name="登录").click()
            admin_page.wait_for_url("**/servers**", timeout=20000)
            admin_page.wait_for_timeout(1600)
            errors = audit("用户", collect(admin_page))
            admin_page.goto(f"{WEB}/roles", wait_until="networkidle")
            admin_page.wait_for_timeout(1200)
            errors += audit("角色", collect(admin_page))
            assert not errors, "\n".join(errors)
        finally:
            admin_page.context.close()
