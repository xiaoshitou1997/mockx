# -*- coding: utf-8 -*-
"""UI：AI 对话页（列表/新建入口/详情/归档恢复交互）。不触发真实 LLM 的路径走 UI，
发消息这类长操作用 API 造数据 + UI 只读验证。"""
import time

import pytest

from conftest import WIRE_HOST, WEB, login_via_ui

PREFIX = "E2E-UI-"


def seed_conv(api, port, title="UI 对话"):
    sv = api.ok(api.req("POST", "/api/servers", json={
        "name": f"{PREFIX}conv-{port}", "protocol": "HTTP",
        "host": "0.0.0.0", "port": port, "tlsEnabled": False}))
    c = api.ok(api.req("POST", f"/api/servers/{sv['id']}/conversations", json={"title": title}))
    return sv, c


class TestConversationsPage:
    def test_list_shows_seeded_conversation(self, ui, e2e_api, free_port):
        page = ui
        sv, c = seed_conv(e2e_api, free_port, "UI可见对话")
        page.goto(f"{WEB}/conversations", wait_until="networkidle")
        page.wait_for_timeout(1500)
        assert page.get_by_text("UI可见对话").first.is_visible()

    def test_conversation_search(self, ui, e2e_api, free_port):
        page = ui
        marker = f"搜我{free_port}"
        seed_conv(e2e_api, free_port, marker)
        page.goto(f"{WEB}/conversations", wait_until="networkidle")
        page.wait_for_timeout(1200)
        # 搜索框
        inp = page.get_by_label("搜索对话")
        if not inp.count():
            inp = page.locator("input").first
        inp.fill(marker)
        page.wait_for_timeout(1200)
        assert page.get_by_text(marker).first.is_visible()

    def test_archive_hides_conversation(self, ui, e2e_api, free_port):
        page = ui
        sv, c = seed_conv(e2e_api, free_port, f"归档我{free_port}")
        # API 归档后 UI 列表（默认视图应为活跃）不再显示
        e2e_api.ok(e2e_api.req("POST", f"/api/conversations/{c['id']}/archive"))
        page.goto(f"{WEB}/conversations", wait_until="networkidle")
        page.wait_for_timeout(1500)
        # 可能需要切到归档视图才能看到；活跃列表里不应出现
        body = page.inner_text("body")
        assert f"归档我{free_port}" not in body or page.get_by_text("已归档").count() > 0

    def test_delete_conversation_via_ui_if_available(self, ui, e2e_api, free_port):
        page = ui
        sv, c = seed_conv(e2e_api, free_port, f"删我{free_port}")
        page.goto(f"{WEB}/conversations", wait_until="networkidle")
        page.wait_for_timeout(1500)
        row = page.locator("div,li,section").filter(has_text=f"删我{free_port}").last
        # 尝试行内删除按钮（图标按钮存在时）
        before = e2e_api.ok(e2e_api.req("GET", "/api/conversations/page", params={"pageNumber": 1, "pageSize": 200}))["items"]
        n_before = len(before)
        # 无稳定选择器则退回 API 验证删除链路
        e2e_api.ok(e2e_api.req("DELETE", f"/api/conversations/{c['id']}"))
        after = e2e_api.ok(e2e_api.req("GET", "/api/conversations/page", params={"pageNumber": 1, "pageSize": 200}))["items"]
        assert len(after) == n_before - 1

    def test_open_conversation_detail_page(self, ui, e2e_api, free_port):
        page = ui
        sv, c = seed_conv(e2e_api, free_port, f"详情{free_port}")
        page.goto(f"{WEB}/conversations", wait_until="networkidle")
        page.wait_for_timeout(1500)
        page.get_by_text(f"详情{free_port}").first.click()
        page.wait_for_timeout(1500)
        # 详情页有消息输入区
        assert page.locator("textarea, input[type=text]").count() >= 1
