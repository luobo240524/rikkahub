#!/usr/bin/env python3
"""把 your-world 的 HTML 页面渲染成截图，供改 UI 前先看图确认。

用法（在仓库根目录）：
    python tools/preview_web.py app/src/main/assets/your-world/pet.html
    python tools/preview_web.py app/src/main/assets/your-world/pet.html --state .tmp-preview/pet-state.json
    python tools/preview_web.py <页面> --size 390x844 --scale 2 --out docs/preview/pet.png

要点：
- 用本机 Edge/Chrome 的无头模式渲染，纯 file:// 打开，不需要起服务、不需要联网。
- 这些页面靠 window.AW（WorldJsBridge）拿状态；file:// 下没有桥，页面会退回内置 demo 数据。
  传 --state 可注入一份假桥，用给定的 JSON 当 getState('pet') 的返回值，便于预览真实数据形态。
- 输出默认落在 docs/preview/ 下（该目录已被 paths-ignore 覆盖，不触发 CI）。
"""

import argparse
import json
import os
import shutil
import subprocess
import sys
import tempfile
import urllib.parse

EDGE_CANDIDATES = [
    r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
    r"C:\Program Files\Microsoft\Edge\Application\msedge.exe",
    os.path.expandvars(r"%LOCALAPPDATA%\Microsoft\Edge\Application\msedge.exe"),
    r"C:\Program Files\Google\Chrome\Application\chrome.exe",
    r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
    os.path.expandvars(r"%LOCALAPPDATA%\Google\Chrome\Application\chrome.exe"),
]

MOCK_BRIDGE = """<script>
window.AW = window.AW || (function () {
  var state = %s;
  function s(x) { return typeof x === 'string' ? x : JSON.stringify(x); }
  return {
    getState: function (k) { return s(state[k] !== undefined ? state[k] : state.pet || {}); },
    getWall: function () { return s(state.wall || {}); },
    saveWall: function () { return ''; },
    eggSignal: function () { return s(state.eggSignal || {}); },
    adopt: function () { return s(state.afterOp || {}); },
    feed: function () { return s(state.afterOp || {}); },
    play: function () { return s(state.afterOp || {}); },
    groom: function () { return s(state.afterOp || {}); },
    taCare: function () { return s(state.afterOp || {}); },
    hatch: function () { return s(state.afterOp || {}); },
    rename: function () { return s(state.afterOp || {}); },
    back: function () {}, nav: function () {}, toast: function () {}, openPage: function () {}
  };
})();
</script>
"""


