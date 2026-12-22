# -*- coding: utf-8 -*-
"""P4：英文 locale 下关键页面完整渲染与交互（导航、创建对话框、列表）。"""
import pytest

from conftest import WEB, login_via_ui


def switch_to_english(page):
    # 新外壳语言 popover：aria-label 随当前 locale（中文态为「语言」）
    page.locator("button[aria-label='语言'], button[aria-label='Language']").first.click()
    page.wait_for_timeout(600)
    page.get_by_role("menuitem", name="English").click()
    page.wait_for_timeout(1000)


def switch_to_chinese(page):
    page.locator("button[aria-label='Language'], button[aria-label='语言']").first.click()
    page.wait_for_timeout(600)
    page.get_by_role("menuitem", name="中文").click()
    page.wait_for_timeout(800)


class TestEnglishLocale:
    def test_shell_and_nav_in_english(self, ui):
        page = ui
        switch_to_english(page)
        body = page.inner_text("body")
        # 实际英文文案（i18n 原文）：Request logs / Audit logs（2026-10-06 改名）
        for label in ["Dashboard", "Servers", "Request logs", "Change history",
                      "Conversations", "Templates", "Settings"]:
            assert label in body, f"english nav missing {label}"
        switch_to_chinese(page)

    def test_english_create_dialog_and_validation(self, ui):
        page = ui
        switch_to_english(page)
        try:
            page.get_by_role("button", name="New Server").first.click()
            dlg = page.locator("[role=dialog]")
            dlg.wait_for(timeout=5000)
            labels = dlg.inner_text()
            for label in ["Name", "Protocol", "Host", "Port", "Save", "Cancel"]:
                assert label in labels, f"dialog missing english {label}"
            # 空名保存被禁用（英文界面同样生效）
            assert dlg.get_by_role("button", name="Save").is_disabled()
            page.keyboard.press("Escape")
        finally:
            switch_to_chinese(page)

    def test_english_pages_render(self, ui):
        page = ui
        switch_to_english(page)
        try:
            targets = ["/dashboard", "/requests", "/audit", "/templates", "/conversations"]
            for path in targets:
                page.goto(f"{WEB}{path}", wait_until="networkidle")
                page.wait_for_timeout(900)
                body = page.inner_text("body")
                assert "仪表盘" not in body and "服务器" not in body[:200], \
                    f"{path} still shows Chinese after switching to English"
        finally:
            switch_to_chinese(page)
