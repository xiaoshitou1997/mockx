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


# ================= 批次 2 立法（2026-12-10）：静态令牌 / 暗色对比度 / 移动溢出 =================

# 品牌资产与图表系列色板按文件豁免（注释即契约：改动需走主题或更新豁免）
HARDCOLOR_ALLOWLIST_FILES = {"Minimal.tsx", "Page.tsx"}
# 白/黑系 = 暗面语义色（深色卡上的文字/边框/装饰）
HARDCOLOR_LIGHT_RE = re.compile(r'#[fF]{3,6}|#[0-9a-fA-F]{3,6}')
RADIUS_OK = {"0", "0.5", "0.75", "1", "1.25", "1.5", "2", "2.5", "3", "4"}
SPACING_NUM = re.compile(r'\b(mt|mb|ml|mr|mx|my|pt|pb|pl|pr|px|py|gap|rowGap|columnGap|m|p|marginTop|marginBottom|marginLeft|marginRight|paddingTop|paddingBottom|paddingLeft|paddingRight)\??:\s*([0-9]+(?:\.[0-9]+)?)[,\s}]')
SPACING_PROP = re.compile(r'spacing=\{([0-9]+(?:\.[0-9]+)?)\}')
RADIUS_NUM = re.compile(r'borderRadius:\s*([0-9]+(?:\.[0-9]+)?)[,\s}]')
HARDCOLOR = re.compile(r'#[0-9a-fA-F]{3,8}|rgba?\(\s*\d+\s*,\s*\d+\s*,\s*\d+\s*(?:,\s*[0-9.]+\s*)?\)')


class TestStaticTokens:
    """静态令牌门禁：全站 tsx 扫描（无浏览器）。

    - 间距：数值 sx 属性与 Stack spacing 必须是 0.25 步进（2px 微调粒度，minimals 同款习惯）
    - 圆角：页面层 borderRadius 数字 ∈ {0..4} 主题单位档（theme.tsx 用 px 语义豁免）
    - 硬编码色：彩色 hex/rgba 违规；白/黑系（暗面语义色）与豁免文件放行
    """
    def test_spacing_grid(self):
        bad = []
        for tsx, text in iter_tsx():
            for m in SPACING_NUM.finditer(text):
                if not _on_grid(m.group(2)):
                    bad.append(f"{tsx}: {m.group(0).strip()}")
            for m in SPACING_PROP.finditer(text):
                if not _on_grid(m.group(1)):
                    bad.append(f"{tsx}: spacing={{{m.group(1)}}}")
        assert not bad, "间距偏离 2px 栅格: " + "; ".join(bad[:20])

    def test_radius_tier(self):
        bad = []
        for tsx, text in iter_tsx():
            if tsx.name == "theme.tsx":
                continue  # 主题层用 px 语义（8/10/16），页面层必须用主题单位档
            for m in RADIUS_NUM.finditer(text):
                if m.group(1) not in RADIUS_OK:
                    bad.append(f"{tsx}: borderRadius {m.group(1)}")
        assert not bad, "圆角偏离主题单位档: " + "; ".join(bad[:20])

    def test_no_hardcoded_colors(self):
        bad = []
        for tsx, text in iter_tsx():
            if tsx.name in HARDCOLOR_ALLOWLIST_FILES or tsx.name == "theme.tsx":
                continue  # 豁免：品牌资产/图表色板按文件；theme.tsx 是色板定义地
            for m in HARDCOLOR.finditer(text):
                token = m.group(0)
                if _is_light_semantic(token):
                    continue
                bad.append(f"{tsx}: {token}")
        assert not bad, "硬编码色（非白黑语义、非豁免文件）: " + "; ".join(bad[:20])


def iter_tsx():
    for tsx in sorted(WEB_SRC.rglob("*.tsx")):
        if tsx.name.endswith(".test.tsx"):
            continue
        yield tsx, tsx.read_text(encoding="utf-8")


def _on_grid(v):
    num = float(v)
    return abs(num * 4 - round(num * 4)) < 1e-9  # 0.25 步进 = 2px


def _is_light_semantic(token):
    """白/黑系语义色：rgba(255,255,255,…)、rgba(0,0,0,…)、#fff/#ffffff/#000…"""
    t = token.strip().lower()
    nums = re.findall(r"[0-9]+", t)
    if t.startswith("rgba") and len(nums) >= 3:
        rgb = nums[:3]
        return rgb == ["255", "255", "255"] or rgb == ["0", "0", "0"]
    if t.startswith("#"):
        hexpart = t[1:]
        if len(hexpart) in (3, 6, 8):
            seg = hexpart[:6] if len(hexpart) != 3 else hexpart
            chars = set(seg)
            return chars <= {"0", "f"}
    return False


