/* Slime Client – celebration overlay: daily bonus, cosmetic purchases (one show per rarity) and Slime+.
   window.celebrate({ tier, item, rarity, title, sub, amount, onAmount }) – tier: daily | rare | epic | legendary | mythic | ultra | plus */
(() => {
  const TIERS = {
    daily:     { colors: ['#7cff6b', '#3be07a', '#d6ffcf'], ms: 3400, closeAt: 400 },
    default:   { colors: ['#cfe8d4', '#ffffff'], ms: 3000, closeAt: 500 },
    rare:      { colors: ['#4db8ff', '#9fd8ff', '#ffffff'], ms: 3400, closeAt: 600 },
    epic:      { colors: ['#c77dff', '#e8c4ff', '#ff7ae0'], ms: 3800, closeAt: 700 },
    legendary: { colors: ['#ff9f43', '#ffd36b', '#fff1c2'], ms: 4400, closeAt: 900 },
    mythic:    { colors: ['#ff4dd8', '#7fe9ff', '#fff27a', '#ffffff'], ms: 5200, closeAt: 1100 },
    ultra:     { colors: ['#ff3b5c', '#b03cff', '#ffb347', '#ffffff'], ms: 8000, closeAt: 3000 },
    plus:      { colors: ['#ffc94d', '#fff1b8', '#ffae00', '#ffffff'], ms: 7000, closeAt: 1800 },
    chosen:    { colors: ['#ffd65c', '#fff6dc', '#ffffff', '#e8a91c'], ms: 12500, closeAt: 3800 },
    // the ULTRA bundles, each with its own show
    fallen:    { colors: ['#c9d0e6', '#8a7cff', '#ffffff', '#5a5f78'], ms: 12000, closeAt: 4800 },
    phoenix:   { colors: ['#ff6a1c', '#ffb347', '#ffe27a', '#ff2a1c'], ms: 12000, closeAt: 5200 },
    frost:     { colors: ['#7fd3ff', '#d8f4ff', '#ffffff', '#3a8cff'], ms: 9e9, closeAt: 9e9 }, // ends after the ice breaks
    knight:    { colors: ['#e8b84a', '#ffd98a', '#fff3d0', '#ff7a3c'], ms: 13500, closeAt: 6200 },
    shinigami: { colors: ['#ff1f3a', '#b40014', '#ffffff', '#2a2a33'], ms: 9e9, closeAt: 9e9 }, // its timeline depends on the name
    // the anime bundles: Time Control ends when you have dragged the clock hands back, Miku Bakano is calm and sweet
    timecontrol: { colors: ['#ff2a3c', '#ffd36b', '#ffffff', '#1a0d10'], ms: 9e9, closeAt: 9e9 },
    bakano:    { colors: ['#9fd0ff', '#ff9cbc', '#b8e88a', '#ffffff'], ms: 11000, closeAt: 4200 },
    // a new badge: the rarer, the bigger the show (SHOWS.badge)
    badge1:    { colors: ['#4db8ff', '#9fd8ff', '#ffffff'], ms: 3800, closeAt: 700 },
    badge2:    { colors: ['#c77dff', '#e8c4ff', '#ff7ae0', '#ffffff'], ms: 4800, closeAt: 1100 },
    badge3:    { colors: ['#ffb347', '#ffd36b', '#fff1c2', '#ffffff'], ms: 6200, closeAt: 1800 },
    badge4:    { colors: ['#ff4dd8', '#7fe9ff', '#fff27a', '#9dff7a', '#ffffff'], ms: 7800, closeAt: 2400 },
    badge5:    { colors: ['#ff3b5c', '#b03cff', '#ffb347', '#7fe9ff', '#ffffff'], ms: 9800, closeAt: 3400 },
    // 2.42: places 1-3 of a tournament (SHOWS.podium)
    podium1:   { colors: ['#ffcd46', '#fff1b8', '#ffffff', '#ff9d2e'], ms: 13000, closeAt: 4200 },
    podium2:   { colors: ['#cdd7e4', '#ffffff', '#8fb4e8'], ms: 9500, closeAt: 3200 },
    podium3:   { colors: ['#e0995a', '#ffcf9e', '#ffffff'], ms: 8000, closeAt: 2800 },
    // 2.28: the holiday bundles, each with its own little story
    xmas:        { colors: ['#ff4d4d', '#ffd36b', '#7cff9b', '#ffffff'], ms: 14500, closeAt: 6200 },
    halloween:   { colors: ['#ff8a1a', '#b04dff', '#ffd36b', '#7cff6b'], ms: 16500, closeAt: 8200 },
    easter:      { colors: ['#ffd84a', '#ff9cd6', '#9fe8ff', '#b8f28a', '#ffffff'], ms: 13000, closeAt: 5600 },
    oktoberfest: { colors: ['#2a7fff', '#ffffff', '#ffc23a', '#ffe8a0'], ms: 12000, closeAt: 4300 },
    newyear:     { colors: ['#b455ff', '#ffd36b', '#5ce1ff', '#ff6ad5', '#ffffff'], ms: 16000, closeAt: 7200 },
    // 2.29.2: the realm bundles (Sword and Elemental series)
    twilight:    { colors: ['#4ad8ff', '#2a5cff', '#ffffff', '#9ad8ff'], ms: 15000, closeAt: 7400 },
    rapier:      { colors: ['#ff4a5a', '#ffffff', '#ffb0b8', '#ffd36b'], ms: 15000, closeAt: 7400 },
    falcon:      { colors: ['#3affd8', '#bff8ff', '#ffffff', '#5ad8ff'], ms: 14000, closeAt: 6600 },
    goldknight:  { colors: ['#ffd24a', '#fff3c0', '#ffb830', '#ffffff'], ms: 15000, closeAt: 7300 },
    iceblade:    { colors: ['#7ad8ff', '#e8f8ff', '#ffffff', '#3a8cff'], ms: 16500, closeAt: 9300 },
    abyss:       { colors: ['#ff2a3a', '#ff7a3a', '#ffffff', '#b0101c'], ms: 14500, closeAt: 6500 },
    tide:        { colors: ['#3ad8ff', '#bfefff', '#ffffff', '#1a7ab8'], ms: 14000, closeAt: 6700 },
    gale:        { colors: ['#5aff8a', '#c8ffd8', '#ffffff', '#3aa860'], ms: 13500, closeAt: 5800 },
  };
  const TAU = Math.PI * 2;
  const rnd = (a, b) => a + Math.random() * (b - a);
  const pick = (a) => a[(Math.random() * a.length) | 0];
  // Windows' reduced motion, or Low launcher performance (perf.js)
  const isReduced = () => (window.Perf ? Perf.reduced() : matchMedia('(prefers-reduced-motion: reduce)').matches);

  let root, canvas, g, stage, els, W = 0, H = 0, cx = 0, cy = 0, raf = 0, cur = null;

  function build() {
    root = document.createElement('div');
    root.id = 'celebrate';
    root.innerHTML = `<canvas></canvas><div class="cel-flash"></div>
      <div class="cel-stage"><div class="cel-glow"></div><div class="cel-item"></div>
      <div class="cel-rarity"></div><div class="cel-title"></div><div class="cel-sub"></div>
      <div class="cel-hint">Click anywhere to continue</div></div>`;
    document.body.append(root);
    canvas = root.querySelector('canvas');
    g = canvas.getContext('2d');
    stage = root.querySelector('.cel-stage');
    els = Object.fromEntries(['flash', 'glow', 'item', 'rarity', 'title', 'sub', 'hint'].map((k) => [k, root.querySelector(`.cel-${k}`)]));
    root.addEventListener('mousedown', (e) => {
      if (!cur) return;
      if (cur.onClick) return cur.onClick(e); // a show that wants clicks (the Frost Dragon's ice)
      if (cur.closable) close();
    });
    // a show you drag things in (Time Control: the clock hands)
    addEventListener('mousemove', (e) => cur && cur.onMove && cur.onMove(e));
    addEventListener('mouseup', (e) => cur && cur.onUp && cur.onUp(e));
    addEventListener('keydown', (e) => {
      if (!cur) return;
      if (cur.onKey && ['Enter', ' '].includes(e.key)) { e.preventDefault(); cur.onKey(); return; }
      if (cur.onClick && ['Enter', ' '].includes(e.key)) { e.preventDefault(); cur.onClick({ clientX: cx + rnd(-220, 220), clientY: cy + rnd(-160, 160) }); return; }
      if (cur.closable && ['Escape', 'Enter', ' '].includes(e.key)) close();
    }, true);
    addEventListener('resize', () => cur && size());
  }

  function size() {
    const d = devicePixelRatio || 1;
    W = innerWidth; H = innerHeight;
    canvas.width = W * d; canvas.height = H * d;
    g.setTransform(d, 0, 0, d, 0, 0);
    const r = els.item.getBoundingClientRect();
    cx = r.left + r.width / 2; cy = r.top + r.height / 2;
  }

  // ------------------------------------------------------------------ particles
  function P(o) {
    const p = Object.assign({ x: cx, y: cy, vx: 0, vy: 0, g: 0, drag: 0.97, life: 0, max: 1.5, size: 4, rot: rnd(0, TAU), vr: rnd(-8, 8), shape: 'dot', color: '#fff' }, o);
    if (p.polar) { p.x = cx + Math.cos(p.pa) * p.pr; p.y = cy + Math.sin(p.pa) * p.pr * 0.82; }
    p.px = p.x; p.py = p.y;
    cur.parts.push(p);
    return p;
  }
  function burst(n, o = {}) {
    const cols = o.colors || cur.t.colors;
    for (let i = 0; i < n; i++) {
      const a = rnd(0, TAU), s = rnd(o.min ?? 120, o.max ?? 560);
      P({ x: o.x ?? cx, y: o.y ?? cy, vx: Math.cos(a) * s, vy: Math.sin(a) * s, g: o.g ?? 0, drag: o.drag ?? 0.95,
        max: rnd(0.6, o.life ?? 1.6), size: rnd(o.sMin ?? 2, o.sMax ?? 5), shape: Array.isArray(o.shape) ? pick(o.shape) : o.shape || 'dot', color: pick(cols) });
    }
  }
  function confetti(n, cols = cur.t.colors, shape = 'confetti') {
    for (let i = 0; i < n; i++) {
      P({ x: rnd(0, W), y: rnd(-H * 0.5, -10), vx: rnd(-70, 70), vy: rnd(80, 240), g: 220, drag: 0.992, max: rnd(3, 4.5),
        size: rnd(5, 9), shape, color: pick(cols), vr: rnd(-10, 10) });
    }
  }
  function ring(color, o = {}) {
    cur.rings.push({ r: o.r0 ?? 20, vr: o.speed ?? 950, life: 0, max: o.life ?? 0.75, w: o.w ?? 6, color, delay: 0 });
  }
  function firework(x, y, cols) {
    const p = P({ x, y: H + 10, vx: rnd(-40, 40), vy: -Math.sqrt(2 * 520 * (H + 10 - y)), g: 520, drag: 1, max: 9, size: 3, shape: 'streak', color: '#fff7d6' });
    p.until = (q) => q.vy >= -30;
    p.onDie = (q) => {
      burst(46, { x: q.x, y: q.y, colors: cols, min: 60, max: 330, g: 120, drag: 0.955, life: 1.5, shape: ['dot', 'star'], sMin: 1.5, sMax: 3.5 });
      cur.rings.push({ x: q.x, y: q.y, r: 4, vr: 380, life: 0, max: 0.45, w: 3, color: cols[0] });
    };
  }

  function update(p, dt) {
    p.px = p.x; p.py = p.y;
    if (p.polar) {
      // spiralling into the black hole: faster and tighter the closer it gets
      const hole = cur.hole ? cur.hole.r : 0;
      p.vr -= 1100 * dt * (180 / Math.max(p.pr, 30));
      p.pr += p.vr * dt;
      p.pa += p.va * dt * (240 / Math.max(p.pr, 40));
      p.x = cx + Math.cos(p.pa) * p.pr;
      p.y = cy + Math.sin(p.pa) * p.pr * 0.82;
      if (p.pr < hole * 0.95) p.life = p.max;
    } else if (p.orbit) {
      p.pa += p.va * dt;
      p.x = cx + Math.cos(p.pa) * p.orbit;
      p.y = cy + Math.sin(p.pa) * p.orbit * 0.34 + Math.sin(p.pa * 2 + p.rot) * 6;
    } else if (p.target) {
      const tx = p.target.x - p.x, ty = p.target.y - p.y, d = Math.hypot(tx, ty);
      if (p.life > p.wait) { p.vx += (tx / d) * 3800 * dt; p.vy += (ty / d) * 3800 * dt; p.vx *= 0.9; p.vy *= 0.9; }
      else { p.vy += 300 * dt; p.vx *= 0.94; p.vy *= 0.94; }
      p.x += p.vx * dt; p.y += p.vy * dt;
      if (d < 16 && p.life > p.wait) p.life = p.max;
    } else {
      const k = Math.pow(p.drag, dt * 60);
      p.vx *= k; p.vy = p.vy * k + p.g * dt;
      p.x += p.vx * dt; p.y += p.vy * dt;
      // feathers rock from side to side as they sink
      if (p.sway) { p.x += Math.sin(p.life * p.sway + p.ph) * 38 * dt; p.rot = p.ph + Math.sin(p.life * p.sway + p.ph) * 0.7; p.vr = 0; }
    }
    p.rot += p.vr * dt;
    p.life += dt;
    if (p.until && p.until(p)) p.life = p.max;
    return p.life < p.max;
  }

  function draw(p) {
    const k = p.life / p.max;
    const a = p.fadeIn ? Math.min(1, p.life * 4) * (1 - k * k) : 1 - k * k;
    g.globalAlpha = Math.max(0, a);
    const s = p.size;
    switch (p.shape) {
      case 'dot':
        g.globalCompositeOperation = 'lighter';
        g.fillStyle = p.color;
        g.beginPath(); g.arc(p.x, p.y, s, 0, TAU); g.fill();
        g.globalAlpha *= 0.25;
        g.beginPath(); g.arc(p.x, p.y, s * 3, 0, TAU); g.fill();
        break;
      case 'star': {
        g.globalCompositeOperation = 'lighter';
        g.fillStyle = p.color;
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot * 0.2);
        const t = s * (1 + 0.35 * Math.sin(p.life * 14));
        g.beginPath();
        for (let i = 0; i < 8; i++) {
          const r = i % 2 ? t * 0.28 : t * 2.2, an = (i * Math.PI) / 4;
          g.lineTo(Math.cos(an) * r, Math.sin(an) * r);
        }
        g.closePath(); g.fill(); g.restore();
        break;
      }
      case 'streak': {
        let dx = p.x - p.px, dy = p.y - p.py;
        const d = Math.hypot(dx, dy) || 1, len = Math.min(d * 3, 34);
        dx = (dx / d) * len; dy = (dy / d) * len;
        g.globalCompositeOperation = 'lighter';
        g.strokeStyle = p.color; g.lineWidth = s; g.lineCap = 'round';
        g.beginPath(); g.moveTo(p.x - dx, p.y - dy); g.lineTo(p.x, p.y); g.stroke();
        break;
      }
      case 'confetti':
        g.globalCompositeOperation = 'source-over';
        g.fillStyle = p.color;
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot); g.scale(1, Math.cos(p.rot * 1.7));
        g.fillRect(-s / 2, -s / 4, s, s / 2); g.restore();
        break;
      case 'coin': {
        g.globalCompositeOperation = 'source-over';
        const w = Math.abs(Math.cos(p.rot * 0.6)) * s + 1;
        g.fillStyle = '#b8860b'; g.beginPath(); g.ellipse(p.x, p.y, w, s, 0, 0, TAU); g.fill();
        g.fillStyle = '#ffd34d'; g.beginPath(); g.ellipse(p.x, p.y, w * 0.78, s * 0.78, 0, 0, TAU); g.fill();
        g.fillStyle = 'rgba(255,255,255,0.7)'; g.beginPath(); g.ellipse(p.x - w * 0.25, p.y - s * 0.3, w * 0.22, s * 0.18, 0, 0, TAU); g.fill();
        break;
      }
      case 'feather': {
        // a white feather with a golden shaft and edge
        g.globalCompositeOperation = 'source-over';
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot);
        const L = s * 4, w = s * 1.1;
        const grd = g.createLinearGradient(0, -L, 0, L);
        grd.addColorStop(0, '#ffe39a'); grd.addColorStop(0.35, '#ffffff'); grd.addColorStop(1, '#fff3d0');
        g.fillStyle = grd;
        g.beginPath(); g.moveTo(0, -L); g.quadraticCurveTo(w * 1.6, -L * 0.2, 0, L); g.quadraticCurveTo(-w * 1.6, -L * 0.2, 0, -L); g.fill();
        g.strokeStyle = 'rgba(214,160,40,0.9)'; g.lineWidth = 1;
        g.beginPath(); g.moveTo(0, -L * 0.9); g.lineTo(0, L * 1.15); g.stroke();
        g.restore();
        break;
      }
      case 'dfeather':
        g.globalCompositeOperation = 'source-over';
        blackFeather(p.x, p.y, s * 4, p.rot, 0);
        break;
      case 'gear': {
        // a golden cog wheel (Time Control's clock flying apart)
        g.globalCompositeOperation = 'source-over';
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot);
        cog(0, 0, s, p.teeth || 10, p.color);
        g.restore();
        break;
      }
      case 'roman': {
        g.globalCompositeOperation = 'source-over';
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot * 0.4);
        g.font = `700 ${s * 3}px "Times New Roman", Georgia, serif`; g.textAlign = 'center'; g.textBaseline = 'middle';
        g.fillStyle = p.color; g.strokeStyle = 'rgba(255,210,110,0.8)'; g.lineWidth = 1;
        g.fillText(p.text, 0, 0); g.strokeText(p.text, 0, 0);
        g.restore();
        break;
      }
      case 'heart': {
        g.globalCompositeOperation = 'source-over';
        g.save(); g.translate(p.x, p.y); g.rotate(Math.sin(p.life * 2 + p.rot) * 0.25);
        heart(0, 0, s, p.color);
        g.restore();
        break;
      }
      case 'note': {
        g.globalCompositeOperation = 'source-over';
        g.save(); g.translate(p.x, p.y); g.rotate(Math.sin(p.life * 1.6 + p.rot) * 0.3);
        note(0, 0, s, p.color, p.dbl);
        g.restore();
        break;
      }
      case 'shard': {
        // a piece of broken ice (or of a clock face: p.fill / p.edge)
        g.globalCompositeOperation = 'source-over';
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot);
        g.beginPath();
        p.pts.forEach(([x, y], i) => (i ? g.lineTo(x * s, y * s) : g.moveTo(x * s, y * s)));
        g.closePath();
        g.fillStyle = p.fill || 'rgba(190,232,255,0.42)'; g.fill();
        g.strokeStyle = p.edge || 'rgba(255,255,255,0.9)'; g.lineWidth = 1.2; g.stroke();
        g.globalAlpha *= 0.6; g.fillStyle = '#ffffff';
        g.beginPath(); g.moveTo(p.pts[0][0] * s, p.pts[0][1] * s); g.lineTo(p.pts[1][0] * s * 0.6, p.pts[1][1] * s * 0.6); g.lineTo(0, 0); g.fill();
        g.restore();
        break;
      }
      case 'smoke': {
        g.globalCompositeOperation = 'source-over';
        const r = s * (1 + k * 2.5);
        const grd = g.createRadialGradient(p.x, p.y, 0, p.x, p.y, r);
        grd.addColorStop(0, 'rgba(25,10,8,0.5)'); grd.addColorStop(1, 'rgba(25,10,8,0)');
        g.globalAlpha = Math.max(0, Math.min(1, p.life * 2) * (1 - k));
        g.fillStyle = grd; g.beginPath(); g.arc(p.x, p.y, r, 0, TAU); g.fill();
        break;
      }
      // 2.28 holiday shows: petals, butterflies, little eggs, pretzels and chimney smoke
      case 'petal':
        g.globalCompositeOperation = 'source-over';
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot); g.scale(1, 0.55 + 0.45 * Math.cos(p.life * 3 + p.ph));
        g.fillStyle = p.color; g.beginPath(); g.ellipse(0, 0, s * 0.55, s, 0, 0, TAU); g.fill(); g.restore();
        break;
      case 'butterfly': {
        g.globalCompositeOperation = 'source-over';
        const f = Math.abs(Math.sin(p.life * 16));
        g.save(); g.translate(p.x, p.y); g.rotate(Math.atan2(p.vy, p.vx) * 0.25);
        g.fillStyle = p.color;
        for (const d of [-1, 1]) { g.save(); g.scale(d * (0.25 + 0.75 * f), 1); g.beginPath(); g.ellipse(s * 0.55, -s * 0.35, s * 0.6, s * 0.45, 0.4, 0, TAU); g.ellipse(s * 0.45, s * 0.35, s * 0.42, s * 0.32, -0.3, 0, TAU); g.fill(); g.restore(); }
        g.fillStyle = '#2a2030'; g.fillRect(-s * 0.08, -s * 0.5, s * 0.16, s);
        g.restore();
        break;
      }
      case 'egg':
        g.globalCompositeOperation = 'source-over';
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot);
        g.fillStyle = p.color; g.beginPath(); g.ellipse(0, 0, s * 0.72, s, 0, 0, TAU); g.fill();
        g.fillStyle = 'rgba(255,255,255,0.75)'; g.fillRect(-s * 0.72, -s * 0.12, s * 1.44, s * 0.24);
        g.restore();
        break;
      case 'pretzel':
        g.globalCompositeOperation = 'source-over';
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot);
        g.strokeStyle = p.color; g.lineWidth = s * 0.34; g.lineCap = 'round';
        g.beginPath(); g.moveTo(-s * 0.2, s * 0.7); g.bezierCurveTo(-s * 1.6, -s * 0.2, -s * 0.8, -s * 1.2, 0, -s * 0.3);
        g.bezierCurveTo(s * 0.8, -s * 1.2, s * 1.6, -s * 0.2, s * 0.2, s * 0.7); g.moveTo(-s * 0.9, -s * 0.05); g.lineTo(s * 0.5, s * 0.5); g.moveTo(s * 0.9, -s * 0.05); g.lineTo(-s * 0.5, s * 0.5); g.stroke();
        g.fillStyle = '#ffffff'; for (const [a, b] of [[-0.8, -0.4], [0.7, -0.5], [0, 0.2], [-0.3, -0.7]]) g.fillRect(p.x * 0 + a * s, b * s, 1.6, 1.6);
        g.restore();
        break;
      case 'puff': {
        g.globalCompositeOperation = 'source-over';
        const r = s * (1 + k * 2.2);
        const grd = g.createRadialGradient(p.x, p.y, 0, p.x, p.y, r);
        grd.addColorStop(0, 'rgba(225,232,246,0.35)'); grd.addColorStop(1, 'rgba(225,232,246,0)');
        g.globalAlpha = Math.max(0, Math.min(1, p.life * 2) * (1 - k));
        g.fillStyle = grd; g.beginPath(); g.arc(p.x, p.y, r, 0, TAU); g.fill();
        break;
      }
      case 'slime': {
        g.globalCompositeOperation = 'source-over';
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot * 0.3);
        g.fillStyle = '#3fa83a'; g.fillRect(-s, -s, s * 2, s * 2);
        g.fillStyle = '#7cff6b'; g.fillRect(-s * 0.8, -s * 0.8, s * 1.6, s * 1.6);
        g.fillStyle = '#1c4d1a'; g.fillRect(-s * 0.5, -s * 0.3, s * 0.3, s * 0.3); g.fillRect(s * 0.2, -s * 0.3, s * 0.3, s * 0.3);
        g.fillStyle = 'rgba(255,255,255,0.55)'; g.fillRect(-s * 0.7, -s * 0.7, s * 0.4, s * 0.25);
        g.restore();
        break;
      }
    }
  }

  /** A cog wheel around (x, y): outer radius r, n teeth, a hole in the middle. */
  function cog(x, y, r, n, color, hole = 0.32) {
    g.beginPath();
    for (let i = 0; i < n * 4; i++) {
      const a = (i / (n * 4)) * TAU, rr = i % 4 < 2 ? r : r * 0.8;
      g.lineTo(x + Math.cos(a) * rr, y + Math.sin(a) * rr);
    }
    g.closePath();
    g.moveTo(x + r * hole, y); g.arc(x, y, r * hole, 0, TAU, true);
    const gr = g.createLinearGradient(x - r, y - r, x + r, y + r);
    gr.addColorStop(0, '#fff0b0'); gr.addColorStop(0.45, color || '#d9a63a'); gr.addColorStop(1, '#6e4a10');
    g.fillStyle = gr; g.fill('evenodd');
    g.strokeStyle = 'rgba(60,36,6,0.8)'; g.lineWidth = Math.max(0.6, r * 0.06); g.stroke();
  }
  function heart(x, y, s, color) {
    g.fillStyle = color;
    g.beginPath(); g.moveTo(x, y + s * 0.9);
    g.bezierCurveTo(x - s * 1.4, y - s * 0.1, x - s * 0.7, y - s * 1.1, x, y - s * 0.4);
    g.bezierCurveTo(x + s * 0.7, y - s * 1.1, x + s * 1.4, y - s * 0.1, x, y + s * 0.9);
    g.fill();
    g.fillStyle = 'rgba(255,255,255,0.55)'; g.beginPath(); g.ellipse(x - s * 0.45, y - s * 0.35, s * 0.22, s * 0.14, -0.6, 0, TAU); g.fill();
  }
  /** A music note (♪, or ♫ with dbl). */
  function note(x, y, s, color, dbl) {
    g.fillStyle = color; g.strokeStyle = color; g.lineWidth = Math.max(1, s * 0.22); g.lineCap = 'round';
    const head = (hx, hy) => { g.beginPath(); g.ellipse(hx, hy, s * 0.55, s * 0.4, -0.45, 0, TAU); g.fill(); };
    head(x, y + s);
    g.beginPath(); g.moveTo(x + s * 0.48, y + s * 0.9); g.lineTo(x + s * 0.48, y - s * 1.2); g.stroke();
    if (dbl) {
      head(x + s * 1.5, y + s * 0.7);
      g.beginPath(); g.moveTo(x + s * 1.98, y + s * 0.6); g.lineTo(x + s * 1.98, y - s * 1.5); g.stroke();
      g.lineWidth = s * 0.45; g.beginPath(); g.moveTo(x + s * 0.48, y - s * 1.1); g.lineTo(x + s * 1.98, y - s * 1.4); g.stroke();
    } else {
      g.beginPath(); g.moveTo(x + s * 0.48, y - s * 1.2); g.quadraticCurveTo(x + s * 1.5, y - s * 0.7, x + s * 1.1, y + s * 0.1); g.stroke();
    }
  }

  // ------------------------------------------------------------------ backdrop effects
  function drawRays(dt) {
    const r = cur.rays;
    if (!r) return;
    r.a += (r.target - r.a) * Math.min(1, dt * 3);
    r.spin += dt * r.speed;
    if (r.a < 0.01) return;
    const len = Math.hypot(W, H);
    g.save(); g.translate(cx, cy); g.rotate(r.spin);
    g.globalCompositeOperation = 'lighter';
    for (let i = 0; i < r.count; i++) {
      const an = (i / r.count) * TAU, wid = (TAU / r.count) * 0.18;
      const grd = g.createRadialGradient(0, 0, 20, 0, 0, len * 0.42);
      grd.addColorStop(0, r.colors[i % r.colors.length]); grd.addColorStop(1, 'rgba(0,0,0,0)');
      g.globalAlpha = r.a * 0.38 * (0.55 + 0.45 * Math.sin(cur.time * 0.003 + i));
      g.fillStyle = grd;
      g.beginPath(); g.moveTo(0, 0); g.arc(0, 0, len, an - wid, an + wid); g.closePath(); g.fill();
    }
    g.restore();
  }

  function drawRings(dt) {
    cur.rings = cur.rings.filter((r) => {
      r.life += dt; r.r += r.vr * dt; r.vr *= Math.pow(0.93, dt * 60);
      const k = r.life / r.max;
      if (k >= 1) return false;
      g.globalCompositeOperation = 'lighter';
      g.globalAlpha = 1 - k;
      g.strokeStyle = r.color; g.lineWidth = r.w * (1 - k) + 0.5;
      g.beginPath(); g.arc(r.x ?? cx, r.y ?? cy, r.r, 0, TAU); g.stroke();
      return true;
    });
  }

  function drawHole(dt) {
    const h = cur.hole;
    if (!h) return;
    h.r += (h.target - h.r) * Math.min(1, dt * h.ease);
    h.spin += dt * 3;
    if (h.r < 0.6) return;
    const R = h.r;
    g.globalAlpha = 1;
    g.globalCompositeOperation = 'lighter';
    const glow = g.createRadialGradient(cx, cy, R * 0.8, cx, cy, R * 3.6);
    glow.addColorStop(0, 'rgba(255,140,70,0.6)'); glow.addColorStop(0.3, 'rgba(176,60,255,0.28)'); glow.addColorStop(1, 'rgba(0,0,0,0)');
    g.fillStyle = glow; g.beginPath(); g.arc(cx, cy, R * 3.6, 0, TAU); g.fill();
    const disk = (from, to) => {
      g.save(); g.translate(cx, cy); g.rotate(-0.3);
      ['rgba(255,190,90,0.95)', 'rgba(255,59,92,0.8)', 'rgba(176,60,255,0.65)'].forEach((c, i) => {
        g.strokeStyle = c; g.lineWidth = R * (0.16 - i * 0.04);
        g.setLineDash([R * 0.22, R * 0.09]); g.lineDashOffset = -h.spin * R * (1.4 - i * 0.3);
        g.beginPath(); g.ellipse(0, 0, R * (1.6 + i * 0.38), R * (0.36 + i * 0.09), 0, from, to); g.stroke();
      });
      g.setLineDash([]); g.restore();
    };
    disk(Math.PI, TAU); // back half, behind the hole
    g.globalCompositeOperation = 'source-over';
    g.fillStyle = '#000'; g.beginPath(); g.arc(cx, cy, R, 0, TAU); g.fill();
    g.globalCompositeOperation = 'lighter';
    g.strokeStyle = 'rgba(255,225,190,0.95)'; g.lineWidth = 2.5;
    g.beginPath(); g.arc(cx, cy, R * 1.05, 0, TAU); g.stroke();
    disk(0, Math.PI); // front half crosses in front of it
  }

  /**
   * The Chosen One: a pillar of light from above, the holy triangle drawing itself with the eye opening inside,
   * a ring of runes, and two giant wings of light spreading behind the item.
   */
  function drawDivine(dt) {
    const d = cur.divine;
    if (!d) return;
    const ease = (v, to, k) => v + (to - v) * Math.min(1, dt * k);
    d.beam = ease(d.beam, d.beamTo, 2.2);
    d.wings = ease(d.wings, d.wingsTo, 2.6);
    d.spin += dt * d.spinSpeed;
    g.globalAlpha = 1;
    g.globalCompositeOperation = 'lighter';
    // the pillar of light
    if (d.beam > 0.01) {
      const bw = 40 + 260 * d.beam;
      const grd = g.createLinearGradient(cx - bw, 0, cx + bw, 0);
      grd.addColorStop(0, 'rgba(255,214,92,0)'); grd.addColorStop(0.42, `rgba(255,224,140,${0.35 * d.beam})`);
      grd.addColorStop(0.5, `rgba(255,255,240,${0.75 * d.beam})`); grd.addColorStop(0.58, `rgba(255,224,140,${0.35 * d.beam})`); grd.addColorStop(1, 'rgba(255,214,92,0)');
      g.fillStyle = grd; g.fillRect(cx - bw, 0, bw * 2, cy + 40);
      const pool = g.createRadialGradient(cx, cy, 10, cx, cy, 120 + 220 * d.beam);
      pool.addColorStop(0, `rgba(255,250,220,${0.55 * d.beam})`); pool.addColorStop(1, 'rgba(255,214,92,0)');
      g.fillStyle = pool; g.beginPath(); g.arc(cx, cy, 120 + 220 * d.beam, 0, TAU); g.fill();
    }
    // wings of light behind the item
    if (d.wings > 0.01) {
      for (const side of [-1, 1]) {
        for (let i = 15; i >= 0; i--) {
          const th = (6 + d.wings * (14 + i * 7.5)) * Math.PI / 180 + Math.sin(cur.time * 0.0016 + i * 0.4) * 0.02 * d.wings;
          const L = (150 + 110 * Math.sin((i / 15) * Math.PI) + i * 6) * (0.35 + 0.65 * d.wings), w = 15 + i * 0.6;
          const rx = cx + side * 26, ry = cy - 6, dx = side * Math.sin(th), dy = -Math.cos(th);
          const tx = rx + dx * L, ty = ry + dy * L, nx = -dy * side, ny = dx * side;
          const grd = g.createLinearGradient(rx, ry, tx, ty);
          grd.addColorStop(0, `rgba(255,214,92,${0.5 * d.wings})`); grd.addColorStop(0.5, `rgba(255,250,230,${0.55 * d.wings})`); grd.addColorStop(1, 'rgba(255,255,255,0)');
          g.fillStyle = grd;
          g.beginPath(); g.moveTo(rx, ry);
          g.quadraticCurveTo(rx + dx * L * 0.5 + nx * side * w, ry + dy * L * 0.5 + ny * side * w, tx, ty);
          g.quadraticCurveTo(rx + dx * L * 0.5 - nx * side * w * 0.4, ry + dy * L * 0.5 - ny * side * w * 0.4, rx, ry);
          g.fill();
        }
      }
    }
    // the triangle, drawn stroke by stroke, with a ring of runes around it
    if (d.tri > 0) {
      const R = 150, pts = [0, 1, 2].map((k) => { const a = -Math.PI / 2 + k * TAU / 3 + d.spin; return [cx + Math.cos(a) * R, cy + Math.sin(a) * R]; });
      const per = R * Math.sqrt(3) * 3;
      g.save();
      g.shadowColor = 'rgba(255,214,92,0.9)'; g.shadowBlur = 22;
      g.strokeStyle = `rgba(255,226,138,${Math.min(1, d.tri * 1.5)})`; g.lineWidth = 4; g.lineJoin = 'round';
      g.setLineDash([per * Math.min(1, d.tri), per]);
      g.beginPath(); g.moveTo(...pts[0]); g.lineTo(...pts[1]); g.lineTo(...pts[2]); g.closePath(); g.stroke();
      g.setLineDash([]);
      // runes: little gold marks circling
      g.globalAlpha = Math.min(1, d.tri) * 0.85;
      g.lineWidth = 2;
      for (let i = 0; i < 36; i++) {
        const a = i * TAU / 36 - d.spin * 1.6, r1 = R * 1.18, r2 = R * (i % 3 ? 1.24 : 1.3);
        g.beginPath(); g.moveTo(cx + Math.cos(a) * r1, cy + Math.sin(a) * r1); g.lineTo(cx + Math.cos(a) * r2, cy + Math.sin(a) * r2); g.stroke();
      }
      g.beginPath(); g.arc(cx, cy, R * 1.15, 0, TAU); g.stroke();
      g.restore();
    }
    // the eye opening in the middle (before the item takes its place)
    if (d.eye > 0.01) {
      const e = d.eye, ex = cx, ey = cy + 12, ew = 62, eh = 30 * e;
      g.save();
      g.globalCompositeOperation = 'source-over';
      g.globalAlpha = d.eyeA;
      g.fillStyle = '#fffaf0'; g.strokeStyle = '#e0a62a'; g.lineWidth = 3;
      g.beginPath(); g.moveTo(ex - ew, ey); g.quadraticCurveTo(ex, ey - eh * 2, ex + ew, ey); g.quadraticCurveTo(ex, ey + eh * 2, ex - ew, ey); g.closePath(); g.fill(); g.stroke();
      g.save(); g.clip();
      g.fillStyle = '#e8a91c'; g.beginPath(); g.arc(ex, ey, 22, 0, TAU); g.fill();
      g.fillStyle = '#3a2404'; g.beginPath(); g.arc(ex, ey, 10, 0, TAU); g.fill();
      g.fillStyle = '#ffffff'; g.beginPath(); g.arc(ex - 7, ey - 7, 4, 0, TAU); g.fill();
      g.restore();
      g.restore();
    }
  }

  // ------------------------------------------------------------------ main loop
  function frame(now) {
    if (!cur) return;
    const dt = Math.min(0.05, (now - (cur.last || now)) / 1000);
    cur.last = now;
    cur.time = now - cur.start;
    while (cur && cur.q.length && cur.q[0].at <= cur.time) cur.q.shift().fn();
    if (!cur) return; // a queued step ended the celebration
    if (cur.tick) cur.tick(cur.time, dt);
    // shake
    cur.shake *= Math.pow(0.9, dt * 60);
    const sx = (Math.random() - 0.5) * cur.shake, sy = (Math.random() - 0.5) * cur.shake;
    stage.style.translate = `${sx}px ${sy}px`;
    g.setTransform(devicePixelRatio || 1, 0, 0, devicePixelRatio || 1, sx * (devicePixelRatio || 1), sy * (devicePixelRatio || 1));
    g.clearRect(-50, -50, W + 100, H + 100);
    if (cur.scene) { cur.scene(dt, cur.time); g.globalAlpha = 1; g.globalCompositeOperation = 'source-over'; }
    drawRays(dt);
    drawDivine(dt);
    drawHole(dt);
    drawRings(dt);
    const list = cur.parts;
    cur.parts = []; // onDie() may spawn new particles into the fresh list
    for (const p of list) {
      if (update(p, dt)) { draw(p); cur.parts.push(p); } else if (p.onDie) p.onDie(p);
    }
    g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
    if (cur.over) { cur.over(dt, cur.time); g.globalAlpha = 1; g.globalCompositeOperation = 'source-over'; }
    raf = requestAnimationFrame(frame);
  }

  const at = (ms, fn) => { cur.q.push({ at: ms, fn }); cur.q.sort((a, b) => a.at - b.at); };
  const flash = (color, ms = 500) => {
    els.flash.style.background = color;
    els.flash.animate([{ opacity: 0.9 }, { opacity: 0 }], { duration: ms, easing: 'ease-out' });
  };
  const show = (el, cls = 'in') => { el.classList.remove(cls); void el.offsetWidth; el.classList.add(cls); };

  function letters(el, text, step = 45) {
    el.textContent = '';
    [...text].forEach((ch, i) => {
      const s = document.createElement('span');
      s.textContent = ch === ' ' ? ' ' : ch;
      s.style.animationDelay = `${i * step}ms`;
      el.append(s);
    });
  }

  // ------------------------------------------------------------------ shows per tier
  const SHOWS = {
    daily(o) {
      els.item.innerHTML = '<div class="cel-coin"><b>SP</b></div>';
      at(0, () => {
        show(els.item, 'pop');
        burst(isReduced() ? 10 : 34, { shape: ['slime', 'slime', 'dot'], g: 700, drag: 0.985, min: 200, max: 620, sMin: 4, sMax: 8, life: 2.2 });
        ring('#7cff6b', { w: 5 });
      });
      at(250, () => show(els.title));
      // count up 0 → amount
      const n = o.amount || 0;
      cur.tick = (t) => {
        const k = Math.min(1, Math.max(0, (t - 250) / 1100));
        els.title.textContent = `+${Math.round(n * (1 - Math.pow(1 - k, 3)))} SP`;
      };
      at(450, () => show(els.sub));
      at(1700, () => {
        // coins fly into the wallet
        const w = document.querySelector('#wallet');
        const r = w && w.getBoundingClientRect();
        const target = r && r.width ? { x: r.left + r.width / 2, y: r.top + r.height / 2 } : { x: W - 60, y: 30 };
        for (let i = 0; i < (isReduced() ? 4 : 14); i++) {
          const a = rnd(0, TAU), s = rnd(120, 340);
          const p = P({ vx: Math.cos(a) * s, vy: Math.sin(a) * s - 120, max: 3, size: 9, shape: 'coin', target, wait: 0.25 + i * 0.03 });
          if (i === 0) p.onDie = () => o.onAmount && o.onAmount();
        }
      });
    },

    basic(o, lvl) {
      // rare (1) · epic (2) · legendary (3)
      const cols = cur.t.colors;
      at(0, () => show(els.item, 'pop'));
      at(80, () => {
        ring(cols[0]);
        if (lvl >= 2) setTimeout(() => cur && ring(cols[1], { speed: 700, w: 4 }), 140);
        burst(isReduced() ? 12 : [0, 40, 70, 110][lvl], { shape: lvl >= 2 ? ['dot', 'star'] : 'dot' });
        if (lvl >= 2) confetti(isReduced() ? 10 : 50 + lvl * 25);
        if (lvl >= 3) { cur.shake = 10; flash('rgba(255,180,90,0.5)', 450); cur.rays = { a: 0, target: 0.55, spin: 0, speed: 0.25, count: 14, colors: cols }; }
      });
      at(200, () => show(els.rarity));
      at(330, () => show(els.title));
      at(460, () => show(els.sub));
      cur.tick = (t, dt) => {
        if (lvl >= 3 && Math.random() < dt * 14) P({ x: cx + rnd(-130, 130), y: cy + rnd(-110, 110), max: rnd(0.6, 1.1), size: rnd(1.5, 3), shape: 'star', color: pick(cols), fadeIn: true });
      };
    },

    mythic() {
      const cols = cur.t.colors;
      at(0, () => {
        cur.rays = { a: 0, target: 0.8, spin: 0, speed: 0.35, count: 18, colors: cols };
        burst(isReduced() ? 6 : 24, { min: -10, max: 10, drag: 1, life: 0.6, sMin: 1, sMax: 2 });
      });
      at(260, () => {
        show(els.item, 'pop');
        flash('rgba(255,120,230,0.55)', 600);
        cur.shake = 14;
        ring(cols[0], { w: 8 }); ring(cols[1], { speed: 650, w: 5 }); ring('#ffffff', { speed: 1400, w: 3, life: 0.5 });
        burst(isReduced() ? 16 : 140, { shape: ['dot', 'star', 'streak'], max: 760 });
        confetti(isReduced() ? 12 : 110);
      });
      at(480, () => { els.rarity.textContent = 'MYTHIC'; show(els.rarity); });
      at(620, () => show(els.title));
      at(800, () => show(els.sub));
      at(1500, () => !isReduced() && confetti(60));
      cur.tick = (t, dt) => {
        if (t < 260) return;
        if (Math.random() < dt * 26) P({ x: cx + rnd(-170, 170), y: cy + rnd(-140, 140), max: rnd(0.6, 1.3), size: rnd(1.5, 3.5), shape: 'star', color: pick(cols), fadeIn: true });
      };
    },

    ultra() {
      const cols = cur.t.colors;
      root.classList.add('void');
      cur.hole = { r: 0, target: 64, ease: 1.6, spin: 0 };
      // the whole launcher window spirals into the hole; it comes back when the show closes
      if (!isReduced()) swallow(true);
      at(2300, () => root.classList.remove('swallow'));
      // phase 1: everything gets pulled into a growing black hole
      cur.tick = (t, dt) => {
        if (t < 2300) {
          cur.shake = Math.min(9, t / 260);
          const n = isReduced() ? 1 : Math.round(dt * 260);
          for (let i = 0; i < n; i++) {
            P({ polar: true, pr: Math.hypot(W, H) * rnd(0.32, 0.6), pa: rnd(0, TAU), vr: -rnd(40, 160), va: rnd(1.2, 2.2),
              max: 6, size: rnd(1, 2.6), shape: 'streak', color: pick(cols) });
          }
        } else if (t > 2600) {
          // phase 3: debris keeps orbiting the item
          if (Math.random() < dt * 40) P({ orbit: rnd(120, 200), pa: rnd(0, TAU), va: rnd(0.8, 1.6), max: rnd(1.4, 2.6), size: rnd(1, 2.4), shape: 'dot', color: pick(cols), fadeIn: true });
          if (Math.random() < dt * 6) burst(6, { x: cx + rnd(-60, 60), y: cy + rnd(-60, 60), min: 80, max: 260, life: 0.7, sMin: 1, sMax: 2, shape: 'streak' });
        }
      };
      at(1700, () => { cur.hole.target = 86; cur.hole.ease = 5; });
      // phase 2: collapse + explosion
      at(2300, () => { cur.hole.target = 0; cur.hole.ease = 14; });
      at(2450, () => {
        flash('#ffffff', 900);
        cur.shake = 26;
        cur.hole = null;
        for (const p of cur.parts) if (p.polar) { p.polar = false; const a = rnd(0, TAU), s = rnd(400, 1200); p.vx = Math.cos(a) * s; p.vy = Math.sin(a) * s; p.drag = 0.94; p.max = p.life + rnd(0.5, 1.3); }
        ring('#ffffff', { w: 12, speed: 1800, life: 0.6 }); ring(cols[0], { w: 9 }); ring(cols[1], { w: 7, speed: 650 }); ring(cols[2], { w: 5, speed: 420, life: 1.1 });
        burst(isReduced() ? 30 : 260, { shape: ['streak', 'streak', 'dot', 'star'], min: 200, max: 1300, sMin: 1.5, sMax: 4.5, life: 2 });
        cur.rays = { a: 0, target: 0.9, spin: 0, speed: -0.5, count: 22, colors: cols };
        show(els.item, 'reveal');
        root.classList.add('blast');
      });
      at(2900, () => { els.rarity.textContent = 'ULTRA'; show(els.rarity); });
      at(3100, () => show(els.title));
      at(3350, () => show(els.sub));
      at(3600, () => !isReduced() && confetti(90, cols));
    },

    plus() {
      const cols = cur.t.colors;
      root.classList.add('gold');
      at(0, () => { cur.rays = { a: 0, target: 0.75, spin: 0, speed: 0.18, count: 16, colors: ['#ffc94d', '#fff1b8'] }; });
      at(100, () => show(els.item, 'drop'));
      at(720, () => {
        // the badge lands
        flash('rgba(255,215,110,0.7)', 700);
        cur.shake = 18;
        ring('#fff1b8', { w: 10, speed: 1500 }); ring('#ffc94d', { w: 7 }); ring('#ffae00', { w: 4, speed: 520, life: 1 });
        burst(isReduced() ? 20 : 180, { shape: ['dot', 'star', 'coin'], min: 180, max: 900, g: 260, sMin: 2, sMax: 7, life: 2.2 });
        confetti(isReduced() ? 10 : 70, cols, 'coin');
      });
      at(900, () => { els.rarity.textContent = 'RANK UNLOCKED'; show(els.rarity); });
      at(1000, () => { letters(els.title, 'Welcome to Slime+', 55); show(els.title); });
      at(1900, () => show(els.sub));
      if (!isReduced()) {
        for (let i = 0; i < 9; i++) at(1300 + i * 380, () => firework(rnd(W * 0.12, W * 0.88), rnd(H * 0.12, H * 0.42), pick([cols, ['#ffffff', '#fff1b8'], ['#ffc94d', '#7cff6b']])));
        at(2600, () => confetti(80, cols, 'coin'));
      }
      cur.tick = (t, dt) => {
        if (t > 720 && Math.random() < dt * 18) P({ x: cx + rnd(-150, 150), y: cy + rnd(-130, 130), max: rnd(0.7, 1.3), size: rnd(1.5, 3.5), shape: 'star', color: pick(cols), fadeIn: true });
      };
    },
  };

  /** The Chosen One (the bundle and its pieces): light from above, the triangle and its eye, wings of light. */
  SHOWS.chosen = function chosen() {
    const cols = cur.t.colors;
    root.classList.add('divine');
    cur.divine = { beam: 0, beamTo: 0.18, wings: 0, wingsTo: 0, tri: 0, eye: 0, eyeA: 1, spin: 0, spinSpeed: 0 };
    const d = cur.divine;
    // the whole launcher bows: it sinks, darkens and turns golden while the light comes down
    if (!isReduced()) bless('kneel');
    const feather = (o) => P({ x: rnd(0, W), y: rnd(-60, -10), vx: rnd(-20, 20), vy: rnd(40, 90), g: 0, drag: 1, max: rnd(5, 8), size: rnd(4, 7),
      shape: 'feather', sway: rnd(1.4, 2.4), ph: rnd(0, TAU), fadeIn: true, ...o });
    cur.tick = (t, dt) => {
      if (t < 2700) {
        // light motes drifting up into the beam
        if (Math.random() < dt * (isReduced() ? 6 : 40)) P({ x: cx + rnd(-260, 260), y: H + 10, vx: 0, vy: -rnd(120, 260), g: 0, drag: 1, max: rnd(2, 3.5), size: rnd(1.5, 3), shape: 'dot', color: pick(cols), fadeIn: true });
        cur.shake = t > 1900 ? Math.min(8, (t - 1900) / 90) : 0;
        if (t > 900) d.tri = Math.min(1, (t - 900) / 1300);
        if (t > 1900) d.eye = Math.min(1, (t - 1900) / 450);
      } else {
        if (Math.random() < dt * (isReduced() ? 1.5 : 9)) feather();
        if (Math.random() < dt * 16) P({ x: cx + rnd(-200, 200), y: cy + rnd(-160, 160), max: rnd(0.7, 1.4), size: rnd(1.5, 3.5), shape: 'star', color: pick(cols), fadeIn: true });
      }
    };
    at(400, () => { d.beamTo = 0.45; });
    at(2300, () => { d.beamTo = 1; flash('rgba(255,236,170,0.35)', 500); });
    // the reveal: a blinding flash, the eye closes into the item, wings of light spread
    at(2700, () => {
      flash('#ffffff', 1300);
      cur.shake = 24;
      d.eyeA = 0; d.eye = 0; d.wingsTo = 1; d.beamTo = 0.55; d.spinSpeed = 0.12;
      ring('#ffffff', { w: 12, speed: 1700, life: 0.7 }); ring('#ffd65c', { w: 9 }); ring('#fff6dc', { w: 6, speed: 600, life: 1.2 });
      burst(isReduced() ? 20 : 200, { shape: ['star', 'dot', 'streak'], min: 200, max: 1200, sMin: 1.5, sMax: 4.5, life: 2 });
      for (let i = 0; i < (isReduced() ? 6 : 40); i++) {
        const a = rnd(0, TAU), s = rnd(160, 520);
        P({ vx: Math.cos(a) * s, vy: Math.sin(a) * s, g: 30, drag: 0.94, max: rnd(4, 6.5), size: rnd(4, 7), shape: 'feather', sway: rnd(1.4, 2.4), ph: rnd(0, TAU) });
      }
      cur.rays = { a: 0, target: 0.75, spin: 0, speed: 0.12, count: 24, colors: ['#ffd65c', '#fff6dc', '#ffffff'] };
      show(els.item, 'reveal');
      root.classList.add('blast');
      if (!isReduced()) bless('rise');
    });
    at(3100, () => { els.rarity.textContent = 'THE CHOSEN ONE'; show(els.rarity); });
    at(3300, () => { letters(els.title, els.title.textContent, 50); show(els.title); });
    at(3700, () => show(els.sub));
    // a heartbeat of light every 1.6 s
    for (let k = 0; k < 5; k++) at(4300 + k * 1600, () => { ring('#ffd65c', { w: 5, speed: 600, life: 1 }); d.beamTo = 0.75; setTimeout(() => { if (cur && cur.divine === d) d.beamTo = 0.55; }, 300); });
  };

  // ------------------------------------------------------------------ the ULTRA bundles' own shows

  /** A big black feather with a cold silver rim (rim 0 = no glow, for the small falling ones). */
  function blackFeather(x, y, L, rot, rim = 1) {
    g.save(); g.translate(x, y); g.rotate(rot);
    const w = L * 0.27;
    if (rim > 0) { g.shadowColor = `rgba(200,208,240,${0.7 * rim})`; g.shadowBlur = L * 0.35; }
    const grd = g.createLinearGradient(-w, -L, w, L);
    grd.addColorStop(0, '#30333f'); grd.addColorStop(0.45, '#08090d'); grd.addColorStop(1, '#16182080');
    g.fillStyle = grd;
    g.beginPath(); g.moveTo(0, -L);
    g.bezierCurveTo(w * 1.35, -L * 0.55, w * 1.1, L * 0.35, w * 0.14, L * 0.8);
    g.lineTo(w * 0.05, L * 0.18); g.lineTo(w * 0.55, L * 0.05); // a split in the vane
    g.lineTo(w * 0.02, L * 0.7); g.lineTo(-w * 0.14, L * 0.8);
    g.bezierCurveTo(-w * 1.1, L * 0.35, -w * 1.35, -L * 0.55, 0, -L);
    g.fill();
    g.shadowBlur = 0;
    g.strokeStyle = 'rgba(150,158,190,0.32)'; g.lineWidth = Math.max(0.6, L / 140);
    g.beginPath();
    for (let i = 1; i < 16; i++) {
      const yy = -L + (i / 16) * L * 1.7, ww = w * Math.sin((i / 16) * Math.PI) * 1.05;
      g.moveTo(0, yy); g.quadraticCurveTo(ww * 0.5, yy + L * 0.03, ww, yy + L * 0.11);
      g.moveTo(0, yy); g.quadraticCurveTo(-ww * 0.5, yy + L * 0.03, -ww, yy + L * 0.11);
    }
    g.stroke();
    g.strokeStyle = `rgba(205,210,232,${0.55 + 0.35 * Math.max(rim, 0.3)})`; g.lineWidth = Math.max(1, L / 55);
    g.beginPath(); g.moveTo(0, -L * 0.95); g.quadraticCurveTo(L * 0.03, 0, 0, L * 1.08); g.stroke();
    g.restore();
  }

  /** The text lines of a story told before the reveal: [from, to, text]. */
  function captions(list, t, y, font, color) {
    for (const [a, b, text] of list) {
      if (t < a || t > b) continue;
      const k = Math.min(1, (t - a) / 500, (b - t) / 500);
      g.globalCompositeOperation = 'source-over';
      g.globalAlpha = Math.max(0, k);
      g.font = font; g.textAlign = 'center'; g.textBaseline = 'middle';
      g.shadowColor = 'rgba(0,0,0,0.9)'; g.shadowBlur = 14;
      g.fillStyle = color; g.fillText(text, W / 2, y + (1 - k) * 8);
      g.shadowBlur = 0;
    }
  }

  const reveal = (label, cols) => {
    at(cur.time + 450, () => { els.rarity.textContent = label; show(els.rarity); });
    at(cur.time + 650, () => show(els.title));
    at(cur.time + 900, () => show(els.sub));
    at(cur.time + 1300, () => !isReduced() && confetti(70, cols));
  };

  /**
   * Fallen Angel: the screen goes black. A single black feather glides down out of the dark, rocking slowly from
   * side to side – and the moment it touches the ground everything flashes open.
   */
  SHOWS.fallen = function fallen() {
    const cols = cur.t.colors;
    root.classList.add('abyss');
    const LAND = 4300, x0 = cx + rnd(-50, 50), y0 = -140, y1 = cy + 30;
    let on = true;
    cur.scene = (dt, t) => {
      // a cold, faint light from far above
      const k = Math.min(1, t / LAND);
      g.globalCompositeOperation = 'lighter';
      const beam = g.createRadialGradient(cx, -H * 0.25, 10, cx, -H * 0.25, H * 1.2);
      beam.addColorStop(0, `rgba(140,150,200,${0.08 + 0.1 * k})`); beam.addColorStop(1, 'rgba(0,0,0,0)');
      g.fillStyle = beam; g.fillRect(0, 0, W, H);
    };
    const pos = (t) => {
      const k = Math.min(1, t / LAND), e = k < 0.5 ? 2 * k * k : 1 - Math.pow(-2 * k + 2, 2) / 2;
      const sw = Math.sin(t * 0.0017);
      return { x: x0 + sw * 110 * (1 - k * 0.85), y: y0 + (y1 - y0) * e + Math.abs(Math.cos(t * 0.0017)) * -14 * (1 - k), rot: 0.25 + sw * 0.6 * (1 - k * 0.7) };
    };
    cur.over = (dt, t) => {
      if (!on) return;
      const p = pos(t), pulse = 0.55 + 0.45 * Math.sin(t * 0.004);
      g.globalAlpha = Math.min(1, t / 600);
      // a pale halo so the black feather stands out against the dark
      g.globalCompositeOperation = 'lighter';
      const halo = g.createRadialGradient(p.x, p.y, 10, p.x, p.y, 230);
      halo.addColorStop(0, `rgba(150,160,210,${0.22 * pulse})`); halo.addColorStop(1, 'rgba(0,0,0,0)');
      g.fillStyle = halo; g.beginPath(); g.arc(p.x, p.y, 230, 0, TAU); g.fill();
      g.globalCompositeOperation = 'source-over';
      blackFeather(p.x, p.y, 150, p.rot, 0.6 + 0.4 * pulse);
      g.shadowBlur = 0;
    };
    cur.tick = (t, dt) => {
      if (on) {
        cur.shake = t > LAND - 700 ? (t - LAND + 700) / 140 : 0;
        // ash drifting in the dark, silver dust shed by the feather
        if (Math.random() < dt * (isReduced() ? 4 : 22)) P({ x: rnd(0, W), y: -10, vx: rnd(-12, 12), vy: rnd(18, 50), g: 0, drag: 1, max: rnd(6, 9), size: rnd(0.7, 1.6), shape: 'dot', color: '#4a4e62', fadeIn: true });
        if (Math.random() < dt * 14) { const p = pos(t); P({ x: p.x + rnd(-20, 20), y: p.y + rnd(-40, 40), vx: rnd(-10, 10), vy: rnd(-20, 10), g: 0, drag: 0.98, max: rnd(1, 2), size: rnd(0.8, 1.8), shape: 'dot', color: '#c9d0e6', fadeIn: true }); }
      } else {
        if (Math.random() < dt * (isReduced() ? 1.5 : 7)) P({ x: rnd(0, W), y: rnd(-60, -10), vx: rnd(-20, 20), vy: rnd(40, 90), g: 0, drag: 1, max: rnd(5, 8), size: rnd(4, 7), shape: 'dfeather', sway: rnd(1.4, 2.4), ph: rnd(0, TAU), fadeIn: true });
        if (Math.random() < dt * 14) P({ x: cx + rnd(-200, 200), y: cy + rnd(-160, 160), max: rnd(0.7, 1.4), size: rnd(1.5, 3.2), shape: 'star', color: pick(cols), fadeIn: true });
      }
    };
    at(LAND, () => {
      on = false;
      flash('#ffffff', 1700);
      cur.shake = 32;
      root.classList.add('blast');
      ring('#ffffff', { w: 14, speed: 2100, life: 0.7 }); ring('#c9d0e6', { w: 9 }); ring('#8a7cff', { w: 6, speed: 600, life: 1.2 });
      burst(isReduced() ? 20 : 240, { shape: ['streak', 'streak', 'dot', 'star'], colors: ['#ffffff', '#c9d0e6', '#8a7cff'], min: 250, max: 1450, sMin: 1.5, sMax: 4.5, life: 2 });
      for (let i = 0; i < (isReduced() ? 8 : 55); i++) {
        const a = rnd(0, TAU), s = rnd(200, 760);
        P({ vx: Math.cos(a) * s, vy: Math.sin(a) * s, g: 40, drag: 0.93, max: rnd(4, 7), size: rnd(4, 8), shape: 'dfeather', sway: rnd(1.2, 2.2), ph: rnd(0, TAU) });
      }
      cur.rays = { a: 0, target: 0.7, spin: 0, speed: -0.1, count: 20, colors: ['#c9d0e6', '#8a7cff', '#ffffff'] };
      show(els.item, 'reveal');
      reveal('ULTRA', cols);
    });
  };

  /**
   * Phoenix: a whole city burning at night. A phoenix circles over the flames, then turns and dives straight
   * at you – it fills the screen and everything explodes in fire.
   */
  SHOWS.phoenix = function phoenix() {
    const cols = cur.t.colors, fire = ['#ff6a1c', '#ffb347', '#ff3b1c', '#ffd27a'];
    root.classList.add('inferno');
    const DIVE = 3500, BOOM = 4700;
    const skyline = (minH, maxH, windows) => {
      const out = [];
      for (let x = -30; x < W + 30;) {
        const w = rnd(34, 96), h = rnd(H * minH, H * maxH), b = { x, w, h, spire: Math.random() < 0.18, burning: Math.random() < 0.55, win: [] };
        if (windows) for (let yy = H - h + 10; yy < H - 12; yy += 20) for (let xx = x + 6; xx < x + w - 10; xx += 14) if (Math.random() < 0.38) b.win.push([xx, yy, rnd(0, TAU), rnd(0.004, 0.02)]);
        out.push(b);
        x += w + rnd(-4, 8);
      }
      return out;
    };
    const back = skyline(0.3, 0.55, false), front = skyline(0.14, 0.4, true);
    const burning = front.filter((b) => b.burning).concat(back.filter((b) => b.burning));
    let dim = 1, dimTo = 1, bird = true;
    cur.scene = (dt, t) => {
      dim += (dimTo - dim) * Math.min(1, dt * 2);
      const fl = 0.85 + 0.15 * Math.sin(t * 0.013) * Math.sin(t * 0.0071);
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = dim;
      const sky = g.createLinearGradient(0, 0, 0, H);
      sky.addColorStop(0, '#0d0206'); sky.addColorStop(0.42, '#3d0907'); sky.addColorStop(0.78, `rgb(${210 * fl | 0},${70 * fl | 0},18)`); sky.addColorStop(1, '#ffb347');
      g.fillStyle = sky; g.fillRect(0, 0, W, H);
      g.fillStyle = '#3a0b08';
      for (const b of back) g.fillRect(b.x, H - b.h, b.w, b.h);
      const glow = g.createLinearGradient(0, H * 0.5, 0, H);
      glow.addColorStop(0, 'rgba(255,90,20,0)'); glow.addColorStop(1, `rgba(255,120,30,${0.6 * fl})`);
      g.fillStyle = glow; g.fillRect(0, H * 0.5, W, H * 0.5);
      g.fillStyle = '#090202';
      for (const b of front) {
        g.fillRect(b.x, H - b.h, b.w, b.h);
        if (b.spire) { g.beginPath(); g.moveTo(b.x + b.w * 0.3, H - b.h); g.lineTo(b.x + b.w / 2, H - b.h - 56); g.lineTo(b.x + b.w * 0.7, H - b.h); g.fill(); }
      }
      g.globalCompositeOperation = 'lighter';
      for (const b of front) for (const [x, y, ph, sp] of b.win) {
        g.globalAlpha = dim * (0.45 + 0.55 * Math.abs(Math.sin(t * sp + ph)));
        g.fillStyle = Math.sin(ph * 7) > 0 ? '#ff8a2a' : '#ffc45a';
        g.fillRect(x, y, 6, 9);
      }
      // the fire along the street
      g.globalAlpha = dim;
      const street = g.createLinearGradient(0, H - 70, 0, H);
      street.addColorStop(0, 'rgba(255,90,20,0)'); street.addColorStop(1, `rgba(255,160,60,${0.7 * fl})`);
      g.fillStyle = street; g.fillRect(0, H - 70, W, 70);
    };
    // where the phoenix is: circling over the city, then diving at the screen
    const loop = (t) => {
      const k = Math.max(0, (t - 150) / (DIVE - 150)), th = Math.PI + k * TAU * 0.85, r = W * (0.62 - 0.22 * Math.min(1, k * 2.2));
      return { x: cx + Math.cos(th) * r, y: H * 0.3 + Math.sin(th) * H * 0.15 };
    };
    const where = (t) => {
      if (t < DIVE) {
        const a = loop(t), b = loop(t + 20);
        return { ...a, s: 0.5, ang: Math.atan2(b.y - a.y, b.x - a.x) + Math.PI / 2, flap: t * 0.012 };
      }
      const k = Math.min(1, (t - DIVE) / (BOOM - DIVE)), a = loop(DIVE), b = loop(DIVE + 20), e = 1 - Math.pow(1 - k, 2);
      const ang0 = Math.atan2(b.y - a.y, b.x - a.x) + Math.PI / 2;
      let da = -ang0; da = Math.atan2(Math.sin(da), Math.cos(da)); // turn to face you the short way
      return { x: a.x + (cx - a.x) * e, y: a.y + (cy - a.y) * e, s: 0.5 + 10 * Math.pow(k, 2.6), ang: ang0 + da * Math.min(1, k * 2), flap: t * 0.02 };
    };
    function drawPhoenix(p) {
      g.save(); g.translate(p.x, p.y); g.rotate(p.ang); g.scale(p.s, p.s);
      g.globalCompositeOperation = 'lighter'; g.globalAlpha = 1;
      const gl = g.createRadialGradient(0, 0, 2, 0, 0, 120);
      gl.addColorStop(0, 'rgba(255,230,140,0.9)'); gl.addColorStop(0.3, 'rgba(255,110,30,0.45)'); gl.addColorStop(1, 'rgba(255,40,0,0)');
      g.fillStyle = gl; g.beginPath(); g.arc(0, 0, 120, 0, TAU); g.fill();
      // tail: long streams of flame
      for (const [tx, len, w] of [[-14, 95, 7], [0, 120, 9], [14, 95, 7], [-26, 70, 5], [26, 70, 5]]) {
        const sw = Math.sin(p.flap * 0.7 + tx) * 8;
        const grd = g.createLinearGradient(0, 10, 0, 10 + len);
        grd.addColorStop(0, 'rgba(255,220,120,0.95)'); grd.addColorStop(0.5, 'rgba(255,100,20,0.6)'); grd.addColorStop(1, 'rgba(255,30,0,0)');
        g.fillStyle = grd;
        g.beginPath(); g.moveTo(-w / 2, 10); g.quadraticCurveTo(tx * 0.6 + sw, 10 + len * 0.5, tx + sw * 1.5, 10 + len); g.quadraticCurveTo(tx * 0.6 + sw + w, 10 + len * 0.5, w / 2, 10); g.fill();
      }
      // wings
      const lift = Math.sin(p.flap);
      for (const side of [-1, 1]) {
        const tipX = side * (100 - 12 * Math.abs(lift)), tipY = -18 - lift * 48;
        const grd = g.createLinearGradient(0, 0, tipX, tipY);
        grd.addColorStop(0, 'rgba(255,240,170,1)'); grd.addColorStop(0.45, 'rgba(255,140,30,0.95)'); grd.addColorStop(1, 'rgba(255,40,10,0.55)');
        g.fillStyle = grd;
        g.beginPath(); g.moveTo(side * 6, -10);
        g.quadraticCurveTo(side * 50, -40 - lift * 30, tipX, tipY);
        for (let i = 1; i <= 5; i++) { // the feathered back edge
          const k = i / 5, fx = tipX + (side * 12 - tipX) * k, fy = tipY + (14 - tipY) * k;
          g.quadraticCurveTo(fx + side * 6, fy + 16, fx, fy + 4);
        }
        g.lineTo(side * 6, 12); g.closePath(); g.fill();
      }
      g.fillStyle = '#fff4c8';
      g.beginPath(); g.ellipse(0, 0, 9, 24, 0, 0, TAU); g.fill();
      g.beginPath(); g.arc(0, -26, 8, 0, TAU); g.fill();
      g.fillStyle = 'rgba(255,170,40,0.9)';
      for (const c of [-5, 0, 5]) { g.beginPath(); g.moveTo(c - 3, -32); g.quadraticCurveTo(c * 1.8, -48, c * 2.2 + Math.sin(p.flap + c) * 2, -54); g.quadraticCurveTo(c * 1.2 + 3, -44, c + 3, -32); g.fill(); }
      g.restore();
    }
    cur.over = (dt, t) => { if (bird) drawPhoenix(where(t)); };
    cur.tick = (t, dt) => {
      // flames on the rooftops, embers and smoke going up
      const n = isReduced() ? 1 : Math.round(dt * (bird ? 220 : 120));
      for (let i = 0; i < n; i++) {
        const b = pick(burning), x = b.x + rnd(0, b.w), y = H - b.h;
        P({ x, y: y + rnd(-3, 6), vx: rnd(-25, 25), vy: -rnd(50, 170), g: -30, drag: 0.97, max: rnd(0.4, 1), size: rnd(3, 8), shape: 'dot', color: pick(fire) });
      }
      if (Math.random() < dt * (isReduced() ? 3 : 16)) { const b = pick(burning); P({ x: b.x + rnd(0, b.w), y: H - b.h - 10, vx: rnd(-15, 25), vy: -rnd(30, 60), g: -6, drag: 0.995, max: rnd(3, 5), size: rnd(18, 34), shape: 'smoke' }); }
      if (Math.random() < dt * 30) P({ x: rnd(0, W), y: H + 5, vx: rnd(-30, 30), vy: -rnd(80, 220), g: 0, drag: 0.995, max: rnd(2.5, 5), size: rnd(0.8, 2), shape: 'dot', color: pick(fire), sway: rnd(1, 3), ph: rnd(0, TAU) });
      if (bird) {
        const p = where(t);
        for (let i = 0; i < (isReduced() ? 1 : 5); i++) P({ x: p.x + rnd(-14, 14) * p.s, y: p.y + rnd(0, 30) * p.s, vx: rnd(-40, 40), vy: rnd(-20, 60), g: 0, drag: 0.94, max: rnd(0.4, 0.9), size: rnd(2, 5) * Math.min(3, p.s * 1.6), shape: 'dot', color: pick(fire) });
        cur.shake = t > DIVE ? Math.min(14, (t - DIVE) / 70) : 0;
      } else {
        if (Math.random() < dt * 14) P({ x: cx + rnd(-200, 200), y: cy + rnd(-160, 160), max: rnd(0.7, 1.3), size: rnd(1.5, 3.2), shape: 'star', color: pick(cols), fadeIn: true });
      }
    };
    at(BOOM, () => {
      bird = false; dimTo = 0.35;
      flash('#fff2c0', 1700);
      cur.shake = 36;
      root.classList.add('blast');
      ring('#ffffff', { w: 16, speed: 2200, life: 0.7 }); ring('#ffd27a', { w: 11 }); ring('#ff6a1c', { w: 8, speed: 650, life: 1.2 }); ring('#ff2a1c', { w: 5, speed: 420, life: 1.4 });
      burst(isReduced() ? 30 : 340, { shape: ['dot', 'dot', 'streak', 'star'], colors: fire.concat('#ffffff'), min: 250, max: 1600, sMin: 2, sMax: 7, life: 2.2, drag: 0.94 });
      for (let i = 0; i < (isReduced() ? 6 : 36); i++) {
        const a = rnd(0, TAU), s = rnd(160, 560);
        P({ vx: Math.cos(a) * s, vy: Math.sin(a) * s, g: 30, drag: 0.94, max: rnd(4, 6.5), size: rnd(4, 7), shape: 'feather', sway: rnd(1.4, 2.4), ph: rnd(0, TAU) });
      }
      cur.rays = { a: 0, target: 0.85, spin: 0, speed: 0.2, count: 22, colors: fire };
      show(els.item, 'reveal');
      reveal('ULTRA', cols);
    });
  };

  /**
   * Frost Dragon: the screen freezes over with ice crystals. Click it five times – every hit cracks it more – and
   * on the fifth it shatters and the bundle is yours.
   */
  SHOWS.frost = function frost() {
    const cols = cur.t.colors, HITS = 5, READY = 1200, c = cur;
    root.classList.add('frost');
    let hits = 0, ice = 0, iceTo = 1, broken = false, wobble = 0;
    // frost ferns growing in from every edge
    const segs = [];
    const grow = (x, y, a, len, depth, o) => {
      const x2 = x + Math.cos(a) * len, y2 = y + Math.sin(a) * len, o2 = o + len / 320;
      segs.push([x, y, x2, y2, o, o2]);
      for (let i = 1; i <= 3; i++) {
        const k = i / 4, sx = x + (x2 - x) * k, sy = y + (y2 - y) * k, sl = len * 0.36 * (1 - k * 0.5), so = o + (len * k) / 320;
        for (const s of [-1, 1]) segs.push([sx, sy, sx + Math.cos(a + s) * sl, sy + Math.sin(a + s) * sl, so, so + sl / 320]);
      }
      if (depth <= 0) return;
      grow(x2, y2, a + rnd(-0.45, 0.45), len * rnd(0.62, 0.85), depth - 1, o2);
      if (Math.random() < 0.55) grow(x2, y2, a + pick([-1, 1]) * rnd(0.5, 0.9), len * rnd(0.45, 0.7), depth - 2, o2);
    };
    for (let x = rnd(0, 60); x < W; x += rnd(60, 110)) { grow(x, -2, Math.PI / 2 + rnd(-0.4, 0.4), rnd(40, 95), 3, 0); grow(x, H + 2, -Math.PI / 2 + rnd(-0.4, 0.4), rnd(40, 95), 3, 0); }
    for (let y = rnd(0, 60); y < H; y += rnd(60, 110)) { grow(-2, y, rnd(-0.4, 0.4), rnd(40, 95), 3, 0); grow(W + 2, y, Math.PI + rnd(-0.4, 0.4), rnd(40, 95), 3, 0); }
    const cracks = [];
    const crack = (x, y) => {
      const n = 6 + hits * 2;
      for (let i = 0; i < n; i++) {
        let a = (i / n) * TAU + rnd(-0.3, 0.3), px = x, py = y;
        const pts = [[px, py]], L = rnd(70, 140) + hits * 70;
        for (let d = 0; d < L;) {
          const st = rnd(12, 30);
          d += st; a += rnd(-0.35, 0.35); px += Math.cos(a) * st; py += Math.sin(a) * st;
          pts.push([px, py]);
          if (Math.random() < 0.16) {
            let ba = a + pick([-1, 1]) * rnd(0.5, 1), bx = px, by = py;
            const b = [[bx, by]];
            for (let j = 0; j < 4; j++) { const s2 = rnd(10, 24); bx += Math.cos(ba) * s2; by += Math.sin(ba) * s2; ba += rnd(-0.4, 0.4); b.push([bx, by]); }
            cracks.push({ pts: b, born: c.time });
          }
        }
        cracks.push({ pts, born: c.time });
      }
      const ringPts = [];
      for (let i = 0; i <= 12; i++) { const a = (i / 12) * TAU, r = 18 + hits * 6 + rnd(-5, 5); ringPts.push([x + Math.cos(a) * r, y + Math.sin(a) * r]); }
      cracks.push({ pts: ringPts, born: c.time });
    };
    cur.scene = (dt, t) => {
      ice += (iceTo - ice) * Math.min(1, dt * (broken ? 9 : 1.6));
      if (ice < 0.01) return;
      // the frosted glass
      g.globalCompositeOperation = 'source-over';
      const R = Math.max(W, H);
      const v = g.createRadialGradient(cx, cy, Math.min(W, H) * 0.2, cx, cy, R * 0.75);
      v.addColorStop(0, `rgba(170,215,255,${0.1 * ice})`); v.addColorStop(1, `rgba(215,240,255,${0.6 * ice})`);
      g.fillStyle = v; g.fillRect(0, 0, W, H);
      // the ferns, drawn as far as they have grown
      const p = Math.min(1.25, t / READY * 1.25) * ice;
      g.beginPath();
      for (const [x1, y1, x2, y2, o1, o2] of segs) {
        if (o1 >= p) continue;
        const k = Math.min(1, (p - o1) / (o2 - o1));
        g.moveTo(x1, y1); g.lineTo(x1 + (x2 - x1) * k, y1 + (y2 - y1) * k);
      }
      g.lineCap = 'round';
      g.strokeStyle = `rgba(150,215,255,${0.35 * ice})`; g.lineWidth = 3.5; g.stroke();
      g.strokeStyle = `rgba(245,252,255,${0.85 * ice})`; g.lineWidth = 1.1; g.stroke();
      // the cracks, each one running out from the hit
      g.beginPath();
      for (const cr of cracks) {
        const n = Math.min(cr.pts.length, 2 + Math.floor((t - cr.born) / 14));
        cr.pts.slice(0, n).forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y)));
      }
      g.strokeStyle = `rgba(120,200,255,${0.5 * ice})`; g.lineWidth = 4; g.stroke();
      g.strokeStyle = `rgba(255,255,255,${0.95 * ice})`; g.lineWidth = 1.4; g.stroke();
      // what to do
      if (!broken && t > READY) {
        const pulse = 0.75 + 0.25 * Math.sin(t * 0.006);
        g.globalAlpha = Math.min(1, (t - READY) / 400);
        g.font = `800 ${22 + wobble * 6}px "Segoe UI", sans-serif`; g.textAlign = 'center'; g.textBaseline = 'middle';
        g.shadowColor = 'rgba(0,40,80,0.9)'; g.shadowBlur = 16;
        g.fillStyle = `rgba(235,248,255,${pulse})`;
        g.fillText(hits ? `${HITS - hits} MORE!` : 'CLICK TO BREAK THE ICE', W / 2, H * 0.84);
        g.shadowBlur = 0;
        for (let i = 0; i < HITS; i++) {
          g.fillStyle = i < hits ? '#ffffff' : 'rgba(180,225,255,0.35)';
          g.beginPath(); g.arc(W / 2 + (i - 2) * 26, H * 0.84 + 32, i < hits ? 7 : 6, 0, TAU); g.fill();
        }
        wobble *= Math.pow(0.85, dt * 60);
      }
    };
    cur.tick = (t, dt) => {
      if (!broken) {
        if (Math.random() < dt * 10) { const e = Math.random() < 0.5; P({ x: e ? pick([rnd(0, 120), W - rnd(0, 120)]) : rnd(0, W), y: e ? rnd(0, H) : pick([rnd(0, 100), H - rnd(0, 100)]), max: rnd(0.6, 1.2), size: rnd(1.2, 2.6), shape: 'star', color: pick(cols), fadeIn: true }); }
      } else {
        if (Math.random() < dt * (isReduced() ? 6 : 40)) P({ x: rnd(0, W), y: -10, vx: rnd(-25, 25), vy: rnd(50, 120), g: 0, drag: 1, max: rnd(5, 8), size: rnd(1, 2.6), shape: 'dot', color: '#ffffff', sway: rnd(1, 2.5), ph: rnd(0, TAU), fadeIn: true });
        if (Math.random() < dt * 14) P({ x: cx + rnd(-200, 200), y: cy + rnd(-160, 160), max: rnd(0.7, 1.3), size: rnd(1.5, 3.2), shape: 'star', color: pick(cols), fadeIn: true });
      }
    };
    at(250, () => { show(els.item, 'pop'); els.item.classList.add('frozen'); });
    const shardPts = () => { const n = 3 + ((Math.random() * 3) | 0), out = []; for (let i = 0; i < n; i++) { const a = (i / n) * TAU + rnd(-0.4, 0.4), r = rnd(0.5, 1.2); out.push([Math.cos(a) * r, Math.sin(a) * r]); } return out; };
    cur.onClick = (e) => {
      if (broken || c.time < READY) return;
      hits++;
      wobble = 1;
      const x = e.clientX ?? cx, y = e.clientY ?? cy;
      crack(x, y);
      cur.shake = 6 + hits * 4;
      flash('rgba(210,240,255,0.4)', 220);
      for (let i = 0; i < (isReduced() ? 4 : 14 + hits * 4); i++) { const a = rnd(0, TAU), s = rnd(120, 420); P({ x, y, vx: Math.cos(a) * s, vy: Math.sin(a) * s - 120, g: 1200, drag: 0.99, max: rnd(0.6, 1.1), size: rnd(3, 8), shape: 'shard', pts: shardPts(), vr: rnd(-14, 14) }); }
      els.item.animate([{ translate: '0 0' }, { translate: `${rnd(-8, 8)}px ${rnd(-6, 6)}px` }, { translate: '0 0' }], { duration: 180 });
      if (window.sfx && window.sfx.hit) window.sfx.hit(hits < HITS ? 'crack' : 'shatter', hits);
      if (hits >= HITS) shatter();
    };
    function shatter() {
      broken = true; iceTo = 0; cur.onClick = null; cracks.length = 0;
      const t0 = c.time;
      flash('#ffffff', 1500);
      cur.shake = 34;
      root.classList.add('blast');
      for (let i = 0; i < (isReduced() ? 30 : 200); i++) {
        const x = rnd(0, W), y = rnd(0, H), a = Math.atan2(y - cy, x - cx) + rnd(-0.4, 0.4), s = rnd(300, 1150);
        P({ x, y, vx: Math.cos(a) * s, vy: Math.sin(a) * s - 220, g: 1500, drag: 0.985, max: rnd(1.2, 2.3), size: rnd(8, 30), shape: 'shard', pts: shardPts(), vr: rnd(-12, 12) });
      }
      ring('#ffffff', { w: 14, speed: 2100, life: 0.7 }); ring('#7fd3ff', { w: 9 }); ring('#d8f4ff', { w: 6, speed: 600, life: 1.2 });
      burst(isReduced() ? 20 : 200, { shape: ['star', 'dot', 'streak'], colors: ['#ffffff', '#d8f4ff', '#7fd3ff'], min: 200, max: 1300, sMin: 1.5, sMax: 4.5, life: 2 });
      cur.rays = { a: 0, target: 0.75, spin: 0, speed: 0.12, count: 20, colors: ['#7fd3ff', '#d8f4ff', '#ffffff'] };
      els.item.classList.remove('frozen');
      show(els.item, 'reveal');
      reveal('ULTRA', cols);
      at(t0 + 900, () => { c.closable = true; show(els.hint); });
      at(t0 + 8500, () => cur === c && close());
    }
  };

  /**
   * Knight: the sun goes down behind a lone hill. The last knight stands there with his sword planted in the
   * ground; he sinks to his knee, falls, and his light flows into the sword – the buyer is his successor.
   */
  SHOWS.knight = function knight() {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const KNEEL = 2300, FALL = 3700, REVEAL = 5700;
    const gy = H * 0.76, kx = cx - 20, ky = gy - 52, sx = kx + 38;
    const p1 = rnd(0, TAU), p2 = rnd(0, TAU);
    const stars = Array.from({ length: 110 }, () => [rnd(0, W), rnd(0, H * 0.6), rnd(0.5, 1.6), rnd(0, TAU)]);
    let dim = 1, dimTo = 1, glow = 0, glowTo = 0, soul = 1;
    const mix = (a, b, k) => a.map((v, i) => Math.round(v + (b[i] - v) * k)).join(',');
    const hill = (x) => gy + 18 - 70 * Math.exp(-Math.pow((x - kx) / (W * 0.15), 2)) + 6 * Math.sin(x * 0.02 + p2);
    function drawKnight(t) {
      const k = Math.min(1, Math.max(0, (t - KNEEL) / 800)), e = k * k * (3 - 2 * k);
      const f = Math.min(1, Math.max(0, (t - FALL) / 900)), ef = f * f;
      const L = (a, b) => a + (b - a) * e;
      const hip = [L(0, -2), L(-50, -30)], sh = [L(0, 6), L(-90, -68)];
      const legs = [[[-5, -25], [-7, 0]], [[5, -25], [7, 0]]];
      const kneel = [[[-17, -26], [-19, 0]], [[8, -2], [28, 0]]];
      g.save(); g.translate(kx, ky);
      g.rotate(-ef * 1.45);
      g.globalAlpha = dim * soul;
      g.strokeStyle = g.fillStyle = '#07040a'; g.lineCap = 'round'; g.lineJoin = 'round';
      // the cape, moving in the wind
      const wv = Math.sin(t * 0.004) * 6;
      g.beginPath(); g.moveTo(sh[0] - 6, sh[1] + 2);
      g.quadraticCurveTo(sh[0] - 34 + wv, (sh[1] + hip[1]) / 2, -40 + wv * 1.6, hip[1] + 26);
      g.lineTo(-18 + wv, hip[1] + 20); g.lineTo(hip[0] - 4, hip[1]); g.closePath(); g.fill();
      g.lineWidth = 10;
      for (let i = 0; i < 2; i++) {
        const kn = [L(legs[i][0][0], kneel[i][0][0]), L(legs[i][0][1], kneel[i][0][1])], ft = [L(legs[i][1][0], kneel[i][1][0]), L(legs[i][1][1], kneel[i][1][1])];
        g.beginPath(); g.moveTo(hip[0] + (i ? 4 : -4), hip[1]); g.lineTo(...kn); g.lineTo(...ft); g.stroke();
      }
      // body and armour
      g.lineWidth = 20; g.beginPath(); g.moveTo(...hip); g.lineTo(sh[0], sh[1] + 6); g.stroke();
      g.beginPath(); g.ellipse(sh[0], sh[1] + 4, 14, 8, 0, 0, TAU); g.fill(); // pauldrons
      // helmet with plume
      const hx = sh[0] + 2, hy = sh[1] - 15;
      g.beginPath(); g.arc(hx, hy, 10, 0, TAU); g.fill();
      g.fillRect(hx - 10, hy - 2, 20, 10);
      g.beginPath(); g.moveTo(hx - 2, hy - 9);
      g.quadraticCurveTo(hx - 18 + wv, hy - 26, hx - 34 + wv * 1.5, hy - 12);
      g.quadraticCurveTo(hx - 18 + wv, hy - 16, hx + 4, hy - 7); g.fill();
      // the arm resting on the sword's pommel (it lets go as he falls)
      const hand = f > 0 ? [sh[0] + 22, sh[1] + 22] : [sx - kx, L(-84, -76)];
      g.lineWidth = 8; g.beginPath(); g.moveTo(sh[0] + 4, sh[1] + 4); g.lineTo((sh[0] + hand[0]) / 2 + 2, (sh[1] + hand[1]) / 2 + 10); g.lineTo(...hand); g.stroke();
      // rim light from the setting sun
      g.globalCompositeOperation = 'lighter';
      g.strokeStyle = `rgba(255,150,70,${0.35 * dim * soul})`; g.lineWidth = 1.5;
      g.beginPath(); g.arc(hx, hy, 10, Math.PI * 0.8, Math.PI * 1.5); g.stroke();
      g.restore();
    }
    function drawSword() {
      g.save();
      g.globalAlpha = dim;
      if (glow > 0.01) {
        g.globalCompositeOperation = 'lighter';
        const gr = g.createRadialGradient(sx, ky - 40, 4, sx, ky - 40, 40 + 160 * glow);
        gr.addColorStop(0, `rgba(255,236,170,${0.9 * glow})`); gr.addColorStop(1, 'rgba(232,184,74,0)');
        g.fillStyle = gr; g.beginPath(); g.arc(sx, ky - 40, 40 + 160 * glow, 0, TAU); g.fill();
      }
      g.globalCompositeOperation = 'source-over';
      g.fillStyle = glow > 0.05 ? `rgb(${mix([10, 6, 12], [255, 236, 170], glow)})` : '#0a060c';
      g.beginPath(); g.moveTo(sx - 3.5, ky - 70); g.lineTo(sx + 3.5, ky - 70); g.lineTo(sx + 2.5, ky + 6); g.lineTo(sx, ky + 12); g.lineTo(sx - 2.5, ky + 6); g.fill();
      g.fillRect(sx - 14, ky - 74, 28, 5);
      g.fillRect(sx - 2.5, ky - 88, 5, 15);
      g.beginPath(); g.arc(sx, ky - 90, 4.5, 0, TAU); g.fill();
      g.restore();
    }
    cur.scene = (dt, t) => {
      dim += (dimTo - dim) * Math.min(1, dt * 1.6);
      glow += (glowTo - glow) * Math.min(1, dt * 2);
      const s = Math.min(1, t / 6500);
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1;
      const sky = g.createLinearGradient(0, 0, 0, gy);
      sky.addColorStop(0, `rgb(${mix([58, 34, 96], [8, 5, 22], s)})`);
      sky.addColorStop(0.55, `rgb(${mix([255, 128, 60], [86, 22, 58], s)})`);
      sky.addColorStop(1, `rgb(${mix([255, 214, 130], [255, 92, 44], s)})`);
      g.fillStyle = sky; g.fillRect(0, 0, W, H);
      if (s > 0.4) {
        g.fillStyle = '#ffffff';
        for (const [x, y, r, ph] of stars) { g.globalAlpha = Math.min(1, (s - 0.4) * 1.8) * (0.5 + 0.5 * Math.sin(t * 0.002 + ph)) * 0.8; g.fillRect(x, y, r, r); }
        g.globalAlpha = 1;
      }
      // the sun going down
      const sy = H * 0.36 + s * (gy - H * 0.36 + 70);
      g.globalCompositeOperation = 'lighter';
      const sg = g.createRadialGradient(cx + 120, sy, 20, cx + 120, sy, 420);
      sg.addColorStop(0, `rgba(255,190,110,${0.75 * (1 - s * 0.6)})`); sg.addColorStop(1, 'rgba(255,90,40,0)');
      g.fillStyle = sg; g.fillRect(0, 0, W, H);
      g.globalCompositeOperation = 'source-over';
      const disc = g.createLinearGradient(0, sy - 66, 0, sy + 66);
      disc.addColorStop(0, '#fff3c0'); disc.addColorStop(1, '#ff8a3c');
      g.fillStyle = disc; g.beginPath(); g.arc(cx + 120, sy, 66, 0, TAU); g.fill();
      // far hills, then the knight's hill
      g.fillStyle = `rgb(${mix([92, 38, 52], [34, 14, 30], s)})`;
      g.beginPath(); g.moveTo(0, H);
      for (let x = 0; x <= W + 20; x += 20) g.lineTo(x, gy - 34 - 24 * Math.sin(x * 0.004 + p1) - 14 * Math.sin(x * 0.011 + p2));
      g.lineTo(W, H); g.fill();
      g.fillStyle = '#0a0509';
      g.beginPath(); g.moveTo(0, H);
      for (let x = 0; x <= W + 10; x += 10) g.lineTo(x, hill(x));
      g.lineTo(W, H); g.fill();
      g.globalAlpha = dim;
      g.fillStyle = 'rgba(0,0,0,0)';
      if (soul > 0.01) drawKnight(t);
      drawSword();
      if (dim < 1) { g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1 - dim; g.fillStyle = '#05030a'; g.fillRect(0, 0, W, H); }
      captions([[500, 3100, 'At sunset, the last knight made his final stand…'], [3300, 5500, '…and with his last breath, he chose his successor.']],
        t, H * 0.15, 'italic 600 26px Georgia, "Times New Roman", serif', '#ffe9c4');
    };
    cur.tick = (t, dt) => {
      if (t > FALL + 300 && t < REVEAL) {
        soul = Math.max(0, 1 - (t - FALL - 300) / 1300);
        glowTo = Math.min(1, (t - FALL) / 1800);
        // his light rises out of him into the sword
        if (soul > 0 && Math.random() < dt * (isReduced() ? 10 : 70)) {
          P({ x: kx + rnd(-50, 10), y: ky - rnd(0, 50), vx: rnd(-40, 40), vy: -rnd(20, 80), max: 3, size: rnd(1.5, 3), shape: 'dot', color: pick(cols), target: { x: sx, y: ky - 50 }, wait: rnd(0.2, 0.5) });
        }
      }
      if (t > REVEAL) {
        if (Math.random() < dt * 30) P({ x: rnd(0, W), y: H + 5, vx: rnd(-20, 20), vy: -rnd(60, 160), g: 0, drag: 0.995, max: rnd(3, 5), size: rnd(0.8, 2), shape: 'dot', color: pick(cols), sway: rnd(1, 3), ph: rnd(0, TAU) });
        if (Math.random() < dt * 14) P({ x: cx + rnd(-200, 200), y: cy + rnd(-160, 160), max: rnd(0.7, 1.3), size: rnd(1.5, 3.2), shape: 'star', color: pick(cols), fadeIn: true });
      }
    };
    at(KNEEL + 700, () => { cur.shake = 6; burst(isReduced() ? 4 : 18, { x: kx - 10, y: ky, colors: ['#3a2a2a', '#6a4a3a'], min: 40, max: 160, g: 400, life: 0.8, sMin: 1, sMax: 2.5 }); });
    at(FALL + 800, () => { cur.shake = 10; });
    at(REVEAL, () => {
      dimTo = 0.4; glowTo = 1;
      flash('#fff3d0', 1600);
      cur.shake = 28;
      root.classList.add('blast');
      ring('#ffffff', { w: 14, speed: 2000, life: 0.7 }); ring('#ffd98a', { w: 9 }); ring('#e8b84a', { w: 6, speed: 600, life: 1.2 });
      burst(isReduced() ? 20 : 220, { shape: ['star', 'dot', 'streak'], min: 200, max: 1300, sMin: 1.5, sMax: 4.5, life: 2 });
      cur.rays = { a: 0, target: 0.75, spin: 0, speed: 0.1, count: 24, colors: ['#e8b84a', '#ffd98a', '#fff3d0'] };
      show(els.item, 'reveal');
      reveal('THE SUCCESSOR', cols);
    });
  };

  /**
   * Shinigami: you look down at an open notebook on a dark desk by candlelight. A hand writes YOUR Minecraft name into
   * it, letter by letter. The moment the name stands there a heartbeat starts – slower, weaker – and stops. The
   * screen goes black. A breath of silence – then everything explodes in red and black, and the cosmetics are yours.
   * The timeline (shinTiming) depends on the name's length; sfx.js plays the same timeline.
   */
  function shinTiming(name) {
    const n = Math.max(1, [...name].length);
    const write0 = 1500, per = Math.max(150, Math.min(320, 3000 / n)), writeEnd = write0 + n * per;
    const hb = writeEnd + 550, beats = [hb, hb + 900, hb + 1950, hb + 3300];
    const black = hb + 3800, boom = black + 1300;
    return { n, write0, per, writeEnd, beats, black, boom };
  }

  SHOWS.shinigami = function shinigami(o) {
    const c = cur, cols = cur.t.colors, T = o.timing, name = o.player;
    root.classList.add('shinigami');
    const pw = Math.min(W * 0.5, 760), ph = Math.min(H * 0.8, 600);
    const bx = cx - pw * 0.32, by = H * 0.5; // the gutter of the open book
    const top = -ph / 2, left = 0, line = Math.max(28, Math.min(40, ph / 15)), row = 7;
    const baseY = top + line * 2 + row * line - 7, x0 = left + 46;
    const font = (s) => `italic 700 ${s}px "Segoe Script", "Lucida Handwriting", "Brush Script MT", cursive`;
    let fs = line * 1.05;
    g.font = font(fs);
    while (g.measureText(name).width > pw - 90 && fs > 14) { fs -= 1; g.font = font(fs); }
    const prefix = [...name].map((_, i) => { g.font = font(fs); return g.measureText([...name].slice(0, i).join('')).width; });
    g.font = font(fs);
    const full = g.measureText(name).width;
    prefix.push(full);
    // older names on the lines above: faded, illegible scribbles
    const scrib = [];
    for (let r = 0; r < row; r++) {
      if (r === 0 || Math.random() < 0.18) continue;
      const len = rnd(110, pw - 120), pts = [];
      for (let x = 0; x < len; x += rnd(5, 9)) pts.push([x0 + x, top + line * 2 + r * line - 9 + Math.sin(x * 0.45 + r) * rnd(3, 7) - rnd(0, 6)]);
      scrib.push({ pts, a: rnd(0.12, 0.3) });
    }
    const grain = Array.from({ length: 260 }, () => [rnd(-pw, pw), rnd(top, -top), rnd(0.5, 1.6), rnd(0.03, 0.09)]);
    const wood = Array.from({ length: 34 }, (_, i) => [i / 34 * H * 1.6 - H * 0.3, rnd(0, TAU), rnd(0.02, 0.07)]);
    let on = true;
    const pulse = (t) => T.beats.reduce((s, b, i) => {
      const w = 1 - i * 0.18;
      return s + w * (Math.exp(-Math.pow((t - b) / 120, 2)) + 0.6 * Math.exp(-Math.pow((t - b - 170) / 120, 2)));
    }, 0);
    const written = (t) => {
      const k = Math.max(0, (t - T.write0) / T.per);
      const i = Math.min(T.n, Math.floor(k)), f = i >= T.n ? 0 : k - i;
      return i >= T.n ? full : prefix[i] + (prefix[i + 1] - prefix[i]) * f;
    };
    function page(x, w, shade) {
      // darker toward the gutter (the right page's left edge, the left page's right edge)
      const pg = g.createLinearGradient(x, 0, x + w, 0);
      if (shade) { pg.addColorStop(0, '#cfc8b6'); pg.addColorStop(0.9, '#ddd6c4'); pg.addColorStop(1, '#9f9a8c'); }
      else { pg.addColorStop(0, '#a8a293'); pg.addColorStop(0.08, '#e3ddcc'); pg.addColorStop(0.95, '#ebe5d4'); pg.addColorStop(1, '#cfc8b6'); }
      g.fillStyle = pg; g.fillRect(x, top, w, ph);
      // ruled lines
      g.strokeStyle = 'rgba(70,80,100,0.22)'; g.lineWidth = 1;
      for (let r = 0; r < 13; r++) { const y = top + line * 2 + r * line; if (y > -top - 20) break; g.beginPath(); g.moveTo(x + 16, y); g.lineTo(x + w - 16, y); g.stroke(); }
    }
    function pen(px, py, t) {
      g.save(); g.translate(px, py); g.rotate(0.62 + Math.sin(t * 0.004) * 0.03);
      // the shadow on the paper
      g.save(); g.translate(12, 16); g.fillStyle = 'rgba(0,0,0,0.28)'; g.filter = 'blur(4px)'; g.fillRect(14, -6, 260, 12); g.restore();
      // your arm: a black sleeve running out of the frame, the hand around the pen (skin lit by the candle)
      const skin = (x0_, y0_, x1_, y1_) => { const s = g.createLinearGradient(x0_, y0_, x1_, y1_); s.addColorStop(0, '#d9ab8e'); s.addColorStop(1, '#7a5040'); return s; };
      g.fillStyle = '#060608';
      g.beginPath(); g.moveTo(250, -52); g.lineTo(760, -40); g.lineTo(760, 150); g.lineTo(262, 66); g.closePath(); g.fill();
      g.strokeStyle = 'rgba(120,120,140,0.25)'; g.lineWidth = 1.5; g.beginPath(); g.moveTo(250, -52); g.lineTo(760, -40); g.stroke();
      g.fillStyle = skin(150, -40, 260, 60);
      g.beginPath(); g.ellipse(212, 6, 62, 46, 0.12, 0, TAU); g.fill(); // the back of the hand
      g.fillStyle = skin(140, 0, 200, 50);
      g.beginPath(); g.ellipse(150, 30, 34, 13, 0.55, 0, TAU); g.fill(); // middle finger under the pen
      g.beginPath(); g.ellipse(176, 44, 30, 12, 0.7, 0, TAU); g.fill();  // ring finger, curled
      // the pen
      const met = g.createLinearGradient(0, -5, 0, 5); met.addColorStop(0, '#f0f0f4'); met.addColorStop(1, '#6a6a74');
      g.fillStyle = met; g.beginPath(); g.moveTo(0, 0); g.lineTo(20, -5); g.lineTo(20, 5); g.fill();
      const body = g.createLinearGradient(0, -7, 0, 7); body.addColorStop(0, '#3a3a44'); body.addColorStop(0.4, '#0b0b0e'); body.addColorStop(1, '#000');
      g.fillStyle = body; g.fillRect(20, -6.5, 250, 13);
      g.fillStyle = '#b40014'; g.fillRect(64, -6.5, 6, 13);
      // index finger on top of the pen, the thumb against it
      g.fillStyle = skin(90, -20, 200, 10);
      g.beginPath(); g.ellipse(132, -7, 52, 12, -0.04, 0, TAU); g.fill();
      g.fillStyle = 'rgba(255,220,200,0.35)'; g.beginPath(); g.ellipse(96, -10, 7, 4, 0, 0, TAU); g.fill(); // the nail
      g.fillStyle = skin(110, 0, 170, 30);
      g.beginPath(); g.ellipse(128, 14, 36, 12, 0.35, 0, TAU); g.fill();
      g.restore();
    }
    cur.scene = (dt, t) => {
      if (!on) return;
      const lit = Math.min(1, t / 900) * (0.92 + 0.08 * Math.sin(t * 0.011) * Math.sin(t * 0.0037));
      const p = pulse(t);
      g.save();
      const s = 1 + 0.018 * p + t * 0.000006; // a slow push in, a thump on every beat
      g.translate(cx, cy); g.scale(s, s); g.translate(-cx, -cy);
      // the desk
      g.fillStyle = '#0d0806'; g.fillRect(-60, -60, W + 120, H + 120);
      g.strokeStyle = 'rgba(60,36,22,0.5)';
      for (const [y, ph2, a] of wood) { g.globalAlpha = a * 4 * lit; g.lineWidth = 2; g.beginPath(); for (let x = -60; x <= W + 60; x += 30) g.lineTo(x, y + Math.sin(x * 0.004 + ph2) * 14 + x * 0.12); g.stroke(); }
      g.globalAlpha = lit;
      g.save(); g.translate(bx, by); g.rotate(-0.045);
      // the black cover under the pages, then the two pages (the left one runs out of the frame)
      g.fillStyle = '#060607'; g.fillRect(-pw - 22, top - 14, pw * 2 + 44, ph + 28);
      g.shadowColor = 'rgba(0,0,0,0.8)'; g.shadowBlur = 30;
      page(-pw, pw, true); g.shadowBlur = 0;
      page(0, pw, false);
      for (const [x, y, r, a] of grain) { g.fillStyle = `rgba(80,60,40,${a})`; g.fillRect(x, y, r, r); }
      const gut = g.createLinearGradient(-26, 0, 26, 0);
      gut.addColorStop(0, 'rgba(0,0,0,0)'); gut.addColorStop(0.5, 'rgba(0,0,0,0.45)'); gut.addColorStop(1, 'rgba(0,0,0,0)');
      g.fillStyle = gut; g.fillRect(-26, top, 52, ph);
      // the margin and the old names
      g.strokeStyle = 'rgba(160,30,40,0.35)'; g.beginPath(); g.moveTo(left + 34, top); g.lineTo(left + 34, -top); g.stroke();
      g.lineWidth = 1.6; g.lineJoin = 'round';
      for (const sc of scrib) { g.strokeStyle = `rgba(20,16,24,${sc.a})`; g.beginPath(); sc.pts.forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y))); g.stroke(); }
      // the name, written up to the pen
      const w = written(t);
      g.save();
      g.beginPath(); g.rect(x0 - 10, baseY - fs * 1.4, w + 10, fs * 2); g.clip();
      g.font = font(fs); g.textBaseline = 'alphabetic'; g.textAlign = 'left';
      if (p > 0.02) { g.shadowColor = `rgba(255,20,40,${Math.min(1, p)})`; g.shadowBlur = 22 * p; }
      g.fillStyle = '#120d12'; g.fillText(name, x0, baseY);
      g.restore();
      // the pen writes, then lifts off and leaves
      const done = t > T.writeEnd, away = Math.min(1, Math.max(0, (t - T.writeEnd - 150) / 900));
      const into = Math.min(1, Math.max(0, (t - 300) / 1100)), ei = 1 - Math.pow(1 - into, 3);
      if (away < 1) {
        const k = (t - T.write0) / T.per, stroke = done ? 0 : Math.sin(k * TAU * 2.2) * fs * 0.28 - Math.abs(Math.sin(k * TAU * 1.1)) * fs * 0.2;
        const tx = x0 + w + (done ? 0 : 2), ty = baseY - fs * 0.25 + stroke;
        const lift = away * away;
        pen(tx + (1 - ei) * 420 + lift * 520, ty + (1 - ei) * 360 + lift * 380, t);
      }
      g.restore();
      g.restore();
      // candle light from the top left, a dark vignette, red on every beat
      g.globalAlpha = 1;
      g.globalCompositeOperation = 'lighter';
      const fl = g.createRadialGradient(W * 0.12, H * 0.02, 10, W * 0.12, H * 0.02, Math.max(W, H) * 0.9);
      fl.addColorStop(0, `rgba(255,160,70,${0.22 * lit})`); fl.addColorStop(1, 'rgba(255,120,40,0)');
      g.fillStyle = fl; g.fillRect(0, 0, W, H);
      g.globalCompositeOperation = 'source-over';
      // the room is dim, and it darkens with every beat while the heart slows down
      const fade = Math.min(1, Math.max(0, (t - T.beats[0]) / (T.black - T.beats[0])));
      g.fillStyle = `rgba(6,2,4,${0.3 + 0.45 * fade})`; g.fillRect(0, 0, W, H);
      const vg = g.createRadialGradient(W * 0.55, H * 0.5, Math.min(W, H) * 0.18, W * 0.55, H * 0.5, Math.max(W, H) * 0.62);
      vg.addColorStop(0, 'rgba(0,0,0,0)'); vg.addColorStop(1, 'rgba(0,0,0,0.92)');
      g.fillStyle = vg; g.fillRect(0, 0, W, H);
      if (p > 0.01) {
        const rv = g.createRadialGradient(cx, cy, Math.min(W, H) * 0.1, cx, cy, Math.max(W, H) * 0.7);
        rv.addColorStop(0, 'rgba(160,0,12,0)'); rv.addColorStop(1, `rgba(200,0,20,${0.55 * Math.min(1, p)})`);
        g.fillStyle = rv; g.fillRect(0, 0, W, H);
      }
      if (t < 900) { g.fillStyle = `rgba(0,0,0,${1 - t / 900})`; g.fillRect(0, 0, W, H); }
      // the heart stopped: the screen goes black
      if (t > T.black) { g.fillStyle = `rgba(0,0,0,${Math.min(1, (t - T.black) / 650)})`; g.fillRect(0, 0, W, H); }
    };
    cur.tick = (t, dt) => {
      if (on) {
        cur.shake = T.beats.reduce((s, b, i) => s + (t > b && t < b + 140 ? 5 - i : 0), 0);
        // a few motes in the candle light
        if (t < T.black && Math.random() < dt * (isReduced() ? 2 : 8)) P({ x: rnd(0, W * 0.6), y: rnd(0, H * 0.5), vx: rnd(-8, 8), vy: rnd(-6, 6), g: 0, drag: 1, max: rnd(3, 5), size: rnd(0.6, 1.4), shape: 'dot', color: '#ffcf9a', fadeIn: true });
      } else {
        // ash falling, embers rising
        if (Math.random() < dt * (isReduced() ? 4 : 26)) P({ x: rnd(0, W), y: -10, vx: rnd(-20, 20), vy: rnd(30, 80), g: 0, drag: 1, max: rnd(5, 8), size: rnd(1, 2.6), shape: 'confetti', color: pick(['#0a0a0c', '#1d1d24', '#2a2a33']), fadeIn: true });
        if (Math.random() < dt * (isReduced() ? 4 : 24)) P({ x: rnd(0, W), y: H + 5, vx: rnd(-20, 20), vy: -rnd(60, 170), g: 0, drag: 0.995, max: rnd(3, 5), size: rnd(0.8, 2), shape: 'dot', color: pick(['#ff1f3a', '#ff5a5a', '#b40014']), sway: rnd(1, 3), ph: rnd(0, TAU) });
        if (Math.random() < dt * 12) P({ x: cx + rnd(-200, 200), y: cy + rnd(-160, 160), max: rnd(0.7, 1.3), size: rnd(1.5, 3.2), shape: 'star', color: pick(cols), fadeIn: true });
      }
    };
    at(T.boom, () => {
      on = false;
      flash('#ff1f3a', 1400);
      setTimeout(() => cur === c && flash('#ffffff', 700), 60);
      cur.shake = 34;
      root.classList.add('blast');
      ring('#ffffff', { w: 14, speed: 2100, life: 0.7 }); ring('#ff1f3a', { w: 10 }); ring('#0a0a0c', { w: 18, speed: 700, life: 1.2 }); ring('#b40014', { w: 6, speed: 450, life: 1.4 });
      burst(isReduced() ? 24 : 260, { shape: ['streak', 'streak', 'dot', 'star'], colors: ['#ff1f3a', '#ffffff', '#b40014', '#0a0a0c'], min: 250, max: 1500, sMin: 1.5, sMax: 4.5, life: 2 });
      // the torn page: paper scraps flying out
      for (let i = 0; i < (isReduced() ? 10 : 70); i++) {
        const a = rnd(0, TAU), sp = rnd(200, 900);
        P({ vx: Math.cos(a) * sp, vy: Math.sin(a) * sp, g: 160, drag: 0.94, max: rnd(2.5, 4.5), size: rnd(6, 12), shape: 'confetti', color: pick(['#e6e0cf', '#d8d2c2', '#0a0a0c']), vr: rnd(-12, 12) });
      }
      cur.rays = { a: 0, target: 0.8, spin: 0, speed: -0.14, count: 22, colors: ['#ff1f3a', '#b40014', '#ffffff'] };
      show(els.item, 'reveal');
      reveal('SHINIGAMI', cols);
    });
    at(T.boom + 2200, () => { c.closable = true; show(els.hint); });
    at(T.boom + 9000, () => cur === c && close());
  };

  /**
   * Time Control: a huge golden clock with a cream face and black Roman numerals, a glowing gear heart and broken
   * golden rings. In front of it stands the girl with the long black twin tails, eyes closed, in her red and black
   * gothic dress, her flintlock raised at XII. She turns back time: the hands race backwards and stop somewhere
   * wrong. Drag both hands back to XII – then the clock strikes twelve, she opens her eyes and fires, and the clock
   * bursts into gears, numerals and light.
   */
  const ROMAN = ['XII', 'I', 'II', 'III', 'IV', 'V', 'VI', 'VII', 'VIII', 'IX', 'X', 'XI'];
  const wrapA = (a) => Math.atan2(Math.sin(a), Math.cos(a));
  const smoothT = (a, b, x) => { const k = Math.max(0, Math.min(1, (x - a) / (b - a))); return k * k * (3 - 2 * k); };

  /** The clock: centre x, y, radius R. st: min / hr (radians from XII, clockwise), glow, rings (spin), red (rewind tint), gears. */
  function timeClock(x, y, R, t, st) {
    const gold = (x0, y0, x1, y1) => { const gr = g.createLinearGradient(x0, y0, x1, y1); gr.addColorStop(0, '#fff2b8'); gr.addColorStop(0.3, '#e2b24a'); gr.addColorStop(0.55, '#8a5a14'); gr.addColorStop(0.8, '#f4cf6a'); gr.addColorStop(1, '#7a4c0e'); return gr; };
    g.save();
    // the glow behind it
    g.globalCompositeOperation = 'lighter';
    const halo = g.createRadialGradient(x, y, R * 0.6, x, y, R * 1.9);
    halo.addColorStop(0, `rgba(255,190,80,${0.28 + 0.3 * st.glow})`); halo.addColorStop(0.5, `rgba(255,60,40,${0.1 + 0.15 * st.red})`); halo.addColorStop(1, 'rgba(0,0,0,0)');
    g.fillStyle = halo; g.fillRect(x - R * 2, y - R * 2, R * 4, R * 4);
    g.globalCompositeOperation = 'source-over';
    // the ornate frame: teeth, studs, three golden rims
    g.fillStyle = gold(x - R, y - R, x + R, y + R);
    g.beginPath();
    for (let i = 0; i < 48; i++) {
      const a = (i / 48) * TAU + st.rings * 0.05, a2 = a + TAU / 96;
      g.lineTo(x + Math.cos(a) * R * 1.2, y + Math.sin(a) * R * 1.2); g.lineTo(x + Math.cos(a2) * R * 1.2, y + Math.sin(a2) * R * 1.2);
      g.lineTo(x + Math.cos(a2 + TAU / 192) * R * 1.13, y + Math.sin(a2 + TAU / 192) * R * 1.13); g.lineTo(x + Math.cos(a + TAU / 96 * 2 - TAU / 192) * R * 1.13, y + Math.sin(a + TAU / 96 * 2 - TAU / 192) * R * 1.13);
    }
    g.closePath(); g.fill();
    g.strokeStyle = 'rgba(70,40,6,0.9)'; g.lineWidth = 1.5; g.stroke();
    for (const [r0, w] of [[1.13, 0.1], [1.0, 0.05]]) {
      g.beginPath(); g.arc(x, y, R * r0, 0, TAU); g.arc(x, y, R * (r0 - w), 0, TAU, true);
      g.fillStyle = gold(x + R, y - R, x - R, y + R); g.fill('evenodd');
      g.strokeStyle = 'rgba(60,34,4,0.85)'; g.lineWidth = 1.2; g.stroke();
    }
    for (let i = 0; i < 12; i++) {
      const a = (i / 12) * TAU - Math.PI / 2, sx = x + Math.cos(a) * R * 1.065, sy = y + Math.sin(a) * R * 1.065;
      g.fillStyle = i % 3 ? '#fff0b0' : '#c81e2c';
      g.beginPath(); g.arc(sx, sy, R * (i % 3 ? 0.025 : 0.036), 0, TAU); g.fill();
      g.strokeStyle = '#5a3606'; g.lineWidth = 1; g.stroke();
    }
    // the cream face, a little aged
    const face = g.createRadialGradient(x - R * 0.2, y - R * 0.25, R * 0.1, x, y, R * 0.98);
    face.addColorStop(0, '#fbf2da'); face.addColorStop(0.7, '#efe0bc'); face.addColorStop(1, '#c9b183');
    g.fillStyle = face; g.beginPath(); g.arc(x, y, R * 0.95, 0, TAU); g.fill();
    if (st.red > 0.01) { g.fillStyle = `rgba(200,10,30,${0.32 * st.red})`; g.beginPath(); g.arc(x, y, R * 0.95, 0, TAU); g.fill(); }
    // minute marks and the black Roman numerals
    g.strokeStyle = '#1a1210';
    for (let i = 0; i < 60; i++) {
      const a = (i / 60) * TAU - Math.PI / 2, big = i % 5 === 0, r1 = R * 0.93, r2 = R * (big ? 0.86 : 0.895);
      g.lineWidth = big ? R * 0.014 : R * 0.006;
      g.beginPath(); g.moveTo(x + Math.cos(a) * r1, y + Math.sin(a) * r1); g.lineTo(x + Math.cos(a) * r2, y + Math.sin(a) * r2); g.stroke();
    }
    g.font = `700 ${R * 0.135}px "Times New Roman", Georgia, serif`; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillStyle = '#16100e';
    for (let i = 0; i < 12; i++) {
      const a = (i / 12) * TAU, j = st.jitter ? (Math.random() - 0.5) * st.jitter * R * 0.04 : 0;
      g.save(); g.translate(x + Math.sin(a) * R * 0.74 + j, y - Math.cos(a) * R * 0.74 + j); g.rotate(a);
      g.scale(i === 0 ? 1 : 0.86, 1); g.fillText(ROMAN[i], 0, 0); g.restore();
    }
    g.lineWidth = R * 0.008; g.strokeStyle = 'rgba(140,96,30,0.7)'; g.beginPath(); g.arc(x, y, R * 0.6, 0, TAU); g.stroke();
    // the gear heart: a dark window with turning cogs
    g.save();
    g.beginPath(); g.arc(x, y, R * 0.46, 0, TAU); g.clip();
    const win = g.createRadialGradient(x, y, 0, x, y, R * 0.46);
    win.addColorStop(0, '#3a2210'); win.addColorStop(1, '#0d0704');
    g.fillStyle = win; g.fillRect(x - R, y - R, R * 2, R * 2);
    const gs = st.gears;
    for (const [ox, oy, r, n, sp, col] of [[0.24, -0.18, 0.17, 12, -1.3, '#c99a3a'], [-0.22, 0.2, 0.2, 14, 1.1, '#e0b24c'], [0.2, 0.25, 0.12, 9, -1.8, '#b8862c'], [-0.26, -0.22, 0.13, 10, 1.6, '#d6a842']]) {
      g.save(); g.translate(x + ox * R, y + oy * R); g.rotate(gs * sp); cog(0, 0, r * R, n, col, 0.25); g.restore();
    }
    g.save(); g.translate(x, y); g.rotate(-gs * 0.8); cog(0, 0, R * 0.26, 18, '#f0c45a', 0.2); g.restore();
    g.restore();
    g.strokeStyle = gold(x - R * 0.5, y - R * 0.5, x + R * 0.5, y + R * 0.5); g.lineWidth = R * 0.03;
    g.beginPath(); g.arc(x, y, R * 0.46, 0, TAU); g.stroke();
    // broken golden rings, glowing
    g.globalCompositeOperation = 'lighter'; g.lineCap = 'round';
    for (const [r, sp, gaps, w] of [[0.33, 0.7, 3, 0.018], [0.4, -0.45, 4, 0.012], [0.53, 0.3, 5, 0.014], [0.66, -0.2, 2, 0.008]]) {
      const base = st.rings * sp;
      for (let k = 0; k < gaps; k++) {
        const a0 = base + (k / gaps) * TAU, a1 = a0 + (TAU / gaps) * 0.72;
        for (const [lw, al] of [[w * 5, 0.18], [w * 2.2, 0.45], [w, 1]]) {
          g.strokeStyle = `rgba(255,${200 + 40 * al},${110 + 100 * al},${al * (0.6 + 0.4 * st.glow)})`; g.lineWidth = R * lw;
          g.beginPath(); g.arc(x, y, R * r, a0, a1); g.stroke();
        }
      }
    }
    g.globalCompositeOperation = 'source-over';
    // the hands (ghost trails while they race)
    const hand = (a, L, w, al, glow) => {
      g.save(); g.translate(x, y); g.rotate(a); g.globalAlpha = al;
      if (glow) { g.shadowColor = glow; g.shadowBlur = R * 0.08; }
      g.fillStyle = '#120c0a'; g.strokeStyle = '#e6b84e'; g.lineWidth = Math.max(1, R * 0.008);
      g.beginPath();
      g.moveTo(-w * 0.5, R * 0.12); g.lineTo(-w * 0.35, -L * 0.62); g.lineTo(-w * 1.5, -L * 0.72); g.lineTo(0, -L); g.lineTo(w * 1.5, -L * 0.72); g.lineTo(w * 0.35, -L * 0.62); g.lineTo(w * 0.5, R * 0.12);
      g.closePath(); g.fill(); g.stroke();
      g.fillStyle = '#e6b84e'; g.beginPath(); g.arc(0, -L * 0.72, w * 0.55, 0, TAU); g.fill();
      g.fillStyle = '#c81e2c'; g.beginPath(); g.arc(0, R * 0.12, w * 1.1, 0, TAU); g.fill();
      g.restore();
    };
    for (const [k, a] of (st.trailHr || [])) hand(a, R * 0.5, R * 0.03, k, null);
    for (const [k, a] of (st.trailMin || [])) hand(a, R * 0.8, R * 0.022, k, null);
    hand(st.hr, R * 0.5, R * 0.03, 1, st.lockHr ? 'rgba(255,210,90,1)' : st.hot === 'hr' ? 'rgba(255,90,90,0.9)' : null);
    hand(st.min, R * 0.8, R * 0.022, 1, st.lockMin ? 'rgba(255,210,90,1)' : st.hot === 'min' ? 'rgba(255,90,90,0.9)' : null);
    g.globalAlpha = 1;
    g.fillStyle = gold(x - R * 0.06, y - R * 0.06, x + R * 0.06, y + R * 0.06); g.beginPath(); g.arc(x, y, R * 0.055, 0, TAU); g.fill();
    g.fillStyle = '#c81e2c'; g.beginPath(); g.arc(x, y, R * 0.022, 0, TAU); g.fill();
    g.restore();
  }

  /**
   * The girl, feet at (x, y), s px per unit (she is ~420 units tall): long black twin tails, a red and black gothic
   * dress, eyes closed (st.eyes → open: a red eye and a golden clock eye), her right arm raised with the flintlock.
   * Returns where the muzzle is.
   */
  function timeGirl(x, y, s, t, st) {
    g.save(); g.translate(x, y); g.scale(s, s);
    const sw = Math.sin(t * 0.0013) * 6, sw2 = Math.sin(t * 0.0011 + 1) * 5, breath = Math.sin(t * 0.002) * 1.5;
    const HAIR = '#141018', HAIR2 = '#2c2333', RED = '#c3162a', RED2 = '#e8283a', BLK = '#0e0b10', SKIN = '#f6dccb', SKIN2 = '#e7bfae';
    // twin tails behind her
    for (const sd of [-1, 1]) {
      const w = sd < 0 ? sw : sw2;
      g.fillStyle = HAIR;
      g.beginPath();
      g.moveTo(sd * 26, -352);
      g.bezierCurveTo(sd * 92, -360, sd * 104 + w * 0.3, -300, sd * 96 + w * 0.5, -230);
      g.bezierCurveTo(sd * 88 + w, -160, sd * 118 + w * 1.4, -110, sd * 104 + w * 1.8, -40);
      g.bezierCurveTo(sd * 100 + w * 2, -20, sd * 84 + w * 2, -30, sd * 86 + w * 1.6, -60);
      g.bezierCurveTo(sd * 82 + w, -130, sd * 58 + w * 0.6, -190, sd * 66 + w * 0.3, -250);
      g.bezierCurveTo(sd * 70, -300, sd * 50, -330, sd * 26, -332);
      g.closePath(); g.fill();
      g.strokeStyle = HAIR2; g.lineWidth = 2.2;
      for (let k = 0; k < 3; k++) { g.beginPath(); g.moveTo(sd * (70 + k * 8), -320); g.bezierCurveTo(sd * (92 + k * 4) + w * 0.4, -250, sd * (80 + k * 6) + w, -150, sd * (96 + k * 2) + w * 1.6, -60); g.stroke(); }
      // the red ribbons tying them
      g.fillStyle = RED2;
      g.beginPath(); g.moveTo(sd * 30, -352); g.lineTo(sd * 56, -372); g.lineTo(sd * 52, -336); g.closePath(); g.fill();
      g.beginPath(); g.moveTo(sd * 30, -352); g.lineTo(sd * 60, -350); g.lineTo(sd * 46, -326); g.closePath(); g.fill();
      g.fillStyle = BLK; g.beginPath(); g.arc(sd * 32, -350, 6, 0, TAU); g.fill();
    }
    // legs: black stockings, red-black shoes
    for (const sd of [-1, 1]) {
      g.fillStyle = BLK; g.fillRect(sd * 15 - 7, -128, 14, 116);
      g.fillStyle = RED; g.beginPath(); g.ellipse(sd * 16, -8, 12, 8, 0, 0, TAU); g.fill();
      g.fillStyle = BLK; g.fillRect(sd * 16 - 11, -12, 22, 4);
    }
    // the skirt: red petticoat with frills under the black layer
    const hem = (yy, w, n, col, amp) => {
      g.fillStyle = col;
      g.beginPath(); g.moveTo(-40, -222);
      g.quadraticCurveTo(-w * 0.8, -170, -w, yy);
      for (let i = 0; i <= n; i++) { const xx = -w + (2 * w * i) / n; g.quadraticCurveTo(xx - w / n, yy + amp, xx, yy); }
      g.quadraticCurveTo(w * 0.8, -170, 40, -222); g.closePath(); g.fill();
    };
    hem(-104, 112, 9, '#f2e6e8', 9);
    hem(-112, 106, 8, RED, 12);
    hem(-132, 92, 7, BLK, 12);
    g.strokeStyle = RED2; g.lineWidth = 3;
    for (const yy of [-150, -170]) { g.beginPath(); g.moveTo(-82 + (yy + 150) * -0.4, yy); g.quadraticCurveTo(0, yy + 8, 82 - (yy + 150) * -0.4, yy); g.stroke(); }
    // the corset bodice with red lacing and a bow
    g.fillStyle = BLK;
    g.beginPath(); g.moveTo(-34, -290 + breath); g.lineTo(34, -290 + breath); g.lineTo(40, -222); g.lineTo(-40, -222); g.closePath(); g.fill();
    g.strokeStyle = RED2; g.lineWidth = 2;
    for (let i = 0; i < 5; i++) { const yy = -280 + i * 12; g.beginPath(); g.moveTo(-8, yy); g.lineTo(8, yy + 10); g.moveTo(8, yy); g.lineTo(-8, yy + 10); g.stroke(); }
    g.fillStyle = RED2;
    g.beginPath(); g.moveTo(0, -290); g.lineTo(-20, -302); g.lineTo(-16, -280); g.closePath(); g.fill();
    g.beginPath(); g.moveTo(0, -290); g.lineTo(20, -302); g.lineTo(16, -280); g.closePath(); g.fill();
    g.fillStyle = RED; g.beginPath(); g.arc(0, -290, 5, 0, TAU); g.fill();
    // her left arm (screen right) holding the skirt
    g.fillStyle = RED; g.beginPath(); g.ellipse(40, -282, 15, 13, 0.3, 0, TAU); g.fill();
    g.fillStyle = BLK; g.beginPath(); g.moveTo(34, -276); g.lineTo(50, -280); g.lineTo(62, -210); g.lineTo(48, -206); g.closePath(); g.fill();
    g.fillStyle = '#f2e6e8'; g.beginPath(); g.ellipse(56, -206, 10, 5, 0.2, 0, TAU); g.fill();
    g.fillStyle = SKIN; g.beginPath(); g.ellipse(58, -196, 7, 9, 0, 0, TAU); g.fill();
    // neck, choker
    g.fillStyle = SKIN2; g.fillRect(-8, -312, 16, 24);
    g.fillStyle = BLK; g.fillRect(-10, -304, 20, 6);
    g.fillStyle = RED2; g.beginPath(); g.arc(0, -300, 3, 0, TAU); g.fill();
    // the raised right arm (screen left) and the flintlock pointing up at XII
    const raise = st.raise, ex = -58, ey = -330 - 16 * raise, hx = -44, hy = -392 - 22 * raise;
    g.fillStyle = RED; g.beginPath(); g.ellipse(-40, -284, 15, 13, -0.3, 0, TAU); g.fill();
    g.strokeStyle = BLK; g.lineCap = 'round'; g.lineWidth = 15;
    g.beginPath(); g.moveTo(-38, -282); g.lineTo(ex, ey); g.lineTo(hx, hy + 10); g.stroke();
    g.fillStyle = '#f2e6e8'; g.beginPath(); g.ellipse(hx - 1, hy + 12, 10, 5, -0.1, 0, TAU); g.fill();
    // the pistol: wooden grip in her hand, golden lock, long black barrel
    g.fillStyle = '#5a3418'; g.beginPath(); g.moveTo(hx - 6, hy + 6); g.quadraticCurveTo(hx - 18, hy + 18, hx - 10, hy + 26); g.lineTo(hx + 4, hy + 20); g.lineTo(hx + 6, hy - 6); g.closePath(); g.fill();
    g.fillStyle = SKIN; g.beginPath(); g.ellipse(hx, hy + 4, 8, 9, 0, 0, TAU); g.fill();
    g.fillStyle = '#d9a63a'; g.fillRect(hx - 2, hy - 18, 10, 16);
    g.fillStyle = '#111'; g.fillRect(hx + 1, hy - 70, 6, 56);
    g.fillStyle = '#d9a63a'; g.fillRect(hx, hy - 74, 8, 5); g.fillRect(hx, hy - 40, 8, 3);
    g.fillStyle = '#3a2210'; g.fillRect(hx - 3, hy - 46, 4, 30);
    const muzzle = { x: hx + 4, y: hy - 74 };
    // head
    g.fillStyle = SKIN; g.beginPath(); g.ellipse(0, -342, 30, 33, 0, 0, TAU); g.fill();
    // hair: top, side locks, bangs
    g.fillStyle = HAIR;
    g.beginPath(); g.ellipse(0, -356, 35, 30, 0, Math.PI, TAU); g.fill();
    g.beginPath(); g.moveTo(-34, -360); g.quadraticCurveTo(-40, -320, -30, -296); g.lineTo(-22, -300); g.quadraticCurveTo(-26, -330, -20, -352); g.closePath(); g.fill();
    g.beginPath(); g.moveTo(34, -360); g.quadraticCurveTo(40, -320, 30, -296); g.lineTo(22, -300); g.quadraticCurveTo(26, -330, 20, -352); g.closePath(); g.fill();
    g.beginPath(); g.moveTo(-32, -362);
    for (let i = 0; i <= 6; i++) { const xx = -30 + i * 10; g.lineTo(xx - 5, -350 + (i % 2) * 4); g.lineTo(xx, -340 + (i === 2 ? 6 : 0)); }
    g.lineTo(32, -362); g.closePath(); g.fill();
    // the frilled headdress
    g.fillStyle = RED;
    g.beginPath(); g.ellipse(0, -382, 34, 9, 0, Math.PI, TAU); g.fill();
    g.fillStyle = BLK;
    for (let i = 0; i < 9; i++) { g.beginPath(); g.arc(-30 + i * 7.5, -381, 4.2, Math.PI, TAU); g.fill(); }
    g.fillStyle = '#f2e6e8'; for (let i = 0; i < 9; i++) { g.beginPath(); g.arc(-30 + i * 7.5, -378, 2, 0, TAU); g.fill(); }
    // face: closed eyes (long lashes) – or open: red left, golden clock right
    const eo = st.eyes;
    for (const sd of [-1, 1]) {
      const exx = sd * 12, eyy = -336;
      if (eo < 0.5) {
        g.strokeStyle = '#1a1014'; g.lineWidth = 2.2; g.lineCap = 'round';
        g.beginPath(); g.arc(exx, eyy - 3, 8, 0.25 * Math.PI, 0.75 * Math.PI); g.stroke();
        g.beginPath(); g.moveTo(exx - sd * 7, eyy + 2); g.lineTo(exx - sd * 10, eyy + 5); g.stroke();
      } else {
        g.fillStyle = '#fff'; g.beginPath(); g.ellipse(exx, eyy, 7, 6 * Math.min(1, (eo - 0.5) * 2), 0, 0, TAU); g.fill();
        g.fillStyle = sd < 0 ? '#ff2a3c' : '#ffc23a'; g.beginPath(); g.arc(exx, eyy, 4.6 * Math.min(1, (eo - 0.5) * 2), 0, TAU); g.fill();
        if (sd > 0) { g.strokeStyle = '#3a1a06'; g.lineWidth = 1; g.beginPath(); g.moveTo(exx, eyy); g.lineTo(exx, eyy - 3.6); g.moveTo(exx, eyy); g.lineTo(exx + 2.6, eyy); g.stroke(); }
        else { g.fillStyle = '#300006'; g.beginPath(); g.arc(exx, eyy, 1.8, 0, TAU); g.fill(); }
        g.strokeStyle = '#1a1014'; g.lineWidth = 2.4; g.beginPath(); g.moveTo(exx - 8, eyy - 6); g.quadraticCurveTo(exx, eyy - 10, exx + 8, eyy - 6); g.stroke();
      }
    }
    g.fillStyle = 'rgba(255,120,140,0.35)'; g.beginPath(); g.ellipse(-17, -326, 6, 3, 0, 0, TAU); g.ellipse(17, -326, 6, 3, 0, 0, TAU); g.fill();
    g.strokeStyle = '#7a3a3a'; g.lineWidth = 1.6; g.beginPath(); g.arc(0, -324, 4, 0.2 * Math.PI, 0.8 * Math.PI); g.stroke();
    g.restore();
    return { x: x + muzzle.x * s, y: y + muzzle.y * s, eyeL: { x: x - 12 * s, y: y - 336 * s }, eyeR: { x: x + 12 * s, y: y - 336 * s } };
  }

  SHOWS.timecontrol = function timecontrol() {
    const c = cur, cols = cur.t.colors;
    root.classList.add('timecontrol');
    const REWIND = 2200, STOP = 4400;
    const st = { min: -0.05, hr: -0.01, glow: 0, rings: 0, gears: 0, red: 0, jitter: 0, eyes: 0, raise: 1, lockMin: false, lockHr: false, hot: null, trailMin: [], trailHr: [] };
    const ccx = () => W / 2, ccy = () => H * 0.42, cR = () => Math.min(W * 0.3, H * 0.34);
    // where the hands end up after the rewind: somewhere wrong, apart from each other
    const endMin = rnd(1.9, 4.6), endHr = (endMin + pick([-1, 1]) * rnd(1.1, 1.9) + TAU) % TAU;
    if (window.__celDebug) window.__celDebug.st = st; // tools/anime/test-shows.js reads where the hands are
    let phase = 'intro', drag = null, done = false, boomT = -1, lastTick = { min: 0, hr: 0 }, autoKey = null, shardsOut = false;
    const angleAt = (e) => Math.atan2(e.clientX - ccx(), -(e.clientY - ccy()));
    const lock = (which) => {
      if (which === 'min') { st.min = 0; st.lockMin = true; } else { st.hr = 0; st.lockHr = true; }
      const R = cR(), L = which === 'min' ? 0.8 : 0.5;
      burst(isReduced() ? 8 : 40, { x: ccx(), y: ccy() - R * L, colors: ['#ffd36b', '#ffffff', '#ff2a3c'], min: 80, max: 520, life: 1.2, shape: ['star', 'dot'], sMin: 1.5, sMax: 3.5 });
      cur.rings.push({ x: ccx(), y: ccy(), r: R * 0.2, vr: 900, life: 0, max: 0.6, w: 5, color: '#ffd36b' });
      cur.shake = 8;
      flash('rgba(255,210,110,0.35)', 260);
      if (window.sfx && window.sfx.hit) window.sfx.hit('clocklock', st.lockMin && st.lockHr ? 2 : 1);
      if (st.lockMin && st.lockHr) strike();
    };
    const near = (a) => Math.abs(wrapA(a)) < 0.11;
    cur.onClick = (e) => {
      if (phase !== 'drag') return;
      const a = angleAt(e), dm = st.lockMin ? 9 : Math.abs(wrapA(a - st.min)), dh = st.lockHr ? 9 : Math.abs(wrapA(a - st.hr));
      if (Math.min(dm, dh) > 1.1) return;
      drag = { which: dm <= dh ? 'min' : 'hr', off: wrapA((dm <= dh ? st.min : st.hr) - a) };
      root.classList.add('grabbing');
    };
    cur.onMove = (e) => {
      if (phase !== 'drag') return;
      const a = angleAt(e);
      if (!drag) {
        const dm = st.lockMin ? 9 : Math.abs(wrapA(a - st.min)), dh = st.lockHr ? 9 : Math.abs(wrapA(a - st.hr));
        st.hot = Math.min(dm, dh) > 1.1 ? null : dm <= dh ? 'min' : 'hr';
        return;
      }
      const k = drag.which, cur0 = st[k];
      st[k] = cur0 + wrapA(a + drag.off - cur0);
      st.hot = k;
      // a tick for every numeral the hand passes
      const step = Math.floor((st[k] + TAU * 10) / (TAU / 12));
      if (step !== lastTick[k]) { lastTick[k] = step; if (window.sfx && window.sfx.hit) window.sfx.hit('clocktick', 1); }
      if (near(st[k])) { drag = null; root.classList.remove('grabbing'); lock(k); }
    };
    cur.onUp = () => { drag = null; root.classList.remove('grabbing'); };
    // keyboard: Enter / Space turns the next hand back by itself
    cur.onKey = () => { if (phase === 'drag' && !autoKey) autoKey = !st.lockMin ? 'min' : !st.lockHr ? 'hr' : null; };

    function strike() {
      phase = 'strike'; done = true; drag = null; st.hot = null;
      cur.onClick = null; cur.onMove = null; cur.onUp = null; cur.onKey = null;
      root.classList.remove('grabbing', 'dragging');
      boomT = c.time;
      // twelve strikes, the clock glows brighter with each – then she opens her eyes and fires
      for (let i = 0; i < 12; i++) at(boomT + 120 + i * 105, () => { st.glow = Math.min(1.6, st.glow + 0.13); cur.rings.push({ x: ccx(), y: ccy(), r: cR() * 1.1, vr: 300 + i * 40, life: 0, max: 0.5, w: 2 + i * 0.3, color: '#ffd36b' }); cur.shake = 2 + i * 0.4; });
      at(boomT + 1500, () => { st.eyesTo = 1; });
      at(boomT + 2100, fire);
    }
    let muzzle = null, bullet = null;
    function fire() {
      phase = 'fire';
      const m = muzzle || { x: ccx(), y: ccy() };
      flash('rgba(255,240,200,0.6)', 200);
      burst(isReduced() ? 10 : 60, { x: m.x, y: m.y, colors: ['#ffffff', '#ffd36b', '#ff7a3c'], min: 100, max: 700, life: 0.5, shape: ['streak', 'dot'], sMin: 1.5, sMax: 3.5 });
      for (let i = 0; i < (isReduced() ? 4 : 18); i++) P({ x: m.x, y: m.y, vx: rnd(-50, 50), vy: -rnd(20, 80), g: -20, drag: 0.96, max: rnd(1, 1.8), size: rnd(10, 20), shape: 'smoke' });
      bullet = { x: m.x, y: m.y, t0: c.time };
      cur.shake = 14;
      at(c.time + 170, shatter);
    }
    function shatter() {
      phase = 'boom';
      const x = ccx(), y = ccy(), R = cR();
      flash('#ffffff', 900);
      setTimeout(() => cur === c && flash('#ff2a3c', 1400), 80);
      cur.shake = 40;
      root.classList.add('blast');
      ring('#ffffff', { w: 16, speed: 2300, life: 0.7 }); ring('#ffd36b', { w: 11, speed: 1500 }); ring('#ff2a3c', { w: 8, speed: 900, life: 1.1 }); ring('#1a0d10', { w: 22, speed: 600, life: 1.4 });
      for (const sp of [500, 750, 1050]) cur.rings.push({ x, y, r: R, vr: sp, life: 0, max: 1.2, w: 4, color: '#ffd36b' });
      // the clock flies apart: cogs, numerals, pieces of the face, golden rim
      for (let i = 0; i < (isReduced() ? 12 : 70); i++) { const a = rnd(0, TAU), s = rnd(200, 1100); P({ x: x + Math.cos(a) * rnd(0, R * 0.45), y: y + Math.sin(a) * rnd(0, R * 0.45), vx: Math.cos(a) * s, vy: Math.sin(a) * s - 160, g: 700, drag: 0.985, max: rnd(1.8, 3.2), size: rnd(8, 26), teeth: 8 + ((Math.random() * 8) | 0), shape: 'gear', color: pick(['#d9a63a', '#f0c45a', '#b8862c']), vr: rnd(-9, 9) }); }
      ROMAN.forEach((r, i) => { const a = (i / 12) * TAU, s = rnd(500, 1000); P({ x: x + Math.sin(a) * R * 0.74, y: y - Math.cos(a) * R * 0.74, vx: Math.sin(a) * s, vy: -Math.cos(a) * s - 120, g: 500, drag: 0.98, max: 2.8, size: R * 0.045, shape: 'roman', text: r, color: '#16100e', vr: rnd(-6, 6) }); });
      const shard = () => { const n = 3 + ((Math.random() * 3) | 0), out = []; for (let i = 0; i < n; i++) { const a = (i / n) * TAU + rnd(-0.4, 0.4), r = rnd(0.5, 1.2); out.push([Math.cos(a) * r, Math.sin(a) * r]); } return out; };
      for (let i = 0; i < (isReduced() ? 16 : 110); i++) { const a = rnd(0, TAU), d = rnd(R * 0.45, R * 0.95), s = rnd(300, 1200); P({ x: x + Math.cos(a) * d, y: y + Math.sin(a) * d, vx: Math.cos(a) * s, vy: Math.sin(a) * s - 200, g: 1300, drag: 0.985, max: rnd(1.2, 2.4), size: rnd(8, 24), shape: 'shard', pts: shard(), fill: pick(['rgba(243,230,196,0.95)', 'rgba(232,214,170,0.95)', 'rgba(255,214,110,0.95)']), edge: 'rgba(90,60,10,0.9)', vr: rnd(-12, 12) }); }
      burst(isReduced() ? 24 : 300, { x, y, shape: ['streak', 'streak', 'dot', 'star'], colors: ['#ffffff', '#ffd36b', '#ff2a3c', '#ff7a3c'], min: 300, max: 1800, sMin: 1.5, sMax: 5, life: 2.2 });
      shardsOut = true;
      cur.rays = { a: 0, target: 0.9, spin: 0, speed: -0.25, count: 24, colors: ['#ff2a3c', '#ffd36b', '#ffffff'] };
      if (window.sfx && window.sfx.hit) window.sfx.hit('clockboom', 1);
      at(c.time + 300, () => { els.item.style.opacity = ''; show(els.item, 'reveal'); reveal('TIME CONTROL', cols); });
      at(c.time + 2400, () => { c.closable = true; show(els.hint); });
      at(c.time + 11000, () => cur === c && close());
    }

    cur.scene = (dt, t) => {
      const x = ccx(), y = ccy(), R = cR();
      // the hands' and the rings' clockwork
      let vMin = 0.0, vHr = 0;
      if (t < REWIND) {
        // the last seconds before twelve, ticking
        const k = Math.max(0, (REWIND - t) / REWIND);
        st.min = -Math.floor(k * 12) * (TAU / 60) * 0.5; st.hr = st.min / 12;
        st.gears += dt * 0.6; st.rings += dt * 0.5;
      } else if (t < STOP) {
        // she turns back time: the hands race backwards, slowing down onto the wrong time
        const u = (t - REWIND) / (STOP - REWIND), e = 1 - Math.pow(1 - u, 3);
        const turnsM = 7, turnsH = 1;
        const nMin = -turnsM * TAU * e + (endMin - TAU) * e, nHr = -turnsH * TAU * e + (endHr - TAU) * e;
        vMin = (nMin - st.min) / Math.max(dt, 1e-3); vHr = (nHr - st.hr) / Math.max(dt, 1e-3);
        st.min = nMin; st.hr = nHr;
        st.gears -= dt * (2 + 14 * (1 - u)); st.rings -= dt * (1 + 8 * (1 - u));
        st.red = Math.min(1, st.red + dt * 3) * (u > 0.85 ? 1 - (u - 0.85) / 0.15 * 0.5 : 1);
        st.jitter = 1 - u;
        cur.shake = Math.max(cur.shake, 4 * (1 - u));
      } else {
        if (phase === 'intro') {
          phase = 'drag';
          st.min = ((st.min % TAU) + TAU) % TAU; st.hr = ((st.hr % TAU) + TAU) % TAU;
          st.jitter = 0;
          root.classList.add('dragging');
        }
        st.red *= Math.pow(0.4, dt);
        st.gears += dt * (phase === 'drag' ? -0.25 : 1.5); st.rings += dt * (phase === 'drag' ? -0.2 : 1.2 + st.glow);
        if (autoKey) {
          const k = autoKey, d = wrapA(-st[k]);
          st[k] += Math.sign(d) * Math.min(Math.abs(d), dt * 3.5);
          if (near(st[k])) { autoKey = null; lock(k); }
        }
      }
      // ghost trails while the hands race
      const trail = (arr, a, v) => { arr.unshift([0.35, a]); for (const q of arr) q[0] *= 0.78; while (arr.length > 7) arr.pop(); if (Math.abs(v) < 2) arr.length = 0; };
      trail(st.trailMin, st.min, vMin); trail(st.trailHr, st.hr, vHr);
      if (st.eyesTo) st.eyes = Math.min(1, st.eyes + dt * 2.2);
      // the room: dark red and black, a slow glow
      const bg = g.createRadialGradient(x, y, R * 0.3, x, y, Math.max(W, H) * 0.8);
      bg.addColorStop(0, '#2a0a10'); bg.addColorStop(0.5, '#12060a'); bg.addColorStop(1, '#030103');
      const fadeOut = phase === 'boom' ? Math.min(1, (t - boomT - 2270) / 600) : 0;
      if (fadeOut >= 1) {
        // after the burst: the clock's ghost keeps turning backwards behind the reveal
        g.globalAlpha = 0.16; g.globalCompositeOperation = 'lighter';
        timeClock(x, H * 0.42, R * 1.35, t, { min: -t * 0.004, hr: -t * 0.0004, glow: 0.4, rings: -t * 0.0008, gears: -t * 0.001, red: 0, jitter: 0 });
        g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
        return;
      }
      g.globalAlpha = 1 - Math.max(0, fadeOut);
      g.fillStyle = bg; g.fillRect(-50, -50, W + 100, H + 100);
      // floating sand of time, flowing backwards while she rewinds
      const intro = Math.min(1, t / 900);
      g.globalAlpha *= intro;
      if (!shardsOut) timeClock(x, y, R * (0.88 + 0.12 * smoothT(0, 900, t)), t, st);
      // she stands in front of the clock, a little to the left, so its heart and hands stay free to grab
      const s = Math.min(H * 0.8, W * 0.62) / 420;
      const pose = timeGirl(x - R * 0.8, H + s * 6, s, t, st);
      muzzle = pose;
      // the red pulse of her power while time runs back
      if (t > REWIND && t < STOP) {
        g.globalCompositeOperation = 'lighter';
        const u = (t - REWIND) / (STOP - REWIND), pr = g.createRadialGradient(pose.x, pose.y, 0, pose.x, pose.y, R * (0.4 + u));
        pr.addColorStop(0, `rgba(255,60,70,${0.45 * (1 - u)})`); pr.addColorStop(1, 'rgba(255,0,20,0)');
        g.fillStyle = pr; g.fillRect(0, 0, W, H);
        g.globalCompositeOperation = 'source-over';
      }
      if (st.eyes > 0.5 && phase !== 'boom') {
        g.globalCompositeOperation = 'lighter';
        for (const [e, col] of [[pose.eyeL, '255,42,60'], [pose.eyeR, '255,194,58']]) {
          const gl = g.createRadialGradient(e.x, e.y, 0, e.x, e.y, 26);
          gl.addColorStop(0, `rgba(${col},0.9)`); gl.addColorStop(1, `rgba(${col},0)`);
          g.fillStyle = gl; g.fillRect(e.x - 30, e.y - 30, 60, 60);
        }
        g.globalCompositeOperation = 'source-over';
      }
      // the bullet flying up into XII
      if (bullet) {
        const k = Math.min(1, (t - bullet.t0) / 170), by = bullet.y + (y - R * 0.8 - bullet.y) * k;
        g.globalCompositeOperation = 'lighter'; g.strokeStyle = '#fff2c0'; g.lineWidth = 4; g.lineCap = 'round';
        g.beginPath(); g.moveTo(bullet.x, Math.min(bullet.y, by + 80)); g.lineTo(bullet.x, by); g.stroke();
        g.globalCompositeOperation = 'source-over';
      }
      // what to do
      if (phase === 'drag') {
        const pulse = 0.6 + 0.4 * Math.sin(t * 0.006);
        // the place both hands belong: XII glows
        g.globalCompositeOperation = 'lighter';
        const tx = x, ty = y - R * 0.86, gl = g.createRadialGradient(tx, ty, 0, tx, ty, R * 0.22);
        gl.addColorStop(0, `rgba(255,214,110,${0.55 * pulse})`); gl.addColorStop(1, 'rgba(255,214,110,0)');
        g.fillStyle = gl; g.fillRect(tx - R * 0.3, ty - R * 0.3, R * 0.6, R * 0.6);
        g.globalCompositeOperation = 'source-over';
        g.globalAlpha = Math.min(1, (t - STOP) / 500);
        g.font = '800 22px "Segoe UI", sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle';
        g.shadowColor = 'rgba(80,0,10,0.95)'; g.shadowBlur = 16;
        g.fillStyle = `rgba(255,236,200,${0.75 + 0.25 * pulse})`;
        const left = (st.lockMin ? 0 : 1) + (st.lockHr ? 0 : 1);
        g.fillText(left === 2 ? 'TIME WAS TURNED BACK – DRAG BOTH HANDS BACK TO XII' : 'ONE MORE – DRAG IT BACK TO XII', W / 2, Math.min(H - 40, y + R * 1.32));
        g.shadowBlur = 0;
        for (let i = 0; i < 2; i++) {
          const on = i === 0 ? st.lockMin : st.lockHr;
          g.fillStyle = on ? '#ffd36b' : 'rgba(255,200,180,0.3)';
          g.beginPath(); g.arc(W / 2 + (i - 0.5) * 30, Math.min(H - 40, y + R * 1.32) + 30, on ? 7 : 6, 0, TAU); g.fill();
        }
        g.globalAlpha = 1;
      }
      g.globalAlpha = 1;
    };
    cur.tick = (t, dt) => {
      if (phase === 'boom') {
        if (Math.random() < dt * (isReduced() ? 3 : 14)) P({ x: rnd(0, W), y: -20, vx: rnd(-30, 30), vy: rnd(60, 140), g: 60, drag: 1, max: rnd(5, 8), size: rnd(5, 12), teeth: 8 + ((Math.random() * 6) | 0), shape: 'gear', color: pick(['#d9a63a', '#f0c45a', '#b8862c']), vr: rnd(-3, 3), fadeIn: true });
        if (Math.random() < dt * (isReduced() ? 4 : 24)) P({ x: rnd(0, W), y: H + 5, vx: rnd(-20, 20), vy: -rnd(60, 170), g: 0, drag: 0.995, max: rnd(3, 5), size: rnd(0.8, 2), shape: 'dot', color: pick(['#ff2a3c', '#ffd36b', '#ff7a3c']), sway: rnd(1, 3), ph: rnd(0, TAU) });
        if (Math.random() < dt * 12) P({ x: cx + rnd(-220, 220), y: cy + rnd(-160, 160), max: rnd(0.7, 1.3), size: rnd(1.5, 3.2), shape: 'star', color: pick(cols), fadeIn: true });
        return;
      }
      const x = ccx(), y = ccy(), R = cR();
      // golden sand of time drifting around the clock (backwards while she rewinds)
      const back = t > REWIND && t < STOP;
      if (Math.random() < dt * (back ? (isReduced() ? 10 : 70) : isReduced() ? 2 : 10)) {
        const a = rnd(0, TAU), r = R * rnd(1.05, 1.5), sp = back ? -rnd(500, 1100) : rnd(30, 80);
        P({ x: x + Math.cos(a) * r, y: y + Math.sin(a) * r, vx: -Math.sin(a) * sp, vy: Math.cos(a) * sp, g: 0, drag: back ? 0.95 : 1, max: rnd(0.8, 2), size: rnd(0.8, 2.2), shape: back ? 'streak' : 'dot', color: pick(back ? ['#ff2a3c', '#ff7a7a', '#ffd36b'] : ['#ffd36b', '#fff0b0']), fadeIn: true });
      }
    };
    els.item.style.opacity = '0';
    cur.onClose = ((prev) => () => { els.item.style.opacity = ''; root.classList.remove('grabbing', 'dragging'); if (prev) prev(); })(cur.onClose);
  };

  /**
   * Miku Bakano: calm and sweet. A quiet pink evening sky, the little matcha can with its headphones sways to a
   * music box, notes drift up; it looks up, blushes, a bubble pops up – "I love you" – hearts float, and the
   * cosmetics come out of a soft glow.
   */
  SHOWS.bakano = function bakano() {
    const c = cur, cols = cur.t.colors;
    root.classList.add('bakano');
    const LOVE = 2300, REVEAL = 3900;
    const stars = Array.from({ length: 70 }, () => [Math.random(), Math.random() * 0.6, rnd(0.5, 1.6), rnd(0, TAU)]);
    const beat = (t) => Math.pow(Math.max(0, Math.cos(t / 1000 * TAU * 1.87)), 5);
    function can(x, y, s, t) {
      const b = beat(t), sway = Math.sin(t / 1000 * TAU * 0.935) * 0.07, look = smoothT(LOVE - 500, LOVE, t);
      g.save(); g.translate(x, y); g.rotate(sway); g.scale(s, s);
      // shadow
      g.fillStyle = 'rgba(40,20,60,0.25)'; g.beginPath(); g.ellipse(0, 4, 46, 9, 0, 0, TAU); g.fill();
      // little feet
      for (const sd of [-1, 1]) { g.fillStyle = '#7a5a46'; g.beginPath(); g.ellipse(sd * 16, -2, 13, 7, 0, 0, TAU); g.fill(); }
      // the can
      const body = g.createLinearGradient(-38, 0, 38, 0);
      body.addColorStop(0, '#5f9436'); body.addColorStop(0.35, '#9fd06a'); body.addColorStop(0.6, '#7fb24a'); body.addColorStop(1, '#4f7e2c');
      g.fillStyle = body; g.beginPath(); g.roundRect(-38, -128, 76, 120, 10); g.fill();
      g.fillStyle = '#fbf7ea'; g.fillRect(-38, -92, 76, 50);
      g.fillStyle = '#f3ecd2'; g.fillRect(-38, -96, 76, 5); g.fillRect(-38, -44, 76, 5);
      g.fillStyle = '#c9ced6'; g.beginPath(); g.ellipse(0, -128, 38, 8, 0, 0, TAU); g.fill();
      g.fillStyle = '#dde1e6'; g.beginPath(); g.ellipse(0, -130, 30, 5, 0, 0, TAU); g.fill();
      g.fillStyle = '#9aa0aa'; g.fillRect(-6, -134, 12, 4);
      // the face on the label
      const blink = (t / 1000 * 0.55) % 1 < 0.05;
      for (const sd of [-1, 1]) {
        g.fillStyle = '#1a1418';
        if (blink) g.fillRect(sd * 13 - 6, -70, 12, 3);
        else { g.beginPath(); g.ellipse(sd * 13, -70 - look * 3, 6, 8, 0, 0, TAU); g.fill(); g.fillStyle = '#fff'; g.beginPath(); g.arc(sd * 13 - 2, -74 - look * 3, 2.2, 0, TAU); g.fill(); }
      }
      g.fillStyle = `rgba(255,120,160,${0.45 + 0.4 * look})`; g.beginPath(); g.ellipse(-24, -58, 7, 4, 0, 0, TAU); g.ellipse(24, -58, 7, 4, 0, 0, TAU); g.fill();
      g.strokeStyle = '#3a1a20'; g.lineWidth = 2; g.lineCap = 'round'; g.beginPath(); g.arc(0, -60, 4, 0.15 * Math.PI, 0.85 * Math.PI); g.stroke();
      // arms: swaying, up to the cheeks when it says it
      const up = smoothT(LOVE - 200, LOVE + 300, t);
      for (const sd of [-1, 1]) {
        g.save(); g.translate(sd * 40, -84); g.rotate(sd * (0.25 + 0.15 * Math.sin(t / 1000 * 3 + sd) + 1.9 * up));
        g.fillStyle = '#7fb24a'; g.fillRect(-5, 0, 10, 22); g.fillStyle = '#f4ecd8'; g.beginPath(); g.arc(0, 26, 6, 0, TAU); g.fill();
        g.restore();
      }
      // headphones: band over the top, blue cups with pulsing lights
      g.strokeStyle = '#2a2a3a'; g.lineWidth = 7; g.beginPath(); g.arc(0, -110, 44, Math.PI * 1.08, Math.PI * 1.92); g.stroke();
      for (const sd of [-1, 1]) {
        g.fillStyle = '#3d86ff'; g.beginPath(); g.roundRect(sd * 46 - 9, -104, 18, 30, 7); g.fill();
        g.fillStyle = '#f2f5fa'; g.beginPath(); g.roundRect(sd * 46 - 5, -98, 10, 18, 4); g.fill();
        g.globalCompositeOperation = 'lighter';
        const gl = g.createRadialGradient(sd * 52, -89, 0, sd * 52, -89, 10 + 8 * b);
        gl.addColorStop(0, `rgba(159,208,255,${0.6 + 0.4 * b})`); gl.addColorStop(1, 'rgba(159,208,255,0)');
        g.fillStyle = gl; g.fillRect(sd * 52 - 20, -109, 40, 40);
        g.globalCompositeOperation = 'source-over';
      }
      g.restore();
    }
    cur.scene = (dt, t) => {
      const fade = Math.min(1, t / 1200);
      // a calm evening sky
      const sky = g.createLinearGradient(0, 0, 0, H);
      sky.addColorStop(0, '#1d2248'); sky.addColorStop(0.45, '#4a3f7e'); sky.addColorStop(0.78, '#e88fb4'); sky.addColorStop(1, '#ffd2c2');
      g.globalAlpha = fade; g.fillStyle = sky; g.fillRect(-50, -50, W + 100, H + 100);
      g.globalCompositeOperation = 'lighter';
      for (const [sx, sy, sz, ph] of stars) { g.globalAlpha = fade * (0.35 + 0.35 * Math.sin(t * 0.0015 + ph)); g.fillStyle = '#ffffff'; g.beginPath(); g.arc(sx * W, sy * H, sz, 0, TAU); g.fill(); }
      const mx = W * 0.8, my = H * 0.2, moon = g.createRadialGradient(mx, my, 0, mx, my, 140);
      moon.addColorStop(0, 'rgba(255,240,230,0.9)'); moon.addColorStop(0.18, 'rgba(255,230,240,0.55)'); moon.addColorStop(1, 'rgba(255,200,230,0)');
      g.globalAlpha = fade; g.fillStyle = moon; g.fillRect(mx - 140, my - 140, 280, 280);
      // a soft heart glow when it says it
      const lv = smoothT(LOVE, LOVE + 600, t) * (1 - 0.6 * smoothT(REVEAL, REVEAL + 1500, t));
      if (lv > 0.01) { const hg = g.createRadialGradient(W / 2, H * 0.5, 0, W / 2, H * 0.5, Math.max(W, H) * 0.6); hg.addColorStop(0, `rgba(255,150,190,${0.35 * lv})`); hg.addColorStop(1, 'rgba(255,150,190,0)'); g.fillStyle = hg; g.fillRect(0, 0, W, H); }
      g.globalCompositeOperation = 'source-over';
      // soft hills
      g.globalAlpha = fade; g.fillStyle = '#3a2c5c';
      g.beginPath(); g.moveTo(0, H); for (let x = 0; x <= W; x += 20) g.lineTo(x, H * 0.86 + Math.sin(x * 0.006) * 18); g.lineTo(W, H); g.fill();
      // the little can, sliding a bit aside for the reveal
      const out = smoothT(REVEAL, REVEAL + 900, t), s = Math.min(1.5, H / 520);
      g.globalAlpha = fade;
      can(W / 2 + out * Math.min(W * 0.32, 360), H * 0.86 + 4 + out * 10, s * (1 - 0.25 * out), t);
      // the speech bubble
      const k = smoothT(LOVE, LOVE + 380, t) * (1 - smoothT(REVEAL - 200, REVEAL + 300, t));
      if (k > 0.01) {
        const bx = W / 2 + 60 * s, by = H * 0.86 - 210 * s, sc = s * (0.4 + 0.6 * k) * (1 + 0.04 * Math.sin(t * 0.004));
        g.save(); g.translate(bx, by); g.scale(sc, sc); g.globalAlpha = k;
        g.fillStyle = '#ffffff'; g.strokeStyle = '#1a1418'; g.lineWidth = 3.5;
        g.beginPath(); g.moveTo(-30, 30); g.lineTo(-52, 62); g.lineTo(2, 34); g.closePath(); g.fill(); g.stroke();
        g.beginPath(); g.ellipse(0, 0, 96, 46, 0, 0, TAU); g.fill(); g.stroke();
        g.beginPath(); g.moveTo(-26, 28); g.lineTo(-44, 54); g.lineTo(0, 30); g.closePath(); g.fill();
        g.fillStyle = '#1a1418'; g.font = '900 30px "Segoe UI", "Arial Rounded MT Bold", sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle';
        g.fillText('I love you', -10, 2);
        heart(66, 0, 11, '#ff6f9a'); heart(56, -26, 5, '#ff9cbc');
        g.restore();
      }
      g.globalAlpha = 1;
    };
    cur.tick = (t, dt) => {
      // notes drifting up to the music box, hearts after it said it
      if (Math.random() < dt * (isReduced() ? 1 : 3.2)) P({ x: rnd(W * 0.15, W * 0.85), y: H + 10, vx: rnd(-10, 10), vy: -rnd(40, 75), g: 0, drag: 1, max: rnd(7, 10), size: rnd(5, 9), shape: 'note', dbl: Math.random() < 0.4, color: pick(['#9fd0ff', '#b8e88a', '#ffd6e6', '#ffffff']), sway: rnd(0.6, 1.2), ph: rnd(0, TAU), fadeIn: true });
      if (t > LOVE && Math.random() < dt * (isReduced() ? 1 : 4)) P({ x: rnd(W * 0.1, W * 0.9), y: H + 10, vx: rnd(-8, 8), vy: -rnd(35, 70), g: 0, drag: 1, max: rnd(7, 10), size: rnd(5, 10), shape: 'heart', color: pick(['#ff9cbc', '#ff6f9a', '#ffc4d8']), sway: rnd(0.5, 1), ph: rnd(0, TAU), fadeIn: true });
      if (Math.random() < dt * 5) P({ x: rnd(0, W), y: rnd(0, H * 0.8), max: rnd(1.2, 2.2), size: rnd(1, 2.2), shape: 'star', color: '#ffffff', fadeIn: true, vr: 0 });
    };
    at(LOVE, () => {
      for (let i = 0; i < (isReduced() ? 6 : 26); i++) { const a = rnd(0, TAU), sp = rnd(40, 160); P({ x: W / 2 + 60, y: H * 0.86 - 210 * Math.min(1.5, H / 520), vx: Math.cos(a) * sp, vy: Math.sin(a) * sp - 40, g: -10, drag: 0.97, max: rnd(1.5, 2.5), size: rnd(4, 8), shape: 'heart', color: pick(['#ff9cbc', '#ff6f9a', '#ffffff']) }); }
    });
    at(REVEAL, () => {
      root.classList.add('blast');
      flash('rgba(255,220,235,0.5)', 900);
      cur.rings.push({ x: cx, y: cy, r: 20, vr: 420, life: 0, max: 1.6, w: 3, color: '#ffc4d8' });
      cur.rings.push({ x: cx, y: cy, r: 10, vr: 300, life: 0, max: 2, w: 2, color: '#9fd0ff' });
      for (let i = 0; i < (isReduced() ? 10 : 46); i++) { const a = rnd(0, TAU), sp = rnd(60, 260); P({ vx: Math.cos(a) * sp, vy: Math.sin(a) * sp, g: -8, drag: 0.97, max: rnd(2.5, 4), size: rnd(4, 9), shape: pick(['heart', 'note', 'star']), dbl: Math.random() < 0.4, color: pick(cols), sway: rnd(0.5, 1), ph: rnd(0, TAU) }); }
      cur.rays = { a: 0, target: 0.35, spin: 0, speed: 0.05, count: 16, colors: ['#ffd6e6', '#9fd0ff', '#ffffff'] };
      show(els.item, 'pop');
      at(c.time + 450, () => { els.rarity.textContent = 'MIKU BAKANO'; show(els.rarity); });
      at(c.time + 700, () => show(els.title));
      at(c.time + 950, () => show(els.sub));
    });
    els.item.style.opacity = '0';
    at(REVEAL - 50, () => { els.item.style.opacity = ''; });
    cur.onClose = ((prev) => () => { els.item.style.opacity = ''; if (prev) prev(); })(cur.onClose);
  };

  /**
   * A new badge. lvl 1 (rare) … 5 (the rarest):
   *  1 – the badge pops in with a ring and sparkles.
   *  2 – energy is sucked into a point, the badge slams down: shockwave, lightning arcs around it.
   *  3 – a pillar of light comes down, the badge falls through it spinning like a coin and lands in a golden blast.
   *  4 – the screen dims, rainbow light implodes into the centre, crackling – then it bursts: prism rings, rays, lightning.
   *  5 – the void: everything (the launcher too) is pulled into a black hole crackling with lightning, it collapses into a
   *      white-out, the badge comes out glitching, with five shockwaves, rays, fireworks and debris orbiting it.
   */
  function bolt(x1, y1, x2, y2, color, w, jag) {
    const n = 9, pts = [[x1, y1]];
    for (let i = 1; i < n; i++) {
      const k = i / n, nx = -(y2 - y1), ny = x2 - x1, l = Math.hypot(nx, ny) || 1, o = rnd(-jag, jag);
      pts.push([x1 + (x2 - x1) * k + (nx / l) * o, y1 + (y2 - y1) * k + (ny / l) * o]);
    }
    pts.push([x2, y2]);
    g.globalCompositeOperation = 'lighter';
    for (const [lw, a] of [[w * 4, 0.18], [w * 1.8, 0.5], [w * 0.7, 1]]) {
      g.strokeStyle = a === 1 ? '#ffffff' : color; g.globalAlpha = a; g.lineWidth = lw; g.lineJoin = 'round';
      g.beginPath(); pts.forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y))); g.stroke();
    }
    g.globalAlpha = 1;
  }
  /** 2.42: a tournament place. The steps rise 3 - 2 - 1, the players drop onto them, you land last. o.reward: an element. */
  SHOWS.podium = function podium(o, place) {
    const cols = cur.t.colors, few = isReduced(), HIT = [0, 2100, 1700, 1500][place];
    const el = (n) => els.item.querySelector(`.c${n}`);
    const drop = (n) => { const w = el(n) && el(n).querySelector('.pod-who'); if (w) show(w); };
    let spot = 0;
    els.sub.textContent = '';
    if (o.reward) els.sub.append(o.reward);
    els.title.textContent = '';
    show(els.item);
    [3, 2, 1].forEach((n, i) => at(150 + i * 330, () => { if (el(n)) { el(n).classList.add('up'); cur.shake = 5; } }));
    [3, 2, 1].filter((n) => n !== place).forEach((n, i) => at(1050 + i * 230, () => drop(n)));
    at(HIT - 420, () => drop(place));
    cur.scene = (dt, t) => {
      // two search lights that meet on you
      spot = Math.min(1, spot + dt * 1.6);
      const me = el(place), r = me && me.getBoundingClientRect(), x = r ? r.left + r.width / 2 : cx, y = r ? r.top + 60 : cy;
      const k = Math.min(1, t / HIT), e = 1 - Math.pow(1 - k, 3);
      g.globalCompositeOperation = 'lighter';
      for (const s of [-1, 1]) {
        const tx = x + s * (1 - e) * W * 0.4 * Math.cos(t / 260), sx = W / 2 + s * W * 0.42;
        const gr = g.createLinearGradient(sx, 0, tx, y);
        gr.addColorStop(0, cols[0]); gr.addColorStop(1, 'rgba(0,0,0,0)');
        g.globalAlpha = 0.2 * spot; g.fillStyle = gr;
        g.beginPath(); g.moveTo(sx - 10, -10); g.lineTo(sx + 10, -10); g.lineTo(tx + 80, y + 60); g.lineTo(tx - 80, y + 60); g.closePath(); g.fill();
      }
    };
    at(HIT, () => {
      flash(['', 'rgba(255,215,110,0.85)', 'rgba(215,228,245,0.6)', 'rgba(255,175,110,0.5)'][place], [0, 850, 600, 500][place]);
      cur.shake = [0, 24, 14, 9][place];
      ring('#ffffff', { w: 9, speed: 1600, life: 0.6 }); ring(cols[0], { w: 7 });
      if (place === 1) ring(cols[3], { w: 5, speed: 520, life: 1.1 });
      burst(few ? 16 : [0, 200, 110, 70][place], { shape: place === 1 ? ['coin', 'star', 'dot'] : ['star', 'dot'], min: 180, max: [0, 1050, 760, 600][place], g: 260, sMin: 2, sMax: 6, life: 2.2 });
      confetti(few ? 10 : [0, 120, 70, 45][place], cols);
      if (place < 3) cur.rays = { a: 0, target: place === 1 ? 0.8 : 0.35, spin: 0, speed: 0.2, count: 18, colors: cols };
      const crown = els.item.querySelector('.pod-crown'); if (crown) show(crown);
    });
    at(HIT + 250, () => show(els.rarity));
    at(HIT + 420, () => { if (place === 1) letters(els.title, o.title, 70); else els.title.textContent = o.title; show(els.title); });
    at(HIT + 900, () => show(els.sub));
    if (!few) {
      const n = [0, 13, 4, 0][place];
      for (let i = 0; i < n; i++) at(HIT + 700 + i * 520, () => firework(rnd(W * 0.08, W * 0.92), rnd(H * 0.08, H * 0.38), pick([cols, ['#ffffff', cols[0]]])));
      if (place === 1) for (const d of [2200, 4400, 6600]) at(HIT + d, () => confetti(80, cols, pick(['confetti', 'coin'])));
    }
    cur.tick = (t, dt) => {
      if (t > HIT && Math.random() < dt * [0, 24, 14, 9][place]) P({ x: cx + rnd(-230, 230), y: cy + rnd(-150, 120), max: rnd(0.6, 1.3), size: rnd(1.5, 3.5), shape: 'star', color: pick(cols), fadeIn: true });
    };
  };

  SHOWS.badge = function badge(o, lvl) {
    const c = cur, cols = cur.t.colors;
    root.classList.add(`badge-l${lvl}`);
    const bolts = []; // { x1, y1, x2, y2, life, max, color, w }
    let zap = 0, pillar = 0, pillarTo = 0, dark = 0, darkTo = 0;
    const spawnBolt = (r0, r1, w = 2.5) => {
      const a = rnd(0, TAU), a2 = a + rnd(-0.5, 0.5);
      bolts.push({ x1: cx + Math.cos(a) * r0, y1: cy + Math.sin(a) * r0, x2: cx + Math.cos(a2) * r1, y2: cy + Math.sin(a2) * r1, life: 0, max: rnd(0.08, 0.2), color: pick(cols), w });
    };
    const converge = (n, r0, r1, wait = [0, 0.3]) => {
      for (let i = 0; i < n; i++) {
        const a = rnd(0, TAU), r = rnd(r0, r1);
        P({ x: cx + Math.cos(a) * r, y: cy + Math.sin(a) * r, vx: -Math.sin(a) * rnd(80, 260), vy: Math.cos(a) * rnd(80, 260), max: 3, size: rnd(1.5, 3.5), shape: pick(['dot', 'star', 'streak']), color: pick(cols), target: { x: cx, y: cy }, wait: rnd(...wait), fadeIn: true });
      }
    };
    const label = ['', 'RARE BADGE', 'EPIC BADGE', 'LEGENDARY BADGE', 'MYTHIC BADGE', 'ULTRA BADGE'][lvl];
    const texts = (at0) => {
      at(at0, () => { els.rarity.textContent = label; show(els.rarity); });
      at(at0 + 160, () => { if (lvl === 3) letters(els.title, els.title.textContent, 45); show(els.title); });
      at(at0 + 380, () => show(els.sub));
    };
    cur.scene = (dt, t) => {
      dark += (darkTo - dark) * Math.min(1, dt * 3);
      pillar += (pillarTo - pillar) * Math.min(1, dt * 4);
      if (dark > 0.01) { g.globalCompositeOperation = 'source-over'; g.globalAlpha = dark; g.fillStyle = '#000'; g.fillRect(0, 0, W, H); g.globalAlpha = 1; }
      if (pillar > 0.01) {
        // a column of light from the top of the screen down to the badge
        g.globalCompositeOperation = 'lighter';
        const w = 70 + 90 * pillar + Math.sin(t * 0.02) * 6;
        const gr = g.createLinearGradient(cx - w, 0, cx + w, 0);
        gr.addColorStop(0, 'rgba(255,200,90,0)'); gr.addColorStop(0.5, `rgba(255,236,170,${0.55 * pillar})`); gr.addColorStop(1, 'rgba(255,200,90,0)');
        g.fillStyle = gr; g.fillRect(cx - w, 0, w * 2, cy + 40);
        const core = g.createLinearGradient(cx - 10, 0, cx + 10, 0);
        core.addColorStop(0, 'rgba(255,255,255,0)'); core.addColorStop(0.5, `rgba(255,255,255,${0.8 * pillar})`); core.addColorStop(1, 'rgba(255,255,255,0)');
        g.fillStyle = core; g.fillRect(cx - 10, 0, 20, cy + 40);
        g.globalCompositeOperation = 'source-over';
      }
    };
    cur.over = (dt) => {
      for (let i = bolts.length - 1; i >= 0; i--) {
        const b = bolts[i];
        b.life += dt;
        if (b.life > b.max) { bolts.splice(i, 1); continue; }
        bolt(b.x1, b.y1, b.x2, b.y2, b.color, b.w, Math.hypot(b.x2 - b.x1, b.y2 - b.y1) * 0.12);
      }
      g.globalCompositeOperation = 'source-over';
    };
    const sparkle = (rate, r = 170) => (t, dt) => { if (Math.random() < dt * rate) P({ x: cx + rnd(-r, r), y: cy + rnd(-r * 0.8, r * 0.8), max: rnd(0.6, 1.3), size: rnd(1.5, 3.5), shape: 'star', color: pick(cols), fadeIn: true }); };

    if (lvl === 1) {
      at(0, () => { show(els.item, 'pop'); ring(cols[0], { w: 6 }); ring('#ffffff', { speed: 1300, w: 3, life: 0.5 }); burst(isReduced() ? 12 : 60, { shape: ['dot', 'star'], min: 120, max: 520 }); cur.shake = 6; });
      texts(220);
      cur.tick = sparkle(14);
      return;
    }
    if (lvl === 2) {
      const SLAM = 650;
      at(0, () => converge(isReduced() ? 10 : 70, 180, 420, [0, 0.15]));
      at(SLAM, () => {
        show(els.item, 'slam');
        flash('rgba(199,125,255,0.6)', 500); cur.shake = 16;
        ring(cols[0], { w: 9 }); ring('#ffffff', { speed: 1500, w: 4, life: 0.5 }); ring(cols[2], { speed: 600, w: 5, life: 1 });
        burst(isReduced() ? 16 : 120, { shape: ['streak', 'star', 'dot'], min: 220, max: 900 });
        for (let i = 0; i < 6; i++) spawnBolt(40, rnd(160, 300), 3);
        zap = 1;
      });
      texts(SLAM + 250);
      cur.tick = (t, dt) => {
        if (zap && t < SLAM + 1800 && Math.random() < dt * 9) spawnBolt(50, rnd(120, 240), 2);
        if (t > SLAM) sparkle(18)(t, dt);
      };
      return;
    }
    if (lvl === 3) {
      const LAND = 1300;
      at(0, () => { pillarTo = 0.45; darkTo = 0.35; });
      at(300, () => converge(isReduced() ? 8 : 50, 220, 480, [0.2, 0.6]));
      at(700, () => { pillarTo = 1; show(els.item, 'coin'); });
      at(LAND, () => {
        flash('rgba(255,215,110,0.85)', 800); cur.shake = 22; pillarTo = 0.25; darkTo = 0;
        ring('#fff1c2', { w: 12, speed: 1700 }); ring(cols[0], { w: 8 }); ring(cols[1], { w: 5, speed: 520, life: 1.1 });
        burst(isReduced() ? 20 : 170, { shape: ['dot', 'star', 'coin'], min: 200, max: 1000, g: 300, sMin: 2, sMax: 6, life: 2.2 });
        cur.rays = { a: 0, target: 0.75, spin: 0, speed: 0.22, count: 18, colors: cols };
        confetti(isReduced() ? 10 : 60, cols, 'coin');
      });
      texts(LAND + 250);
      cur.tick = (t, dt) => { if (t > LAND) sparkle(22)(t, dt); };
      return;
    }
    if (lvl === 4) {
      const BOOM = 1700;
      at(0, () => { darkTo = 0.75; });
      cur.tick = (t, dt) => {
        if (t < BOOM) {
          // rainbow light imploding into the centre, crackling more and more
          if (Math.random() < dt * (isReduced() ? 20 : 140)) converge(1, 260, 560, [0, 0.05]);
          cur.shake = Math.max(0, (t - 600) / 180);
          if (t > 700 && Math.random() < dt * (t / 300)) spawnBolt(20, rnd(60, 160), 2);
        } else {
          sparkle(28, 200)(t, dt);
          if (t < BOOM + 2200 && Math.random() < dt * 6) spawnBolt(60, rnd(180, 340), 2.5);
        }
      };
      at(BOOM, () => {
        darkTo = 0.2;
        flash('#ffffff', 1000); cur.shake = 26;
        ['#ffffff', ...cols].forEach((col, i) => ring(col, { w: 12 - i * 2, speed: 1800 - i * 260, life: 0.6 + i * 0.15 }));
        burst(isReduced() ? 24 : 240, { shape: ['streak', 'star', 'dot'], min: 260, max: 1400, sMin: 1.5, sMax: 4.5, life: 2 });
        for (let i = 0; i < 10; i++) spawnBolt(40, rnd(220, 420), 3.5);
        cur.rays = { a: 0, target: 0.85, spin: 0, speed: -0.3, count: 22, colors: cols };
        show(els.item, 'reveal');
        root.classList.add('blast');
      });
      texts(BOOM + 300);
      at(BOOM + 700, () => !isReduced() && confetti(80, cols));
      return;
    }
    // lvl 5: the void
    const COLLAPSE = 2400, BOOM = 2560;
    root.classList.add('void');
    darkTo = 0;
    cur.hole = { r: 0, target: 70, ease: 1.6, spin: 0 };
    if (!isReduced()) swallow(true);
    at(COLLAPSE, () => { root.classList.remove('swallow'); cur.hole.target = 0; cur.hole.ease = 14; });
    at(1700, () => { cur.hole.target = 96; cur.hole.ease = 5; });
    cur.tick = (t, dt) => {
      if (t < COLLAPSE) {
        cur.shake = Math.min(11, t / 220);
        const n = isReduced() ? 1 : Math.round(dt * 300);
        for (let i = 0; i < n; i++) {
          P({ polar: true, pr: Math.hypot(W, H) * rnd(0.32, 0.6), pa: rnd(0, TAU), vr: -rnd(40, 160), va: rnd(1.2, 2.4), max: 6, size: rnd(1, 2.8), shape: 'streak', color: pick(cols) });
        }
        // lightning crawling over the hole's rim
        if (cur.hole && Math.random() < dt * (6 + t / 160)) spawnBolt(cur.hole.r * 0.9, cur.hole.r * rnd(1.6, 3.2), 2.5);
      } else if (t > BOOM + 300) {
        if (Math.random() < dt * 40) P({ orbit: rnd(130, 220), pa: rnd(0, TAU), va: rnd(0.8, 1.7), max: rnd(1.4, 2.6), size: rnd(1, 2.6), shape: 'dot', color: pick(cols), fadeIn: true });
        if (t < BOOM + 3000 && Math.random() < dt * 8) spawnBolt(60, rnd(200, 380), 3);
        sparkle(30, 220)(t, dt);
      }
    };
    at(BOOM, () => {
      flash('#ffffff', 1300); cur.shake = 34; cur.hole = null;
      for (const p of cur.parts) if (p.polar) { p.polar = false; const a = rnd(0, TAU), s = rnd(500, 1500); p.vx = Math.cos(a) * s; p.vy = Math.sin(a) * s; p.drag = 0.94; p.max = p.life + rnd(0.5, 1.4); }
      ['#ffffff', ...cols].forEach((col, i) => setTimeout(() => cur === c && ring(col, { w: 14 - i * 2, speed: 2100 - i * 280, life: 0.7 + i * 0.15 }), i * 90));
      burst(isReduced() ? 30 : 320, { shape: ['streak', 'streak', 'star', 'dot'], min: 250, max: 1600, sMin: 1.5, sMax: 5, life: 2.2 });
      for (let i = 0; i < 16; i++) spawnBolt(50, rnd(260, 520), 4);
      cur.rays = { a: 0, target: 0.95, spin: 0, speed: 0.45, count: 26, colors: cols };
      show(els.item, 'reveal');
      els.item.classList.add('glitch');
      root.classList.add('blast');
    });
    texts(BOOM + 400);
    if (!isReduced()) for (let i = 0; i < 7; i++) at(BOOM + 900 + i * 420, () => firework(rnd(W * 0.12, W * 0.88), rnd(H * 0.12, H * 0.4), [pick(cols), '#ffffff', pick(cols)]));
    at(BOOM + 1200, () => !isReduced() && confetti(100, cols));
  };

  /**
   * The Chosen One: the launcher reacts. 'kneel' – every layer sinks, darkens and turns golden; 'rise' – it comes back
   * up bathed in light; 'after' (when the show closes) – a golden glow sweeps over it and feathers float down for a while.
   */
  let blessTimer = 0;
  function bless(mode) {
    const body = document.body;
    const layers = [...body.children].filter((el) => el !== root && el.id !== 'blessing' && !['SCRIPT', 'STYLE', 'LINK'].includes(el.tagName));
    if (mode === 'kneel') {
      clearTimeout(blessTimer);
      for (const el of layers) el.classList.add('cel-sw');
      body.classList.remove('cel-rise', 'cel-blessed');
      body.classList.add('cel-kneel');
    } else if (mode === 'rise') {
      body.classList.remove('cel-kneel');
      body.classList.add('cel-rise');
    } else if (mode === 'after' && (body.classList.contains('cel-rise') || body.classList.contains('cel-kneel'))) {
      body.classList.remove('cel-kneel', 'cel-rise');
      for (const el of layers) el.classList.remove('cel-sw');
      let veil = document.getElementById('blessing');
      if (!veil) { veil = document.createElement('div'); veil.id = 'blessing'; body.append(veil); }
      veil.innerHTML = '<div class="bless-sweep"></div>' + Array.from({ length: 26 }, (_, i) =>
        `<i style="left:${(i * 37) % 100}%;animation-delay:${(i * 0.23) % 4}s;animation-duration:${5 + (i % 5)}s;--s:${0.6 + (i % 4) * 0.2}"></i>`).join('');
      body.classList.add('cel-blessed');
      blessTimer = setTimeout(() => { body.classList.remove('cel-blessed'); veil.remove(); }, 9000);
    }
  }

  /**
   * ULTRA: everything behind the overlay (the whole window) is pulled into the black hole – it shrinks,
   * spins and blurs toward the hole's centre. swallow(false) brings it back with a springy pop.
   */
  let returnTimer = 0;
  function swallow(on) {
    const body = document.body;
    const layers = [...body.children].filter((el) => el !== root && !['SCRIPT', 'STYLE', 'LINK'].includes(el.tagName));
    clearTimeout(returnTimer);
    if (on) {
      for (const el of layers) {
        const r = el.getBoundingClientRect();
        el.style.transformOrigin = `${cx - r.left}px ${cy - r.top}px`;
        el.classList.add('cel-sw');
      }
      body.classList.remove('cel-return');
      body.classList.add('cel-swallowing');
      root.classList.add('swallow');
    } else if (body.classList.contains('cel-swallowing')) {
      body.classList.remove('cel-swallowing');
      body.classList.add('cel-return');
      returnTimer = setTimeout(() => {
        body.classList.remove('cel-return');
        for (const el of layers) { el.classList.remove('cel-sw'); el.style.transformOrigin = ''; }
      }, 1000);
    }
  }

  // ------------------------------------------------------------------ 2.28: the holiday bundles
  // Christmas, Halloween, Easter, Oktoberfest and New Year each tell their own little story before the cosmetics appear.
  // sfx.js plays the same timelines (TRACKS.xmas / halloween / easter / oktoberfest / newyear).
  const ease = (k) => { k = Math.max(0, Math.min(1, k)); return k * k * (3 - 2 * k); };
  const span = (t, a, b) => Math.max(0, Math.min(1, (t - a) / (b - a)));
  const lerp = (a, b, k) => a + (b - a) * k;
  const FONT = () => getComputedStyle(document.documentElement).getPropertyValue('--display').trim() || 'Outfit, sans-serif';

  /** The player's skin (o.skin: a data URL) as an image. */
  function skinImage(src) { const im = new Image(); if (src) im.src = src; return im; }
  /**
   * A Minecraft player seen from the side, drawn from the skin texture: feet at (x, y), s screen pixels per skin pixel.
   * p: { face: 1 = looking right, walk: leg swing (rad), arm: near arm raised forward (rad), head: looking up (rad) }
   */
  function mcPlayer(img, x, y, s, p = {}) {
    // a skin is an <img> (data URL) or, for the other people in a story, a painted canvas (paintSkin)
    const cvs = img && img.tagName === 'CANVAS';
    const ok = img && (cvs || (img.complete && img.naturalWidth >= 64));
    const tall = ok && (cvs ? img.height >= 64 : img.naturalHeight >= 64);
    // 2.29.2: kneel (0..1, legs folded, body lowered), lean (rad, upper body forward), tint [colour, alpha] (backlit /
    // silhouette), ice (0..1: frozen from the feet up)
    const kneel = p.kneel || 0, lean = p.lean || 0, tint = p.tint, ice = p.ice || 0, A = p.alpha ?? 1;
    g.save(); g.translate(x, y + kneel * 7 * s); g.scale(s * (p.face || 1), s);
    g.imageSmoothingEnabled = false;
    g.globalCompositeOperation = 'source-over'; g.globalAlpha = A;
    const FALL = { leg: '#2f3a8a', arm: '#c69373', body: '#2ea7b5', head: '#a5765a' };
    const part = (kind, uv, over, w, h, px, py, ang, dx, dy, dark, upper) => {
      g.save();
      if (upper && lean) { g.translate(0, -12); g.rotate(lean); g.translate(0, 12); }
      g.translate(px, py); g.rotate(ang);
      if (ok) {
        g.drawImage(img, uv[0], uv[1], w, h, dx, dy, w, h);
        if (over && tall) g.drawImage(img, over[0], over[1], w, h, dx, dy, w, h);
      } else { g.fillStyle = FALL[kind]; g.fillRect(dx, dy, w, h); }
      if (dark) { g.fillStyle = `rgba(0,0,0,${dark})`; g.fillRect(dx, dy, w, h); }
      if (tint) { g.globalAlpha = A * tint[1]; g.fillStyle = tint[0]; g.fillRect(dx, dy, w, h); g.globalAlpha = A; }
      if (ice > 0) {
        // the rows below the frost line turn to ice: pale blue, a bright edge, a glint down the side
        const r0 = Math.max(dy, -py - ice * 34);
        if (r0 < dy + h) {
          g.fillStyle = 'rgba(176,226,255,0.8)'; g.fillRect(dx, r0, w, dy + h - r0);
          g.fillStyle = 'rgba(255,255,255,0.55)'; g.fillRect(dx + w * 0.2, r0, w * 0.18, dy + h - r0);
          if (ice < 1) { g.fillStyle = '#ffffff'; g.fillRect(dx, r0, w, 0.7); }
        }
      }
      g.restore();
    };
    const walk = p.walk || 0, arm = p.arm ?? -walk, farArm = p.farArm ?? walk;
    const nearLeg = walk - kneel * 1.45, farLeg = -walk - kneel * -1.3;
    part('leg', tall ? [16, 52] : [0, 20], tall ? [0, 52] : null, 4, 12, 0, -12, farLeg, -2, 0, 0.35);
    part('arm', tall ? [32, 52] : [40, 20], tall ? [48, 52] : null, 4, 12, 0, -22, -farArm, -2, -2, 0.35, true);
    part('body', [16, 20], [16, 36], 4, 12, 0, -24, 0, -2, 0, 0, true);
    part('leg', [0, 20], [0, 36], 4, 12, 0, -12, nearLeg, -2, 0, 0);
    part('head', [0, 8], [32, 8], 8, 8, 0, -24, -(p.head || 0), -4, -8, 0, true);
    part('arm', [40, 20], [40, 36], 4, 12, 0, -22, -arm, -2, -2, 0, true);
    g.restore();
  }
  /** Where the near hand is with every pose option (lean, kneel, face) – for a sword, a book or a raised fist. */
  function handPos(x, y, s, p = {}) {
    const arm = p.arm || 0, lean = p.lean || 0, f = p.face || 1;
    const hx0 = Math.sin(arm) * 11, ry = -22 + Math.cos(arm) * 11 + 12, c = Math.cos(lean), sn = Math.sin(lean);
    const hx = hx0 * c - ry * sn, hy = hx0 * sn + ry * c - 12;
    return [x + hx * s * f, y + (p.kneel || 0) * 7 * s + hy * s];
  }
  /** A 64×64 skin painted from a few colours, for the other people in a story: {skin, hair, long, eye, coat, trim, hand, pants, boots, coatLong}. */
  function paintSkin(c) {
    const cv = document.createElement('canvas'); cv.width = cv.height = 64;
    const x = cv.getContext('2d');
    const R = (col, a, b, w, h) => { x.fillStyle = col; x.fillRect(a, b, w, h); };
    // the head's right side (face to the right): skin, hair on top and at the back, one eye
    R(c.skin, 0, 8, 8, 8); R(c.hair, 0, 8, 8, 2); R(c.hair, 0, 8, c.long ? 4 : 3, c.long ? 8 : 6); R(c.hair, 7, 10, 1, 1);
    R(c.eye || '#1a1a2a', 6, 12, 1, 1); R('#ffffff', 5, 12, 1, 1);
    for (const [ax, ay] of [[40, 20], [32, 52]]) { R(c.coat, ax, ay, 4, 12); R(c.trim || c.coat, ax, ay + 7, 4, 1); R(c.hand || c.skin, ax, ay + 10, 4, 2); }
    R(c.coat, 16, 20, 4, 12); R(c.trim || c.coat, 16, 28, 4, 1); R(c.trim || c.coat, 19, 20, 1, 12);
    if (c.long) R(c.hair, 16, 20, 1, 7);
    for (const [lx, ly] of [[0, 20], [16, 52]]) { R(c.pants, lx, ly, 4, 12); if (c.coatLong) R(c.coat, lx, ly, 4, 6); R(c.boots, lx, ly + 8, 4, 4); }
    return cv;
  }
  /** Where the near hand is (for a held item or the spark of a fuse). */
  const handAt = (x, y, s, arm, face = 1) => [x + face * Math.sin(arm) * 10 * s, y - 22 * s + Math.cos(arm) * 10 * s];

  /** A night sky's stars: [x, y, size, phase, speed]. */
  const makeStars = (n, maxY) => Array.from({ length: n }, () => [rnd(0, W), Math.pow(Math.random(), 1.5) * maxY, rnd(0.5, 1.8), rnd(0, TAU), rnd(0.6, 2.4)]);
  function drawStars(list, t, a = 1, color = '#ffffff') {
    g.globalCompositeOperation = 'lighter';
    g.fillStyle = color;
    for (const [x, y, r, ph, sp] of list) {
      g.globalAlpha = a * (0.45 + 0.55 * Math.sin(t * 0.001 * sp + ph)) * 0.9;
      g.fillRect(x, y, r, r);
      if (r > 1.6) { g.globalAlpha *= 0.5; g.fillRect(x - r * 1.5, y + r / 2 - 0.4, r * 4, 0.8); g.fillRect(x + r / 2 - 0.4, y - r * 1.5, 0.8, r * 4); }
    }
    g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
  }
  /** A 16×16 Minecraft-style block texture on its own canvas (grass on top, or snow, or plain dirt). */
  function blockTexture(top) {
    const c = document.createElement('canvas'); c.width = c.height = 16;
    const x = c.getContext('2d');
    const dirt = ['#6b4a2f', '#7a5535', '#5c3f27', '#866041', '#5a3a22'];
    const grass = top === 'snow' ? ['#f4f8ff', '#e2ecfa', '#ffffff', '#d5e2f4'] : ['#5d9c3a', '#4f8a31', '#6cae45', '#447a2a'];
    for (let i = 0; i < 16; i++) for (let j = 0; j < 16; j++) { x.fillStyle = pick(dirt); x.fillRect(i, j, 1, 1); }
    if (top) for (let i = 0; i < 16; i++) { const d = 3 + ((Math.random() * 2.4) | 0); for (let j = 0; j < d; j++) { x.fillStyle = pick(grass); x.fillRect(i, j, 1, 1); } }
    return c;
  }
  function drawBlocks(tex, y, bs, shade = 0) {
    g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1;
    g.imageSmoothingEnabled = false;
    for (let x = -((bs * 0.37) | 0), i = 0; x < W; x += bs, i++) {
      g.drawImage(tex[i % tex.length], x, y, bs, bs);
      g.drawImage(tex[(i + 3) % tex.length], x, y + bs, bs, bs);
    }
    if (shade) { g.fillStyle = `rgba(6,4,24,${shade})`; g.fillRect(0, y, W, H - y); }
    g.imageSmoothingEnabled = true;
  }
  /** Points inside a text, for particles that write it (sampled every `step` pixels). */
  function textPoints(text, font, x, y, step) {
    const c = document.createElement('canvas'); c.width = W; c.height = H;
    const x2 = c.getContext('2d');
    x2.font = font; x2.textAlign = 'center'; x2.textBaseline = 'middle'; x2.fillStyle = '#fff';
    x2.fillText(text, x, y);
    const d = x2.getImageData(0, 0, W, H).data, out = [];
    for (let j = 0; j < H; j += step) for (let i = 0; i < W; i += step) if (d[(j * W + i) * 4 + 3] > 140) out.push({ x: i, y: j });
    return out;
  }
  /** A big story text in the sky that pops in (k: 0..1). */
  function bigText(text, x, y, size, k, fill, glow) {
    if (k <= 0) return;
    g.save();
    g.globalCompositeOperation = 'source-over'; g.globalAlpha = Math.min(1, k * 1.5);
    g.translate(x, y); const sc = 0.6 + 0.4 * (1 - Math.pow(1 - Math.min(1, k), 3)) + Math.sin(Math.min(1, k) * Math.PI) * 0.12; g.scale(sc, sc);
    g.font = `900 ${size}px ${FONT()}`; g.textAlign = 'center'; g.textBaseline = 'middle';
    g.shadowColor = glow; g.shadowBlur = 36;
    g.fillStyle = fill; g.fillText(text, 0, 0);
    g.shadowBlur = 0;
    g.restore();
  }

  // ---- New Year: you walk out into a starry night, light a rocket – and 2027 is written across the sky
  SHOWS.newyear = function newyear(o) {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const img = skinImage(o.skin);
    const s = Math.max(3, Math.round((H * 0.27) / 32)), bs = 16 * s;
    const gy = Math.round(H - bs * 1.05);
    const WALK = 2600, REACH = 2600, LIGHT = 3000, LAUNCH = 3500, BOOM = 4800, REVEAL = 6000;
    const px1 = Math.round(W * 0.2), rx = px1 + 13 * s, rBase = gy - bs; // the rocket stands on a block in front of you
    const bx = W / 2, by = Math.max(96, H * 0.17);
    const stars = makeStars(isReduced() ? 120 : 340, gy);
    const milky = Array.from({ length: isReduced() ? 150 : 600 }, () => { const u = Math.random(); return [u * W, H * 0.02 + u * H * 0.38 + (Math.random() + Math.random() - 1) * H * 0.07, rnd(0.4, 1.1), rnd(0.08, 0.4)]; });
    const tex = Array.from({ length: 6 }, () => blockTexture('grass'));
    const fsize = Math.min(W * 0.2, H * 0.2);
    const pts = textPoints('2027', `900 ${fsize}px ${FONT()}`, bx, by, isReduced() ? 9 : 6);
    const hills = [rnd(0, TAU), rnd(0, TAU)];
    let rocket = null, glow = 0, sky2 = 0;
    const pos = (t) => (t < WALK ? lerp(-60, px1, 1 - Math.pow(1 - t / WALK, 1.6)) : px1);
    cur.scene = (dt, t) => {
      glow *= Math.pow(0.35, dt);
      // the night sky: deep blue into the New Year purple, a milky way, a moon
      const sk = g.createLinearGradient(0, 0, 0, gy);
      sk.addColorStop(0, '#04031a'); sk.addColorStop(0.55, '#170b3e'); sk.addColorStop(1, '#4a1a6e');
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.fillStyle = sk; g.fillRect(0, 0, W, H);
      g.globalCompositeOperation = 'lighter';
      for (const [x, y, r, a] of milky) { g.globalAlpha = a * 0.6; g.fillStyle = '#c9b8ff'; g.fillRect(x, y, r, r); }
      const neb = g.createRadialGradient(W * 0.62, H * 0.26, 10, W * 0.62, H * 0.26, W * 0.4);
      neb.addColorStop(0, 'rgba(150,90,255,0.16)'); neb.addColorStop(1, 'rgba(150,90,255,0)');
      g.globalAlpha = 1; g.fillStyle = neb; g.fillRect(0, 0, W, H);
      drawStars(stars, t, 1 - sky2 * 0.4);
      // the moon
      const mx = W * 0.84, my = H * 0.16;
      const mg = g.createRadialGradient(mx, my, 10, mx, my, 150);
      mg.addColorStop(0, 'rgba(230,220,255,0.35)'); mg.addColorStop(1, 'rgba(180,140,255,0)');
      g.globalCompositeOperation = 'lighter'; g.fillStyle = mg; g.fillRect(mx - 160, my - 160, 320, 320);
      g.globalCompositeOperation = 'source-over'; g.fillStyle = '#f4efff'; g.beginPath(); g.arc(mx, my, 30, 0, TAU); g.fill();
      g.fillStyle = 'rgba(160,140,200,0.35)'; for (const [a, b, r] of [[-9, -6, 6], [8, 4, 8], [-4, 12, 4]]) { g.beginPath(); g.arc(mx + a, my + b, r, 0, TAU); g.fill(); }
      // the burst lights everything up
      if (glow > 0.01) {
        const lg = g.createRadialGradient(bx, by, 20, bx, by, Math.max(W, H));
        lg.addColorStop(0, `rgba(255,214,140,${0.55 * glow})`); lg.addColorStop(0.4, `rgba(180,85,255,${0.25 * glow})`); lg.addColorStop(1, 'rgba(0,0,0,0)');
        g.globalCompositeOperation = 'lighter'; g.fillStyle = lg; g.fillRect(0, 0, W, H); g.globalCompositeOperation = 'source-over';
      }
      // far hills
      g.fillStyle = '#120828';
      g.beginPath(); g.moveTo(0, H);
      for (let x = 0; x <= W + 20; x += 20) g.lineTo(x, gy - 40 - 34 * Math.sin(x * 0.004 + hills[0]) - 16 * Math.sin(x * 0.013 + hills[1]));
      g.lineTo(W, H); g.fill();
      // the ground and the launch block
      drawBlocks(tex, gy, bs, 0.55 - glow * 0.35);
      g.imageSmoothingEnabled = false;
      g.drawImage(tex[1], rx - bs / 2, rBase, bs, bs);
      g.fillStyle = `rgba(6,4,24,${0.55 - glow * 0.35})`; g.fillRect(rx - bs / 2, rBase, bs, bs);
      g.imageSmoothingEnabled = true;
      // the rocket (on the block, then flying)
      const drawRocket = (x, y, ang) => {
        g.save(); g.translate(x, y); g.rotate(ang); g.globalCompositeOperation = 'source-over';
        const u = s * 1.1;
        g.fillStyle = '#7a4a22'; g.fillRect(-u * 0.5, -u * 2, u, u * 3);          // the stick
        g.fillStyle = '#c8302a'; g.fillRect(-u * 2, -u * 10, u * 4, u * 8);       // the tube
        g.fillStyle = '#e8463a'; g.fillRect(-u * 2, -u * 10, u, u * 8);
        g.fillStyle = '#f4e8c8'; g.fillRect(-u * 2, -u * 7, u * 4, u * 1.5);      // the paper band
        g.fillStyle = '#9aa0ac'; g.beginPath(); g.moveTo(-u * 2, -u * 10); g.lineTo(0, -u * 13); g.lineTo(u * 2, -u * 10); g.fill();
        g.restore();
      };
      if (!rocket) drawRocket(rx, rBase, 0);
      // you
      const x = pos(t);
      const moving = t < WALK;
      const walk = moving ? Math.sin((x / s) * 0.16) * 0.7 : 0;
      const arm = t < REACH ? -walk : t < LAUNCH + 200 ? lerp(0, 1.32, ease(span(t, REACH, REACH + 380))) * (1 - ease(span(t, LAUNCH, LAUNCH + 200))) : 0;
      const head = lerp(0, 0.78, ease(span(t, LAUNCH + 50, LAUNCH + 700))) - (t > REVEAL + 2000 ? lerp(0, 0.45, ease(span(t, REVEAL + 2000, REVEAL + 2800))) : 0);
      mcPlayer(img, x, gy, s, { face: 1, walk, arm, head });
      // the fuse
      if (t > LIGHT && t < LAUNCH) {
        const [hx, hy] = handAt(x, gy, s, arm);
        if (Math.random() < dt * 90) P({ x: rx + rnd(-3, 3), y: rBase - 2, vx: rnd(-90, 90), vy: rnd(-160, -40), g: 500, drag: 0.97, max: rnd(0.2, 0.5), size: rnd(1, 2), shape: 'dot', color: pick(['#ffd36b', '#ffffff', '#ff9a3c']) });
        g.globalCompositeOperation = 'lighter'; g.globalAlpha = 0.5 + Math.random() * 0.5;
        const fg = g.createRadialGradient(hx, hy, 1, hx, hy, 26); fg.addColorStop(0, 'rgba(255,220,140,0.9)'); fg.addColorStop(1, 'rgba(255,140,40,0)');
        g.fillStyle = fg; g.beginPath(); g.arc(hx, hy, 26, 0, TAU); g.fill(); g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
      }
      if (rocket) {
        const k = span(t, LAUNCH, BOOM), e = Math.pow(k, 1.5);
        const ry = lerp(rBase, by, e), rxx = lerp(rx, bx, ease(k));
        const ang = Math.atan2(bx - rx, rBase - by) * (1 - k) * 0.9;
        if (k < 1) {
          drawRocket(rxx, ry, ang);
          if (Math.random() < dt * (isReduced() ? 30 : 110)) P({ x: rxx + rnd(-2, 2), y: ry + 4, vx: rnd(-40, 40), vy: rnd(40, 160), g: 200, drag: 0.95, max: rnd(0.4, 0.9), size: rnd(1, 2.2), shape: 'dot', color: pick(['#ffd36b', '#ffb347', '#ffffff']) });
        }
      }
      // 2027 in the sky, once the sparks have written it
      const tk = span(t, BOOM + 900, BOOM + 1500);
      if (tk > 0) {
        g.save();
        g.globalCompositeOperation = 'lighter';
        g.font = `900 ${fsize}px ${FONT()}`; g.textAlign = 'center'; g.textBaseline = 'middle';
        const tg = g.createLinearGradient(0, by - fsize / 2, 0, by + fsize / 2);
        tg.addColorStop(0, '#fff6d8'); tg.addColorStop(0.5, '#ffd36b'); tg.addColorStop(1, '#ff6ad5');
        g.shadowColor = '#b455ff'; g.shadowBlur = 40 + Math.sin(t * 0.004) * 10;
        g.globalAlpha = tk * (0.9 + Math.sin(t * 0.006) * 0.1);
        g.fillStyle = tg; g.fillText('2027', bx, by);
        g.restore();
        if (Math.random() < dt * 40 && pts.length) { const q = pick(pts); P({ x: q.x, y: q.y, max: rnd(0.5, 1), size: rnd(1.4, 2.8), shape: 'star', color: pick(['#ffffff', '#ffd36b', '#ff6ad5']), fadeIn: true }); }
      }
    };
    at(LAUNCH, () => { rocket = true; cur.shake = 3; });
    at(BOOM, () => {
      glow = 1; sky2 = 1;
      flash('#ffffff', 900);
      cur.shake = 22;
      ring('#ffffff', { w: 12, speed: 1800, life: 0.7 }); ring('#ffd36b', { w: 8, speed: 1100 }); ring('#b455ff', { w: 6, speed: 650, life: 1.2 });
      const big = { x: bx, y: by };
      burst(isReduced() ? 60 : 420, { ...big, colors: cols, shape: ['dot', 'star', 'streak'], min: 160, max: 950, g: 90, drag: 0.955, life: 2.8, sMin: 1.4, sMax: 3.6 });
      burst(isReduced() ? 20 : 160, { ...big, colors: ['#ffd36b', '#ffe9a8', '#ffb347'], shape: 'streak', min: 80, max: 520, g: 170, drag: 0.975, life: 3.4, sMin: 1, sMax: 2 });
      // the sparks that write 2027
      for (const q of pts) P({ x: bx + rnd(-10, 10), y: by + rnd(-10, 10), vx: rnd(-700, 700), vy: rnd(-600, 500), max: 3, size: rnd(1.2, 2.4), shape: 'dot', color: pick(['#ffffff', '#ffd36b', '#ff6ad5', '#b455ff']), target: { x: q.x, y: q.y }, wait: rnd(0.3, 0.6) });
      cur.rays = { a: 0, target: 0.35, spin: 0.05, speed: 0.15, count: 18, colors: ['#b455ff', '#ffd36b', '#5ce1ff'] };
    });
    // the crackle after the burst and more fireworks all around
    at(BOOM + 700, () => { for (let i = 0; i < (isReduced() ? 20 : 90); i++) P({ x: bx + rnd(-W * 0.3, W * 0.3), y: by + rnd(-40, H * 0.3), max: rnd(0.3, 0.8), size: rnd(1.2, 2.6), shape: 'star', color: pick(['#ffffff', '#ffe9a8']), fadeIn: true }); });
    for (let i = 0; i < 9; i++) at(BOOM + 900 + i * 420, () => cur && firework(rnd(W * 0.08, W * 0.92), rnd(H * 0.1, H * 0.42), [pick(cols), pick(cols), '#ffffff']));
    at(REVEAL, () => { root.classList.add('blast'); show(els.item, 'reveal'); reveal('HAPPY NEW YEAR', cols); });
  };

  // ---- Halloween: the launcher slowly goes dark from the edges in. Three seconds of black … and then it screams at you.
  SHOWS.halloween = function halloween() {
    const c = cur, cols = cur.t.colors;
    root.classList.add('hallo');
    const CLOSE = 2200, SCARE = 5200, GONE = 6750, REVEAL = 7000;
    const R0 = Math.hypot(W, H) * 0.62;
    const face = document.createElement('div');
    face.className = 'cel-scare';
    face.innerHTML = '<img src="../../assets/holiday/jumpscare.png" alt="" draggable="false"><i></i>';
    root.append(face);
    const im = face.querySelector('img');
    c.cleanup = () => face.remove();
    const stars = makeStars(140, H * 0.6);
    const gy = H * 0.86;
    const moon = { x: W * 0.76, y: H * 0.26, r: Math.min(W, H) * 0.14 };
    const pumpkins = Array.from({ length: 6 }, (_, i) => ({ x: (i + 0.5) * (W / 6) + rnd(-40, 40), s: rnd(26, 48), ph: rnd(0, TAU) })).filter((p) => Math.abs(p.x - W / 2) > 150);
    const graves = Array.from({ length: 7 }, () => ({ x: rnd(0, W), h: rnd(30, 60), w: rnd(22, 36), tilt: rnd(-0.15, 0.15), cross: Math.random() < 0.4 }));
    const fog = Array.from({ length: 7 }, () => ({ x: rnd(-200, W), y: gy + rnd(-60, 20), r: rnd(140, 280), v: rnd(10, 30) }));
    const bats = [];
    let scared = false;
    const bat = (x, y, s, t, ph) => {
      const f = Math.sin(t * 0.03 + ph);
      g.save(); g.translate(x, y); g.scale(s, s);
      g.fillStyle = '#07030b';
      g.beginPath();
      g.moveTo(0, 0);
      g.quadraticCurveTo(-6, -6 - f * 8, -16, -2 - f * 10); g.quadraticCurveTo(-12, 0, -14, 4 - f * 4); g.quadraticCurveTo(-8, 2, -6, 6); g.quadraticCurveTo(-3, 3, 0, 5);
      g.quadraticCurveTo(3, 3, 6, 6); g.quadraticCurveTo(8, 2, 14, 4 - f * 4); g.quadraticCurveTo(12, 0, 16, -2 - f * 10); g.quadraticCurveTo(6, -6 - f * 8, 0, 0);
      g.fill();
      g.beginPath(); g.arc(0, 1, 3.2, 0, TAU); g.fill();
      g.restore();
    };
    cur.scene = (dt, t) => {
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1;
      if (t < SCARE) {
        // the dark closes in from the edges
        const k = ease(t / CLOSE), r = R0 * (1 - k);
        if (k < 1 && r > 2) {
          const vg = g.createRadialGradient(W / 2, H / 2, r * 0.45, W / 2, H / 2, r);
          vg.addColorStop(0, 'rgba(0,0,0,0)'); vg.addColorStop(1, 'rgba(0,0,0,1)');
          g.fillStyle = vg; g.fillRect(0, 0, W, H);
          g.fillStyle = '#000';
          // outside the circle stays fully black
          g.beginPath(); g.rect(0, 0, W, H); g.arc(W / 2, H / 2, r, 0, TAU, true); g.fill();
        } else { g.fillStyle = '#000'; g.fillRect(0, 0, W, H); }
        return;
      }
      if (t < GONE) { g.fillStyle = Math.random() < 0.12 ? '#2a0000' : '#000'; g.fillRect(0, 0, W, H); return; }
      // Happy Halloween: a purple night, a huge orange moon, a graveyard, bats and grinning pumpkins
      const sk = g.createLinearGradient(0, 0, 0, gy);
      sk.addColorStop(0, '#0b0414'); sk.addColorStop(0.6, '#2a0b3a'); sk.addColorStop(1, '#5a1a2a');
      g.fillStyle = sk; g.fillRect(0, 0, W, H);
      drawStars(stars, t, 0.8);
      const mg = g.createRadialGradient(moon.x, moon.y, moon.r * 0.8, moon.x, moon.y, moon.r * 3);
      mg.addColorStop(0, 'rgba(255,150,40,0.4)'); mg.addColorStop(1, 'rgba(255,90,20,0)');
      g.globalCompositeOperation = 'lighter'; g.fillStyle = mg; g.fillRect(0, 0, W, H); g.globalCompositeOperation = 'source-over';
      const md = g.createRadialGradient(moon.x - moon.r * 0.3, moon.y - moon.r * 0.3, moon.r * 0.1, moon.x, moon.y, moon.r);
      md.addColorStop(0, '#ffe3a0'); md.addColorStop(1, '#ff8a1a');
      g.fillStyle = md; g.beginPath(); g.arc(moon.x, moon.y, moon.r, 0, TAU); g.fill();
      g.fillStyle = 'rgba(160,60,10,0.25)'; for (const [a, b, r] of [[-0.3, -0.1, 0.18], [0.25, 0.2, 0.22], [0.1, -0.35, 0.12]]) { g.beginPath(); g.arc(moon.x + a * moon.r, moon.y + b * moon.r, r * moon.r, 0, TAU); g.fill(); }
      // the dead tree against the moon
      g.strokeStyle = '#07030b'; g.lineCap = 'round';
      const branch = (x, y, a, len, w, d) => { if (d > 6 || len < 6) return; const x2 = x + Math.cos(a) * len, y2 = y + Math.sin(a) * len; g.lineWidth = w; g.beginPath(); g.moveTo(x, y); g.lineTo(x2, y2); g.stroke(); branch(x2, y2, a - 0.45 - (d % 2) * 0.1, len * 0.72, w * 0.66, d + 1); branch(x2, y2, a + 0.38, len * 0.66, w * 0.62, d + 1); };
      const seed = Math.random; Math.random = (() => { let k = 7; return () => ((k = (k * 16807) % 2147483647) / 2147483647); })();
      branch(W * 0.88, gy, -Math.PI / 2 - 0.12, H * 0.16, 14, 0);
      Math.random = seed;
      // hills and graves
      g.fillStyle = '#0a0410';
      g.beginPath(); g.moveTo(0, H); for (let x = 0; x <= W + 20; x += 20) g.lineTo(x, gy - 18 * Math.sin(x * 0.006) - 10 * Math.sin(x * 0.017)); g.lineTo(W, H); g.fill();
      for (const q of graves) {
        g.save(); g.translate(q.x, gy + 6); g.rotate(q.tilt); g.fillStyle = '#1a1022';
        if (q.cross) { g.fillRect(-4, -q.h, 8, q.h); g.fillRect(-q.w / 2, -q.h * 0.75, q.w, 7); }
        else { g.beginPath(); g.moveTo(-q.w / 2, 0); g.lineTo(-q.w / 2, -q.h + q.w / 2); g.arc(0, -q.h + q.w / 2, q.w / 2, Math.PI, 0); g.lineTo(q.w / 2, 0); g.fill(); }
        g.restore();
      }
      // pumpkins with flickering faces
      for (const p of pumpkins) {
        const x = p.x, y = gy + 8, s = p.s;
        const fl = 0.75 + 0.25 * Math.sin(t * 0.02 + p.ph) * Math.sin(t * 0.013 + p.ph * 2);
        g.globalCompositeOperation = 'lighter';
        const pg = g.createRadialGradient(x, y - s * 0.5, 2, x, y - s * 0.5, s * 2.4);
        pg.addColorStop(0, `rgba(255,150,40,${0.35 * fl})`); pg.addColorStop(1, 'rgba(255,100,20,0)');
        g.fillStyle = pg; g.fillRect(x - s * 2.5, y - s * 3, s * 5, s * 5);
        g.globalCompositeOperation = 'source-over';
        for (const [dx, w, col] of [[-0.42, 0.55, '#c85a10'], [0.42, 0.55, '#c85a10'], [0, 0.62, '#ff7a1a']]) { g.fillStyle = col; g.beginPath(); g.ellipse(x + dx * s, y - s * 0.55, w * s, s * 0.55, 0, 0, TAU); g.fill(); }
        g.fillStyle = '#3a6b1a'; g.fillRect(x - s * 0.06, y - s * 1.22, s * 0.12, s * 0.2);
        g.fillStyle = `rgba(255,${200 + 40 * fl},90,${fl})`;
        g.beginPath(); g.moveTo(x - s * 0.36, y - s * 0.7); g.lineTo(x - s * 0.16, y - s * 0.7); g.lineTo(x - s * 0.26, y - s * 0.9); g.fill();
        g.beginPath(); g.moveTo(x + s * 0.36, y - s * 0.7); g.lineTo(x + s * 0.16, y - s * 0.7); g.lineTo(x + s * 0.26, y - s * 0.9); g.fill();
        g.beginPath(); g.moveTo(x - s * 0.4, y - s * 0.45); for (let i = 0; i <= 6; i++) g.lineTo(x - s * 0.4 + i * s * 0.133, y - s * (i % 2 ? 0.36 : 0.45)); g.lineTo(x + s * 0.4, y - s * 0.32); g.quadraticCurveTo(x, y - s * 0.12, x - s * 0.4, y - s * 0.32); g.fill();
      }
      // fog
      for (const f of fog) {
        f.x += f.v * dt; if (f.x - f.r > W) f.x = -f.r;
        const fg = g.createRadialGradient(f.x, f.y, 0, f.x, f.y, f.r);
        fg.addColorStop(0, 'rgba(190,170,220,0.1)'); fg.addColorStop(1, 'rgba(190,170,220,0)');
        g.fillStyle = fg; g.fillRect(f.x - f.r, f.y - f.r, f.r * 2, f.r * 2);
      }
      // bats
      for (const b of bats) { b.x += b.vx * dt; b.y += b.vy * dt + Math.sin(t * 0.004 + b.ph) * 0.6; bat(b.x, b.y, b.s, t, b.ph); }
      // and the line at the bottom
      const ck = span(t, REVEAL + 1300, REVEAL + 1900);
      if (ck > 0) {
        g.save();
        g.globalAlpha = ck; g.font = `italic 800 ${Math.round(Math.min(40, H * 0.055))}px Georgia, "Times New Roman", serif`;
        g.textAlign = 'center'; g.textBaseline = 'middle';
        g.shadowColor = '#ff6a00'; g.shadowBlur = 22;
        g.fillStyle = '#ffd9a8';
        g.translate(W / 2 + Math.sin(t * 0.03) * 1.2, H * 0.935);
        g.rotate(Math.sin(t * 0.002) * 0.02);
        g.fillText('Got scared, huh?', 0, 0);
        g.restore();
      }
    };
    at(CLOSE, () => root.classList.add('black'));
    at(SCARE, () => { scared = true; face.classList.add('on'); cur.shake = 46; flash('#ff0000', 260); });
    cur.tick = (t) => {
      if (!scared || t > GONE) return;
      const k = (t - SCARE) / (GONE - SCARE);
      const lunge = 0.35 + 0.75 * (1 - Math.pow(1 - Math.min(1, k * 9), 3)) + k * 0.25;
      const j = 30 * (1 - k * 0.4);
      im.style.transform = `translate(${rnd(-j, j)}px, ${rnd(-j, j)}px) rotate(${rnd(-3.5, 3.5)}deg) scale(${lunge})`;
      im.style.filter = Math.random() < 0.18 ? 'contrast(2) brightness(1.6) saturate(0.2)' : Math.random() < 0.1 ? 'invert(1) contrast(1.6)' : '';
      face.style.background = Math.random() < 0.15 ? '#3a0000' : '#000';
      cur.shake = Math.max(cur.shake, 26 * (1 - k));
    };
    at(GONE, () => {
      scared = false;
      face.classList.add('off');
      flash('#ffffff', 600);
      root.classList.remove('black');
    });
    at(REVEAL, () => {
      root.classList.add('blast');
      for (let i = 0; i < 18; i++) bats.push({ x: W / 2 + rnd(-60, 60), y: H * 0.45 + rnd(-40, 40), vx: rnd(-420, 420), vy: rnd(-260, 60), s: rnd(0.8, 1.8), ph: rnd(0, TAU) });
      burst(isReduced() ? 20 : 140, { colors: ['#ff8a1a', '#b04dff', '#ffd36b'], shape: ['dot', 'star'], min: 150, max: 800, life: 2 });
      ring('#ff8a1a', { w: 10 }); ring('#b04dff', { w: 7, speed: 650, life: 1.1 });
      show(els.item, 'reveal');
      reveal('HAPPY HALLOWEEN', cols);
    });
    at(GONE + 500, () => face.remove());
  };

  // ---- Easter: a bunny hops up to a giant painted egg and taps it – three cracks, and it bursts open in spring colours
  SHOWS.easter = function easter() {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const gy = H * 0.86, EH = Math.min(H * 0.36, W * 0.3), EW = EH * 0.76, ex = W / 2;
    const TAPS = [2400, 3000, 3600], OPEN = 4300;
    const flowers = Array.from({ length: isReduced() ? 40 : 140 }, () => [rnd(0, W), gy + rnd(-6, H - gy), rnd(2, 4.5), pick(['#ff9cd6', '#ffd84a', '#ffffff', '#9fe8ff', '#ff7a7a', '#c8a2ff'])]);
    const clouds = Array.from({ length: 5 }, (_, i) => ({ x: (i / 5) * W + rnd(0, 120), y: rnd(H * 0.06, H * 0.32), s: rnd(0.7, 1.4), v: rnd(6, 16) }));
    const bands = [[0.2, '#9fe8ff'], [0.38, '#ff9cd6'], [0.56, '#ffd84a'], [0.74, '#b8f28a']];
    let wob = 0, wobV = 0, cracks = 0, open = false, halves = null;
    const crackLine = Array.from({ length: 9 }, (_, i) => [lerp(-EW / 2, EW / 2, i / 8), (i % 2 ? -1 : 1) * EH * 0.05 + rnd(-4, 4)]);
    const eggPath = (w, h) => { g.beginPath(); g.moveTo(0, 0); g.bezierCurveTo(w * 0.72, 0, w * 0.6, -h * 0.98, 0, -h); g.bezierCurveTo(-w * 0.6, -h * 0.98, -w * 0.72, 0, 0, 0); g.closePath(); };
    const paintEgg = () => {
      eggPath(EW, EH);
      const base = g.createLinearGradient(-EW / 2, 0, EW / 2, 0);
      base.addColorStop(0, '#fff2f8'); base.addColorStop(1, '#ffd9ec');
      g.fillStyle = base; g.fill();
      g.save(); eggPath(EW, EH); g.clip();
      for (const [k, col] of bands) {
        const y = -EH * k;
        g.fillStyle = col; g.beginPath(); g.moveTo(-EW, y);
        for (let i = 0; i <= 14; i++) g.lineTo(-EW + i * (EW * 2) / 14, y + (i % 2 ? -10 : 10));
        for (let i = 14; i >= 0; i--) g.lineTo(-EW + i * (EW * 2) / 14, y + 22 + (i % 2 ? -10 : 10));
        g.fill();
        g.fillStyle = '#ffffff'; for (let i = -4; i <= 4; i++) { g.beginPath(); g.arc(i * EW * 0.12, y - 16, 4, 0, TAU); g.fill(); }
      }
      const sh = g.createLinearGradient(-EW / 2, 0, EW / 2, 0);
      sh.addColorStop(0, 'rgba(255,255,255,0.35)'); sh.addColorStop(0.4, 'rgba(255,255,255,0)'); sh.addColorStop(1, 'rgba(120,60,120,0.25)');
      g.fillStyle = sh; g.fillRect(-EW, -EH, EW * 2, EH);
      g.restore();
    };
    const bunny = (x, y, face, t, hop) => {
      g.save(); g.translate(x, y); g.scale(face, 1);
      const sq = 1 + hop * 0.12;
      g.scale(1 / sq, sq);
      g.fillStyle = 'rgba(0,0,0,0.12)'; g.beginPath(); g.ellipse(0, 2, 34, 6, 0, 0, TAU); g.fill();
      g.fillStyle = '#f4f4f8'; g.beginPath(); g.ellipse(0, -26, 30, 26, 0, 0, TAU); g.fill();          // body
      g.beginPath(); g.arc(-28, -34, 9, 0, TAU); g.fill();                                                  // tail
      g.beginPath(); g.ellipse(14, -4, 14, 6, 0, 0, TAU); g.fill();                                       // foot
      g.beginPath(); g.arc(24, -56, 19, 0, TAU); g.fill();                                                  // head
      const ear = Math.sin(t * 0.006) * 0.08;
      for (const [dx, r] of [[-4, -0.28 + ear], [8, -0.08 - ear]]) {
        g.save(); g.translate(24 + dx, -70); g.rotate(r);
        g.fillStyle = '#f4f4f8'; g.beginPath(); g.ellipse(0, -22, 7, 24, 0, 0, TAU); g.fill();
        g.fillStyle = '#ffb3cf'; g.beginPath(); g.ellipse(0, -22, 3.5, 17, 0, 0, TAU); g.fill();
        g.restore();
      }
      g.fillStyle = '#2a2030'; g.beginPath(); g.arc(32, -60, 3, 0, TAU); g.fill();
      g.fillStyle = '#ff8fb5'; g.beginPath(); g.arc(42, -52, 3, 0, TAU); g.fill();
      g.fillStyle = 'rgba(160,160,190,0.25)'; g.beginPath(); g.ellipse(-4, -14, 22, 10, 0, 0, TAU); g.fill();
      g.restore();
    };
    const stop = ex + EW * 0.62 + 40;
    const bunnyAt = (t) => {
      if (t < 2300) {
        const k = t / 2300, n = 6, ph = (k * n) % 1;
        return { x: lerp(W + 80, stop, k), y: gy - Math.sin(ph * Math.PI) * 70, hop: Math.sin(ph * Math.PI) };
      }
      const tap = TAPS.find((a) => t > a - 250 && t < a + 120);
      if (tap != null) { const k = (t - tap + 250) / 370; return { x: stop - Math.sin(k * Math.PI) * 22, y: gy - Math.sin(k * Math.PI) * 26, hop: Math.sin(k * Math.PI) }; }
      if (open) { const ph = (t * 0.0024) % 1; return { x: stop + 40, y: gy - Math.sin(ph * Math.PI) * 46, hop: Math.sin(ph * Math.PI) }; }
      return { x: stop, y: gy, hop: 0 };
    };
    cur.scene = (dt, t) => {
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1;
      const sk = g.createLinearGradient(0, 0, 0, gy);
      sk.addColorStop(0, '#5fb8ff'); sk.addColorStop(1, '#dff4ff');
      g.fillStyle = sk; g.fillRect(0, 0, W, H);
      // the sun
      const sx = W * 0.14, sy = H * 0.16;
      g.save(); g.translate(sx, sy); g.rotate(t * 0.00012);
      g.globalCompositeOperation = 'lighter';
      for (let i = 0; i < 14; i++) { g.rotate(TAU / 14); g.fillStyle = 'rgba(255,240,170,0.14)'; g.beginPath(); g.moveTo(0, 0); g.lineTo(Math.max(W, H), -40); g.lineTo(Math.max(W, H), 40); g.fill(); }
      g.restore();
      const sg = g.createRadialGradient(sx, sy, 10, sx, sy, 90);
      sg.addColorStop(0, '#fffbe0'); sg.addColorStop(0.45, '#ffe27a'); sg.addColorStop(1, 'rgba(255,226,122,0)');
      g.fillStyle = sg; g.beginPath(); g.arc(sx, sy, 90, 0, TAU); g.fill();
      // clouds
      g.fillStyle = 'rgba(255,255,255,0.92)';
      for (const c of clouds) {
        c.x += c.v * dt; if (c.x > W + 160) c.x = -160;
        for (const [dx, dy, r] of [[0, 0, 30], [32, -14, 36], [68, 0, 28], [34, 8, 30]]) { g.beginPath(); g.arc(c.x + dx * c.s, c.y + dy * c.s, r * c.s, 0, TAU); g.fill(); }
      }
      // hills and the meadow
      g.fillStyle = '#9fdc6a'; g.beginPath(); g.moveTo(0, H); for (let x = 0; x <= W + 20; x += 20) g.lineTo(x, gy - 50 - 30 * Math.sin(x * 0.005 + 1)); g.lineTo(W, H); g.fill();
      const mg = g.createLinearGradient(0, gy - 20, 0, H);
      mg.addColorStop(0, '#6cc24a'); mg.addColorStop(1, '#3f9a32');
      g.fillStyle = mg; g.beginPath(); g.moveTo(0, H); for (let x = 0; x <= W + 20; x += 20) g.lineTo(x, gy - 8 * Math.sin(x * 0.01)); g.lineTo(W, H); g.fill();
      for (const [x, y, r, col] of flowers) { g.fillStyle = col; g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill(); g.fillStyle = '#ffe27a'; g.beginPath(); g.arc(x, y, r * 0.35, 0, TAU); g.fill(); }
      // the egg (wobbling, cracking – or in two halves)
      wobV += (-wob * 120 - wobV * 6) * dt; wob += wobV * dt;
      g.fillStyle = 'rgba(0,0,0,0.14)'; g.beginPath(); g.ellipse(ex, gy + 4, EW * 0.6, 12, 0, 0, TAU); g.fill();
      if (!open) {
        g.save(); g.translate(ex, gy); g.rotate(wob);
        paintEgg();
        if (cracks) {
          g.strokeStyle = '#5a3050'; g.lineWidth = 3; g.lineJoin = 'round';
          const n = Math.ceil((crackLine.length * cracks) / 3);
          g.beginPath(); crackLine.slice(0, n).forEach(([x, y], i) => (i ? g.lineTo(x * 0.98, y - EH * 0.55) : g.moveTo(x * 0.98, y - EH * 0.55))); g.stroke();
        }
        g.restore();
      } else if (halves) {
        for (const h of halves) {
          h.x += h.vx * dt; h.y += h.vy * dt; h.vy += h.g * dt; h.r += h.vr * dt; h.a = Math.max(0, h.a - dt * h.fade);
          g.save(); g.globalAlpha = h.a; g.translate(h.x, h.y); g.rotate(h.r);
          g.beginPath(); g.moveTo(-EW, 0);
          crackLine.forEach(([x, y]) => g.lineTo(x, y - EH * 0.55 + EH * 0.55));
          if (h.top) { g.lineTo(EW, 0); g.lineTo(EW, -EH * 2); g.lineTo(-EW, -EH * 2); } else { g.lineTo(EW, 0); g.lineTo(EW, EH); g.lineTo(-EW, EH); }
          g.closePath(); g.translate(0, EH * 0.55); g.clip(); g.translate(0, 0);
          paintEgg();
          g.restore();
        }
      }
      if (open) {
        const lg = g.createRadialGradient(ex, gy - EH * 0.5, 10, ex, gy - EH * 0.5, Math.max(W, H) * 0.6);
        lg.addColorStop(0, 'rgba(255,250,210,0.5)'); lg.addColorStop(1, 'rgba(255,250,210,0)');
        g.globalCompositeOperation = 'lighter'; g.fillStyle = lg; g.fillRect(0, 0, W, H); g.globalCompositeOperation = 'source-over';
      }
      const b = bunnyAt(t);
      bunny(b.x, b.y, -1, t, b.hop);
    };
    cur.tick = (t, dt) => {
      if (open && Math.random() < dt * 16) P({ x: rnd(0, W), y: -10, vx: rnd(-30, 30), vy: rnd(40, 90), g: 0, drag: 1, max: rnd(5, 8), size: rnd(4, 7), shape: 'petal', color: pick(['#ffc4e1', '#ffffff', '#ffe27a']), sway: rnd(1, 2.5), ph: rnd(0, TAU) });
    };
    TAPS.forEach((a, i) => at(a, () => { cracks = i + 1; wobV += (i % 2 ? -1 : 1) * (1.4 + i * 0.6); cur.shake = 4 + i * 3; burst(isReduced() ? 3 : 10, { x: ex - EW * 0.3, y: gy - EH * 0.55, colors: ['#ffffff', '#ffe8f2'], min: 40, max: 160, g: 500, life: 0.6, sMin: 1.5, sMax: 3 }); }));
    at(OPEN, () => {
      open = true;
      halves = [{ top: true, x: ex, y: gy - EH * 0.55, vx: rnd(-60, 60), vy: -720, g: 900, r: 0, vr: rnd(-3, 3), a: 1, fade: 0.7 },
        { top: false, x: ex, y: gy - EH * 0.55, vx: 0, vy: 0, g: 0, r: 0, vr: 0, a: 1, fade: 0.9 }];
      flash('#fffbe0', 900);
      cur.shake = 16;
      root.classList.add('blast');
      ring('#ffffff', { w: 10, speed: 1500, life: 0.7 }); ring('#ff9cd6', { w: 7 }); ring('#9fe8ff', { w: 5, speed: 600, life: 1.2 });
      const c = { x: ex, y: gy - EH * 0.5 };
      burst(isReduced() ? 30 : 160, { ...c, colors: cols, shape: ['star', 'dot'], min: 160, max: 900, life: 2.2 });
      for (let i = 0; i < (isReduced() ? 8 : 28); i++) P({ ...c, vx: rnd(-420, 420), vy: rnd(-520, -120), g: 60, drag: 0.97, max: rnd(4, 7), size: rnd(7, 12), shape: 'butterfly', color: pick(['#ff9cd6', '#9fe8ff', '#ffd84a', '#c8a2ff', '#ff7a7a']) });
      for (let i = 0; i < (isReduced() ? 8 : 26); i++) P({ ...c, vx: rnd(-600, 600), vy: rnd(-760, -200), g: 900, drag: 0.99, max: 3.5, size: rnd(6, 10), shape: 'egg', color: pick(['#ff9cd6', '#9fe8ff', '#ffd84a', '#b8f28a', '#c8a2ff']) });
      cur.rays = { a: 0, target: 0.5, spin: 0.08, speed: 0.12, count: 20, colors: ['#ffe27a', '#ffffff', '#ff9cd6'] };
      show(els.item, 'reveal');
      reveal('HAPPY EASTER', cols);
    });
  };

  // ---- Oktoberfest: blue and white, a brass band – two huge mugs slide in, clink, PROST! and it rains pretzels
  SHOWS.oktoberfest = function oktoberfest() {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const CLINK = 2200, AWAY = 2900;
    const ty = H * 0.8, mh = Math.min(H * 0.32, 260), mw = mh * 0.62;
    let prost = 0, foamUp = 0;
    const mug = (x, y, face, tilt, t) => {
      g.save(); g.translate(x, y); g.rotate(tilt); g.scale(face, 1);
      // the handle
      g.strokeStyle = 'rgba(230,240,255,0.75)'; g.lineWidth = mw * 0.13;
      g.beginPath(); g.moveTo(mw * 0.48, -mh * 0.78); g.bezierCurveTo(mw * 0.95, -mh * 0.78, mw * 0.95, -mh * 0.22, mw * 0.48, -mh * 0.22); g.stroke();
      // the beer behind the glass
      const bg = g.createLinearGradient(0, -mh, 0, 0);
      bg.addColorStop(0, '#ffd34d'); bg.addColorStop(1, '#e88a10');
      g.fillStyle = bg; g.beginPath(); g.roundRect(-mw / 2, -mh * 0.86, mw, mh * 0.86, [4, 4, mw * 0.14, mw * 0.14]); g.fill();
      // bubbles
      g.fillStyle = 'rgba(255,255,230,0.7)';
      for (let i = 0; i < 14; i++) { const bx = -mw * 0.4 + ((i * 37) % 100) / 100 * mw * 0.8, by = -((t * 0.08 + i * 53) % (mh * 0.8)); g.beginPath(); g.arc(bx, by, 1.6 + (i % 3), 0, TAU); g.fill(); }
      // the glass: dimples and shine
      g.strokeStyle = 'rgba(255,255,255,0.35)'; g.lineWidth = 2;
      for (let i = 0; i < 4; i++) for (let j = 0; j < 3; j++) { g.beginPath(); g.ellipse(-mw * 0.3 + i * mw * 0.2, -mh * 0.2 - j * mh * 0.22, mw * 0.07, mh * 0.08, 0, 0, TAU); g.stroke(); }
      g.fillStyle = 'rgba(255,255,255,0.28)'; g.fillRect(-mw * 0.42, -mh * 0.84, mw * 0.09, mh * 0.78);
      g.strokeStyle = 'rgba(230,240,255,0.85)'; g.lineWidth = 3; g.beginPath(); g.roundRect(-mw / 2, -mh, mw, mh, [6, 6, mw * 0.16, mw * 0.16]); g.stroke();
      // the foam
      g.fillStyle = '#fffaf0';
      g.beginPath();
      for (let i = 0; i <= 6; i++) g.arc(-mw / 2 + (i / 6) * mw, -mh * 0.88 - Math.sin(i * 1.7) * 6 - foamUp * 10, mw * 0.12 + (i % 2) * 4, 0, TAU);
      g.fill();
      g.fillRect(-mw / 2, -mh * 0.9, mw, mh * 0.08);
      g.restore();
    };
    const flags = Array.from({ length: 2 }, (_, r) => Array.from({ length: Math.ceil(W / 46) + 2 }, (_, i) => ({ i, r })));
    cur.scene = (dt, t) => {
      // the blue and white diamonds, gently moving
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1;
      g.fillStyle = '#ffffff'; g.fillRect(0, 0, W, H);
      const d = 56, off = (t * 0.012) % (d * 2);
      g.save(); g.translate(W / 2, H / 2); g.rotate(-0.42); g.translate(-W, -H);
      g.fillStyle = '#2a7fff';
      for (let y = -d * 2; y < H * 2 + d * 2; y += d) for (let x = -d * 2 + ((y / d) % 2) * d; x < W * 2 + d * 2; x += d * 2) {
        g.beginPath(); g.moveTo(x + off, y); g.lineTo(x + off + d * 0.5, y + d * 0.5); g.lineTo(x + off, y + d); g.lineTo(x + off - d * 0.5, y + d * 0.5); g.fill();
      }
      g.restore();
      // warm tent light
      const vg = g.createRadialGradient(W / 2, H * 0.45, H * 0.1, W / 2, H * 0.45, Math.max(W, H) * 0.75);
      vg.addColorStop(0, 'rgba(255,220,150,0.25)'); vg.addColorStop(0.6, 'rgba(40,20,0,0.25)'); vg.addColorStop(1, 'rgba(20,8,0,0.7)');
      g.fillStyle = vg; g.fillRect(0, 0, W, H);
      // bunting
      for (const row of flags) for (const f of row) {
        const x = f.i * 46 - 20, sag = 26 + f.r * 18, y0 = 10 + f.r * 46 + Math.sin((x / W) * Math.PI) * sag;
        const sw = Math.sin(t * 0.003 + f.i * 0.7 + f.r) * 0.12;
        g.save(); g.translate(x, y0); g.rotate(sw);
        g.fillStyle = (f.i + f.r) % 2 ? '#2a7fff' : '#ffffff';
        g.beginPath(); g.moveTo(-18, 0); g.lineTo(18, 0); g.lineTo(0, 34); g.fill();
        g.strokeStyle = 'rgba(0,0,0,0.15)'; g.stroke();
        g.restore();
      }
      g.strokeStyle = '#8a5a2a'; g.lineWidth = 2;
      for (let r = 0; r < 2; r++) { g.beginPath(); for (let x = -20; x <= W + 20; x += 10) g.lineTo(x, 10 + r * 46 + Math.sin((x / W) * Math.PI) * (26 + r * 18)); g.stroke(); }
      // the wooden table
      const wg = g.createLinearGradient(0, ty, 0, H);
      wg.addColorStop(0, '#b07436'); wg.addColorStop(1, '#6a3e17');
      g.fillStyle = wg; g.fillRect(0, ty, W, H - ty);
      g.fillStyle = 'rgba(0,0,0,0.18)'; for (let y = ty + 26; y < H; y += 26) g.fillRect(0, y, W, 2);
      g.fillStyle = 'rgba(255,220,160,0.3)'; g.fillRect(0, ty, W, 3);
      // the mugs
      const k = ease(span(t, 250, CLINK)), back = ease(span(t, AWAY, AWAY + 700));
      const meet = mw * 0.62;
      const tilt = t < CLINK ? lerp(0, 0.2, ease(span(t, CLINK - 350, CLINK))) : lerp(0.2, 0, ease(span(t, CLINK, CLINK + 400)));
      if (back < 1) {
        g.globalAlpha = 1 - back;
        mug(lerp(-mw, W / 2 - meet, k) - back * W * 0.4, ty + back * 80, -1, tilt, t);
        mug(lerp(W + mw, W / 2 + meet, k) + back * W * 0.4, ty + back * 80, 1, -tilt, t);
        g.globalAlpha = 1;
      }
      foamUp *= Math.pow(0.1, dt);
      // PROST!
      if (prost > 0) {
        prost = Math.min(1, prost + dt * 2.6);
        bigText('PROST!', W / 2, H * 0.24 - (1 - back) * 0, Math.min(W * 0.14, 120), prost * (t < AWAY + 900 ? 1 : 1 - span(t, AWAY + 900, AWAY + 1500)), '#ffffff', '#2a7fff');
      }
    };
    cur.tick = (t, dt) => {
      if (t > CLINK + 300 && Math.random() < dt * (isReduced() ? 4 : 14)) P({ x: rnd(0, W), y: -20, vx: rnd(-30, 30), vy: rnd(120, 260), g: 260, drag: 0.995, max: 4, size: rnd(9, 15), shape: 'pretzel', color: '#a8652b', vr: rnd(-3, 3) });
    };
    at(CLINK, () => {
      prost = 0.01; foamUp = 1;
      cur.shake = 12;
      flash('#fff3d0', 500);
      ring('#ffffff', { w: 8, speed: 1300, life: 0.6 }); ring('#2a7fff', { w: 6 });
      const c = { x: W / 2, y: ty - mh * 0.95 };
      burst(isReduced() ? 20 : 90, { ...c, colors: ['#ffffff', '#fffaf0', '#ffe8a0'], shape: 'dot', min: 120, max: 520, g: 900, drag: 0.97, life: 1.4, sMin: 2, sMax: 5 });
      burst(isReduced() ? 10 : 50, { ...c, colors: ['#ffd34d', '#ffc23a'], shape: 'dot', min: 80, max: 360, g: 900, drag: 0.97, life: 1.2, sMin: 1.5, sMax: 3.5 });
    });
    at(AWAY + 200, () => {
      root.classList.add('blast');
      confetti(isReduced() ? 20 : 90, ['#2a7fff', '#ffffff', '#ffc23a']);
      show(els.item, 'reveal');
      reveal("O'ZAPFT IS!", cols);
    });
  };

  // ---- Christmas: a snowy night, Santa's sleigh across the moon, the tree lights up from the bottom to the star –
  // and the present under it opens in a column of warm golden light
  SHOWS.xmas = function xmas() {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const SLEIGH = [500, 3300], LIGHTS = [1900, 3500], STAR = 3700, SHAKE = [4200, 4500, 4700], OPEN = 4950;
    const gy = H * 0.84;
    const stars = makeStars(150, gy * 0.8);
    const moon = { x: W * 0.76, y: H * 0.2, r: Math.min(W, H) * 0.1 };
    const tx = W * 0.24, th = Math.min(H * 0.56, 420), tw = th * 0.62, top = gy - th;
    const tiers = [[0.0, 0.42], [0.25, 0.68], [0.5, 0.9], [0.72, 1.0]]; // [start of tier (0 = top), width]
    const bulbs = [];
    for (let i = 0; i < 46; i++) {
      const k = 0.1 + (i / 46) * 0.84, a = k * TAU * 3.4;
      if (Math.cos(a) < -0.2) continue;
      bulbs.push({ x: tx + Math.sin(a) * tw * 0.47 * k, y: top + k * th * 0.86, col: ['#ff4d4d', '#ffd36b', '#4dd2ff', '#7cff9b', '#ff8ad6'][i % 5], ph: rnd(0, TAU) });
    }
    bulbs.sort((a, b) => b.y - a.y);
    bulbs.forEach((b, i) => { b.on = LIGHTS[0] + (i / bulbs.length) * (LIGHTS[1] - LIGHTS[0]); });
    const hx = W * 0.82, hw = Math.min(W * 0.16, 190), hh = hw * 0.62; // the cabin
    const pw = Math.min(W * 0.11, 110), ph = pw * 0.8, gx = W / 2; // the present
    let starOn = 0, lid = null, warm = 0, wob = 0;
    const snow = Array.from({ length: isReduced() ? 60 : 220 }, () => ({ x: rnd(0, W), y: rnd(0, H), r: rnd(0.8, 2.8), v: rnd(20, 60), ph: rnd(0, TAU) }));
    const reindeer = (x, y, t, i) => {
      const leg = Math.sin(t * 0.02 + i) * 5;
      g.fillRect(x - 12, y - 6, 24, 9);                                  // body
      g.beginPath(); g.moveTo(x + 10, y - 4); g.lineTo(x + 18, y - 14); g.lineTo(x + 22, y - 12); g.lineTo(x + 14, y); g.fill(); // neck and head
      g.fillRect(x + 18, y - 16, 2, -7); g.fillRect(x + 16, y - 22, 8, 2);   // antlers
      g.fillRect(x - 10, y + 2, 2, 8 + leg); g.fillRect(x - 6, y + 2, 2, 8 - leg); g.fillRect(x + 6, y + 2, 2, 8 + leg); g.fillRect(x + 10, y + 2, 2, 8 - leg);
    };
    cur.scene = (dt, t) => {
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1;
      const sk = g.createLinearGradient(0, 0, 0, gy);
      sk.addColorStop(0, '#040b1e'); sk.addColorStop(0.6, '#10264a'); sk.addColorStop(1, '#2c4a78');
      g.fillStyle = sk; g.fillRect(0, 0, W, H);
      drawStars(stars, t, 0.8);
      // the moon
      const mg = g.createRadialGradient(moon.x, moon.y, moon.r, moon.x, moon.y, moon.r * 3.5);
      mg.addColorStop(0, 'rgba(220,235,255,0.3)'); mg.addColorStop(1, 'rgba(220,235,255,0)');
      g.globalCompositeOperation = 'lighter'; g.fillStyle = mg; g.fillRect(0, 0, W, H); g.globalCompositeOperation = 'source-over';
      g.fillStyle = '#f6f8ff'; g.beginPath(); g.arc(moon.x, moon.y, moon.r, 0, TAU); g.fill();
      g.fillStyle = 'rgba(180,195,220,0.4)'; for (const [a, b, r] of [[-0.3, -0.2, 0.2], [0.3, 0.25, 0.25], [0.1, -0.4, 0.12]]) { g.beginPath(); g.arc(moon.x + a * moon.r, moon.y + b * moon.r, r * moon.r, 0, TAU); g.fill(); }
      // Santa's sleigh crossing the moon
      if (t > SLEIGH[0] && t < SLEIGH[1]) {
        const k = span(t, SLEIGH[0], SLEIGH[1]);
        const x = lerp(W + 160, -260, k), y = moon.y + Math.sin(k * Math.PI * 1.2) * 30 - k * 20;
        g.fillStyle = '#081430';
        // they fly to the left: the reindeer in front, the sleigh behind
        for (let i = 0; i < 4; i++) { g.save(); g.translate(x - 70 - i * 44, y - 8 + Math.sin(t * 0.01 + i) * 2); g.scale(-1, 1); reindeer(0, 0, t, i); g.restore(); }
        g.strokeStyle = '#081430'; g.lineWidth = 1.2; g.beginPath(); g.moveTo(x - 26, y - 4); g.lineTo(x - 70 - 3 * 44, y - 8); g.stroke();
        g.beginPath(); g.moveTo(x + 30, y + 6); g.quadraticCurveTo(x, y + 12, x - 26, y + 4); g.lineTo(x - 20, y - 10); g.lineTo(x + 20, y - 8); g.closePath(); g.fill(); // sleigh
        g.fillRect(x - 30, y + 10, 66, 2);
        g.beginPath(); g.arc(x + 4, y - 14, 8, 0, TAU); g.fill(); g.beginPath(); g.moveTo(x + 10, y - 18); g.lineTo(x - 2, y - 32); g.lineTo(x - 4, y - 18); g.fill(); // Santa
        if (Math.random() < dt * 40) P({ x: x + 30, y: y + 6, vx: rnd(20, 60), vy: rnd(-10, 20), g: 40, max: rnd(0.6, 1.2), size: rnd(0.8, 1.6), shape: 'star', color: '#fff3c0' });
      }
      // snowy hills
      g.fillStyle = '#c9d9f0'; g.beginPath(); g.moveTo(0, H); for (let x = 0; x <= W + 20; x += 20) g.lineTo(x, gy - 46 - 30 * Math.sin(x * 0.004 + 0.6)); g.lineTo(W, H); g.fill();
      const ground = g.createLinearGradient(0, gy - 20, 0, H);
      ground.addColorStop(0, '#f2f7ff'); ground.addColorStop(1, '#b7c9e6');
      g.fillStyle = ground; g.beginPath(); g.moveTo(0, H); for (let x = 0; x <= W + 20; x += 20) g.lineTo(x, gy - 6 * Math.sin(x * 0.008)); g.lineTo(W, H); g.fill();
      // the cabin with warm windows
      const cy0 = gy - hh;
      g.fillStyle = '#5a3418'; g.fillRect(hx - hw / 2, cy0, hw, hh);
      g.fillStyle = 'rgba(0,0,0,0.2)'; for (let y = cy0 + 10; y < gy; y += 12) g.fillRect(hx - hw / 2, y, hw, 2);
      g.fillStyle = '#3a2010'; g.fillRect(hx + hw * 0.2, cy0 - hh * 0.62, hw * 0.12, hh * 0.4);
      g.fillStyle = '#f4f8ff'; g.beginPath(); g.moveTo(hx - hw * 0.62, cy0 + 4); g.lineTo(hx, cy0 - hh * 0.6); g.lineTo(hx + hw * 0.62, cy0 + 4); g.closePath(); g.fill();
      const wf = 0.85 + Math.sin(t * 0.01) * 0.08;
      for (const wx of [-0.28, 0.12]) {
        g.globalCompositeOperation = 'lighter';
        const lgw = g.createRadialGradient(hx + wx * hw + hw * 0.08, cy0 + hh * 0.45, 4, hx + wx * hw + hw * 0.08, cy0 + hh * 0.45, hw * 0.5);
        lgw.addColorStop(0, `rgba(255,190,90,${0.45 * wf})`); lgw.addColorStop(1, 'rgba(255,150,60,0)');
        g.fillStyle = lgw; g.fillRect(hx - hw, cy0 - hh * 0.3, hw * 2, hh * 1.6);
        g.globalCompositeOperation = 'source-over';
        g.fillStyle = `rgba(255,${200 + 30 * wf},110,1)`; g.fillRect(hx + wx * hw, cy0 + hh * 0.3, hw * 0.17, hh * 0.3);
        g.fillStyle = '#3a2010'; g.fillRect(hx + wx * hw + hw * 0.08, cy0 + hh * 0.3, 2, hh * 0.3); g.fillRect(hx + wx * hw, cy0 + hh * 0.44, hw * 0.17, 2);
      }
      if (Math.random() < dt * 6) P({ x: hx + hw * 0.26, y: cy0 - hh * 0.62, vx: rnd(-6, 14), vy: rnd(-30, -16), g: 0, drag: 1, max: rnd(3, 5), size: rnd(6, 10), shape: 'puff', color: '#dfe8f6' });
      // the tree
      g.fillStyle = '#4a2a12'; g.fillRect(tx - tw * 0.06, gy - th * 0.08, tw * 0.12, th * 0.1);
      for (const [s0, wk] of tiers) {
        const y0 = top + s0 * th, y1 = top + Math.min(1, s0 + 0.36) * th * 0.94, hw2 = (tw / 2) * wk;
        g.fillStyle = '#0d4a2b'; g.beginPath(); g.moveTo(tx, y0); g.lineTo(tx + hw2, y1); g.lineTo(tx - hw2, y1); g.closePath(); g.fill();
        g.fillStyle = '#17663d'; g.beginPath(); g.moveTo(tx, y0); g.lineTo(tx - hw2, y1); g.lineTo(tx - hw2 * 0.2, y1); g.closePath(); g.fill();
        g.fillStyle = '#f4f8ff'; g.beginPath(); g.moveTo(tx - hw2, y1); for (let i = 0; i <= 8; i++) g.lineTo(lerp(tx - hw2, tx + hw2, i / 8), y1 - (i % 2 ? 9 : 3)); g.lineTo(tx + hw2, y1); g.lineTo(tx + hw2 * 0.9, y1 + 4); g.lineTo(tx - hw2 * 0.9, y1 + 4); g.closePath(); g.fill();
      }
      // its lights
      for (const b of bulbs) {
        if (t < b.on) { g.fillStyle = '#1a2a1e'; g.beginPath(); g.arc(b.x, b.y, 3.4, 0, TAU); g.fill(); continue; }
        const k = Math.min(1, (t - b.on) / 160), tw2 = 0.75 + 0.25 * Math.sin(t * 0.004 + b.ph);
        g.globalCompositeOperation = 'lighter';
        const bg2 = g.createRadialGradient(b.x, b.y, 1, b.x, b.y, 18);
        bg2.addColorStop(0, b.col); bg2.addColorStop(1, 'rgba(0,0,0,0)');
        g.globalAlpha = k * tw2 * 0.8; g.fillStyle = bg2; g.beginPath(); g.arc(b.x, b.y, 18, 0, TAU); g.fill();
        g.globalAlpha = k; g.fillStyle = '#ffffff'; g.beginPath(); g.arc(b.x, b.y, 2.4, 0, TAU); g.fill();
        g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
      }
      // the star on top
      const sx = tx, sy = top - 6;
      if (starOn > 0) {
        starOn = Math.min(1, starOn + dt * 3);
        g.save(); g.translate(sx, sy); g.globalCompositeOperation = 'lighter';
        g.rotate(t * 0.0004);
        for (let i = 0; i < 12; i++) { g.rotate(TAU / 12); g.fillStyle = `rgba(255,220,120,${0.12 * starOn})`; g.beginPath(); g.moveTo(0, 0); g.lineTo(220, -10); g.lineTo(220, 10); g.fill(); }
        g.restore();
      }
      g.save(); g.translate(sx, sy); g.fillStyle = starOn > 0 ? '#ffe27a' : '#6b6a4a';
      g.beginPath(); for (let i = 0; i < 10; i++) { const r = i % 2 ? 7 : 18, a = -Math.PI / 2 + (i * Math.PI) / 5; g.lineTo(Math.cos(a) * r, Math.sin(a) * r); } g.closePath(); g.fill();
      if (starOn > 0) { g.globalCompositeOperation = 'lighter'; const sg = g.createRadialGradient(0, 0, 2, 0, 0, 60); sg.addColorStop(0, `rgba(255,240,180,${starOn})`); sg.addColorStop(1, 'rgba(255,200,80,0)'); g.fillStyle = sg; g.beginPath(); g.arc(0, 0, 60, 0, TAU); g.fill(); }
      g.restore();
      // warm glow from the open present
      if (warm > 0) {
        g.globalCompositeOperation = 'lighter';
        const wg = g.createRadialGradient(gx, gy - ph, 10, gx, gy - ph, Math.max(W, H) * 0.7);
        wg.addColorStop(0, `rgba(255,210,120,${0.5 * warm})`); wg.addColorStop(1, 'rgba(255,160,60,0)');
        g.fillStyle = wg; g.fillRect(0, 0, W, H);
        const beam = g.createLinearGradient(gx - pw * 0.5, 0, gx + pw * 0.5, 0);
        beam.addColorStop(0, 'rgba(255,220,140,0)'); beam.addColorStop(0.5, `rgba(255,236,180,${0.55 * warm})`); beam.addColorStop(1, 'rgba(255,220,140,0)');
        g.fillStyle = beam; g.fillRect(gx - pw * 0.55, 0, pw * 1.1, gy - ph * 0.6);
        g.globalCompositeOperation = 'source-over';
      }
      // the present
      const wb = Math.sin(t * 0.06) * wob;
      g.save(); g.translate(gx, gy + 4); g.rotate(wb);
      g.fillStyle = '#c8202a'; g.fillRect(-pw / 2, -ph, pw, ph);
      g.fillStyle = '#e8343c'; g.fillRect(-pw / 2, -ph, pw * 0.18, ph);
      g.fillStyle = '#ffd36b'; g.fillRect(-pw * 0.07, -ph, pw * 0.14, ph);
      if (!lid) {
        g.fillStyle = '#d82a32'; g.fillRect(-pw * 0.56, -ph - ph * 0.2, pw * 1.12, ph * 0.22);
        g.fillStyle = '#ffd36b'; g.fillRect(-pw * 0.07, -ph - ph * 0.2, pw * 0.14, ph * 0.22);
        g.beginPath(); g.ellipse(-pw * 0.16, -ph * 1.28, pw * 0.16, ph * 0.1, -0.5, 0, TAU); g.ellipse(pw * 0.16, -ph * 1.28, pw * 0.16, ph * 0.1, 0.5, 0, TAU); g.fill();
      }
      g.restore();
      if (lid) {
        lid.x += lid.vx * dt; lid.y += lid.vy * dt; lid.vy += 900 * dt; lid.r += lid.vr * dt;
        g.save(); g.translate(lid.x, lid.y); g.rotate(lid.r);
        g.fillStyle = '#d82a32'; g.fillRect(-pw * 0.56, -ph * 0.11, pw * 1.12, ph * 0.22);
        g.fillStyle = '#ffd36b'; g.fillRect(-pw * 0.07, -ph * 0.11, pw * 0.14, ph * 0.22);
        g.restore();
      }
      // snow, golden for a moment after the present opens
      g.fillStyle = '#ffffff';
      for (const f of snow) {
        f.y += f.v * dt; f.x += Math.sin(t * 0.001 + f.ph) * 12 * dt;
        if (f.y > H + 4) { f.y = -4; f.x = rnd(0, W); }
        g.globalAlpha = 0.8; g.fillStyle = warm > 0.3 && f.r > 2 ? '#ffe9a8' : '#ffffff';
        g.beginPath(); g.arc(f.x, f.y, f.r, 0, TAU); g.fill();
      }
      g.globalAlpha = 1;
    };
    at(STAR, () => { starOn = 0.01; burst(isReduced() ? 12 : 60, { x: tx, y: top - 6, colors: ['#ffe27a', '#ffffff'], shape: 'star', min: 80, max: 380, life: 1.4, sMin: 1.2, sMax: 2.6 }); ring('#ffe27a', { w: 5, speed: 700, life: 0.8 }); });
    SHAKE.forEach((a, i) => at(a, () => { wob = 0.05 + i * 0.03; }));
    at(OPEN, () => {
      wob = 0; warm = 1;
      lid = { x: gx, y: gy + 4 - ph * 1.1, vx: rnd(-160, 160), vy: -820, r: 0, vr: rnd(-6, 6) };
      flash('#fff3d0', 900);
      cur.shake = 14;
      root.classList.add('blast');
      ring('#ffffff', { w: 10, speed: 1400, life: 0.7 }); ring('#ffd36b', { w: 7 }); ring('#ff4d4d', { w: 5, speed: 600, life: 1.2 });
      burst(isReduced() ? 30 : 180, { x: gx, y: gy - ph, colors: cols, shape: ['star', 'dot'], min: 160, max: 900, life: 2.2 });
      cur.rays = { a: 0, target: 0.45, spin: 0.05, speed: 0.12, count: 20, colors: ['#ffd36b', '#ffffff', '#ff4d4d'] };
      show(els.item, 'reveal');
      reveal('MERRY CHRISTMAS', cols);
    });
  };

  // ------------------------------------------------------------------ 2.29.2: the realm bundles
  // Sword series (Twilight Blades, Star Rapier, Ice Falcon, Gold Blossom Knight, Ice Rose Blade) and Elemental series
  // (Abyss, Tide Valkyrie, Storm Crown): each a short story with your own skin before the cosmetics appear.
  // sfx.js plays the same timelines (TRACKS.twilight / rapier / falcon / goldknight / iceblade / abyss / tide / gale).

  /** A pixel sword: hilt at (x, y), the blade pointing along ang (0 = up), L long. {blade, edge, guard, grip, glow} */
  function sword(x, y, ang, L, o = {}) {
    g.save(); g.translate(x, y); g.rotate(ang);
    g.globalCompositeOperation = 'source-over';
    const w = Math.max(3, L * 0.075), b0 = -L * 0.14 - w * 0.9;
    if (o.glow) {
      g.globalCompositeOperation = 'lighter';
      const gl = g.createLinearGradient(-w * 4, 0, w * 4, 0);
      gl.addColorStop(0, 'rgba(0,0,0,0)'); gl.addColorStop(0.5, o.glow); gl.addColorStop(1, 'rgba(0,0,0,0)');
      g.globalAlpha = o.glowA ?? 0.55; g.fillStyle = gl; g.fillRect(-w * 4, -L * 1.05, w * 8, L * 0.95);
      g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
    }
    const bg = g.createLinearGradient(-w / 2, 0, w / 2, 0);
    bg.addColorStop(0, o.edge || '#8d97ab'); bg.addColorStop(0.5, o.blade || '#f4f7ff'); bg.addColorStop(1, o.edge || '#8d97ab');
    g.fillStyle = bg;
    g.beginPath(); g.moveTo(-w / 2, b0); g.lineTo(-w / 2, -L * 0.9); g.lineTo(0, -L); g.lineTo(w / 2, -L * 0.9); g.lineTo(w / 2, b0); g.closePath(); g.fill();
    g.fillStyle = 'rgba(255,255,255,0.6)'; g.fillRect(-w * 0.08, -L * 0.88, w * 0.16, L * 0.7);
    g.fillStyle = o.guard || '#c9a24a'; g.fillRect(-w * 1.9, b0, w * 3.8, w * 0.9);
    g.fillStyle = o.grip || '#2a1a12'; g.fillRect(-w * 0.42, -L * 0.14, w * 0.84, L * 0.14);
    g.fillStyle = o.guard || '#c9a24a'; g.beginPath(); g.arc(0, w * 0.3, w * 0.6, 0, TAU); g.fill();
    g.restore();
  }
  /** A butterfly at (x, y): wings beating (ph), tilted along its flight. */
  function butterfly(x, y, s, color, ph, tilt = 0) {
    const f = Math.abs(Math.sin(ph));
    g.save(); g.translate(x, y); g.rotate(tilt);
    g.fillStyle = color;
    for (const d of [-1, 1]) { g.save(); g.scale(d * (0.25 + 0.75 * f), 1); g.beginPath(); g.ellipse(s * 0.55, -s * 0.35, s * 0.6, s * 0.45, 0.4, 0, TAU); g.ellipse(s * 0.45, s * 0.35, s * 0.42, s * 0.32, -0.3, 0, TAU); g.fill(); g.restore(); }
    g.fillStyle = '#3a2a10'; g.fillRect(-s * 0.08, -s * 0.5, s * 0.16, s);
    g.restore();
  }
  /** A radial glow (lighter). */
  function glowAt(x, y, r, color, a = 1) {
    if (a <= 0.003 || r <= 0) return;
    const gr = g.createRadialGradient(x, y, 0, x, y, r);
    gr.addColorStop(0, color); gr.addColorStop(1, 'rgba(0,0,0,0)');
    g.globalCompositeOperation = 'lighter'; g.globalAlpha = Math.min(1, a);
    g.fillStyle = gr; g.fillRect(x - r, y - r, r * 2, r * 2);
    g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
  }
  /** The common ending: flash, rings, rays, a burst in the bundle's colours, then rarity / title / sub. */
  function realmReveal(label, cols, o = {}) {
    root.classList.add('blast');
    flash(o.flash || '#ffffff', o.flashMs || 900);
    cur.shake = Math.max(cur.shake, o.shake ?? 18);
    ring('#ffffff', { w: 11, speed: 1700, life: 0.7 }); ring(cols[0], { w: 8 }); ring(cols[1] || cols[0], { w: 5, speed: 600, life: 1.2 });
    burst(isReduced() ? 30 : 220, { colors: cols, shape: o.shapes || ['dot', 'star', 'streak'], min: 160, max: 1000, life: 2.4, sMin: 1.4, sMax: 4 });
    cur.rays = { a: 0, target: 0.5, spin: 0.04, speed: 0.12, count: 20, colors: o.rays || cols };
    show(els.item, 'reveal');
    reveal(label, cols);
  }
  const vignette = (a, col = '0,0,0') => {
    const v = g.createRadialGradient(W / 2, H / 2, Math.min(W, H) * 0.3, W / 2, H / 2, Math.max(W, H) * 0.75);
    v.addColorStop(0, `rgba(${col},0)`); v.addColorStop(1, `rgba(${col},${a})`);
    g.globalCompositeOperation = 'source-over'; g.fillStyle = v; g.fillRect(0, 0, W, H);
  };
  const CAP_FONT = () => `italic 600 ${Math.round(Math.min(26, Math.max(17, W / 48)))}px ${FONT()}`;

  // ---- Twilight Blades / Star Rapier: two swordfighters who love each other. They embrace on a cliff, then turn and
  // watch the sun go down together. The two shows are the same story – places swapped, the other colours.
  function lovers(o, star) {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const me = skinImage(o.skin);
    const blackBlue = { skin: '#e8c0a0', hair: '#14141c', coat: '#14161f', trim: '#2a8cff', hand: '#101018', pants: '#101218', boots: '#0a0a10', coatLong: true };
    const redWhite = { skin: '#f2cdb0', hair: '#c8742e', long: true, eye: '#5a3a20', coat: '#f4f1ee', trim: '#d8283a', hand: '#f4f1ee', pants: '#d8283a', boots: '#f4f1ee' };
    const other = paintSkin(star ? blackBlue : redWhite);
    // Twilight: you (in black and blue) on the left; Star Rapier: you on the right, the sky red and white
    const sky = star ? ['#2a0a18', '#7a1630', '#e8485a', '#ffd2c0'] : ['#04061a', '#16205a', '#5a4aa8', '#ffb070'];
    const sunC = star ? ['#fff4ea', '#ff7a6a', 'rgba(255,60,80,'] : ['#fff2d8', '#ffa850', 'rgba(255,130,70,'];
    const petal = star ? ['#ffffff', '#ff8a9a', '#ffd0d8'] : ['#9ad8ff', '#ffffff', '#5a7aff'];
    const s = Math.max(3, Math.round((H * 0.25) / 32));
    const gy = Math.round(H * 0.8), edge = W * 0.62;
    const HUG = 1200, PART = 3300, TURN = 3700, WATCH = 4600, REVEAL = 7600;
    const tex = Array.from({ length: 6 }, () => blockTexture('grass'));
    const bs = 16 * s;
    const ridges = [0, 1, 2].map(() => [rnd(0, TAU), rnd(0, TAU)]);
    const birds = Array.from({ length: 5 }, (_, i) => ({ x: -80 - i * 60, y: H * (0.25 + 0.06 * (i % 3)), v: rnd(40, 70), ph: rnd(0, TAU) }));
    const stars = makeStars(isReduced() ? 60 : 180, H * 0.5);
    // where the two stand: close together near the cliff edge; the left one faces right, the right one left (the hug)
    const xa = W * 0.36, xb = W * 0.36 + 9 * s;
    const leftSkin = star ? other : me, rightSkin = star ? me : other;
    let cross = 0;
    cur.scene = (dt, t) => {
      const set = ease(span(t, 0, REVEAL + 600));      // the sun goes down over the whole story
      const sunY = lerp(H * 0.48, gy - H * 0.02, set), sunX = W * 0.8;
      // sky
      const sk = g.createLinearGradient(0, 0, 0, gy);
      sk.addColorStop(0, sky[0]); sk.addColorStop(0.45, sky[1]); sk.addColorStop(0.8, sky[2]); sk.addColorStop(1, sky[3]);
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.fillStyle = sk; g.fillRect(-50, -50, W + 100, H + 100);
      drawStars(stars, t, set * 0.9);
      // the sun and its glow
      glowAt(sunX, sunY, Math.max(W, H) * 0.55, sunC[2] + '0.55)', 1 - set * 0.4);
      glowAt(sunX, sunY, 220, sunC[1], 0.9);
      g.save(); g.beginPath(); g.rect(0, 0, W, gy - H * 0.02); g.clip();
      g.fillStyle = sunC[0]; g.shadowColor = sunC[1]; g.shadowBlur = 60; g.beginPath(); g.arc(sunX, sunY, Math.min(W, H) * 0.09, 0, TAU); g.fill(); g.shadowBlur = 0;
      g.restore();
      // long thin clouds, lit from below
      g.globalCompositeOperation = 'source-over';
      for (let i = 0; i < 4; i++) {
        const cy2 = H * (0.18 + i * 0.09), off = ((t * 0.006 * (i + 1)) % (W + 600)) - 300;
        g.globalAlpha = 0.35 - i * 0.05; g.fillStyle = i % 2 ? sky[2] : sky[3];
        g.beginPath(); g.ellipse(W * (0.2 + i * 0.22) + off * 0.2, cy2, W * 0.24, 7 + i * 2, 0, 0, TAU); g.fill();
      }
      g.globalAlpha = 1;
      // far ridges, darker towards us
      ridges.forEach(([a, b], i) => {
        g.fillStyle = star ? ['#5a1a2e', '#3a0f1e', '#24080f'][i] : ['#1f2c5e', '#141c3e', '#0b1026'][i];
        g.beginPath(); g.moveTo(0, H);
        for (let x = 0; x <= W + 20; x += 18) g.lineTo(x, gy - H * 0.02 - (60 - i * 18) - 30 * Math.sin(x * 0.004 + a) - 14 * Math.sin(x * 0.011 + b));
        g.lineTo(W, H); g.fill();
      });
      // sea of light under the sun, with a glittering path
      g.globalCompositeOperation = 'lighter';
      for (let i = 0; i < 26; i++) {
        const yy = gy - H * 0.02 + i * 3, ww = (20 + i * 9) * (0.6 + 0.4 * Math.sin(t * 0.003 + i));
        g.globalAlpha = 0.25 * (1 - i / 26) * (1 - set * 0.5); g.fillStyle = sunC[0]; g.fillRect(sunX - ww / 2, yy, ww, 1.5);
      }
      g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
      // the cliff: blocks up to the edge, then a dark drop
      g.save(); g.beginPath(); g.rect(-10, gy, edge + 10, H - gy + 10); g.clip();
      drawBlocks(tex, gy, bs, 0.45 + set * 0.3);
      g.restore();
      g.fillStyle = '#05040a'; g.fillRect(edge - 2, gy, 4, H - gy);
      // birds
      for (const b of birds) {
        b.x += b.v * dt; if (b.x > W + 60) b.x = -60;
        const fl = Math.sin(t * 0.012 + b.ph) * 5;
        g.strokeStyle = 'rgba(10,6,20,0.8)'; g.lineWidth = 2; g.beginPath(); g.moveTo(b.x - 9, b.y - fl); g.lineTo(b.x, b.y); g.lineTo(b.x + 9, b.y - fl); g.stroke();
      }
      // the two: they step together and hold each other (arms forward), part, the right one turns, both watch the sun
      const back = 0.25 + set * 0.45, tint = [star ? '#1a0610' : '#040616', back];
      const come = ease(span(t, 0, HUG));
      const hug = ease(span(t, HUG - 300, HUG + 500)) * (1 - ease(span(t, PART, PART + 500)));
      const turn = ease(span(t, TURN, TURN + 450));
      const la = xa - 30 * (1 - come), lb = xb + 30 * (1 - come);
      const bob = Math.sin(t * 0.004) * 0.06;
      // the right one turns from facing left (-1) to facing the sun (+1), passing through 0 – a real turn
      const fb = lerp(-1, 1, turn);
      mcPlayer(rightSkin, lb + turn * 3 * s, gy, s, { face: Math.abs(fb) < 0.08 ? 0.08 * Math.sign(fb || 1) : fb, arm: 1.25 * hug + 0.15 * (1 - hug), farArm: 1.1 * hug, head: hug * -0.15 + turn * 0.12 + bob, tint, walk: (1 - come) * Math.sin(t * 0.012) * 0.5 });
      mcPlayer(leftSkin, la, gy, s, { face: 1, arm: 1.3 * hug, farArm: 1.15 * hug + turn * 0.4, head: turn * 0.12 + bob, tint, walk: (1 - come) * Math.sin(t * 0.012 + 1) * 0.5 });
      // after the turn: the right one leans against the left one's shoulder
      // swords planted next to them
      sword(la - 7 * s, gy + 2, 0.08, 15 * s, star ? { blade: '#f6f2ff', edge: '#b8b0c8', guard: '#e8e2f0', grip: '#d8283a' } : { blade: '#2a3040', edge: '#0c0e16', guard: '#3a6aff', grip: '#0a0a12', glow: 'rgba(80,160,255,0.9)', glowA: 0.25 });
      sword(lb + 10 * s, gy + 2, -0.1, 15 * s, star ? { blade: '#2a3040', edge: '#0c0e16', guard: '#3a6aff', grip: '#0a0a12', glow: 'rgba(80,160,255,0.9)', glowA: 0.25 } : { blade: '#f6f2ff', edge: '#b8b0c8', guard: '#e8e2f0', grip: '#d8283a' });
      // a soft heart of light between them while they hold each other
      if (hug > 0.02) { glowAt((la + lb) / 2, gy - 22 * s, 90, star ? 'rgba(255,120,150,0.8)' : 'rgba(120,180,255,0.8)', hug * 0.6); heartGlow((la + lb) / 2, gy - 34 * s - hug * 10, 8 + hug * 4, hug); }
      captions(star
        ? [[600, 3300, 'Wherever you go…'], [3700, 7200, '…I will be right beside you.']]
        : [[600, 3300, 'Two blades. One promise.'], [3700, 7200, '…until the very last sunset.']], t, H * 0.12, CAP_FONT(), '#ffffff');
      vignette(0.55);
      // their blades of light cross at the reveal
      if (cross > 0) {
        cross = Math.max(0, cross - dt * 0.6);
        const L2 = Math.max(W, H) * 0.7 * Math.min(1, (1 - cross) * 4 + 0.2);
        g.globalCompositeOperation = 'lighter';
        for (const [a, c] of [[-0.75, star ? '#ff6a7a' : '#3a8cff'], [0.75, star ? '#ffffff' : '#9ad8ff']]) {
          g.save(); g.translate(cx, cy); g.rotate(a);
          const lg = g.createLinearGradient(-L2, 0, L2, 0);
          lg.addColorStop(0, 'rgba(0,0,0,0)'); lg.addColorStop(0.5, c); lg.addColorStop(1, 'rgba(0,0,0,0)');
          g.globalAlpha = cross; g.fillStyle = lg; g.fillRect(-L2, -5, L2 * 2, 10); g.fillStyle = '#ffffff'; g.fillRect(-L2 * 0.6, -1, L2 * 1.2, 2);
          g.restore();
        }
        g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
      }
    };
    function heartGlow(x, y, r, a) {
      g.save(); g.globalAlpha = Math.min(1, a) * (0.75 + 0.25 * Math.sin(cur.time * 0.008)); heart(x, y, r, star ? '#ff6f8a' : '#7ab8ff'); g.restore();
    }
    cur.tick = (t, dt) => {
      if (Math.random() < dt * (isReduced() ? 3 : 14)) P({ x: rnd(-40, W * 0.6), y: rnd(-20, H * 0.7), vx: rnd(60, 140), vy: rnd(10, 50), g: 0, drag: 1, max: rnd(4, 7), size: rnd(3, 6), shape: 'petal', color: pick(petal), ph: rnd(0, TAU), vr: rnd(-2, 2), fadeIn: true });
      if (t > WATCH && Math.random() < dt * 6) P({ x: rnd(0, W), y: rnd(H * 0.4, H * 0.9), vx: rnd(-10, 10), vy: -rnd(8, 24), g: 0, drag: 1, max: rnd(2, 4), size: rnd(1.2, 2.4), shape: 'dot', color: star ? '#ffb0a0' : '#9ad8ff', fadeIn: true });
    };
    at(REVEAL - 250, () => { cross = 1; });
    at(REVEAL, () => realmReveal(star ? 'STAR RAPIER' : 'TWILIGHT BLADES', cols, { flash: star ? '#fff0f2' : '#eaf6ff' }));
  }
  SHOWS.twilight = (o) => lovers(o, false);
  SHOWS.rapier = (o) => lovers(o, true);

  // ---- Ice Falcon: first person behind a sniper rifle in the snow. Up goes the scope, the cross-hair sways with your
  // breath, it steadies on a far-away head – one shot, a perfect headshot in a burst of ice.
  SHOWS.falcon = function falcon() {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const enemy = paintSkin({ skin: '#d8a888', hair: '#3a2418', coat: '#6a2a2a', trim: '#2a1010', hand: '#3a1a1a', pants: '#2a2a32', boots: '#141418' });
    const UP = 1500, AIM = 2200, FIRE = 5000, HIT = 5350, DOWN = 6300, REVEAL = 6800;
    const hz = H * 0.58; // horizon
    const tx = W * 0.63, ty = hz - H * 0.03, ts = Math.max(1, H / 420); // the target, far away on a ridge
    const peaks = Array.from({ length: 9 }, (_, i) => [W * (i / 8) + rnd(-60, 60), hz - rnd(H * 0.12, H * 0.3)]);
    const flakes = Array.from({ length: isReduced() ? 60 : 260 }, () => ({ x: rnd(0, W), y: rnd(0, H), z: rnd(0.3, 1.4) }));
    let fall = 0, burstAt = 0, kick = 0;
    const headX = () => tx + 0.5 * ts, headY = () => ty - 28 * ts;
    function world(zoom, fx, fy) {
      // the snowy valley: sky, mountains, the far ridge with the target – zoomed `zoom`× around (fx, fy)
      g.save();
      g.translate(W / 2, H / 2); g.scale(zoom, zoom); g.translate(-fx, -fy);
      const sk = g.createLinearGradient(0, 0, 0, hz);
      sk.addColorStop(0, '#6f8fb0'); sk.addColorStop(1, '#d8e8f4');
      g.fillStyle = sk; g.fillRect(-W, -H, W * 3, hz + H);
      g.fillStyle = '#9fb4c8';
      g.beginPath(); g.moveTo(-W, hz); for (const [x, y] of peaks) g.lineTo(x, y); g.lineTo(W * 2, hz); g.fill();
      g.fillStyle = '#f2f7fc';
      for (const [x, y] of peaks) { g.beginPath(); g.moveTo(x, y); g.lineTo(x - 40, y + 46); g.lineTo(x + 40, y + 46); g.fill(); }
      g.fillStyle = '#e6eef6'; g.fillRect(-W, hz, W * 3, H);
      // the ridge the target stands on
      g.fillStyle = '#cfdbe8'; g.beginPath(); g.ellipse(tx, hz + 6, W * 0.16, H * 0.05, 0, Math.PI, TAU); g.fill();
      // a few dark pines
      for (let i = 0; i < 14; i++) { const px = (i * 173) % W, py = hz + 10 + (i % 3) * 6; g.fillStyle = '#2a3a42'; g.beginPath(); g.moveTo(px, py - 26); g.lineTo(px - 8, py); g.lineTo(px + 8, py); g.fill(); }
      // the target (falls back after the hit)
      g.save(); g.translate(tx, ty); g.rotate(-fall * 1.45); mcPlayer(enemy, 0, 0, ts, { face: -1, head: fall * 0.3, arm: 0.2, farArm: -0.1 }); g.restore();
      g.restore();
    }
    function rifle(t, k) {
      // the rifle in the bottom right, raised with k (0..1) towards the middle
      const bx = lerp(W * 0.78, W * 0.55, k) + Math.sin(t * 0.0017) * 4, by = lerp(H * 0.95, H * 1.25, k) + Math.cos(t * 0.0023) * 3 + kick * 30;
      g.save(); g.translate(bx, by); g.rotate(lerp(-0.42, -0.05, k) - kick * 0.12);
      const u = Math.max(3, H / 140);
      g.fillStyle = '#20262c'; g.fillRect(-u * 2, -u * 40, u * 4, u * 40);               // barrel
      g.fillStyle = '#2f3940'; g.fillRect(-u * 4, -u * 22, u * 8, u * 30);               // body
      g.fillStyle = '#3affd8'; g.fillRect(-u * 4, -u * 14, u * 8, u * 1.2);              // ice-teal stripe
      g.fillStyle = '#14181c'; g.fillRect(-u * 3, -u * 34, u * 6, u * 12);               // the scope
      g.fillStyle = '#5ad8ff'; g.fillRect(-u * 2.2, -u * 34.5, u * 4.4, u * 1.2);
      g.fillStyle = '#e8eef4'; g.fillRect(-u * 5, u * 6, u * 10, u * 18);                // white wrapped stock
      g.restore();
    }
    cur.scene = (dt, t) => {
      kick *= Math.pow(0.02, dt);
      if (t > HIT) fall = Math.min(1, fall + dt * 1.4);
      const scope = ease(span(t, UP, AIM)) * (1 - ease(span(t, DOWN, DOWN + 450)));
      // the sway: big, then smaller as you hold your breath, nearly still for the shot
      const steady = ease(span(t, AIM, FIRE - 300));
      const amp = lerp(H * 0.05, H * 0.004, steady);
      const sx = Math.sin(t * 0.0011 * 2.1) * amp + Math.sin(t * 0.0031) * amp * 0.3;
      const sy = Math.sin(t * 0.0011 * 1.3 + 1) * amp * 0.7 + Math.pow(Math.max(0, Math.sin(t * 0.0072)), 12) * amp * 0.4;
      const zoom = lerp(1, 7, scope);
      const fx = lerp(W / 2, headX() + sx / 7, scope), fy = lerp(H / 2, headY() + sy / 7 - kick * 14, scope);
      world(zoom, fx, fy);
      // snow drifting past, closer flakes bigger
      g.fillStyle = '#ffffff';
      for (const f of flakes) {
        f.x -= (30 + 90 * f.z) * dt; f.y += (40 + 50 * f.z) * dt;
        if (f.x < -5) f.x = W + 5; if (f.y > H + 5) { f.y = -5; f.x = rnd(0, W + 100); }
        g.globalAlpha = 0.5 + 0.4 * f.z; g.fillRect(f.x, f.y, 1.4 * f.z + 0.6, 1.4 * f.z + 0.6);
      }
      g.globalAlpha = 1;
      // the tracer to the head
      if (t > FIRE && t < HIT + 80) {
        const k = span(t, FIRE, HIT);
        const ex = lerp(W * 0.5, W / 2, k), ey = lerp(H * 0.9, H / 2, k);
        g.globalCompositeOperation = 'lighter'; g.strokeStyle = '#bff8ff'; g.lineWidth = lerp(6, 1.5, k);
        g.beginPath(); g.moveTo(lerp(W / 2, ex, 0.6), lerp(H * 0.95, ey, 0.6)); g.lineTo(ex, ey); g.stroke(); g.globalCompositeOperation = 'source-over';
      }
      if (scope > 0.01) {
        // the scope: black around a round window, the cross-hair with mil dots, a teal tint at the rim
        const R = lerp(Math.max(W, H), Math.min(W, H) * 0.42, scope);
        g.save();
        g.fillStyle = '#000'; g.beginPath(); g.rect(0, 0, W, H); g.arc(W / 2, H / 2, R, 0, TAU, true); g.fill('evenodd');
        const rim = g.createRadialGradient(W / 2, H / 2, R * 0.82, W / 2, H / 2, R);
        rim.addColorStop(0, 'rgba(0,0,0,0)'); rim.addColorStop(1, 'rgba(0,20,24,0.85)');
        g.fillStyle = rim; g.beginPath(); g.arc(W / 2, H / 2, R, 0, TAU); g.fill();
        g.globalAlpha = scope; g.strokeStyle = '#0a0a0a'; g.lineWidth = 1.5;
        g.beginPath(); g.moveTo(W / 2 - R, H / 2); g.lineTo(W / 2 - 14, H / 2); g.moveTo(W / 2 + 14, H / 2); g.lineTo(W / 2 + R, H / 2);
        g.moveTo(W / 2, H / 2 - R); g.lineTo(W / 2, H / 2 - 14); g.moveTo(W / 2, H / 2 + 14); g.lineTo(W / 2, H / 2 + R); g.stroke();
        g.lineWidth = 4; g.beginPath(); g.moveTo(W / 2 - R, H / 2); g.lineTo(W / 2 - R * 0.55, H / 2); g.moveTo(W / 2 + R * 0.55, H / 2); g.lineTo(W / 2 + R, H / 2); g.moveTo(W / 2, H / 2 + R * 0.55); g.lineTo(W / 2, H / 2 + R); g.stroke();
        g.fillStyle = '#0a0a0a'; for (let i = 1; i < 5; i++) for (const d of [-1, 1]) { g.fillRect(W / 2 + d * i * R * 0.1 - 1.5, H / 2 - 1.5, 3, 3); g.fillRect(W / 2 - 1.5, H / 2 + d * i * R * 0.1 - 1.5, 3, 3); }
        g.fillStyle = '#ff2a3c'; g.beginPath(); g.arc(W / 2, H / 2, 2.2, 0, TAU); g.fill();
        g.restore();
        captions([[AIM + 200, FIRE - 200, 'Breathe in… hold it.']], t, H / 2 + R * 0.72, CAP_FONT(), '#e8fbff');
      }
      // the rifle outside the scope
      if (scope < 0.6) { g.globalAlpha = 1 - scope / 0.6; rifle(t, ease(span(t, UP - 300, UP + 400))); g.globalAlpha = 1; }
      if (t < UP + 200) captions([[300, UP, 'One shot.']], t, H * 0.14, CAP_FONT(), '#ffffff');
      // HEADSHOT
      if (burstAt) {
        const k = span(t, burstAt, burstAt + 350);
        bigText('HEADSHOT', W / 2, H * 0.3, Math.min(W * 0.1, 96), k * (1 - span(t, DOWN, DOWN + 300)), '#e8fdff', '#3affd8');
      }
      vignette(0.45, '0,10,20');
    };
    at(FIRE, () => {
      kick = 1; cur.shake = 26;
      flash('rgba(220,250,255,0.85)', 260);
    });
    at(HIT, () => {
      burstAt = HIT;
      cur.shake = 10;
      // the head bursts into ice, not blood
      for (let i = 0; i < (isReduced() ? 16 : 70); i++) {
        const a = rnd(0, TAU), sp = rnd(120, 700), sz = rnd(4, 11);
        P({ x: W / 2, y: H / 2, vx: Math.cos(a) * sp, vy: Math.sin(a) * sp - 120, g: 700, drag: 0.98, max: rnd(0.8, 1.6), size: sz, shape: 'shard', pts: [[0, -1], [0.6, 0.2], [0.1, 1], [-0.5, 0.3]], vr: rnd(-12, 12) });
      }
      burst(isReduced() ? 20 : 90, { x: W / 2, y: H / 2, colors: ['#ffffff', '#bff8ff', '#3affd8'], shape: ['star', 'dot'], min: 80, max: 520, life: 1.3, sMin: 1.2, sMax: 3 });
      ring('#bff8ff', { w: 5, speed: 900, life: 0.6 });
    });
    at(REVEAL, () => {
      realmReveal('ICE FALCON', cols, { flash: '#e8fdff', shapes: ['star', 'dot', 'streak'] });
      for (let i = 0; i < (isReduced() ? 8 : 30); i++) { const a = rnd(0, TAU), sp = rnd(160, 520); P({ vx: Math.cos(a) * sp, vy: Math.sin(a) * sp, g: 40, drag: 0.94, max: rnd(4, 6), size: rnd(4, 6), shape: 'feather', sway: rnd(1.4, 2.4), ph: rnd(0, TAU) }); }
    });
  };

  // ---- Gold Blossom Knight: you fly up holding a golden sword. Golden butterflies come from everywhere and form a giant
  // flower in the sky; its heart charges and fires a golden laser that sweeps from left to right – into the camera. BOOM.
  SHOWS.goldknight = function goldknight(o) {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const img = skinImage(o.skin);
    const RISE = 2000, SWARM = 1800, FORM = 4300, CHARGE = 5000, FIRE = 6300, HIT = 7300;
    const s = Math.max(3, Math.round((H * 0.2) / 32));
    const fxC = W / 2, fyC = H * 0.36, FR = Math.min(W, H) * 0.3;
    const N = isReduced() ? 70 : 260;
    // targets: five petals (a rose curve) and an inner ring
    const flies = Array.from({ length: N }, (_, i) => {
      let tx, ty;
      if (i % 5 === 0) { const a = (i / N) * TAU * 3; tx = fxC + Math.cos(a) * FR * 0.18; ty = fyC + Math.sin(a) * FR * 0.18; }
      else { const a = rnd(0, TAU), r = FR * Math.abs(Math.cos(2.5 * a)) * rnd(0.55, 1); tx = fxC + Math.cos(a) * r; ty = fyC + Math.sin(a) * r; }
      const side = i % 4, from = side === 0 ? [-40, rnd(0, H)] : side === 1 ? [W + 40, rnd(0, H)] : side === 2 ? [rnd(0, W), -40] : [rnd(0, W), H + 40];
      return { x: from[0], y: from[1], tx, ty, ph: rnd(0, TAU), sp: rnd(14, 22), d: rnd(0, 900), s: rnd(5, 9), c: pick(['#ffd24a', '#ffe9a0', '#ffb830', '#fff6d8']) };
    });
    let beam = 0, charge = 0;
    const tex = Array.from({ length: 6 }, () => blockTexture('grass'));
    cur.scene = (dt, t) => {
      const gold = ease(span(t, FORM, FORM + 700));
      // a golden morning, darkening a little while the flower charges
      const sk = g.createLinearGradient(0, 0, 0, H);
      sk.addColorStop(0, '#2a1a3a'); sk.addColorStop(0.5, '#8a4a5a'); sk.addColorStop(0.85, '#ffb070'); sk.addColorStop(1, '#ffe0a0');
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.fillStyle = sk; g.fillRect(-50, -50, W + 100, H + 100);
      g.fillStyle = `rgba(10,4,0,${0.45 * charge})`; g.fillRect(0, 0, W, H);
      glowAt(W / 2, H, Math.max(W, H) * 0.6, 'rgba(255,200,90,0.5)', 1);
      // meadow
      const gy = H * 0.9, bs = 16 * s;
      drawBlocks(tex, gy, bs, 0.3);
      // the flower: petals of light behind the butterflies, turning slowly
      if (gold > 0) {
        g.save(); g.translate(fxC, fyC); g.rotate(t * 0.00015);
        g.globalCompositeOperation = 'lighter';
        for (let i = 0; i < 5; i++) {
          g.save(); g.rotate((i / 5) * TAU);
          const pg = g.createRadialGradient(FR * 0.5, 0, 0, FR * 0.5, 0, FR * 0.6);
          pg.addColorStop(0, `rgba(255,220,110,${0.35 * gold})`); pg.addColorStop(1, 'rgba(255,170,40,0)');
          g.fillStyle = pg; g.beginPath(); g.ellipse(FR * 0.52, 0, FR * 0.55, FR * 0.24, 0, 0, TAU); g.fill();
          g.strokeStyle = `rgba(255,236,160,${0.5 * gold})`; g.lineWidth = 2; g.stroke();
          g.restore();
        }
        g.restore();
        glowAt(fxC, fyC, FR * (0.35 + charge * 0.6), 'rgba(255,230,140,0.9)', gold * (0.6 + charge));
        g.globalCompositeOperation = 'source-over';
      }
      // the butterflies
      for (const f of flies) {
        const k = ease(span(t, SWARM + f.d, FORM + f.d * 0.4));
        const wob = (1 - k * 0.8) * 26;
        const x = lerp(f.x, f.tx, k) + Math.sin(t * 0.002 + f.ph) * wob, y = lerp(f.y, f.ty, k) + Math.cos(t * 0.0026 + f.ph) * wob;
        if (t < SWARM + f.d) continue;
        // pulled into the heart while it charges
        const pull = ease(span(t, CHARGE + f.d * 0.3, FIRE));
        const px = lerp(x, fxC, pull), py = lerp(y, fyC, pull);
        if (pull > 0.98) continue;
        g.globalAlpha = 1 - pull * 0.5;
        butterfly(px, py, f.s * (1 - pull * 0.6), f.c, t * 0.001 * f.sp + f.ph, Math.sin(t * 0.001 + f.ph) * 0.4);
      }
      g.globalAlpha = 1;
      // you: flying up with the golden sword raised
      const up = ease(span(t, 0, RISE));
      const px = W * 0.5, py = lerp(H * 1.15, H * 0.84, up) + Math.sin(t * 0.003) * 6;
      const pose = { face: 1, arm: 2.85, farArm: 0.5 + Math.sin(t * 0.004) * 0.1, walk: Math.sin(t * 0.004) * 0.2, head: 0.5 };
      glowAt(px, py - 16 * s, 26 * s, 'rgba(255,210,90,0.7)', 0.8);
      mcPlayer(img, px, py, s, pose);
      const [hx, hy] = handPos(px, py, s, pose);
      sword(hx, hy, 0.05, 26 * s, { blade: '#fff3c0', edge: '#c8901a', guard: '#ffd24a', grip: '#6a3a10', glow: 'rgba(255,220,100,0.9)', glowA: 0.5 + charge * 0.5 });
      // the charge: an orb growing in the flower's heart, light streaks sucked in
      if (charge > 0) {
        g.globalCompositeOperation = 'lighter';
        for (let i = 0; i < 10; i++) {
          const a = rnd(0, TAU), r = rnd(FR * 0.6, FR * 1.6);
          g.strokeStyle = `rgba(255,230,150,${0.5 * charge})`; g.lineWidth = 1.5;
          g.beginPath(); g.moveTo(fxC + Math.cos(a) * r, fyC + Math.sin(a) * r); g.lineTo(fxC + Math.cos(a) * r * 0.6, fyC + Math.sin(a) * r * 0.6); g.stroke();
        }
        g.fillStyle = '#fffbe8'; g.beginPath(); g.arc(fxC, fyC, 8 + charge * 26 + Math.sin(t * 0.05) * 3, 0, TAU); g.fill();
        g.globalCompositeOperation = 'source-over';
      }
      // the laser: from the heart to a point sweeping from left to right; it widens as it comes at you
      if (beam > 0 && t < HIT + 60) {
        const k = span(t, FIRE, HIT);
        const ex = lerp(-W * 0.15, W / 2, ease(k)), ey = lerp(H * 1.05, H * 0.62, k);
        const wid = lerp(16, Math.max(W, H) * 0.5, Math.pow(k, 3));
        const a = Math.atan2(ey - fyC, ex - fxC), len = Math.hypot(ex - fxC, ey - fyC);
        g.save(); g.translate(fxC, fyC); g.rotate(a);
        g.globalCompositeOperation = 'lighter';
        const bg2 = g.createLinearGradient(0, -wid, 0, wid);
        bg2.addColorStop(0, 'rgba(255,170,40,0)'); bg2.addColorStop(0.35, 'rgba(255,200,80,0.7)'); bg2.addColorStop(0.5, '#fffdf0'); bg2.addColorStop(0.65, 'rgba(255,200,80,0.7)'); bg2.addColorStop(1, 'rgba(255,170,40,0)');
        g.fillStyle = bg2; g.beginPath(); g.moveTo(0, -12); g.lineTo(len, -wid); g.lineTo(len, wid); g.lineTo(0, 12); g.fill();
        g.restore();
        // the ground burns where it hits
        glowAt(ex, Math.min(ey, H * 0.95), 120 + wid * 0.6, 'rgba(255,220,120,0.95)', 1);
        if (Math.random() < 0.9) burst(isReduced() ? 2 : 8, { x: ex, y: Math.min(ey, H * 0.95), colors: ['#ffffff', '#ffe08a', '#ffb830'], shape: ['dot', 'streak'], min: 120, max: 520, g: 500, life: 0.9, sMin: 1, sMax: 3 });
        cur.shake = 6 + k * 18;
        g.globalCompositeOperation = 'source-over';
      }
      captions([[400, 2400, 'Rise, knight of the golden blossom.']], t, H * 0.1, CAP_FONT(), '#fff3d0');
      vignette(0.5);
    };
    cur.tick = (t, dt) => {
      if (t > CHARGE && t < FIRE) charge = Math.min(1, charge + dt / ((FIRE - CHARGE) / 1000));
      if (t >= FIRE) charge = Math.max(0, charge - dt * 2);
      if (t < RISE + 400 && Math.random() < dt * 30) P({ x: W / 2 + rnd(-40, 40), y: H * 0.95, vx: rnd(-30, 30), vy: -rnd(80, 200), g: 0, drag: 1, max: rnd(1, 2), size: rnd(1.5, 3), shape: 'dot', color: pick(cols), fadeIn: true });
      if (t > FORM && t < FIRE && Math.random() < dt * 20) P({ x: fxC + rnd(-FR, FR), y: fyC + rnd(-FR, FR), max: rnd(0.6, 1.2), size: rnd(1.2, 2.6), shape: 'star', color: '#fff3c0', fadeIn: true });
    };
    at(FORM, () => { ring('#ffe9a0', { w: 4, speed: 500, life: 1 }); });
    at(FIRE, () => { beam = 1; flash('rgba(255,236,170,0.5)', 300); });
    at(HIT, () => {
      beam = 0;
      flash('#ffffff', 1400);
      cur.shake = 40;
      burst(isReduced() ? 40 : 320, { colors: ['#ffffff', '#ffe08a', '#ffb830', '#fff6d8'], shape: ['dot', 'streak', 'star'], min: 300, max: 1500, life: 2.6, sMin: 2, sMax: 5 });
      for (let i = 0; i < (isReduced() ? 12 : 60); i++) P({ x: cx + rnd(-60, 60), y: cy + rnd(-60, 60), vx: rnd(-500, 500), vy: rnd(-500, 300), g: 60, drag: 0.96, max: rnd(3, 5), size: rnd(4, 8), shape: 'butterfly', color: pick(['#ffd24a', '#ffe9a0', '#fff6d8']) });
    });
    at(HIT + 200, () => realmReveal('GOLD BLOSSOM KNIGHT', cols, { flash: '#fff6d8', shake: 0 }));
  };

  // ---- Ice Rose Blade: you kneel, dying, propped on your sword in the snow. Frost climbs up your body until you are
  // ice – and you rise, a statue standing tall. The sword pulls itself out of the ground and comes to you: fight on for him.
  SHOWS.iceblade = function iceblade(o) {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const img = skinImage(o.skin);
    const FREEZE = 2400, FROZEN = 5600, RISE = 5800, STOOD = 7000, TAKE = 7600, COME = 8700, REVEAL = 9500;
    const s = Math.max(3, Math.round((H * 0.27) / 32));
    const gy = Math.round(H * 0.82), px = W * 0.44;
    const swX = px + 13 * s, swL = 27 * s;
    const flakes = Array.from({ length: isReduced() ? 70 : 240 }, () => ({ x: rnd(0, W), y: rnd(0, H), z: rnd(0.3, 1.3), ph: rnd(0, TAU) }));
    const tex = Array.from({ length: 6 }, () => blockTexture('snow'));
    cur.scene = (dt, t) => {
      const ice = ease(span(t, FREEZE, FROZEN));
      const rise = ease(span(t, RISE, STOOD));
      // a cold night, the moon brightening as he rises
      const sk = g.createLinearGradient(0, 0, 0, gy);
      sk.addColorStop(0, '#02040c'); sk.addColorStop(0.6, '#0c1a34'); sk.addColorStop(1, '#2a4a70');
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.fillStyle = sk; g.fillRect(-50, -50, W + 100, H + 100);
      const mx = W * 0.72, my = H * 0.2;
      glowAt(mx, my, 260 + rise * 200, 'rgba(160,210,255,0.55)', 0.7 + rise * 0.3);
      g.fillStyle = '#eaf4ff'; g.beginPath(); g.arc(mx, my, 34, 0, TAU); g.fill();
      // a moonbeam onto him once he stands
      if (rise > 0) {
        g.globalCompositeOperation = 'lighter';
        const bm = g.createLinearGradient(px, 0, px, gy);
        bm.addColorStop(0, `rgba(170,220,255,${0.0})`); bm.addColorStop(1, `rgba(170,220,255,${0.28 * rise})`);
        g.fillStyle = bm; g.beginPath(); g.moveTo(px - 30, 0); g.lineTo(px + 30, 0); g.lineTo(px + 120, gy); g.lineTo(px - 120, gy); g.fill();
        g.globalCompositeOperation = 'source-over';
      }
      drawBlocks(tex, gy, 16 * s, 0.35);
      // frost spreading over the ground from where he kneels
      glowAt(px, gy + 6, 60 + ice * W * 0.35, 'rgba(200,240,255,0.55)', ice);
      // the sword: planted in front of him, then pulled out, turning, flying at you
      const take = ease(span(t, TAKE, COME)), come = span(t, COME, REVEAL);
      let sX = swX, sY = gy + swL * 0.22 - take * swL * 0.5, sA = 0, sLen = swL;
      if (take > 0) { sX = lerp(swX, W / 2, take); sY = lerp(sY, H * 0.55, take * 0.6); sA = Math.sin(take * Math.PI) * 0.5; }
      if (come > 0) { sY = lerp(H * 0.55, H * 0.5, come); sLen = swL * (1 + Math.pow(come, 2.2) * 5); }
      const swordGlow = 'rgba(140,220,255,0.9)';
      const drawSword = () => sword(sX, sY + (come > 0 ? sLen * 0.5 : 0), sA, sLen, { blade: '#e8f8ff', edge: '#6aa8d8', guard: '#bfe8ff', grip: '#2a4a6a', glow: swordGlow, glowA: 0.3 + take * 0.6 });
      if (take <= 0) { g.save(); g.beginPath(); g.rect(0, 0, W, gy + 2); g.clip(); drawSword(); g.restore(); }
      // him: kneeling, leaning on the sword, breathing heavily – frozen – rising
      const breath = (1 - ice) * Math.sin(t * 0.004) * 0.05;
      const kneel = 1 - rise, lean = lerp(0.38 + breath, 0, rise);
      const pose = { face: 1, kneel, lean, arm: lerp(0.95, 0.05, rise), farArm: lerp(0.4, -0.05, rise), head: lerp(-0.35 + breath * 2, 0.15, rise), ice, tint: ['#0a1a30', 0.25 * (1 - ice)] };
      mcPlayer(img, px, gy, s, pose);
      // ice crystals along the frost line
      if (ice > 0 && ice < 1 && Math.random() < 0.6) {
        const ly = gy - ice * 34 * s + kneel * 7 * s;
        P({ x: px + rnd(-5, 5) * s, y: ly, vx: rnd(-40, 40), vy: rnd(-60, -10), g: 0, drag: 0.95, max: rnd(0.5, 1), size: rnd(1.2, 2.6), shape: 'star', color: pick(['#ffffff', '#bfe8ff']) });
      }
      if (take > 0) drawSword();
      // snow
      g.fillStyle = '#ffffff';
      for (const f of flakes) {
        f.y += (25 + 40 * f.z) * dt; f.x += Math.sin(t * 0.001 + f.ph) * 14 * dt;
        if (f.y > H + 4) { f.y = -4; f.x = rnd(0, W); }
        g.globalAlpha = 0.4 + 0.5 * f.z; g.fillRect(f.x, f.y, 1.2 * f.z + 0.6, 1.2 * f.z + 0.6);
      }
      g.globalAlpha = 1;
      captions([[500, 3000, 'He fought until his last breath…'], [3200, 5600, '…and even then, he would not fall.'], [TAKE, REVEAL, 'Now you fight for him.']], t, H * 0.12, CAP_FONT(), '#e8f6ff');
      vignette(0.6, '0,4,14');
    };
    cur.tick = (t, dt) => {
      if (Math.random() < dt * (isReduced() ? 1 : 3)) P({ x: rnd(0, W), y: -10, vx: rnd(-20, 20), vy: rnd(30, 60), g: 0, drag: 1, max: rnd(6, 9), size: rnd(3, 5), shape: 'petal', color: pick(['#bfe8ff', '#e8f8ff', '#7ad8ff']), ph: rnd(0, TAU), vr: rnd(-2, 2), fadeIn: true });
    };
    at(FROZEN, () => { flash('rgba(200,240,255,0.5)', 500); ring('#bfe8ff', { w: 4, speed: 600, life: 0.9 }); cur.shake = 6; });
    at(STOOD, () => { cur.shake = 10; ring('#ffffff', { w: 5, speed: 900, life: 0.7 }); });
    at(REVEAL, () => {
      realmReveal('ICE ROSE BLADE', cols, { flash: '#eaf8ff', shapes: ['star', 'dot', 'streak'] });
      for (let i = 0; i < (isReduced() ? 12 : 70); i++) { const a = rnd(0, TAU), sp = rnd(100, 600); P({ vx: Math.cos(a) * sp, vy: Math.sin(a) * sp, g: 60, drag: 0.95, max: rnd(2.5, 4), size: rnd(4, 8), shape: 'petal', color: pick(['#bfe8ff', '#ffffff', '#7ad8ff']), ph: rnd(0, TAU), vr: rnd(-6, 6) }); }
    });
  };

  // ---- Abyss: you open a black-red grimoire. Rune circles light up under and behind you, shadow chains rise, a giant
  // eye opens in the blood-red sky – then all of it is swallowed by the book, and it erupts in a pillar of black fire.
  SHOWS.abyss = function abyss(o) {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const img = skinImage(o.skin);
    const OPEN = 1400, CIRCLE = 2000, EYE = 3600, SUCK = 5400, DARK = 6300, ERUPT = 6700;
    const s = Math.max(3, Math.round((H * 0.25) / 32));
    const gy = Math.round(H * 0.8), px = W * 0.44;
    const RUNES = 'ᚠᚢᚦᚨᚱᚲᚷᚹᚺᚾᛁᛃᛇᛈᛉᛊᛏᛒᛖᛗᛚᛜᛞᛟ';
    const chains = Array.from({ length: 7 }, (_, i) => ({ a: (i / 7) * TAU, h: rnd(0.6, 1), ph: rnd(0, TAU) }));
    let pillar = 0;
    function runeRing(x, y, r, sy, rot, a, n, size) {
      g.save(); g.translate(x, y); g.scale(1, sy);
      g.globalCompositeOperation = 'lighter'; g.globalAlpha = a;
      g.strokeStyle = '#ff2a3a'; g.shadowColor = '#ff2a3a'; g.shadowBlur = 16; g.lineWidth = 2.5;
      g.beginPath(); g.arc(0, 0, r, 0, TAU); g.stroke(); g.beginPath(); g.arc(0, 0, r * 0.78, 0, TAU); g.stroke();
      // a star inside
      g.beginPath(); for (let i = 0; i <= 5; i++) { const an = rot + (i * 2 * TAU) / 5; i ? g.lineTo(Math.cos(an) * r * 0.76, Math.sin(an) * r * 0.76) : g.moveTo(Math.cos(an) * r * 0.76, Math.sin(an) * r * 0.76); } g.stroke();
      g.shadowBlur = 0;
      g.fillStyle = '#ff6a6a'; g.font = `700 ${size}px "Segoe UI Symbol", "Segoe UI", sans-serif`; g.textAlign = 'center'; g.textBaseline = 'middle';
      for (let i = 0; i < n; i++) { const an = -rot * 0.6 + (i / n) * TAU; g.save(); g.translate(Math.cos(an) * r * 0.89, Math.sin(an) * r * 0.89); g.rotate(an + Math.PI / 2); g.fillText(RUNES[i % RUNES.length], 0, 0); g.restore(); }
      g.restore(); g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
    }
    cur.scene = (dt, t) => {
      const lit = ease(span(t, OPEN, OPEN + 600)), circ = ease(span(t, CIRCLE, CIRCLE + 900)), suck = ease(span(t, SUCK, DARK)), dark = span(t, DARK - 150, DARK) * (1 - span(t, ERUPT, ERUPT + 100));
      const eye = ease(span(t, EYE, EYE + 700)) * (1 - suck);
      // black, turning blood red
      const sk = g.createLinearGradient(0, 0, 0, gy);
      sk.addColorStop(0, '#020004'); sk.addColorStop(1, `rgb(${Math.round(20 + 90 * circ * (1 - suck))},4,10)`);
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.fillStyle = sk; g.fillRect(-50, -50, W + 100, H + 100);
      // the eye in the sky
      if (eye > 0.01) {
        const ex = W / 2, ey = H * 0.24, ew = Math.min(W * 0.32, 420), eh = ew * 0.34 * eye;
        glowAt(ex, ey, ew * 1.2, 'rgba(255,30,50,0.45)', eye);
        g.save(); g.beginPath(); g.ellipse(ex, ey, ew, Math.max(1, eh), 0, 0, TAU); g.clip();
        const ig = g.createRadialGradient(ex, ey, 0, ex, ey, ew);
        ig.addColorStop(0, '#ffcf6a'); ig.addColorStop(0.3, '#ff4a2a'); ig.addColorStop(1, '#3a0008');
        g.fillStyle = ig; g.fillRect(ex - ew, ey - ew, ew * 2, ew * 2);
        const look = Math.sin(t * 0.0012) * ew * 0.12 + (px - ex) * 0.12;
        g.fillStyle = '#050002'; g.beginPath(); g.ellipse(ex + look, ey, ew * 0.07, ew * 0.3, 0, 0, TAU); g.fill();
        g.restore();
        g.strokeStyle = 'rgba(255,60,60,0.7)'; g.lineWidth = 2; g.beginPath(); g.ellipse(ex, ey, ew, Math.max(1, eh), 0, 0, TAU); g.stroke();
      }
      // ruins on the horizon
      g.fillStyle = '#0a0206';
      for (let i = 0; i < 9; i++) { const x = (i / 8) * W, h = 40 + ((i * 37) % 70); g.fillRect(x - 14, gy - h, 28, h); g.fillRect(x - 22, gy - h, 44, 8); }
      g.fillRect(0, gy, W, H - gy);
      // the circle on the ground and the big one behind
      if (circ > 0) {
        runeRing(px, gy + 4, Math.min(W * 0.3, 360) * circ * (1 - suck * 0.95), 0.22, t * 0.0008, circ * (1 - suck), 22, 18);
        runeRing(px, gy - 18 * s, Math.min(W, H) * 0.34 * circ * (1 - suck * 0.95), 1, -t * 0.0005, 0.85 * circ * (1 - suck), 26, 20);
      }
      // shadow chains rising around you
      if (circ > 0) {
        g.strokeStyle = '#000'; g.lineCap = 'round';
        for (const c of chains) {
          const h2 = c.h * H * 0.55 * ease(span(t, CIRCLE + 400, EYE + 600)) * (1 - suck);
          if (h2 < 2) continue;
          const bx = px + Math.cos(c.a + t * 0.0004) * Math.min(W * 0.25, 300), by = gy + Math.sin(c.a + t * 0.0004) * 30;
          g.lineWidth = 10; g.strokeStyle = 'rgba(0,0,0,0.9)';
          g.beginPath(); g.moveTo(bx, by);
          for (let k = 1; k <= 8; k++) g.lineTo(bx + Math.sin(t * 0.002 + c.ph + k) * 22 * (k / 8) + (px - bx) * (k / 8) * 0.5, by - h2 * (k / 8));
          g.stroke();
          g.lineWidth = 2; g.strokeStyle = 'rgba(255,40,60,0.55)'; g.stroke();
        }
      }
      // you, lit red from the book
      const pose = { face: 1, arm: 1.15, farArm: 0.9 * lit, head: 0.1 + eye * 0.35, tint: ['#2a0006', 0.35 - lit * 0.2] };
      mcPlayer(img, px, gy, s, pose);
      const [hx, hy] = handPos(px, gy, s, pose);
      // the grimoire: closed, then open with pages turning
      g.save(); g.translate(hx + 2 * s, hy - 2 * s); g.rotate(-0.15);
      const bw = 7 * s, bh = 9 * s;
      if (lit <= 0) {
        g.fillStyle = '#120408'; g.fillRect(-bw / 2, -bh / 2, bw, bh); g.fillStyle = '#b0101c'; g.fillRect(-bw / 2, -bh / 2, bw * 0.15, bh);
        g.strokeStyle = '#ff2a3a'; g.lineWidth = 1.5; g.strokeRect(-bw * 0.25, -bh * 0.25, bw * 0.5, bh * 0.5);
      } else {
        for (const d of [-1, 1]) { g.fillStyle = '#120408'; g.fillRect(d < 0 ? -bw : 0, -bh / 2, bw, bh); g.fillStyle = '#e8d8c0'; g.fillRect(d < 0 ? -bw + 2 : 0, -bh / 2 + 2, bw - 2, bh - 4); }
        // a page turning
        const pk = (t * 0.003) % 1;
        g.save(); g.scale(Math.cos(pk * Math.PI), 1); g.fillStyle = '#f4e8d0'; g.fillRect(0, -bh / 2 + 2, bw - 2, bh - 4); g.restore();
        g.fillStyle = '#b0101c'; g.font = `700 ${Math.round(bh * 0.3)}px "Segoe UI Symbol", sans-serif`; g.textAlign = 'center'; g.fillText(RUNES[(t / 300 | 0) % RUNES.length], -bw / 2, 4); g.fillText(RUNES[((t / 300 | 0) + 5) % RUNES.length], bw / 2, 4);
        glowAt(0, 0, 60 + lit * 70 + suck * 120, 'rgba(255,40,60,0.9)', lit);
      }
      g.restore();
      // the pillar of black fire
      if (pillar > 0) {
        pillar = Math.max(0, pillar - dt * 0.35);
        const pw = 40 + (1 - pillar) * W * 0.25;
        const pg = g.createLinearGradient(hx - pw, 0, hx + pw, 0);
        pg.addColorStop(0, 'rgba(255,20,40,0)'); pg.addColorStop(0.3, 'rgba(255,30,50,0.85)'); pg.addColorStop(0.5, 'rgba(10,0,4,0.95)'); pg.addColorStop(0.7, 'rgba(255,30,50,0.85)'); pg.addColorStop(1, 'rgba(255,20,40,0)');
        g.globalAlpha = pillar; g.fillStyle = pg; g.fillRect(hx - pw, -20, pw * 2, hy + 20); g.globalAlpha = 1;
      }
      if (dark > 0) { g.fillStyle = `rgba(0,0,0,${dark})`; g.fillRect(0, 0, W, H); }
      captions([[400, 2600, 'Read the forbidden page…'], [2900, 5300, '…and the abyss reads you back.']], t, H * 0.1, CAP_FONT(), '#ffd0d4');
      vignette(0.7, '20,0,4');
    };
    cur.tick = (t, dt) => {
      if (t < SUCK && Math.random() < dt * (isReduced() ? 4 : 18)) P({ x: rnd(0, W), y: H + 8, vx: rnd(-20, 20), vy: -rnd(40, 120), g: 0, drag: 1, max: rnd(3, 6), size: rnd(1.2, 2.6), shape: 'dot', color: pick(['#ff2a3a', '#ff7a3a', '#b0101c']), fadeIn: true });
      if (t > SUCK && t < DARK && Math.random() < 0.8) { const a = rnd(0, TAU), r = rnd(200, Math.max(W, H) * 0.6); P({ x: cx + Math.cos(a) * r, y: cy + Math.sin(a) * r, max: 1.2, size: rnd(1.5, 3), shape: 'dot', color: pick(['#ff2a3a', '#ffffff']), target: { x: px + 9 * s, y: gy - 16 * s }, wait: 0 }); }
    };
    at(OPEN, () => { flash('rgba(255,40,60,0.35)', 400); cur.shake = 4; });
    at(EYE, () => { cur.shake = 12; });
    at(ERUPT, () => {
      pillar = 1;
      realmReveal('ABYSS', cols, { flash: '#ff2a3a', flashMs: 1100, shake: 34, rays: ['#ff2a3a', '#2a0006', '#ff7a3a'], shapes: ['dot', 'streak', 'smoke'] });
    });
  };

  // ---- Tide Valkyrie: night sea, you on a rock. You raise your arm and the sea answers: a wave taller than the sky
  // rises behind you, wings of water grow from your back, you lift off – and the wave crashes over everything.
  SHOWS.tide = function tide(o) {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const img = skinImage(o.skin);
    const CALL = 1800, WAVE = 2400, WINGS = 4200, LIFT = 5000, CRASH = 6300, REVEAL = 6900;
    const s = Math.max(3, Math.round((H * 0.22) / 32));
    const sea = H * 0.72, px = W * 0.36;
    const stars = makeStars(isReduced() ? 60 : 200, sea);
    let wall = 0;
    cur.scene = (dt, t) => {
      const raise = ease(span(t, WAVE, WINGS + 600)), wings = ease(span(t, WINGS, LIFT + 300)), lift = ease(span(t, LIFT, CRASH));
      const crash = span(t, CRASH, REVEAL);
      const sk = g.createLinearGradient(0, 0, 0, sea);
      sk.addColorStop(0, '#01040c'); sk.addColorStop(1, '#0a2a4a');
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.fillStyle = sk; g.fillRect(-50, -50, W + 100, H + 100);
      drawStars(stars, t, 1 - raise * 0.5);
      const mx = W * 0.2, my = H * 0.18;
      glowAt(mx, my, 220, 'rgba(150,220,255,0.5)', 1);
      g.fillStyle = '#eaf8ff'; g.beginPath(); g.arc(mx, my, 30, 0, TAU); g.fill();
      // the great wave behind (rising from the right, curling over)
      if (raise > 0) {
        const top = lerp(sea, -H * 0.1, raise), lip = W * lerp(0.95, 0.55, raise);
        const wg = g.createLinearGradient(0, top, 0, sea);
        wg.addColorStop(0, '#5adcff'); wg.addColorStop(0.3, '#1a7ab8'); wg.addColorStop(1, '#06243e');
        g.fillStyle = wg; g.beginPath(); g.moveTo(W + 20, sea);
        g.lineTo(W + 20, top - 20);
        g.quadraticCurveTo(lip + W * 0.1, top - H * 0.12, lip, top + H * 0.08 + Math.sin(t * 0.004) * 8);
        g.quadraticCurveTo(lip + W * 0.06, top + H * 0.02, lip + W * 0.05, top + H * 0.2);
        g.lineTo(W * 0.5, sea); g.closePath(); g.fill();
        // foam on the lip
        g.fillStyle = 'rgba(230,250,255,0.85)';
        for (let i = 0; i < 26; i++) { const k = i / 26, fx = lerp(lip, W + 20, k), fy = top - 20 + Math.sin(k * 3 + t * 0.006) * 10 + (1 - k) * H * 0.05; g.beginPath(); g.arc(fx, fy, 4 + (i % 4) * 2, 0, TAU); g.fill(); }
      }
      // the sea: rolling layers
      for (let l = 0; l < 4; l++) {
        g.fillStyle = ['#0a3a5e', '#08304e', '#06263f', '#041c30'][l];
        g.beginPath(); g.moveTo(0, H);
        for (let x = 0; x <= W + 20; x += 16) g.lineTo(x, sea + l * 18 + Math.sin(x * 0.012 + t * 0.002 * (l + 1)) * (5 + l * 2) - raise * (l === 0 ? 20 : 0));
        g.lineTo(W, H); g.fill();
      }
      // the moon's path on the water
      g.globalCompositeOperation = 'lighter';
      for (let i = 0; i < 18; i++) { const w2 = 16 + i * 8; g.globalAlpha = 0.18 * (1 - i / 18); g.fillStyle = '#bfefff'; g.fillRect(mx - w2 / 2 + Math.sin(t * 0.003 + i) * 6, sea + 4 + i * 5, w2, 1.5); }
      g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
      // the rock
      g.fillStyle = '#10141c'; g.beginPath(); g.moveTo(px - 70, sea + 30); g.lineTo(px - 40, sea - 14); g.lineTo(px + 34, sea - 10); g.lineTo(px + 70, sea + 30); g.fill();
      // you, rising on wings of water
      const py = sea - 12 - lift * H * 0.22 + Math.sin(t * 0.003) * 4 * lift;
      const arm = lerp(0, 2.9, ease(span(t, CALL - 400, CALL + 300)));
      if (wings > 0) {
        g.save(); g.translate(px - 2 * s, py - 20 * s);
        g.globalCompositeOperation = 'lighter';
        for (const d of [-1, 1]) for (let i = 0; i < 9; i++) {
          const a = -Math.PI / 2 + d * (0.35 + i * 0.13) + Math.sin(t * 0.003) * 0.08 * d, L = (40 + i * 10) * s * 0.45 * wings;
          const ex = Math.cos(a) * L * (d < 0 ? 1.15 : 1), ey = Math.sin(a) * L * 0.75 + i * 3;
          const fg = g.createLinearGradient(0, 0, ex, ey);
          fg.addColorStop(0, 'rgba(90,220,255,0.1)'); fg.addColorStop(1, 'rgba(200,250,255,0.75)');
          g.strokeStyle = fg; g.lineWidth = 4 + (9 - i) * 0.6; g.lineCap = 'round';
          g.beginPath(); g.moveTo(0, 0); g.quadraticCurveTo(ex * 0.5, ey * 0.2 - 20, ex, ey); g.stroke();
        }
        g.restore(); g.globalCompositeOperation = 'source-over';
      }
      mcPlayer(img, px, py, s, { face: 1, arm, farArm: arm * 0.3, head: 0.2 + lift * 0.3, walk: lift * Math.sin(t * 0.004) * 0.15, tint: ['#021428', 0.3] });
      if (arm > 1) glowAt(...handPos(px, py, s, { arm }), 50 + raise * 60, 'rgba(120,230,255,0.9)', 0.8);
      // the crash: a wall of water sweeps over from the right
      if (crash > 0) {
        wall = ease(crash);
        const wx = lerp(W * 1.1, -W * 0.2, wall);
        g.fillStyle = 'rgba(10,80,140,0.92)'; g.beginPath(); g.moveTo(wx, -20);
        for (let y = -20; y <= H + 20; y += 20) g.lineTo(wx + Math.sin(y * 0.03 + t * 0.01) * 30, y);
        g.lineTo(W + 20, H + 20); g.lineTo(W + 20, -20); g.fill();
        g.fillStyle = 'rgba(230,250,255,0.9)'; for (let y = -20; y <= H + 20; y += 14) { g.beginPath(); g.arc(wx + Math.sin(y * 0.03 + t * 0.01) * 30, y, 6 + (y % 3) * 3, 0, TAU); g.fill(); }
      }
      captions([[400, 2600, 'The sea answers only one call…'], [2900, 5400, '…the call of its Valkyrie.']], t, H * 0.1, CAP_FONT(), '#dff8ff');
      vignette(0.55, '0,6,16');
    };
    cur.tick = (t, dt) => {
      if (t > WINGS && t < CRASH && Math.random() < dt * (isReduced() ? 6 : 30)) P({ x: px + rnd(-100, 100), y: sea + rnd(0, 30), vx: rnd(-20, 20), vy: -rnd(120, 260), g: 120, drag: 0.98, max: rnd(1, 2), size: rnd(1.5, 3), shape: 'dot', color: pick(['#bfefff', '#5adcff', '#ffffff']) });
      if (t > REVEAL && Math.random() < dt * 10) P({ x: rnd(0, W), y: H + 10, vx: rnd(-10, 10), vy: -rnd(60, 140), g: 0, drag: 1, max: rnd(3, 5), size: rnd(2, 5), shape: 'dot', color: 'rgba(200,245,255,0.8)', fadeIn: true });
    };
    at(CALL, () => { ring('#5adcff', { w: 4, speed: 600, life: 0.9 }); cur.shake = 5; });
    at(WAVE + 800, () => { cur.shake = 8; });
    at(CRASH + 500, () => { cur.shake = 30; });
    at(REVEAL, () => {
      realmReveal('TIDE VALKYRIE', cols, { flash: '#dff8ff', rays: ['#5adcff', '#ffffff', '#1a7ab8'] });
      for (let i = 0; i < (isReduced() ? 20 : 120); i++) { const a = rnd(-Math.PI, 0), sp = rnd(200, 900); P({ vx: Math.cos(a) * sp, vy: Math.sin(a) * sp, g: 900, drag: 0.99, max: rnd(1.2, 2.2), size: rnd(2, 5), shape: 'dot', color: pick(['#bfefff', '#5adcff', '#ffffff']) }); }
    });
  };

  // ---- Storm Crown: the wind rises over the grass, clouds gather, a tornado spins up around you and lifts you;
  // a crown of wind turns above your head – the storm folds into you and bursts out in one shockwave.
  SHOWS.gale = function gale(o) {
    const cols = cur.t.colors;
    root.classList.add('dusk');
    const img = skinImage(o.skin);
    const SPIN = 2000, LIFT = 3000, CROWN = 4000, FOLD = 5400, BURST = 6000;
    const s = Math.max(3, Math.round((H * 0.22) / 32));
    const gy = Math.round(H * 0.84), px = W / 2;
    const streaks = Array.from({ length: isReduced() ? 20 : 70 }, () => ({ x: rnd(-W, W), y: rnd(0, gy), v: rnd(500, 1100), l: rnd(40, 140) }));
    const orbit = Array.from({ length: isReduced() ? 60 : 220 }, () => ({ a: rnd(0, TAU), h: Math.random(), sp: rnd(2.5, 5), kind: Math.random() < 0.35 ? 'leaf' : 'line', c: pick(['#5aff8a', '#c8ffd8', '#ffffff', '#3aa860']) }));
    const grass = Array.from({ length: Math.ceil(W / 7) }, (_, i) => [i * 7 + rnd(-2, 2), rnd(10, 26), rnd(0, TAU)]);
    const tex = Array.from({ length: 6 }, () => blockTexture('grass'));
    let bolt2 = 0, boltX = 0;
    cur.scene = (dt, t) => {
      const wind = ease(span(t, 0, SPIN)), spin = ease(span(t, SPIN, LIFT)) * (1 - ease(span(t, FOLD, BURST))), lift = ease(span(t, LIFT, CROWN)) * (1 - ease(span(t, BURST, BURST + 600)) * 0.4);
      const crown = ease(span(t, CROWN, CROWN + 600)), storm = Math.max(wind * 0.6, spin);
      const sk = g.createLinearGradient(0, 0, 0, gy);
      sk.addColorStop(0, `rgb(${Math.round(lerp(90, 18, storm))},${Math.round(lerp(140, 30, storm))},${Math.round(lerp(170, 40, storm))})`); sk.addColorStop(1, `rgb(${Math.round(lerp(190, 50, storm))},${Math.round(lerp(220, 80, storm))},${Math.round(lerp(210, 70, storm))})`);
      g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.fillStyle = sk; g.fillRect(-50, -50, W + 100, H + 100);
      // clouds gathering, swirling over you
      for (let i = 0; i < 14; i++) {
        const a = i * 0.9 + t * 0.0002 * (1 + spin * 3), r = lerp(W * 0.6, W * 0.25, storm) + (i % 3) * 40;
        g.fillStyle = `rgba(${i % 2 ? '30,40,50' : '50,64,74'},${0.35 + storm * 0.4})`;
        g.beginPath(); g.ellipse(px + Math.cos(a) * r, H * 0.12 + Math.sin(a) * 40, 160, 46, 0, 0, TAU); g.fill();
      }
      if (bolt2 > 0) { bolt2 = Math.max(0, bolt2 - dt * 4); g.fillStyle = `rgba(230,255,240,${bolt2 * 0.35})`; g.fillRect(0, 0, W, H); bolt(boltX, 0, boltX + rnd(-60, 60), H * 0.35, '#e8fff0', 3, 40); }
      drawBlocks(tex, gy, 16 * s, 0.3 + storm * 0.3);
      // grass bending in the wind
      g.strokeStyle = '#3a8a40'; g.lineWidth = 2;
      for (const [x, h, ph] of grass) { const bend = (0.3 + 0.7 * storm) * (0.6 + 0.4 * Math.sin(t * 0.006 + ph)) * 14; g.beginPath(); g.moveTo(x, gy); g.quadraticCurveTo(x + bend * 0.3, gy - h * 0.6, x + bend, gy - h); g.stroke(); }
      // wind streaks across the screen
      g.globalCompositeOperation = 'lighter';
      for (const w of streaks) {
        w.x += w.v * dt * (0.3 + wind); if (w.x > W + 200) { w.x = -200; w.y = rnd(0, gy); }
        g.globalAlpha = 0.18 + 0.3 * wind; g.strokeStyle = '#e8fff0'; g.lineWidth = 1.4;
        g.beginPath(); g.moveTo(w.x, w.y); g.quadraticCurveTo(w.x + w.l * 0.5, w.y - 6, w.x + w.l, w.y); g.stroke();
      }
      g.globalAlpha = 1;
      // the tornado: particles circling, wider towards the top
      const py = gy - lift * H * 0.22 + Math.sin(t * 0.004) * 5 * lift;
      const back = [], front = [];
      for (const q of orbit) {
        q.a += q.sp * dt * (0.4 + spin * 1.6);
        const hh = q.h, r = (30 + hh * Math.min(W, H) * 0.32) * (0.3 + spin * 0.7) * (1 - span(t, FOLD, BURST) * 0.9);
        const x = px + Math.cos(q.a) * r, y = gy - hh * (gy - H * 0.08) + Math.sin(q.a) * r * 0.18;
        (Math.sin(q.a) < 0 ? back : front).push([q, x, y, r]);
      }
      const drawQ = ([q, x, y, r]) => {
        if (spin < 0.02) return;
        g.globalAlpha = Math.min(1, spin * 1.5) * 0.8;
        if (q.kind === 'leaf') { g.globalCompositeOperation = 'source-over'; g.fillStyle = q.c; g.save(); g.translate(x, y); g.rotate(q.a * 2); g.beginPath(); g.ellipse(0, 0, 5, 2.5, 0, 0, TAU); g.fill(); g.restore(); }
        else { g.globalCompositeOperation = 'lighter'; g.strokeStyle = q.c; g.lineWidth = 1.6; g.beginPath(); g.arc(px, y, Math.max(1, r), q.a - 0.35, q.a, false); g.stroke(); }
      };
      back.forEach(drawQ);
      g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
      const pose = { face: 1, arm: lerp(0, 1.7, lift), farArm: lerp(0, 1.5, lift), head: 0.25 + lift * 0.3, walk: lift * Math.sin(t * 0.005) * 0.2 };
      mcPlayer(img, px, py, s, pose);
      // the crown of wind above your head
      if (crown > 0) {
        const hy = py - 36 * s;
        g.globalCompositeOperation = 'lighter';
        for (let i = 0; i < 3; i++) {
          g.strokeStyle = `rgba(${i ? '200,255,220' : '90,255,138'},${0.8 * crown * (1 - span(t, BURST, BURST + 400))})`; g.lineWidth = 2.5 - i * 0.5;
          g.beginPath(); g.ellipse(px, hy - i * 6, (8 + i * 3) * s * crown, (2.4 + i) * s * crown, 0, t * 0.01 + i, t * 0.01 + i + 4.6); g.stroke();
        }
        for (let i = 0; i < 5; i++) { const a = t * 0.004 + (i / 5) * TAU; const x = px + Math.cos(a) * 9 * s * crown, y = hy - 8 - Math.abs(Math.sin(a)) * 3 * s; g.fillStyle = '#e8fff0'; g.beginPath(); g.moveTo(x, y - 10); g.lineTo(x - 4, y); g.lineTo(x + 4, y); g.fill(); }
        g.globalCompositeOperation = 'source-over';
      }
      front.forEach(drawQ);
      g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
      captions([[400, 2400, 'Listen… the wind is calling.'], [2700, 5200, 'Wear the crown of the storm.']], t, H * 0.1, CAP_FONT(), '#effff4');
      vignette(0.5, '0,10,6');
    };
    cur.tick = (t, dt) => {
      if (t < BURST && Math.random() < dt * (isReduced() ? 4 : 16)) P({ x: -20, y: rnd(H * 0.2, gy), vx: rnd(300, 700), vy: rnd(-60, 30), g: 40, drag: 0.995, max: rnd(2, 3), size: rnd(3, 5), shape: 'petal', color: pick(['#5aff8a', '#3aa860', '#c8ffd8']), ph: rnd(0, TAU), vr: rnd(-8, 8) });
    };
    for (const k of [2600, 3500, 4600]) at(k, () => { bolt2 = 1; boltX = rnd(W * 0.15, W * 0.85); cur.shake = 8; });
    at(BURST, () => {
      // the shockwave of wind
      for (let i = 0; i < (isReduced() ? 40 : 200); i++) { const a = rnd(0, TAU), sp = rnd(700, 1600); P({ x: px, y: gy - 30 * s, vx: Math.cos(a) * sp, vy: Math.sin(a) * sp * 0.6, g: 0, drag: 0.94, max: rnd(0.8, 1.4), size: rnd(1.5, 3), shape: 'streak', color: pick(['#e8fff0', '#5aff8a', '#ffffff']) }); }
      realmReveal('STORM CROWN', cols, { flash: '#effff4', shake: 26, rays: ['#5aff8a', '#ffffff', '#c8ffd8'] });
    });
  };

  function close() {
    if (!cur) return;
    const done = cur;
    cur = null;
    if (done.cleanup) done.cleanup();
    swallow(false);
    bless('after');
    if (window.sfx) window.sfx.stop();
    root.classList.remove('open');
    setTimeout(() => {
      if (cur) return; // a new show already started
      cancelAnimationFrame(raf);
      g.setTransform(1, 0, 0, 1, 0, 0); g.clearRect(0, 0, canvas.width, canvas.height);
      root.hidden = true;
    }, 380);
    if (done.onClose) done.onClose();
  }

  window.celebrate = function celebrate(o = {}) {
    if (!root) build();
    if (cur) { const prev = cur; cur = null; swallow(false); bless('after'); if (prev.cleanup) prev.cleanup(); if (prev.onClose) prev.onClose(); }
    cancelAnimationFrame(raf);
    const tier = TIERS[o.tier] ? o.tier : 'default';
    if (tier === 'shinigami') {
      // your own Minecraft name goes into the notebook
      const el = document.querySelector('#home-name');
      o.player = String(o.player || (el && el.textContent.trim()) || 'Steve').slice(0, 24);
      o.timing = shinTiming(o.player);
    }
    if (window.sfx) window.sfx.show(tier, o); // the sound track, timed to the same timeline
    root.hidden = false;
    root.className = `open t-${tier}`;
    root.style.setProperty('--c', o.accent || TIERS[tier].colors[0]);
    for (const k of ['item', 'rarity', 'title', 'sub', 'hint']) { els[k].className = `cel-${k}`; }
    els.item.innerHTML = '';
    if (o.item) els.item.append(o.item);
    els.rarity.textContent = o.rarity || '';
    els.rarity.className = `cel-rarity rarity ${o.rarity || ''}`;
    els.title.textContent = o.title || '';
    els.sub.textContent = o.sub || '';
    stage.style.translate = '';
    cur = { t: TIERS[tier], parts: [], rings: [], q: [], shake: 0, rays: null, hole: null, divine: null, scene: null, over: null, onClick: null,
      start: performance.now(), last: 0, time: 0, closable: false, onClose: o.onClose };
    size();
    const c = cur;
    ({ daily: () => SHOWS.daily(o), rare: () => SHOWS.basic(o, 1), epic: () => SHOWS.basic(o, 2), legendary: () => SHOWS.basic(o, 3),
       mythic: () => SHOWS.mythic(o), ultra: () => SHOWS.ultra(o), plus: () => SHOWS.plus(o), chosen: () => SHOWS.chosen(o),
       fallen: () => SHOWS.fallen(o), phoenix: () => SHOWS.phoenix(o), frost: () => SHOWS.frost(o), knight: () => SHOWS.knight(o),
       shinigami: () => SHOWS.shinigami(o), timecontrol: () => SHOWS.timecontrol(o), bakano: () => SHOWS.bakano(o),
       xmas: () => SHOWS.xmas(o), halloween: () => SHOWS.halloween(o), easter: () => SHOWS.easter(o), oktoberfest: () => SHOWS.oktoberfest(o), newyear: () => SHOWS.newyear(o),
       twilight: () => SHOWS.twilight(o), rapier: () => SHOWS.rapier(o), falcon: () => SHOWS.falcon(o), goldknight: () => SHOWS.goldknight(o),
       iceblade: () => SHOWS.iceblade(o), abyss: () => SHOWS.abyss(o), tide: () => SHOWS.tide(o), gale: () => SHOWS.gale(o),
       badge1: () => SHOWS.badge(o, 1), badge2: () => SHOWS.badge(o, 2), badge3: () => SHOWS.badge(o, 3), badge4: () => SHOWS.badge(o, 4), badge5: () => SHOWS.badge(o, 5),
       podium1: () => SHOWS.podium(o, 1), podium2: () => SHOWS.podium(o, 2), podium3: () => SHOWS.podium(o, 3),
       default: () => SHOWS.basic(o, 1) })[tier]();
    at(cur.t.closeAt, () => { c.closable = true; show(els.hint); });
    at(cur.t.ms, () => cur === c && close());
    raf = requestAnimationFrame(frame);
  };
})();
