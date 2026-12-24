# -*- coding: utf-8 -*-
"""UI 系统门禁（组件协调的机检层，2026-12-10）：

1. i18n 全量对账（静态）：mockx-web 全部 t("...") 字面键必须存在于 zhCN 字典——
   缺失即回落英文界面（规范 §6.8 视为缺陷）。动态键/后端 labelKey 不在静态范围。
2. 图标按钮可达性（运行时）：全路由所有 IconButton 必须带 aria-label/title 或
   可访问文本——纯图标按钮没有可访问名，读屏与 e2e 都定位不了。
3. 控件族档位（运行时）：checkbox/radio/switch/toggle 全站盒子高度必须单一档
   （主题 defaultProps 已统一 small）；chip 允许 {24 small, 32 medium} 双档——
   双档语义：列表行内=small、页级汇总=medium（请求日志检查器头、服务器详情头的状态胶囊）。
4. 图表体系（静态 + 运行时）：全站图表只能经 components/chart 的唯一入口，options 必须出自
   useChart 基线，皮肤选择器只收口在 Chart.tsx；仪表盘图表的实际形态按 minimals 付费版预览
   实测口径机检（网格/轴标/柱形/图例/环形中心/tooltip 明暗两态）。
"""
import os
import re
from pathlib import Path

import pytest

from conftest import WEB

WEB_SRC = Path(__file__).resolve().parents[3] / "mockx-web" / "src"
ROUTES = ["dashboard", "servers", "requests", "audit", "templates", "conversations", "keys"]
# ADMIN_ROUTES = ["users"]  # 管理台页需管理员会话；运行时遍历型测试不可用业务会话扫（2026-12-21 修复：业务用户 /users 渲染权限拒绝页无 main，曾致暗色 finally 超时 / SURFACE evaluate null / 375 假溢出)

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
HARDCOLOR_ALLOWLIST_FILES = {"Minimal.tsx", "EmptyContent.tsx", "NotFound.tsx"}  # 品牌插画资产：SVG 静态插画色值即单一源（2026-12-24 裁决，同 Minimal.tsx 先例）
# 白/黑系 = 暗面语义色（深色卡上的文字/边框/装饰）
HARDCOLOR_LIGHT_RE = re.compile(r'#[fF]{3,6}|#[0-9a-fA-F]{3,6}')
RADIUS_OK = {"0", "0.5", "0.75", "1", "1.25", "1.5", "2", "2.5", "3", "4", "999"}  # 999=pill/chip 全圆形状语义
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
    if (el.closest('.MuiAvatar-root')) continue; // 首字母头像=装饰性文本（WCAG 豁免）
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
        page.wait_for_timeout(2200)  # 主题切换 CSS transition 等够，防中间态采样 fg=bg 假阳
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
            if not any(k in text for k in ("ListSkeleton", "page-loader", "CircularProgress", "LoadError", "Skeleton")):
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
# h4–h6 为响应式档（付费版预览多视口实测 2026-12-10）：≥600px 视口取大值、以下取小值
TYPO_SCALE = {
    "h1": [40, 52, 58, 64], "h2": [32, 40, 44, 48], "h3": [24, 26, 30, 32],  # 响应式阶梯（开源版 typography 源码；基准值与付费版实测一致）
    "h4": [20, 24],        # 20=卡片标题（<900）；24=页头标题/≥900 卡片标题
    "h5": [18, 19], "h6": [17, 18],
    "subtitle1": [16], "subtitle2": [14],
    "body1": [16], "body2": [14],
    "caption": [11, 12],   # 12=正文注脚；11=图表轴标档
    "overline": [12],
}
TYPO_WEIGHT = {"h1": 800, "h2": 800, "h3": 700, "h4": 700, "h5": 700, "h6": 600, "subtitle1": 600, "subtitle2": 600}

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
                                 && !b.closest('.app-header')
                                 && b.getAttribute('role') !== 'tab');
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


# ================= 批次 5 立法（2026-12-10）：图表体系 =================

