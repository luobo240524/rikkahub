#!/usr/bin/env node
/**
 * 「你的世界」花园写实花图:调 OpenAI 兼容生图接口 + 归一化(本机无 Python,用 Node 内置 fetch + sharp)。
 *
 * 运行(仓库根目录;本机 node 走 ZCode 的 Electron-as-node):
 *   ELECTRON_RUN_AS_NODE=1 "D:/zcode/ZCode.exe" tools/gen_flower_art.mjs brick --style watercolor --species tul --out <目录>
 *   ELECTRON_RUN_AS_NODE=1 "D:/zcode/ZCode.exe" tools/gen_flower_art.mjs trim --src x.png --out x.webp [--height 420]
 *
 * - 接口/模型/key 与 tools/gen_pet_art.py 同一套(beizhi.dedyn.io · gpt-image-2 · ~/.dsh/.credentials.yaml 的
 *   AD_CD_API_KEY),用户 2026-12-05 授权复用于花园花图。
 * - 先请求透明底 PNG;接口不认参数时自动退回普通 PNG,再按边角背景色洪泛抠底。
 * - 只负责出图与归一化,不写 app/src/main/assets;确认后再接入。
 * - sharp 默认取 ZCode 安装包内的那份(SHARP_MODULE 可覆盖),不往仓库装依赖。
 */
import { createRequire } from 'node:module';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

const require = createRequire(import.meta.url);
const SHARP_MODULE = process.env.SHARP_MODULE || 'D:/zcode/resources/app.asar/node_modules/sharp';
const sharp = require(SHARP_MODULE);

const BASE = process.env.FLOWER_IMG_BASE || 'https://beizhi.dedyn.io/v1';
const MODEL = process.env.FLOWER_IMG_MODEL || 'gpt-image-2';
const CRED = path.join(os.homedir(), '.dsh', '.credentials.yaml');
const KEY_ENV = 'AD_CD_API_KEY';

/** 画风:写实水彩植物图鉴 / 照片级实拍抠图(风格砖二选一后,其余图统一用选中的) */
const STYLES = {
  watercolor: (
    'Painterly realistic watercolor and gouache botanical illustration for a cozy mobile app, in the manner of a ' +
    'high-quality traditional children\'s book plate crossed with a vintage botanical plate. KEY: naturalistic, ' +
    'true-to-life plant anatomy and realistic soft texture (visible petal veins, fine leaf detail, subtle color ' +
    'gradients), refined brushwork, muted natural palette, soft diffused daylight, gentle ambient shading. ' +
    'NOT cartoon, NOT chibi, NOT flat vector, NOT sticker art, no thick outlines, no cel shading, no oversaturated colors.'
  ),
  photo: (
    'Photorealistic studio photograph of a real plant, cut out as a clean PNG asset: crisp natural edges, ' +
    'true-to-life colors and textures (fine petal veins, realistic leaf surface), soft natural daylight, ' +
    'high detail, sharp focus. Not an illustration, not painted, not 3D render.'
  ),
};

