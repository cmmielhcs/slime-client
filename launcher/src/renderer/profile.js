/* Slime Client – 2.19: profile cards. Your own card (the Account button at the bottom of the rail opens it) with a live
   editor – everybody gets themes, borders, patterns, stats and a small showcase; Slime+ adds own colours, animations,
   animated borders, more stats and a bigger showcase – and your friends' cards with their wishlist, where you gift
   straight from. The server checks everything again (extras.js cleanProfile). Uses app.js's helpers. */
(() => {
  const P = (window.P = {});
  const LIST = { cape: 'capes', shield: 'shields', wings: 'wings', bandana: 'bandanas', companion: 'companions', death: 'deaths', aura: 'auras', armor: 'armors', emote: 'emotes', tag: 'nametags' };
  const KEY_OF = Object.fromEntries(Object.entries(LIST).map(([k, v]) => [v, k]));
  const RARITY_COLOR = { rare: '#4DB8FF', epic: '#C77DFF', legendary: '#FF9F43', mythic: '#FF4DD8', ultra: '#FF3B5C', common: '#9FB2A5', exclusive: '#FFC94D', bundle: '#7CFF6B' };
  const THEME = {
    slime: ['#7CFF6B', '#2BB3FF'], ocean: ['#2BB3FF', '#1B4DFF'], sunset: ['#FF8A3D', '#FF3D7F'], grape: ['#A45CFF', '#5C2BFF'],
    cherry: ['#FF5C8A', '#FFB3C7'], gold: ['#FFD34A', '#FF9A1F'], ice: ['#BFF4FF', '#6FB8FF'], midnight: ['#5C6BFF', '#1A1F5C'],
    forest: ['#3FD35A', '#1F5A2A'], lava: ['#FF4A1F', '#FFB01F'],
    // Slime+
    custom: null, aurora: ['#5CFFB0', '#7A5CFF'], galaxy: ['#7A5CFF', '#FF4DD8'], holo: ['#9FFFFF', '#FF9FFF'], toxic: ['#B6FF1F', '#1FFF8A'], royal: ['#FFD34A', '#6A1FFF'],
  };
  const NAMES = {
    themes: { slime: 'Slime', ocean: 'Ocean', sunset: 'Sunset', grape: 'Grape', cherry: 'Cherry', gold: 'Gold', ice: 'Ice', midnight: 'Midnight', forest: 'Forest', lava: 'Lava',
      custom: 'Your colours', aurora: 'Aurora', galaxy: 'Galaxy', holo: 'Holo', toxic: 'Toxic', royal: 'Royal' },
    anims: { none: 'None', aurora: 'Aurora', sparkle: 'Sparkle', pulse: 'Pulse', rainbow: 'Rainbow', flames: 'Flames', stars: 'Stars', glitch: 'Glitch', matrix: 'Matrix', bubbles: 'Bubbles', snow: 'Snow', hearts: 'Hearts' },
    borders: { none: 'None', solid: 'Solid', double: 'Double', glow: 'Glow', rainbow: 'Rainbow', shine: 'Shine', fire: 'Fire', electric: 'Electric' },
    patterns: { none: 'None', dots: 'Dots', grid: 'Grid', stripes: 'Stripes', waves: 'Waves', hex: 'Hex' },
  };
  const STAT = {
    favserver: ['Favorite server', (v) => v || '—'], kd: ['K/D', (v) => Number(v || 0).toFixed(2)],
    kills: ['Kills', (v) => pts(v)], wins: ['Wins', (v) => pts(v)],
    accuracy: ['Hit accuracy', (v) => (v == null ? '—' : `${v}%`)], bestcombo: ['Best combo', (v) => `${v || 0} hits`], killstreak: ['Best killstreak', (v) => pts(v || 0)],
    playtime: ['Playtime', (v) => hours(v)],
    passlevel: ['Battle Pass', (v, s) => `${s.apex ? '◆ ' : ''}Lv ${v || 0}`], streak: ['Login streak', (v) => `${v || 0} day${v === 1 ? '' : 's'}`],
    beststreak: ['Best streak', (v) => `${v || 0} day${v === 1 ? '' : 's'}`], cosmetics: ['Cosmetics', (v) => pts(v)],
    collection: ['Collection', (v, s) => `${v || 0} / ${s.collectionTotal || 0}`], servers: ['Servers played', (v) => pts(v)],
    membersince: ['Member since', (v) => (v ? new Date(v).toLocaleDateString('en-GB', { month: 'short', year: 'numeric' }) : '—')],
    gifts: ['Gifts sent', (v) => pts(v)], badges: ['Badges', (v) => pts(v)],
  };
  const catItem = (type, id) => (state.catalog[LIST[type]] || []).find((i) => i.id === id);
  const online = () => Boolean(state.account && state.account.online && !state.account.offline);
  const req = (m, p, b) => (window.R ? R.req(m, p, b) : api.account.request(m, p, b).then((r) => r.result));

  // ===================================================================== the card
  function itemTile(type, item, extra = '') {
    const t = document.createElement('div');
    t.className = `pc-item r-${item.rarity || 'common'}`;
    t.style.setProperty('--rc', RARITY_COLOR[item.rarity] || '#7CFF6B');
    const list = LIST[type] || type;
    let vis;
    try { vis = list === 'nametags' ? nametagCanvas(item, 1.6) : list === 'bundle' ? null : cosmeticCanvas(item, list); } catch { vis = null; }
    if (!vis) { vis = document.createElement('i'); vis.className = 'pc-noimg'; vis.textContent = '★'; }
    t.append(vis);
    t.insertAdjacentHTML('beforeend', `<b>${esc(item.name)}</b>${extra}`);
    return t;
  }
  const colors = (p) => (p.theme === 'custom' ? [p.c1, p.c2] : THEME[p.theme] || THEME.slime);

  /** Builds a card element from a card view (GET /api/profile). */
  function buildCard(v, opts = {}) {
    const p = v.profile;
    const [c1, c2] = colors(p);
    const el = document.createElement('div');
    el.className = `pcard theme-${p.theme} border-${p.border} pattern-${p.pattern} anim-${p.anim}${opts.preview ? ' preview' : ''}`;
    el.style.setProperty('--c1', c1); el.style.setProperty('--c2', c2);
    const badges = (v.badges || []).filter((b) => b !== 'slime');
    const statKeys = opts.allStats ? p.stats : Object.keys(STAT).filter((k) => p.stats.includes(k));
    el.innerHTML = `<div class="pc-inner">
      <div class="pc-pattern"></div><canvas class="pc-fx"></canvas>
      <div class="pc-head">
        <span class="pc-face"><img alt="" /><i class="pc-dot ${v.online ? 'on' : ''}" title="${v.online ? 'Online' : 'Offline'}"></i></span>
        <div class="pc-id">
          <div class="pc-name"><span class="pc-badge"></span><b>${esc(v.name)}</b></div>
          <div class="pc-tags">${v.owner ? '<span class="rank-pill plus">♛ Owner</span>' : v.plus ? '<span class="rank-pill plus">★ Slime+</span>' : '<span class="rank-pill">Member</span>'}
            ${v.stats && v.stats.apex ? '<span class="pass-chip apex">◆ Apex</span>' : ''}
            ${v.discord && p.showDiscord !== false ? `<span class="pc-discord" title="Discord${v.discord.username && v.discord.username !== v.discord.name ? ` · @${esc(v.discord.username)}` : ''}"><svg viewBox="0 0 127.14 96.36"><path d="${window.DISCORD_PATH || ''}"/></svg>${esc(v.discord.name || v.discord.username)}</span>` : ''}</div>
          ${p.bio ? `<p class="pc-bio">${esc(p.bio)}</p>` : ''}
        </div>
      </div>
      ${p.stats.length ? `<div class="pc-stats">${p.stats.map((k) => STAT[k] ? `<div class="pc-stat"><b>${esc(String(STAT[k][1](v.stats[k], v.stats)))}</b><span>${STAT[k][0]}</span></div>` : '').join('')}</div>` : ''}
      <div class="pc-sec pc-show hidden"><h5>Showcase</h5><div class="pc-items"></div></div>
      <div class="pc-sec pc-col"><h5>Collection</h5><div class="pc-bars">${(v.collections || []).map((c) => `<div class="pc-bar ${c.done ? 'done' : ''}" style="--rc:${RARITY_COLOR[c.rarity]}" title="${esc(c.name)}${c.done ? ' – complete!' : ''}">
        <span>${c.rarity === 'ultra' ? 'ULTRA' : c.rarity[0].toUpperCase() + c.rarity.slice(1)}</span><i><i style="width:${c.total ? (c.owned / c.total) * 100 : 0}%"></i></i><b>${c.owned}/${c.total}</b></div>`).join('')}</div></div>
      ${badges.length ? '<div class="pc-sec pc-badges"><h5>Badges</h5><div class="pc-blist"></div></div>' : ''}
      <div class="pc-sec pc-wish hidden"><h5>Wishlist</h5><div class="pc-items"></div></div>
    </div>`;
    const img = $('.pc-face img', el);
    if (v.self && $('#rail-head').src) img.src = $('#rail-head').src; else friendHead(v.name, img);
    badgeEl($('.pc-badge', el), v.badge || 'slime');
    if (badges.length) for (const b of badges) { const s = document.createElement('span'); s.title = badgeDef(b).name; $('.pc-blist', el).append(badgeEl(s, b)); }
    // showcase
    const show = (p.showcase || []).map((s) => [s.type, catItem(s.type, s.id)]).filter(([, i]) => i);
    if (show.length) { $('.pc-show', el).classList.remove('hidden'); for (const [t, i] of show) $('.pc-show .pc-items', el).append(itemTile(t, i)); }
    // wishlist with gift buttons
    const wish = v.wishlist || [];
    if (wish.length && (p.showWishlist || v.self)) {
      $('.pc-wish', el).classList.remove('hidden');
      for (const w of wish.slice(0, 12)) {
        const it = w.type === 'bundle' ? (state.catalog.bundles || []).find((b) => b.id === w.id) : catItem(w.type, w.id);
        if (!it) continue;
        const tile = itemTile(w.type === 'bundle' ? 'bundle' : w.type, { ...it, rarity: w.rarity },
          v.self ? `<small>${w.inShop ? 'In the shop today' : 'Not in the shop'}</small>`
            : w.canGift ? '<button class="btn btn-accent pc-gift">🎁 Gift</button>' : '<small>Not in the shop today</small>');
        const g = $('.pc-gift', tile);
        if (g) g.addEventListener('click', () => giftFrom(v.name, w, it));
        $('.pc-wish .pc-items', el).append(tile);
      }
    }
    startFx(el, p.anim, c1, c2);
    return el;
  }

  /** Gift something from a friend's wishlist: the normal gift dialog, their name already in. */
  function giftFrom(name, w, it) {
    closeCard();
    if (w.type === 'bundle') openBuy('bundle', it, true); else openBuy(LIST[w.type], it, true);
    setTimeout(() => { const n = $('#gift-name'); n.value = name; n.dispatchEvent(new Event('input')); }, 80);
  }

  // ===================================================================== animations (Slime+)
  const fxCards = new Set();
  function startFx(el, anim, c1, c2) {
    const cv = $('.pc-fx', el);
    if (!cv || ['none', 'aurora', 'pulse', 'rainbow', 'glitch'].includes(anim)) return; // those are CSS
    fxCards.add({ el, cv, anim, c1, c2, parts: [], t0: performance.now() });
    if (fxCards.size === 1) requestAnimationFrame(fxLoop);
  }
  const rnd = (a, b) => a + Math.random() * (b - a);
  function spawn(a, w, h) {
    switch (a.anim) {
      case 'sparkle': return { x: rnd(0, w), y: rnd(0, h), life: 0, max: rnd(40, 90), s: rnd(2, 5) };
      case 'stars': return { x: rnd(0, w), y: rnd(0, h), life: 0, max: rnd(120, 260), s: rnd(0.6, 1.8), tw: rnd(0, 6) };
      case 'bubbles': return { x: rnd(0, w), y: h + 10, vy: rnd(0.3, 0.9), r: rnd(3, 10), life: 0, max: 900, wob: rnd(0, 6) };
      case 'snow': return { x: rnd(0, w), y: -6, vy: rnd(0.3, 0.8), r: rnd(1, 3), life: 0, max: 1200, wob: rnd(0, 6) };
      case 'hearts': return { x: rnd(0, w), y: h + 10, vy: rnd(0.4, 0.9), s: rnd(5, 10), life: 0, max: 900, wob: rnd(0, 6) };
      case 'flames': return { x: rnd(0, w), y: h + 4, vy: rnd(0.8, 1.8), r: rnd(6, 16), life: 0, max: rnd(50, 90) };
      case 'matrix': return { x: Math.floor(rnd(0, w / 12)) * 12, y: -14, vy: rnd(1.5, 3.5), life: 0, max: 600, ch: [] };
      default: return null;
    }
  }
  const RATE = { sparkle: 0.5, stars: 0.25, bubbles: 0.12, snow: 0.35, hearts: 0.08, flames: 1.4, matrix: 0.18 };
  function fxLoop() {
    for (const a of fxCards) {
      if (!a.el.isConnected) { fxCards.delete(a); continue; }
      const { cv } = a, w = cv.clientWidth, h = cv.clientHeight;
      if (!w || !h) continue;
      if (cv.width !== w || cv.height !== h) { cv.width = w; cv.height = h; }
      const g = cv.getContext('2d');
      g.clearRect(0, 0, w, h);
      for (let n = RATE[a.anim] || 0; n > 0; n--) if (Math.random() < n && a.parts.length < 160) { const s = spawn(a, w, h); if (s) a.parts.push(s); }
      const t = (performance.now() - a.t0) / 1000;
      a.parts = a.parts.filter((q) => (q.life++ < q.max) && q.y > -30 && q.y < h + 30);
      for (const q of a.parts) {
        const k = q.life / q.max;
        switch (a.anim) {
          case 'sparkle': {
            const al = Math.sin(k * Math.PI), s = q.s * al;
            g.fillStyle = q.x % 2 > 1 ? a.c1 : a.c2; g.globalAlpha = al;
            g.beginPath(); g.moveTo(q.x, q.y - s * 2); g.lineTo(q.x + s * 0.5, q.y - s * 0.5); g.lineTo(q.x + s * 2, q.y); g.lineTo(q.x + s * 0.5, q.y + s * 0.5);
            g.lineTo(q.x, q.y + s * 2); g.lineTo(q.x - s * 0.5, q.y + s * 0.5); g.lineTo(q.x - s * 2, q.y); g.lineTo(q.x - s * 0.5, q.y - s * 0.5); g.fill();
            break;
          }
          case 'stars':
            g.globalAlpha = Math.sin(k * Math.PI) * (0.5 + 0.5 * Math.sin(t * 3 + q.tw)); g.fillStyle = '#fff';
            g.beginPath(); g.arc(q.x, q.y, q.s, 0, 7); g.fill(); break;
          case 'bubbles':
            q.y -= q.vy; g.globalAlpha = 0.55; g.strokeStyle = a.c1; g.lineWidth = 1.5;
            g.beginPath(); g.arc(q.x + Math.sin(t * 2 + q.wob) * 6, q.y, q.r, 0, 7); g.stroke(); break;
          case 'snow':
            q.y += q.vy; g.globalAlpha = 0.8; g.fillStyle = '#fff';
            g.beginPath(); g.arc(q.x + Math.sin(t + q.wob) * 10, q.y, q.r, 0, 7); g.fill(); break;
          case 'hearts': {
            q.y -= q.vy; const x = q.x + Math.sin(t * 2 + q.wob) * 8, s = q.s;
            g.globalAlpha = 0.75 * Math.min(1, (h - q.y) / 40); g.fillStyle = a.c1;
            g.beginPath(); g.moveTo(x, q.y + s * 0.9); g.bezierCurveTo(x - s * 1.4, q.y, x - s * 0.6, q.y - s, x, q.y - s * 0.3);
            g.bezierCurveTo(x + s * 0.6, q.y - s, x + s * 1.4, q.y, x, q.y + s * 0.9); g.fill(); break;
          }
          case 'flames': {
            q.y -= q.vy; const r = q.r * (1 - k);
            const gr = g.createRadialGradient(q.x, q.y, 0, q.x, q.y, Math.max(1, r));
            gr.addColorStop(0, '#FFF3B0'); gr.addColorStop(0.4, a.c1); gr.addColorStop(1, 'rgba(0,0,0,0)');
            g.globalAlpha = 0.5 * (1 - k); g.fillStyle = gr; g.beginPath(); g.arc(q.x, q.y, Math.max(1, r), 0, 7); g.fill(); break;
          }
          case 'matrix':
            q.y += q.vy; g.font = '12px monospace'; g.fillStyle = a.c1;
            for (let i = 0; i < 8; i++) { g.globalAlpha = (1 - i / 8) * 0.6; g.fillText(String.fromCharCode(0x30a0 + ((q.life + i * 7) % 90)), q.x, q.y - i * 13); }
            break;
          default:
        }
      }
      g.globalAlpha = 1;
    }
    if (fxCards.size) requestAnimationFrame(fxLoop);
  }

  // ===================================================================== your profile page
  let mine = null, draft = null, saveTimer = null, showType = 'capes';
  P.open = async function open() {
    const root = $('#profile-body');
    if (!online()) { root.innerHTML = '<div class="offline-banner">Connect to the Slime server to see and edit your profile card.</div>'; return; }
    if (!mine) root.innerHTML = '<div class="empty">Loading your card…</div>';
    try {
      mine = await req('GET', '/api/profile');
      draft = JSON.parse(JSON.stringify(mine.profile));
      render();
    } catch (e) { root.innerHTML = `<div class="empty">${esc(cleanError(e))}</div>`; }
  };

  const plusLock = () => { toast('That one is for Slime+ members ★', 'error'); };
  // 2.26.7: right after buying Slime+ the tour shows the stars of what just got unlocked once more – then they burst
  let unlockFx = false;
  P.showUnlockStars = (on) => { unlockFx = on; };
  function chip(label, on, locked, onClick, extra = '', plusOnly = false) {
    const b = document.createElement('button');
    const fx = unlockFx && plusOnly && !locked;
    b.className = `pe-chip${on ? ' on' : ''}${locked ? ' locked' : ''}${fx ? ' pe-unlock' : ''}`;
    b.innerHTML = `${extra}${esc(label)}${locked ? ' <i class="pe-star">★</i>' : fx ? ' <i class="pe-star pe-star-fx">★</i>' : ''}`;
    b.addEventListener('click', () => (locked ? plusLock() : onClick()));
    return b;
  }

  function render() {
    const root = $('#profile-body');
    const o = mine.options, plus = mine.plus || mine.owner, lim = plus ? o.limits.plus : o.limits.free;
    root.innerHTML = `<div class="pe-layout">
      <div class="pe-preview"><div class="pe-sticky"><div class="pe-card-host"></div>
        <p class="hint">${plus ? '★ Slime+: every option is yours.' : 'Slime+ members get their own colours, animations, animated borders, more stats and a bigger showcase.'}</p>
        <div class="pe-actions"><button class="btn btn-ghost" id="pe-account">Account &amp; sign-in</button>${plus ? '' : '<button class="btn btn-gold" id="pe-plus">★ Get Slime+</button>'}</div>
      </div></div>
      <div class="pe-editor">
        <div class="card pe-sec"><h4>Theme</h4><div class="pe-swatches" id="pe-themes"></div>
          <div class="pe-colors ${draft.theme === 'custom' ? '' : 'hidden'}" id="pe-colors"><label>Colour 1 <input type="color" id="pe-c1" value="${draft.c1}"></label><label>Colour 2 <input type="color" id="pe-c2" value="${draft.c2}"></label></div></div>
        <div class="card pe-sec"><h4>Animation ${plus ? '' : '<span class="pe-plus">Slime+</span>'}</h4><div class="pe-chips" id="pe-anims"></div></div>
        <div class="card pe-sec"><h4>Border</h4><div class="pe-chips" id="pe-borders"></div></div>
        <div class="card pe-sec"><h4>Pattern</h4><div class="pe-chips" id="pe-patterns"></div></div>
        <div class="card pe-sec"><h4>Stats <small id="pe-stat-n"></small></h4><div class="pe-chips" id="pe-stats"></div>
          <label class="pe-row">Favorite server <select id="pe-fav"><option value="auto">Automatic (where you play most)</option>${o.servers.map((s) => `<option value="${esc(s)}">${esc(s)}</option>`).join('')}</select></label></div>
        <div class="card pe-sec"><h4>Showcase <small id="pe-show-n"></small></h4><p class="hint">Show off cosmetics you own on your card.</p>
          <div class="pe-chips" id="pe-show-types"></div><div class="pe-owned" id="pe-owned"></div></div>
        <div class="card pe-sec"><h4>About you</h4><textarea id="pe-bio" maxlength="${lim.bio}" placeholder="A line about you…">${esc(draft.bio)}</textarea><small class="hint" id="pe-bio-n"></small>
          <div class="pe-toggles">
            <label><input type="checkbox" id="pe-wish" ${draft.showWishlist ? 'checked' : ''}> Friends see my wishlist (and can gift from it)</label>
            <label><input type="checkbox" id="pe-badges" ${draft.showBadges ? 'checked' : ''}> Show my badges</label>
            <label><input type="checkbox" id="pe-outfit" ${draft.showOutfit ? 'checked' : ''}> Friends can see my outfit</label>
            ${mine.discord ? `<label><input type="checkbox" id="pe-discord" ${draft.showDiscord !== false ? 'checked' : ''}> Show my Discord name</label>` : ''}
          </div></div>
      </div></div>`;
    $('#pe-account').addEventListener('click', () => go('settings'));
    if ($('#pe-plus')) $('#pe-plus').addEventListener('click', () => { go('shop'); openBuy('plus'); });
    const set = (patch) => { Object.assign(draft, patch); render(); queueSave(); };
    // themes
    for (const t of [...o.themes, ...o.plusThemes]) {
      const locked = !plus && o.plusThemes.includes(t);
      const [a, b] = t === 'custom' ? [draft.c1, draft.c2] : THEME[t];
      const s = chip(NAMES.themes[t] || t, draft.theme === t, locked, () => set({ theme: t }), `<i class="pe-sw" style="background:linear-gradient(135deg,${a},${b})"></i>`, o.plusThemes.includes(t));
      $('#pe-themes').append(s);
    }
    for (const id of ['c1', 'c2']) $(`#pe-${id}`).addEventListener('input', (e) => { draft[id] = e.target.value.toUpperCase(); refreshPreview(); queueSave(); });
    for (const a of o.anims) $('#pe-anims').append(chip(NAMES.anims[a] || a, draft.anim === a, !plus && a !== 'none', () => set({ anim: a }), '', a !== 'none'));
    for (const b of [...o.borders, ...o.plusBorders]) $('#pe-borders').append(chip(NAMES.borders[b] || b, draft.border === b, !plus && o.plusBorders.includes(b), () => set({ border: b }), '', o.plusBorders.includes(b)));
    for (const p of o.patterns) $('#pe-patterns').append(chip(NAMES.patterns[p] || p, draft.pattern === p, false, () => set({ pattern: p })));
    // stats
    $('#pe-stat-n').textContent = `${draft.stats.length} / ${lim.stats}${plus ? '' : ` · Slime+: ${o.limits.plus.stats}`}`;
    for (const k of o.stats) {
      const on = draft.stats.includes(k);
      $('#pe-stats').append(chip(STAT[k] ? STAT[k][0] : k, on, false, () => {
        if (on) return set({ stats: draft.stats.filter((x) => x !== k) });
        if (draft.stats.length >= lim.stats) return toast(plus ? `At most ${lim.stats} stats.` : `${lim.stats} stats at most – Slime+ shows ${o.limits.plus.stats}.`, 'error');
        set({ stats: [...draft.stats, k] });
      }));
    }
    $('#pe-fav').value = o.servers.includes(draft.favServer) ? draft.favServer : 'auto';
    $('#pe-fav').addEventListener('change', (e) => set({ favServer: e.target.value }));
    // showcase
    $('#pe-show-n').textContent = `${draft.showcase.length} / ${lim.showcase}${plus ? '' : ` · Slime+: ${o.limits.plus.showcase}`}`;
    for (const t of ['capes', 'wings', 'shields', 'bandanas', 'companions', 'auras', 'armors', 'deaths', 'emotes', 'nametags']) {
      $('#pe-show-types').append(chip(t === 'companions' ? 'Pets' : t === 'deaths' ? 'Death effects' : t[0].toUpperCase() + t.slice(1), showType === t, false, () => { showType = t; render(); }));
    }
    const owned = (state.catalog[showType] || []).filter((i) => i.id !== 'none' && !i.variantOf && owns(showType, i));
    const grid = $('#pe-owned');
    if (!owned.length) grid.innerHTML = '<p class="hint">You don\'t own any yet.</p>';
    for (const i of owned) {
      const key = KEY_OF[showType];
      const on = draft.showcase.some((s) => s.type === key && s.id === i.id);
      const tile = itemTile(key, i);
      tile.classList.toggle('on', on);
      tile.addEventListener('click', () => {
        if (on) return set({ showcase: draft.showcase.filter((s) => !(s.type === key && s.id === i.id)) });
        if (draft.showcase.length >= lim.showcase) return toast(plus ? `At most ${lim.showcase} items.` : `${lim.showcase} items at most – Slime+ shows ${o.limits.plus.showcase}.`, 'error');
        set({ showcase: [...draft.showcase, { type: key, id: i.id }] });
      });
      grid.append(tile);
    }
    // bio + toggles
    const bio = $('#pe-bio');
    const bioN = () => { $('#pe-bio-n').textContent = `${bio.value.length} / ${lim.bio}`; };
    bioN();
    bio.addEventListener('input', () => { draft.bio = bio.value; bioN(); refreshPreview(); queueSave(); });
    for (const [id, k] of [['pe-wish', 'showWishlist'], ['pe-badges', 'showBadges'], ['pe-outfit', 'showOutfit'], ['pe-discord', 'showDiscord']]) {
      if (!$(`#${id}`)) continue;
      $(`#${id}`).addEventListener('change', (e) => { draft[k] = e.target.checked; refreshPreview(); queueSave(); });
    }
    refreshPreview();
  }
  function refreshPreview() {
    const host = $('.pe-card-host');
    if (!host) return;
    host.innerHTML = '';
    host.append(buildCard({ ...mine, profile: draft }, { preview: true }));
  }
  function queueSave() {
    clearTimeout(saveTimer);
    saveTimer = setTimeout(async () => {
      try {
        mine = await req('POST', '/api/profile', { profile: draft });
        // the server may have dropped something (Slime+ ran out, an item you no longer own …)
        if (JSON.stringify(mine.profile) !== JSON.stringify(draft)) { draft = JSON.parse(JSON.stringify(mine.profile)); render(); }
        const s = $('#pe-saved');
        if (s) s.classList.add('in');
      } catch (e) { toast(cleanError(e), 'error'); }
    }, 600);
  }

  // ===================================================================== friends' cards
  function closeCard() { const m = $('#pcard-modal'); if (m) m.classList.remove('open'); }
  P.openCard = async function openCard(name) {
    let m = $('#pcard-modal');
    if (!m) {
      m = document.createElement('div');
      m.className = 'modal';
      m.id = 'pcard-modal';
      m.innerHTML = '<div class="pcard-modal-card"><button class="icon-btn pcard-close" title="Close"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button><div class="pcard-host"></div></div>';
      document.body.append(m);
      m.addEventListener('click', (e) => { if (e.target === m) closeCard(); });
      $('.pcard-close', m).addEventListener('click', closeCard);
      addEventListener('keydown', (e) => { if (e.key === 'Escape') closeCard(); });
    }
    const host = $('.pcard-host', m);
    host.innerHTML = '<div class="empty">Loading…</div>';
    m.classList.add('open');
    try {
      const v = await req('GET', `/api/profile?name=${encodeURIComponent(name)}`);
      host.innerHTML = '';
      host.append(buildCard(v));
    } catch (e) { host.innerHTML = `<div class="empty">${esc(cleanError(e))}</div>`; }
  };
  P.buildCard = buildCard;
})();
