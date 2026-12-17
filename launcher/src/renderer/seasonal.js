/* Slime Client – 2.26: the seasonal launcher. Settings → Colors → "Seasonal launcher" (on by default).
   While it is on, the launcher dresses up by itself on Christmas, Halloween, Easter, Oktoberfest and New Year (colours,
   falling snow / bats / petals / fireworks, decorations and a greeting) and is the normal launcher the rest of the year.
   Every date is worked out from the calendar (Easter and Oktoberfest move), so nothing has to be done by hand.
   The holiday's colours replace your own colours only while it lasts; Settings shows them again afterwards. */
(() => {
  const DAY = 86400000;
  const at = (y, m, d) => new Date(y, m, d).getTime(); // local midnight

  /** Easter Sunday (Gregorian, anonymous algorithm) – month 0-based. */
  function easter(y) {
    const a = y % 19, b = Math.floor(y / 100), c = y % 100, d = Math.floor(b / 4), e = b % 4, f = Math.floor((b + 8) / 25), g = Math.floor((b - f + 1) / 3);
    const h = (19 * a + b - d - g + 15) % 30, i = Math.floor(c / 4), k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7, m = Math.floor((a + 11 * h + 22 * l) / 451);
    const month = Math.floor((h + l - 7 * m + 114) / 31), day = ((h + l - 7 * m + 114) % 31) + 1;
    return at(y, month - 1, day);
  }
  /** Oktoberfest: ends on the first Sunday of October (or on 3 October when that is later) and starts 15 days before that Sunday. */
  function oktoberfest(y) {
    let sun = at(y, 9, 1);
    while (new Date(sun).getDay() !== 0) sun += DAY;
    const end = Math.max(sun, at(y, 9, 3));
    return [sun - 15 * DAY, end + DAY];
  }

  // the looks: colours (accent, background, text), a second and third colour for the decorations, the greeting
  const LOOKS = {
    christmas: { name: 'Christmas', greet: 'Merry Christmas', accent: '#FF4A5A', bg: '#050B08', text: '#F4F7F2', c2: '#33D17A', c3: '#FFD34D', alt: '#33D17A', fx: 'snow', icon: '🎄' },
    halloween: { name: 'Halloween', greet: 'Happy Halloween', accent: '#FF7A1A', bg: '#0A0610', text: '#F7EFE6', c2: '#9B5CFF', c3: '#B6FF3A', alt: '#9B5CFF', fx: 'spooky', icon: '🎃' },
    easter: { name: 'Easter', greet: 'Happy Easter', accent: '#FF9ED2', bg: '#0A0A10', text: '#F8F3FA', c2: '#8FE3FF', c3: '#FFEB80', alt: '#8FE3FF', fx: 'petals', icon: '🐣' },
    oktoberfest: { name: 'Oktoberfest', greet: "O'zapft is! – Oktoberfest", accent: '#3D9BFF', bg: '#050A12', text: '#F2F6FB', c2: '#FFFFFF', c3: '#D9A05B', alt: '#BFE0FF', fx: 'bavaria', icon: '🥨' },
    newyear: { name: 'New Year', greet: 'Happy New Year', accent: '#FFD34D', bg: '#0A0805', text: '#FBF6EA', c2: '#FFFFFF', c3: '#FF9F1A', alt: '#FF9F1A', fx: 'fireworks', icon: '🎆' },
  };
  // a New Year can have its own colours: 2027 is purple
  const NEW_YEAR_COLOURS = { 2027: { accent: '#B455FF', bg: '#08050E', text: '#F5EEFF', c2: '#E3B8FF', c3: '#FFD34D', alt: '#FFD34D' } };

  /** The holiday on `t` (or null): { id, year, ...look }. */
  function seasonAt(t = Date.now()) {
    const d = new Date(t), y = d.getFullYear();
    const look = (id, extra = {}) => ({ id, year: y, ...LOOKS[id], ...extra });
    // New Year: 31 Dec – 2 Jan (the year that is starting)
    if ((d.getMonth() === 11 && d.getDate() === 31) || (d.getMonth() === 0 && d.getDate() <= 2)) {
      const ny = d.getMonth() === 11 ? y + 1 : y;
      return look('newyear', { year: ny, greet: `Happy New Year ${ny}`, ...(NEW_YEAR_COLOURS[ny] || {}) });
    }
    if (t >= at(y, 11, 1) && t < at(y, 11, 31)) return look('christmas');
    if (t >= at(y, 9, 20) && t < at(y, 10, 3)) return look('halloween');
    const e = easter(y);
    if (t >= e - 7 * DAY && t < e + 2 * DAY) return look('easter');
    const [os, oe] = oktoberfest(y);
    if (t >= os && t < oe) return look('oktoberfest');
    return null;
  }

  // ===================================================================== state
  let current = null; // the look shown now
  let forced = null; // dev / owner preview: a holiday id
  const enabled = () => !state.settings || state.settings.seasonal !== false;
  function wanted() {
    if (forced) return forced === 'off' ? null : { ...(seasonAt(previewDate(forced)) || {}), id: forced, ...(forced === 'newyear' ? newYearLook(forced) : {}) };
    return enabled() ? seasonAt() : null;
  }
  const previewDate = (id) => {
    const y = new Date().getFullYear();
    return { christmas: at(y, 11, 20), halloween: at(y, 9, 31), easter: easter(y), oktoberfest: oktoberfest(y)[0] + DAY, newyear: at(y, 11, 31) + 20 * 3600000 }[id] || Date.now();
  };
  const newYearLook = () => seasonAt(previewDate('newyear')) || {};

  // ===================================================================== colours
  // the holiday's colours go through the launcher's own applyTheme, so every page follows them
  const origApply = window.applyTheme;
  window.applyTheme = function seasonalTheme(theme) {
    const s = current;
    const r = origApply(s ? { accent: s.accent, bg: s.bg, text: s.text } : theme);
    // the partner colour (Play button, gradients) is the holiday's own second colour
    if (s) document.documentElement.style.setProperty('--accent-alt-rgb', [1, 3, 5].map((i) => parseInt(s.alt.slice(i, i + 2), 16)).join(', '));
    return r;
  };

  // ===================================================================== decorations
  let layer = null, cv = null, g = null, raf = 0, parts = [], rockets = [], last = 0, greetTimer = 0;
  const rnd = (a, b) => a + Math.random() * (b - a);
  function build(s) {
    teardown();
    document.documentElement.dataset.season = s.id;
    const r = document.documentElement.style;
    r.setProperty('--s1', s.accent); r.setProperty('--s2', s.c2); r.setProperty('--s3', s.c3);
    layer = document.createElement('div');
    layer.className = `season-layer s-${s.id}`;
    layer.innerHTML = `<canvas class="season-cv"></canvas>${decor(s)}`;
    document.body.append(layer);
    const pill = document.createElement('div');
    pill.className = 'season-pill';
    pill.innerHTML = `<span>${s.icon}</span><b></b>`;
    document.body.append(pill);
    const greet = () => { $('b', pill).textContent = greeting(s); };
    greet();
    greetTimer = setInterval(greet, 1000);
    cv = $('.season-cv', layer);
    g = cv.getContext('2d');
    fit();
    addEventListener('resize', fit);
    parts = []; rockets = [];
    last = performance.now();
    raf = requestAnimationFrame(frame);
  }
  function teardown() {
    cancelAnimationFrame(raf); clearTimeout(raf);
    clearInterval(greetTimer);
    removeEventListener('resize', fit);
    document.querySelectorAll('.season-layer, .season-pill').forEach((e) => e.remove());
    delete document.documentElement.dataset.season;
    layer = cv = g = null;
  }
  function fit() { if (!cv) return; const d = devicePixelRatio || 1; cv.width = innerWidth * d; cv.height = innerHeight * d; }
  /** The greeting; on New Year's Eve a countdown to midnight. */
  function greeting(s) {
    if (s.id !== 'newyear') return s.greet;
    const now = new Date();
    if (now.getMonth() === 11 && now.getDate() === 31 && !forced) {
      const ms = new Date(now.getFullYear() + 1, 0, 1).getTime() - now.getTime();
      const h = Math.floor(ms / 3600000), m = Math.floor((ms % 3600000) / 60000), sec = Math.floor((ms % 60000) / 1000);
      if (ms < 1500 && !greeting.boom) { greeting.boom = true; bigShow(); }
      return `${s.year} in ${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
    }
    return s.greet;
  }

  /** The static decorations of each holiday (SVG / DOM; they only look, they never take clicks). */
  function decor(s) {
    if (s.id === 'christmas') {
      // a string of lights along the top
      const n = 26;
      let bulbs = '';
      for (let i = 0; i < n; i++) {
        const x = (i + 0.5) * (100 / n), y = 10 + Math.sin((i / n) * Math.PI * 8) * 5 + 5;
        bulbs += `<i class="bulb b${i % 4}" style="left:${x}%;top:${y + 26}px;animation-delay:${(i % 4) * 0.35}s"></i>`;
      }
      return `<svg class="sl-wire" viewBox="0 0 1000 40" preserveAspectRatio="none"><path d="${wave(1000, 4, 15, 10)}" /></svg>${bulbs}
        <div class="sl-snowbank"></div><div class="sl-tree">${tree()}</div>`;
    }
    if (s.id === 'halloween') {
      return `<svg class="sl-web" viewBox="0 0 200 200">${web()}</svg><div class="sl-spider"><i></i><svg viewBox="0 0 40 30">${spider()}</svg></div>
        <div class="sl-fog"></div><div class="sl-pumpkins">${pumpkin(70, 0)}${pumpkin(46, 1)}</div>`;
    }
    if (s.id === 'easter') {
      return `<div class="sl-bunting">${flags(22, ['#FF9ED2', '#8FE3FF', '#FFEB80', '#B8F5A0', '#D7B8FF'])}</div><div class="sl-grass"></div>
        <div class="sl-eggs">${egg('#FF9ED2', '#FFF', 0)}${egg('#8FE3FF', '#FFEB80', 1)}${egg('#FFEB80', '#FF9ED2', 2)}${egg('#B8F5A0', '#D7B8FF', 3)}</div>`;
    }
    if (s.id === 'oktoberfest') {
      return `<div class="sl-bunting rauten">${flags(24, ['#3D9BFF', '#FFFFFF'])}</div><div class="sl-pretzel">${pretzel()}</div>`;
    }
    if (s.id === 'newyear') return `<div class="sl-year">${s.year}</div><div class="sl-glowline"></div>`;
    return '';
  }
  function wave(w, k, base, amp) {
    let d = `M0 ${base}`;
    for (let x = 0; x <= w; x += 10) d += ` L${x} ${(base + Math.sin((x / w) * Math.PI * 2 * k) * amp).toFixed(1)}`;
    return d;
  }
  const flags = (n, cols) => Array.from({ length: n }, (_, i) => `<i style="--fc:${cols[i % cols.length]};animation-delay:${(i % 5) * 0.2}s"></i>`).join('');
  const egg = (a, b, i) => `<svg class="egg e${i}" viewBox="0 0 40 50"><defs><clipPath id="eg${i}"><path d="M20 2C9 2 2 20 2 31a18 18 0 0 0 36 0C38 20 31 2 20 2z"/></clipPath></defs>
    <path d="M20 2C9 2 2 20 2 31a18 18 0 0 0 36 0C38 20 31 2 20 2z" fill="${a}"/><g clip-path="url(#eg${i})"><path d="M0 26l8-5 8 5 8-5 8 5 8-5v6l-8 5-8-5-8 5-8-5-8 5z" fill="${b}" opacity=".9"/>
    <circle cx="12" cy="40" r="3" fill="${b}"/><circle cx="26" cy="42" r="2.5" fill="${b}"/><circle cx="20" cy="13" r="2" fill="${b}"/></g>
    <ellipse cx="13" cy="16" rx="3" ry="6" fill="#fff" opacity=".35"/></svg>`;
  const pumpkin = (s, i) => `<svg class="pumpkin p${i}" width="${s}" height="${s}" viewBox="0 0 60 60"><path d="M30 12c-2-6 1-10 6-11-4 3-4 7-3 11z" fill="#4a8a2a"/>
    <ellipse cx="18" cy="35" rx="14" ry="20" fill="#E8650F"/><ellipse cx="42" cy="35" rx="14" ry="20" fill="#E8650F"/><ellipse cx="30" cy="35" rx="15" ry="22" fill="#FF7A1A"/>
    <path d="M19 30l6-5 2 7zM41 30l-6-5-2 7zM17 42q13 10 26 0l-4 2-3-3-3 4-3-4-3 4-3-3-4 2z" fill="#FFE27A" class="glow"/></svg>`;
  const pretzel = () => `<svg viewBox="0 0 80 64" width="84"><path d="M40 52C22 62 6 52 8 34 10 16 30 10 40 26 50 10 70 16 72 34 74 52 58 62 40 52z M40 26C34 38 26 46 16 50 M40 26C46 38 54 46 64 50"
    fill="none" stroke="#C98A45" stroke-width="9" stroke-linecap="round"/><path d="M40 52C22 62 6 52 8 34 10 16 30 10 40 26 50 10 70 16 72 34 74 52 58 62 40 52z" fill="none" stroke="#E8B676" stroke-width="3" opacity=".55" stroke-linecap="round"/>
    <g fill="#fff"><circle cx="18" cy="30" r="1.6"/><circle cx="26" cy="22" r="1.4"/><circle cx="56" cy="22" r="1.5"/><circle cx="64" cy="32" r="1.6"/><circle cx="40" cy="55" r="1.4"/><circle cx="14" cy="42" r="1.4"/><circle cx="68" cy="44" r="1.5"/></g></svg>`;
  function web() {
    let p = '';
    const cx = 200, cy = 0;
    for (let k = 0; k < 7; k++) { const a = Math.PI / 2 + (k / 6) * (Math.PI / 2); p += `<line x1="${cx}" y1="${cy}" x2="${cx + Math.cos(a) * 200}" y2="${cy + Math.sin(a) * 200}"/>`; }
    for (let r = 30; r <= 190; r += 32) {
      let d = '';
      for (let k = 0; k < 7; k++) { const a = Math.PI / 2 + (k / 6) * (Math.PI / 2), x = cx + Math.cos(a) * r, y = cy + Math.sin(a) * r; d += k ? ` Q${cx + Math.cos(a - Math.PI / 24) * (r - 9)} ${cy + Math.sin(a - Math.PI / 24) * (r - 9)} ${x} ${y}` : `M${x} ${y}`; }
      p += `<path d="${d}"/>`;
    }
    return p;
  }
  const spider = () => `<ellipse cx="20" cy="16" rx="7" ry="8" fill="#111"/><circle cx="20" cy="7" r="5" fill="#111"/><circle cx="18" cy="6" r="1.2" fill="#FF3B3B"/><circle cx="22" cy="6" r="1.2" fill="#FF3B3B"/>
    <g stroke="#111" stroke-width="1.6" fill="none"><path d="M14 12L4 6M14 15L2 15M14 18L3 25M26 12L36 6M26 15L38 15M26 18L37 25"/></g>`;
  const tree = () => `<svg viewBox="0 0 80 110" width="70"><path d="M40 4l14 24h-7l13 22h-8l15 26H13l15-26h-8l13-22h-7z" fill="#1F8A4C"/><path d="M40 4l14 24h-7l13 22h-8l15 26H40z" fill="#16703D"/>
    <rect x="34" y="76" width="12" height="14" fill="#7A4A22"/><path d="M40 0l3 6 6 1-5 4 2 6-6-3-6 3 2-6-5-4 6-1z" fill="#FFD34D" class="star"/>
    <g class="orn"><circle cx="34" cy="34" r="3" fill="#FF4A5A"/><circle cx="48" cy="46" r="3" fill="#FFD34D"/><circle cx="30" cy="58" r="3" fill="#4DB8FF"/><circle cx="52" cy="64" r="3" fill="#FF4A5A"/><circle cx="42" cy="24" r="2.5" fill="#4DB8FF"/><circle cx="22" cy="70" r="3" fill="#FFD34D"/></g></svg>`;

  // ===================================================================== particles
  function spawn(s, W, H, initial) {
    const y = initial ? rnd(0, H) : -20;
    if (s.fx === 'snow') parts.push({ k: 'snow', x: rnd(0, W), y, r: rnd(1, 3.6), vy: rnd(22, 60), sw: rnd(0.4, 1.4), ph: rnd(0, 6), a: rnd(0.35, 0.9) });
    else if (s.fx === 'petals') parts.push({ k: 'petal', x: rnd(0, W), y, r: rnd(3, 6), vy: rnd(25, 55), sw: rnd(0.6, 1.6), ph: rnd(0, 6), rot: rnd(0, 6), vr: rnd(-1.5, 1.5), c: [s.accent, s.c2, s.c3, '#FFFFFF'][Math.floor(rnd(0, 4))], a: rnd(0.5, 0.9) });
    else if (s.fx === 'spooky') parts.push({ k: 'leaf', x: rnd(0, W), y, r: rnd(4, 7), vy: rnd(30, 60), sw: rnd(0.8, 1.8), ph: rnd(0, 6), rot: rnd(0, 6), vr: rnd(-2, 2), c: ['#FF7A1A', '#C2410C', '#FFB020', '#7A2E0E'][Math.floor(rnd(0, 4))], a: rnd(0.5, 0.85) });
    else if (s.fx === 'bavaria') parts.push({ k: 'diamond', x: rnd(0, W), y, r: rnd(3, 6), vy: rnd(30, 60), sw: rnd(0.5, 1.2), ph: rnd(0, 6), rot: rnd(0, 6), vr: rnd(-2, 2), c: Math.random() < 0.5 ? s.accent : '#FFFFFF', a: rnd(0.4, 0.8) });
    else if (s.fx === 'fireworks') parts.push({ k: 'confetti', x: rnd(0, W), y, r: rnd(2, 4), vy: rnd(30, 70), sw: rnd(0.5, 1.5), ph: rnd(0, 6), rot: rnd(0, 6), vr: rnd(-4, 4), c: [s.accent, s.c2, s.c3][Math.floor(rnd(0, 3))], a: rnd(0.4, 0.8) });
  }
  const DENSITY = { snow: 110, petals: 34, spooky: 22, bavaria: 26, fireworks: 30 };
  let bats = [], nextBat = 0, nextRocket = 0;
  function rocket(s, W, H, x) {
    rockets.push({ x: x ?? rnd(W * 0.15, W * 0.85), y: H + 10, vx: rnd(-40, 40), vy: -rnd(H * 0.75, H * 1.05), top: rnd(H * 0.12, H * 0.45), c: [s.accent, s.c2, s.c3][Math.floor(rnd(0, 3))] });
  }
  function explode(s, x, y, c, big = 1) {
    const n = Math.round(rnd(46, 70) * big), ring = Math.random() < 0.3;
    for (let i = 0; i < n; i++) {
      const a = (i / n) * Math.PI * 2 + rnd(-0.05, 0.05), v = ring ? 150 * big : rnd(40, 170) * big;
      parts.push({ k: 'spark', x, y, vx: Math.cos(a) * v, vy: Math.sin(a) * v, life: rnd(1.1, 1.8), max: 1.8, c: Math.random() < 0.2 ? '#FFFFFF' : c, r: rnd(1.2, 2.4) });
    }
  }
  /** Midnight on New Year: a sky full of rockets. */
  function bigShow() {
    if (!current || !cv) return;
    const W = innerWidth, H = innerHeight;
    for (let i = 0; i < 14; i++) setTimeout(() => current && rocket(current, W, H, (W * (i + 0.5)) / 14), i * 160);
  }
  function frame(now) {
    if (!g || !current) return;
    const s = current, W = innerWidth, H = innerHeight;
    const dt = Math.min(0.05, (now - last) / 1000);
    last = now;
    if (document.hidden) { raf = requestAnimationFrame(frame); return; }
    const d = devicePixelRatio || 1;
    g.setTransform(d, 0, 0, d, 0, 0);
    g.clearRect(0, 0, W, H);
    // 2.41 Low launcher performance: no falling snow / petals / fireworks (the lights, tree and theme colours stay)
    if (window.Perf && Perf.low()) { parts.length = 0; rockets.length = 0; raf = setTimeout(() => { raf = requestAnimationFrame(frame); }, 500); return; }
    const want = DENSITY[s.fx] || 0;
    const floaters = parts.filter((p) => p.k !== 'spark').length;
    if (floaters < want) for (let i = 0; i < Math.min(4, want - floaters); i++) spawn(s, W, H, floaters < want * 0.3 && now < 4000 + (build.at || 0));
    const t = now / 1000;
    for (const p of parts) {
      if (p.k === 'spark') {
        p.vy += 90 * dt; p.vx *= 0.985; p.vy *= 0.985; p.x += p.vx * dt; p.y += p.vy * dt; p.life -= dt;
        g.globalAlpha = Math.max(0, Math.min(1, p.life / (p.max * 0.6)));
        g.fillStyle = p.c;
        g.beginPath(); g.arc(p.x, p.y, p.r, 0, Math.PI * 2); g.fill();
        continue;
      }
      p.y += p.vy * dt;
      p.x += Math.sin(t * p.sw + p.ph) * 18 * dt;
      if (p.rot !== undefined) p.rot += p.vr * dt;
      g.globalAlpha = p.a;
      if (p.k === 'snow') {
        g.fillStyle = '#FFFFFF';
        g.beginPath(); g.arc(p.x, p.y, p.r, 0, Math.PI * 2); g.fill();
      } else {
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot); g.fillStyle = p.c;
        if (p.k === 'petal') { g.beginPath(); g.ellipse(0, 0, p.r, p.r * 0.55, 0, 0, Math.PI * 2); g.fill(); }
        else if (p.k === 'leaf') { g.beginPath(); g.moveTo(0, -p.r); g.quadraticCurveTo(p.r, 0, 0, p.r); g.quadraticCurveTo(-p.r, 0, 0, -p.r); g.fill(); }
        else if (p.k === 'diamond') { g.beginPath(); g.moveTo(0, -p.r); g.lineTo(p.r * 0.7, 0); g.lineTo(0, p.r); g.lineTo(-p.r * 0.7, 0); g.closePath(); g.fill(); }
        else g.fillRect(-p.r, -p.r / 2.5, p.r * 2, p.r / 1.25);
        g.restore();
      }
    }
    parts = parts.filter((p) => (p.k === 'spark' ? p.life > 0 : p.y < H + 30));
    // Halloween: bats flap across now and then
    if (s.fx === 'spooky') {
      if (now > nextBat) { nextBat = now + rnd(2500, 6000); const left = Math.random() < 0.5; bats.push({ x: left ? -40 : W + 40, y: rnd(H * 0.08, H * 0.5), vx: (left ? 1 : -1) * rnd(110, 200), ph: rnd(0, 6), s: rnd(0.7, 1.3) }); }
      for (const b of bats) {
        b.x += b.vx * dt; b.y += Math.sin(t * 3 + b.ph) * 30 * dt;
        const f = Math.sin(t * 18 + b.ph);
        g.globalAlpha = 0.85; g.fillStyle = '#0d0a14';
        g.save(); g.translate(b.x, b.y); g.scale(b.s * Math.sign(b.vx), b.s);
        g.beginPath(); g.moveTo(0, 0); g.quadraticCurveTo(-10, -12 * f, -22, -4 * f); g.quadraticCurveTo(-14, 2, -8, 4); g.quadraticCurveTo(-4, 1, 0, 4);
        g.quadraticCurveTo(4, 1, 8, 4); g.quadraticCurveTo(14, 2, 22, -4 * f); g.quadraticCurveTo(10, -12 * f, 0, 0); g.fill();
        g.beginPath(); g.ellipse(0, 2, 4, 5, 0, 0, Math.PI * 2); g.fill();
        g.restore();
      }
      bats = bats.filter((b) => b.x > -80 && b.x < W + 80);
    }
    // New Year: rockets
    if (s.fx === 'fireworks') {
      if (now > nextRocket) { nextRocket = now + rnd(700, 2200); rocket(s, W, H); }
      for (const r of rockets) {
        r.x += r.vx * dt; r.y += r.vy * dt; r.vy += 260 * dt;
        g.globalAlpha = 0.9; g.strokeStyle = r.c; g.lineWidth = 2;
        g.beginPath(); g.moveTo(r.x, r.y); g.lineTo(r.x - r.vx * 0.05, r.y - r.vy * 0.05); g.stroke();
        if (r.y <= r.top || r.vy >= -20) { r.done = true; explode(s, r.x, r.y, r.c, rnd(0.8, 1.3)); }
      }
      rockets = rockets.filter((r) => !r.done);
    }
    g.globalAlpha = 1;
    raf = requestAnimationFrame(frame);
  }

  // ===================================================================== apply
  function apply() {
    const s = wanted();
    const key = s ? `${s.id}:${s.year}:${s.accent}` : '';
    const was = current ? `${current.id}:${current.year}:${current.accent}` : '';
    if (key === was) return;
    current = s;
    if (s) { build.at = performance.now(); build(s); } else teardown();
    // the colours: the holiday's, or yours again
    window.applyTheme(state.settings ? state.settings.theme : null);
  }

  // Settings → Colors: the switch
  function addSwitch() {
    const reset = $('#theme-reset');
    if (!reset || $('#set-seasonal')) return;
    const row = document.createElement('div');
    row.className = 'sc-row season-row';
    row.innerHTML = `<div><b>Seasonal launcher</b><p>Dresses up by itself for Christmas, Halloween, Easter, Oktoberfest and New Year – and is the normal launcher the rest of the year.</p></div>
      <label class="switch-row"><input type="checkbox" id="set-seasonal" /><i class="switch"></i></label>`;
    reset.after(row);
    const box = $('#set-seasonal', row);
    box.checked = enabled();
    box.addEventListener('change', async () => {
      await saveSettings({ seasonal: box.checked });
      forced = null;
      apply();
      const s = seasonAt();
      toast(box.checked ? (s ? `${s.name} look is on ${s.icon}` : 'Seasonal looks are on – the next one comes by itself.') : 'Seasonal looks are off.');
    });
  }

  // Owner tools → "Holiday launcher test": only on the owner's PC (the owner card is hidden for everyone else, and the
  // saved choice is only used where the owner has signed in), kept over restarts so the real start jingle plays
  const ownerPc = () => { try { return localStorage.getItem('slime-owner-pc') === '1' || localStorage.getItem('slime-mod-pc') === '1'; } catch { return false; } }; // 2.33: moderators too
  const savedTest = () => { try { return ownerPc() ? localStorage.getItem('slime-season-test') || null : null; } catch { return null; } };
  function ownerTest() {
    const box = $('#season-test');
    if (!box || box.dataset.wired) return;
    box.dataset.wired = '1';
    const mark = () => box.querySelectorAll('[data-season]').forEach((c) => c.classList.toggle('active', (c.dataset.season || null) === (forced || null)));
    box.querySelectorAll('[data-season]').forEach((c) => c.addEventListener('click', () => {
      const id = c.dataset.season || null;
      try { if (id) localStorage.setItem('slime-season-test', id); else localStorage.removeItem('slime-season-test'); } catch {}
      forced = id; current = null; apply(); mark();
      if (window.sfx && window.sfx.open) window.sfx.open(current ? current.id : null, true);
      toast(id ? `${LOOKS[id].name} look is on (only for you) ${LOOKS[id].icon}` : 'Back to the real date.');
    }));
    $('#season-test-sound').addEventListener('click', () => window.sfx && window.sfx.open && window.sfx.open(current ? current.id : null, true));
    mark();
  }

  const boot = setInterval(() => {
    if (!state.settings) return;
    clearInterval(boot);
    addSwitch();
    forced = savedTest();
    ownerTest();
    apply();
    // the start jingle: the holiday's own one while its look is on, else the normal one (Settings → Sounds).
    // 2.30: with a start animation its own sound is the start sound – a holiday jingle follows when it is over
    if (window.sfx && window.sfx.open) {
      window.sfx.enabled = state.settings.sounds !== false;
      window.sfx.off = new Set(state.settings.soundOff || []);
      const intro = window.StartIntro && window.StartIntro.pending();
      if (intro) intro.then(() => { if (current) setTimeout(() => window.sfx.open(current.id), 250); });
      else setTimeout(() => window.sfx.open(current ? current.id : null), 350);
    }
    setInterval(apply, 60000); // a holiday starts or ends while the launcher is open
  }, 300);

  window.Seasonal = {
    seasonAt, easter, oktoberfest,
    /** Owner tools / screenshots: show a holiday now ('christmas' …), 'off', or null for the real date. */
    preview(id) { forced = id || null; current = null; apply(); },
    current: () => current,
  };
})();