/** 物种:成株形态的植物学描述(种/叶/花)。盛放=一丛多花(用户 2026-12-05:单朵太寡淡),不是单枝单花 */
const SPECIES = {
  tul: { name: 'tulip', desc: 'a small clump of tulips (Tulipa): four upright green stems rising from the same base, with long broad lance-shaped green leaves, each stem topped by one cup-shaped flower with six petals in soft pink with slightly lighter petal edges, the four flowers at slightly different heights' },
  ros: { name: 'rose', desc: 'a rose bush sprig (Rosa): several upright slightly woody green stems rising from the same base, with pinnate leaves of oval dark-green leaflets with serrated edges and a few small thorns, bearing three full layered roses of deep pink-red petals' },
  dai: { name: 'daisy', desc: 'a clump of daisies (Bellis perennis): several slender green stems rising from the same base with small spoon-shaped green leaves, each stem bearing one flower with a flat bright yellow center surrounded by many slender white petals, five flowers at slightly different heights' },
  sun: { name: 'sunflower', desc: 'a sunflower plant (Helianthus annuus) with three thick sturdy green stems rising from the same base, large heart-shaped rough green leaves, and three large flower heads, each with a dark brown center disc surrounded by a ring of bright golden-yellow petals' },
  lav: { name: 'lavender', desc: 'a lavender plant (Lavandula): a dense bushy clump of many thin upright grey-green stems with narrow linear leaves, each stem topped with a dense slender spike of many small purple-violet flowers' },
  bell: { name: 'bellflower', desc: 'a bellflower plant (Campanula): a clump of slender green stems with small leaves, each stem nodding under two or three hanging bell-shaped flowers in soft blue-violet' },
  mint: { name: 'mint', desc: 'a mint plant (Mentha x piperita): upright square green stems with pairs of oval, deeply veined, serrated bright-green leaves; near the top of each stem the flowers form several small loose whorls of tiny pale-lilac flowers spaced along the stem (an interrupted spike), each individual flower only a few millimetres across; the flower clusters are light and airy, never large dense oval spikes' },
  suc: { name: 'succulent', desc: 'one Echeveria succulent: a compact rosette of thick fleshy spoon-shaped blue-green leaves with a powdery bloom; from the side of the rosette rise two or three long slender arching flower stalks (thin, wiry, reddish-green), each carrying a loose one-sided row of small urn-shaped pink-and-orange flowers with pale yellow openings, spaced along the upper half of the stalk, with tiny pointed bracts at each joint; the individual flowers are small and delicate, never large trumpet-shaped blooms' },
};

