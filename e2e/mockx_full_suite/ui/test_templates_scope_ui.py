# -*- coding: utf-8 -*-
"""UI：模板库范围筛选（TPL-04 收口——此前仅 protocol 筛选有自动化）。

范围下拉：全部范围 / 系统(SYSTEM) / 个人(USER)；卡片 scope chip 文本随界面语言渲染（中文界面为「系统/个人」）。
- 选「系统」：可见卡片全部 SYSTEM、个人模板不出现
- 选「个人」：from-server 创建的个人模板出现
"""
import time

import pytest

from conftest import WEB, alloc_port

PREFIX = "E2E-TPLUI-"


@pytest.fixture(scope="module")
def user_template(e2e_api):
    """建一个真实 USER 模板（导入链路），模块内复用，用完必须删干净（删除走 ok 断言）。
    from-server 受 template:list:create 孤儿权限管控（普通账号不可达），改走导入。"""
    lst = e2e_api.ok(e2e_api.req("GET", "/api/templates", params={"scope": "SYSTEM", "pageSize": 5}))
    exp = e2e_api.req("GET", f"/api/templates/{lst['items'][0]['id']}/export").json()
    exp["name"] = f"{PREFIX}个人模板-{int(time.time())}"
    tpl = e2e_api.ok(e2e_api.req("POST", "/api/templates/import",
                                 json={"template": exp}))
    yield tpl
    # 导入回执是对象（ImportTemplateResp），删除要取其中的 id。此前把整个回执拼进 URL、又不断言结果，
    # 删除一直静默失败：每跑一次漏一个个人模板，还会把像素基线的模板页带偏。
    tid = (tpl.get("templateId") or tpl.get("id")) if isinstance(tpl, dict) else tpl
    e2e_api.ok(e2e_api.req("DELETE", f"/api/templates/{tid}"), "删除用例个人模板")


class TestTemplatesScopeFilter:
    def test_scope_system_shows_only_system(self, ui, e2e_api, user_template):
        page = ui
        page.goto(f"{WEB}/templates", wait_until="networkidle")
        page.wait_for_timeout(1000)
        page.get_by_label("范围").click()
        page.get_by_role("option", name="系统").click()
        page.wait_for_timeout(800)
        chips = page.locator(".templates-grid .MuiChip-root")
        assert chips.count() > 0, "系统模板应非空"
        texts = [chips.nth(i).inner_text() for i in range(chips.count())]
        # 卡片 Chip 含协议与 scope 两枚；scope chip 文本为「系统」（chip 渲染 t("System")，非原始枚举值）
        scope_chips = [x for x in texts if x in ("系统", "个人")]
        assert scope_chips and set(scope_chips) == {"系统"}, texts
        assert page.get_by_text("个人模板", exact=False).count() == 0

    def test_scope_personal_shows_user_template(self, ui, e2e_api, user_template):
        page = ui
        page.goto(f"{WEB}/templates", wait_until="networkidle")
        page.wait_for_timeout(1000)
        page.get_by_label("范围").click()
        page.get_by_role("option", name="个人").click()
        page.wait_for_timeout(800)
        chips = page.locator(".templates-grid .MuiChip-root")
        assert chips.count() > 0, "个人模板应非空"
        scope_chips = [chips.nth(i).inner_text() for i in range(chips.count())
                       if chips.nth(i).inner_text() in ("系统", "个人")]
        assert set(scope_chips) == {"个人"}, scope_chips
        assert page.locator(".templates-grid").filter(
            has_text="个人模板").count() >= 1, "from-server 个人模板应可见"