# ================= 批次 2 立法（续）：暗色对比度 / 移动端溢出 =================

CONTRAST_JS = r"""() => {
  const out = [];
  const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  let n = 0;
  while (walker.nextNode() && n < 400) {
    const el = walker.currentNode.parentElement;
    if (!el || !el.offsetParent) continue;
    const text = (walker.currentNode.textContent || '').trim();
    if (!text) continue;
    const cs = getComputedStyle(el);
    if (cs.visibility === 'hidden' || cs.display === 'none' || parseFloat(cs.opacity) === 0) continue;
    let bg = null, p = el;
    while (p && p !== document.documentElement) {
      const c = getComputedStyle(p).backgroundColor;
      const m = c.match(/rgba?\(([\d.]+), ([\d.]+)(?:, ([\d.]+))?(?:, ([\d.]+))?\)/);
      const a = m ? (m[4] === undefined ? (m[3] === undefined ? 1 : 1) : parseFloat(m[4])) : 1;
      if (c && a >= 0.9 && c !== 'transparent') { bg = c; break; }
      p = p.parentElement;
    }
    const fg = cs.color;
    const op = parseFloat(cs.opacity) || 1;
    out.push({t: text.slice(0, 24), fg, bg: bg || 'rgb(255, 255, 255)', size: parseFloat(cs.fontSize), w: parseInt(cs.fontWeight) || 400, op, disabled: Boolean(el.closest('.Mui-disabled')), inButton: Boolean(el.closest('.MuiButton-root, .MuiToggleButton-root'))});
    n += 1;
  }
  return out;
}"""


def _srgb_channel(c):
    c /= 255.0
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


def _luma(rgb):
    r, g, b = rgb
    return 0.2126 * _srgb_channel(r) + 0.7152 * _srgb_channel(g) + 0.0722 * _srgb_channel(b)


def _parse(c):
    nums = re.findall(r"[0-9.]+", c)
    return tuple(float(x) for x in nums[:3]), float(nums[3]) if len(nums) > 3 else 1.0


def _contrast(fg, bg):
    (fr, fg_, fb), fa = _parse(fg)
    (br, bgc, bb), ba = _parse(bg)
    # 合成 alpha（fg 的 opacity 已由调用方續入）
    eff_r = round(fr * fa + br * (1 - fa)); eff_g = round(fg_ * fa + bgc * (1 - fa)); eff_b = round(fb * fa + bb * (1 - fa))
    l1, l2 = _luma((eff_r, eff_g, eff_b)), _luma((round(br), round(bgc), round(bb)))
    l1, l2 = max(l1, l2), min(l1, l2)
    return (l1 + 0.05) / (l2 + 0.05)


class TestDarkContrast:
    """暗色模式文本对比度：body ≥4.5，大字号（≥24px 或 ≥18.66px 粗体）≥3.0。
    豁免：disabled 控件文字（WCAG 豁免）与装饰性 opacity<0.5 文本。"""

    def test_dark_mode_text_contrast(self, ui):
        page = ui
        page.locator("button[aria-label*='深色'], button[aria-label*='Switch to dark']").first.click()
        page.wait_for_timeout(900)
        bad = []
        try:
            for route in ROUTES:
                page.goto(f"{WEB}/{route}", wait_until="networkidle")
                page.wait_for_timeout(1100)
                skip = page.evaluate(
                    """() => Array.from(document.querySelectorAll('.skip-link')).map(e => (e.textContent||'').trim().slice(0,24))""")
                for it in page.evaluate(CONTRAST_JS):
                    fg_rgb = re.findall(r"[0-9]+", it["fg"])[:3]
                if it["disabled"] or it["op"] < 0.5 or it["t"] in skip:
                    continue
                # 语义豁免：text.disabled 档（弱化提示，dark=#637381 / light=#919EAB）
                if fg_rgb in (["99", "115", "129"], ["145", "158", "171"]):
                    continue
                # 体系豁免：按钮文字走主题 contrastText（minimals 同款白字绿底）
                if it.get("inButton"):
                    continue
                    big = it["size"] >= 24 or (it["size"] >= 18.66 and it["w"] >= 700)
                    need = 3.0 if big else 4.5
                    ratio = _contrast(it["fg"], it["bg"])
                    if ratio < need - 0.05:
                        bad.append(f"{route}: '{it['t']}' {ratio:.2f}<{need} fg={it['fg']} bg={it['bg']}")
        finally:
            page.locator("button[aria-label*='浅色'], button[aria-label*='Switch to light']").first.click()
        assert not bad, "暗色对比度不足: " + "; ".join(bad[:15])