function readKey() {
  const text = fs.readFileSync(CRED, 'utf8');
  for (const line of text.split(/\r?\n/)) {
    const m = line.match(/^\s*AD_CD_API_KEY:\s*(.+?)\s*$/);
    if (m) return m[1].replace(/^["']|["']$/g, '');
  }
  throw new Error('找不到 ' + KEY_ENV + '(在 ' + CRED + ')');
}

async function generate(prompt, size) {
  const payload = { model: MODEL, prompt, n: 1, size };
  const variants = [
    { background: 'transparent', output_format: 'png' },
    {},
    { response_format: 'b64_json' },
  ];
  let last = '';
  for (const extra of variants) {
    const body = { ...payload, ...extra };
    const t0 = Date.now();
    let res;
    try {
      res = await fetch(BASE + '/images/generations', {
        method: 'POST',
        headers: { Authorization: 'Bearer ' + readKey(), 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
        signal: AbortSignal.timeout(300_000),
      });
    } catch (e) {
      last = e.name + ': ' + e.message;
      continue;
    }
    if (!res.ok) {
      last = 'HTTP ' + res.status + ' ' + (await res.text()).slice(0, 300);
      continue;
    }
    return extract(await res.json(), t0, JSON.stringify(extra));
  }
  throw new Error('生成失败:' + last);
}

/** 带参考图出图(/images/edits):把画风锚在已选定的风格砖上 */
async function editImage(refBuf, prompt, size) {
  const form = new FormData();
  form.append('model', MODEL);
  form.append('prompt', prompt);
  form.append('size', size);
  form.append('n', '1');
  form.append('background', 'transparent');
  form.append('output_format', 'png');
  form.append('image', new Blob([refBuf], { type: 'image/png' }), 'ref.png');
  const t0 = Date.now();
  const res = await fetch(BASE + '/images/edits', {
    method: 'POST',
    headers: { Authorization: 'Bearer ' + readKey() },
    body: form,
    signal: AbortSignal.timeout(300_000),
  });
  if (!res.ok) throw new Error('HTTP ' + res.status + ' ' + (await res.text()).slice(0, 300));
  return extract(await res.json(), t0, 'edits');
}

async function extract(data, t0, variant) {
  const item = (data.data || [])[0];
  let buf;
  if (item && item.b64_json) buf = Buffer.from(item.b64_json, 'base64');
  else if (item && item.url) buf = Buffer.from(await (await fetch(item.url)).arrayBuffer());
  else throw new Error('返回没有图: ' + JSON.stringify(data).slice(0, 300));
  const meta = await sharp(buf).metadata();
  return { buf, secs: (Date.now() - t0) / 1000, variant, usage: data.usage, width: meta.width, height: meta.height, hasAlpha: meta.hasAlpha };
}

/**
 * 抠底兜底:只在接口给了"纯色/双色中性灰背景"时用。⚠️ 白花瓣(雏菊)和浅灰棋盘格靠颜色分不开,
 * 会把花瓣一起抠掉——所以生长图默认走 /images/generations 拿真透明底,这里只处理"模型画了假透明"的救场。
 * 从四边采样聚背景色板 → 取最暗一格的亮度为界:中性(chroma≤12)且不比它更暗、并与边缘连通的像素算背景。
 */
async function cutBackground(srcBuf) {
  const { data, info } = await sharp(srcBuf).removeAlpha().raw().toBuffer({ resolveWithObject: true });
  const w = info.width, h = info.height;
  const px = (x, y) => (y * w + x) * 3;
  const luma = (i) => 0.2126 * data[i] + 0.7152 * data[i + 1] + 0.0722 * data[i + 2];
  const chroma = (i) => Math.max(
    Math.abs(data[i] - data[i + 1]), Math.abs(data[i + 1] - data[i + 2]), Math.abs(data[i] - data[i + 2]));

  // 边带采样 → 量化分箱 → 占比 ≥3% 的箱当作背景色
  const STRIP = Math.max(6, Math.round(Math.min(w, h) * 0.012));
  const bins = new Map();
  const take = (x, y) => {
    const i = px(x, y);
    if (chroma(i) > 12) return; // 边带上带颜色的(画到了边上)不算背景
    const key = Math.round(luma(i) / 6) * 6;
    bins.set(key, (bins.get(key) || 0) + 1);
  };
  for (let y = 0; y < h; y += 2) for (let x = 0; x < w; x += 2) {
    if (x < STRIP || x >= w - STRIP || y < STRIP || y >= h - STRIP) take(x, y);
  }
  let total = 0;
  for (const n of bins.values()) total += n;
  const bgLumas = [...bins.entries()].filter(([, n]) => n >= total * 0.03).map(([l]) => l).sort((a, b) => a - b);
  if (!bgLumas.length) throw new Error('边带上找不到中性背景色');
  const minLum = bgLumas[0] - 8;
  const isBg = (i) => chroma(i) <= 12 && luma(i) >= minLum;

  // 从边缘洪泛:只有与边缘连通的背景色像素才去掉(植物内部的白色高光是 enclosed 的,不会被动到)
  const state = new Uint8Array(w * h); // 1=背景 2=紧贴背景的第一圈
  const queue = new Int32Array(w * h);
  let qh = 0, qt = 0;
  const push = (p) => {
    if (state[p]) return;
    if (isBg(p * 3)) { state[p] = 1; queue[qt++] = p; }
  };
  for (let x = 0; x < w; x++) { push(x); push((h - 1) * w + x); }
  for (let y = 0; y < h; y++) { push(y * w); push(y * w + w - 1); }
  while (qh < qt) {
    const p = queue[qh++];
    const x = p % w, y = (p / w) | 0;
    if (x > 0) push(p - 1);
    if (x < w - 1) push(p + 1);
    if (y > 0) push(p - w);
    if (y < h - 1) push(p + w);
  }
  const out = Buffer.alloc(w * h * 4);
  for (let p = 0; p < w * h; p++) {
    const s = p * 3, o = p * 4;
    out[o] = data[s]; out[o + 1] = data[s + 1]; out[o + 2] = data[s + 2];
    out[o + 3] = state[p] === 1 ? 0 : 255;
  }
  // 紧贴背景的一圈给半透明,免得留一圈背景色硬边
  for (let y = 1; y < h - 1; y++) for (let x = 1; x < w - 1; x++) {
    const p = y * w + x;
    if (state[p]) continue;
    if (state[p - 1] === 1 || state[p + 1] === 1 || state[p - w] === 1 || state[p + w] === 1) out[p * 4 + 3] = 150;
  }
  return sharp(out, { raw: { width: w, height: h, channels: 4 } }).png().toBuffer();
}

/** 归一化:需要时抠底 → 裁掉透明边 → 按高度缩放 → webp */
async function normalize(srcBuf, outPath, { maxHeight = 420, quality = 88 } = {}) {
  let buf = srcBuf;
  let cut = false;
  const st = await sharp(buf).stats();
  if (st.channels.length < 4 || st.channels[3].min >= 250) {
    buf = await cutBackground(buf);
    cut = true;
  }
  const trimmed = await sharp(buf).ensureAlpha().trim().toBuffer({ resolveWithObject: true });
  const tw = trimmed.info.width, th = trimmed.info.height;
  const out = await sharp(trimmed.data)
    .resize({ height: maxHeight, withoutEnlargement: true })
    .webp({ quality, alphaQuality: 92, effort: 6 })
    .toBuffer({ resolveWithObject: true });
  fs.mkdirSync(path.dirname(outPath), { recursive: true });
  fs.writeFileSync(outPath, out.data);
  return { cut, trimmed: [tw, th], size: [out.info.width, out.info.height], bytes: out.data.length };
}

function bloomPrompt(styleKey, sp) {
  const s = SPECIES[sp];
  if (!s) throw new Error('未知物种:' + sp);
  return STYLES[styleKey] +
    '\n\nSUBJECT: ' + s.desc + '.\n\n' +
    'COMPOSITION: one single whole plant, fully visible, upright, centered; the base of the stem at the bottom center; ' +
    'the plant fills about 85% of the image height. No pot, no soil, no ground, no cast shadow, no frame, no text, no labels. ' +
    'Plain fully transparent background.';
}

/** 种子/球根长什么样(第 1 格) */
const SEEDS = {
  tul: 'a small brown tulip bulb',
  ros: 'a few tiny rose seeds from a rose hip',
  dai: 'a few small elongated daisy seeds',
  sun: 'one black-and-white striped sunflower seed',
  lav: 'a few tiny dark lavender seeds',
  bell: 'a few tiny oval bellflower seeds',
  mint: 'a few tiny round mint nutlets',
  suc: 'a few tiny dust-like succulent seeds',
};

/** 物种专属的阶段描述;没写的用通用描述。键 = 格子序号(见 sheetPrompt) */
const STAGE_HINTS = {
  // 多肉:现实中靠叶插繁殖,"种子"格画一片待叶插的肥叶;模型爱给莲座垫土台,必须点名禁止
  suc: {
    1: 'one single detached plump fleshy leaf lying alone (succulents are propagated from a single leaf)',
    2: 'a tiny new baby rosette with two or three small fleshy leaves growing from the base of one detached leaf',
    3: 'a small young rosette of a few short fleshy leaves',
    4: 'a larger mature rosette of fleshy leaves, no flower stalk',
    5: 'the mature rosette with several thin flower stalks rising from the centre, each carrying closed buds',
    6: 'the mature rosette with several flower stalks, each bearing a cluster of open small bell-shaped blooms — a generous crown of many blooms',
    7: 'the rosette after flowering: the flower stalks dried and brown with shrivelled spent flowers, the lowest leaves dried and papery',
    8: 'ONE single open flower only, seen from the front, centred, filling the cell',
  },
  // 薰衣草的"花头"是穗状花序,不点名会画成五瓣紫花
  lav: {
    8: 'a close-up of ONE lavender flower spike, seen from the front and centred: many tiny purple-violet flowers crowded along one slender upright spike',
  },
};

/** 物种专属的补充约束(接在 LAYOUT 后面) */
const EXTRA_RULES = {
  suc: ' IMPORTANT: every rosette floats alone — absolutely NO ground, NO soil, NO sand, NO gravel, NO pedestal and NO ' +
    'shadow under or around it; the outermost leaves simply end in mid-air. Keep each rosette small enough to sit ' +
    'well inside its own cell with wide empty margins.',
};

const STAGE_KEYS = ['seed', 'sprout', 'seedling', 'young', 'bud', 'bloom', 'wilt', 'head'];

/**
 * 一张 4×2 生长图:种子/发芽/幼苗/抽枝/打苞/盛放/凋谢/花头特写。
 * 默认走 /images/generations(给真透明底;风格靠 STYLES 文字兜住,和风格砖同一段文字)。
 * --mode edit 才带参考图:/images/edits 这边不认 background=transparent,模型会画假棋盘格,白花瓣没法抠。
 */
function sheetPrompt(sp, useRef = false) {
  const s = SPECIES[sp];
  if (!s) throw new Error('未知物种:' + sp);
  const hints = STAGE_HINTS[sp] || {};
  const stage = (n, fallback) => hints[n] || fallback;
  const items = [
    '1. seed — ' + stage(1, (SEEDS[sp] || 'the seed of this plant') + ', lying alone') + '.',
    '2. sprout — ' + stage(2, 'a tiny sprout with two small first leaves just emerging') + '.',
    '3. seedling — ' + stage(3, 'a young small plant with a few leaves, no flower') + '.',
    '4. young plant — ' + stage(4, 'a taller leafy plant with several stems and many leaves, no bud yet') + '.',
    '5. bud — ' + stage(5, 'the plant carrying several closed, unopened flower buds on its stems') + '.',
    '6. full bloom — ' + stage(6, 'the mature plant in full flower: a generous cluster of many open blooms') + '.',
    '7. wilted — ' + stage(7, 'the mature plant after flowering: the flowers drooping, a few petals fallen, leaves yellowing') + '.',
    '8. close-up — ' + stage(8, 'ONE single open flower only, seen from the front, centred, filling the cell (this one is for an icon)') + '.',
  ];
  return (useRef
    ? 'Use the attached image ONLY as a STYLE reference (brushwork, palette, watercolor rendering). ' +
      'Do NOT draw the plant from the attached image; draw the new plant described below.\n\n'
    : '') +
    STYLES.watercolor + '\n\n' +
    'SUBJECT: one single plant (one root clump): ' + s.desc + '.\n\n' +
    'LAYOUT: EIGHT separate drawings of this same plant at different ages, arranged in a strict 4-column by 2-row grid ' +
    '(four drawings per row, two rows). Each drawing sits fully inside its own equal-sized invisible cell, centred, with ' +
    'clear empty space around it; drawings never touch or overlap each other and are never cropped by the image edge. ' +
    'HEADROOM IS CRITICAL: inside every cell leave at least 10% of the cell height as empty space above the tallest ' +
    'point of the drawing (at least 8% above the tallest flower tip in the bud and full-bloom cells), and at least 6% ' +
    'empty on the left and right; no stem, leaf, petal, flower or root may cross or touch a cell boundary. ' +
    'In every cell the plant stands upright with the base of its stem on the same ground line inside the cell, drawn at ' +
    'the scale a real plant of this species would have at that age. IMPORTANT: the bud and full-bloom drawings ' +
    'show a LUSH CLUSTER of many blooms together on several stems — never a single lonely flower; only the close-up ' +
    'is a single flower. Reading order, left to right, top row then bottom row:\n' +
    items.join('\n') + '\n\n' +
    (EXTRA_RULES[sp] ? EXTRA_RULES[sp] + '\n\n' : '') +
    'Plain fully transparent background. No pot, no soil, no ground line, no shadows, no grid lines, no frames, ' +
    'no text, no labels, no numbers.';
}

// 归一化画布:整株 280×340、底边基线;盛放株目标高 300,其余各段与盛放株同一缩放(保持相对大小)
const CANVAS_W = 280, CANVAS_H = 340, BASELINE = 332, BLOOM_H = 300;

/**
 * 整张图打连通域标签。切格时按「整株」取像素,而不是按格子硬裁:
 * 模型常把花穗画出格子上边界,硬裁会切平花头;按连通域可以把溢出到邻格的那截收回来,
 * 同时用「bbox 中心落在本格内 80%」+「格内像素 ≥ 最大连通域 25%」两条规则排除邻格探进来的碎片。
 */
function labelComponents(data, W, H) {
  const n = W * H;
  const mask = new Uint8Array(n);
  for (let p = 0; p < n; p++) mask[p] = data[p * 4 + 3] > 16 ? 1 : 0;
  const seen = new Uint8Array(n);
  const comps = [];
  const stack = [];
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const p = y * W + x;
    if (!mask[p] || seen[p]) continue;
    let minx = x, maxx = x, miny = y, maxy = y, count = 0;
    const pixels = [];
    stack.length = 0; stack.push(p); seen[p] = 1;
    while (stack.length) {
      const q = stack.pop(); const qx = q % W, qy = (q / W) | 0;
      count++; pixels.push(q);
      if (qx < minx) minx = qx; if (qx > maxx) maxx = qx;
      if (qy < miny) miny = qy; if (qy > maxy) maxy = qy;
      if (qx > 0 && mask[q - 1] && !seen[q - 1]) { seen[q - 1] = 1; stack.push(q - 1); }
      if (qx < W - 1 && mask[q + 1] && !seen[q + 1]) { seen[q + 1] = 1; stack.push(q + 1); }
      if (qy > 0 && mask[q - W] && !seen[q - W]) { seen[q - W] = 1; stack.push(q - W); }
      if (qy < H - 1 && mask[q + W] && !seen[q + W]) { seen[q + W] = 1; stack.push(q + W); }
    }
    comps.push({ minx, maxx, miny, maxy, count, pixels });
  }
  return comps;
}

const WEBP = { quality: 84, alphaQuality: 90, effort: 6 };

/**
 * 边缘去污:接口出的透明 PNG 在半透明/全透明像素里带着脏 RGB(放大看是红绿黄边),
 * 缩放时会晕出来。把 a<200 的像素颜色换成相邻不透明像素的颜色,向外传 3 圈。
 */
function decontaminate(data, w, h, passes = 3) {
  const DIRS = [[1, 0], [-1, 0], [0, 1], [0, -1], [1, 1], [-1, 1], [1, -1], [-1, -1]];
  for (let pass = 0; pass < passes; pass++) {
    const src = Buffer.from(data);
    for (let y = 1; y < h - 1; y++) for (let x = 1; x < w - 1; x++) {
      const p = y * w + x;
      if (src[p * 4 + 3] >= 200) continue;
      for (const [dx, dy] of DIRS) {
        const q = (y + dy) * w + (x + dx);
        if (src[q * 4 + 3] >= 200) {
          data[p * 4] = src[q * 4];
          data[p * 4 + 1] = src[q * 4 + 1];
          data[p * 4 + 2] = src[q * 4 + 2];
          break;
        }
      }
    }
  }
}

/** 把 4×2 生长图切成 8 张 webp:<sp>-<stage>.webp,并出一张 review-<sp>.png 供人工过目 */
async function sliceSheet(srcPath, outDir, sp) {
  let src = fs.readFileSync(srcPath);
  const meta = await sharp(src).metadata();
  let cut = false;
  if (!meta.hasAlpha) { src = await cutBackground(src); cut = true; }
  const { data, info } = await sharp(src).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  decontaminate(data, info.width, info.height);
  const W = info.width, H = info.height, cw = Math.floor(W / 4), ch = Math.floor(H / 2);
  const comps = labelComponents(data, W, H);
  const objs = [];
  for (let r = 0; r < 2; r++) for (let c = 0; c < 4; c++) {
    const L = c * cw, R = (c + 1) * cw - 1, T = r * ch, B = (r + 1) * ch - 1;
    const cl = L + cw * 0.1, cr = R - cw * 0.1, ct = T + ch * 0.1, cb = B - ch * 0.1;
    const counts = [];
    for (const comp of comps) {
      // bbox 中心在本格内 80% 区域,才算这格的主体(排除邻格探进来的碎片)
      const cx = (comp.minx + comp.maxx) / 2, cy = (comp.miny + comp.maxy) / 2;
      if (cx < cl || cx > cr || cy < ct || cy > cb) continue;
      let n = 0;
      for (const p of comp.pixels) {
        const x = p % W, y = (p / W) | 0;
        if (x >= L && x <= R && y >= T && y <= B) n++;
      }
      counts.push({ comp, n });
    }
    if (!counts.length) { objs.push(null); continue; }
    let biggest = 0;
    for (const it of counts) biggest = Math.max(biggest, it.n);
    const keep = counts.filter((it) => it.n >= biggest * 0.25).map((it) => it.comp);
    let x0 = W, y0 = H, x1 = -1, y1 = -1;
    for (const comp of keep) {
      if (comp.minx < x0) x0 = comp.minx; if (comp.maxx > x1) x1 = comp.maxx;
      if (comp.miny < y0) y0 = comp.miny; if (comp.maxy > y1) y1 = comp.maxy;
    }
    const bw = x1 - x0 + 1, bh = y1 - y0 + 1;
    const buf = Buffer.alloc(bw * bh * 4);
    for (const comp of keep) {
      for (const p of comp.pixels) {
        const x = p % W, y = (p / W) | 0;
        const o = ((y - y0) * bw + (x - x0)) * 4;
        buf[o] = data[p * 4]; buf[o + 1] = data[p * 4 + 1]; buf[o + 2] = data[p * 4 + 2]; buf[o + 3] = data[p * 4 + 3];
      }
    }
    objs.push({ buf, width: bw, height: bh });
  }
  const report = objs.map((o) => (o ? `${o.width}x${o.height}` : 'EMPTY'));
  const bloom = objs[5];
  if (!bloom) throw new Error('盛放格是空的:' + srcPath);
  const scale = Math.min(BLOOM_H / bloom.height, 240 / bloom.width, 2);
  fs.mkdirSync(outDir, { recursive: true });
  for (let i = 0; i < 7; i++) {
    const o = objs[i];
    if (!o) continue;
    const s = Math.min(scale, (CANVAS_W - 12) / o.width, (BASELINE - 6) / o.height);
    const ow = Math.max(1, Math.round(o.width * s)), oh = Math.max(1, Math.round(o.height * s));
    const obj = await sharp(o.buf, { raw: { width: o.width, height: o.height, channels: 4 } })
      .resize(ow, oh, { kernel: 'lanczos3' }).png().toBuffer();
    await sharp({ create: { width: CANVAS_W, height: CANVAS_H, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } } })
      .composite([{ input: obj, left: Math.round((CANVAS_W - ow) / 2), top: BASELINE - oh }])
      .webp(WEBP).toFile(path.join(outDir, `${sp}-${STAGE_KEYS[i]}.webp`));
  }
  const head = objs[7];
  if (head) {
    const hb = await sharp(head.buf, { raw: { width: head.width, height: head.height, channels: 4 } })
      .resize(188, 188, { fit: 'inside', kernel: 'lanczos3' }).png().toBuffer({ resolveWithObject: true });
    await sharp({ create: { width: 200, height: 200, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } } })
      .composite([{ input: hb.data, left: Math.round((200 - hb.info.width) / 2), top: Math.round((200 - hb.info.height) / 2) }])
      .webp(WEBP).toFile(path.join(outDir, `${sp}-head.webp`));
  }
  await reviewStrip(outDir, sp);
  return { cut, report, scale: Math.round(scale * 100) / 100 };
}