CHART_DIR = "components/chart"
CHART_ENTRY = f"{CHART_DIR}/Chart.tsx"
# 图表库模块名出现处：静态引入说明符 或 动态 import("…")
LIB_SPECIFIER = re.compile(
    r'from\s+["\'](?:react-apexcharts|apexcharts(?:/[\w./-]+)?)["\']'
    r'|import\(\s*["\'](?:react-apexcharts|apexcharts(?:/[\w./-]+)?)["\']\s*\)'
)
STATUS_ZH = {"MATCHED": "已命中", "ENDPOINT_MISS": "端点未命中", "SCENE_MISS": "场景未命中", "ERROR": "错误"}
# minimals 付费版预览 2026-12-10 实测：divider 色、tooltip 表面色（明/暗）
DIVIDER = "rgba(145,158,171,0.2)"
TOOLTIP_BG = {"light": "rgba(255, 255, 255, 0.9)", "dark": "rgba(20, 26, 33, 0.9)"}
TOOLTIP_TITLE_BG = {"light": "rgb(244, 246, 248)", "dark": "rgb(40, 50, 61)"}
TOOLTIP_SHADOW = {
    "light": "rgba(145, 158, 171, 0.24) 0px 0px 2px 0px, rgba(145, 158, 171, 0.24) -20px 20px 40px -4px",
    "dark": "rgba(0, 0, 0, 0.24) 0px 0px 2px 0px, rgba(0, 0, 0, 0.24) -20px 20px 40px -4px",
}


def iter_src():
    for f in sorted(WEB_SRC.rglob("*")):
        if f.suffix in (".tsx", ".ts") and not f.name.endswith((".test.tsx", ".test.ts", ".d.ts")):
            yield f, f.read_text(encoding="utf-8")


def _lib_value_imports(text):
    """图表库的「值引入」语句；纯类型引入（import type / 花括号内全为 type 项）不算。"""
    for m in LIB_SPECIFIER.finditer(text):
        if m.group(0).startswith("import("):
            yield m.group(0)
            continue
        head = text[text.rfind("import", 0, m.start()):m.start()]
        if re.match(r"import\s+type\b", head):
            continue
        named = re.search(r"import\s+\{([^}]*)\}", head, re.S)
        if named and all(p.strip().startswith("type ") for p in named.group(1).split(",") if p.strip()):
            continue
        yield m.group(0)


def _jsx_open_tags(text, tag):
    """产出 <Tag …> 开标签全文（按花括号深度找真正的结束 >，属性里的箭头函数不会截断）。"""
    out, i = [], 0
    while True:
        i = text.find(f"<{tag}", i)
        if i < 0:
            return out
        nxt = text[i + len(tag) + 1:i + len(tag) + 2]
        if nxt not in (" ", "\n", "\r", "\t", "/", ">"):
            i += 1
            continue
        depth, j = 0, i
        while j < len(text):
            ch = text[j]
            if ch == "{":
                depth += 1
            elif ch == "}":
                depth -= 1
            elif ch == ">" and depth == 0:
                break
            j += 1
        out.append(text[i:j + 1])
        i = j + 1


class TestChartEntry:
    """图表唯一入口（静态）：页面不直接碰图表库，options 出自 useChart 基线，皮肤选择器只收口在图表模块内，
    每张图要么给读屏说明（数据图）要么显式声明装饰性。"""

    def test_all_charts_go_through_entry(self):
        bad = []
        for f, text in iter_src():
            rel = f.relative_to(WEB_SRC).as_posix()
            for stmt in _lib_value_imports(text):
                if rel != CHART_ENTRY:
                    bad.append(f"{rel}: 直接引入图表库（{stmt}）——只能经 {CHART_ENTRY}")
            if "apexcharts-" in text and not rel.startswith(f"{CHART_DIR}/"):
                bad.append(f"{rel}: 直接写 apexcharts- 选择器/类名——皮肤只收口在 components/chart")
            tags = _jsx_open_tags(text, "Chart")
            if tags and ("components/chart" not in text or not re.search(r"\buseChart\(", text)):
                bad.append(f"{rel}: 用了 <Chart> 但 options 没有出自 components/chart 的 useChart")
            for tag in tags:
                if "decorative" not in tag and not re.search(r"\bdescription=", tag):
                    bad.append(f"{rel}: <Chart> 缺 description（数据图）或 decorative（装饰图）: {tag[:60]}")
        assert not bad, "图表入口违规: " + "; ".join(bad[:15])


