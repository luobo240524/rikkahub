#!/usr/bin/env python3
"""为「你的世界」宠物生成 3 列 × 2 行透明六格姿态图。

用法（仓库根目录）：
    python tools/gen_pet_art.py --species forest --out docs/preview/forest-gen.png
    python tools/gen_pet_art.py --species tide --size 1536x1024
    python tools/gen_pet_art.py --prompt "自定义描述" --out x.png

说明：
- 走 OpenAI 兼容 POST /images/generations；key 从 ~/.dsh/.credentials.yaml 读 AD_CD_API_KEY。
- 默认先请求透明底 PNG；接口不接受该参数时自动退回普通 PNG（随后需自行抠底）。
- 只负责出图，不写 assets/。先出到 docs/preview/ 给用户挑，确认后再接入。
"""

import argparse
import base64
import json
import os
import sys
import time
import urllib.error
import urllib.request

BASE = "https://beizhi.dedyn.io/v1"
CRED = os.path.expanduser(r"~\.dsh\.credentials.yaml")
KEY_ENV = "AD_CD_API_KEY"

STYLE_REALISTIC = (
    "Painterly realistic watercolor-and-gouache illustration for a cozy mobile app, matching a "
    "high-quality traditional children's book plate. KEY: naturalistic anatomy and realistic soft "
    "texture (individual fur strands / fine scale detail), refined brushwork, muted natural palette, "
    "soft diffused daylight and gentle ambient shading. NOT cartoon, NOT chibi, NOT flat vector, "
    "NOT sticker art, no thick outlines, no cel shading, no oversaturated colors. "
    "Plain fully transparent background, no ground, no shadow, no props, no frame, no text, no labels."
)

# 可爱毛绒版：保留 cove 猫狗那种「圆脸大眼 + 柔软绒毛」的萌感
STYLE_CUTE = (
    "Hand-painted watercolor and gouache children's book illustration, cozy mobile game art. "
    "Soft warm cream and pastel palette, plush fluffy textured fur with visible brush strokes, "
    "round friendly face, rosy cheeks, big glossy dark eyes, gentle shading, clean silhouette, "
    "adorable plush-toy charm, no teeth, no scary expression. "
    "Plain fully transparent background, no ground, no shadow, no props, no frame, no text, no labels."
)

# 可爱但带一点写实：保留圆润萌感，同时把手绘质感做出来，避免与其他物种割裂
STYLE_BALANCED = (
    "Hand-painted watercolor illustration for a cozy pet app: cute rounded baby proportions and a "
    "friendly face, BUT rendered with realistic hand-painted detail — individual fur strands or fine "
    "scale texture, soft natural shading, muted desaturated palette, subtle watercolor paper grain, "
    "gentle edges. Not flat vector, not sticker, not cel shaded, no thick outline. "
    "Plain fully transparent background, no ground, no shadow, no props, no frame, no text, no labels."
)

STYLE = STYLE_REALISTIC

LAYOUT = (
    "Character sheet of ONE single creature shown in SIX different poses, arranged in a strict "
    "3-column by 2-row grid (three poses per row, two rows). Each pose sits centered inside its own "
    "equal-sized invisible cell, evenly spaced, never overlapping, never cropped. "
    "The same character in every cell: identical face, identical colors, identical markings, same "
    "proportional size, consistent art style. Poses in reading order (left to right, top to bottom): "
)

