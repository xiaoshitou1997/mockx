"""像素回归门禁：对自有核准基线做全路由明暗双模式像素比对。

口径：99.99%+ = 每页与核准基线的差异像素占比 < 0.01%（DIFF_THRESHOLD）。
用法：
  python visual_regression.py --update   # 采集/刷新核准基线（需后端+前端已启动）
  python visual_regression.py            # 比对，退出码非 0 即门禁失败
依赖：playwright + Pillow；前端须以 locale=zh-CN 渲染（脚本内已固定）。
注意：改动 UI 后须先跑 --update 重新核准基线，并在 PR 说明中列明变更页。
"""
import argparse
import os
import sys

from PIL import Image, ImageChops
from playwright.sync_api import sync_playwright

WEB = os.environ.get("MOCKX_WEB", "http://127.0.0.1:9879")
ROUTES = ["dashboard", "servers", "requests", "audit", "conversations", "templates"]
MODES = ["light", "dark"]
VIEW = {"width": 1440, "height": 900}
DIFF_THRESHOLD = 0.0001  # 0.01%
BASELINE_DIR = os.path.join(os.path.dirname(__file__), "visual_baseline")
E2E_USER = os.environ.get("MOCKX_E2E_USERNAME", "e2e")
E2E_PASS = os.environ.get("MOCKX_E2E_PASSWORD", "changeme123")


def login(page):
    page.goto(WEB + "/login", wait_until="networkidle", timeout=30000)
    page.wait_for_timeout(1200)
    if "/login" not in page.url:
        return
    page.locator("input").first.fill(E2E_USER)
    page.locator("input[type=password]").fill(E2E_PASS)
    page.keyboard.press("Enter")
    page.wait_for_timeout(2500)
    assert "/login" not in page.url, "login failed"


def toggle_dark(page):
    page.locator("button[aria-label*='深色'], button[aria-label*='Switch to dark']").first.click(timeout=4000)
    page.wait_for_timeout(800)


def capture(page, route, mode):
    page.goto(f"{WEB}/{route}", wait_until="networkidle", timeout=30000)
    page.wait_for_timeout(1500)
    return page.screenshot(animations="disabled")


def diff_ratio(a: bytes, b: bytes) -> float:
    ia, ib = Image.open(__import__("io").BytesIO(a)).convert("RGB"), Image.open(__import__("io").BytesIO(b)).convert("RGB")
    if ia.size != ib.size:
        return 1.0
    d = ImageChops.difference(ia, ib).convert("L")
    px = d.tobytes()
    changed = sum(1 for v in px if v > 8)  # 容忍 8/255 以内抗锯齿噪声
    return changed / len(px)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--update", action="store_true", help="采集/刷新核准基线")
    args = ap.parse_args()
    os.makedirs(BASELINE_DIR, exist_ok=True)

    with sync_playwright() as p:
        b = p.chromium.launch()
        ctx = b.new_context(viewport=VIEW, locale="zh-CN", timezone_id="Asia/Shanghai")
        page = ctx.new_page()
        login(page)
        failed, checked = [], 0
        for mode in MODES:
            if mode == "dark":
                toggle_dark(page)
            for route in ROUTES:
                shot = capture(page, route, mode)
                name = f"{route}_{mode}.png"
                path = os.path.join(BASELINE_DIR, name)
                if args.update:
                    with open(path, "wb") as f:
                        f.write(shot)
                    print(f"baseline saved: {name}")
                    continue
                if not os.path.exists(path):
                    failed.append((name, "baseline missing"))
                    continue
                checked += 1
                ratio = diff_ratio(open(path, "rb").read(), shot)
                status = "OK " if ratio < DIFF_THRESHOLD else "FAIL"
                print(f"{status} {name:24} diff={ratio * 100:.4f}%")
                if ratio >= DIFF_THRESHOLD:
                    failed.append((name, f"diff {ratio * 100:.4f}% >= {DIFF_THRESHOLD * 100:.2f}%"))
        b.close()

    if args.update:
        print(f"\n== baseline updated: {len(ROUTES) * len(MODES)} shots ==")
        return
    print(f"\n== pixel gate: {checked - len([f for f in failed if f[1] != 'baseline missing'])} passed, {len(failed)} failed ==")
    for name, why in failed:
        print(f"  FAIL {name}: {why}")
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
