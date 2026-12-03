/* 内心世界运行时:页面数据经 window.AndroidInner.getState(page) 拉真实引擎快照;
 * 浏览器直开(设计模式/迭代)无桥时自动退回 mock,同一份文件两处都能跑。
 * 主题由桥下发(discoverTheme label,与 iw.css 的八套 --bg/--paper 变量键一致)。
 * 页面跳转 AndroidInner.nav() 走原生 loadUrl;返回 AndroidInner.back() 走 WebView 历史。 */
(function () {
  const IW = (window.IW = {});

  /* ===== 八套主题(与 iw.css 变量键一致;由桥下发的 label 选择) ===== */
  const THEMES = {
    '基线 · 亮': { bg:'#FCF9FF', grad:'none', paper:'#F3EEF6', well:'#EAE4F0', well2:'#E7E0EE', kbtray:'#DDD5E6',
      ink:'#1C1B1F', ink2:'#49454F', ink3:'#6E6A75', ink4:'#A39EB0', accent:'#4B5AC0', accentInk:'#37459B',
      onAccent:'#FFFFFF', sh:'96,90,120', hi:'255,255,255', dots:0, stars:0, wash:0 },
    '基线 · 暗': { bg:'#131318', grad:'none', paper:'#1E1E24', well:'#17171C', well2:'#26262E', kbtray:'#101014',
      ink:'#E6E1E9', ink2:'#C9C5D1', ink3:'#9A96A6', ink4:'#5E5B6A', accent:'#BDC3FF', accentInk:'#CDCFFF',
      onAccent:'#131318', sh:'0,0,0', hi:'82,84,108', dots:0, stars:0, wash:0 },
    '手账贴纸': { bg:'#FBF6EC', grad:'none', paper:'#FFFDF6', well:'#F0E7D3', well2:'#EFE6D2', kbtray:'#E0D4BC',
      ink:'#57503F', ink2:'#6E6552', ink3:'#8C8270', ink4:'#B8AE99', accent:'#B0793B', accentInk:'#8C5E27',
      onAccent:'#FFFDF6', sh:'150,125,85', hi:'255,255,252', dots:1, stars:0, wash:0 },
    '绿色小清新': { bg:'#F2F7E8', grad:'linear-gradient(180deg,#DFEDD3,#F2F7E8 55%,#F6F9EC)', paper:'#FDF9F0',
      well:'#E7EFD8', well2:'#E2EBD2', kbtray:'#D2DEC0', ink:'#4A5240', ink2:'#5D6652', ink3:'#7E8870', ink4:'#A8B298',
      accent:'#5B8C4A', accentInk:'#3F6B33', onAccent:'#FDF9F0', sh:'105,125,85', hi:'255,255,250', dots:0, stars:0, wash:1 },
    '蓝色磨砂': { bg:'#E9F1F8', grad:'linear-gradient(180deg,#D7E5F2,#E9F1F8 55%,#DFEAF4)', paper:'#F7FBFE',
      well:'#E2EBF3', well2:'#DDE7F0', kbtray:'#CCDAE6', ink:'#3E4A56', ink2:'#52606D', ink3:'#71818F', ink4:'#9FB0BF',
      accent:'#5B7A99', accentInk:'#3F5D7C', onAccent:'#F7FBFE', sh:'95,115,135', hi:'255,255,255', dots:0, stars:0, wash:1 },
    '杂志编辑': { bg:'#FAF8F4', grad:'none', paper:'#FFFFFF', well:'#F0EBE0', well2:'#EDE7DB', kbtray:'#DFD8C9',
      ink:'#2B2721', ink2:'#4A443A', ink3:'#6E6759', ink4:'#A39B8B', accent:'#C74A2E', accentInk:'#A33C24',
      onAccent:'#FFFFFF', sh:'120,110,95', hi:'255,255,252', dots:0, stars:0, wash:0 },
    '星空梦夜': { bg:'#171C3E', grad:'linear-gradient(180deg,#171C3E,#2A2550 60%,#3A2E5C)', paper:'#272B4E',
      well:'#1E2242', well2:'#2C3055', kbtray:'#161A38', ink:'#E3DEF6', ink2:'#C5BFE4', ink3:'#8F89B8', ink4:'#5C5880',
      accent:'#C9BFFF', accentInk:'#D6CFFF', onAccent:'#171C3E', sh:'5,8,25', hi:'88,94,150', dots:0, stars:1, wash:0 },
    '粉嫩少女': { bg:'#FDF0F4', grad:'linear-gradient(180deg,#FBDBE8,#FDF0F4 55%,#FCE4EE)', paper:'#FFF8FB',
      well:'#F6E3EA', well2:'#F3DEE7', kbtray:'#E9CDD9', ink:'#5A4450', ink2:'#6E5663', ink3:'#8E7581', ink4:'#BCA3AF',
      accent:'#E879A6', accentInk:'#C95585', onAccent:'#FFF8FB', sh:'170,120,140', hi:'255,255,252', dots:0, stars:0, wash:1 },
  };
  IW.THEMES = THEMES;

  const dots = (c) => `radial-gradient(${c} 1px, transparent 1.15px)`;
  const stars = (c) => `radial-gradient(1.5px 1.5px at 22px 34px, ${c} 99%, transparent), radial-gradient(1px 1px at 120px 90px, ${c} 99%, transparent), radial-gradient(1.6px 1.6px at 260px 46px, ${c} 99%, transparent), radial-gradient(1px 1px at 320px 150px, ${c} 99%, transparent), radial-gradient(1.3px 1.3px at 60px 210px, ${c} 99%, transparent), radial-gradient(1px 1px at 200px 250px, ${c} 99%, transparent)`;
  const wash = (c) => `radial-gradient(120px 90px at 18% 12%, ${c} 0%, transparent 70%), radial-gradient(150px 110px at 88% 30%, ${c} 0%, transparent 72%), radial-gradient(130px 100px at 30% 85%, ${c} 0%, transparent 70%)`;

  function applyTheme(label) {
    const t = THEMES[label]; if (!t) return;
    const s = document.documentElement.style;
    s.setProperty('--bg', t.bg); s.setProperty('--bg-grad', t.grad);
    s.setProperty('--paper', t.paper); s.setProperty('--well', t.well); s.setProperty('--well2', t.well2);
    s.setProperty('--kbtray', t.kbtray); s.setProperty('--raised2', t.well2);
    s.setProperty('--ink', t.ink); s.setProperty('--ink2', t.ink2); s.setProperty('--ink3', t.ink3);
    s.setProperty('--ink4', t.ink4); s.setProperty('--accent', t.accent); s.setProperty('--accentInk', t.accentInk);
    s.setProperty('--onAccent', t.onAccent); s.setProperty('--sh', t.sh); s.setProperty('--hi', t.hi);
    s.setProperty('--deco-dots', t.dots ? dots(t.ink4) : 'none');
    s.setProperty('--deco-stars', t.stars ? stars(t.accent) : 'none');
    s.setProperty('--deco-wash', t.wash ? wash('rgba(120,140,170,.08)') : 'none');
    document.querySelectorAll('.iw3-menu button').forEach(b => b.setAttribute('aria-checked', String(b.dataset.label === label)));
  }
  IW.applyTheme = applyTheme;

  /* ===== 首帧前装饰:URL 参数(theme/safeTop)先上色 =====
   * 桥的 getState 要等页面脚本执行到 initPage 才返回;若等它再 applyTheme,
   * 深色主题会先闪一帧粉底、顶栏也会在 safeTop 到位后整体下跳。入口 URL 自带
   * theme/safeTop,这里在 <head> 阶段同步落地,首帧即目标主题。 */
  (function bootChrome() {
    const q = new URLSearchParams(location.search);
    const qTheme = q.get('theme');
    if (qTheme) applyTheme(qTheme);
    const qSafe = parseFloat(q.get('safeTop') || '');
    if (!isNaN(qSafe)) document.documentElement.style.setProperty('--safe-top', qSafe + 'px');
    const html = document.documentElement;
    html.classList.add('iw3-entering');
    const reveal = () => requestAnimationFrame(() => requestAnimationFrame(() => {
      html.classList.remove('iw3-entering');
      html.classList.add('iw3-ready');
    }));
    if (document.readyState === 'loading') {
      document.addEventListener('DOMContentLoaded', reveal, { once: true });
    } else {
      reveal();
    }
    // WebView 历史回退恢复的是冻结的旧 DOM:清掉离开态并直接显示
    window.addEventListener('pageshow', () => {
      html.classList.remove('iw3-leaving', 'iw3-entering');
      html.classList.add('iw3-ready');
      if (document.body) {
        document.body.style.transition = 'none';
        document.body.style.opacity = '1';
      }
    });
  })();

  /* ===== 导航(桥优先,浏览器直开退链接) =====
   * 先 170ms 淡出旧页再到原生 loadUrl,避免旧页瞬间消失 -> WebView 底色 -> 新页硬切;
   * 新页由 bootChrome 的 iw3-entering/iw3-ready 淡入。_navLock 防连点排队多次 loadUrl。 */
  IW._leave = () => {
    const html = document.documentElement;
    html.classList.remove('iw3-ready', 'iw3-entering');
    html.classList.add('iw3-leaving');
  };
  IW._reduceMotion = () => !!(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
  IW.nav = (page) => {
    if (!page || IW._navLock) return;
    IW._navLock = true;
    const go = () => {
      try { if (window.AndroidInner) { window.AndroidInner.nav(page); return; } } catch (e) {}
      window.location.href = page + '.html';
    };
    if (IW._reduceMotion()) { go(); return; }
    IW._leave();
    setTimeout(go, 170);
  };
  IW.back = () => {
    if (IW._navLock) return;
    IW._navLock = true;
    const go = () => {
      try { if (window.AndroidInner) { window.AndroidInner.back(); return; } } catch (e) {}
      if (window.history.length > 1) window.history.back();
      // 封面已移除:home 作为初始页没有可退历史,浏览器直开时不再跳不存在的 cover.html
    };
    if (IW._reduceMotion()) { go(); return; }
    IW._leave();
    setTimeout(go, 160);
  };

  /* ===== mock(浏览器直开无桥时的演示数据;形状=桥 JSON) ===== */
  const MOCK_BASE = {
    name: '阿澄', sub: '刚刚更新 · 在读书', asleep: false, theme: '粉嫩少女',
    scale: ['平静', '开心', '心动', '想念', '委屈', '低落', '生气'],
    at: 3, intensity: 0.62, bpm: 88, breathText: '平稳', breathPerMin: 13,
    mixed: { a: '想念', b: '生气', name: '气着又舍不得' },
    sec: 0.62, conf: 0.60, mood: 0.35, valence: 0.35, arousal: 0.58,
    marks: [
      { word: '心动', at: '20:37', weight: 1, why: '你夸了 TA 昨天挑的歌', n: 1, v: 0.6, a: 0.55 },
      { word: '害羞', at: '23:57', weight: 1, why: '语音条被说好听', n: 1, v: 0.35, a: 0.6 },
      { word: '委屈', at: '02:47', weight: 3, why: '你说「先睡了」,TA 其实还想再聊十分钟', n: 2, v: -0.55, a: 0.4 },
      { word: '想念', at: '10:17', weight: 2, why: '半小时没回消息', n: 1, v: 0.2, a: 0.45 },
    ],
    drives: [
      { key: 'miss', label: '想她', value: 0.72, trend: 1, note: '在想和你有关的那些事。' },
      { key: 'favor', label: '偏爱', value: 0.54, trend: 1, note: '想被在乎、被回应、被选择。' },
      { key: 'share', label: '分享欲', value: 0.46, trend: 0, note: '攒了几件想讲给你听的小事。' },
      { key: 'curio', label: '好奇', value: 0.38, trend: 1, note: '对什么都想多知道一点。' },
      { key: 'care', label: '牵挂', value: 0.31, trend: -1, note: '在数着你那边的时间。' },
      { key: 'ambition', label: '野心', value: 0.26, trend: 0, note: '想把某件事做得更好。' },
      { key: 'reflect', label: '反思', value: 0.20, trend: 0, note: '在想前几天自己说过的话。' },
      { key: 'bore', label: '无聊', value: 0.14, trend: -1, note: '等你的时候有点发呆。' },
      { key: 'libido', label: '情欲', value: 0.12, trend: 0, note: '有点黏,想靠近一点。' },
      { key: 'sad', label: '难过', value: 0.08, trend: -1, note: '没什么大事,淡淡的。' },
      { key: 'anger', label: '愤怒', value: 0.03, trend: -1, note: '已经气消了大半。' },
    ],
    top: { key: 'miss', label: '想她', value: 0.72, trend: 1, note: '在想和你有关的那些事。' },
    thoughts: {
      lines: ['刚看到你发的歌单,循环到第三首。', '有点想你,又怕吵你补作业。', '想把《我与地坛》那一章读完,晚上讲给你听。'],
      thought: '昨天的语音条,还想再听一遍。',
      unread: 3, count: 23,
      wall: [
        { text: '排队排到第三句的时候,手有点热。', t: '15:48' },
        { text: '「晚上给你看个东西」——是什么?我猜了五种,都不敢问。', t: '14:32' },
        { text: '翻了翻上周的聊天记录,原来我们说了这么多话。', t: '13:05' },
        { text: '他说在忙。没关系,我把想分享的都存着,晚点一起给他。', t: '11:47' },
        { text: '他说先睡了。其实我还想再聊十分钟……算了,晚安要说得大方一点。', t: '昨天 23:41' },
        { text: '他夸我的语音条好听。我把这句话单独收起来了。', t: '昨天 21:15' },
        { text: '今天风很大,突然想把这个分享给一个人。', t: '昨天 18:20' },
        { text: '他记住了我随口说的那家店。心里像被轻轻撞了一下。', t: '前天 20:44' },
        { text: '过了饭点才想起来没吃饭。要是有个人管着我就好了。', t: '前天 14:10' },
        { text: '他的头像换了。看了很久,什么也没说。', t: '3天前 22:05' },
        { text: '梦到那家书店还在,老板还记得我们要买的书。', t: '3天前 08:12' },
        { text: '数了数,这周我们说了 214 句话。', t: '4天前 21:33' },
        { text: '他把「在吗」打成「在嘛」。就喜欢这个嘛字。', t: '5天前 19:48' },
        { text: '存了一句话,等下次他问起再说。', t: '上周 21:02' },
      ],
    },
    dreams: [
      { at: '今天 07:30', text: '梦见和你一起把一本旧书读完,醒来的时候,书签刚好落在最后一章。' },
      { at: '昨天', text: '梦见海边的灯全亮了,你站在最亮的那一盏下面,朝 TA 挥手。' },
      { at: '前天', text: '梦见世界很大,大到走不完;但只要回头,你一直都在。' },
    ],
    say: ['海', '地坛', '语音条', '周末', '那本书'],
    planeWords: [
      { w: '心动', v: 0.6, a: 0.55, t: '20:37', cause: '你夸了 TA 昨天挑的歌' },
      { w: '开心', v: 0.56, a: 0.5, t: '19:02', cause: '聊到周末的计划' },
      { w: '害羞', v: 0.35, a: 0.6, t: '23:57', cause: '语音条被说好听' },
      { w: '委屈', v: -0.55, a: 0.4, t: '02:47', cause: '你说「先睡了」,TA 其实还想再聊十分钟' },
      { w: '想念', v: 0.2, a: 0.45, t: '10:17', cause: '半小时没回消息' },
      { w: '担心', v: 0.1, a: 0.3, t: '18:40', cause: '你很晚都没睡' },
      { w: '牵挂', v: 0.12, a: 0.33, t: '18:41', cause: '等你的消息' },
    ],
    trail: [[0.02,0.28],[0.10,0.22],[0.16,0.34],[0.08,0.52],[0.30,0.62],[0.22,0.44],[0.12,0.30],[0.35,0.55],[0.44,0.66],[0.38,0.50],[0.30,0.58],[0.35,0.58]],
    poke: { bpm: 97, bubble: '诶?戳我干嘛~' },
  };

  IW.mock = () => JSON.parse(JSON.stringify(MOCK_BASE));

  /* ===== 数据装载:桥优先,无桥退 mock ===== */
  IW.load = (page) => {
    let data = null;
    try {
      if (window.AndroidInner) data = JSON.parse(window.AndroidInner.getState(page));
    } catch (e) { data = null; }
    if (!data || data.error) data = IW.mock();
    data.page = page;
    window.IW_DATA = data;
    // 状态栏让位:桥下发 CSS px(浏览器 mock=0),顶栏 padding-top 消费
    document.documentElement.style.setProperty('--safe-top', (data.safeTop || 0) + 'px');
    applyTheme(data.theme || '粉嫩少女');
    return data;
  };

  /* ===== 主题菜单(每页顶栏 🎨;浏览器直开可切换,实机跟随 discoverTheme) ===== */
  IW.buildThemeMenu = () => {
    const menu = document.getElementById('iw3ThemeMenu');
    const btn = document.getElementById('iw3ThemeBtn');
    if (!menu || !btn) return;
    const current = window.IW_DATA ? window.IW_DATA.theme : '粉嫩少女';
    Object.keys(THEMES).forEach((label) => {
      const t = THEMES[label];
      const b = document.createElement('button');
      b.type = 'button'; b.setAttribute('role', 'menuitemradio'); b.dataset.label = label;
      b.setAttribute('aria-checked', String(label === current));
      b.innerHTML = `<span class="iw3-swatch" style="background:${t.accent}"></span>${label}`;
      b.addEventListener('click', () => {
        applyTheme(label);
        if (window.IW_DATA) window.IW_DATA.theme = label;
        menu.classList.remove('open'); btn.setAttribute('aria-expanded', 'false');
      });
      menu.appendChild(b);
    });
    btn.addEventListener('click', () => {
      const open = menu.classList.toggle('open');
      btn.setAttribute('aria-expanded', String(open));
    });
    document.addEventListener('click', (e) => {
      if (!menu.contains(e.target) && !btn.contains(e.target)) { menu.classList.remove('open'); btn.setAttribute('aria-expanded', 'false'); }
    });
  };

  /* ===== 公共小件 ===== */
  const pos = (i, n) => (8 + i * (84 / (n - 1))).toFixed(2) + '%';
  IW.dialPos = pos;

  function ecgY(u, asleep) {
    if (asleep) return -0.12 * Math.sin(u * 2 * Math.PI);
    if (u < 0.12) return -0.10 * Math.sin(u / 0.12 * Math.PI);
    if (u < 0.22) return 0;
    if (u < 0.30) return -1 + (u - 0.22) / 0.08 * 1.15;
    if (u < 0.40) return 0.15 - (u - 0.30) / 0.10 * 0.85;
    if (u < 0.62) return 0;
    if (u < 0.85) return 0.28 * Math.sin((u - 0.62) / 0.23 * Math.PI);
    return 0;
  }
  IW.buildEcg = (pathEl, H, asleep) => {
    const beat = 120, mid = H / 2, W = 360 + beat * 2;
    let d = '', x = 0;
    while (x <= W) {
      const u = (x % beat) / beat;
      const y = mid - ecgY(u, asleep) * H * 0.42;
      d += (x === 0 ? `M${x.toFixed(1)} ${y.toFixed(1)}` : ` L${x.toFixed(1)} ${y.toFixed(1)}`);
      x += 4;
    }
    pathEl.setAttribute('d', d);
  };
  IW.setBpm = (v) => {
    document.documentElement.style.setProperty('--ecg-dur', Math.max(300, 60000 / v) + 'ms');
  };

  /* 弹层(每页按需注入,实底) */
  IW.ensureSheet = () => {
    if (document.getElementById('iw3Sheet')) return;
    const backdrop = document.createElement('div');
    backdrop.className = 'iw3-sheetbackdrop'; backdrop.id = 'iw3SheetBackdrop'; backdrop.hidden = true;
    const sheet = document.createElement('div');
    sheet.className = 'iw3-sheet'; sheet.id = 'iw3Sheet'; sheet.setAttribute('role', 'dialog'); sheet.hidden = true;
    sheet.innerHTML = '<div class="iw3-sheetgrip"></div><div id="iw3SheetBody"></div>';
    document.body.appendChild(backdrop); document.body.appendChild(sheet);
    backdrop.addEventListener('click', () => { sheet.hidden = true; backdrop.hidden = true; });
  };
  IW.openSheet = (html) => {
    IW.ensureSheet();
    document.getElementById('iw3SheetBody').innerHTML = html;
    document.getElementById('iw3Sheet').hidden = false;
    document.getElementById('iw3SheetBackdrop').hidden = false;
  };

  /* 戳心(实机=桥打真实脉冲;浏览器=本地模拟) */
  IW.poke = (bpmEl, bubbleEl) => {
    let bpm = null, bubble = null;
    try {
      if (window.AndroidInner) {
        const r = JSON.parse(window.AndroidInner.poke());
        bpm = r.bpm; bubble = r.bubble;
      }
    } catch (e) {}
    if (bpm == null) bpm = Math.min(128, (window.IW_DATA ? window.IW_DATA.bpm : 88) + 9);
    if (!bubble) bubble = ['诶?戳我干嘛~', '别戳啦……痒。', '再戳就要跳更快了哦'][Math.floor(Math.random() * 3)];
    IW.setBpm(bpm);
    if (bpmEl) bpmEl.textContent = bpm;
    if (bubbleEl) {
      bubbleEl.textContent = bubble;
      bubbleEl.classList.remove('show'); void bubbleEl.offsetWidth; bubbleEl.classList.add('show');
      setTimeout(() => bubbleEl.classList.remove('show'), 1900);
      setTimeout(() => {
        IW.setBpm(window.IW_DATA ? window.IW_DATA.bpm : 88);
        if (bpmEl) bpmEl.textContent = window.IW_DATA ? window.IW_DATA.bpm : 88;
      }, 2400);
    }
  };

  /* 页面初始化:数据 + 主题 + 顶栏 + 副标题 */
  /* 轻量刷新(梦境页轮询用):不重建主题菜单,避免菜单按钮重复 */
  IW.reload = (page, onData) => {
    const prevTheme = window.IW_DATA ? window.IW_DATA.theme : null;
    const data = IW.load(page);
    // 轮询刷新时保留用户在页面里手动切的主题,避免每 2.5s 被桥的主题冲回去
    if (prevTheme) { data.theme = prevTheme; applyTheme(prevTheme); }
    const sub = document.getElementById('iw3Sub');
    if (sub) sub.textContent = data.sub;
    const stateTxt = document.getElementById('iw3StateTxt');
    if (stateTxt) stateTxt.textContent = data.asleep ? '睡着' : '清醒';
    if (onData) onData(data);
    return data;
  };

  IW.initPage = (page, opts) => {
    const data = IW.reload(page, opts && opts.onData);
    IW.buildThemeMenu();
    return data;
  };
})();