SPECIES = {
    "forest": {
        "desc": "a young forest long-eared creature with NATURALISTIC anatomy (hare-like, not chibi): "
                "slender hind legs and fine-boned paws, soft mint-green fur with a cream white chest and belly, "
                "long upright ears with pink inner skin tipped by small green leaf sprouts, a delicate leaf-vein "
                "marking on the forehead, realistic individual fur strands, gentle almond-shaped eyes. "
                "Props: no cartoon exaggeration, natural animal proportions.",
        "poses": [
            "crouched low on all fours, ears alert and upright",
            "sitting back on hind legs with head tilted in curiosity",
            "lying on its belly stretched out, relaxed",
            "mid-hop with front paws off the ground, ears swept back",
            "holding a green leaf in both front paws, nibbling",
            "curled up asleep, nose tucked into its tail",
        ],
    },
    "tide": {
        "desc": "an adorable chubby baby jiao-dragon in soft Chinese ink-watercolor style: mint-teal "
                "pearl-like scales, cream white belly and chest, two small golden-amber antlers, a fluffy "
                "flowing teal mane and long curly whiskers, big shiny friendly eyes, rosy cheeks, "
                "short rounded four legs with tiny claws, a fluffy tail tip. NO WINGS at all — no wings, "
                "no fins, just a soft round fluffy body. Gentle cute expression, no teeth, not scary. "
                "EXACTLY the same art style, colors and character as the reference image.",
        "poses": [
            "sitting on its bottom facing the viewer, holding a soft glowing pearl in both front paws",
            "flying joyfully through small clouds, eyes closed in a happy laugh",
            "sitting on a round rock, looking up with a proud smile",
            "splashing happily in shallow water, droplets around",
            "curled up asleep on a soft cloud, eyes closed",
            "hugging a tree branch with tiny claws, smiling at the viewer",
        ],
    },
    "otter": {
        "desc": "an adorable plush baby otter: soft warm caramel-brown velvet fur with a cream muzzle, "
                "cream chest and belly, a round friendly head, tiny rounded ears, big glossy dark eyes, "
                "a short thick fluffy tail, small soft paws and a cute little nose. "
                "Water-loving and cuddly, gentle cute expression, no teeth.",
        "poses": [
            "sitting upright on its bottom facing the viewer, both front paws held together politely",
            "happy squinting smile, tail lifted up, standing on its hind legs briefly",
            "curled up asleep in a soft round ball",
            "sitting and holding a small seashell in both front paws",
            "lying on its belly with its head resting on its front paws",
            "sitting up and waving one front paw in greeting",
        ],
    },
    "stardust": {
        "desc": "a young stardust unicorn with NATURALISTIC horse-like anatomy (not chibi, not plush toy): "
                "four slender legs with small hooves, an elegant arched neck, a long flowing wavy lavender mane "
                "and tail, a spiral golden horn on the forehead, pale lilac-white coat with realistic fine fur "
                "detail and faint starry speckles, gentle almond-shaped eyes, natural animal proportions",
        "poses": [
            "standing square on all four legs, head held high",
            "walking in profile, one front hoof lifted",
            "lowering its head to graze or sniff the ground",
            "lying down with legs folded neatly under the body",
            "rearing back slightly, looking up",
            "lying on its side asleep, mane spread on the ground",
        ],
    },
}


def read_key():
    for line in open(CRED, encoding="utf-8"):
        s = line.strip()
        if s.startswith(KEY_ENV + ":"):
            return s.split(":", 1)[1].strip().strip("\"'")
    raise SystemExit("找不到 %s（在 %s）" % (KEY_ENV, CRED))


