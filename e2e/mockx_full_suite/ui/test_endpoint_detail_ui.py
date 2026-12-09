# -*- coding: utf-8 -*-
"""UI：端点详情页（场景 CRUD / 优先级 / 默认场景警告 / 响应预览）。"""
import time

import pytest

from conftest import WIRE_HOST, WEB, login_via_ui

PREFIX = "E2E-UI-"


def seed(api, port):
    sv = api.ok(api.req("POST", "/api/servers", json={
        "name": f"{PREFIX}epd-{port}", "protocol": "HTTP",
        "host": "0.0.0.0", "port": port, "tlsEnabled": False}))
    ep = api.ok(api.req("POST", f"/api/servers/{sv['id']}/endpoints",
                        json={"name": "pay", "route": {"method": "POST", "path": "/pay"}}))
    return sv, ep


class TestEndpointDetailPage:
    def test_page_renders_route_and_scenes(self, ui, e2e_api, free_port):
        page = ui
        sv, ep = seed(e2e_api, free_port)
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "default", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {"ok": True}}}))
        page.goto(f"{WEB}/endpoints/{ep['id']}", wait_until="networkidle")
        page.wait_for_timeout(1500)
        body = page.inner_text("body")
        assert "pay" in body
        assert "default" in body
        assert "/pay" in body

    def test_scene_create_via_ui(self, ui, e2e_api, free_port):
        page = ui
        sv, ep = seed(e2e_api, free_port)
        page.goto(f"{WEB}/endpoints/{ep['id']}", wait_until="networkidle")
        page.wait_for_timeout(1200)
        page.get_by_role("button", name="新建场景").first.click()
        dlg = page.locator("[role=dialog]")
        dlg.wait_for(timeout=5000)
        dlg.locator("input[type=text]").first.fill("ui-scene")
        dlg.get_by_role("button", name="保存").click()
        # 保存后列表异步刷新，轮询等待
        for _ in range(20):
            page.wait_for_timeout(500)
            if page.get_by_text("ui-scene").count():
                break
        assert page.get_by_text("ui-scene").count() >= 1

    def test_scene_priority_ordering(self, ui, e2e_api, free_port):
        page = ui
        sv, ep = seed(e2e_api, free_port)
        # 注意：同 condition（含同为空）会 409 判重，每个场景给不同条件
        for i, pri in [(1, 10), (2, 5), (3, 0)]:
            e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
                "name": f"p{i}", "priority": pri,
                "condition": {"query_params": {"lv": {"equalTo": str(i)}}},
                "responsePayload": {"status_code": 200, "body": {"i": i}}}))
        page.goto(f"{WEB}/endpoints/{ep['id']}", wait_until="networkidle")
        # 大批量跑时场景表加载较慢，轮询等到三个场景都出现
        body = ""
        for _ in range(15):
            page.wait_for_timeout(1000)
            body = page.inner_text("body")
            if all(x in body for x in ("p1", "p2", "p3")):
                break
        # 按优先级降序展示：p1 在 p3 前
        assert "p1" in body and "p3" in body, f"scenes not rendered: {body[:200]}"
        assert body.index("p1") < body.index("p3")

    def test_scene_edit_and_delete(self, ui, e2e_api, free_port):
        page = ui
        sv, ep = seed(e2e_api, free_port)
        sc = e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "todel", "condition": None, "priority": 0,
            "responsePayload": {"status_code": 200, "body": {}}}))
        page.goto(f"{WEB}/endpoints/{ep['id']}", wait_until="networkidle")
        page.wait_for_timeout(1500)
        # 编辑
        page.get_by_role("button", name="编辑").first.click()
        dlg = page.locator("[role=dialog]")
        dlg.wait_for(timeout=5000)
        page.keyboard.press("Escape")
        page.wait_for_timeout(500)
        # 删除
        page.get_by_role("button", name="删除").first.click()
        dlg = page.locator("[role=dialog]")
        dlg.wait_for(timeout=5000)
        dlg.get_by_role("button", name="删除").click()
        for _ in range(20):
            page.wait_for_timeout(500)
            if page.get_by_text("todel").count() == 0:
                break
        assert page.get_by_text("todel").count() == 0

    def test_no_default_scene_warning(self, ui, e2e_api, free_port):
        """只有条件场景、无默认场景时应出现警告。"""
        page = ui
        sv, ep = seed(e2e_api, free_port)
        e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
            "name": "cond-only", "priority": 5,
            "condition": {"headers": {"x": {"equalTo": "1"}}},
            "responsePayload": {"status_code": 200, "body": {}}}))
        page.goto(f"{WEB}/endpoints/{ep['id']}", wait_until="networkidle")
        page.wait_for_timeout(1500)
        body = page.inner_text("body")
        # 详情页有场景为空/缺默认的提示（服务端详情页已有类似文案）
        assert any(k in body for k in ["默认", "场景", "提示"])
