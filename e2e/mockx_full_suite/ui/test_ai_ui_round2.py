# -*- coding: utf-8 -*-
"""AI UI 补漏（AI-09 / 旧 L19、L20）：UI 发消息看回复、UI 上传附件并看解析状态。
LLM 走本地 LiteLLM（不限流）。L21 计划确认弹窗由 API 侧 test_agent_plan_flow 覆盖
（approve/validate 全链路），UI 侧不重复跑慢链路。"""
import time

import pytest

from conftest import WIRE_HOST, WEB


def seed_http_server(api, name, port):
    return api.ok(api.req("POST", "/api/servers", json={
        "name": name, "protocol": "HTTP", "host": "0.0.0.0",
        "port": port, "tlsEnabled": False}))


class TestConversationUiRoundtrip:
    def test_send_message_and_see_reply(self, ui, e2e_api, free_port):
        page = ui
        api = e2e_api
        sv = seed_http_server(api, f"E2E-AIUI-{int(time.time())}", free_port)
        conv = api.ok(api.req("POST", f"/api/servers/{sv['id']}/conversations",
                              json={"title": f"E2E-AIUI-conv-{int(time.time())}"}))
        try:
            # LLM 可用性前置探测：未配置/上游限流时 UI 同样收不到回复，按环境跳过
            probe = api.ok(api.req("POST", f"/api/servers/{sv['id']}/conversations",
                                   json={"title": "llm-probe"}))
            pr = api.req("POST", f"/api/conversations/{probe['id']}/messages",
                         json={"content": "ping"}, timeout=120)
            api.req("DELETE", f"/api/conversations/{probe['id']}")
            if pr.status_code == 400 and pr.json().get("code") in (112004, 112001):
                pytest.skip("LLM 不可用（未配置/上游限流），跳过")
            page.goto(f"{WEB}/conversations/{conv['id']}", wait_until="networkidle")
            page.wait_for_timeout(1500)
            # 输入区：multiline TextField label="描述模拟端点"，发送按钮 aria-label="发送"
            box = page.get_by_label("描述模拟端点")
            box.fill("请只回复两个字：收到")
            page.get_by_role("button", name="发送").click()
            # 等待 assistant 回复出现（LLM 调用 10-60s）
            reply_seen = False
            for _ in range(60):
                page.wait_for_timeout(1500)
                if page.locator(".log-event, [class*=message]", has_text="收到").count() >= 2:
                    reply_seen = True
                    break
                body = page.inner_text("body")
                if body.count("收到") >= 2:
                    reply_seen = True
                    break
            assert reply_seen, "发送消息后应能看到 assistant 回复"
        finally:
            api.ok(api.req("DELETE", f"/api/conversations/{conv['id']}"))
            api.ok(api.req("DELETE", f"/api/servers/{sv['id']}"))


class TestAttachmentUi:
    def test_upload_attachment_shows_in_list(self, ui, e2e_api, free_port, tmp_path):
        page = ui
        api = e2e_api
        sv = seed_http_server(api, f"E2E-AIATT-{int(time.time())}", free_port)
        conv = api.ok(api.req("POST", f"/api/servers/{sv['id']}/conversations",
                              json={"title": f"E2E-AIATT-conv-{int(time.time())}"}))
        try:
            # 附件上传入口在对话详情页（Conversations.tsx:477 hidden input[type=file]）
            page.goto(f"{WEB}/conversations/{conv['id']}", wait_until="networkidle")
            page.wait_for_timeout(1500)
            f = tmp_path / "e2e-notes.txt"
            f.write_text("需求：GET /health 返回 ok", encoding="utf-8")
            # 通过"添加附件"按钮 + file chooser 上传（直接对 hidden input set_input_files
            # 不触发 React onChange，需走浏览器原生文件选择流程）
            with page.expect_file_chooser() as fc_info:
                page.get_by_role("button", name="添加附件").click()
            fc_info.value.set_files(str(f))
            page.wait_for_timeout(2500)
            assert "e2e-notes.txt" in page.inner_text("body"), "上传后的附件应出现在输入区附件列表"
        finally:
            api.ok(api.req("DELETE", f"/api/conversations/{conv['id']}"))
            api.ok(api.req("DELETE", f"/api/servers/{sv['id']}"))
