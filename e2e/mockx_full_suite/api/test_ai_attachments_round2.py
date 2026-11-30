# -*- coding: utf-8 -*-
"""AI 附件/多模态补漏（AI-04/05，旧 L9/L11/L12 长期 ❌）：
multipart 混合发送（文本+附件）、图片 vision 对话、PDF 附件上传。
LLM 走本地 LiteLLM（不限流）。"""
import struct
import time
import zlib

import pytest
import requests as rq

from conftest import API_BASE, data_of

PREFIX = "E2E-"


def _login(e2e_api):
    s = rq.Session()
    tok = data_of(s.post(f"{API_BASE}/api/auth/login",
                 json={"username": "e2e", "password": "changeme123"}, timeout=30))["token"]
    h = {"Authorization": f"Bearer {tok}", "X-Workspace-Id": str(e2e_api.workspace_id)}
    return s, h


# 1x1 白色 PNG（zlib 生成合法 CRC；手搓 hex 会被上游判定为无效图片）
def _png_1px():
    def chunk(typ, data):
        return (struct.pack(">I", len(data)) + typ + data
                + struct.pack(">I", zlib.crc32(typ + data) & 0xffffffff))

    ihdr = struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0)
    idat = zlib.compress(b"\x00\xff\xff\xff")
    signature = b"\x89PNG\r\n\x1a\n"
    return signature + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")


# 最小可解析 PDF（含一行文本）
PDF_MIN = (b"%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n"
           b"2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n"
           b"3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 100]/Contents 4 0 R/Resources<</Font<</F1 5 0 R>>>>>>endobj\n"
           b"4 0 obj<</Length 58>>stream\nBT /F1 18 Tf 10 50 Td (MockX e2e PDF) Tj ET\nendstream\nendobj\n"
           b"5 0 obj<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>endobj\n"
           b"trailer<</Root 1 0 R>>\n%%EOF")


class TestMultipartAndMultimodal:
    def _setup(self, e2e_api, free_port):
        s, h = _login(e2e_api)
        sv = data_of(s.post(f"{API_BASE}/api/servers", headers=h, json={
            "name": f"{PREFIX}ai-mm-{free_port}", "protocol": "HTTP", "host": "127.0.0.1",
            "port": free_port, "tlsEnabled": False}, timeout=30))
        conv = data_of(s.post(f"{API_BASE}/api/servers/{sv['id']}/conversations", headers=h,
                      json={"title": f"{PREFIX}ai-mm-conv"}, timeout=30))
        return s, h, sv, conv

    def _teardown(self, s, h, sv, conv):
        s.post(f"{API_BASE}/api/servers/{sv['id']}/stop", headers=h, timeout=30)
        s.delete(f"{API_BASE}/api/servers/{sv['id']}", headers=h, timeout=30)
        s.delete(f"{API_BASE}/api/conversations/{conv['id']}", headers=h, timeout=30)

    def test_multipart_chat_with_text_attachment(self, e2e_api, free_port):
        """L9：消息+附件混合发送，assistant 正常回复。"""
        s, h, sv, conv = self._setup(e2e_api, free_port)
        try:
            r = s.post(f"{API_BASE}/api/conversations/{conv['id']}/messages", headers=h,
                       data={"content": "附件里的接口路径是什么？只回复路径。", "mode": "BUILD"},
                       files={"files": ("api-spec.md", "接口: GET /orders/list".encode("utf-8"),
                                        "text/markdown")},
                       timeout=180)
            if r.status_code in (400, 429, 502, 504) and r.json().get("code") in (
                "LLM_API_KEY_MISSING", "LLM_UPSTREAM_RATE_LIMITED", "LLM_UPSTREAM_UNAVAILABLE",
                "LLM_UPSTREAM_TIMEOUT", "LLM_UPSTREAM_AUTH_FAILED", "LLM_INVALID_RESPONSE"):
                pytest.skip("LLM 上游异常")
            assert r.status_code == 200, f"multipart chat failed: {r.text[:200]}"
            msg = data_of(r)
            assert msg["role"] == "assistant" and msg["content"], f"empty reply: {msg}"
        finally:
            self._teardown(s, h, sv, conv)

    def test_vision_chat_with_image_attachment(self, e2e_api, free_port):
        """L11：图片附件 vision 对话（capabilities.visionSupported=true）。
        注意：agnes 上游不支持 image_url（litellm 500），需切 vision 模型
        （MOCKX_LLM_MODEL_ID=deepseek-v4-flash-vision-exp）。"""
        s, h, sv, conv = self._setup(e2e_api, free_port)
        try:
            caps = data_of(s.get(f"{API_BASE}/api/llm/capabilities", headers=h, timeout=30))
            if not caps.get("visionSupported"):
                pytest.skip("当前模型不支持 vision")
            r = s.post(f"{API_BASE}/api/conversations/{conv['id']}/messages", headers=h,
                       data={"content": "图里是什么？简短回答。", "mode": "BUILD"},
                       files={"files": ("dot.png", _png_1px(), "image/png")},
                       timeout=180)
            if r.status_code in (400, 429, 502, 504) and r.json().get("code") in (
                "LLM_API_KEY_MISSING", "LLM_UPSTREAM_RATE_LIMITED", "LLM_UPSTREAM_UNAVAILABLE",
                "LLM_UPSTREAM_TIMEOUT", "LLM_UPSTREAM_AUTH_FAILED", "LLM_INVALID_RESPONSE"):
                pytest.skip("LLM 上游不支持当前图片输入")
            assert r.status_code == 200, f"vision chat failed: {r.status_code} {r.text[:200]}"
            msg = data_of(r)
            assert msg["role"] == "assistant" and isinstance(msg["content"], str)
        finally:
            self._teardown(s, h, sv, conv)

    def test_pdf_attachment_upload_and_parse(self, e2e_api, free_port):
        """L12：PDF 附件上传（MinIO）+ 解析状态收敛（READY/FAILED）。"""
        s, h, sv, conv = self._setup(e2e_api, free_port)
        try:
            r = s.post(f"{API_BASE}/api/servers/{sv['id']}/attachments/upload", headers=h,
                       files={"file": ("doc.pdf", PDF_MIN, "application/pdf")}, timeout=60)
            assert r.status_code == 200, f"pdf upload failed: {r.status_code} {r.text[:200]}"
            att = data_of(r)
            assert att["name"] == "doc.pdf" and att["objectKey"].startswith("mockx/")
            deadline = time.time() + 30
            status = None
            while time.time() < deadline:
                time.sleep(2)
                from conftest import _db_connect
                conn = _db_connect()
                try:
                    with conn.cursor() as cur:
                        cur.execute("SELECT parse_status FROM attachments WHERE id=%s", (att["id"],))
                        row = cur.fetchone()
                        status = row[0] if row else None
                finally:
                    conn.close()
                if status in ("READY", "FAILED"):
                    break
            assert status in ("READY", "FAILED"), f"PDF 解析状态应收敛，实际: {status}"
        finally:
            self._teardown(s, h, sv, conv)