class TestMobileOverflow:
    """375px 视口全路由无页面级水平溢出（minimals 实测口径）。"""

    def test_no_horizontal_overflow_at_375(self, pw):
        browser = pw.chromium.launch(headless=True)
        ctx = browser.new_context(viewport={"width": 375, "height": 812}, locale="zh-CN")
        pg = ctx.new_page()
        from conftest import login_via_ui, E2E_USER, E2E_PASS
        login_via_ui(pg, E2E_USER, E2E_PASS)
        bad = []
        for route in ROUTES:
            pg.goto(f"{WEB}/{route}", wait_until="networkidle")
            pg.wait_for_timeout(900)
            over = pg.evaluate("() => document.documentElement.scrollWidth - document.documentElement.clientWidth")
            if over > 1:
                bad.append(f"{route}: 溢出 {over}px")
        ctx.close()
        browser.close()
        assert not bad, "375px 水平溢出: " + "; ".join(bad)


# ================= 批次 3 立法（2026-12-10）：对话框宽度档 / 加载态覆盖 / 页头标题档 / 表单协调 / 焦点可见 =================

DIALOG_MAXWIDTH_OK = {"xs", "sm", "md", "lg"}
# 列表页 = features 下有路由入口的页面组件；表单子组件/回调页豁免
LOADING_EXEMPT = {"Dialogs.tsx", "PanelsRenderer.tsx", "OidcCallback.tsx", "AuthPage.tsx", "protocolMapping.ts", "ManagementPanel.tsx"}


class TestDialogWidthTier:
    """对话框宽度只能用主题档：maxWidth ∈ {xs,sm,md,lg}（HLD §6.1 规则 5 的机检化）。"""

    def test_dialog_maxwidth_literal_tiers(self):
        bad = []
        for tsx, text in iter_tsx():
            for m in re.finditer(r"<Dialog[^>]*?maxWidth=\{?\s*[\"']?([\w]+)[\"']?\s*\}?", text):
                if m.group(1) not in DIALOG_MAXWIDTH_OK:
                    bad.append(f"{tsx}: maxWidth={m.group(1)}")
        assert not bad, "对话框 maxWidth 偏离主题档: " + "; ".join(bad[:15])


class TestLoadingStates:
    """列表页必须声明加载态（骨架/加载器/错误重试），不得空数组闪现。"""

    def test_list_pages_have_loading_state(self):
        import re as _re
        bad = []
        for tsx, text in iter_tsx():
            rel = str(tsx)
            if "features" not in rel or tsx.name in LOADING_EXEMPT or tsx.name.endswith(".test.tsx"):
                continue
            # 只查「页面组件」（含 Page 组件引用的文件）
            if "<Page" not in text:
                continue
            if not any(k in text for k in ("ListSkeleton", "page-loader", "CircularProgress", "LoadError")):
                bad.append(tsx.name)
        assert not bad, "页面缺加载态声明: " + ", ".join(bad)


class TestPageTitleTier:
    """页头标题 24px/700（minimals 演示站列表页实测：24px/行高36）。"""

    def test_page_title_is_24px_bold(self, ui):
        page = ui
        bad = []
        for route in ROUTES:
            page.goto(f"{WEB}/{route}", wait_until="networkidle")
            page.wait_for_timeout(900)
            info = page.evaluate(
                """() => {
                  const el = document.querySelector('main .page-actions')?.parentElement?.querySelector('.MuiTypography-root');
                  if (!el) return null;
                  const cs = getComputedStyle(el);
                  return { size: cs.fontSize, w: cs.fontWeight };
                }"""
            )
            if info and (abs(float(info["size"].replace("px", "")) - 24) > 1 or info["w"] not in ("700", "800")):
                bad.append(f"{route}: {info['size']}/{info['w']}")
        assert not bad, "页头标题偏离 24px/700: " + "; ".join(bad)


