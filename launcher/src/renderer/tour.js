/* 2.30.1: the client tour for new players – a welcome card on the first start, then a spotlight walk through the
   launcher: Play, the in-game menu, Apex Pass, Quests, Wardrobe, the Shop (View all, Slimepoints, Lucky Wheel,
   Slime+), Friends, invite codes, Clips, Sounds and Customize. Skippable (small on purpose), replay in Settings.
   window.TOUR = { offer, start } */
(() => {
  const q = (s, r = document) => r.querySelector(s);
  const qa = (s, r = document) => [...r.querySelectorAll(s)];
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const sound = (k) => { try { if (window.sfx && window.sfx.tour) window.sfx.tour(k); } catch {} };
  async function waitFor(sel, ms = 2500) {
    const end = Date.now() + ms;
    while (Date.now() < end) { const el = typeof sel === 'function' ? sel() : q(sel); if (el && el.getBoundingClientRect().width) return el; await wait(90); }
    return null;
  }
  const visible = (el) => el && el.getBoundingClientRect().width > 0 && !el.classList.contains('hidden');
  const center = (el) => { if (el) el.scrollIntoView({ block: 'center', behavior: 'smooth' }); };
  const open = async (page) => { go(page); await wait(320); };

  const I = {
    play: '<path d="M7 4.5v15a1 1 0 0 0 1.5.86l12-7.5a1 1 0 0 0 0-1.72l-12-7.5A1 1 0 0 0 7 4.5z"/>',
    keys: '<rect x="2" y="6" width="20" height="13" rx="2.5"/><path d="M6 10h.01M10 10h.01M14 10h.01M18 10h.01M7 15h10"/>',
    star: '<path d="M12 2.5l2.6 5.6 6.1.7-4.5 4.2 1.2 6-5.4-3-5.4 3 1.2-6-4.5-4.2 6.1-.7z"/>',
    cup: '<path d="M8 4h8v5a4 4 0 0 1-8 0z"/><path d="M16 5h3v2a3 3 0 0 1-3 3M8 5H5v2a3 3 0 0 0 3 3"/><path d="M12 13v4M8.5 20h7l-1-3h-5z"/>',
    shirt: '<path d="M8 3 3 6l2 5 2-1v11h10V10l2 1 2-5-5-3a4 4 0 0 1-8 0z"/>',
    bag: '<path d="M5 8h14l-1.2 11.1a2 2 0 0 1-2 1.9H8.2a2 2 0 0 1-2-1.9z"/><path d="M9 8V6.5a3 3 0 0 1 6 0V8"/>',
    grid: '<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
    coin: '<circle cx="12" cy="12" r="9"/><path d="M12 7v10M9 9.5c0-1 1.3-1.7 3-1.7s3 .8 3 2-1.3 1.6-3 2-3 .9-3 2.1 1.3 1.9 3 1.9 3-.7 3-1.7"/>',
    wheel: '<circle cx="12" cy="12" r="9"/><path d="M12 3v18M3 12h18M5.6 5.6l12.8 12.8M18.4 5.6 5.6 18.4"/>',
    crown: '<path d="M3 8l4.5 4L12 5l4.5 7L21 8l-2 11H5z"/>',
    friends: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6"/><circle cx="17" cy="9" r="2.6"/><path d="M16.5 14.2c2.9.2 5 2.2 5 5.3"/>',
    gift: '<path d="M4 11h16v9a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1zM3 7h18v4H3zM12 7v14M12 7S10.5 3 8 3a2 2 0 0 0 0 4M12 7s1.5-4 4-4a2 2 0 0 1 0 4"/>',
    clip: '<rect x="2.5" y="5" width="14" height="14" rx="2.5"/><path d="M16.5 10l5-3v10l-5-3"/>',
    sound: '<path d="M4 9.5h3.5L12 5.5v13l-4.5-4H4z"/><path d="M15.5 9a4 4 0 0 1 0 6M18 6.5a7.5 7.5 0 0 1 0 11"/>',
    brush: '<path d="M14.5 3.5l6 6-9 9-6-6z"/><path d="M5.5 12.5 3 21l8.5-2.5"/>',
    user: '<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4.4 3.6-7 8-7s8 2.6 8 7"/>',
  };

  // ------------------------------------------------------------------ the steps
  // show: gets the page ready · target: what the spotlight frames · nav: where it lives (a pulsing ring) · skip: leave out
  const navOf = (page) => () => q(`#subnav [data-page="${page}"]`);
  const STEPS = [
    { icon: 'play', tag: 'Home', title: 'One click to play', text: 'Pick your Minecraft version here and press Play. Slime Client installs the Slime mod, FPS Boost and Java for you – nothing to set up.',
      show: () => open('home'), target: () => q('.dock') },
    { icon: 'keys', tag: 'In game', title: 'Right Shift opens everything', text: 'In game, press Right Shift for the Slime menu: all modules, the HUD editor, emotes and more. C zooms in.',
      keys: ['Right Shift', 'C'] },
    { icon: 'star', tag: 'Rewards', title: 'The Apex Pass', text: 'Your season pass: level it up by playing and doing quests – every tier unlocks cosmetics, Slimepoints and crates.',
      show: () => open('rewards'), target: () => waitFor('#rewards-body > *').then((e) => e || q('#page-rewards .page-head')), nav: navOf('rewards') },
    { icon: 'cup', tag: 'Rewards', title: 'Quests', text: 'New quests every day, week and month. Finish them in game, then claim Slimepoints and Apex Pass XP right here.',
      show: () => open('quests'), target: () => waitFor('#quest-list > *').then((e) => (e ? q('#quest-list') : q('#page-quests .page-head'))), nav: navOf('quests') },
    { icon: 'shirt', tag: 'Cosmetics', title: 'Your Wardrobe', text: 'Capes, shields, wings, pets, auras, 3D armor, death effects and your own nametag – equip what you own and every Slime Client player sees it in game.',
      show: () => open('wardrobe'), target: () => q('#wardrobe-tabs'), nav: navOf('wardrobe') },
    { icon: 'bag', tag: 'Shop', title: 'The Item Shop', text: 'New items every day – featured ones, daily ones and bundles. Hover a card to preview it, buy it with Slimepoints.',
      show: async () => { await open('shop'); if (window.ShopTabs) ShopTabs.show('items'); const el = await waitFor('.shop-rotation'); if (el) { center(el); await wait(350); } }, target: () => q('.shop-rotation') || q('#page-shop .page-head'), nav: navOf('shop') },
    { icon: 'grid', tag: 'Shop', title: 'View all', text: 'Want to see everything? View all shows every cosmetic there is, not just today\'s – so you know what to wait for.',
      target: () => q('#shop-viewall'), skip: () => !visible(q('#shop-viewall')) },
    { icon: 'coin', tag: 'Shop', title: 'Free Slimepoints', text: 'You earn Slimepoints just by playing: a daily login streak and points every 10 minutes in game. No real money needed.',
      show: async () => { if (window.ShopTabs) ShopTabs.show('earn'); const el = q('.earn-row'); if (el) { center(el); await wait(350); } }, target: () => q('.earn-row') },
    { icon: 'wheel', tag: 'Shop', title: 'Lucky Wheel', text: 'Spin the Lucky Wheel for a chance at points and cosmetics.',
      show: async () => { if (window.ShopTabs) ShopTabs.show('earn'); const el = q('#wheel-card'); if (el) { center(el); await wait(350); } }, target: () => q('#wheel-card'), skip: () => !q('#wheel-card') || !q('#wheel-card').children.length },
    { icon: 'crown', tag: 'Shop', title: 'Slime+', text: 'Slime+ is the rank you buy once with Slimepoints: a golden badge, members-only cosmetics, custom nametags and 2× points – forever.',
      show: async () => { if (window.ShopTabs) ShopTabs.show('plus'); const el = q('#plus-card'); if (el) { center(el); await wait(350); } }, target: () => q('#plus-card') },
    { icon: 'user', tag: 'Hideout', title: 'Your Slime Hideout', text: 'Your own place in the sky: build it in Creative, fill it with animated decorations, show your trophies and let friends visit.',
      show: () => open('hideout'), target: () => waitFor('.ho-hero').then((e) => e || q('#page-hideout .page-head')), nav: () => q('.rail-btn[data-page="hideout"]') },
    { icon: 'friends', tag: 'Social', title: 'Friends', text: 'Add friends by their Minecraft name. You see what they play and join their server in one click – and party up for minigames.',
      show: () => open('friends'), target: () => q('.friend-add'), nav: navOf('friends') },
    { icon: 'gift', tag: 'Social', title: 'Friend codes', text: 'Invite friends with your own code: when they join, you both get Slimepoints. New here yourself? Enter a friend\'s code.',
      show: async () => { await open('community'); const t = q('#cm-tabs [data-t="invite"]'); if (t && !t.classList.contains('active')) t.click(); await wait(200); },
      target: () => waitFor('.cm-hero', 3000).then((e) => e || q('#cm-tabs')), nav: navOf('community') },
    { icon: 'clip', tag: 'Social', title: 'Clips', text: 'Turn on the Clips module in game and press its hotkey – the last seconds are saved here, ready to trim and share.',
      show: () => open('clips'), target: () => q('#page-clips .page-head'), nav: navOf('clips') },
    { icon: 'sound', tag: 'Settings', title: 'Don\'t like the sounds?', text: 'Switch to Legacy here for the classic sounds – or turn off just the ones you don\'t want and set their volume.',
      show: async () => { await open('settings'); center(q('#snd-style')); await wait(400); }, target: () => q('.snd-top') || q('#snd-style'), nav: () => q('.rail-btn[data-page="settings"]') },
    { icon: 'brush', tag: 'Settings', title: 'Customize your client', text: 'Make it yours: pick an animated background or your own picture, your colours, the font and the start animation.',
      show: async () => { const c = q('#bg-grid'); center(c && c.closest('.setting-card')); await wait(400); }, target: () => { const c = q('#bg-grid'); return c && c.closest('.setting-card'); }, nav: () => q('.rail-btn[data-page="settings"]') },
    { icon: 'user', tag: 'Profile', title: 'Your profile card', text: 'Your head down here opens your profile card – stats, showcase and a bio your friends see.',
      show: () => open('home'), target: () => q('#rail-avatar') },
    { last: true, title: 'You\'re all set!', text: 'Have fun with Slime Client. You can take this tour again any time in Settings.' },
  ];

  // ------------------------------------------------------------------ the welcome card (first start)
  function offer() {
    if (q('.ctour-offer') || tr) return;
    const el = document.createElement('div');
    el.className = 'ctour-offer';
    const st = typeof state !== 'undefined' ? state : {};
    const icon = (st.catalog && st.catalog.icon) || '';
    const name = (st.profile && st.profile.name) || '';
    el.innerHTML = `<div class="cto-card">
        <div class="cto-glow"></div>
        <div class="cto-logo">${icon ? `<img src="${icon}" alt="">` : ''}<i></i><i></i><i></i></div>
        <small class="cto-eyebrow">New here${name ? `, ${name.replace(/[<>&"]/g, '')}` : ''}?</small>
        <h3>Welcome to <span>Slime Client</span></h3>
        <p>Take a one-minute tour and see where everything is – the Apex Pass, quests, your wardrobe, the shop, friends and more.</p>
        <div class="cto-chips"><span>Apex Pass</span><span>Quests</span><span>Wardrobe</span><span>Shop</span><span>Friends</span><span>Clips</span></div>
        <button class="cto-go"><i></i><span>Show me around</span><svg viewBox="0 0 24 24"><path d="M5 12h14M13 6l6 6-6 6"/></svg></button>
        <button class="cto-skip">Skip</button>
      </div>`;
    document.body.append(el);
    requestAnimationFrame(() => el.classList.add('open'));
    sound('open');
    const close = () => { el.classList.remove('open'); setTimeout(() => el.remove(), 450); };
    q('.cto-go', el).addEventListener('click', () => { close(); setTimeout(start, 250); });
    q('.cto-skip', el).addEventListener('click', () => { close(); remember('skipped'); });
  }
  const remember = (v) => { settled = true; try { api.settings.set({ clientTour: v }); } catch {} };
  // 2.33: other first-start offers (the client import) wait until the tour has been answered or given up, and the
  // sound picker after it is gone
  let settled = false, soundNext = false;
  const busy = () => !settled || Boolean(tr) || Boolean(q('.ctour-offer')) || soundNext || Boolean(q('.snd-pick'));
  const reset = () => { settled = false; };

  // ------------------------------------------------------------------ the tour
  let tr = null;
  function start() {
    if (tr) return;
    const prev = q('.ctour-offer'); if (prev) prev.remove();
    tr = { i: -1, el: document.createElement('div'), dir: 1 };
    tr.el.className = 'ctour';
    tr.el.innerHTML = `<div class="ct-block"></div><div class="ct-spot"><i></i></div><div class="ct-ping hidden"></div>
      <div class="ct-card"><div class="ct-bar"><i></i></div>
        <div class="ct-head"><div class="ct-icon"><svg viewBox="0 0 24 24"></svg></div><div><small class="ct-tag"></small><h4></h4></div><small class="ct-count"></small></div>
        <p></p><div class="ct-keys"></div>
        <div class="ct-foot"><button class="ct-skip">Skip tour</button><span class="ct-sp"></span><button class="ct-back" title="Back"><svg viewBox="0 0 24 24"><path d="M15 6l-6 6 6 6"/></svg></button><button class="ct-next"><i></i><span>Next</span></button></div></div>`;
    document.body.append(tr.el);
    q('.ct-next', tr.el).addEventListener('click', () => step(1));
    q('.ct-back', tr.el).addEventListener('click', () => step(-1));
    q('.ct-skip', tr.el).addEventListener('click', () => end('skipped'));
    tr.onKey = (e) => {
      if (e.key === 'ArrowRight' || e.key === 'Enter') { e.preventDefault(); step(1); }
      if (e.key === 'ArrowLeft') { e.preventDefault(); step(-1); }
    };
    tr.onResize = () => place();
    addEventListener('keydown', tr.onKey, true);
    addEventListener('resize', tr.onResize);
    // a page that still scrolls (smooth scrollIntoView) takes the spotlight with it
    addEventListener('scroll', tr.onResize, true);
    requestAnimationFrame(() => tr.el.classList.add('open'));
    step(1);
  }
  async function step(dir) {
    if (!tr || tr.busy) return;
    let i = tr.i + dir;
    while (STEPS[i] && STEPS[i].skip) { let s = true; try { s = STEPS[i].skip(); } catch {} if (!s) break; i += dir; }
    if (i < 0) return;
    if (i >= STEPS.length) return end('done');
    tr.busy = true;
    tr.i = i;
    const s = STEPS[i], card = q('.ct-card', tr.el);
    sound(s.last ? 'done' : 'step');
    card.classList.add('swap');
    tr.el.classList.add('moving');
    try { if (s.show) await s.show(); } catch {}
    await wait(220);
    const total = STEPS.length - 1;
    q('.ct-count', card).textContent = s.last ? '' : `${i + 1} / ${total}`;
    q('.ct-tag', card).textContent = s.last ? 'Tour complete' : s.tag || '';
    q('h4', card).textContent = s.title;
    q('p', card).textContent = s.text;
    q('.ct-icon svg', card).innerHTML = s.last ? I.star : I[s.icon] || '';
    q('.ct-keys', card).innerHTML = (s.keys || []).map((k) => `<kbd>${k}</kbd>`).join('');
    q('.ct-keys', card).classList.toggle('hidden', !s.keys);
    q('.ct-next span', card).textContent = s.last ? "Let's play" : i === 0 ? "Let's go" : 'Next';
    q('.ct-skip', card).classList.toggle('hidden', Boolean(s.last));
    q('.ct-back', card).classList.toggle('hidden', i === 0 || Boolean(s.last));
    q('.ct-bar i', card).style.width = `${Math.round(((i + 1) / STEPS.length) * 100)}%`;
    card.classList.toggle('final', Boolean(s.last));
    let t = null;
    try { t = s.target ? await s.target() : null; } catch {}
    tr.target = t;
    tr.nav = s.nav ? s.nav() : null;
    place();
    card.classList.remove('swap');
    tr.el.classList.remove('moving');
    if (s.last) burst();
    tr.busy = false;
  }
  function place() {
    if (!tr) return;
    const spot = q('.ct-spot', tr.el), card = q('.ct-card', tr.el), ping = q('.ct-ping', tr.el);
    const t = tr.target && tr.target.getBoundingClientRect();
    const n = tr.nav && tr.nav.getBoundingClientRect();
    if (n && n.width && !(t && t.left <= n.left && t.right >= n.right && t.top <= n.top && t.bottom >= n.bottom)) {
      ping.classList.remove('hidden');
      ping.style.cssText = `left:${n.left - 5}px;top:${n.top - 5}px;width:${n.width + 10}px;height:${n.height + 10}px`;
    } else ping.classList.add('hidden');
    if (!t || !t.width) {
      tr.el.classList.add('center');
      spot.style.cssText = `left:${innerWidth / 2}px;top:${innerHeight / 2}px;width:0;height:0`;
      card.style.left = `${(innerWidth - card.offsetWidth) / 2}px`;
      card.style.top = `${(innerHeight - card.offsetHeight) / 2}px`;
      return;
    }
    tr.el.classList.remove('center');
    const pad = 10;
    // a target taller than the window: frame the part on screen
    const top0 = Math.max(8, t.top - pad), bot0 = Math.min(innerHeight - 8, t.bottom + pad);
    spot.style.cssText = `left:${t.left - pad}px;top:${top0}px;width:${t.width + pad * 2}px;height:${bot0 - top0}px`;
    const cw = card.offsetWidth, ch = card.offsetHeight, gap = 20;
    let left, top;
    if (bot0 + gap + ch < innerHeight - 12) { top = bot0 + gap; left = t.left + t.width / 2 - cw / 2; }
    else if (top0 - gap - ch > 12) { top = top0 - gap - ch; left = t.left + t.width / 2 - cw / 2; }
    else if (t.right + pad + gap + cw < innerWidth - 12) { left = t.right + pad + gap; top = t.top + t.height / 2 - ch / 2; }
    else { left = t.left - pad - gap - cw; top = t.top + t.height / 2 - ch / 2; }
    card.style.left = `${Math.min(innerWidth - cw - 16, Math.max(16, left))}px`;
    card.style.top = `${Math.min(innerHeight - ch - 16, Math.max(16, top))}px`;
  }
  function burst() {
    const card = q('.ct-card', tr.el), r = card.getBoundingClientRect();
    const colors = ['var(--accent)', '#ffffff', 'var(--accent-2)', '#ffe98a'];
    for (let k = 0; k < 46; k++) {
      const p = document.createElement('i');
      p.className = 'ct-confetti';
      const a = Math.random() * Math.PI * 2, d = 120 + Math.random() * 260;
      p.style.left = `${r.left + r.width / 2}px`; p.style.top = `${r.top + 40}px`;
      p.style.setProperty('--dx', `${Math.cos(a) * d}px`);
      p.style.setProperty('--dy', `${Math.sin(a) * d * 0.7 - 60}px`);
      p.style.setProperty('--r', `${Math.random() * 720 - 360}deg`);
      p.style.background = colors[k % colors.length];
      p.style.animationDelay = `${Math.random() * 120}ms`;
      document.body.append(p);
      setTimeout(() => p.remove(), 1700);
    }
  }
  function end(how) {
    if (!tr) return;
    const el = tr.el;
    removeEventListener('keydown', tr.onKey, true);
    removeEventListener('resize', tr.onResize);
    removeEventListener('scroll', tr.onResize, true);
    tr = null;
    remember(how);
    el.classList.remove('open');
    setTimeout(() => el.remove(), 400);
    go('home');
    // 2.31.3: new players pick their sounds right after the tour (once)
    const st = typeof state !== 'undefined' ? state.settings || {} : {};
    if (!st.soundPicked) { soundNext = true; setTimeout(() => { soundNext = false; soundPick(); }, 650); }
  }

  // ------------------------------------------------------------------ after the tour: New or Legacy sounds
  const SND_TRY = [
    ['click', 'Button click', (s) => s.ui('click'), '<path d="M9 4v8.5l-2.2-1.6a1.6 1.6 0 0 0-2.1 2.4L9.5 19a3 3 0 0 0 2.3 1H16a3 3 0 0 0 3-3v-4.5a1.5 1.5 0 0 0-3 0V12M9 4a1.5 1.5 0 0 1 3 0v7m0-1.5a1.5 1.5 0 0 1 3 0V12m0-1a1.5 1.5 0 0 1 3 0"/>'],
    ['on', 'Switch on', (s) => s.ui('on'), '<rect x="2" y="7" width="20" height="10" rx="5"/><circle cx="17" cy="12" r="3"/>'],
    ['equip', 'Equip a cape', (s) => s.ui('equip'), I.shirt],
    ['launch', 'Press Play', (s) => s.ui('launch'), I.play],
    ['unlock', 'Unlock a cosmetic', (s) => s.show('rare'), I.star],
    ['error', 'Something failed', (s) => s.ui('error'), '<circle cx="12" cy="12" r="9"/><path d="M12 7.5v5M12 16h.01"/>'],
    ['open', 'Launcher start', (s) => s.open(null, true), '<path d="M4 12a8 8 0 1 0 2.3-5.7M4 4v4h4"/>'],
  ];
  function soundPick() {
    if (q('.snd-pick') || tr) return;
    const sfx = window.sfx;
    if (!sfx) return;
    const before = Boolean(sfx.legacy);
    let pick = before ? 'legacy' : 'new';
    const el = document.createElement('div');
    el.className = 'snd-pick';
    const card = (id, title, sub) => `<div class="sp-style${pick === id ? ' on' : ''}" data-style="${id}" data-quiet>
        <div class="sp-style-head"><div class="sp-wave">${'<i></i>'.repeat(7)}</div><div><b>${title}</b><small>${sub}</small></div><span class="sp-radio"></span></div>
        <div class="sp-tries">${SND_TRY.map(([k, label, , icon]) => `<button type="button" data-try="${k}" data-quiet><svg viewBox="0 0 24 24">${icon}</svg><span>${label}</span></button>`).join('')}</div>
      </div>`;
    el.innerHTML = `<div class="cto-card sp-card">
        <div class="cto-glow"></div>
        <small class="cto-eyebrow">One last thing</small>
        <h3>Pick your <span>sounds</span></h3>
        <p>Click the buttons to hear them – then choose the ones you like. You can change it any time in Settings → Sounds.</p>
        <div class="sp-styles">${card('new', 'New sounds', 'Real recorded sounds – soft and modern')}${card('legacy', 'Legacy sounds', 'The classic synth sounds from before')}</div>
        <button class="cto-go sp-go" data-quiet><i></i><span></span><svg viewBox="0 0 24 24"><path d="M5 12l5 5L20 7"/></svg></button>
      </div>`;
    document.body.append(el);
    const label = () => { q('.sp-go span', el).textContent = pick === 'legacy' ? 'Use Legacy sounds' : 'Use New sounds'; };
    const select = (id) => {
      pick = id;
      sfx.legacy = id === 'legacy'; // what the buttons play from now on
      qa('.sp-style', el).forEach((c) => c.classList.toggle('on', c.dataset.style === id));
      label();
    };
    label();
    requestAnimationFrame(() => el.classList.add('open'));
    el.addEventListener('click', (e) => {
      const t = e.target.closest('[data-try]');
      const c = e.target.closest('.sp-style');
      if (c && c.dataset.style !== pick) select(c.dataset.style);
      if (t) {
        const one = SND_TRY.find((x) => x[0] === t.dataset.try);
        try { one[2](sfx); } catch {}
        t.classList.remove('ping'); void t.offsetWidth; t.classList.add('ping');
        const w = q('.sp-wave', c); if (w) { w.classList.remove('play'); void w.offsetWidth; w.classList.add('play'); }
      } else if (c && !e.target.closest('button')) sfx.ui('click');
    });
    q('.sp-go', el).addEventListener('click', () => {
      try {
        if (typeof saveSettings === 'function') saveSettings({ soundStyle: pick, soundPicked: true });
        else api.settings.set({ soundStyle: pick, soundPicked: true });
        if (typeof soundUi === 'function' && typeof state !== 'undefined') soundUi({ ...state.settings, soundStyle: pick });
      } catch {}
      sound('done');
      el.classList.remove('open');
      setTimeout(() => el.remove(), 450);
    });
  }

  // ------------------------------------------------------------------ first start: offer it once nothing else is on screen
  async function maybeOffer(settings) {
    if (!settings || settings.clientTour !== 'new') { settled = true; return; }
    const end = Date.now() + 90000;
    await wait(1800);
    let calm = 0;
    while (Date.now() < end) {
      const el = document.elementFromPoint(innerWidth / 2, innerHeight / 2);
      const free = el && el.closest('#app') && !el.closest('.modal, .overlay, dialog');
      const splash = qa('#splash, .splash, .start-intro').some((s) => visible(s));
      calm = free && !splash && !document.hidden ? calm + 1 : 0;
      // 2.38: after the welcome setup the tour starts by itself (the player pressed Finish for it)
      if (calm >= 3) { if (typeof state !== 'undefined' && state.welcomeTour) { state.welcomeTour = false; return start(); } return offer(); }
      await wait(700);
    }
    settled = true; // never calm enough – the others may go on
  }

  const btn = q('#tour-start');
  if (btn) btn.addEventListener('click', () => start());

  window.TOUR = { offer, start, maybeOffer, soundPick, busy, reset };
})();
