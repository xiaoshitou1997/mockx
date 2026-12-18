# -*- coding: utf-8 -*-
"""密码三口径回归防护：API 校验明文 6-64 字符，bcrypt 输入上限 72 UTF-8 字节。

2026-12-11 实证缺陷：64 个中文字（192 字节）通过 @Size(max=64) 字符校验后，bcrypt 编码抛异常
→ 兜底 500。修复（@Utf8ByteSize(max=72)）后必须 400 校验错；登录路径对超长输入保持普通失败。
"""
import time

HANZI_24 = "测" * 24  # 72 字节整（边界，必须放行）
HANZI_25 = "测" * 25  # 75 字节，超限
ASCII_64 = "a" * 64


def test_create_user_beyond_72_utf8_bytes_rejected(admin_api):
    r = admin_api.req("POST", "/admin-api/users",
                      json={"username": f"E2E-PWDX-{int(time.time())}", "password": HANZI_25})
    assert r.status_code == 400, f"应 400 校验错，实际 {r.status_code}: {r.text[:200]}"
    assert r.json().get("code") != 100001, "超字节密码落到通用 500 兜底（缺陷复现）"


def test_create_user_at_72_utf8_bytes_ok(admin_api):
    username = f"E2E-PWD-{int(time.time())}"
    admin_api.ok(admin_api.req("POST", "/admin-api/users",
                               json={"username": username, "password": HANZI_24}))
    login = admin_api.req("POST", "/api/auth/login",
                          json={"username": username, "password": HANZI_24})
    assert login.status_code == 200, "72 字节整的密码必须可创建且可登录"


def test_reset_password_beyond_72_utf8_bytes_rejected(admin_api):
    username = f"E2E-PWDR-{int(time.time())}"
    user = admin_api.ok(admin_api.req("POST", "/admin-api/users",
                                      json={"username": username, "password": ASCII_64}))
    uid = user.get("id") if isinstance(user, dict) else None
    assert uid, "创建回执应含 id"
    r = admin_api.req("PUT", f"/admin-api/users/{uid}/reset-password",
                      json={"newPassword": HANZI_25})
    assert r.status_code == 400, f"重置超字节密码应 400，实际 {r.status_code}"
    login = admin_api.req("POST", "/api/auth/login",
                          json={"username": username, "password": ASCII_64})
    assert login.status_code == 200, "被拒绝的重置不得生效，原密码仍可登录"