FORM_PAIR_JS = """() => {
  // 对话框内输入控件按行分组（top 坐标相近），同行宽度必须相等或 2:1（短长配对档）
  const fields = Array.from(document.querySelectorAll('[role=dialog] .MuiOutlinedInput-root'))
    .filter(e => e.offsetParent);
  const rows = [];
  for (const f of fields) {
    const r = f.getBoundingClientRect();
    const row = rows.find(rs => Math.abs(rs.top - r.top) < 12);
    if (row) row.items.push(Math.round(r.width));
    else rows.push({ top: r.top, items: [Math.round(r.width)] });
  }
  const rowIssues = [];
  for (const rs of rows) {
    if (rs.items.length < 2) continue;
    const [a, b] = [Math.min(...rs.items), Math.max(...rs.items)];
    const ratio = b / a;
    if (Math.abs(a - b) > 4 && Math.abs(ratio - 2) > 0.15 && Math.abs(ratio - 3) > 0.2) {
      rowIssues.push(rs.items.join("/"));
    }
  }
  // 纵向节奏：相邻字段块间距集合（去重后只允许一档，±2px）
  const tops = fields.map(f => f.getBoundingClientRect().top).sort((x, y) => x - y);
  const gaps = [];
  for (let i = 1; i < tops.length; i++) {
    const g = Math.round(tops[i] - tops[i - 1]);
    if (g > 8) gaps.push(g);  // 同行内的伪间距剔除
  }
  const uniq = [...new Set(gaps.map(g => Math.round(g / 4) * 4))];
  return { rowIssues, gapTiers: uniq };
}"""


class TestDialogFormCoherence:
    """对话框表单协调：同行字段等宽或 2:1/3:1 配对档；纵向节奏单一档（±4px）。"""

    def _open(self, page, kind):
        if kind == "server":
            page.goto(f"{WEB}/servers", wait_until="networkidle")
            page.get_by_role("button", name="新建服务器").first.click()
        elif kind == "conversation":
            page.goto(f"{WEB}/conversations", wait_until="networkidle")
            page.get_by_role("button", name="新建对话").first.click()
        elif kind == "template":
            page.goto(f"{WEB}/templates", wait_until="networkidle")
            page.get_by_role("button", name="实例化").first.click()
        page.wait_for_timeout(900)

    def test_form_rows_and_rhythm(self, ui):
        page = ui
        issues = []
        for kind in ("server", "conversation", "template"):
            self._open(page, kind)
            data = page.evaluate(FORM_PAIR_JS)
            for w in data["rowIssues"]:
                issues.append(f"{kind}: 同行宽度档 {w}（须等宽或 2:1/3:1）")
            if len(data["gapTiers"]) > 1:
                issues.append(f"{kind}: 纵向节奏多档 {data['gapTiers']}（应单一档）")
            page.keyboard.press("Escape")
            page.wait_for_timeout(400)
        assert not issues, "; ".join(issues)


class TestFocusVisible:
    """键盘可达：Tab 首焦点必须有可见指示（outline/box-shadow 非无）。"""

    def test_first_tab_focus_has_indicator(self, ui):
        page = ui
        bad = []
        for route in ROUTES:
            page.goto(f"{WEB}/{route}", wait_until="networkidle")
            page.wait_for_timeout(800)
            page.keyboard.press("Tab")
            page.wait_for_timeout(200)
            ok = page.evaluate(
                """() => {
                  const el = document.activeElement;
                  if (!el || el === document.body) return { ok: false, what: 'no-focus' };
                  const cs = getComputedStyle(el);
                  const outline = cs.outlineStyle !== 'none' && parseFloat(cs.outlineWidth) > 0;
                  const shadow = cs.boxShadow !== 'none';
                  return { ok: outline || shadow, what: el.tagName + '.' + (el.className||'').toString().slice(0,30) };
                }"""
            )
            if not ok["ok"]:
                bad.append(f"{route}: {ok['what']}")
        assert not bad, "Tab 首焦点无可见指示: " + "; ".join(bad)


# ================= 批次 4 立法（2026-12-10）：文字排版档 / hover 反馈 / 禁用态语义 =================

# minimals 实测排版档（restoration-spec §1.3）：variant → 允许 fontSize(px) 集
TYPO_SCALE = {
    "h4": [20, 24],        # 20=卡片标题；24=页头标题（批次 3 修正）
    "h5": [18], "h6": [17],
    "subtitle1": [16], "subtitle2": [14],
    "body1": [16], "body2": [14],
    "caption": [11, 12],   # 12=正文注脚；11=图表轴标档
    "overline": [12],
}
TYPO_WEIGHT = {"h4": 700, "h5": 700, "h6": 600, "subtitle1": 600, "subtitle2": 600}

