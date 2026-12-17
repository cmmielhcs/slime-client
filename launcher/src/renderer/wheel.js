/* Slime Client – 2.26: the Lucky Wheel. A big "free spin" card at the top of the shop; the wheel opens full screen.
   One spin a day (server: /api/wheel, /api/wheel/spin); the prizes, order and colours change every Monday.
   Uses app.js's helpers ($, state, user, pts, esc, toast, cleanError, cosmeticCanvas, giftVisual, bumpWallet) and R.req. */
(() => {
  const LIST = { cape: 'capes', shield: 'shields', wings: 'wings', bandana: 'bandanas', companion: 'companions', death: 'deaths', aura: 'auras', armor: 'armors', emote: 'emotes', tag: 'nametags' };
  const TIER = {
    common: { name: 'Common', c: '#3FBF6A', d: '#1F7A45' },
    rare: { name: 'Rare', c: '#3D8BFF', d: '#1D4FB0' },
    epic: { name: 'Epic', c: '#A64DFF', d: '#6424B0' },
    legendary: { name: 'Legendary', c: '#FF9F1A', d: '#B5620A' },
    mythic: { name: 'Mythic', c: '#FF3DB8', d: '#A8187A' },
    jackpot: { name: 'JACKPOT', c: '#FFD34D', d: '#B88A0A' },
  };
  const CRATE = { slime: 'Slime Crate', rare: 'Rare Crate', epic: 'Epic Crate', legendary: 'Legendary Crate', mythic: 'Mythic Crate', ultra: 'ULTRA Crate' };
  const CRATE_C = { slime: '#7CFF6B', rare: '#4DB8FF', epic: '#C77DFF', legendary: '#FF9F43', mythic: '#FF4DD8', ultra: '#FF3B5C' };
  const cap = (s) => s.charAt(0).toUpperCase() + s.slice(1);
  const catItem = (type, id) => (state.catalog && state.catalog[LIST[type]] || []).find((i) => i.id === id);
  const left = (ms) => {
    const m = Math.max(0, Math.ceil(ms / 60000)), d = Math.floor(m / 1440), h = Math.floor((m % 1440) / 60);
    return d ? `${d}d ${h}h` : h ? `${h}h ${m % 60}m` : `${m}m`;
  };
  const online = () => Boolean(state.account && state.account.online && !state.account.offline && user());
  let wheel = null; // the last /api/wheel answer

  // ===================================================================== sound (made on the fly, no files)
  let ac = null;
  const audio = () => { if (window.sfx && window.sfx.allowed && !window.sfx.allowed('wheel')) return null; try { ac = ac || new AudioContext(); if (ac.state === 'suspended') ac.resume(); return ac; } catch { return null; } };
  // 2.28: the Lucky Wheel volume from Settings → Sounds (with the main volume)
  const wv = () => (window.sfx && window.sfx.groupGain ? window.sfx.groupGain('wheel') : 1);
  function tick(speed) {
    const a = audio(); if (!a) return;
    const t = a.currentTime, o = a.createOscillator(), g = a.createGain();
    o.type = 'triangle';
    o.frequency.setValueAtTime(1400 + Math.min(600, speed * 0.4), t);
    o.frequency.exponentialRampToValueAtTime(500, t + 0.03);
    g.gain.setValueAtTime(Math.max(0.0002, 0.06 * wv()), t);
    g.gain.exponentialRampToValueAtTime(0.0001, t + 0.05);
    o.connect(g).connect(a.destination); o.start(t); o.stop(t + 0.06);
  }
  function chord(tier) {
    const a = audio(); if (!a) return;
    const big = { common: 0, rare: 1, epic: 2, legendary: 3, mythic: 4, jackpot: 5 }[tier] || 0;
    const notes = [523.25, 659.25, 783.99, 1046.5, 1318.5, 1568].slice(0, 3 + Math.min(3, big));
    notes.forEach((f, i) => {
      const t = a.currentTime + i * (big >= 4 ? 0.09 : 0.07), o = a.createOscillator(), g = a.createGain();
      o.type = big >= 4 ? 'sawtooth' : 'square';
      o.frequency.value = f;
      g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(Math.max(0.0002, 0.05 * wv()), t + 0.02); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.5 + big * 0.12);
      const lp = a.createBiquadFilter(); lp.type = 'lowpass'; lp.frequency.value = 2600;
      o.connect(lp).connect(g).connect(a.destination); o.start(t); o.stop(t + 0.8 + big * 0.12);
    });
  }

  // ===================================================================== what a segment shows
  function segLabel(s) {
    switch (s.kind) {
      case 'points': return `${pts(s.amount)} SP`;
      case 'coupon': return `${s.pct}% OFF`;
      case 'crate': return CRATE[s.crate] || 'Crate';
      case 'random': return `${cap(s.rarity)} item`;
      case 'item': return s.item.name;
      default: return '';
    }
  }
  function segSub(s) {
    if (s.kind === 'coupon') return 'shop coupon';
    if (s.kind === 'random') return 'random cosmetic';
    if (s.kind === 'item') return s.owned ? 'owned → SP' : `${s.tier === 'jackpot' ? 'ULTRA ' : ''}${cap(s.item.type)}`;
    if (s.kind === 'crate') return 'mystery crate';
    return 'Slimepoints';
  }
  function couponIcon(pct) {
    const el = document.createElement('div');
    el.className = 'wh-coupon';
    el.innerHTML = `<b>−${pct}%</b><small>SHOP</small>`;
    return el;
  }
  function crateEl(tier) {
    const el = document.createElement('div');
    el.className = 'wh-crate';
    el.style.setProperty('--cc', CRATE_C[tier] || '#7CFF6B');
    el.innerHTML = '<i></i><b></b>';
    return el;
  }
  function segIcon(s) {
    if (s.kind === 'points') {
      const el = document.createElement('div');
      el.className = 'wh-coins' + (s.amount >= 1000 ? ' many' : '');
      el.innerHTML = '<i class="coin"></i><i class="coin"></i><i class="coin"></i>';
      return el;
    }
    if (s.kind === 'coupon') return couponIcon(s.pct);
    if (s.kind === 'crate') return crateEl(s.crate);
    if (s.kind === 'random') {
      const el = document.createElement('div');
      el.className = `wh-mystery r-${s.rarity}`;
      el.textContent = '?';
      return el;
    }
    const it = s.item && catItem(s.item.type, s.item.id);
    if (!it) { const el = document.createElement('div'); el.className = 'wh-mystery'; el.textContent = '★'; return el; }
    const c = cosmeticCanvas(it, LIST[s.item.type]);
    c.classList.add('wh-item');
    return c;
  }

  // ===================================================================== 2.37: the 7-day row → Lucky Spin
  const LUCKY_GOLD = '#FFD34D';
  /** seven pips: the days spun in a row, the 7th is the Lucky Spin (a star) */
  function streakPips(w, u) {
    const len = (w && w.streakLen) || 7;
    const got = (w && w.streak) || (u && u.wheelStreak) || 0;
    const lucky = Boolean((w && w.lucky) || (u && u.wheelLucky));
    let h = '<span class="wk-pips">';
    for (let i = 0; i < len; i++) {
      const last = i === len - 1;
      const cls = i < got ? 'on' : lucky && last ? 'next' : '';
      h += `<i class="${cls}${last ? ' star' : ''}">${last ? '★' : ''}</i>`;
    }
    return h + '</span>';
  }
  function streakText(w, u) {
    const len = (w && w.streakLen) || 7;
    const got = (w && w.streak) || (u && u.wheelStreak) || 0;
    const lucky = Boolean((w && w.lucky) || (u && u.wheelLucky));
    if (lucky) return `<b class="wk-lucky">LUCKY SPIN ready</b> – ${len} days in a row! The rare prizes come up much more often.`;
    if (got >= len) return 'Lucky Spin done – a new row starts tomorrow.';
    const need = len - 1 - got;
    return got ? `Day <b>${got}</b> of ${len} – spin <b>${need}</b> more day${need === 1 ? '' : 's'} in a row for a <b class="wk-lucky">Lucky Spin</b>.`
      : `Spin ${len - 1} days in a row – the ${len}th spin is a <b class="wk-lucky">Lucky Spin</b> with much better odds.`;
  }

  // ===================================================================== the shop card
  function renderCard() {
    const box = $('#wheel-card');
    if (!box) return;
    const u = user();
    if (!online() || !u || u.wheelReady === undefined) { box.innerHTML = ''; box.className = ''; return; }
    const ready = u.wheelReady;
    const w = wheel;
    const jackpot = w && w.segs.find((s) => s.tier === 'jackpot');
    const lucky = ready && Boolean((w && w.lucky) || u.wheelLucky);
    const theme = lucky ? LUCKY_GOLD : (w && w.color) || '#7CFF6B';
    box.className = 'wheel-card' + (ready ? ' ready' : '') + (lucky ? ' lucky' : '');
    box.style.setProperty('--wc', theme);
    const nCoupons = (u.coupons || []).length;
    box.innerHTML = `<div class="wc-rays"></div><div class="wc-mini"><canvas width="220" height="220"></canvas><i class="wc-pin"></i></div>
      <div class="wc-copy"><span class="wc-kicker">${lucky ? '★ LUCKY SPIN ★' : `LUCKY WHEEL${w ? ` · ${esc(w.name.toUpperCase())}` : ''}`}</span>
        <h3>${lucky ? 'LUCKY SPIN <em>READY</em>' : ready ? 'FREE SPIN <em>AVAILABLE</em>' : 'Spin again tomorrow'}</h3>
        <div class="wk-row">${streakPips(w, u)}<span class="wk-text">${streakText(w, u)}</span></div>
        <p>${ready ? 'One free spin every day – Slimepoints, shop coupons, crates and rare cosmetics.' : `Next free spin in <b class="wc-next">${left((u.wheelNextAt || nextUtcDay()) - Date.now())}</b>.`}
        ${jackpot ? `<br><span class="wc-jp">This week's jackpot: <b>${esc(jackpot.item ? jackpot.item.name : `${pts(jackpot.amount)} SP`)}</b></span>` : ''}</p></div>
      <div class="wc-side">${nCoupons ? `<span class="wc-coupons" title="Use them in the buy window">🎟 ${nCoupons} coupon${nCoupons > 1 ? 's' : ''}</span>` : ''}
        <button class="btn ${ready ? 'wc-spin' : 'btn-ghost'}">${lucky ? 'LUCKY SPIN' : ready ? 'SPIN NOW' : 'View wheel'}</button></div>`;
    box.querySelector('button').addEventListener('click', open);
    box.querySelector('.wc-mini').addEventListener('click', open);
    miniWheel(box.querySelector('canvas'), w, ready, lucky);
  }
  const nextUtcDay = () => { const d = new Date(); return Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate()) + 86400000; };

  /** The little wheel on the card, turning slowly (faster while a spin is waiting). */
  let miniRaf = 0;
  function miniWheel(cv, w, ready, lucky) {
    cancelAnimationFrame(miniRaf);
    const g = cv.getContext('2d');
    const segs = w ? w.segs : Array.from({ length: 12 }, (_, i) => ({ tier: ['common', 'rare', 'epic', 'common', 'legendary', 'rare', 'common', 'mythic', 'epic', 'rare', 'common', 'jackpot'][i] }));
    const n = segs.length, R = 100;
    let a = 0, last = performance.now();
    const frame = (now) => {
      if (!cv.isConnected) return;
      a += ((now - last) / 1000) * (ready ? 0.9 : 0.15);
      last = now;
      g.clearRect(0, 0, 220, 220);
      g.save(); g.translate(110, 110); g.rotate(a);
      for (let i = 0; i < n; i++) {
        const t = TIER[segs[i].tier] || TIER.common;
        const a0 = (i / n) * Math.PI * 2 - Math.PI / 2, a1 = ((i + 1) / n) * Math.PI * 2 - Math.PI / 2;
        const gr = g.createRadialGradient(0, 0, 10, 0, 0, R);
        gr.addColorStop(0, t.d); gr.addColorStop(1, i % 2 ? t.c : mix(t.c, '#ffffff', 0.12));
        g.fillStyle = gr;
        g.beginPath(); g.moveTo(0, 0); g.arc(0, 0, R, a0, a1); g.closePath(); g.fill();
        g.strokeStyle = 'rgba(0,0,0,.35)'; g.lineWidth = 1.5; g.stroke();
      }
      g.restore();
      g.lineWidth = 7; g.strokeStyle = '#151a17'; g.beginPath(); g.arc(110, 110, R + 3, 0, Math.PI * 2); g.stroke();
      if (lucky) { g.lineWidth = 3; g.strokeStyle = `hsl(${(now / 8) % 360} 100% 65%)`; g.beginPath(); g.arc(110, 110, R + 7, 0, Math.PI * 2); g.stroke(); }
      for (let i = 0; i < 16; i++) {
        const b = (i / 16) * Math.PI * 2, on = ready ? Math.floor(now / 160 + i) % 2 : i % 4 === 0;
        g.fillStyle = on ? (lucky ? `hsl(${(i * 22 + now / 6) % 360} 100% 75%)` : '#FFF6C2') : '#5a5030';
        g.beginPath(); g.arc(110 + Math.cos(b) * (R + 3), 110 + Math.sin(b) * (R + 3), 2.6, 0, Math.PI * 2); g.fill();
      }
      g.fillStyle = '#151a17'; g.beginPath(); g.arc(110, 110, 20, 0, Math.PI * 2); g.fill();
      g.fillStyle = (w && w.color) || '#7CFF6B'; g.beginPath(); g.arc(110, 110, 13, 0, Math.PI * 2); g.fill();
      miniRaf = requestAnimationFrame(frame);
    };
    miniRaf = requestAnimationFrame(frame);
  }
  function mix(a, b, k) {
    const p = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
    const [x, y] = [p(a), p(b)];
    return '#' + x.map((v, i) => Math.round(v + (y[i] - v) * k).toString(16).padStart(2, '0')).join('');
  }

  async function refresh() {
    if (!online()) { wheel = null; return renderCard(); }
    try {
      wheel = await R.req('GET', '/api/wheel');
      if (user()) user().wheelNextAt = wheel.nextAt;
    } catch { /* the card still shows from the account */ }
    renderCard();
  }

  // ===================================================================== the big wheel
  async function open() {
    if (!online()) return toast('Connect to the Slime server to spin the wheel.', 'error');
    if (!wheel) await refresh();
    if (!wheel) return toast('The Lucky Wheel is not reachable right now.', 'error');
    show(wheel, { spin: () => R.req('POST', '/api/wheel/spin') });
  }

  /** The full-screen wheel. opts.spin() returns the server answer; opts.demo plays a made-up result (screenshots, owner tools). */
  function show(w, opts) {
    const n = w.segs.length, SEG = 360 / n;
    const ov = document.createElement('div');
    // 2.37: the 7th spin in a row is a Lucky Spin – a gold and rainbow wheel, better odds
    const lucky = Boolean(w.lucky);
    ov.className = 'wheel-show' + (lucky ? ' lucky' : '');
    ov.style.setProperty('--wc', lucky ? LUCKY_GOLD : w.color || '#7CFF6B');
    ov.innerHTML = `<canvas class="ws-fx"></canvas><div class="ws-rays"></div>${lucky ? '<div class="ws-aurora"></div>' : ''}
      <div class="ws-head"><span>${lucky ? '★ LUCKY SPIN ★' : 'LUCKY WHEEL'}</span><h2>${lucky ? 'Lucky Spin' : esc(w.name)}</h2>
        <p>${lucky ? `${w.streakLen || 7} days in a row – the rare prizes come up much more often this spin` : `New prizes in <b>${left(w.endsAt - Date.now())}</b> · one free spin a day`}</p>
        <div class="wk-row ws-streak">${streakPips(w, null)}<span class="wk-text">${streakText(w, null)}</span></div></div>
      <div class="ws-stage">
        <div class="ws-wheel">${lucky ? '<div class="ws-halo"></div>' : ''}<div class="ws-glow"></div><div class="ws-rot"><canvas class="ws-cv"></canvas><div class="ws-icons"></div></div>
          <div class="ws-bulbs"></div><div class="ws-pointer"><i></i></div>
          <button class="ws-hub"><b>${lucky ? 'LUCKY' : 'SPIN'}</b><small></small></button></div>
        <div class="ws-odds"><h4>${lucky ? 'Lucky Spin odds' : "This week's prizes"}</h4><div class="ws-list"></div><p class="ws-fine">Every spin is rolled by the server. Owned items turn into Slimepoints.</p></div>
      </div>
      <button class="icon-btn ws-x" title="Close"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button>`;
    document.body.append(ov);
    requestAnimationFrame(() => ov.classList.add('open'));

    const SIZE = Math.min(560, Math.round(Math.min(innerHeight - 190, innerWidth * 0.5)));
    const wheelEl = $('.ws-wheel', ov), rot = $('.ws-rot', ov), cv = $('.ws-cv', ov), icons = $('.ws-icons', ov);
    wheelEl.style.setProperty('--ws', SIZE + 'px');
    const dpr = devicePixelRatio || 1;
    cv.width = cv.height = SIZE * dpr;
    const R0 = SIZE / 2;

    // segments: drawn once (again when the winner lights up)
    function drawSegs(win = -1, glow = 0) {
      const g = cv.getContext('2d');
      g.setTransform(dpr, 0, 0, dpr, 0, 0);
      g.clearRect(0, 0, SIZE, SIZE);
      g.save(); g.translate(R0, R0);
      for (let i = 0; i < n; i++) {
        const s = w.segs[i], t = TIER[s.tier] || TIER.common;
        const a0 = ((i * SEG - 90) * Math.PI) / 180, a1 = (((i + 1) * SEG - 90) * Math.PI) / 180;
        const gr = g.createRadialGradient(0, 0, R0 * 0.12, 0, 0, R0);
        if (s.tier === 'jackpot') {
          gr.addColorStop(0, '#5a3a00'); gr.addColorStop(0.55, '#E0A817'); gr.addColorStop(0.85, '#FFE58A'); gr.addColorStop(1, '#FFF6D0');
        } else {
          gr.addColorStop(0, t.d); gr.addColorStop(0.7, i % 2 ? t.c : mix(t.c, '#ffffff', 0.1)); gr.addColorStop(1, mix(t.c, '#ffffff', 0.3));
        }
        g.fillStyle = gr;
        g.beginPath(); g.moveTo(0, 0); g.arc(0, 0, R0 - 6, a0, a1); g.closePath(); g.fill();
        // a soft shine on every other slice
        g.fillStyle = 'rgba(255,255,255,.06)';
        g.beginPath(); g.moveTo(0, 0); g.arc(0, 0, R0 - 6, a0, a0 + (a1 - a0) * 0.5); g.closePath(); g.fill();
        if (win >= 0 && i !== win) { g.fillStyle = `rgba(0,0,0,${0.62 * glow})`; g.beginPath(); g.moveTo(0, 0); g.arc(0, 0, R0 - 6, a0, a1); g.closePath(); g.fill(); }
        // dividers (golden pegs at the rim)
        g.strokeStyle = 'rgba(10,14,12,.55)'; g.lineWidth = 2.5;
        g.beginPath(); g.moveTo(0, 0); g.lineTo(Math.cos(a0) * (R0 - 6), Math.sin(a0) * (R0 - 6)); g.stroke();
        g.fillStyle = '#FFE9A8';
        g.beginPath(); g.arc(Math.cos(a0) * (R0 - 16), Math.sin(a0) * (R0 - 16), 4, 0, Math.PI * 2); g.fill();
      }
      if (win >= 0) {
        const a0 = ((win * SEG - 90) * Math.PI) / 180, a1 = (((win + 1) * SEG - 90) * Math.PI) / 180;
        g.strokeStyle = `rgba(255,255,255,${glow})`; g.lineWidth = 5; g.shadowColor = '#fff'; g.shadowBlur = 24 * glow;
        g.beginPath(); g.moveTo(0, 0); g.arc(0, 0, R0 - 8, a0, a1); g.closePath(); g.stroke();
        g.shadowBlur = 0;
      }
      if (lucky) {
        // a gold sheen over every slice and little stars, so it reads as the special wheel at once
        const sh = g.createRadialGradient(0, 0, R0 * 0.2, 0, 0, R0);
        sh.addColorStop(0, 'rgba(255,230,140,0)'); sh.addColorStop(0.75, 'rgba(255,230,140,.10)'); sh.addColorStop(1, 'rgba(255,240,180,.35)');
        g.fillStyle = sh; g.beginPath(); g.arc(0, 0, R0 - 6, 0, Math.PI * 2); g.fill();
        g.fillStyle = 'rgba(255,255,255,.85)';
        for (let i = 0; i < n; i++) {
          const a = ((i * SEG - 90 + SEG * 0.5) * Math.PI) / 180, r = R0 * 0.9;
          star(g, Math.cos(a) * r, Math.sin(a) * r, 5);
        }
      }
      // the rim
      g.lineWidth = 12; g.strokeStyle = '#12161a'; g.beginPath(); g.arc(0, 0, R0 - 6, 0, Math.PI * 2); g.stroke();
      const rim = g.createLinearGradient(-R0, -R0, R0, R0);
      if (lucky) ['#FF5A7A', '#FFD34D', '#7CFF6B', '#4DE3FF', '#B46BFF', '#FF5A7A'].forEach((c, k, a) => rim.addColorStop(k / (a.length - 1), c));
      else { rim.addColorStop(0, '#FFE58A'); rim.addColorStop(0.5, '#B8860B'); rim.addColorStop(1, '#FFE58A'); }
      g.lineWidth = lucky ? 6 : 4; g.strokeStyle = rim; g.beginPath(); g.arc(0, 0, R0 - 1, 0, Math.PI * 2); g.stroke();
      g.restore();
    }
    function star(g, x, y, r) {
      g.beginPath();
      for (let k = 0; k < 10; k++) { const a = (k * Math.PI) / 5 - Math.PI / 2, rr = k % 2 ? r * 0.45 : r; g.lineTo(x + Math.cos(a) * rr, y + Math.sin(a) * rr); }
      g.closePath(); g.fill();
    }
    drawSegs();

    // icons and labels: DOM, so animated cosmetics keep playing; they turn with the wheel
    w.segs.forEach((s, i) => {
      const el = document.createElement('div');
      el.className = `ws-seg t-${s.tier}`;
      el.style.setProperty('--a', `${(i + 0.5) * SEG}deg`);
      el.style.setProperty('--r', `${R0 * 0.62}px`);
      const ic = segIcon(s);
      ic.classList.add('ws-ic');
      el.append(ic);
      const lab = document.createElement('b');
      lab.textContent = segLabel(s);
      const sub = document.createElement('small');
      sub.textContent = segSub(s);
      el.append(lab, sub);
      if (s.tier === 'jackpot') el.insertAdjacentHTML('afterbegin', '<span class="ws-jp">JACKPOT</span>');
      icons.append(el);
    });

    // bulbs around the rim
    const bulbs = [];
    const NB = 28;
    for (let i = 0; i < NB; i++) {
      const b = document.createElement('i');
      b.style.setProperty('--b', `${(i / NB) * 360}deg`);
      $('.ws-bulbs', ov).append(b);
      bulbs.push(b);
    }

    // the prize list
    const list = $('.ws-list', ov);
    const order = ['jackpot', 'mythic', 'legendary', 'epic', 'rare', 'common'];
    for (const s of [...w.segs].sort((a, b) => order.indexOf(a.tier) - order.indexOf(b.tier) || a.odds - b.odds)) {
      const row = document.createElement('div');
      row.className = `ws-row t-${s.tier}`;
      row.style.setProperty('--tc', (TIER[s.tier] || TIER.common).c);
      const ic = segIcon(s); ic.classList.add('ws-ric');
      row.append(ic);
      const boost = lucky && s.base !== undefined && s.base !== s.odds;
      const oddsHtml = boost ? `<span class="${s.odds > s.base ? 'up' : 'down'}"><s>${s.base}%</s>${s.odds}%</span>` : `<span>${s.odds}%</span>`;
      row.insertAdjacentHTML('beforeend', `<div><b>${esc(segLabel(s))}</b><small>${esc(TIER[s.tier].name)} · ${esc(segSub(s))}</small></div>${oddsHtml}`);
      list.append(row);
    }

    // ---- motion
    const hub = $('.ws-hub', ov), pointer = $('.ws-pointer', ov);
    const fx = $('.ws-fx', ov), fg = fx.getContext('2d');
    const fit = () => { fx.width = innerWidth * dpr; fx.height = innerHeight * dpr; };
    fit();
    let angle = Math.random() * 360, vel = 8, phase = 'idle', flap = 0, lastSeg = -1, alive = true, raf = 0, won = -1, wonAt = 0, wonTier = '';
    let ease = null;
    const parts = [];
    const segUnder = (a) => { const k = ((-a % 360) + 360) % 360; return Math.floor(k / SEG) % n; };
    const ready = Boolean(user() && user().wheelReady) || opts.demo;
    hub.classList.toggle('off', !ready);
    $('small', hub).textContent = ready ? (lucky ? 'spin' : 'free') : left(((user() && user().wheelNextAt) || nextUtcDay()) - Date.now());
    if (!ready) $('b', hub).textContent = 'TOMORROW';

    function pop(x, y, count, color, power, opt = {}) {
      for (let i = 0; i < count; i++) {
        const a = opt.up ? -Math.PI / 2 + (Math.random() - 0.5) * 2.2 : Math.random() * Math.PI * 2, v = power * (0.35 + Math.random() * 0.65);
        parts.push({ x, y, vx: Math.cos(a) * v, vy: Math.sin(a) * v, life: 900 + Math.random() * 900, max: 1800, s: 2 + Math.random() * 4,
          c: Math.random() < 0.3 ? '#ffffff' : color, kind: opt.confetti && Math.random() < 0.7 ? 'paper' : 'spark', r: Math.random() * 6, vr: (Math.random() - 0.5) * 0.4 });
      }
    }
    let lastT = performance.now();
    function frame(now) {
      if (!alive) return;
      const dt = Math.min(50, now - lastT) / 1000;
      lastT = now;
      if (phase === 'idle') angle += vel * dt;
      else if (phase === 'wind') { angle -= 40 * dt; }
      else if (phase === 'rush') { vel = Math.min(1100, vel + 1600 * dt); angle += vel * dt; }
      else if (phase === 'ease') {
        const k = Math.min(1, (now - ease.t0) / ease.T);
        const p = 1 - Math.pow(1 - k, ease.pow);
        const prev = angle;
        angle = ease.a0 + ease.D * p;
        vel = (angle - prev) / Math.max(dt, 0.001);
        if (k >= 1) { phase = 'settle'; ease.st = now; }
      } else if (phase === 'settle') {
        // the flapper pushes it back a hair, like a real wheel
        const k = Math.min(1, (now - ease.st) / 320);
        angle = ease.a0 + ease.D - Math.sin(k * Math.PI) * 1.2;
        vel = 0;
        if (k >= 1) { phase = 'done'; land(); }
      }
      rot.style.transform = `rotate(${angle}deg)`;
      // the pointer flicks on every peg
      const sg = segUnder(angle - SEG * 0.0001);
      if (sg !== lastSeg) {
        if (lastSeg >= 0 && phase !== 'idle') { tick(Math.abs(vel)); flap = Math.min(28, 8 + Math.abs(vel) / 40); }
        lastSeg = sg;
      }
      flap *= Math.pow(0.0005, dt);
      pointer.style.transform = `translateX(-50%) rotate(${-flap}deg)`;
      // bulbs: slow alternate when idle, a chase while spinning, blinking in the tier colour after a win
      const spinning = phase === 'rush' || phase === 'ease';
      bulbs.forEach((b, i) => {
        let on;
        if (won >= 0) on = Math.floor((now - wonAt) / 140) % 2 === (i % 2);
        else if (spinning) on = (i + Math.floor(now / Math.max(30, 140 - Math.abs(vel) / 9))) % 4 === 0;
        else on = Math.floor(now / 600 + i) % 2 === 0;
        b.classList.toggle('on', on);
        if (lucky) b.style.setProperty('--bc', `hsl(${(i * (360 / NB) + now / 7) % 360} 100% 70%)`);
      });
      if (lucky && won < 0 && Math.random() < 0.25) {
        // gold sparkles drifting up around the wheel
        const r = wheelEl.getBoundingClientRect(), a = Math.random() * Math.PI * 2;
        pop(r.left + r.width / 2 + Math.cos(a) * r.width * 0.52, r.top + r.height / 2 + Math.sin(a) * r.height * 0.52, 1, Math.random() < 0.5 ? LUCKY_GOLD : '#ffffff', 1.2, { up: true });
      }
      // particles
      fg.setTransform(dpr, 0, 0, dpr, 0, 0);
      fg.clearRect(0, 0, innerWidth, innerHeight);
      for (const p of parts) {
        p.vy += p.kind === 'paper' ? 0.08 : 0.12; p.vx *= p.kind === 'paper' ? 0.985 : 0.99; p.x += p.vx; p.y += p.vy; p.r += p.vr; p.life -= dt * 1000;
        if (p.life <= 0) continue;
        fg.globalAlpha = Math.min(1, p.life / 600);
        fg.fillStyle = p.c;
        if (p.kind === 'paper') { fg.save(); fg.translate(p.x, p.y); fg.rotate(p.r); fg.fillRect(-p.s, -p.s / 2.5, p.s * 2, p.s / 1.25); fg.restore(); }
        else { fg.beginPath(); fg.arc(p.x, p.y, p.s / 2, 0, Math.PI * 2); fg.fill(); }
      }
      fg.globalAlpha = 1;
      for (let i = parts.length - 1; i >= 0; i--) if (parts[i].life <= 0) parts.splice(i, 1);
      if (won >= 0) {
        const k = Math.min(1, (now - wonAt) / 500);
        drawSegs(won, k);
        if ((wonTier === 'jackpot' || wonTier === 'mythic') && Math.random() < 0.35) {
          pop(Math.random() * innerWidth, -10, 2, Math.random() < 0.5 ? TIER[wonTier].c : '#ffffff', 3, { confetti: true });
        }
      }
      raf = requestAnimationFrame(frame);
    }
    raf = requestAnimationFrame(frame);

    let result = null;
    async function spin() {
      if (phase !== 'idle' || !ready) return;
      audio();
      phase = 'wind';
      hub.classList.add('busy');
      ov.classList.add('spinning');
      const req = (opts.demo ? sleep(300).then(() => opts.demo) : opts.spin()).then((r) => ({ r }), (e) => ({ e }));
      await sleep(260);
      phase = 'rush';
      vel = 200;
      const [res] = await Promise.all([req, sleep(900)]);
      if (res.e) {
        toast(cleanError(res.e), 'error');
        phase = 'idle'; vel = 8; hub.classList.remove('busy'); ov.classList.remove('spinning');
        return;
      }
      result = res.r;
      // where it has to stop: the middle-ish of the winning slice, at least 5 more turns
      const i = result.index;
      const inSlice = (Math.random() - 0.5) * SEG * 0.7;
      const target = -((i + 0.5) * SEG + inSlice);
      let D = target - angle;
      D = ((D % 360) + 360) % 360 + 360 * 5;
      const pow = 3.4;
      ease = { a0: angle, D, pow, t0: performance.now(), T: Math.max(4800, Math.min(8000, (D * pow * 1000) / Math.max(400, vel))) };
      phase = 'ease';
    }
    function land() {
      won = result.index;
      wonAt = performance.now();
      wonTier = result.tier;
      const t = TIER[wonTier] || TIER.common;
      ov.classList.add('won', `w-${wonTier}`);
      ov.style.setProperty('--tc', t.c);
      chord(wonTier);
      const r = wheelEl.getBoundingClientRect();
      const big = { common: 30, rare: 45, epic: 60, legendary: 90, mythic: 130, jackpot: 200 }[wonTier] || 40;
      pop(r.left + r.width / 2, r.top + 30, big, t.c, 7 + big / 25, { up: true });
      if (wonTier === 'jackpot' || wonTier === 'mythic' || wonTier === 'legendary') {
        ov.classList.remove('quake'); void ov.offsetWidth; ov.classList.add('quake');
        pop(r.left + r.width / 2, r.top + r.height / 2, big, '#ffffff', 12, {});
      }
      setTimeout(() => { if (alive) reveal(result, w); }, wonTier === 'jackpot' ? 1900 : 1300);
    }
    function close() {
      if (phase === 'rush' || phase === 'ease' || phase === 'settle' || phase === 'wind') return; // let it finish
      alive = false;
      cancelAnimationFrame(raf);
      removeEventListener('keydown', onKey, true);
      removeEventListener('resize', fit);
      ov.classList.add('out');
      setTimeout(() => ov.remove(), 400);
      refresh();
    }
    function reveal(res, w) {
      const r = res.reward || {};
      const s = w.segs[res.index] || {};
      const from = res.lucky ? 'from your Lucky Spin' : `from the Lucky Wheel`;
      const done = () => { close(); if (typeof renderShop === 'function') renderShop(); };
      const tierFor = (t) => ({ common: 'daily', rare: 'rare', epic: 'epic', legendary: 'legendary', mythic: 'mythic', jackpot: 'ultra' }[t] || 'rare');
      if (r.item && !r.duplicate) {
        const it = catItem(r.item.type, r.item.id);
        const list = LIST[r.item.type];
        celebrate({ tier: res.tier === 'jackpot' ? 'ultra' : r.item.rarity, item: it ? giftVisual(list, it) : null, accent: it && it.accent,
          rarity: `${res.tier === 'jackpot' ? 'JACKPOT' : r.item.rarity} · ${from}`, title: `${r.item.name} ${TYPE_LABEL[list] || ''}`.trim(),
          sub: 'It’s in your wardrobe now.', onClose: done });
      } else if (r.coupon) {
        celebrate({ tier: tierFor(res.tier), item: couponIcon(r.coupon.pct), rarity: `Shop coupon · ${from}`, title: `${r.coupon.pct}% off`,
          sub: 'Use it on any item or bundle in the shop within 7 days – it’s picked for you in the buy window.', onClose: done });
      } else if (r.crate) {
        const el = crateEl(r.crate); el.classList.add('big');
        celebrate({ tier: tierFor(res.tier), item: el, rarity: from, title: CRATE[r.crate], sub: 'It’s waiting in Rewards → Crates. Open it whenever you want.', onClose: done });
      } else {
        const coin = document.createElement('div');
        coin.className = 'cel-coins';
        coin.innerHTML = '<i class="coin"></i>';
        celebrate({ tier: tierFor(res.tier), item: coin, rarity: from, title: `+${pts(r.points)} Slimepoints`,
          sub: r.duplicate ? `You already own ${r.item ? r.item.name : 'all of those'} – so it’s Slimepoints instead.` : '', amount: r.points, onClose: done });
      }
      if (typeof bumpWallet === 'function') bumpWallet();
    }
    const onKey = (e) => {
      if (e.key === 'Escape') { e.preventDefault(); e.stopPropagation(); close(); }
      else if ([' ', 'Enter'].includes(e.key)) { e.preventDefault(); e.stopPropagation(); spin(); }
    };
    addEventListener('keydown', onKey, true);
    addEventListener('resize', fit);
    hub.addEventListener('click', spin);
    $('.ws-x', ov).addEventListener('click', close);
    ov.addEventListener('mousedown', (e) => { if (e.target === ov) close(); });
    return { spin, close };
  }

  // ===================================================================== hooks
  // the card sits above the shop; it is redrawn with the shop and whenever the account changes
  const origShop = window.renderShop;
  if (typeof origShop === 'function') {
    window.renderShop = function renderShopWithWheel(...a) { const r = origShop.apply(this, a); renderCard(); return r; };
  }
  let lastKey = '';
  setInterval(() => {
    const u = user();
    const key = u ? `${u.uuid}:${u.wheelReady}:${u.wheelLucky}:${(u.coupons || []).length}:${Math.floor(Date.now() / 60000)}` : '';
    if (key === lastKey) return;
    const fresh = !lastKey || !lastKey.startsWith(u ? u.uuid : '#');
    lastKey = key;
    if (fresh || (wheel && Date.now() > wheel.endsAt)) refresh(); else renderCard();
  }, 2000);

  window.WheelUI = { open, refresh, show, renderCard, sample: () => chord('epic') }; // sample: Settings → Sounds
})();