def find_browser():
    for p in EDGE_CANDIDATES:
        if p and os.path.isfile(p):
            return p
    raise SystemExit("找不到 Edge/Chrome，无法渲染。")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("page", help="HTML 页面路径（相对仓库根或绝对路径）")
    ap.add_argument("--size", default="412x860", help="视口尺寸，默认 412x860（手机）")
    ap.add_argument("--scale", type=float, default=2.0, help="设备像素比，默认 2（图更清楚）")
    ap.add_argument("--out", default=None, help="输出 PNG；默认 docs/preview/<页面名>.png")
    ap.add_argument("--state", default=None, help="JSON 文件，作为 getState('pet') 的假数据")
    ap.add_argument("--wait", type=int, default=1500, help="虚拟时间预算（毫秒），默认 1500")
    ap.add_argument("--keep-temp", action="store_true", help="保留注入后的临时页面，便于排查")
    ap.add_argument("--demo-species", default=None,
                    help="把页面内置 demo 宠物的物种改成它（如 forest），最稳的预览方式")
    ap.add_argument("--demo-name", default=None, help="配合 --demo-species，改 demo 宠物名字")
    ap.add_argument("--expanded", action="store_true", help="渲染展开态（房间场景，能看到完整身体）")
    ap.add_argument("--demo-stage", type=int, default=None,
                    help="配合 --demo-species：给 demo 宠物写入成长阶段 0-3，用于对比幼年/成年体型")
    args = ap.parse_args()

    repo = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    page = args.page if os.path.isabs(args.page) else os.path.join(repo, args.page)
    if not os.path.isfile(page):
        raise SystemExit("页面不存在: %s" % page)

    width, height = (int(x) for x in args.size.lower().split("x"))
    out = args.out or os.path.join(repo, "docs", "preview", os.path.splitext(os.path.basename(page))[0] + ".png")
    out = os.path.abspath(out)
    os.makedirs(os.path.dirname(out), exist_ok=True)

    work_page = page
    tmpdir = None
    if args.demo_species:
        # 改页面内置 demo 宠物：首次渲染一定生效，不依赖桥和 applyState 时机
        with open(page, "r", encoding="utf-8") as f:
            html = f.read()
        changed = False
        for old, new in (("sp: 'cove-cat'", "sp: '%s'" % args.demo_species),
                         ("sp: 'cove-dog'", "sp: '%s'" % args.demo_species)):
            if old in html:
                html = html.replace(old, new, 1)
                changed = True
                break
        if args.demo_name:
            for old in ("name: '奶油'", "name: '泡芙'"):
                if old in html:
                    html = html.replace(old, "name: '%s'" % args.demo_name, 1)
                    break
        if args.demo_stage is not None:
            html = html.replace("id: 'p1',", "id: 'p1', stage: %d," % args.demo_stage, 1)
        if not changed:
            raise SystemExit("页面里没找到 demo 宠物的 sp 字段，--demo-species 不适用")
        base = os.path.dirname(page)
        work_page = os.path.join(base, os.path.splitext(os.path.basename(page))[0] + ".preview.html")
        with open(work_page, "w", encoding="utf-8") as f:
            f.write(html)
    if args.state:
        with open(args.state, "r", encoding="utf-8") as f:
            state = json.load(f)
        with open(page, "r", encoding="utf-8") as f:
            html = f.read()
        inject = MOCK_BRIDGE % json.dumps(state, ensure_ascii=False)
        if "</head>" in html:
            html = html.replace("</head>", inject + "</head>", 1)
        else:
            html = inject + html
        # your-world 的页面自己在 body 末尾调 applyState(AW.getState('pet'))；
        # 假桥在某些情况下会被页面初始化绕过，最稳的是把那一行直接换成真实状态。
        pet_state = state.get("pet", state) if isinstance(state, dict) else {}
        if pet_state:
            literal = json.dumps(pet_state, ensure_ascii=False)
            needle = "applyState(JSON.parse(AW.getState('pet')))"
            if needle in html:
                # 该行之后页面不会主动重绘（真机靠 30s 轮询 pullPets 补），预览时要手动补一次
                html = html.replace(needle, "applyState(%s); if (typeof renderAll === 'function') renderAll();" % literal, 1)
            else:
                tail = ("<script>try{if(typeof applyState==='function'){applyState(%s);"
                        "if(typeof renderAll==='function')renderAll();}}catch(e){}</script>"
                        % literal)
                if "</body>" in html:
                    html = html.replace("</body>", tail + "</body>", 1)
                else:
                    html = html + tail
        tmpdir = tempfile.mkdtemp(prefix="dsh-preview-")
        # 页面里的相对路径（assets/...）要能继续解析：把页面放回同目录的临时文件
        base = os.path.dirname(page)
        name = os.path.splitext(os.path.basename(page))[0] + ".preview.html"
        work_page = os.path.join(base, name)
        with open(work_page, "w", encoding="utf-8") as f:
            f.write(html)

    if args.expanded and work_page != page:
        # 展开态（房间场景）才会画出完整身体：把 #zone 的 open 类补上后重绘
        with open(work_page, "r", encoding="utf-8") as f:
            html = f.read()
        exp = ("<script>setTimeout(function(){var z=document.getElementById('zone');"
               "if(z)z.classList.add('open');"
               "if(typeof paintActive==='function')paintActive(document.getElementById('spr-full'));"
               "if(typeof renderAll==='function')renderAll();},400);</script>")
        with open(work_page, "w", encoding="utf-8") as f:
            f.write(html.replace("</body>", exp + "</body>", 1))

    url = "file:///" + urllib.parse.quote(work_page.replace("\\", "/"))
    cmd = [
        find_browser(),
        "--headless=new",
        "--disable-gpu",
        "--hide-scrollbars",
        "--no-first-run",
        "--no-default-browser-check",
        "--force-device-scale-factor=%s" % args.scale,
        "--window-size=%d,%d" % (width, height),
        "--virtual-time-budget=%d" % args.wait,
        "--screenshot=%s" % out,
        url,
    ]
    try:
        subprocess.run(cmd, check=False, timeout=90,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    finally:
        if work_page != page and os.path.isfile(work_page):
            if args.keep_temp:
                print("KEPT", work_page)
            else:
                os.remove(work_page)
        if tmpdir:
            shutil.rmtree(tmpdir, ignore_errors=True)

    if not os.path.isfile(out):
        raise SystemExit("渲染失败，未生成 %s" % out)
    print(out)
    print("%d bytes, %dx%d @%.1fx" % (os.path.getsize(out), width, height, args.scale))


if __name__ == "__main__":
    main()
