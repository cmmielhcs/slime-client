/* Slime+ (2.26.7): the golden button's hover show, its own buy window, the gold flash after buying and the tour of
   everything Slime+ unlocks. window.PlusUI = { openBuy, welcome, tour, flash, earnRow } */
(() => {
  const q = (s, r = document) => r.querySelector(s);
  const qa = (s, r = document) => [...r.querySelectorAll(s)];
  const sound = (k) => { try { if (window.sfx && window.sfx.plus) window.sfx.plus(k); } catch {} };
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const price = () => { const u = user(); return (u && u.plusPrice) || state.catalog.plusPrice || 5000; };

  // ------------------------------------------------------------------ sparks (button hover, stars bursting)
  function sparks(x, y, n = 12, spread = 70, cls = '') {
    for (let i = 0; i < n; i++) {
      const s = document.createElement('i');
      s.className = `px-spark ${cls}`;
      const a = Math.random() * Math.PI * 2, d = spread * (0.45 + Math.random() * 0.75);
      s.style.left = `${x}px`; s.style.top = `${y}px`;
      s.style.setProperty('--dx', `${Math.cos(a) * d}px`);
      s.style.setProperty('--dy', `${Math.sin(a) * d - 10}px`);
      s.style.setProperty('--s', (0.6 + Math.random() * 0.9).toFixed(2));
      s.style.animationDelay = `${Math.random() * 80}ms`;
      document.body.append(s);
      setTimeout(() => s.remove(), 1100);
    }
  }

  // ------------------------------------------------------------------ the Get Slime+ button
  // Every player sees the golden shine; only who can afford it (5,000 SP or more) gets the big hover show.
  const cta = q('#plus-buy');
  let hoverTimer = null;
  cta.addEventListener('mouseenter', () => {
    if (!cta.classList.contains('afford')) return;
    sound('hover');
    const burst = () => {
      const r = cta.getBoundingClientRect();
      sparks(r.left + Math.random() * r.width, r.top + Math.random() * r.height, 4, 60);
    };
    const r = cta.getBoundingClientRect();
    sparks(r.left + r.width / 2, r.top + r.height / 2, 22, 110);
    clearInterval(hoverTimer);
    hoverTimer = setInterval(burst, 180);
  });
  cta.addEventListener('mouseleave', () => clearInterval(hoverTimer));
  cta.addEventListener('click', () => clearInterval(hoverTimer));

  // ------------------------------------------------------------------ the Slime+ window
  let root = null, dustRaf = 0, busy = false;
  function build() {
    root = document.createElement('div');
    root.className = 'plusx';
    root.innerHTML = `<canvas class="px-dust"></canvas><div class="px-rays"></div>
      <div class="px-card">
        <button class="px-close" title="Close"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button>
        <div class="px-left">
          <div class="px-halo"><i></i><i></i><i></i></div>
          <div class="px-orbit"><b></b><b></b><b></b><b></b><b></b></div>
          <img class="px-badge" alt="">
          <div class="px-rank">★ RANK</div>
        </div>
        <div class="px-right">
          <span class="px-tag">THE GOLDEN RANK</span>
          <h2 class="px-title">Slime<span>+</span></h2>
          <p class="px-sub">Everything below in one go – yours forever, no subscription.</p>
          <div class="px-perks"></div>
          <div class="px-wallet">
            <div><span>Your balance</span><b class="px-bal"></b></div>
            <svg viewBox="0 0 24 24"><path d="M5 12h14M13 6l6 6-6 6"/></svg>
            <div><span>After purchase</span><b class="px-after"></b></div>
          </div>
          <button class="px-buy"><i class="px-buy-sheen"></i><span class="px-buy-label"></span><i class="spinner"></i></button>
          <div class="px-foot"><button class="px-gift">Gift Slime+ to a friend</button><button class="px-cancel">Maybe later</button></div>
        </div>
      </div>`;
    document.body.append(root);
    // the perks of the shop card, short
    for (const p of qa('#plus-card .perk')) {
      const d = document.createElement('div');
      d.className = 'px-perk';
      d.innerHTML = p.querySelector('svg').outerHTML;
      const b = document.createElement('b');
      b.textContent = p.querySelector('b').textContent;
      d.append(b);
      d.title = p.querySelector('span').textContent;
      q('.px-perks', root).append(d);
    }
    q('.px-close', root).addEventListener('click', close);
    q('.px-cancel', root).addEventListener('click', close);
    q('.px-gift', root).addEventListener('click', () => { close(); openBuy('plus', undefined, true); });
    root.addEventListener('mousedown', (e) => { if (e.target === root || e.target.classList.contains('px-rays')) close(); });
    addEventListener('keydown', (e) => { if (e.key === 'Escape' && root.classList.contains('open')) close(); });
    q('.px-buy', root).addEventListener('click', buy);
  }

  function fill() {
    const u = user();
    const bal = u ? u.points : 0, p = price(), short = bal < p, online = state.account && state.account.online;
    q('.px-badge', root).src = state.catalog.badgePlus;
    q('.px-bal', root).textContent = `${pts(bal)} SP`;
    const after = q('.px-after', root);
    after.textContent = `${pts(bal - p)} SP`;
    after.classList.toggle('short', short);
    const btn = q('.px-buy', root);
    btn.disabled = !online || short;
    btn.classList.toggle('ready', online && !short);
    q('.px-buy-label', root).textContent = !online ? 'Server offline' : short ? `Need ${pts(p - bal)} more SP` : `Unlock Slime+ · ${pts(p)} SP`;
  }

  function dust() {
    const c = q('.px-dust', root), g = c.getContext('2d');
    const parts = [];
    let last = performance.now();
    const loop = (now) => {
      if (!root.classList.contains('open')) return;
      const dt = Math.min(50, now - last); last = now;
      if (c.width !== innerWidth || c.height !== innerHeight) { c.width = innerWidth; c.height = innerHeight; }
      if (parts.length < 90) parts.push({ x: Math.random() * c.width, y: c.height + 10, v: 0.02 + Math.random() * 0.05, r: 0.6 + Math.random() * 2.2, w: Math.random() * 6, a: 0.3 + Math.random() * 0.6 });
      g.clearRect(0, 0, c.width, c.height);
      for (let i = parts.length - 1; i >= 0; i--) {
        const p = parts[i];
        p.y -= p.v * dt; p.w += dt * 0.002; p.x += Math.sin(p.w) * 0.3;
        if (p.y < -10) { parts.splice(i, 1); continue; }
        g.globalAlpha = p.a * Math.min(1, (c.height - p.y) / 200);
        g.fillStyle = p.r > 2 ? '#fff3c4' : '#ffc94d';
        g.shadowColor = '#ffc94d'; g.shadowBlur = 8;
        g.beginPath(); g.arc(p.x, p.y, p.r, 0, Math.PI * 2); g.fill();
      }
      dustRaf = requestAnimationFrame(loop);
    };
    cancelAnimationFrame(dustRaf);
    dustRaf = requestAnimationFrame(loop);
  }

  function openPlusBuy() {
    if (!root) build();
    fill();
    root.classList.remove('open');
    void root.offsetWidth;
    root.classList.add('open');
    sound('open');
    dust();
  }
  function close() {
    if (!root || busy) return;
    root.classList.remove('open');
    cancelAnimationFrame(dustRaf);
  }

  async function buy() {
    const btn = q('.px-buy', root);
    if (btn.disabled || busy) return;
    busy = true;
    btn.classList.add('loading');
    try {
      state.account = await api.account.buy('plus');
      busy = false;
      close();
      renderAccount();
      if (typeof bumpWallet === 'function') bumpWallet();
      const img = document.createElement('img');
      img.src = state.catalog.badgePlus;
      celebrate({ tier: 'plus', item: img, sub: 'Golden badge, Slime+ cosmetics, custom nametags, your song on your nametag, 2× Slimepoints, 35 % off Apex and more – all yours.', onClose: () => welcome() });
    } catch (e) {
      toast(cleanError(e), 'error');
    } finally {
      busy = false;
      btn.classList.remove('loading');
    }
  }

  // ------------------------------------------------------------------ the gold flash: Slime+ is on
  function flash() {
    sound('flash');
    const f = document.createElement('div');
    f.className = 'px-flash';
    f.innerHTML = '<div class="px-flash-ring"></div><div class="px-flash-text"><small>★ RANK UNLOCKED</small>Slime+ activated</div>';
    document.body.append(f);
    document.body.classList.add('plus-glow');
    const r = q('#plus-buy') && q('#plus-buy').getBoundingClientRect();
    for (let i = 0; i < 6; i++) setTimeout(() => sparks(innerWidth * (0.15 + Math.random() * 0.7), innerHeight * (0.2 + Math.random() * 0.6), 16, 140), i * 120);
    if (r && r.width) sparks(r.left + r.width / 2, r.top + r.height / 2, 20, 100);
    setTimeout(() => document.body.classList.remove('plus-glow'), 2600);
    setTimeout(() => f.remove(), 2700);
  }
  function welcome() {
    flash();
    setTimeout(() => tour(), 2300);
  }

  // ------------------------------------------------------------------ the 2× Slimepoints row in the shop
  let counting = false;
  const EARN = {
    free: { daily: '+100–300', play: '+25', plus: '2×', plusSub: 'With Slime+' },
    plus: { daily: '+200–600', play: '+50', plus: '2×', plusSub: 'Slime+ active ★' },
  };
  function earnRow(plus) {
    if (counting || !q('#earn-daily')) return;
    const v = plus ? EARN.plus : EARN.free;
    q('#earn-daily b').textContent = v.daily;
    q('#earn-play b').textContent = v.play;
    q('#earn-plus b').textContent = v.plus;
    q('#earn-plus span').textContent = v.plusSub;
    for (const id of ['#earn-daily', '#earn-play', '#earn-plus']) q(id).classList.toggle('gold', plus);
  }
  /** The numbers climb from the normal to the Slime+ amounts, one card after another, and turn gold. */
  async function countUp() {
    counting = true;
    const cards = [['#earn-daily', [100, 300], [200, 600]], ['#earn-play', [25], [50]]];
    for (const [id] of cards) q(id).classList.remove('gold');
    q('#earn-daily b').textContent = EARN.free.daily;
    q('#earn-play b').textContent = EARN.free.play;
    q('#earn-plus').classList.remove('gold');
    q('#earn-plus span').textContent = EARN.free.plusSub;
    await wait(500);
    for (const [id, from, to] of cards) {
      const el = q(id), b = q('b', el);
      el.classList.add('counting');
      const t0 = performance.now(), dur = 1300;
      let lastTick = 0;
      await new Promise((done) => {
        const step = (now) => {
          const k = Math.min(1, (now - t0) / dur), e = 1 - Math.pow(1 - k, 3);
          const v = from.map((f, i) => Math.round(f + (to[i] - f) * e));
          b.textContent = `+${v.join('–')}`;
          if (now - lastTick > 70 && k < 1) { lastTick = now; sound('tick'); }
          if (k < 1) requestAnimationFrame(step); else done();
        };
        requestAnimationFrame(step);
      });
      el.classList.remove('counting');
      el.classList.add('gold', 'pop');
      sound('count');
      const r = el.getBoundingClientRect();
      sparks(r.left + 40, r.top + r.height / 2, 18, 90);
      setTimeout(() => el.classList.remove('pop'), 700);
      await wait(350);
    }
    const p = q('#earn-plus');
    q('span', p).textContent = EARN.plus.plusSub;
    p.classList.add('gold', 'pop');
    setTimeout(() => p.classList.remove('pop'), 700);
    counting = false;
  }

  // ------------------------------------------------------------------ the stars of the profile card burst
  async function burstStars() {
    const stars = qa('.pe-star-fx');
    await wait(450);
    let n = 0;
    for (const s of stars) {
      const chip = s.closest('.pe-chip');
      const r = s.getBoundingClientRect();
      s.classList.add('boom');
      if (r.width) sparks(r.left + r.width / 2, r.top + r.height / 2, 14, 55, 'small');
      if (chip) chip.classList.add('pe-gold');
      if (n++ < 10) sound('star');
      setTimeout(() => s.remove(), 600);
      await wait(130);
    }
    if (window.P && P.showUnlockStars) P.showUnlockStars(false);
  }

  // ------------------------------------------------------------------ the tour
  const tab = (id) => { const b = q(`#wardrobe-tabs [data-tab="${id}"]`); if (b) b.click(); };
  async function waitFor(sel, ms = 6000) {
    const end = Date.now() + ms;
    while (Date.now() < end) { if (q(sel)) return q(sel); await wait(100); }
    return null;
  }
  const STEPS = [
    { title: 'Your golden Slime+ badge', text: 'It is in Wardrobe → Badge. Pick it, and every Slime Client player sees the golden Slime logo next to your name in game.',
      show: async () => { go('wardrobe'); tab('badge'); }, target: () => q('#wardrobe-tabs [data-tab="badge"]') },
    { title: 'Members-only cosmetics', text: 'The Slime+ cape, shield and bandana are yours now. Find them in your Wardrobe under Capes, Shields and Bandanas.',
      show: async () => { go('wardrobe'); tab('capes'); }, target: () => q('#wardrobe-tabs') },
    { title: 'Custom nametags', text: 'Every colour, gradient and motion for your name – customize your nametag here in Wardrobe → Custom Tag.',
      show: async () => { go('wardrobe'); tab('nametag'); }, target: () => q('#wardrobe-tabs [data-tab="nametag"]') },
    { title: 'Song on your nametag', text: 'You can customize the song on your nametag in-game – show what you are listening to, with lyrics and styles.', icon: '♪' },
    { title: '2× Slimepoints', text: 'From now on everything counts double: the daily login streak and every 10 minutes in game.',
      show: async () => { go('shop'); if (window.ShopTabs) ShopTabs.show('earn'); await wait(250); const r = q('.earn-row'); if (r) r.scrollIntoView({ block: 'center', behavior: 'smooth' }); await wait(450); },
      target: () => q('.earn-row'), run: countUp },
    { title: 'Profile card styles', text: 'Aurora, Sparkle, the animations, animated borders and all themes – unlocked. Make your card shine.',
      show: async () => { if (window.P && P.showUnlockStars) P.showUnlockStars(true); go('profile'); const el = await waitFor('#pe-anims .pe-chip'); if (el) { el.closest('.pe-sec').scrollIntoView({ block: 'center' }); await wait(300); } },
      target: () => { const a = q('#pe-anims'); return a && a.closest('.pe-sec'); }, run: burstStars },
    { title: 'Interactive backgrounds', text: 'New for Slime+: launcher backgrounds that move with your music – your Spotify cover pounding to the beat, a spinning vinyl, an equalizer and more. Pick one in Settings → Background.', icon: '♪',
      show: async () => { go('settings'); const el = await waitFor('#bg-interactive'); if (el) { el.scrollIntoView({ block: 'start', behavior: 'smooth' }); await wait(500); } },
      target: () => q('#bg-interactive') },
    { title: 'You are all set ★', text: 'Enjoy Slime+! Every perk is listed again in Shop → Slime+.', icon: '★', last: true },
  ];

  let tr = null;
  function tour() {
    if (tr) return;
    tr = { i: -1, el: document.createElement('div') };
    tr.el.className = 'ptour';
    tr.el.innerHTML = `<div class="pt-block"></div><div class="pt-spot"></div>
      <div class="pt-card"><div class="pt-icon"></div><small class="pt-count"></small><h4></h4><p></p>
        <div class="pt-foot"><button class="pt-skip">Skip tour</button><div class="pt-dots"></div><button class="pt-next"><i></i><span>Next</span></button></div></div>`;
    document.body.append(tr.el);
    q('.pt-dots', tr.el).innerHTML = STEPS.map(() => '<i></i>').join('');
    q('.pt-next', tr.el).addEventListener('click', () => next());
    q('.pt-skip', tr.el).addEventListener('click', () => end());
    tr.onResize = () => place();
    addEventListener('resize', tr.onResize);
    requestAnimationFrame(() => tr.el.classList.add('open'));
    next();
  }
  async function next() {
    if (!tr || tr.busy) return;
    if (tr.i >= STEPS.length - 1) return end();
    tr.busy = true;
    tr.i++;
    const s = STEPS[tr.i], card = q('.pt-card', tr.el);
    if (tr.i > 0) sound('step');
    card.classList.add('swap');
    if (s.show) await s.show();
    await wait(260);
    q('.pt-count', card).textContent = s.last ? 'Slime+' : `${tr.i + 1} of ${STEPS.length - 1}`;
    q('h4', card).textContent = s.title;
    q('p', card).textContent = s.text;
    q('.pt-icon', card).textContent = s.icon || '';
    q('.pt-icon', card).classList.toggle('hidden', !s.icon);
    q('.pt-next span', card).textContent = s.last ? "Let's go" : 'Next';
    q('.pt-skip', card).classList.toggle('hidden', Boolean(s.last));
    qa('.pt-dots i', card).forEach((d, i) => d.classList.toggle('on', i <= tr.i));
    tr.target = s.target ? s.target() : null;
    place();
    card.classList.remove('swap');
    if (s.run) { await s.run(); }
    tr.busy = false;
  }
  function place() {
    if (!tr) return;
    const spot = q('.pt-spot', tr.el), card = q('.pt-card', tr.el);
    const t = tr.target && tr.target.getBoundingClientRect();
    if (!t || !t.width) {
      tr.el.classList.add('center');
      spot.style.cssText = `left:${innerWidth / 2}px;top:${innerHeight / 2}px;width:0;height:0`;
      card.style.left = `${(innerWidth - card.offsetWidth) / 2}px`;
      card.style.top = `${(innerHeight - card.offsetHeight) / 2}px`;
      return;
    }
    tr.el.classList.remove('center');
    const pad = 10;
    spot.style.cssText = `left:${t.left - pad}px;top:${t.top - pad}px;width:${t.width + pad * 2}px;height:${t.height + pad * 2}px`;
    const cw = card.offsetWidth, ch = card.offsetHeight;
    const below = t.bottom + pad + 18 + ch < innerHeight;
    const top = below ? t.bottom + pad + 18 : Math.max(16, t.top - pad - 18 - ch);
    const left = Math.min(innerWidth - cw - 16, Math.max(16, t.left + t.width / 2 - cw / 2));
    card.style.left = `${left}px`;
    card.style.top = `${top}px`;
  }
  function end() {
    if (!tr) return;
    const el = tr.el;
    removeEventListener('resize', tr.onResize);
    if (window.P && P.showUnlockStars) P.showUnlockStars(false);
    tr = null;
    counting = false;
    earnRow(isPlus());
    el.classList.remove('open');
    setTimeout(() => el.remove(), 400);
  }

  window.PlusUI = { openBuy: openPlusBuy, welcome, tour, flash, earnRow };
  earnRow(isPlus());
})();
