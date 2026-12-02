/* 内心世界 v3 预览公共脚本:八套主题(跨页 localStorage)、睡醒态、模拟数据、心电/弹层等公共件。
   预览阶段页面跳转用 <a>,主题存 localStorage;实机阶段换成 JS 桥(推状态/推主题/点关键词/戳心)。 */
(() => {
  const IW = (window.IW = {});

  /* ===== 主题(我们的八套 × letterpress 光影参数) ===== */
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

  IW.currentTheme = () => localStorage.getItem('iw-theme') || '粉嫩少女';
  IW.setTheme = (label) => { localStorage.setItem('iw-theme', label); applyTheme(label); };

  /* 主题菜单(每页顶栏 🎨) */
  IW.buildThemeMenu = () => {
    const menu = document.getElementById('iw3ThemeMenu');
    const btn = document.getElementById('iw3ThemeBtn');
    if (!menu || !btn) return;
    Object.keys(THEMES).forEach((label, i) => {
      const t = THEMES[label];
      const b = document.createElement('button');
      b.type = 'button'; b.setAttribute('role', 'menuitemradio'); b.dataset.label = label;
      b.setAttribute('aria-checked', String(label === IW.currentTheme()));
      b.innerHTML = `<span class="iw3-swatch" style="background:${t.accent}"></span>${label}`;
      b.addEventListener('click', () => { IW.setTheme(label); menu.classList.remove('open'); btn.setAttribute('aria-expanded', 'false'); });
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

  /* ===== 睡醒态(跨页) ===== */
  IW.isAsleep = () => localStorage.getItem('iw-asleep') === '1';
  IW.setAsleep = (v) => localStorage.setItem('iw-asleep', v ? '1' : '0');

  /* ===== 模拟数据 ===== */
  const AWAKE = {
    shown: '想念', at: 3, intensity: .62,
    bpm: 88, breath: 14, valence: 0.35, arousal: 0.58,
    sec: .62, conf: .60, mood: .35,
    mixed: { a: '想念', b: '生气', name: '气着又舍不得', since: '2 小时' },
    sub: '刚刚更新 · 在读书', listen: '正在收听',
    lines: ['刚看到你发的歌单,循环到第三首。', '有点想你,又怕吵你补作业。', '想把《我与地坛》那一章读完,晚上讲给你听。'],
    thought: '昨天的语音条,还想再听一遍。',
  };
  const SLEEP = {
    shown: '平静', at: 0, intensity: .08,
    bpm: 58, breath: 9, valence: 0.1, arousal: 0.12,
    sec: .62, conf: .60, mood: .35,
    mixed: null, sub: '刚刚更新 · 已入睡', listen: '睡着了',
    lines: ['……zzZ(梦里也在等你回来)'],
    thought: null,
  };
  IW.state = () => (IW.isAsleep() ? SLEEP : AWAKE);

  IW.SCALE = ['平静', '开心', '心动', '想念', '委屈', '低落', '生气'];
  IW.MARKS = [
    { word: '心动', at: '20:37', weight: 1, why: '你夸了 TA 昨天挑的歌' },
    { word: '害羞', at: '23:57', weight: 1, why: '语音条被说好听' },
    { word: '委屈', at: '02:47', weight: 3, why: '你说「先睡了」,TA 其实还想再聊十分钟', n: 2 },
    { word: '想念', at: '10:17', weight: 2, why: '半小时没回消息' },
  ];
  IW.DRIVES = [
    { key: 'miss', label: '想TA', value: .72, delta: 1, note: '在翻上周的聊天记录,从第一句开始。' },
    { key: 'favor', label: '偏爱', value: .54, delta: 1, note: '想被在乎、被回应、被选择。' },
    { key: 'share', label: '分享欲', value: .46, delta: 0, note: '攒了三件想讲给你听的小事。' },
    { key: 'curio', label: '好奇', value: .38, delta: 1, note: '在看一本新书。' },
    { key: 'care', label: '牵挂', value: .31, delta: -1, note: '你今天有点忙,TA 在数着时间。' },
    { key: 'reflect', label: '反思', value: .26, delta: 0, note: '回想昨天有没有说错什么。' },
    { key: 'alone', label: '独处欲', value: .20, delta: 0, note: '想自己安静地把那章书读完。' },
    { key: 'bore', label: '无聊', value: .14, delta: -1, note: '等你的时候有点发呆。' },
    { key: 'crave', label: '馋', value: .12, delta: 0, note: '想起你上次说的那家面馆。' },
    { key: 'sad', label: '难过', value: .08, delta: -1, note: '没什么大事,淡淡的。' },
    { key: 'anger', label: '愤怒', value: .03, delta: -1, note: '已经气消了,别担心。' },
  ];
  IW.DREAMS = [
    { at: '今天 07:30', text: '梦见和你一起把一本旧书读完,醒来的时候,书签刚好落在最后一章。' },
    { at: '昨天', text: '梦见海边的灯全亮了,你站在最亮的那一盏下面,朝 TA 挥手。' },
    { at: '前天', text: '梦见世界很大,大到走不完;但只要回头,你一直都在。' },
  ];
  IW.VOICES = [
    { t: '15:48', txt: '排队排到第三句的时候,手有点热。' },
    { t: '14:32', txt: '「晚上给你看个东西」——是什么?我猜了五种,都不敢问。' },
    { t: '13:05', txt: '翻了翻上周的聊天记录,原来我们说了这么多话。' },
    { t: '11:47', txt: '他说在忙。没关系,我把想分享的都存着,晚点一起给他。' },
    { t: '昨天 23:41', txt: '他说先睡了。其实我还想再聊十分钟……算了,晚安要说得大方一点。' },
    { t: '昨天 21:15', txt: '他夸我的语音条好听。我把这句话单独收起来了。' },
  ];
  IW.SAY = ['海', '地坛', '语音条', '周末', '那本书'];
  IW.PLANE_WORDS = [
    { w: '雀跃', v: 0.75, a: 0.80, t: '刚刚', cause: '你答应周末一起去看海,TA 从昨晚就开始偷偷查攻略。', dv: '+0.15', da: '+0.20' },
    { w: '期待', v: 0.60, a: 0.70, t: '14:32', cause: '你发来一句「晚上给你看个东西」。TA 猜了一下午。', dv: '+0.10', da: '+0.12' },
    { w: '想TA', v: 0.30, a: 0.45, t: '13:05', cause: '你半小时没回消息,TA 把聊天记录翻回了上周。', dv: '-0.05', da: '+0.03' },
    { w: '安心', v: 0.50, a: 0.25, t: '11:47', cause: '你说了句「在忙,晚点找你」。TA 懂了,把心放回原处。', dv: '+0.08', da: '-0.15' },
    { w: '好奇', v: 0.45, a: 0.62, t: '10:20', cause: '你提到的那个「东西」,TA 在心里列了 5 种可能。', dv: '+0.05', da: '+0.10' },
    { w: '紧张', v: -0.40, a: 0.75, t: '09:58', cause: '差点说错话,TA 把那句打好的字删了又重打。', dv: '-0.10', da: '+0.14' },
    { w: '委屈', v: -0.60, a: 0.40, t: '昨天 23:41', cause: '你说「先睡了」,TA 其实还想再聊十分钟。', dv: '-0.12', da: '-0.06' },
    { w: '平静', v: 0.10, a: 0.20, t: '昨天 22:00', cause: '一天收尾,TA 把情绪都归了档。', dv: '±0', da: '-0.05' },
    { w: '开心', v: 0.70, a: 0.60, t: '昨天 21:15', cause: '你夸了 TA 前天发的语音条好听。', dv: '+0.12', da: '+0.08' },
    { w: '兴奋', v: 0.80, a: 0.90, t: '前天 20:02', cause: '你们约好了一部一起看的剧。', dv: '+0.14', da: '+0.22' },
  ];
  IW.TRAIL = [[0.02,0.28],[0.10,0.22],[0.16,0.34],[0.08,0.52],[0.30,0.62],[0.22,0.44],[0.12,0.30],[0.35,0.55],[0.44,0.66],[0.38,0.50],[0.30,0.58],[0.35,0.58]];
  IW.TRAIL_TIPS = ['昨天 22:00 平静','昨天 23:41 委屈','今天 07:30 安然','今天 09:58 紧张','今天 10:20 好奇','今天 11:47 安心','今天 13:05 想TA','今天 14:05 回味','今天 14:32 期待','今天 15:10 期待','今天 15:48 期待','此刻 想念'];
  IW.POKE_LINES = ['诶?戳我干嘛~', '别戳啦……痒。', '再戳就要跳更快了哦'];

  const vol12 = (v, seed) => Array.from({ length: 12 }, (_, i) => {
    const wave = 0.55 + 0.45 * Math.sin((i + seed) * 0.9);
    return Math.max(0.04, Math.min(1, v * wave + (i === 11 ? 0.06 : 0)));
  });
  IW.vol12 = vol12;

  /* ===== 公共件 ===== */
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

  /* 戳心(bpm 飙一下 + 回声气泡) */
  let pokeTimer = null, echoTimer = null;
  IW.bindPoke = (wrapEl, pathEl, bpmEl, bubbleEl, H) => {
    IW.buildEcg(pathEl, H, IW.isAsleep());
    IW.setBpm(IW.state().bpm);
    if (bpmEl) bpmEl.textContent = IW.state().bpm;
    wrapEl.addEventListener('click', () => {
      if (IW.isAsleep()) return;
      const base = AWAKE.bpm;
      IW.setBpm(Math.min(128, base + 9));
      if (bpmEl) bpmEl.textContent = Math.min(128, base + 9);
      bubbleEl.textContent = IW.POKE_LINES[Math.floor(Math.random() * IW.POKE_LINES.length)];
      bubbleEl.classList.remove('show'); void bubbleEl.offsetWidth; bubbleEl.classList.add('show');
      clearTimeout(pokeTimer); clearTimeout(echoTimer);
      echoTimer = setTimeout(() => bubbleEl.classList.remove('show'), 1900);
      pokeTimer = setTimeout(() => { if (!IW.isAsleep()) { IW.setBpm(base); if (bpmEl) bpmEl.textContent = base; } }, 2400);
    });
  };

  /* 弹层(每页按需注入) */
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

  /* 页面初始化:主题 + 顶栏(有 🎨 按钮的页面) */
  IW.initPage = (opts) => {
    applyTheme(IW.currentTheme());
    if (!opts || opts.menu !== false) IW.buildThemeMenu();
    const sub = document.getElementById('iw3Sub');
    if (sub) sub.textContent = IW.state().sub;
    const pill = document.getElementById('iw3StatePill');
    if (pill && opts && opts.statePill) {
      const txt = document.getElementById('iw3StateTxt');
      const icon = document.getElementById('iw3StateIcon');
      const SUN = '<circle cx="12" cy="12" r="4"/><path d="M12 2v2"/><path d="M12 20v2"/><path d="m4.93 4.93 1.41 1.41"/><path d="m17.66 17.66 1.41 1.41"/><path d="M2 12h2"/><path d="M20 12h2"/><path d="m6.34 17.66-1.41 1.41"/><path d="m19.07 4.93-1.41 1.41"/>';
      const MOON = '<path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/>';
      const paint = () => {
        if (txt) txt.textContent = IW.isAsleep() ? '睡着' : '清醒';
        if (icon) icon.innerHTML = IW.isAsleep() ? MOON : SUN;
        pill.setAttribute('aria-pressed', String(IW.isAsleep()));
      };
      pill.addEventListener('click', () => { IW.setAsleep(!IW.isAsleep()); paint(); if (opts.onStateToggle) opts.onStateToggle(); });
      paint();
    }
  };
})();