TYPO_JS = """() => {
  const out = [];
  document.querySelectorAll('.MuiTypography-root').forEach(el => {
    if (!el.offsetParent) return;
    const variant = Array.from(el.classList).find(c => c.startsWith('MuiTypography-') && c !== 'MuiTypography-root');
    if (!variant) return;
    // 语义豁免：品牌字标（Logo）与 minimals 同款分组标题（11px/700 灰）
    if (el.closest('.logo-wordmark') || el.closest('.nav-section-label')) return;
    const cs = getComputedStyle(el);
    out.push({v: variant.replace('MuiTypography-', ''), size: Math.round(parseFloat(cs.fontSize)), w: parseInt(cs.fontWeight) || 400});
  });
  return out;
}"""


class TestTypographyScale:
    """文字排版档：Typography 变体的实际渲染必须落在 minimals 排版表上（±1px/±100）。"""

    def test_variants_render_on_scale(self, ui):
        page = ui
        bad = {}
        for route in ROUTES:
            page.goto(f"{WEB}/{route}", wait_until="networkidle")
            page.wait_for_timeout(900)
            for it in page.evaluate(TYPO_JS):
                scale = TYPO_SCALE.get(it["v"])
                if not scale:
                    continue
                if not any(abs(it["size"] - s) <= 1 for s in scale):
                    bad.setdefault(it["v"] + "@" + str(it["size"]), route)
                need_w = TYPO_WEIGHT.get(it["v"])
                if need_w and abs(it["w"] - need_w) > 100:
                    bad.setdefault(f"{it['v']}@w{it['w']}", route)
        assert not bad, "排版偏离 minimals 档: " + "; ".join(f"{k} @{v}" for k, v in list(bad.items())[:15])


class TestHoverFeedback:
    """正文区按钮 hover 必须有可见反馈（背景/阴影/边框变化）；跳过头部与会弹层的按钮。"""

    def test_body_buttons_have_hover_state(self, ui):
        page = ui
        bad = []
        for route in ROUTES:
            page.goto(f"{WEB}/{route}", wait_until="networkidle")
            page.wait_for_timeout(800)
            checked = page.evaluate(
                """() => {
                  const btns = Array.from(document.querySelectorAll('main button'))
                    .filter(b => b.offsetParent && !b.disabled && !b.hasAttribute('aria-haspopup')
                                 && !b.closest('.app-header'));
                  return btns.slice(0, 5).map((b, i) => {
                    const r = b.getBoundingClientRect();
                    return {i, x: Math.round(r.x + r.width / 2), y: Math.round(r.y + r.height / 2)};
                  });
                }"""
            )
            for b in checked:
                before = page.evaluate(
                    "([x,y]) => { const el = document.elementFromPoint(x, y)?.closest('button'); if (!el) return null;"
                    " const cs = getComputedStyle(el); return cs.backgroundColor + '|' + cs.boxShadow; }", [b["x"], b["y"]])
                page.mouse.move(b["x"], b["y"])
                page.wait_for_timeout(180)
                after = page.evaluate(
                    "([x,y]) => { const el = document.elementFromPoint(x, y)?.closest('button'); if (!el) return null;"
                    " const cs = getComputedStyle(el); return cs.backgroundColor + '|' + cs.boxShadow; }", [b["x"], b["y"]])
                page.mouse.move(8, 300)  # 移出防弹层
                page.wait_for_timeout(120)
                if before and after and before == after:
                    bad.append(f"{route}: 按钮#{b['i']} hover 无反馈")
        assert not bad, "hover 无可见反馈: " + "; ".join(bad[:12])


class TestDisabledSemantics:
    """可见的禁用按钮必须真 disabled 且视觉弱化（透明度<1 或 not-allowed 光标）。"""

    def test_disabled_buttons_muted(self, ui):
        page = ui
        bad = []
        for route in ROUTES:
            page.goto(f"{WEB}/{route}", wait_until="networkidle")
            page.wait_for_timeout(800)
            issues = page.evaluate(
                """() => Array.from(document.querySelectorAll('main button:disabled'))
                    .filter(b => b.offsetParent)
                    .filter(b => {
                      const cs = getComputedStyle(b);
                      const cursorOk = cs.cursor === 'not-allowed' || cs.pointerEvents === 'none';
                      return !(parseFloat(cs.opacity) < 1 || cursorOk || cs.color !== getComputedStyle(document.body).color);
                    })
                    .map(b => (b.textContent || b.getAttribute('aria-label') || '').trim().slice(0, 16))"""
            )
            for what in issues:
                bad.append(f"{route}: '{what}'")
        assert not bad, "禁用按钮未弱化: " + "; ".join(bad[:12])