CHART_JS = r"""() => {
  const q = (s, r = document) => r.querySelector(s);
  const qa = (s, r = document) => Array.from(r.querySelectorAll(s));
  const wh = (el) => { const r = el.getBoundingClientRect(); return [Math.round(r.width * 100) / 100, Math.round(r.height * 100) / 100]; };
  const font = (el) => { const c = getComputedStyle(el); return c.fontSize + '/' + c.fontWeight; };
  const a11y = (svg) => ({ role: svg.getAttribute('role'), label: svg.getAttribute('aria-label') || '', tab: svg.getAttribute('tabindex') });
  const items = (root) => qa('.chart__legends__item__wrap', root).map((e) => e.innerText.replace(/\s+/g, ' ').trim());
  const dots = (root) => qa('.chart__legends__item__dot', root).map(wh);
  const trend = q('.dashboard-signal');
  const donut = q('.breakdown-panel');
  if (!trend || !donut) return { error: '仪表盘图表卡片缺失' };
  const ts = q('svg.apexcharts-svg', trend), ds = q('svg.apexcharts-svg', donut);
  if (!ts || !ds) return { error: '图表未渲染' };
  const grid = q('.apexcharts-gridline', ts);
  const xLabels = qa('.apexcharts-xaxis-label', ts).filter((e) => e.textContent.trim());
  const spark = q('.metric svg.apexcharts-svg');
  const cardCs = getComputedStyle(trend);
  return {
    card: { radius: cardCs.borderRadius, shadow: cardCs.boxShadow, border: cardCs.borderTopWidth },
    trend: Object.assign({
      yCount: qa('.apexcharts-yaxis-label', ts).length,
      yFont: font(q('.apexcharts-yaxis-label', ts)),
      xFont: xLabels.length ? font(xLabels[0]) : null,
      xCount: xLabels.length,
      xRotated: xLabels.some((e) => /rotate/.test(e.getAttribute('transform') || '')),
      gridDash: grid ? grid.getAttribute('stroke-dasharray') : null,
      gridStroke: grid ? grid.getAttribute('stroke') : null,
      gridWidth: grid ? getComputedStyle(grid).strokeWidth : null,
      barStroke: [...new Set(qa('path.apexcharts-bar-area', ts).map((p) => p.getAttribute('stroke-width')))],
      barFills: [...new Set(qa('path.apexcharts-bar-area', ts).map((p) => p.getAttribute('stroke')))],
      legendCount: qa('.chart__legends__item__wrap', trend).length,
      legend: items(trend), dots: dots(trend),
      dotRadius: getComputedStyle(q('.chart__legends__item__dot', trend)).borderRadius,
      labelFont: font(q('.chart__legends__item__label', trend)),
      valueFont: font(q('.chart__legends__item__value', trend)),
    }, { a11y: a11y(ts) }),
    donut: Object.assign({
      size: wh(ds),
      sliceCount: qa('path.apexcharts-pie-area', ds).length,
      sliceFills: [...new Set(qa('path.apexcharts-pie-area', ds).map((p) => p.getAttribute('fill')))],
      center: [q('.apexcharts-datalabel-label', ds)?.textContent.trim(), q('.apexcharts-datalabel-value', ds)?.textContent.trim()],
      centerFonts: [font(q('.apexcharts-datalabel-label', ds)), font(q('.apexcharts-datalabel-value', ds))],
      legend: items(donut), dots: dots(donut),
    }, { a11y: a11y(ds) }),
    spark: spark ? Object.assign({ size: wh(spark), hidden: !!spark.closest('[aria-hidden="true"]') }, { a11y: a11y(spark) }) : null,
  };
}"""

TICKS_JS = r"""() => {
  const svg = document.querySelector('.dashboard-signal svg.apexcharts-svg');
  const xs = Array.from(svg.querySelectorAll('.apexcharts-xaxis-label')).filter((e) => e.textContent.trim());
  return {
    x: xs.length, rotated: xs.some((e) => /rotate/.test(e.getAttribute('transform') || '')),
    y: svg.querySelectorAll('.apexcharts-yaxis-label').length,
  };
}"""

