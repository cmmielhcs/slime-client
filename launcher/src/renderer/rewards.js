/* Slime Client – 2.18: Battle Pass (Lite / Apex), login streak, crates, wishlist, outfits, party, try-on, server stats,
   cape maker ranking, clips, performance profiles and the owner's crash reports. Uses app.js's helpers (state, api, $ …). */
(() => {
  const R = (window.R = {});
  const LIST = { cape: 'capes', shield: 'shields', wings: 'wings', bandana: 'bandanas', companion: 'companions', death: 'deaths', aura: 'auras', armor: 'armors', emote: 'emotes', tag: 'nametags' };
  const TIER_COLOR = { slime: '#7CFF6B', rare: '#4DB8FF', epic: '#C77DFF', legendary: '#FF9F43', mythic: '#FF4DD8', ultra: '#FF3B5C' };
  const RARITY_OF_TIER = { slime: 'rare', rare: 'rare', epic: 'epic', legendary: 'legendary', mythic: 'mythic', ultra: 'ultra' };
  const day = () => new Date().toISOString().slice(0, 10);
  const online = () => Boolean(state.account && state.account.online && !state.account.offline);
  const catItem = (type, id) => (state.catalog[LIST[type]] || []).find((i) => i.id === id);
  const left = (ms) => {
    const m = Math.max(0, Math.round(ms / 60000)), d = Math.floor(m / 1440), h = Math.floor((m % 1440) / 60);
    return d ? `${d}d ${h}h` : h ? `${h}h ${m % 60}m` : `${m}m`;
  };
  const store = { get(k) { try { return localStorage.getItem(k); } catch { return null; } }, set(k, v) { try { localStorage.setItem(k, v); } catch {} } };

  /** A server call for the 2.18 routes; an account in the answer replaces ours. */
  async function req(method, path, body) {
    const r = await api.account.request(method, path, body);
    if (r.account) { state.account = r.account; renderAccount(); }
    return r.result;
  }
  R.req = req;

  // ===================================================================== small visuals
  /** A crate drawn in CSS, in its tier colour (choice crates have a star). */
  function crateIcon(tier, choice, big) {
    const el = document.createElement('div');
    el.className = `crate t-${choice || tier}${choice ? ' choice' : ''}${big ? ' big' : ''}`;
    el.style.setProperty('--cc', TIER_COLOR[choice || tier] || '#7CFF6B');
    el.innerHTML = '<i class="crate-lid"></i><i class="crate-box"></i><i class="crate-band"></i>' + (choice ? '<i class="crate-star">★</i>' : '<i class="crate-lock"></i>');
    return el;
  }
  const crateName = (tier, choice) => (choice ? `${choice === 'ultra' ? 'ULTRA' : cap(choice)} Choice` : { slime: 'Slime Crate', rare: 'Rare Crate', epic: 'Epic Crate', legendary: 'Legendary Crate', mythic: 'Mythic Crate', ultra: 'ULTRA Crate' }[tier]);
  const cap = (s) => s.charAt(0).toUpperCase() + s.slice(1);
  function coinIcon(n) {
    const el = document.createElement('div');
    el.className = 'rw-coin';
    el.innerHTML = `<i class="coin"></i><b>${pts(n)}</b>`;
    return el;
  }
  /** What a pass level / crate gives, as a picture. */
  const apexImg = (id, cls = 'rw-item rw-apex') => { const i = new Image(); i.className = cls; i.src = `../../assets/apex/${id}.png`; i.draggable = false; return i; };
  function rewardVisual(r) {
    if (r.item && r.item.apex) return apexImg(r.item.id);
    if (r.item) {
      const it = catItem(r.item.type, r.item.id);
      if (it) { const c = cosmeticCanvas(it, LIST[r.item.type]); c.classList.add('rw-item'); return c; }
    }
    if (r.choice || r.crate) return crateIcon(r.crate || r.choice, r.choice);
    if (r.badge) { const b = document.createElement('span'); badgeEl(b, r.badge); b.classList.add('rw-badge'); return b; }
    return coinIcon(r.points || 0);
  }
  function rewardLabel(r) {
    if (r.mega) return r.track === 'lite' ? 'Mythic Crate + 300 SP' : r.item ? `${r.item.name} + Apex Master badge` : 'ULTRA Choice + Apex Master badge';
    if (r.item) return r.item.name;
    if (r.choice) return `${crateName(null, r.choice)}${r.points ? ` + ${pts(r.points)} SP` : ''}`;
    if (r.crate) return `${crateName(r.crate)}${r.points ? ` + ${pts(r.points)} SP` : ''}`;
    return `${pts(r.points)} SP`;
  }
  const rarityOf = (r) => (r.item ? r.item.rarity : r.choice ? r.choice : r.crate ? RARITY_OF_TIER[r.crate] : 'common');

  /** Little coins and sparks flying out of an element (the standard claim animation). */
  function burst(el, color = '#7CFF6B', text = '') {
    const r = el.getBoundingClientRect();
    const host = document.createElement('div');
    host.className = 'rw-burst';
    host.style.left = `${r.left + r.width / 2}px`;
    host.style.top = `${r.top + r.height / 2}px`;
    host.style.setProperty('--bc', color);
    for (let i = 0; i < 18; i++) {
      const p = document.createElement('i');
      const a = (i / 18) * Math.PI * 2 + Math.random() * 0.4, d = 40 + Math.random() * 60;
      p.style.setProperty('--dx', `${Math.cos(a) * d}px`);
      p.style.setProperty('--dy', `${Math.sin(a) * d - 20}px`);
      p.style.animationDelay = `${Math.random() * 80}ms`;
      if (i % 3 === 0) p.className = 'c';
      host.append(p);
    }
    if (text) { const t = document.createElement('b'); t.textContent = text; host.append(t); }
    document.body.append(host);
    el.classList.remove('pop'); void el.offsetWidth; el.classList.add('pop');
    if (window.sfx) window.sfx.ui('on');
    setTimeout(() => host.remove(), 1300);
  }

  // ===================================================================== the big shows (milestones, level 100, Apex unlock)
  // A full-screen canvas: rays, shockwaves and particles in the season colour, a slammed-in level number, then the reward.
  const show = (() => {
    let root, cv, g, raf = 0, cur = null;
    function build() {
      root = document.createElement('div');
      root.id = 'pass-show';
      root.innerHTML = `<canvas></canvas><div class="ps-stage"><div class="ps-num"></div><div class="ps-kicker"></div>
        <div class="ps-item"></div><div class="ps-title"></div><div class="ps-sub"></div><div class="ps-chips"></div><div class="ps-hint">Click to continue</div></div>`;
      document.body.append(root);
      cv = $('canvas', root); g = cv.getContext('2d');
      root.addEventListener('click', () => cur && cur.closable && close());
      addEventListener('keydown', (e) => { if (cur && cur.closable && ['Escape', 'Enter', ' '].includes(e.key)) { e.preventDefault(); close(); } }, true);
    }
    function close() {
      const c = cur;
      cur = null;
      root.classList.add('out');
      setTimeout(() => { if (!cur) { root.hidden = true; cancelAnimationFrame(raf); } }, 450);
      if (c && c.onClose) c.onClose();
    }
    const rnd = (a, b) => a + Math.random() * (b - a);
    function frame(now) {
      const c = cur;
      if (!c) return;
      const t = now - c.start, W = cv.width / devicePixelRatio, H = cv.height / devicePixelRatio, cx = W / 2, cy = H * 0.42;
      g.setTransform(devicePixelRatio, 0, 0, devicePixelRatio, 0, 0);
      g.clearRect(0, 0, W, H);
      // timed events
      while (c.q.length && c.q[0].at <= t) c.q.shift().fn();
      // light rays
      if (c.rays) {
        g.save(); g.translate(cx, cy); g.rotate(t / 4000);
        const n = c.mega ? 24 : 14, a = Math.min(1, (t - c.rays) / 600);
        for (let i = 0; i < n; i++) {
          g.rotate((Math.PI * 2) / n);
          const grd = g.createLinearGradient(0, 0, 0, -Math.max(W, H));
          grd.addColorStop(0, `${c.color}${Math.round(a * (c.mega ? 110 : 70)).toString(16).padStart(2, '0')}`);
          grd.addColorStop(1, `${c.color}00`);
          g.fillStyle = grd;
          g.beginPath(); g.moveTo(-14, 0); g.lineTo(-90, -Math.max(W, H)); g.lineTo(90, -Math.max(W, H)); g.lineTo(14, 0); g.fill();
        }
        g.restore();
      }
      // shockwave rings
      for (const r of c.rings) {
        const k = (t - r.at) / r.ms;
        if (k < 0 || k > 1) continue;
        g.strokeStyle = r.color; g.globalAlpha = (1 - k) * 0.9; g.lineWidth = 10 * (1 - k) + 1;
        g.beginPath(); g.arc(cx, cy, k * r.size, 0, Math.PI * 2); g.stroke();
      }
      g.globalAlpha = 1;
      // particles
      for (const p of c.parts) {
        p.vy += p.gr; p.vx *= 0.985; p.vy *= 0.985; p.x += p.vx; p.y += p.vy; p.life -= 16;
        if (p.life <= 0) continue;
        g.globalAlpha = Math.min(1, p.life / 400);
        g.fillStyle = p.color;
        if (p.star) { g.save(); g.translate(p.x, p.y); g.rotate(t / 300 + p.r); g.fillRect(-p.s / 2, -p.s * 1.6, p.s, p.s * 3.2); g.fillRect(-p.s * 1.6, -p.s / 2, p.s * 3.2, p.s); g.restore(); }
        else g.fillRect(p.x - p.s / 2, p.y - p.s / 2, p.s, p.s);
      }
      c.parts = c.parts.filter((p) => p.life > 0);
      g.globalAlpha = 1;
      if (c.mega && c.fireworks && t > c.fireworks && Math.random() < 0.06) explode(rnd(W * 0.15, W * 0.85), rnd(H * 0.1, H * 0.55), 50, c.palette[(Math.random() * c.palette.length) | 0]);
      if (c.shards) drawShards(t, cx, cy);
      raf = requestAnimationFrame(frame);
    }
    function explode(x, y, n, color, power = 9) {
      const c = cur;
      for (let i = 0; i < n; i++) {
        const a = Math.random() * Math.PI * 2, v = rnd(2, power);
        c.parts.push({ x, y, vx: Math.cos(a) * v, vy: Math.sin(a) * v, gr: 0.08, s: rnd(3, 7), life: rnd(700, 1600), color: color || c.palette[i % c.palette.length], star: Math.random() < 0.25, r: Math.random() * 6 });
      }
    }
    // the Apex unlock: shards of a diamond fly in from the edges and lock together
    function drawShards(t, cx, cy) {
      const c = cur, k = Math.min(1, Math.max(0, (t - c.shards.at) / 1300)), e = 1 - Math.pow(1 - k, 3);
      for (const s of c.shards.list) {
        g.save();
        g.translate(cx + s.ox * (1 - e), cy + s.oy * (1 - e));
        g.rotate(s.rot * (1 - e));
        g.globalAlpha = 0.3 + 0.7 * e;
        g.fillStyle = s.color;
        g.beginPath(); s.pts.forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y))); g.closePath(); g.fill();
        g.strokeStyle = '#ffffffaa'; g.lineWidth = 1.5; g.stroke();
        g.restore();
      }
      if (k >= 1 && !c.shards.done) { c.shards.done = true; c.shards.list = []; c.locked(); }
    }
    function size() {
      cv.width = innerWidth * devicePixelRatio; cv.height = innerHeight * devicePixelRatio;
      cv.style.width = innerWidth + 'px'; cv.style.height = innerHeight + 'px';
    }
    /** o: { kind: milestone | mega | unlock, level, color, title, sub, kicker, item (element), chips: [text], sfx, onClose } */
    return function play(o) {
      if (!root) build();
      if (cur) close();
      cancelAnimationFrame(raf);
      root.hidden = false;
      root.className = `open k-${o.kind}`;
      root.style.setProperty('--sc', o.color || '#7CFF6B');
      const st = $('.ps-stage', root);
      for (const el of $$('.ps-stage > *', root)) el.className = el.className.split(' ')[0];
      $('.ps-num', root).textContent = o.kind === 'unlock' ? '' : String(o.kind === 'mega' ? 90 : o.level);
      $('.ps-kicker', root).textContent = o.kicker || '';
      $('.ps-item', root).innerHTML = '';
      if (o.item) $('.ps-item', root).append(o.item);
      $('.ps-title', root).textContent = o.title || '';
      $('.ps-sub', root).textContent = o.sub || '';
      $('.ps-chips', root).innerHTML = (o.chips || []).map((c) => `<span>${esc(c)}</span>`).join('');
      size();
      const palette = [o.color || '#7CFF6B', '#ffffff', ...(o.kind === 'mega' ? ['#FFD65C', '#FF4DD8', '#5CF2FF'] : ['#FFD65C'])];
      cur = { start: performance.now(), q: [], parts: [], rings: [], rays: null, color: o.color || '#7CFF6B', palette, mega: o.kind === 'mega', closable: false, onClose: o.onClose };
      const c = cur, W = innerWidth, H = innerHeight, cx = W / 2, cy = H * 0.42;
      const at = (ms, fn) => { c.q.push({ at: ms, fn }); c.q.sort((a, b) => a.at - b.at); };
      const reveal = (sel, ms) => at(ms, () => $(sel, root).classList.add('in'));
      const slam = (ms) => at(ms, () => {
        $('.ps-num', root).classList.add('in');
        root.classList.remove('shake'); void root.offsetWidth; root.classList.add('shake');
        c.rings.push({ at: ms, ms: 900, size: Math.max(W, H) * 0.7, color: c.color }, { at: ms + 120, ms: 1100, size: Math.max(W, H) * 0.9, color: '#ffffff' });
        c.rays = ms;
        explode(cx, cy, o.kind === 'mega' ? 160 : 90);
      });
      if (window.sfx) window.sfx.show(o.sfx || (o.kind === 'mega' ? 'ultra' : o.kind === 'unlock' ? 'mythic' : 'legendary'));
      if (o.kind === 'milestone') {
        reveal('.ps-kicker', 150);
        slam(500);
        reveal('.ps-item', 1300); reveal('.ps-title', 1500); reveal('.ps-sub', 1700); reveal('.ps-chips', 1850);
        at(2000, () => { c.closable = true; $('.ps-hint', root).classList.add('in'); });
        at(9000, () => cur === c && close());
      } else if (o.kind === 'mega') {
        // the number climbs to 100 with a heartbeat, then everything goes off
        reveal('.ps-kicker', 100);
        const num = $('.ps-num', root);
        num.classList.add('count');
        for (let i = 0; i <= 10; i++) {
          at(300 + i * (260 - i * 12), () => {
            num.textContent = String(90 + i);
            num.classList.remove('beat'); void num.offsetWidth; num.classList.add('beat');
            c.rings.push({ at: performance.now() - c.start, ms: 600, size: 160 + i * 30, color: c.color });
          });
        }
        at(2600, () => { root.classList.add('flash'); });
        slam(2650);
        at(2700, () => { explode(cx - 200, cy, 80, '#FFD65C', 12); explode(cx + 200, cy, 80, '#5CF2FF', 12); c.fireworks = performance.now() - c.start; });
        reveal('.ps-item', 3300); reveal('.ps-title', 3500); reveal('.ps-sub', 3700); reveal('.ps-chips', 3900);
        at(4300, () => { c.closable = true; $('.ps-hint', root).classList.add('in'); });
        at(16000, () => cur === c && close());
      } else {
        // unlock: diamond shards converge, lock, explode into the emblem
        const R0 = 90, cols = o.cols || ['#5CF2FF', '#B98CFF', '#3A0F8C', '#00D9FF', '#ffffff'];
        if (o.cols) c.palette = [...o.cols, '#ffffff'];
        const diamond = [[0, -R0], [R0 * 0.8, 0], [0, R0 * 1.15], [-R0 * 0.8, 0]];
        const list = [];
        for (let i = 0; i < 4; i++) {
          const a = diamond[i], b = diamond[(i + 1) % 4];
          for (const f of [0.33, 0.66]) {
            const m = [a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f];
            const ang = Math.random() * Math.PI * 2, d = rnd(500, 900);
            list.push({ pts: [[0, 0], a, m], ox: Math.cos(ang) * d, oy: Math.sin(ang) * d, rot: rnd(-6, 6), color: cols[(i * 2 + (f > 0.5 ? 1 : 0)) % cols.length] });
            list.push({ pts: [[0, 0], m, b], ox: Math.cos(ang + 1) * d, oy: Math.sin(ang + 1) * d, rot: rnd(-6, 6), color: cols[(i * 2 + 2) % cols.length] });
          }
        }
        c.shards = { at: 250, list, done: false };
        c.locked = () => {
          const ms = performance.now() - c.start;
          root.classList.add('flash');
          $('.ps-item', root).classList.add('in');
          root.classList.remove('shake'); void root.offsetWidth; root.classList.add('shake');
          c.rings.push({ at: ms, ms: 1000, size: Math.max(W, H), color: cols[0] }, { at: ms + 150, ms: 1200, size: Math.max(W, H), color: cols[1] });
          if (o.cols) cols.slice(2).forEach((col, i) => c.rings.push({ at: ms + 300 + i * 150, ms: 1300, size: Math.max(W, H), color: col }));
          c.rays = ms;
          explode(cx, cy, 200, null, 13);
          if (o.cols) { c.mega = true; c.fireworks = ms + 600; }
          at(ms + 300, () => $('.ps-kicker', root).classList.add('in'));
          at(ms + 500, () => $('.ps-title', root).classList.add('in'));
          at(ms + 700, () => $('.ps-sub', root).classList.add('in'));
          at(ms + 850, () => $('.ps-chips', root).classList.add('in'));
          at(ms + 1200, () => { c.closable = true; $('.ps-hint', root).classList.add('in'); });
          at(ms + 12000, () => cur === c && close());
        };
      }
      raf = requestAnimationFrame(frame);
    };
  })();
  R.show = show;

  // ===================================================================== Battle Pass
  let pass = null, rewardsTab = 'pass';
  const segRewards = initSeg($('#rewards-tabs'), (tab) => { rewardsTab = tab; renderRewards(); });

  R.openRewards = async function openRewards() {
    $('#rewards-offline').classList.toggle('hidden', online());
    if (!online()) { $('#rewards-body').innerHTML = ''; return; }
    renderRewards();
    try { pass = await req('GET', '/api/pass'); } catch (e) { toast(cleanError(e), 'error'); }
    renderRewards();
    giftNotice(pass);
  };
  function renderRewards() {
    const body = $('#rewards-body');
    if (!body || !online()) return;
    body.innerHTML = '';
    if (rewardsTab === 'pass') renderPass(body);
    else if (rewardsTab === 'streak') renderStreak(body);
    else renderCrates(body);
  }

  function renderPass(body) {
    const u = user();
    const p = pass || (u && u.pass);
    if (!p) return;
    const se = p.season;
    const wrap = document.createElement('div');
    wrap.className = 'pass';
    wrap.style.setProperty('--sc', se.color);
    const plusOff = isPlus() && !p.apex;
    const secs = p.sections || [];
    const secAt = (lvl) => secs.find((s) => lvl >= s.from && lvl <= s.to);
    const nItems = secs.reduce((n, s) => n + s.items.length, 0);
    wrap.classList.toggle('has-sections', secs.length > 0);
    wrap.innerHTML = `
      <div class="pass-hero ${p.apex ? 'is-apex' : ''}">
        <i class="ph-aurora"></i><i class="ph-sparks"></i>
        <div class="ph-season"><small>SEASON ${se.number} · BATTLE PASS</small><h3>${esc(se.name)}</h3><span>Ends in ${left(se.endsAt - Date.now())} – a new pass every 3 months</span></div>
        <div class="ph-level"><div class="ph-lv"><small>LEVEL</small><b>${p.level}</b><i>/ 100</i></div>
          <div class="ph-xp"><div class="xpbar"><i style="width:${(p.xpInLevel / p.xpLevel) * 100}%"></i></div><small>${p.level >= 100 ? 'Max level!' : `${pts(p.xpInLevel)} / ${pts(p.xpLevel)} XP to level ${p.level + 1}`}</small></div></div>
        <div class="ph-tier">${p.apex ? `<div class="apex-on"><span class="apex-gem"></span><div><b>APEX ACTIVE</b><small>${p.giftedBy ? `Gifted by ${p.giftedBy.owner ? 'owner ' : ''}${esc(p.giftedBy.from)}` : 'Every reward on both tracks is yours'}</small></div></div>`
          : `<button class="btn apex-buy" id="apex-buy"><span class="apex-gem"></span><span><b>Unlock Apex</b><small>${plusOff ? `<s>${pts(p.fullPrice)}</s> ` : ''}${pts(p.price)} SP${plusOff ? ' · −35% with Slime+' : ''}</small></span><i class="ab-shine"></i></button>
             ${isPlus() ? '' : `<small class="apex-plus-note">Slime+ members pay ${pts(Math.round((p.fullPrice * 0.65) / 5) * 5)} SP</small>`}`}</div>
        ${(p.claimable.lite + p.claimable.apex) > 0 ? `<button class="btn btn-accent ph-claimall" id="pass-claim-all">Claim all <b>${p.claimable.lite + p.claimable.apex}</b></button>` : ''}
      </div>
      ${secs.length ? `<div class="apex-secs-head"><h4><span class="apex-gem sm"></span> Apex bundles <small>${nItems} cosmetics you can only get here – never in the shop or in crates</small></h4></div><div class="apex-secs" id="apex-secs"></div>` : ''}
      <div class="pass-track-wrap"><div class="pt-labels"><span class="apex-l"><span class="apex-gem sm"></span>APEX</span><span class="lite-l">LITE</span></div><div class="pass-track" id="pass-track"></div></div>
      <div class="pass-info">
        <div class="pi-card"><h4>Earn XP</h4><ul>
          <li><b>+15 XP</b> every minute you play</li><li><b>+300 XP</b> daily login</li>
          <li><b>+300–500 XP</b> daily quests · <b>+800–3,000</b> weekly · <b>+9,000–15,000</b> monthly</li>
          <li><b>+100 XP</b> per minigame win (20 a day)</li><li><b>+500 XP</b> on streak milestones</li></ul></div>
        <div class="pi-card compare"><h4>Lite vs <span class="apex-word">Apex</span></h4>
          <div class="cmp"><span></span><b>Lite</b><b class="ax">Apex</b>
            <span>Slimepoints</span><i>~1,100</i><i class="ax">~8,400 (both tracks)</i>
            ${secs.length ? `<span>Apex-only cosmetics</span><i>–</i><i class="ax">${nItems} in ${secs.length} bundles</i>` : ''}
            <span>Season cosmetics</span><i>4</i><i class="ax">4 + every Apex one</i>
            <span>Crates</span><i>Slime → Mythic</i><i class="ax">+ Epic & Legendary</i>
            ${secs.length ? '<span>Bundle finales</span><i>–</i><i class="ax">4 unlock animations</i>' : '<span>Pick-any choices</span><i>–</i><i class="ax">2× Mythic + ULTRA</i>'}
            <span>Nametag badge</span><i>–</i><i class="ax">Apex badge right away</i>
            <span>Level 100</span><i>Mythic Crate</i><i class="ax">${secs.length ? 'Demon Wings + Apex Master badge' : 'ULTRA Choice + Apex Master badge'}</i></div></div>
      </div>`;
    body.append(wrap);
    const track = $('#pass-track', wrap);
    const levels = p.levels || [];
    const jump = (lvl) => { const col = $(`.pl-col[data-level="${lvl}"]`, track); if (col) { track.scrollLeft = col.offsetLeft - 90; col.previousElementSibling && col.previousElementSibling.classList.add('flash'); } };
    // the four bundle cards
    const sbox = $('#apex-secs', wrap);
    for (const s of secs) {
      const fin = s.items.find((i) => i.level === s.to) || s.items[s.items.length - 1];
      const got = s.items.filter((i) => levels.length ? (levels[i.level - 1] || {}).claimed && levels[i.level - 1].claimed.apex : false).length;
      const prog = Math.max(0, Math.min(1, (p.level - s.from + 1) / (s.to - s.from + 1)));
      const card = document.createElement('button');
      card.className = `apex-sec s-${s.id}${p.level >= s.from && p.level <= s.to ? ' current' : ''}${p.level > s.to ? ' done' : ''}`;
      card.style.setProperty('--sec', s.color); card.style.setProperty('--sec2', s.color2);
      card.innerHTML = `<i class="as-fx"></i><div class="as-fin"></div>
        <div class="as-body"><small>LEVELS ${s.from}–${s.to}</small><b>${esc(s.name)}</b><span>${s.items.length} Apex-only cosmetics${s.id === 'acid' ? ' · extra Slimepoints' : ''}</span>
          <div class="as-bar"><i style="width:${prog * 100}%"></i></div><em>${p.apex && p.level >= s.from ? `${got}/${s.items.length} claimed` : p.level < s.from ? `Starts at level ${s.from}` : prog >= 1 ? 'Unlock Apex to claim' : `Level ${p.level} of ${s.to}`}</em></div>
        <div class="as-thumbs"></div>`;
      $('.as-fin', card).append(apexImg(fin.id, 'as-fin-img'));
      for (const it of s.items) { const t = apexImg(it.id, 'as-thumb'); t.title = `Level ${it.level}: ${it.name}`; $('.as-thumbs', card).append(t); }
      card.addEventListener('click', () => jump(s.from));
      sbox.append(card);
    }
    if (!levels.length) track.innerHTML = '<div class="empty">Loading the pass…</div>';
    for (const L of levels) {
      const sec = secAt(L.level);
      if (sec && L.level === sec.from) {
        const ch = document.createElement('div');
        ch.className = `pl-chapter s-${sec.id}`;
        ch.style.setProperty('--sec', sec.color); ch.style.setProperty('--sec2', sec.color2);
        ch.innerHTML = `<small>BUNDLE ${secs.indexOf(sec) + 1}</small><b>${esc(sec.name)}</b><em>${sec.from}–${sec.to}</em>`;
        track.append(ch);
      }
      const col = document.createElement('div');
      const reached = L.level <= p.level;
      const fin = sec && L.level === sec.to;
      col.className = `pl-col${L.apex.milestone ? ' milestone' : ''}${L.apex.mega ? ' mega' : ''}${reached ? ' reached' : ''}${L.level === p.level + 1 ? ' next' : ''}${sec ? ` in-sec s-${sec.id}` : ''}${fin ? ' finale' : ''}`;
      if (sec) { col.style.setProperty('--sec', sec.color); col.style.setProperty('--sec2', sec.color2); }
      col.dataset.level = L.level;
      for (const track of ['apex', 'lite']) {
        const r = { ...L[track], track };
        const claimed = L.claimed[track];
        const can = reached && !claimed && (track === 'lite' || p.apex);
        const cell = document.createElement('button');
        cell.className = `pl-cell ${track} r-${rarityOf(r)}${claimed ? ' claimed' : can ? ' claimable' : ' locked'}${track === 'apex' && !p.apex ? ' no-apex' : ''}${track === 'apex' && r.item && r.item.apex ? ' apex-item' : ''}`;
        cell.title = `Level ${L.level} · ${track === 'apex' ? 'Apex' : 'Lite'}: ${rewardLabel(r)}${track === 'apex' && r.item && r.item.apex ? ' (Apex-only)' : ''}`;
        cell.append(rewardVisual(r));
        cell.insertAdjacentHTML('beforeend', `<small>${esc(rewardLabel(r))}</small>${claimed ? `<em class="pl-check">${CHECK}</em>` : ''}${track === 'apex' && !p.apex ? '<em class="pl-lock"></em>' : ''}${track === 'apex' && fin ? '<em class="pl-fin">FINALE</em>' : ''}`);
        if (can) cell.addEventListener('click', () => claim(L.level, track, cell, r));
        col.append(cell);
        if (track === 'apex') col.insertAdjacentHTML('beforeend', `<div class="pl-num">${L.apex.milestone ? '★ ' : ''}${L.level}</div>`);
      }
      track.append(col);
    }
    // the next level in view
    requestAnimationFrame(() => {
      const cur = $(`.pl-col[data-level="${Math.max(1, Math.min(100, p.level))}"]`, track);
      if (cur) track.scrollLeft = cur.offsetLeft - track.clientWidth / 2 + cur.clientWidth / 2;
    });
    track.addEventListener('wheel', (e) => { if (Math.abs(e.deltaY) > Math.abs(e.deltaX)) { track.scrollLeft += e.deltaY; e.preventDefault(); } }, { passive: false });
    const buy = $('#apex-buy', wrap);
    if (buy) buy.addEventListener('click', buyApex);
    const all = $('#pass-claim-all', wrap);
    if (all) all.addEventListener('click', () => claimAll(all));
  }

  async function buyApex() {
    const p = pass;
    const u = user();
    if (!p || !u) return;
    if (u.points < p.price) return toast(`You need ${pts(p.price - u.points)} more Slimepoints.`, 'error');
    const ok = await askChoice({ title: 'Unlock the Apex Pass?', text: `Season ${p.season.number} · ${p.season.name}. ${pts(p.price)} Slimepoints – every Apex reward up to your level (${p.level}) is ready to claim right away.`,
      choices: [{ value: 'buy', label: `Unlock for ${pts(p.price)} SP`, sub: isPlus() ? '35 % off with Slime+' : 'Slime+ members pay 35 % less', primary: true }, { value: null, label: 'Not now', sub: '' }] });
    if (ok !== 'buy') return;
    try {
      const r = await req('POST', '/api/pass/buy');
      pass = r.pass;
      apexUnlock(pass);
      bumpWallet();
    } catch (e) { toast(cleanError(e), 'error'); }
  }
  /** The Apex unlock show – bought, or gifted by an owner (gift: { from, owner }). Shards in all four bundle colours. */
  function apexUnlock(p, gift, onClose) {
    const secs = (p && p.sections) || [];
    const gem = document.createElement('div');
    gem.className = 'apex-emblem';
    gem.innerHTML = '<span class="apex-gem xl"></span>' + secs.map((s, i) => `<i class="ae-orb" style="--sec:${s.color};--i:${i}"></i>`).join('');
    const n = secs.reduce((k, s) => k + s.items.length, 0);
    show({ kind: 'unlock', color: '#5CF2FF', cols: secs.length ? [...secs.map((s) => s.color), '#5CF2FF', '#B98CFF'] : null,
      kicker: gift ? `A GIFT FROM ${gift.owner ? 'OWNER ' : ''}${String(gift.from).toUpperCase()}` : `SEASON ${p.season.number} · ${p.season.name.toUpperCase()}`,
      title: gift ? 'APEX PASS GIFTED' : 'APEX PASS UNLOCKED', item: gem,
      sub: gift ? `${gift.owner ? 'Owner ' : ''}${gift.from} unlocked the Apex Pass for you${p.level ? ` – ${p.level} levels of Apex rewards are ready to claim.` : '. Play to level up!'}`
        : p.level ? `${p.level} levels of Apex rewards are waiting – claim them now.` : 'Play to level up – every Apex reward is yours this season.',
      chips: secs.length ? ['Apex nametag badge – on now', ...secs.map((s) => `${s.name} bundle`), `${n} Apex-only cosmetics`, 'Apex Master at 100']
        : ['Apex nametag badge – on now', '2× Mythic Choice', 'ULTRA Crate', 'ULTRA Choice', '8 season cosmetics'],
      sfx: 'apex', onClose: () => { renderRewards(); renderBadges(); if (onClose) onClose(); } });
  }
  R.apexUnlock = apexUnlock;
  /** An owner gifted us the pass: show it once, then tell the server we saw it. */
  let giftShown = false;
  function giftNotice(p) {
    if (giftShown || !p || !p.apex || !p.giftedBy || p.giftedBy.seen) return;
    giftShown = true;
    apexUnlock(p, p.giftedBy, () => req('POST', '/api/pass/gift-seen').catch(() => {}));
  }

  async function claim(level, track, cell, r) {
    if (cell.classList.contains('busy')) return;
    cell.classList.add('busy');
    try {
      const res = await req('POST', '/api/pass/claim', { level, track });
      pass = res.pass;
      const c = res.claimed[0];
      celebrateClaims(res.claimed, cell);
      if (!c.milestone) setTimeout(renderRewards, 650);
    } catch (e) { cell.classList.remove('busy'); toast(cleanError(e), 'error'); }
  }
  async function claimAll(btn) {
    btn.disabled = true;
    try {
      const res = await req('POST', '/api/pass/claim', { all: true });
      pass = res.pass;
      celebrateClaims(res.claimed, btn);
      if (!res.claimed.some((c) => c.milestone)) setTimeout(renderRewards, 650);
    } catch (e) { btn.disabled = false; toast(cleanError(e), 'error'); }
  }
  /** Milestones get the big show (level 100 the biggest), everything else the standard burst. */
  function celebrateClaims(list, el) {
    const sum = list.reduce((s, c) => s + (c.got.points || 0), 0);
    const items = list.filter((c) => c.got.item).map((c) => c.got.item.name);
    const crates = list.filter((c) => c.got.crate).map((c) => c.got.crate.name);
    const chips = [...(sum ? [`+${pts(sum)} SP`] : []), ...items, ...crates, ...(list.some((c) => c.got.badge) ? ['Apex Master badge'] : [])];
    const mega = list.find((c) => c.mega && c.track === 'apex') || list.find((c) => c.mega);
    const ms = list.filter((c) => c.milestone).sort((a, b) => b.level - a.level)[0];
    const color = (pass && pass.season.color) || '#7CFF6B';
    // a bundle's last level: its own finale takes over the launcher first (level 100 then gets the Apex Master show)
    const fins = list.filter((c) => c.reward && c.reward.finale).sort((a, b) => a.level - b.level);
    if (fins.length && window.apexFx) {
      const rest = list.filter((c) => !(c.reward && c.reward.finale));
      (async () => {
        for (const f of fins) await finale(f, fins.length === 1 && list.length > 1 ? chips : null);
        if (mega) celebrateClaims([{ ...mega, reward: { ...mega.reward, finale: null } }], el);
        else if (rest.length && rest.some((c) => c.milestone)) celebrateClaims(rest, el);
        else { renderRewards(); bumpWallet(); }
      })();
      return;
    }
    if (mega) {
      const vis = document.createElement('div');
      vis.className = 'ps-mega-vis';
      const b = document.createElement('span'); badgeEl(b, 'apexmaster'); b.className += ' rw-badge xl';
      vis.append(mega.track === 'apex' ? b : crateIcon('mythic', null, true));
      return show({ kind: 'mega', level: 100, color, kicker: `${pass.season.name.toUpperCase()} · ${mega.track === 'apex' ? 'APEX' : 'LITE'}`, title: mega.track === 'apex' ? 'APEX MASTER' : 'SEASON COMPLETE',
        sub: mega.track === 'apex' ? 'Level 100. The ULTRA Choice and the Apex Master badge are yours – nobody gets there by accident.' : 'Level 100 on the Lite track. Imagine this with Apex…', item: vis, chips, onClose: renderRewards });
    }
    if (ms) {
      return show({ kind: 'milestone', level: ms.level, color, kicker: `MILESTONE · ${ms.track === 'apex' ? 'APEX' : 'LITE'}`, title: rewardLabel({ ...ms.reward, track: ms.track }),
        sub: ms.reward.choice ? 'Open it in Crates and pick any item of that rarity you don’t own yet.' : ms.reward.crate ? 'It’s waiting in Crates – open it whenever you want.' : 'Yours now.',
        item: rewardVisual(ms.reward), chips: list.length > 1 ? chips : [], onClose: renderRewards });
    }
    const one = list[0];
    const sec = one.reward && one.reward.section && pass && (pass.sections || []).find((s) => s.id === one.reward.section);
    burst(el, list.length === 1 && sec ? sec.color : color, list.length > 1 ? `${list.length} rewards` : one.got.item ? one.got.item.name : one.got.crate ? one.got.crate.name : `+${pts(sum)} SP`);
    if (list.length > 1) toast(`Claimed ${list.length} rewards: ${chips.join(', ')}`);
    else if (one.got.duplicate) toast(`You already own ${one.got.duplicate.name} – you got ${pts(one.got.points)} SP instead.`);
    bumpWallet();
  }

  /** One bundle finale (blossom / tech / acid / demon) for a claimed pass level; resolves when it was closed. */
  const FINALE_TEXT = {
    blossom: ['CHERRY BLOSSOM BUNDLE COMPLETE', 'The tree has bloomed – the whole Cherry Blossom bundle is yours.'],
    tech: ['TECH BUNDLE COMPLETE', 'Lock released. Every piece of the Tech bundle is online.'],
    acid: ['ACID BUNDLE COMPLETE', 'Direct hit. You survived the fallout – and kept the whole Acid bundle.'],
    demon: ['DEMON BUNDLE COMPLETE', 'You looked into hell and it looked back. The Demon bundle is yours.'],
  };
  function finale(c, chips) {
    const r = c.reward, kind = r.finale;
    const sec = pass && (pass.sections || []).find((s) => s.id === kind);
    const [kicker, sub] = FINALE_TEXT[kind] || ['BUNDLE COMPLETE', ''];
    const it = r.item || {};
    const got = c.got || {};
    return window.apexFx.play(kind, {
      color: sec ? sec.color : null, kicker, item: it.id ? apexImg(it.id, 'ax-img') : null,
      title: `${it.name || ''}`.toUpperCase(), sub: got.duplicate ? `You already owned it – +${pts(got.points || 0)} SP instead.` : sub,
      chips: chips || [...(got.points ? [`+${pts(got.points)} SP`] : []), ...(sec ? [`${sec.items.length} Apex-only cosmetics`] : []), 'Apex-only · never in the shop'],
    });
  }
  R.finale = (kind, item) => window.apexFx.play(kind, { kicker: (FINALE_TEXT[kind] || [''])[0], title: item ? item.name.toUpperCase() : '', item: item ? apexImg(item.id, 'ax-img') : null,
    sub: (FINALE_TEXT[kind] || ['', ''])[1], chips: ['Owner preview'] });

  // ===================================================================== login streak
  function streakTimeline(s, n = 12) {
    return `<div class="sk-days">${s.days.slice(0, n).map((d) => `<div class="sk-day${d.done ? ' done' : ''}${d.today ? ' today' : ''}${d.crate ? ` crate t-${d.crate}` : ''}" style="${d.crate ? `--cc:${TIER_COLOR[d.crate]}` : ''}">
      <small>Day ${d.day}</small>${d.crate ? '<i class="sk-crate"></i>' : '<i class="coin"></i>'}<b>+${pts(d.points)}</b>${d.crate ? `<em>${esc(crateName(d.crate))}</em>` : ''}</div>`).join('')}</div>`;
  }
  function renderStreak(body) {
    const u = user();
    const s = u && u.streak;
    if (!s) return;
    const el = document.createElement('div');
    el.className = 'streak-page';
    el.innerHTML = `
      <div class="sk-hero"><div class="sk-flame"><span>${s.count}</span></div>
        <div><h3>${s.count}-day streak</h3><p>Log in every day: the Slimepoints grow each day, and every 7th day is a milestone with a crate. The longer you keep it, the better the crates – up to ULTRA. Miss a day and it starts again.</p>
        <small>Best streak: <b>${s.best}</b> days</small></div></div>
      <h4 class="sk-h">The next days</h4>${streakTimeline(s)}
      <h4 class="sk-h">Coming milestones</h4>
      <div class="sk-miles">${s.milestones.map((m) => `<div class="sk-mile" style="--cc:${TIER_COLOR[m.crate]}"><div class="sk-mile-ico"></div>
        <div><b>Day ${m.day} · ${esc(m.crateName)}</b><small>${m.inDays <= 0 ? 'today' : m.inDays === 1 ? 'tomorrow' : `in ${m.inDays} days`}${m.bonus ? ` · +${pts(m.bonus)} SP bonus` : ''}</small></div></div>`).join('')}</div>
      <div class="sk-ladder"><h4>Milestone crates</h4><div>${[[7, 'slime'], [14, 'rare'], [21, 'epic'], [28, 'legendary'], [35, 'mythic'], [56, 'ultra']].map(([d, t]) =>
        `<span style="--cc:${TIER_COLOR[t]}" class="${s.count >= d ? 'got' : ''}"><b>Day ${d}${d === 35 ? '+' : ''}</b>${esc(crateName(t))}</span>`).join('')}<span style="--cc:${TIER_COLOR.ultra}"><b>Every 4 weeks after</b>ULTRA Crate</span></div></div>`;
    $$('.sk-mile-ico', el).forEach((ico, i) => ico.append(crateIcon(s.milestones[i].crate)));
    body.append(el);
  }

  /** On login: the streak popup instead of the old daily bonus. */
  R.streakPopup = function streakPopup(amount, onClose) {
    const u = user();
    const s = u && u.streak;
    if (!s || !s.reward) return celebrateDaily(amount, onClose);
    const rw = s.reward;
    const el = document.createElement('div');
    el.className = 'streak-pop';
    el.innerHTML = `<div class="sp-card${rw.crate ? ' milestone' : ''}" style="--cc:${rw.crate ? TIER_COLOR[rw.crate] : '#FF9F43'}">
      <div class="sp-flame"><span>${rw.day}</span></div>
      <h3>${rw.day === 1 ? 'Day 1 – a new streak!' : `Day ${rw.day} streak!`}</h3>
      <p class="sp-pts"><i class="coin"></i> +${pts(rw.points)} Slimepoints</p>
      ${rw.crate ? `<div class="sp-crate"><div class="sp-crate-ico"></div><div><b>${esc(crateName(rw.crate))} unlocked!</b><small>Milestone reward – it’s in Rewards → Crates</small></div><button class="btn btn-accent" data-open>Open now</button></div>` : ''}
      ${streakTimeline(s, 7)}
      <p class="sp-next">${s.milestones[0] ? `Next milestone: <b>Day ${s.milestones[0].day}</b> · ${esc(s.milestones[0].crateName)} – ${s.milestones[0].inDays === 1 ? 'tomorrow' : `in ${s.milestones[0].inDays} days`}` : ''}</p>
      <button class="btn btn-ghost" data-close>Continue</button></div>`;
    if (rw.crate) $('.sp-crate-ico', el).append(crateIcon(rw.crate));
    document.body.append(el);
    requestAnimationFrame(() => el.classList.add('open'));
    if (window.sfx) window.sfx.show(rw.crate ? RARITY_OF_TIER[rw.crate] : 'daily');
    bumpWallet();
    const done = (then) => {
      el.classList.remove('open');
      setTimeout(() => el.remove(), 350);
      req('POST', '/api/streak/seen').catch(() => {});
      if (then) then(); else if (onClose) onClose();
    };
    $('[data-close]', el).addEventListener('click', () => done());
    const open = $('[data-open]', el);
    if (open) open.addEventListener('click', () => done(() => { rewardsTab = 'crates'; segRewards.setActive('crates'); go('rewards'); }));
  };

  // ===================================================================== crates
  let odds = null;
  function renderCrates(body) {
    const u = user();
    const list = (u && u.crates) || [];
    const el = document.createElement('div');
    el.className = 'crates-page';
    if (!list.length) {
      el.innerHTML = '<div class="empty crates-empty"><b>No crates right now</b><span>Keep your login streak going (every 7th day) and level up the Battle Pass to earn crates.</span></div>';
    } else {
      el.innerHTML = '<div class="crate-grid"></div>';
      list.slice().reverse().forEach((c, i) => {
        const card = document.createElement('div');
        card.className = `crate-card t-${c.choice || c.tier}`;
        card.style.setProperty('--cc', TIER_COLOR[c.choice || c.tier]);
        card.style.animationDelay = `${Math.min(i, 12) * 30}ms`;
        card.append(crateIcon(c.tier, c.choice, true));
        card.insertAdjacentHTML('beforeend', `<b>${esc(c.name)}</b><small>${esc(c.src)}</small><button class="btn btn-accent">${c.choice ? 'Choose' : 'Open'}</button>`);
        $('button', card).addEventListener('click', () => openCrate(c, card));
        $('.crate-grid', el).append(card);
      });
    }
    el.insertAdjacentHTML('beforeend', '<div class="odds" id="crate-odds"></div>');
    body.append(el);
    const fill = () => {
      if (!odds || !$('#crate-odds')) return;
      $('#crate-odds').innerHTML = `<h4>What’s inside</h4><p>Every crate gives one cosmetic you don’t own yet plus Slimepoints. Own everything of that rarity? You get Slimepoints worth half its price.</p>
        <div class="odds-grid">${Object.entries(odds).map(([k, o]) => `<div style="--cc:${TIER_COLOR[k]}"><b>${esc(o.name)}</b>${Object.entries(o.odds).map(([r, p]) => `<span><i class="rarity ${r}">${r}</i>${Math.round(p * 100)} %</span>`).join('')}<small>+${pts(o.points)} SP</small></div>`).join('')}</div>`;
    };
    if (odds) fill();
    else req('GET', '/api/crates/odds').then((r) => { odds = r.crates; fill(); }).catch(() => {});
  }

  /**
   * Crate opening: the crate slams down, then you hit it three times – each hit cracks it further, light leaks out of
   * the cracks, sparks and splinters fly and the screen shakes. The third hit charges it up and blows it apart.
   * open(): a promise for the server answer, started on the first hit. Resolves to that answer, or null when the
   * player backs out before the first hit (Escape) or the request fails.
   */
  function crateSequence(tier, name, open) {
    return new Promise((resolve) => {
      const col = TIER_COLOR[tier] || '#7CFF6B';
      const big = { slime: 0.7, rare: 0.8, epic: 0.9, legendary: 1, mythic: 1.15, ultra: 1.3 }[tier] || 1;
      const ov = document.createElement('div');
      ov.className = `crate-show cs3 t-${tier}`;
      ov.style.setProperty('--cc', col);
      ov.innerHTML = `<canvas class="cs-cv"></canvas><div class="cs-aura"></div><div class="cs-beam"></div>
        <div class="cs-crate"><div class="cs-body"><svg class="cs-cracks" viewBox="0 0 100 100" preserveAspectRatio="none"></svg><div class="cs-leak"></div></div></div>
        <div class="cs-name"></div><div class="cs-hint"><span class="cs-dots"><i></i><i></i><i></i></span><b>Click the crate to break it open</b></div>`;
      $('.cs-body', ov).prepend(crateIcon(tier, null, true));
      $('.cs-name', ov).textContent = name;
      document.body.append(ov);
      requestAnimationFrame(() => ov.classList.add('open'));
      const cv = $('.cs-cv', ov), g = cv.getContext('2d');
      const dpr = devicePixelRatio || 1;
      const fit = () => { cv.width = innerWidth * dpr; cv.height = innerHeight * dpr; };
      fit();
      const rnd = (a, b) => a + Math.random() * (b - a);
      const parts = [], rings = [];
      let hits = 0, lastHit = 0, busy = false, raf = 0, opened = 0, alive = true, req0 = null;
      const start = performance.now();
      const centre = () => { const r = $('.cs-crate', ov).getBoundingClientRect(); return [r.left + r.width / 2, r.top + r.height / 2]; };
      const sfx = (k) => { if (window.sfx && window.sfx.crate) window.sfx.crate(k, big); };
      function burst(n, power, opt = {}) {
        const [x, y] = opt.at || centre();
        for (let i = 0; i < n; i++) {
          const a = opt.up ? rnd(-Math.PI * 0.95, -Math.PI * 0.05) : Math.random() * Math.PI * 2, v = rnd(power * 0.3, power);
          const kind = opt.kind || (Math.random() < 0.35 ? 'chip' : 'spark');
          parts.push({ x, y, vx: Math.cos(a) * v, vy: Math.sin(a) * v, gr: kind === 'chip' || kind === 'shard' ? 0.32 : 0.06, life: rnd(500, 1300) * (opt.long || 1), max: 0,
            s: kind === 'shard' ? rnd(10, 26) : kind === 'chip' ? rnd(4, 9) : rnd(2, 4.5), kind, r: Math.random() * 6, vr: rnd(-0.3, 0.3),
            color: kind === 'chip' || kind === 'shard' ? (Math.random() < 0.5 ? col : `color-mix(in srgb, ${col} 45%, #000)`) : Math.random() < 0.4 ? '#ffffff' : col });
          parts[parts.length - 1].max = parts[parts.length - 1].life;
        }
      }
      // the cracks: jagged lines from the hit point outwards, more and longer with every hit
      function crack(n) {
        const svg = $('.cs-cracks', ov);
        const ox = rnd(35, 65), oy = rnd(45, 70);
        for (let k = 0; k < 1 + n; k++) {
          let x = ox, y = oy, a = (k / (1 + n)) * Math.PI * 2 + rnd(-0.4, 0.4), d = `M${x.toFixed(1)} ${y.toFixed(1)}`;
          const steps = 2 + n;
          for (let s = 0; s < steps; s++) {
            a += rnd(-0.5, 0.5);
            x = Math.max(2, Math.min(98, x + Math.cos(a) * rnd(6, 11))); y = Math.max(2, Math.min(98, y + Math.sin(a) * rnd(6, 11)));
            d += ` L${x.toFixed(1)} ${y.toFixed(1)}`;
          }
          svg.insertAdjacentHTML('beforeend', `<path d="${d}" class="c${n}"/>`);
        }
      }
      function frame(now) {
        if (!alive) return;
        const W = innerWidth, H = innerHeight, t = now - start;
        g.setTransform(dpr, 0, 0, dpr, 0, 0);
        g.clearRect(0, 0, W, H);
        const [cx, cy] = centre();
        // god rays once it is open, and a faint pulse of them while it charges
        const heat = opened ? Math.max(0, 1 - (now - opened) / 1300) : hits / 3;
        if (heat > 0) {
          g.save(); g.translate(cx, cy); g.rotate(t / (opened ? 2600 : 6000));
          const n = opened ? 18 : 6 + hits * 3, len = Math.max(W, H);
          g.globalCompositeOperation = 'lighter';
          for (let i = 0; i < n; i++) {
            g.rotate((Math.PI * 2) / n);
            const gr = g.createLinearGradient(0, 0, 0, -len);
            gr.addColorStop(0, col + Math.round(heat * (opened ? 120 : 60)).toString(16).padStart(2, '0'));
            gr.addColorStop(1, col + '00');
            g.fillStyle = gr;
            const w = opened ? 46 : 18 + hits * 8;
            g.beginPath(); g.moveTo(-6, 0); g.lineTo(-w, -len); g.lineTo(w, -len); g.lineTo(6, 0); g.fill();
          }
          g.restore();
        }
        for (const r of rings) {
          const k = (now - r.at) / r.ms;
          if (k < 0 || k > 1) continue;
          g.globalAlpha = (1 - k) * 0.9; g.strokeStyle = r.color; g.lineWidth = r.w * (1 - k) + 1;
          g.beginPath(); g.arc(cx, cy, r.size * (1 - Math.pow(1 - k, 3)), 0, Math.PI * 2); g.stroke();
        }
        g.globalAlpha = 1;
        for (const p of parts) {
          p.vy += p.gr; p.vx *= 0.985; p.x += p.vx; p.y += p.vy; p.r += p.vr; p.life -= 16;
          if (p.life <= 0) continue;
          g.globalAlpha = Math.min(1, p.life / (p.max * 0.5));
          g.fillStyle = p.color;
          if (p.kind === 'spark') {
            g.globalCompositeOperation = 'lighter';
            g.strokeStyle = p.color; g.lineWidth = p.s; g.lineCap = 'round';
            g.beginPath(); g.moveTo(p.x, p.y); g.lineTo(p.x - p.vx * 2.2, p.y - p.vy * 2.2); g.stroke();
            g.globalCompositeOperation = 'source-over';
          } else {
            g.save(); g.translate(p.x, p.y); g.rotate(p.r);
            if (p.kind === 'shard') { g.beginPath(); g.moveTo(-p.s / 2, -p.s / 3); g.lineTo(p.s / 2, -p.s / 2); g.lineTo(p.s / 4, p.s / 2); g.closePath(); g.fill(); g.strokeStyle = '#ffffff88'; g.lineWidth = 1; g.stroke(); }
            else g.fillRect(-p.s / 2, -p.s / 4, p.s, p.s / 2);
            g.restore();
          }
        }
        for (let i = parts.length - 1; i >= 0; i--) if (parts[i].life <= 0) parts.splice(i, 1);
        g.globalAlpha = 1;
        // idle rattle: something inside wants out
        if (!opened && !busy && hits < 3 && t > 900 && now - lastHit > 1400 && Math.random() < 0.012) {
          const b = $('.cs-crate', ov); b.classList.remove('rattle'); void b.offsetWidth; b.classList.add('rattle');
        }
        raf = requestAnimationFrame(frame);
      }
      raf = requestAnimationFrame(frame);
      // the drop: it slams onto the floor
      setTimeout(() => {
        if (!alive) return;
        quake(ov, 1);
        rings.push({ at: performance.now(), ms: 700, size: 260, w: 8, color: col });
        burst(26, 7, { up: true, kind: 'chip' });
        sfx(0);
      }, 430);
      setTimeout(() => alive && ov.classList.add('ready'), 700);
      function finish(res) {
        alive = false;
        cancelAnimationFrame(raf);
        removeEventListener('keydown', onKey, true);
        removeEventListener('resize', fit);
        ov.classList.add('out');
        setTimeout(() => ov.remove(), 500);
        resolve(res);
      }
      async function hit() {
        const now = performance.now();
        if (!ov.classList.contains('ready') || busy || hits >= 3 || now - lastHit < 240) return;
        lastHit = now;
        hits++;
        if (hits === 1) req0 = open().then((r) => ({ r }), (e) => ({ e }));
        ov.style.setProperty('--heat', String(hits / 3));
        ov.dataset.hits = String(hits);
        $$('.cs-dots i', ov).forEach((d, i) => d.classList.toggle('on', i < hits));
        $('.cs-hint b', ov).textContent = hits === 1 ? 'Again!' : hits === 2 ? 'One more!' : '';
        const b = $('.cs-crate', ov);
        b.style.setProperty('--tilt', `${rnd(6, 10) * (Math.random() < 0.5 ? -1 : 1) * (1 + hits * 0.4)}deg`);
        b.classList.remove('hit', 'rattle'); void b.offsetWidth; b.classList.add('hit');
        crack(hits);
        quake(ov, hits);
        rings.push({ at: now, ms: 600 + hits * 150, size: 180 + hits * 90, w: 6 + hits * 3, color: hits === 3 ? '#ffffff' : col });
        burst(18 + hits * 22, 7 + hits * 3);
        sfx(hits);
        if (hits < 3) return;
        // the third hit: it charges up, trembling and glowing white …
        busy = true;
        ov.classList.add('charge');
        const [res] = await Promise.all([req0, sleep(850)]);
        if (res.e) {
          toast(cleanError(res.e), 'error');
          return finish(null);
        }
        // … and blows apart
        opened = performance.now();
        ov.classList.remove('charge');
        ov.classList.add('burst');
        quake(ov, 4);
        sfx(4);
        const at = centre();
        rings.push({ at: opened, ms: 900, size: Math.max(innerWidth, innerHeight) * 0.8, w: 16, color: '#ffffff' }, { at: opened + 120, ms: 1100, size: Math.max(innerWidth, innerHeight), w: 12, color: col });
        burst(Math.round(26 * big), 16, { at, kind: 'shard', long: 1.4 });
        burst(Math.round(120 * big), 18, { at, kind: 'spark', long: 1.2 });
        burst(40, 12, { at, kind: 'chip' });
        await sleep(1150);
        finish(res.r);
      }
      const onKey = (e) => {
        if (e.key === 'Escape' && hits === 0) { e.preventDefault(); e.stopPropagation(); finish(null); }
        else if ([' ', 'Enter'].includes(e.key)) { e.preventDefault(); e.stopPropagation(); hit(); }
      };
      addEventListener('keydown', onKey, true);
      addEventListener('resize', fit);
      ov.addEventListener('click', hit);
    });
  }
  /** Shakes an overlay; power 1..4 */
  function quake(el, power) {
    el.style.setProperty('--qp', String(power));
    el.classList.remove('quake'); void el.offsetWidth; el.classList.add('quake');
  }

  async function openCrate(c, card) {
    if (c.choice) return openChoice(c);
    const res = await crateSequence(c.tier, c.name, () => req('POST', '/api/crates/open', { id: c.id }));
    if (res) revealReward(res.reward, c.name);
  }
  /** Owner tools: the crate opening of a tier with a made-up reward – nothing is opened or given. */
  R.testCrate = async function testCrate(tier) {
    if (!(await crateSequence(tier, crateName(tier), () => sleep(200).then(() => ({}))))) return;
    const rar = RARITY_OF_TIER[tier];
    const pool = Object.entries(LIST).flatMap(([type, list]) => (state.catalog[list] || []).filter((i) => i.rarity === rar && !i.apex && i.price > 0).map((i) => [type, i]));
    const hit = pool[(Math.random() * pool.length) | 0];
    if (tier === 'slime' || !hit) return revealReward({ points: 150 }, crateName(tier));
    revealReward({ item: { type: hit[0], id: hit[1].id, name: hit[1].name, rarity: hit[1].rarity } }, crateName(tier));
  };
  /** Owner tools: the pass shows with a sample reward. */
  R.testPass = function testPass(kind) {
    const color = (pass && pass.season.color) || (user() && user().pass && user().pass.season && user().pass.season.color) || '#7CFF6B';
    const p = pass || (user() && user().pass) || { season: { number: 1, name: 'Season' }, level: 12, sections: [] };
    if (kind === 'unlock') return apexUnlock(p);
    if (kind === 'gifted') return apexUnlock(p, { from: (user() && user().name) || 'Owner', owner: true });
    if (kind === 'milestone') return show({ kind: 'milestone', level: 50, color, kicker: 'MILESTONE · APEX', title: 'Legendary Crate', sub: 'It’s waiting in Crates – open it whenever you want.', item: crateIcon('legendary', null, true), chips: [] });
    const vis = document.createElement('div');
    vis.className = 'ps-mega-vis';
    const b = document.createElement('span'); badgeEl(b, 'apexmaster'); b.className += ' rw-badge xl';
    vis.append(b);
    return show({ kind: 'mega', level: 100, color, kicker: `${(p.season.name || '').toUpperCase()} · APEX`, title: 'APEX MASTER', sub: 'Level 100. The Apex Master badge is yours – nobody gets there by accident.', item: vis, chips: ['Demon Wings', '+1,000 SP', 'Apex Master badge'] });
  };
  function revealReward(r, from) {
    if (r.item) {
      const it = catItem(r.item.type, r.item.id);
      const list = LIST[r.item.type];
      celebrate({ tier: r.item.rarity, item: it ? giftVisual(list, it) : null, accent: it && it.accent, rarity: `${r.item.rarity} · from the ${from}`,
        title: `${r.item.name} ${TYPE_LABEL[list] || ''}`.trim(), sub: `${r.points ? `+${pts(r.points)} SP · ` : ''}It’s in your wardrobe now.`, onClose: () => renderRewards() });
    } else {
      const coin = document.createElement('div');
      coin.className = 'cel-coins';
      coin.innerHTML = '<i class="coin"></i>';
      celebrate({ tier: 'daily', item: coin, rarity: from, title: `+${pts(r.points)} Slimepoints`, sub: r.duplicate ? 'You already own everything of that rarity – so you get Slimepoints instead.' : '', amount: r.points, onClose: () => renderRewards() });
    }
    bumpWallet();
  }

  /** A Choice crate: every item of its rarity you don't own, pick one. */
  async function openChoice(c) {
    let r;
    try { r = await req('POST', '/api/crates/open', { id: c.id }); } catch (e) { return toast(cleanError(e), 'error'); }
    const options = r.options || [];
    const ov = document.createElement('div');
    ov.className = 'modal open choice-modal';
    ov.innerHTML = `<div class="modal-card choice-card" style="--cc:${TIER_COLOR[c.choice]}"><div class="choice-head"><div><h3>${esc(c.name)}</h3><p>Pick any ${c.choice === 'ultra' ? 'ULTRA' : c.choice} item you don’t own yet – it’s yours forever.</p></div>
      <div class="seg choice-filter"></div><button class="icon-btn" data-x title="Later"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button></div>
      <div class="choice-grid"></div><div class="choice-foot"><span class="choice-picked">Nothing picked yet</span><button class="btn btn-accent" data-take disabled>Take it</button></div></div>`;
    document.body.append(ov);
    let picked = null, filter = 'all';
    const types = [...new Set(options.map((o) => o.type))];
    const segEl = $('.choice-filter', ov);
    segEl.innerHTML = ['all', ...types].map((t) => `<button data-t="${t}" class="${t === 'all' ? 'active' : ''}">${t === 'all' ? 'All' : cap(TYPE_LABEL[LIST[t]] || t)}</button>`).join('');
    const fill = () => {
      const grid = $('.choice-grid', ov);
      grid.innerHTML = '';
      if (!options.length) grid.innerHTML = '<div class="empty">You own everything of this rarity – take the Slimepoints instead.</div>';
      for (const o of options.filter((x) => filter === 'all' || x.type === filter)) {
        const it = catItem(o.type, o.id);
        if (!it) continue;
        const card = document.createElement('button');
        card.className = `shop-item choice-item${picked === o ? ' picked' : ''}`;
        card.style.setProperty('--c', it.accent);
        if (window.rarityBg) rarityBg(card, it, LIST[o.type]);
        card.append(cosmeticCanvas(it, LIST[o.type]));
        card.insertAdjacentHTML('beforeend', `<b>${esc(it.name)}</b><span class="shop-kind">${esc(TYPE_LABEL[LIST[o.type]] || '')}</span>`);
        card.addEventListener('click', () => { picked = o; $('.choice-picked', ov).textContent = `${it.name} ${TYPE_LABEL[LIST[o.type]] || ''}`; $('[data-take]', ov).disabled = false; fill(); });
        grid.append(card);
      }
      if (!options.length) { $('[data-take]', ov).disabled = false; $('[data-take]', ov).textContent = 'Take the Slimepoints'; }
    };
    $$('button', segEl).forEach((b) => b.addEventListener('click', () => { filter = b.dataset.t; $$('button', segEl).forEach((x) => x.classList.toggle('active', x === b)); fill(); }));
    fill();
    $('[data-x]', ov).addEventListener('click', () => ov.remove());
    $('[data-take]', ov).addEventListener('click', async () => {
      try {
        const res = await req('POST', '/api/crates/open', { id: c.id, pick: picked ? { type: picked.type, id: picked.id } : { type: '', id: '' } });
        ov.remove();
        revealReward(res.reward, c.name);
      } catch (e) { toast(cleanError(e), 'error'); }
    });
  }

  // ===================================================================== wishlist
  const wishKey = (list, item) => `${list === 'bundle' ? 'bundle' : TYPE_KEY[list]}:${item.id}`;
  R.wishHeart = function wishHeart(card, list, item) {
    const u = user();
    if (!u || !online() || item.rarity === 'exclusive' || !(item.price > 0) || owns(list, item)) return;
    const key = wishKey(list, item);
    const on = (u.wishlist || []).includes(key);
    const b = document.createElement('button');
    b.className = `wish-btn${on ? ' on' : ''}`;
    b.title = on ? 'On your wishlist – you get told when it is in the shop' : 'Add to wishlist – get told when it is in the Item Shop';
    b.innerHTML = '<svg viewBox="0 0 24 24"><path d="M12 20.5s-7.5-4.6-9.2-9.4C1.6 7.6 4 4.5 7.3 4.5c2 0 3.4 1.1 4.7 2.7 1.3-1.6 2.7-2.7 4.7-2.7 3.3 0 5.7 3.1 4.5 6.6-1.7 4.8-9.2 9.4-9.2 9.4z"/></svg>';
    if (on && (u.wishToday || []).includes(key)) card.classList.add('wished-today');
    b.addEventListener('click', async (e) => {
      e.stopPropagation();
      b.classList.toggle('on');
      try {
        await req('POST', '/api/wishlist', { type: key.split(':')[0], id: item.id, on: b.classList.contains('on') });
        toast(b.classList.contains('on') ? `${item.name} is on your wishlist – you get told when it’s in the shop.` : `${item.name} removed from your wishlist.`);
      } catch (err) { b.classList.toggle('on'); toast(cleanError(err), 'error'); }
    });
    card.append(b);
  };
  function wishNotice(u) {
    const today = u.wishToday || [];
    if (!today.length || store.get('wishSeen') === `${day()}:${today.join(',')}`) return;
    store.set('wishSeen', `${day()}:${today.join(',')}`);
    const names = today.map((k) => { const [t, id] = k.split(':'); const it = t === 'bundle' ? (state.catalog.bundles || []).find((b) => b.id === id) : catItem(t, id); return it ? it.name : id; });
    setTimeout(() => toast(`♥ On your wishlist and in the Item Shop today: ${names.join(', ')}`), 2500);
  }

  // ===================================================================== cape maker ranking
  let ranking = null, rankingAt = 0;
  R.capeRanking = async function capeRanking(root) {
    if (!online()) return;
    const sec = document.createElement('div');
    sec.className = 'shop-section cape-ranking';
    sec.innerHTML = '<h4>Top cape makers <small>players whose capes sell the most – make one and earn 25 % of every sale</small></h4><div class="rank-list"></div>';
    root.append(sec);
    if (!ranking || Date.now() - rankingAt > 5 * 60 * 1000) {
      try { ranking = (await req('GET', '/api/capes/ranking')).makers; rankingAt = Date.now(); } catch { ranking = []; }
    }
    const list = $('.rank-list', sec);
    if (!ranking.length) { list.innerHTML = '<div class="empty">No player capes have sold yet – be the first: Wardrobe → Capes → Submit a cape.</div>'; return; }
    list.innerHTML = ranking.slice(0, 10).map((m) => `<div class="rank-row r${m.rank}"><span class="rank-n">${m.rank <= 3 ? ['🥇', '🥈', '🥉'][m.rank - 1] : m.rank}</span>
      <img alt="" data-head="${esc(m.name)}" /><div><b>${esc(m.name)}${m.plus ? ' <span class="rank-pill plus">★</span>' : ''}</b><small>${m.capes.slice(0, 3).map((c) => esc(c.name)).join(' · ')}</small></div>
      <span class="rank-sales"><b>${pts(m.sales)}</b> sold</span></div>`).join('');
    $$('[data-head]', list).forEach((img) => friendHead(img.dataset.head, img));
  };

  // ===================================================================== outfits (wardrobe presets)
  function renderOutfits() {
    const el = $('#outfits');
    const u = user();
    if (!el) return;
    if (!u || !online()) { el.innerHTML = ''; return; }
    const list = u.outfits || [];
    el.innerHTML = `<div class="of-head"><b>Outfits</b><small>Save what you wear and switch with one click – also in game</small></div>
      <div class="of-row">${list.map((o) => `<div class="of-chip" data-id="${o.id}"><button class="of-apply" title="Wear this outfit">${esc(o.name)}</button>
        <button class="of-mini" data-ren title="Rename">✎</button><button class="of-mini" data-del title="Delete">✕</button></div>`).join('')}
        ${list.length < 12 ? '<button class="of-add" id="of-add">+ Save current outfit</button>' : ''}</div>`;
    $$('.of-chip', el).forEach((chip) => {
      const id = chip.dataset.id;
      $('.of-apply', chip).addEventListener('click', () => applyOutfit(id, chip));
      $('[data-ren]', chip).addEventListener('click', () => nameInput(chip, list.find((o) => o.id === id).name, (name) => req('POST', '/api/outfits/rename', { id, name })));
      $('[data-del]', chip).addEventListener('click', async () => { await req('POST', '/api/outfits/delete', { id }).catch((e) => toast(cleanError(e), 'error')); });
    });
    const add = $('#of-add', el);
    if (add) add.addEventListener('click', () => nameInput(add, `Outfit ${list.length + 1}`, async (name) => {
      await api.account.equip(state.settings.cosmetics).catch(() => {}); // the server has exactly what you wear
      await req('POST', '/api/outfits/save', { name });
      toast(`Saved "${name}"`);
    }));
  }
  function nameInput(anchor, value, onSave) {
    const inp = document.createElement('input');
    inp.className = 'of-input';
    inp.maxLength = 24;
    inp.value = value;
    anchor.replaceWith(inp);
    inp.focus(); inp.select();
    let done = false;
    const finish = async (save) => {
      if (done) return;
      done = true;
      if (save && inp.value.trim()) await Promise.resolve(onSave(inp.value.trim())).catch((e) => toast(cleanError(e), 'error'));
      renderOutfits();
    };
    inp.addEventListener('keydown', (e) => { if (e.key === 'Enter') finish(true); if (e.key === 'Escape') finish(false); });
    inp.addEventListener('blur', () => finish(true));
  }
  async function applyOutfit(id, chip) {
    try {
      await req('POST', '/api/outfits/apply', { id });
      const u = user();
      // the launcher keeps its own copy of what you wear: take the outfit's
      const eq = { ...u.equipped };
      await saveSettings({ cosmetics: { ...state.settings.cosmetics, ...eq } });
      applyCapeToViewers();
      renderWardrobe();
      chip && burst(chip, 'var(--accent)');
      toast('Outfit on – everyone sees it.');
    } catch (e) { toast(cleanError(e), 'error'); }
  }

  // ===================================================================== try on a friend's outfit
  R.tryOn = function tryOn(f) {
    const look = f.look || {};
    const eq = look.equipped || {};
    const items = Object.keys(LIST).filter((t) => t !== 'emote' && t !== 'tag').map((t) => [t, eq[t]]).filter(([, id]) => id && id !== 'none').map(([t, id]) => [t, catItem(t, id)]).filter(([, it]) => it);
    const ov = document.createElement('div');
    ov.className = 'modal open tryon-modal';
    ov.innerHTML = `<div class="modal-card tryon-card"><div class="to-view"><canvas></canvas><small>${esc(f.name)}’s outfit on your skin</small></div>
      <div class="to-side"><h3>${esc(f.name)}’s outfit</h3><p>Try it on – wear what you own, buy what’s in today’s shop, or wish for the rest.</p>
      <div class="to-list"></div><div class="to-actions"><button class="btn btn-ghost" data-x>Close</button><button class="btn btn-accent" data-wear>Wear what I own</button></div></div></div>`;
    document.body.append(ov);
    const viewer = makeViewer($('canvas', ov), { zoom: 0.72, speed: 0.9, rotation: Math.PI * 0.85 });
    viewer.autoRotate = true;
    if (state.skin) viewer.loadSkin(state.skin, { model: state.profile && state.profile.slim ? 'slim' : 'default' });
    const cape = items.find(([t]) => t === 'cape');
    viewer.loadCape(cape ? cape[1].image : null);
    window.dress(viewer, 'bundle', items.map(([t, it]) => [LIST[t], it]), { left: eq.companionLeft === true });
    const u = user();
    const list = $('.to-list', ov);
    if (!items.length) list.innerHTML = '<div class="empty">They aren’t wearing anything special right now.</div>';
    for (const [t, it] of items) {
      const l = LIST[t];
      const mine = owns(l, it), today = u && u.shop && (u.shop[t] || []).includes(it.id);
      const row = document.createElement('div');
      row.className = 'to-row';
      row.append(cosmeticCanvas(it, l));
      row.insertAdjacentHTML('beforeend', `<div><b>${esc(it.name)}</b><small>${esc(TYPE_LABEL[l])} · <span class="rarity ${it.rarity}">${it.rarity}</span></small></div>
        ${mine ? `<span class="to-own">${CHECK} Owned</span>` : today ? `<button class="btn btn-accent" data-buy>${pts(it.price)} SP</button>` : it.rarity === 'exclusive' ? '<span class="to-note">Slime+</span>' : '<span class="to-note">Not in shop today</span>'}`);
      const b = $('[data-buy]', row);
      if (b) b.addEventListener('click', () => { ov.remove(); viewer.dispose && viewer.dispose(); openBuy(l, it); });
      if (!mine && !today) R.wishHeart(row, l, it);
      list.append(row);
    }
    const close = () => { ov.remove(); try { viewer.dispose(); } catch {} };
    $('[data-x]', ov).addEventListener('click', close);
    ov.addEventListener('mousedown', (e) => e.target === ov && close());
    $('[data-wear]', ov).addEventListener('click', async () => {
      const mine = items.filter(([t, it]) => owns(LIST[t], it));
      if (!mine.length) return toast('You don’t own any of these yet.', 'error');
      for (const [t, it] of mine) await selectCosmetic(LIST[t], it);
      close();
      toast(`Wearing ${mine.length} of ${f.name}’s items.`);
    });
  };

  // ===================================================================== party
  let party = null, partyWarpSeen = null, partyTimer = null;
  R.partyInvite = async function partyInvite(name) {
    try {
      party = await req('POST', '/api/party/invite', { name });
      toast(`Invited ${name} to your party – they can accept in the launcher or in game.`);
      renderParty();
    } catch (e) { toast(cleanError(e), 'error'); }
  };
  async function pollParty() {
    if (!online() || document.hidden) return;
    try {
      party = await req('GET', '/api/party');
    } catch { return; }
    const p = party.party;
    // the leader took the party to a server: offer to join
    if (p && p.warp && !p.isLeader && p.warp.id !== partyWarpSeen) {
      const first = partyWarpSeen === null && Date.now() - p.warp.at > 60000;
      partyWarpSeen = p.warp.id;
      if (!first) warpPrompt(p.warp);
    } else if (p && p.warp && partyWarpSeen === null) partyWarpSeen = p.warp.id;
    if (party.invites.length) $('#friends-dot').classList.remove('hidden');
    renderParty();
  }
  async function warpPrompt(w) {
    if (state.running) return toast(`${w.by} is taking the party to ${w.server} – join from the in-game prompt.`);
    const pick = await askChoice({ title: `${w.by} is taking the party to ${w.server}`, text: 'Start Minecraft and join them?',
      choices: [{ value: 'join', label: `Join ${w.server}`, sub: 'Starts the selected version straight onto the server', primary: true }, { value: null, label: 'Not now', sub: '' }] });
    if (pick === 'join') joinFriend(w.by, w.server);
  }
  function renderParty() {
    const el = $('#party-card');
    if (!el) return;
    if (!online()) { el.innerHTML = ''; return; }
    const d = party || { party: null, invites: [] };
    const p = d.party;
    let html = '<h4 class="pc-title">Party</h4>';
    for (const inv of d.invites) {
      html += `<div class="pc-invite"><b>${esc(inv.from)}</b> invited you to their party (${inv.size}) <span><button class="btn btn-accent" data-acc="${inv.id}">Join</button><button class="btn btn-ghost" data-dec="${inv.id}">No</button></span></div>`;
    }
    if (!p) {
      html += '<p class="hint">Play together: invite friends with the <b>+</b> button on their card. The leader can take everyone to a server with one click.</p>';
    } else {
      html += `<div class="pc-members">${p.members.map((m) => `<div class="pc-m"><img alt="" data-head="${esc(m.name)}" /><div><b>${m.leader ? '👑 ' : ''}${esc(m.name)}</b><small>${esc(activityText(m.activity))}</small></div>
        ${p.isLeader && !m.leader ? `<span class="pc-ctl"><button class="icon-btn" data-promote="${esc(m.name)}" title="Make leader">👑</button><button class="icon-btn" data-kick="${esc(m.name)}" title="Remove">✕</button></span>` : ''}</div>`).join('')}
        ${p.pending.map((n) => `<div class="pc-m pending"><img alt="" data-head="${esc(n)}" /><div><b>${esc(n)}</b><small>invited…</small></div></div>`).join('')}</div>
        ${p.isLeader ? `<div class="pc-warp"><input class="input" id="pc-server" placeholder="Take the party to a server…" value="${esc((user().activity && user().activity.server) || '')}" spellcheck="false" /><button class="btn btn-accent" id="pc-warp">Go</button></div>` : p.warp ? `<div class="pc-warpnote">Party server: <b>${esc(p.warp.server)}</b> <button class="btn btn-ghost" id="pc-join">Join</button></div>` : ''}
        <div class="pc-chat"><div class="pc-msgs">${p.chat.map((m) => m.system ? `<div class="sys">${esc(m.text)}</div>` : `<div><b>${esc(m.from)}:</b> ${esc(m.text)}</div>`).join('') || '<div class="sys">Say hi to your party.</div>'}</div>
        <div class="pc-say"><input class="input" id="pc-text" placeholder="Message the party…" maxlength="200" /><button class="btn btn-ghost" id="pc-send">Send</button></div></div>
        <button class="btn btn-ghost pc-leave" id="pc-leave">Leave party</button>`;
    }
    const focusText = document.activeElement && document.activeElement.id === 'pc-text' ? $('#pc-text').value : null;
    const focusServer = document.activeElement && document.activeElement.id === 'pc-server' ? $('#pc-server').value : null;
    el.innerHTML = html;
    if (focusText !== null) { $('#pc-text').value = focusText; $('#pc-text').focus(); }
    if (focusServer !== null && $('#pc-server')) { $('#pc-server').value = focusServer; $('#pc-server').focus(); }
    const msgs = $('.pc-msgs', el);
    if (msgs) msgs.scrollTop = msgs.scrollHeight;
    $$('[data-head]', el).forEach((img) => friendHead(img.dataset.head, img));
    const act = async (path, body, msg) => { try { party = await req('POST', path, body); if (msg) toast(msg); renderParty(); } catch (e) { toast(cleanError(e), 'error'); } };
    $$('[data-acc]', el).forEach((b) => b.addEventListener('click', () => act('/api/party/accept', { id: b.dataset.acc }, 'You joined the party.')));
    $$('[data-dec]', el).forEach((b) => b.addEventListener('click', () => act('/api/party/decline', { id: b.dataset.dec })));
    $$('[data-kick]', el).forEach((b) => b.addEventListener('click', () => act('/api/party/kick', { name: b.dataset.kick })));
    $$('[data-promote]', el).forEach((b) => b.addEventListener('click', () => act('/api/party/promote', { name: b.dataset.promote })));
    const warp = $('#pc-warp', el);
    if (warp) warp.addEventListener('click', () => act('/api/party/warp', { server: $('#pc-server').value.trim() }, 'Your party is on its way.'));
    const join = $('#pc-join', el);
    if (join) join.addEventListener('click', () => warpPrompt(p.warp));
    const send = () => { const t = $('#pc-text').value.trim(); if (t) act('/api/party/chat', { text: t }); };
    if ($('#pc-send', el)) { $('#pc-send', el).addEventListener('click', send); $('#pc-text', el).addEventListener('keydown', (e) => e.key === 'Enter' && send()); }
    if ($('#pc-leave', el)) $('#pc-leave', el).addEventListener('click', () => act('/api/party/leave', {}, 'You left the party.'));
  }

  // ===================================================================== server stats
  R.openStats = async function openStats() {
    let s;
    try { s = await req('GET', '/api/stats'); } catch (e) { return toast(cleanError(e), 'error'); }
    const kd = (k, d) => (d ? (k / d).toFixed(2) : k ? `${k}.00` : '–');
    const tk = s.servers.reduce((a, x) => a + x.kills, 0), td = s.servers.reduce((a, x) => a + x.deaths, 0), tw = s.servers.reduce((a, x) => a + x.wins, 0);
    // 2.25 PvP stats: hits per swing, longest combo, most kills in a row
    const th = s.servers.reduce((a, x) => a + (x.hits || 0), 0), tsw = s.servers.reduce((a, x) => a + (x.swings || 0), 0);
    const acc = (h, sw) => (sw >= 30 ? `${Math.round(Math.min(1, h / sw) * 1000) / 10}%` : '–');
    const bestCombo = Math.max(0, ...s.servers.map((x) => x.bestCombo || 0)), bestStreak = Math.max(0, ...s.servers.map((x) => x.bestStreak || 0));
    const ov = document.createElement('div');
    ov.className = 'modal open stats-modal';
    ov.innerHTML = `<div class="modal-card stats-card"><div class="st-head"><h3>Your server stats</h3><button class="icon-btn" data-x><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button></div>
      <div class="st-tiles"><div><b>${hours(s.total)}</b><small>played</small></div><div><b>${hours(s.multiplayer)}</b><small>on servers</small></div>
        <div><b>${pts(tk)}</b><small>kills</small></div><div><b>${kd(tk, td)}</b><small>K/D</small></div><div><b>${pts(tw)}</b><small>wins</small></div></div>
      <div class="st-tiles st-pvp"><div><b>${acc(th, tsw)}</b><small>hit accuracy</small></div><div><b>${bestCombo}</b><small>best combo</small></div><div><b>${bestStreak}</b><small>best killstreak</small></div><div><b>${pts(th)}</b><small>hits</small></div></div>
      ${s.servers.length ? `<div class="st-table"><div class="st-row h"><span>Server</span><span>Time</span><span>Kills</span><span>Deaths</span><span>K/D</span><span>Accuracy</span><span>Combo</span><span>Streak</span><span>Wins</span><span>Last played</span></div>
        ${s.servers.map((x) => `<div class="st-row"><span title="${esc(x.host)}">${esc(x.host)}</span><span>${hours(x.time)}</span><span>${x.kills}</span><span>${x.deaths}</span><span>${kd(x.kills, x.deaths)}</span><span>${acc(x.hits || 0, x.swings || 0)}</span><span>${x.bestCombo || 0}</span><span>${x.bestStreak || 0}</span><span>${x.wins}</span><span>${x.last ? ago(x.last) : '–'}</span></div>`).join('')}</div>`
        : '<div class="empty">Play on a server to see your stats here.</div>'}
      <p class="hint">Counted by the Slime mod (1.21.4 and newer) on servers: kills, deaths, wins, hit accuracy (hits on players per swing, block mining and placing don't count), your longest combo and most kills in a row. Time comes from the launcher.</p></div>`;
    document.body.append(ov);
    $('[data-x]', ov).addEventListener('click', () => ov.remove());
    ov.addEventListener('mousedown', (e) => e.target === ov && ov.remove());
  };

  // ===================================================================== clips
  R.renderClips = async function renderClips() {
    const grid = $('#clip-grid');
    const list = await api.clips.list().catch(() => []);
    clipStore(list);
    if (!list.length) {
      grid.innerHTML = `<div class="empty clips-empty"><b>No clips yet</b><span>In game: open the Slime menu (Right Shift), turn on <b>Clips</b> and set its hotkey (default <kbd>F8</kbd>). When something cool happens, press it – the last seconds are saved here.</span></div>`;
      return;
    }
    grid.innerHTML = '';
    for (const c of list) {
      const card = document.createElement('div');
      card.className = 'clip-card';
      card.innerHTML = `<div class="clip-thumb">${c.thumb ? `<img src="${c.thumb}" alt="" />` : ''}<span class="clip-len">${Math.round((c.frames || 0) / (c.fps || 20))}s · ${Math.round(c.fps || 20)} FPS${c.audio ? ' · 🔊' : ''}</span><i class="clip-play"></i></div>
        <div class="clip-meta"><b>${esc(c.server || c.world || 'Clip')}</b><small>${new Date(c.at || Date.now()).toLocaleString()}</small></div>`;
      card.addEventListener('click', () => (c.video ? playVideo(c) : window.CE ? CE.open(c) : playClip(c))); // 2.19: the clip editor (clips.js)
      grid.append(card);
    }
  };
  // 2.39.3: how much room the clips take – and one button that saves every clip as a video (the frames of a 30 s clip
  // take ~360 MB, its video ~30 MB)
  const mb = (n) => (n >= 1e9 ? `${(n / 1e9).toFixed(1)} GB` : `${Math.max(1, Math.round(n / 1e6))} MB`);
  let storeBusy = false;
  function clipStore(list) {
    const box = $('#clip-store');
    if (!box || storeBusy) return;
    const total = list.reduce((n, c) => n + (c.bytes || 0), 0);
    const raw = list.filter((c) => c.hasFrames && !c.video);
    const rawBytes = raw.reduce((n, c) => n + (c.bytes || 0), 0);
    box.classList.toggle('hidden', !list.length);
    if (!list.length) return;
    box.innerHTML = `<div class="cs-info"><b>${mb(total)}</b><span>${list.length} clip${list.length === 1 ? '' : 's'}${raw.length ? ` · ${raw.length} not saved as a video yet (${mb(rawBytes)})` : ' · all saved as videos'}</span>
      ${total ? `<i class="cs-bar"><i style="width:${Math.round((rawBytes / total) * 100)}%"></i></i>` : ''}</div>
      ${raw.length ? `<button class="btn btn-accent" id="cs-all">Save all as video</button>` : ''}`;
    const btn = $('#cs-all', box);
    if (btn) btn.addEventListener('click', () => saveAll(raw, box));
  }
  async function saveAll(raw, box) {
    if (storeBusy || !window.ClipVideo) return;
    storeBusy = true;
    const info = $('.cs-info span', box), bar = $('.cs-bar i', box), btn = $('#cs-all', box);
    btn.disabled = true; btn.textContent = 'Saving…';
    let done = 0, freed = 0;
    for (const c of raw) {
      try {
        const frames = await api.clips.frames(c.id);
        if (!frames.length) continue;
        const fps = c.fps || 20, outFps = Math.min(60, fps);
        const count = Math.max(1, Math.round((frames.length / fps) * outFps));
        // frames are read from disk a few ahead of the encoder – never all at once (a clip is thousands of pictures)
        const get = ClipVideo.frames(frames);
        const first = await get(0);
        const W = Math.round(((c.width || (first && first.naturalWidth) || 1280) / 2)) * 2, H = Math.round(((c.height || (first && first.naturalHeight) || 720) / 2)) * 2;
        let audio = null;
        try { const wav = await api.clips.audio(c.id); if (wav) { const ac = new AudioContext(); audio = await ac.decodeAudioData(new Uint8Array(wav).buffer); ac.close().catch(() => {}); } } catch {}
        const out = await ClipVideo.encode({
          format: 'mp4', width: W, height: H, fps: outFps, frames: count, audio, bps: 10e6,
          draw: async (n, g) => {
            const im = await get(Math.floor((n * fps) / outFps));
            if (im) g.drawImage(im, 0, 0, W, H);
          },
          onProgress: (p) => { if (bar) bar.style.width = `${Math.round(((done + p) / raw.length) * 100)}%`; info.textContent = `Saving clip ${done + 1} of ${raw.length} – ${Math.round(p * 100)}%`; },
        });
        if (!out) throw new Error('This PC cannot make videos.');
        await api.clips.saveVideo(c.id, out.data, out.ext);
        freed += Math.max(0, (c.bytes || 0) - out.data.length);
      } catch (e) { toast(`${c.server || 'Clip'}: ${cleanError(e)}`, 'error'); }
      done++;
    }
    storeBusy = false;
    toast(`Saved ${done} clip${done === 1 ? '' : 's'} as video – ${mb(freed)} freed`);
    R.renderClips();
  }
  $('#clips-folder').addEventListener('click', () => api.app.openFolder('clips').catch(() => {}));
  // a clip saved in game (or deleted in the folder) appears at once – no restart, no page switch
  api.clips.onChanged(() => { if ($('#page-clips').classList.contains('active')) R.renderClips(); });
  /** 2.39.2: a clip saved as a video (no frames left) plays as that video */
  async function playVideo(c) {
    const url = await api.clips.videoUrl(c.id).catch(() => null);
    if (!url) return toast('This clip has no video.', 'error');
    const ov = document.createElement('div');
    ov.className = 'modal open clip-modal';
    ov.innerHTML = `<div class="modal-card clip-player"><video controls autoplay style="width:100%;max-height:70vh;border-radius:10px;background:#000"></video><div class="cp-bar">
      <button class="btn btn-ghost" data-folder>Show file</button><button class="btn btn-ghost danger" data-del>Delete</button><button class="btn btn-accent" data-x>Close</button></div></div>`;
    document.body.append(ov);
    const v = $('video', ov);
    v.src = `${url}?${Date.now()}`;
    const close = () => { v.pause(); v.removeAttribute('src'); v.load(); ov.remove(); };
    ov.addEventListener('click', (e) => { if (e.target === ov) close(); });
    $('[data-x]', ov).addEventListener('click', close);
    $('[data-folder]', ov).addEventListener('click', () => api.clips.open(c.id));
    $('[data-del]', ov).addEventListener('click', async () => { close(); await api.clips.remove(c.id); R.renderClips(); toast('Clip deleted.'); });
  }
  async function playClip(c) {
    const frames = await api.clips.frames(c.id).catch(() => []);
    if (!frames.length) return toast('This clip has no frames.', 'error');
    const imgs = await Promise.all(frames.map(loadImage));
    const ov = document.createElement('div');
    ov.className = 'modal open clip-modal';
    ov.innerHTML = `<div class="modal-card clip-player"><canvas></canvas><div class="cp-bar"><button class="btn btn-ghost" data-pp>Pause</button><input type="range" class="range" min="0" max="${imgs.length - 1}" value="0" />
      <button class="btn btn-ghost" data-webm>Save as video</button><button class="btn btn-ghost" data-folder>Show file</button><button class="btn btn-ghost danger" data-del>Delete</button><button class="btn btn-accent" data-x>Close</button></div></div>`;
    document.body.append(ov);
    const cv = $('canvas', ov), g = cv.getContext('2d');
    cv.width = imgs[0].width; cv.height = imgs[0].height;
    const fps = c.fps || 20;
    let i = 0, playing = true, timer = 0;
    const range = $('input', ov);
    const draw = () => { g.drawImage(imgs[i], 0, 0); range.value = i; };
    const tick = () => { if (playing) { i = (i + 1) % imgs.length; draw(); } };
    draw();
    timer = setInterval(tick, 1000 / fps);
    range.addEventListener('input', () => { i = Number(range.value); draw(); });
    $('[data-pp]', ov).addEventListener('click', (e) => { playing = !playing; e.target.textContent = playing ? 'Pause' : 'Play'; });
    const close = () => { clearInterval(timer); ov.remove(); };
    $('[data-x]', ov).addEventListener('click', close);
    $('[data-folder]', ov).addEventListener('click', () => api.clips.open(c.id));
    $('[data-del]', ov).addEventListener('click', async () => { await api.clips.remove(c.id); close(); R.renderClips(); toast('Clip deleted.'); });
    // WebM export: the frames are played once onto a canvas that is recorded (real time)
    $('[data-webm]', ov).addEventListener('click', async (e) => {
      const btn = e.target;
      btn.disabled = true; btn.textContent = 'Recording…';
      // 2.39.2: frame-exact (no slow motion on a busy PC); the old real-time recording stays as the fallback
      const exact = window.ClipVideo && await ClipVideo.encode({ format: 'mp4', width: cv.width, height: cv.height, fps: Math.min(60, fps),
        frames: Math.max(1, Math.round((imgs.length / fps) * Math.min(60, fps))), draw: (n, ctx) => ctx.drawImage(imgs[Math.min(imgs.length - 1, Math.floor((n * fps) / Math.min(60, fps)))], 0, 0, cv.width, cv.height) }).catch(() => null);
      if (exact) {
        await api.clips.saveVideo(c.id, exact.data, exact.ext);
        close(); R.renderClips();
        return toast(`Saved as clip.${exact.ext}`);
      }
      const rec = document.createElement('canvas');
      rec.width = cv.width; rec.height = cv.height;
      const rg = rec.getContext('2d');
      rg.drawImage(imgs[0], 0, 0);
      const stream = rec.captureStream(fps);
      const mr = new MediaRecorder(stream, { mimeType: MediaRecorder.isTypeSupported('video/webm;codecs=vp9') ? 'video/webm;codecs=vp9' : 'video/webm', videoBitsPerSecond: 8e6 });
      const chunks = [];
      mr.ondataavailable = (ev) => ev.data.size && chunks.push(ev.data);
      const stopped = new Promise((res) => (mr.onstop = res));
      mr.start();
      for (let k = 0; k < imgs.length; k++) { rg.drawImage(imgs[k], 0, 0); await sleep(1000 / fps); }
      mr.stop();
      await stopped;
      const buf = await new Blob(chunks, { type: 'video/webm' }).arrayBuffer();
      await api.clips.saveVideo(c.id, new Uint8Array(buf));
      btn.disabled = false; btn.textContent = 'Save as video';
      toast('Saved as clip.webm');
    });
  }

  // ===================================================================== performance profiles
  const PERF = [
    { id: 'low', name: 'Low-end PC', sub: 'Laptops and old PCs', chips: ['6 chunks', 'Fast graphics', 'No clouds', 'Min particles'] },
    { id: 'balanced', name: 'Balanced', sub: 'The Slime default', chips: ['12 chunks', 'Fast graphics', 'Fast clouds', 'Less particles'] },
    { id: 'fps', name: 'Max FPS', sub: 'PvP – every frame counts', chips: ['8 chunks', 'Fast graphics', 'No clouds', 'No shadows'] },
    { id: 'quality', name: 'Quality', sub: 'Strong PCs – best looks', chips: ['18 chunks', 'Fancy graphics', 'Fancy clouds', 'All particles'] },
  ];
  function renderPerf() {
    const grid = $('#perf-grid');
    if (!grid) return;
    const cur = state.settings && state.settings.perfProfile;
    grid.innerHTML = PERF.map((p) => `<button class="perf-opt${cur === p.id ? ' active' : ''}" data-perf="${p.id}"><b>${p.name}</b><small>${p.sub}</small><span>${p.chips.map((c) => `<i>${c}</i>`).join('')}</span></button>`).join('');
    $$('[data-perf]', grid).forEach((b) => b.addEventListener('click', async () => {
      try {
        await api.perf.apply(b.dataset.perf);
        state.settings = await api.settings.get();
        renderPerf();
        toast(`${PERF.find((p) => p.id === b.dataset.perf).name} applied to ${profileLabel()}${state.running ? ' – restart Minecraft to see it' : ''}.`);
      } catch (e) { toast(cleanError(e), 'error'); }
    }));
  }

  // ===================================================================== FPS test (2.25)
  // bench:run starts the game with -Dslimeclient.benchmark; the mod flies a fixed route for 30 s and writes the result,
  // main keeps the last 20 runs (with the version, pack, profile and mod count) and sends bench:result when the game closes.
  const benchWhat = (r) => [r.pack || `Minecraft ${r.mc}`, r.profile, r.renderDistance ? `${r.renderDistance} chunks` : null, r.shader ? `shader: ${r.shader}` : null, `${r.mods} mods`].filter(Boolean).join(' · ');
  const benchDate = (t) => new Date(t).toLocaleString(undefined, { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' });
  async function renderBench() {
    const el = $('#bench-list');
    if (!el) return;
    const list = await api.bench.list().catch(() => []);
    if (!list.length) { el.innerHTML = '<p class="hint">No tests yet. The test takes about a minute – Minecraft opens and closes by itself.</p>'; return; }
    const best = Math.max(...list.map((r) => r.avg));
    el.innerHTML = `${list.map((r, i) => `<div class="bench-row${i === 0 ? ' latest' : ''}">
        <div class="br-fps"><b>${Math.round(r.avg)}</b><small>FPS</small></div>
        <div class="br-bar"><i style="width:${Math.max(4, (r.avg / best) * 100)}%"></i></div>
        <div class="br-low"><b>${Math.round(r.low1)}</b><small>1% low</small></div>
        <div class="br-what"><span>${esc(benchWhat(r))}</span><small>${benchDate(r.at)}</small></div></div>`).join('')}
      <button class="btn btn-ghost bench-clear">Clear history</button>`;
    $('.bench-clear', el).addEventListener('click', async () => { await api.bench.clear(); renderBench(); });
  }
  function benchResult({ result: r, previous: p, error }) {
    const btn = $('#bench-run');
    if (btn) btn.classList.remove('loading');
    if (error) { toast(error, 'error'); return; }
    renderBench();
    const diff = p ? Math.round(((r.avg - p.avg) / p.avg) * 100) : null;
    const ov = document.createElement('div');
    ov.className = 'modal open bench-modal';
    ov.innerHTML = `<div class="modal-card bench-card"><div class="st-head"><h3>FPS test result</h3><button class="icon-btn" data-x><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button></div>
      <div class="bench-big"><b>${Math.round(r.avg)}</b><span>FPS on average</span></div>
      <div class="st-tiles"><div><b>${Math.round(r.low1)}</b><small>1% low (stutters)</small></div><div><b>${Math.round(r.low01 || r.min)}</b><small>0.1% low</small></div><div><b>${Math.round(r.max)}</b><small>highest</small></div><div><b>${pts(r.frames)}</b><small>frames</small></div></div>
      ${p ? `<div class="bench-cmp ${diff > 2 ? 'up' : diff < -2 ? 'down' : ''}"><span>Before <b>${Math.round(p.avg)} FPS</b>, now <b>${Math.round(r.avg)} FPS</b></span><em>${diff > 0 ? '+' : ''}${diff}%</em>
        <small>Before: ${esc(benchWhat(p))}<br>Now: ${esc(benchWhat(r))}</small></div>` : '<p class="hint">This is your first test. Change something (a profile, shaders, a mod) and test again to see the difference.</p>'}
      <p class="hint">The 1% low is the FPS of the slowest 1% of frames – the lower it is compared to the average, the more the game stutters.</p></div>`;
    document.body.append(ov);
    $('[data-x]', ov).addEventListener('click', () => ov.remove());
    ov.addEventListener('mousedown', (e) => e.target === ov && ov.remove());
  }
  api.bench.onResult(benchResult);
  const benchBtn = $('#bench-run');
  if (benchBtn) benchBtn.addEventListener('click', async () => {
    if (benchBtn.classList.contains('loading')) return;
    benchBtn.classList.add('loading');
    try {
      await api.bench.run();
      toast('FPS test is running – don\'t touch the game, it closes by itself after about a minute.');
    } catch (e) { benchBtn.classList.remove('loading'); toast(cleanError(e), 'error'); }
  });
  renderBench();

  // ===================================================================== owner: crash reports
  async function renderCrashes() {
    const u = user();
    const card = $('#crash-card');
    if (!card) return;
    const allowed = Boolean(u && (u.owner || u.moderator) && online()); // 2.33: moderators read crash reports too
    card.classList.toggle('hidden', !allowed);
    if (!allowed) return;
    let list = [];
    try { list = (await req('GET', '/api/admin/crashes')).crashes; } catch { return; }
    const el = $('#crash-list');
    const tag = (c) => c.replied ? `<em class="crash-tag ${c.replySeen ? 'read' : ''}">${c.replySeen ? 'Answer read' : 'Answered'}</em>` : '';
    el.innerHTML = list.length ? list.slice(0, 40).map((c) => `<button class="crash-row${c.seen ? '' : ' new'}" data-id="${c.id}"><b>${esc(c.name)}</b><span>${esc(c.summary || 'Crash')}</span><small>${tag(c)}${esc(c.mc || '')} · v${esc(c.version || '?')} · ${ago(c.at)}</small></button>`).join('')
      : '<p class="hint">No crash reports – nice.</p>';
    $$('.crash-row', el).forEach((b) => b.addEventListener('click', async () => {
      try {
        const c = await req('POST', '/api/admin/crash', { id: b.dataset.id });
        b.classList.remove('new');
        openCrashView(c);
      } catch (e) { toast(cleanError(e), 'error'); }
    }));
  }
  // 2.31.3: a report opens on its summary (made to be pasted to Claude), the full report one tab over, and an answer box –
  // the player gets the answer in their launcher.
  const REPLY_IDEAS = [
    ['Mod', 'Remove {mod} from your mods (Mods → your version → trash) – it crashes this Minecraft version. Then start again.'],
    ['RAM', 'Give Minecraft a bit less RAM: Settings → Memory, about half of your PC\'s RAM, then start again.'],
    ['Driver', 'Update your graphics driver (NVIDIA / AMD / Intel website), restart the PC and try again.'],
    ['Update', 'This is fixed in the newest Slime Client – update the launcher (it asks by itself when you start it) and try again.'],
  ];
  function openCrashView(c) {
    const ov = document.createElement('div');
    ov.className = 'modal open crash-modal';
    const a = c.analysis || {};
    const firstMod = (a.suspects && a.suspects[0] && (a.suspects[0].name || a.suspects[0].file)) || 'that mod';
    ov.innerHTML = `<div class="modal-card crash-view">
      <div class="st-head"><div class="cv-title"><h3>${esc(c.name)} · ${esc(c.mc || '')}</h3><small>v${esc(c.version || '?')} · ${ago(c.at)}${a.cause ? ` · cause: ${esc(a.cause)} (${esc(a.confidence || '?')})` : ''}</small></div>
        <button class="icon-btn" data-x><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button></div>
      ${c.note ? `<p class="cv-note">“${esc(c.note)}”</p>` : ''}
      <div class="cv-bar"><div class="cv-tabs"><button class="on" data-tab="sum">Summary</button><button data-tab="full">Full report</button></div>
        <button class="btn btn-ghost" data-copy="sum" title="Paste this to Claude to find the cause">Copy summary</button><button class="btn btn-ghost" data-copy="full">Copy full report</button></div>
      <pre class="cv-pre"></pre>
      <div class="cv-reply">
        <div class="cv-reply-head"><b>Answer ${esc(c.name)}</b><span class="cv-reply-state"></span></div>
        <div class="cv-ideas">${REPLY_IDEAS.map(([k], i) => `<button data-idea="${i}">${esc(k)}</button>`).join('')}</div>
        <textarea class="input" maxlength="1500" spellcheck="false" placeholder="Suggest a fix – ${esc(c.name)} sees it in the launcher."></textarea>
        <div class="cv-reply-foot"><small class="cv-left"></small><button class="btn btn-ghost hidden" data-unsend>Take back</button><button class="btn btn-accent" data-send><span>Send answer</span><i class="spinner"></i></button></div>
      </div></div>`;
    document.body.append(ov);
    const pre = $('.cv-pre', ov), ta = $('textarea', ov);
    const show = (tab) => { pre.textContent = tab === 'full' ? c.text : (c.digest || c.text); pre.scrollTop = 0; $$('.cv-tabs button', ov).forEach((x) => x.classList.toggle('on', x.dataset.tab === tab)); };
    const state = () => {
      const st = $('.cv-reply-state', ov);
      st.textContent = c.reply ? (c.replySeen ? `Read · sent ${ago(c.reply.at)}` : `Sent ${ago(c.reply.at)} · not read yet`) : '';
      st.classList.toggle('read', Boolean(c.replySeen));
      $('[data-send] span', ov).textContent = c.reply ? 'Update answer' : 'Send answer';
      $('[data-unsend]', ov).classList.toggle('hidden', !c.reply);
      $('.cv-left', ov).textContent = `${1500 - ta.value.length} left`;
    };
    if (c.reply) ta.value = c.reply.text;
    show('sum');
    state();
    ta.addEventListener('input', state);
    $$('.cv-tabs button', ov).forEach((x) => x.addEventListener('click', () => show(x.dataset.tab)));
    $$('[data-copy]', ov).forEach((x) => x.addEventListener('click', () => { navigator.clipboard.writeText(x.dataset.copy === 'full' ? c.text : (c.digest || c.text)); toast(x.dataset.copy === 'full' ? 'Full report copied.' : 'Summary copied – paste it to Claude.'); }));
    $$('[data-idea]', ov).forEach((x) => x.addEventListener('click', () => {
      const t = REPLY_IDEAS[Number(x.dataset.idea)][1].replace('{mod}', firstMod);
      ta.value = ta.value.trim() ? `${ta.value.trim()}\n${t}` : t;
      ta.focus();
      state();
    }));
    const send = async (text) => {
      const btn = $('[data-send]', ov);
      if (btn.classList.contains('loading')) return;
      btn.classList.add('loading');
      try {
        const r = await req('POST', '/api/admin/crash', { id: c.id, reply: text });
        Object.assign(c, { reply: r.reply || null, replySeen: Boolean(r.replySeen) });
        toast(text ? `Answer sent – ${c.name} sees it in the launcher.` : 'Answer taken back.', 'ok');
        state();
        renderCrashes();
      } catch (e) { toast(cleanError(e), 'error'); } finally { btn.classList.remove('loading'); }
    };
    $('[data-send]', ov).addEventListener('click', () => { const t = ta.value.trim(); if (!t) return toast('Write an answer first.', 'error'); send(t); });
    $('[data-unsend]', ov).addEventListener('click', () => { ta.value = ''; send(''); });
    $('[data-x]', ov).addEventListener('click', () => ov.remove());
    ov.addEventListener('mousedown', (e) => e.target === ov && ov.remove());
  }

  // 2.31.3 for every player: the owner answered one of your crash reports
  let crashReplyOpen = false;
  function crashReplyNotice(u) {
    const list = (u && u.crashReplies) || [];
    if (!list.length || crashReplyOpen || document.querySelector('.crash-reply-modal')) return;
    crashReplyOpen = true;
    const ov = document.createElement('div');
    ov.className = 'modal open crash-reply-modal';
    ov.innerHTML = `<div class="modal-card crash-reply-card">
      <div class="crr-icon"><svg viewBox="0 0 24 24"><path d="M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.6A8 8 0 1 1 21 12z"/><path d="M8.5 12h.01M12 12h.01M15.5 12h.01"/></svg></div>
      <h3>${list.length > 1 ? 'Answers to your crash reports' : 'An answer to your crash report'}</h3>
      <p class="hint">The Slime Client team looked at your crash and has a tip for you.</p>
      <div class="crr-list">${list.map((r) => `<div class="crr-item"><small>Your crash · Minecraft ${esc(r.mc || '?')} · ${ago(r.at)}${r.title ? ` · ${esc(r.title)}` : ''}</small><p></p></div>`).join('')}</div>
      <button class="btn btn-accent" data-ok>Got it</button></div>`;
    $$('.crr-item p', ov).forEach((p, i) => { p.textContent = list[i].reply; });
    document.body.append(ov);
    window.sfx && window.sfx.ui && window.sfx.ui('on');
    $('[data-ok]', ov).addEventListener('click', async () => {
      ov.remove();
      crashReplyOpen = false;
      try { await req('POST', '/api/crash/seen', { ids: list.map((r) => r.id) }); } catch {}
      if (state.account && state.account.user) state.account.user.crashReplies = [];
    });
  }
  R.crashReplyNotice = crashReplyNotice;
  $('#crash-refresh').addEventListener('click', renderCrashes);

  // ===================================================================== account changes
  let crashesLoaded = false;
  R.onAccount = function onAccount() {
    const u = user();
    const on = online() && u;
    const claimable = on && u.pass ? u.pass.claimable.lite + u.pass.claimable.apex : 0;
    const crates = on ? (u.crates || []).length : 0;
    $('#rewards-dot').classList.toggle('hidden', !(claimable || crates));
    $('#crates-count').textContent = crates ? crates : '';
    if (on) wishNotice(u);
    if (on && u.pass && u.pass.giftedBy && !u.pass.giftedBy.seen && !giftShown) setTimeout(() => { if (!document.querySelector('.streak-pop, #pass-show:not([hidden])')) giftNotice(user() && user().pass); }, 2500);
    renderOutfits();
    renderPerf();
    if (on && (u.owner || u.moderator) && !crashesLoaded) { crashesLoaded = true; renderCrashes(); }
    if (on && (u.crashReplies || []).length) setTimeout(() => { if (!document.querySelector('.streak-pop, #pass-show:not([hidden]), .ctour, .ctour-offer')) crashReplyNotice(user()); }, 3000);
    if (on && !partyTimer) { partyTimer = setInterval(pollParty, 7000); pollParty(); }
    if ($('#page-rewards').classList.contains('active') && rewardsTab !== 'pass') renderRewards();
  };
  // the Clips folder: app:openFolder knows 'clips' (main.js)
})();