def normalize(src_path, dst_path, max_w_ratio=0.72, max_h_ratio=0.88, baseline_ratio=0.97,
              uniform=False):
    """把 3×2 的生成图归一化成 app 需要的 1152×768（每格 384）。

    两个硬约束来自 pet.html：
    - paintSoft() 用「图集真实像素 / 3」算元素尺寸，所以图集必须 1152×768；
    - renderFace() 的脸部裁切框只显示格子顶部 62% 高、宽度按 fw*0.78 取，
      所以主体不能铺满格子：宽度压在 ~72%、高度压在 ~88%，底对齐。
    """
    from PIL import Image
    import numpy as np
    from collections import deque

    CELL = 384
    size = CELL * 3, CELL * 2
    max_w, max_h = CELL * max_w_ratio, CELL * max_h_ratio
    baseline = int(CELL * baseline_ratio)

    def keep_main_only(cell_img):
        """去掉从相邻格漏进来的碎块：只保留占最大连通域 12% 以上的部分。"""
        arr = np.array(cell_img).astype(np.int16)
        mask = arr[:, :, 3] > 16
        h, w = mask.shape
        seen = np.zeros_like(mask, dtype=bool)
        comps = []
        for y in range(h):
            for x in range(w):
                if mask[y, x] and not seen[y, x]:
                    q = deque([(y, x)])
                    seen[y, x] = True
                    pix = []
                    while q:
                        cy, cx = q.popleft()
                        pix.append((cy, cx))
                        for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)):
                            ny, nx = cy + dy, cx + dx
                            if 0 <= ny < h and 0 <= nx < w and mask[ny, nx] and not seen[ny, nx]:
                                seen[ny, nx] = True
                                q.append((ny, nx))
                    comps.append(pix)
        if not comps:
            return cell_img
        biggest = max(len(c) for c in comps)
        keep = np.zeros(mask.shape, dtype=bool)
        for comp in comps:
            if len(comp) >= biggest * 0.12:
                for y, x in comp:
                    keep[y, x] = True
        arr[:, :, 3] = np.where(keep, arr[:, :, 3], 0)
        return Image.fromarray(arr.astype(np.uint8), "RGBA")

    src = Image.open(src_path).convert("RGBA")
    cw, ch = src.width // 3, src.height // 2
    sheet = Image.new("RGBA", size, (0, 0, 0, 0))

    # 先切出六格主体，算各自能放大的倍数；uniform=True 时统一用中位数，
    # 避免「每格各自撑满」导致换姿态时体型忽大忽小（pet.html 按 POSES 切格）。
    cells = []
    for r in range(2):
        for c in range(3):
            cell = keep_main_only(src.crop((c * cw, r * ch, (c + 1) * cw, (r + 1) * ch)))
            a = np.array(cell)[:, :, 3]
            ys, xs = np.where(a > 20)
            if len(xs) == 0:
                cells.append((r, c, None, None))
                continue
            obj = cell.crop((int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1))
            fit = min(max_w / obj.width, max_h / obj.height)
            cells.append((r, c, obj, fit))

    fits = [f for (_r, _c, obj, f) in cells if obj is not None]
    ref = None
    if uniform and fits:
        ref = float(np.median(fits))

    for r, c, obj, fit in cells:
        if obj is None:
            continue
        scale = min(ref, fit) if ref else fit
        obj = obj.resize((max(1, round(obj.width * scale)), max(1, round(obj.height * scale))), Image.LANCZOS)
        sheet.paste(obj, (c * CELL + (CELL - obj.width) // 2, r * CELL + baseline - obj.height), obj)
    sheet.save(dst_path, "WEBP", quality=90, method=6)
    return dst_path


def build_prompt(species, style=None):
    poses = "  ".join("%d) %s;" % (i + 1, p) for i, p in enumerate(species["poses"]))
    return "%s\n\n%s%s\n\n%s" % (species["desc"], LAYOUT, poses, style or STYLE)


def post(payload):
    req = urllib.request.Request(
        BASE + "/images/generations",
        data=json.dumps(payload).encode(),
        headers={"Authorization": "Bearer " + read_key(), "Content-Type": "application/json"},
    )
    with urllib.request.urlopen(req, timeout=300) as r:
        return r.status, json.loads(r.read())


def post_edit(ref_path, prompt, model, size):
    """用参考图走 /images/edits：能直接把画风锚在 cove 那套猫狗上。"""
    boundary = "----dshformboundary7MA4YWxkTrZu0gW"
    parts = []

    def field(name, value):
        parts.append(("--%s\r\nContent-Disposition: form-data; name=\"%s\"\r\n\r\n%s\r\n"
                      % (boundary, name, value)).encode())

    def file_field(name, path):
        fn = os.path.basename(path)
        ext = os.path.splitext(fn)[1].lower()
        ctype = "image/png" if ext == ".png" else ("image/webp" if ext == ".webp" else "image/jpeg")
        head = ("--%s\r\nContent-Disposition: form-data; name=\"%s\"; filename=\"%s\"\r\n"
                "Content-Type: %s\r\n\r\n" % (boundary, name, fn, ctype)).encode()
        parts.append(head + open(path, "rb").read() + b"\r\n")

    field("model", model)
    field("prompt", prompt)
    field("size", size)
    field("n", "1")
    field("background", "transparent")
    file_field("image", ref_path)
    body = b"".join(parts) + ("--%s--\r\n" % boundary).encode()
    req = urllib.request.Request(
        BASE + "/images/edits",
        data=body,
        headers={"Authorization": "Bearer " + read_key(),
                 "Content-Type": "multipart/form-data; boundary=" + boundary},
    )
    with urllib.request.urlopen(req, timeout=300) as r:
        return r.status, json.loads(r.read())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--species", default="forest", choices=sorted(SPECIES.keys()))
    ap.add_argument("--prompt", default=None, help="完全覆盖描述")
    ap.add_argument("--model", default="gpt-image-2")
    ap.add_argument("--size", default="1536x1024")
    ap.add_argument("--out", default=None)
    ap.add_argument("--from", dest="src", default=None,
                    help="跳过生成，直接把这个 3×2 图片归一化成 1152×768 webp")
    ap.add_argument("--uniform", action="store_true",
                    help="六格用统一缩放倍数（取中位数），避免换姿态时体型忽大忽小")
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--style", choices=["realistic", "cute", "balanced"], default="realistic",
                    help="画风：realistic=写实水彩，cute=可爱毛绒（cove 猫狗那种萌感）")
    ap.add_argument("--adult", action="store_true",
                    help="出成年形态：比例更成熟、四肢更长、神态沉稳（用于幼年/成年两套图集）")
    ap.add_argument("--style-ref", default=None,
                    help="参考图路径（如 cat-sprites-light.webp）：走 /images/edits 把画风锚在它上面")
    args = ap.parse_args()

    if args.src:
        dst = os.path.abspath(args.out or os.path.join("docs", "preview", "%s-sprites-light.webp" % args.species))
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        normalize(os.path.abspath(args.src), dst, uniform=args.uniform)
        print(dst)
        print("%d bytes (1152x768)" % os.path.getsize(dst))
        return

    prompt = args.prompt or build_prompt(
        SPECIES[args.species],
        {"cute": STYLE_CUTE, "balanced": STYLE_BALANCED}.get(args.style, STYLE_REALISTIC),
    )
    if args.adult:
        # 成年形态：同一只个体,换成成体比例与神态
        prompt = prompt.replace(
            SPECIES[args.species]["desc"],
            SPECIES[args.species]["desc"]
            + " Now drawn as a FULLY GROWN ADULT of the same individual: longer mature limbs, "
              "slimmer upright body, slightly smaller head relative to the body, fuller grown markings, "
              "calm confident expression instead of baby-faced. Same colors and same defining features.",
            1,
        )
        prompt = prompt.replace("round friendly face, rosy cheeks, big glossy dark eyes",
                                "friendly but mature face, gentle confident eyes", 1)
    out = os.path.abspath(args.out or os.path.join("docs", "preview", "%s-gen.png" % args.species))
    os.makedirs(os.path.dirname(out), exist_ok=True)

    if args.dry_run:
        print(prompt)
        return

    payload = {"model": args.model, "prompt": prompt, "n": 1, "size": args.size}
    variants = [
        {"background": "transparent", "output_format": "png"},
        {},
        {"response_format": "b64_json"},
    ]
    last = None
    if args.style_ref:
        # 参考图画风：编辑接口把上传的图当风格/角色锚点
        edit_prompt = ("Follow the exact illustration style, rendering technique and color grading of the "
                       "reference image. Do not copy its subject or poses; only copy the art style. "
                       "Now draw the following brand-new character sheet on a transparent background:\n\n"
                       + prompt)
        t0 = time.time()
        try:
            status, data = post_edit(os.path.abspath(args.style_ref), edit_prompt, args.model, args.size)
            elapsed = time.time() - t0
            items = data.get("data") or []
            if not items:
                raise SystemExit("edits 返回没有 data: " + json.dumps(data)[:300])
            return save_result(items[0], out, elapsed, args.model, args.size, data)
        except urllib.error.HTTPError as e:
            msg = e.read().decode("utf-8", "replace")
            print("edits 不可用（HTTP %s %s），回退到纯文本生成" % (e.code, msg[:160]))
    for extra in variants:
        body = dict(payload)
        body.update(extra)
        t0 = time.time()
        try:
            status, data = post(body)
            break
        except urllib.error.HTTPError as e:
            msg = e.read().decode("utf-8", "replace")
            last = "HTTP %s %s" % (e.code, msg[:300])
            continue
    else:
        raise SystemExit("生成失败：%s" % last)

    elapsed = time.time() - t0
    items = data.get("data") or []
    if not items:
        raise SystemExit("返回没有 data: " + json.dumps(data)[:400])
    save_result(items[0], out, elapsed, args.model, args.size, data)


def save_result(it, out, elapsed, model, size, data):
    if it.get("b64_json"):
        blob = base64.b64decode(it["b64_json"])
        with open(out, "wb") as f:
            f.write(blob)
        saved = len(blob)
    elif it.get("url"):
        with urllib.request.urlopen(it["url"], timeout=120) as r:
            blob = r.read()
        with open(out, "wb") as f:
            f.write(blob)
        saved = len(blob)
    else:
        raise SystemExit("未知返回字段: %s" % list(it.keys()))
    print(out)
    print("%d bytes, %.1fs, model=%s, size=%s" % (saved, elapsed, model, size))
    if data.get("usage"):
        print("usage:", json.dumps(data["usage"], ensure_ascii=False))


if __name__ == "__main__":
    main()