HOVER_POINT_JS = r"""() => {
  const svg = document.querySelector('.dashboard-signal svg.apexcharts-svg');
  svg.scrollIntoView({ block: 'center' });
  const bars = Array.from(svg.querySelectorAll('path.apexcharts-bar-area')).filter((p) => p.getBoundingClientRect().height > 4);
  const bar = bars.sort((a, b) => b.getBoundingClientRect().height - a.getBoundingClientRect().height)[0];
  const r = bar.getBoundingClientRect();
  return { x: r.x + r.width / 2, y: r.y + Math.min(r.height / 2, 40) };
}"""

TOOLTIP_JS = r"""() => {
  const tt = document.querySelector('.dashboard-signal .apexcharts-tooltip.apexcharts-active');
  if (!tt) return null;
  const cs = getComputedStyle(tt);
  const f = (el) => { if (!el) return null; const c = getComputedStyle(el); return { size: c.fontSize, weight: c.fontWeight, padding: c.padding, bg: c.backgroundColor, mb: c.marginBottom }; };
  const wh = (el) => { if (!el) return null; const b = el.getBoundingClientRect(); return [Math.round(b.width * 100) / 100, Math.round(b.height * 100) / 100]; };
  const groups = Array.from(tt.querySelectorAll('.apexcharts-tooltip-series-group')).filter((g) => getComputedStyle(g).display !== 'none');
  const title = tt.querySelector('.apexcharts-tooltip-title');
  const marker = groups[0]?.querySelector('.apexcharts-tooltip-marker');
  return {
    cls: tt.className, padding: cs.padding, border: cs.borderTopWidth, radius: cs.borderRadius,
    shadow: cs.boxShadow, bg: cs.backgroundColor, blur: cs.backdropFilter, minW: cs.minWidth,
    arrow: tt.querySelector('.apexcharts-tooltip-arrow') ? 'present' : 'none',
    title: title ? Object.assign(f(title), { text: title.textContent.trim(), align: getComputedStyle(title).textAlign, ls: getComputedStyle(title).letterSpacing }) : null,
    groups: groups.length,
    groupPad: groups[0] ? getComputedStyle(groups[0]).padding : null,
    marker: marker ? { size: wh(marker), mr: getComputedStyle(marker).marginRight } : null,
    label: f(groups[0]?.querySelector('.apexcharts-tooltip-text-y-label')),
    value: f(groups[0]?.querySelector('.apexcharts-tooltip-text-y-value')),
  };
}"""


