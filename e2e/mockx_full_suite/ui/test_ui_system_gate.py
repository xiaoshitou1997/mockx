# -*- coding: utf-8 -*-
"""UI 系统门禁（组件协调的机检层，2026-12-10）：

1. i18n 全量对账（静态）：mockx-web 全部 t("...") 字面键必须存在于 zhCN 字典——
   缺失即回落英文界面（规范 §6.8 视为缺陷）。动态键/后端 labelKey 不在静态范围。
2. 图标按钮可达性（运行时）：全路由所有 IconButton 必须带 aria-label/title 或
   可访问文本——纯图标按钮没有可访问名，读屏与 e2e 都定位不了。
3. 控件族档位（运行时）：checkbox/radio/switch/toggle 全站盒子高度必须单一档
   （主题 defaultProps 已统一 small）；chip 允许 {24 small, 32 medium} 双档——
   双档语义：列表行内=small、页级汇总=medium（Dashboard 状态分布胶囊）。
"""
import os
import re
from pathlib import Path

import pytest

from conftest import WEB

WEB_SRC = Path(__file__).resolve().parents[3] / "mockx-web" / "src"
ROUTES = ["dashboard", "servers", "requests", "audit", "templates", "conversations", "keys", "users", "roles"]

I18N_FILE = WEB_SRC / "i18n.tsx"
T_CALL = re.compile(r'\bt\("((?:[^"\\]|\\.)*)"\)')
DICT_KEY = re.compile(r'^\s*"((?:[^"\\]|\\.)*)"\s*:')


class TestI18nCoverage:
    def test_every_literal_t_key_exists_in_dict(self):
        dict_text = I18N_FILE.read_text(encoding="utf-8")
        start = dict_text.index("const zhCN")
        block = dict_text[start:dict_text.index("};", start)]
        known = {m.group(1) for line in block.splitlines() if (m := DICT_KEY.match(line))}
        assert known, "zhCN 字典解析为空——i18n.tsx 结构变了需同步本门禁"
        missing = {}
        for tsx in WEB_SRC.rglob("*.tsx"):
            if tsx.name.endswith(".test.tsx"):
                continue
            for m in T_CALL.finditer(tsx.read_text(encoding="utf-8")):
                key = m.group(1)
                if key not in known:
                    missing.setdefault(key, []).append(str(tsx.relative_to(WEB_SRC)))
        assert not missing, "i18n 缺词条（t() 字面键不在 zhCN）: " + "; ".join(
            f'"{k}" ← {v[0]}' for k, v in sorted(missing.items())[:20]
        )


class TestIconA11y:
    def test_every_icon_button_has_accessible_name(self, ui):
        page = ui
        unnamed = {}
        for route in ROUTES:
            page.goto(f"{WEB}/{route}", wait_until="networkidle")
            page.wait_for_timeout(1000)
            for name in page.evaluate(
                """() => Array.from(document.querySelectorAll('.MuiIconButton-root'))
                    .filter(b => b.offsetParent && !(b.getAttribute('aria-label') || b.title || (b.textContent||'').trim()))
                    .map(b => (b.querySelector('svg')?.getAttribute('data-testid') || b.className).slice(0, 40))"""
            ):
                unnamed.setdefault(name, route)
        assert not unnamed, "IconButton 缺 aria-label/title: " + "; ".join(f"{k} @{v}" for k, v in list(unnamed.items())[:15])


class TestControlTiers:
    COLLECT = """() => {
      const pick = (sel) => Array.from(document.querySelectorAll(sel))
        .filter(e => e.offsetParent).map(e => Math.round(e.getBoundingClientRect().height));
      return {
        checkbox: pick('.MuiCheckbox-root'), radio: pick('.MuiRadio-root'),
        switch: pick('.MuiSwitch-root'), toggle: pick('.MuiToggleButton-root'),
        chip: pick('.MuiChip-root'),
      };
    }"""

    def test_single_tier_for_selection_controls(self, ui):
        page = ui
        heights = {}
        for route in ROUTES:
            page.goto(f"{WEB}/{route}", wait_until="networkidle")
            page.wait_for_timeout(900)
            for fam, hs in page.evaluate(self.COLLECT).items():
                heights.setdefault(fam, set()).update(hs)
        failures = []
        for fam, hs in heights.items():
            if not hs:
                continue
            lo, hi = min(hs), max(hs)
            if fam == "chip":
                if any(h not in (24, 32) for h in hs):
                    failures.append(f"chip 出现非标准档 {sorted(hs)}（合法 {24, 32}）")
            elif hi - lo > 2:
                failures.append(f"{fam} 跨页高度档 {sorted(hs)}（应单一档）")
        assert not failures, "; ".join(failures)