async function reviewStrip(outDir, sp) {
  const cellW = 140, cellH = 190;
  const comps = [];
  for (let i = 0; i < 8; i++) {
    const f = path.join(outDir, `${sp}-${STAGE_KEYS[i]}.webp`);
    if (!fs.existsSync(f)) continue;
    const box = i === 7 ? [130, 130] : [116, 141];
    const buf = await sharp(f).resize({ width: box[0], height: box[1], fit: 'inside' }).png().toBuffer({ resolveWithObject: true });
    comps.push({ input: buf.data, left: i * cellW + Math.round((cellW - buf.info.width) / 2), top: cellH - 34 - buf.info.height });
    try {
      const label = Buffer.from(
        `<svg xmlns="http://www.w3.org/2000/svg" width="120" height="20">` +
        `<text x="60" y="14" font-size="13" font-family="Arial" fill="#3E4E6E" text-anchor="middle">${i + 1}. ${STAGE_KEYS[i]}</text></svg>`);
      comps.push({ input: label, left: i * cellW + 10, top: cellH - 24 });
    } catch { /* 字体不可用就没有标签 */ }
  }
  await sharp({ create: { width: cellW * 8, height: cellH, channels: 3, background: '#EDF2FA' } })
    .composite(comps).png().toFile(path.join(outDir, `review-${sp}.png`));
}