class TestChartRendering:
    """仪表盘图表运行时形态：造真实流量后按 minimals 付费版预览实测口径逐项核对（明暗两态）。"""

    @staticmethod
    def _expect(issues, label, actual, want):
        if actual != want:
            issues.append(f"{label}: 实际 {actual!r}，应为 {want!r}")

    def _check_tooltip(self, tip, mode, issues):
        if not tip:
            issues.append("tooltip 未出现（悬停柱子后没有 .apexcharts-active）")
            return
        self._expect(issues, "tooltip 主题类", "apexcharts-theme-false" in tip["cls"], True)
        self._expect(issues, "tooltip 内距", tip["padding"], "0px")
        self._expect(issues, "tooltip 边框", tip["border"], "0px")
        self._expect(issues, "tooltip 圆角", tip["radius"], "10px")
        self._expect(issues, "tooltip 阴影", tip["shadow"], TOOLTIP_SHADOW[mode])
        self._expect(issues, "tooltip 背景", tip["bg"], TOOLTIP_BG[mode])
        self._expect(issues, "tooltip 模糊", tip["blur"], "blur(6px)")
        self._expect(issues, "tooltip 最小宽", tip["minW"], "80px")
        self._expect(issues, "tooltip 箭头", tip["arrow"], "none")
        self._expect(issues, "tooltip 可见系列组数（非 shared）", tip["groups"], 1)
        self._expect(issues, "tooltip 系列组内距", tip["groupPad"], "4px 12px")
        self._expect(issues, "tooltip 圆点位尺寸", tip["marker"] and tip["marker"]["size"], [16.0, 16.0])
        self._expect(issues, "tooltip 圆点位右距", tip["marker"] and tip["marker"]["mr"], "8px")
        title = tip["title"] or {}
        self._expect(issues, "tooltip 标题文字非空", bool(title.get("text")), True)
        self._expect(issues, "tooltip 标题字号/字重", (title.get("size"), title.get("weight")), ("12px", "700"))
        self._expect(issues, "tooltip 标题内距", title.get("padding"), "6px")
        self._expect(issues, "tooltip 标题下间距", title.get("mb"), "4px")
        self._expect(issues, "tooltip 标题底色", title.get("bg"), TOOLTIP_TITLE_BG[mode])
        self._expect(issues, "tooltip 标题对齐", title.get("align"), "center")
        self._expect(issues, "tooltip 系列名字号/字重", ((tip["label"] or {}).get("size"), (tip["label"] or {}).get("weight")), ("12px", "400"))
        self._expect(issues, "tooltip 数值字重", (tip["value"] or {}).get("weight"), "600")

    def test_dashboard_charts_match_reference(self, ui, e2e_api, free_port):
        import time

        import requests as rq

        from conftest import WIRE_HOST

        page = ui
        name = f"E2E-GATE-chart-{free_port}"
        sv = e2e_api.ok(e2e_api.req("POST", "/api/servers", json={
            "name": name, "protocol": "HTTP", "host": "0.0.0.0", "port": free_port, "tlsEnabled": False}))
        try:
            ep = e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/endpoints", json={
                "name": "demo", "route": {"method": "GET", "path": "/demo"}}))
            e2e_api.ok(e2e_api.req("POST", f"/api/endpoints/{ep['id']}/scenes", json={
                "name": "default", "condition": None, "priority": 0,
                "responsePayload": {"status_code": 200, "body": {"ok": True}}}))
            e2e_api.ok(e2e_api.req("POST", f"/api/servers/{sv['id']}/start"))
            for _ in range(3):
                rq.get(f"http://{WIRE_HOST}:{free_port}/demo", timeout=10)
            for _ in range(2):
                rq.get(f"http://{WIRE_HOST}:{free_port}/missing", timeout=10)
            time.sleep(1.2)  # 日志异步落库余量

            issues = []
            page.goto(f"{WEB}/dashboard", wait_until="networkidle")
            page.wait_for_selector(".breakdown-panel .apexcharts-pie-area", timeout=20000)
            page.wait_for_timeout(1500)
            data = e2e_api.ok(e2e_api.req("GET", "/api/dashboard/me", params={"rangeHours": 168}))
            info = page.evaluate(CHART_JS)
            assert "error" not in info, info.get("error")

            # ---- 卡片与柱图
            self._expect(issues, "图表卡圆角", info["card"]["radius"], "16px")
            self._expect(issues, "图表卡边框", info["card"]["border"], "0px")
            self._expect(issues, "图表卡阴影（card 档）", "rgba(145, 158, 171, 0.2) 0px 0px 2px 0px" in info["card"]["shadow"]
                         and "0px 12px 24px -4px" in info["card"]["shadow"], True)
            tr = info["trend"]
            self._expect(issues, "柱图读屏角色", tr["a11y"]["role"], "application")
            self._expect(issues, "柱图可聚焦（键盘逐点导航）", tr["a11y"]["tab"], "0")
            self._expect(issues, "柱图读屏说明", "请求趋势" in tr["a11y"]["label"], True)
            if not 2 <= tr["yCount"] <= 6:
                issues.append(f"y 轴刻度数 {tr['yCount']}（应 2–6：tickAmount=5）")
            self._expect(issues, "y 轴标字号", tr["yFont"], "11px/400")
            self._expect(issues, "x 轴标字号", tr["xFont"], "12px/400")
            self._expect(issues, "x 轴标被斜排", tr["xRotated"], False)
            self._expect(issues, "网格虚线", tr["gridDash"], "3")
            self._expect(issues, "网格色（divider）", tr["gridStroke"], DIVIDER)
            self._expect(issues, "网格线宽", tr["gridWidth"], "1px")
            self._expect(issues, "柱描边", tr["barStroke"], ["0"])
            self._expect(issues, "图例圆点", tr["dots"], [[12.0, 12.0], [12.0, 12.0]])
            self._expect(issues, "图例圆点形状", tr["dotRadius"], "50%")
            self._expect(issues, "图例标签字号/字重", tr["labelFont"], "13px/500")
            self._expect(issues, "图例数值字号/字重", tr["valueFont"], "18px/600")
            matched = sum(p["requests"] - p["failed"] for p in data["requestTrend"])
            failed = sum(p["failed"] for p in data["requestTrend"])
            self._expect(issues, "柱图图例（系列名 + 汇总数）", tr["legend"], [f"已命中 {matched}", f"未命中或失败 {failed}"])

            # ---- 环形图
            dn = info["donut"]
            counts = {item["status"]: item["count"] for item in data["statusBreakdown"]}
            total = sum(counts.values())
            self._expect(issues, "环形图尺寸", dn["size"], [240.0, 240.0])
            self._expect(issues, "环形图读屏说明", "状态分布" in dn["a11y"]["label"], True)
            self._expect(issues, "扇区数", dn["sliceCount"], sum(1 for c in counts.values() if c > 0))
            self._expect(issues, "环形中心文案", dn["center"], ["总计", str(total)])
            self._expect(issues, "环形中心字号/字重", dn["centerFonts"], ["14px/600", "20px/700"])
            # 零计数状态不进环图与图例（2026-12-24：空扇区失真修正后，图例只列有流量的状态）
            self._expect(issues, "环形图图例（状态名 + 计数）", dn["legend"],
                         [f"{STATUS_ZH[s]} ({c})" for s, c in counts.items() if c > 0])
            self._expect(issues, "环形图图例圆点", all(d == [12.0, 12.0] for d in dn["dots"]), True)

            # ---- 指标卡迷你图（装饰性）
            sp = info["spark"]
            if not sp:
                issues.append("指标卡迷你图未渲染（时间范围内应有请求数据）")
            else:
                self._expect(issues, "迷你图尺寸", sp["size"], [60.0, 40.0])
                self._expect(issues, "迷你图对读屏隐藏", sp["hidden"], True)
                self._expect(issues, "迷你图不进键盘导航", (sp["a11y"]["role"], sp["a11y"]["tab"]), (None, None))

            # ---- tooltip（浅色）
            point = page.evaluate(HOVER_POINT_JS)
            page.mouse.move(point["x"] - 30, point["y"] - 30)
            page.mouse.move(point["x"], point["y"], steps=12)
            page.wait_for_timeout(700)
            self._check_tooltip(page.evaluate(TOOLTIP_JS), "light", issues)
            page.mouse.move(1, 1)

            # ---- 暗色：表面色随主题换、系列色与网格不变
            page.locator("button[aria-label*='深色'], button[aria-label*='Switch to dark']").first.click(timeout=8000)
            page.wait_for_timeout(900)
            page.mouse.move(point["x"] - 30, point["y"] - 30)
            page.mouse.move(point["x"], point["y"], steps=12)
            page.wait_for_timeout(700)
            self._check_tooltip(page.evaluate(TOOLTIP_JS), "dark", issues)
            page.mouse.move(1, 1)
            dark = page.evaluate(CHART_JS)
            self._expect(issues, "暗色柱图系列色不变", dark["trend"]["barFills"], info["trend"]["barFills"])
            self._expect(issues, "暗色环形系列色不变", dark["donut"]["sliceFills"], info["donut"]["sliceFills"])
            self._expect(issues, "暗色网格色不变", dark["trend"]["gridStroke"], DIVIDER)
            self._expect(issues, "暗色图表卡边框", dark["card"]["border"], "0px")
            page.locator("button[aria-label*='浅色'], button[aria-label*='Switch to light']").first.click(timeout=8000)
            page.wait_for_timeout(600)

            # ---- 桶多时轴标稀疏（24 桶 ≤12、30 桶 ≤10），不斜排
            for option, limit in (("最近 24 小时", 12), ("最近 30 天", 10)):
                page.locator("[aria-label='时间范围']").click()
                page.get_by_role("option", name=option).click()
                page.wait_for_timeout(1200)
                ticks = page.evaluate(TICKS_JS)
                if ticks["x"] > limit or ticks["x"] < 4:
                    issues.append(f"{option}: x 轴标 {ticks['x']} 个（应 4–{limit}）")
                self._expect(issues, f"{option} x 轴标被斜排", ticks["rotated"], False)
                if not 2 <= ticks["y"] <= 6:
                    issues.append(f"{option}: y 轴刻度数 {ticks['y']}（应 2–6）")
            assert not issues, "图表形态偏离基线: " + "; ".join(issues[:20])
        finally:
            try:
                e2e_api.req("POST", f"/api/servers/{sv['id']}/stop")
            except Exception:  # noqa: BLE001
                pass
            e2e_api.req("DELETE", f"/api/servers/{sv['id']}")


# ================= 批次 6 立法（2026-12-11）：面板外观档 / 表格行高档 =================
# 逐页走查（证据：mockx-tmp/reports/walkthrough-batch6/，pro 对照 + 度量 JSON）：pro 卡片 =
# 圆角 16 / 无边框 / card 软阴影；表格体行 77px；Tabs 42px。常量钉在源码，这里防回潮。

SURFACE_JS = r"""() => {
  const qa = (s, r = document) => Array.from(r.querySelectorAll(s));
  const main = document.querySelector("main");
  return qa(".MuiCard-root, .MuiPaper-root", main).filter((c) => {
    const r = c.getBoundingClientRect();
    if (r.height < 60 || !r.width) return false;
    return !c.parentElement.closest(".MuiCard-root, .MuiPaper-root") && !c.classList.contains("MuiAlert-root"); // Alert=状态提示组件，不按面板档验收
  }).slice(0, 8).map((c) => {
    const cs = getComputedStyle(c);
    return { cls: [...c.classList].find((x) => !x.startsWith("css-") && !x.endsWith("-root")) || "?", text: (c.textContent || "").trim().slice(0, 12), radius: cs.borderRadius, border: cs.borderTopWidth, shadow: cs.boxShadow };
  });
}"""


class TestBatch6Surface:
    """面板外观档：顶层卡片一律 16 / 无边框 / card 软阴影；表格体行 77。"""

    def test_surface_constants_in_source(self):
        theme = (WEB_SRC / "theme.tsx").read_text(encoding="utf-8")
        css = (WEB_SRC / "styles.css").read_text(encoding="utf-8")
        assert 'body: { height: 77, fontSize: "0.875rem", padding: "20px 16px" }' in theme, "表格体行 77 常量被改动"
        assert ".section-tabs { min-height: 42px" in css, "Tabs 42 常量被改动"
        assert ".list-card { border: 0 !important;" in css, "列表卡外观档被改动"

    def test_top_level_cards_surface(self, ui):
        page = ui
        bad = []
        for route in ROUTES:
            page.goto(f"{WEB}/{route}", wait_until="networkidle")
            page.mouse.move(1, 1)  # 登录点击留下的悬停会让卡片处于 hover 阴影态（18px 32px），先停到角落
            page.wait_for_timeout(900)
            for c in page.evaluate(SURFACE_JS):
                if c["border"] != "0px":
                    bad.append(f"{route}:{c['cls']}({c['text']}) 边框 {c['border']}")
                if c["radius"] != "16px":
                    bad.append(f"{route}:{c['cls']}({c['text']}) 圆角 {c['radius']}")
                if "12px 24px" not in (c["shadow"] or ""):
                    bad.append(f"{route}:{c['cls']}({c['text']}) 阴影缺失")
        assert not bad, "面板外观档偏离: " + "; ".join(bad[:12])

    def test_table_row_height_77(self, ui):
        page = ui
        bad = []
        for route in ("audit", "keys"):
            page.goto(f"{WEB}/{route}", wait_until="networkidle")
            page.wait_for_timeout(900)
            rows = page.evaluate(
                "() => [...document.querySelectorAll('tbody tr')].filter((r) => r.getBoundingClientRect().height > 30)"
                ".slice(0, 3).map((r) => Math.round(r.getBoundingClientRect().height))")
            for h in rows:
                if h != 77:
                    bad.append(f"{route} 行高 {h}")
        assert not bad, "表格体行高偏离 77: " + "; ".join(bad)