async function main() {
  const [cmd, ...rest] = process.argv.slice(2);
  const args = {};
  for (let i = 0; i < rest.length; i++) {
    const k = rest[i].replace(/^--/, '');
    const v = rest[i + 1];
    // 布尔开关(如 --dry-run)后面没有值;下一个 token 是别的开关时不能吞成自己的值
    if (v === undefined || v.startsWith('--')) { args[k] = true; continue; }
    args[k] = v;
    i++;
  }
  if (cmd === 'brick') {
    const style = args.style || 'watercolor';
    const sp = args.species || 'tul';
    const out = path.resolve(args.out || '.zcode/v2/visualizations/your-world/gen/bricks');
    const size = args.size || '1024x1024';
    const prompt = args.prompt || bloomPrompt(style, sp);
    if (args['dry-run']) { console.log(prompt); return; }
    const r = await generate(prompt, size);
    const raw = path.join(out, `raw-${style}-${sp}.png`);
    fs.mkdirSync(out, { recursive: true });
    fs.writeFileSync(raw, r.buf);
    const file = path.join(out, `${style}-${sp}.webp`);
    const nz = await normalize(r.buf, file, { maxHeight: Number(args.height || 420) });
    console.log(JSON.stringify({ file, raw, secs: r.secs, variant: r.variant, rawSize: [r.width, r.height], hasAlpha: r.hasAlpha, keyOut: nz.cut, trimmed: nz.trimmed, out: nz.size, bytes: nz.bytes, usage: r.usage }));
    return;
  }
  if (cmd === 'sheet') {
    const sp = args.species;
    if (!SPECIES[sp]) throw new Error('未知物种:' + sp);
    const out = path.resolve(args.out || '.zcode/v2/visualizations/your-world/gen/sheets');
    const refPath = path.resolve(args.ref || '.zcode/v2/visualizations/your-world/gen/bricks/raw-watercolor-tul.png');
    const useRef = args.mode === 'edit';
    const prompt = sheetPrompt(sp, useRef);
    if (args['dry-run']) { console.log(prompt); return; }
    const r = useRef
      ? await editImage(fs.readFileSync(refPath), prompt, args.size || '1536x1024')
      : await generate(prompt, args.size || '1536x1024');
    fs.mkdirSync(out, { recursive: true });
    const raw = path.join(out, `raw-${sp}.png`);
    fs.writeFileSync(raw, r.buf);
    console.log(JSON.stringify({ raw, secs: r.secs, rawSize: [r.width, r.height], hasAlpha: r.hasAlpha, usage: r.usage }));
    return;
  }
  if (cmd === 'review') {
    await reviewStrip(path.resolve(args.out), args.species);
    console.log(JSON.stringify({ review: path.resolve(args.out, `review-${args.species}.png`) }));
    return;
  }
  if (cmd === 'slice') {
    const r = await sliceSheet(path.resolve(args.src), path.resolve(args.out), args.species);
    console.log(JSON.stringify({ species: args.species, cells: r.report, scale: r.scale }));
    return;
  }
  if (cmd === 'trim') {
    const nz = await normalize(fs.readFileSync(args.src), path.resolve(args.out), { maxHeight: Number(args.height || 420) });
    console.log(JSON.stringify({ file: path.resolve(args.out), keyOut: nz.cut, trimmed: nz.trimmed, out: nz.size, bytes: nz.bytes }));
    return;
  }
  console.log('用法: brick  --style watercolor|photo --species <key> --out <目录> [--size 1024x1024] [--dry-run]\n' +
    '      sheet  --species <key> --out <目录> [--ref <画风参考png>] [--size 1536x1024] [--dry-run]   4×2 生长图\n' +
    '      slice  --src <生长图png> --out <目录> --species <key>   切成 8 张 webp + review 图\n' +
    '      review --out <目录> --species <key>                    只重出 review 图(手工拼格后用)\n' +
    '      trim   --src <png> --out <webp> [--height 420]');
}

main().catch((e) => { console.error('ERR:', e.message); process.exit(1); });
