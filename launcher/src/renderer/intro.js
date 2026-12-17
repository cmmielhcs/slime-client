// Slime Client start intros – three canvas animations drawn frame by frame from the time t (seconds):
//   core  – "Neon Core": HUD corners, the logo outline draws itself, a light sweep, slime fills it, the name glitches in
//   sweet – "Sweet Pop": bubbly letters pop in, the sticker girl jumps up behind them and winks
//   time  – "Time Stroke": a clock spins and collapses into a brush stroke that writes the name
// SlimeIntro.load(assets) once, then SlimeIntro.draw(id, ctx, t, width, height) per frame, SlimeIntro.sound(id, audioCtx, out, when, buffers).
(function () {
  const VW = 1280, VH = 720;
  const cl = (x, a = 0, b = 1) => Math.max(a, Math.min(b, x));
  const pr = (t, a, b) => cl((t - a) / (b - a));
  const lerp = (a, b, x) => a + (b - a) * x;
  const E = {
    outCubic: (x) => 1 - Math.pow(1 - x, 3),
    inCubic: (x) => x * x * x,
    inOutCubic: (x) => (x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2),
    outExpo: (x) => (x >= 1 ? 1 : 1 - Math.pow(2, -10 * x)),
    inExpo: (x) => (x <= 0 ? 0 : Math.pow(2, 10 * x - 10)),
    outBack: (x, s = 1.70158) => 1 + (s + 1) * Math.pow(x - 1, 3) + s * Math.pow(x - 1, 2),
    outQuint: (x) => 1 - Math.pow(1 - x, 5),
  };
  // damped spring 0 -> 1 with overshoot, u in seconds
  const spring = (u, k = 14, d = 6) => (u <= 0 ? 0 : 1 - Math.exp(-d * u) * Math.cos(k * u));
  const wob = (u, k = 14, d = 6) => (u <= 0 ? 0 : Math.exp(-d * u) * Math.sin(k * u));
  function rng(seed) {
    return function () {
      seed |= 0; seed = (seed + 0x6d2b79f5) | 0;
      let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
      t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }
  const mk = (w, h) => { const c = document.createElement('canvas'); c.width = w; c.height = h; return c; };

  // ---------------------------------------------------------------- shared pieces
  const A = { girl: null, girlWink: null, girlHalf: null, grain: [], layer: null };

  function rr(g, x, y, w, h, r) {
    g.beginPath(); g.moveTo(x + r, y); g.arcTo(x + w, y, x + w, y + h, r); g.arcTo(x + w, y + h, x, y + h, r);
    g.arcTo(x, y + h, x, y, r); g.arcTo(x, y, x + w, y, r); g.closePath();
  }
  // the Slime logo in 256-unit space, centred
  const L = { eyes: [[-78, -49, 53, 53], [27, -49, 53, 53]], hi: [[-55, -43, 20, 18], [50, -43, 20, 18]], mouth: [-23, 36, 47, 20] };
  function logoFace(g, dark, light) {
    g.fillStyle = dark;
    for (const e of L.eyes) g.fillRect(e[0], e[1], e[2], e[3]);
    g.fillRect(L.mouth[0], L.mouth[1], L.mouth[2], L.mouth[3]);
    if (light) { g.fillStyle = light; for (const h of L.hi) g.fillRect(h[0], h[1], h[2], h[3]); }
  }
  // fill: 0..1 how far the slime colour has risen from the bottom (wavy liquid surface), white: plain white body
  function drawLogo(g, x, y, size, o = {}) {
    const k = size / 256, t = o.t || 0, fill = o.fill == null ? 1 : o.fill;
    g.save(); g.translate(x, y); g.scale(k, k); g.rotate(o.rot || 0);
    if (o.alpha != null) g.globalAlpha *= o.alpha;
    // body: white base
    g.fillStyle = o.base || '#f4fff2'; rr(g, -118, -118, 236, 236, 40); g.fill();
    if (fill > 0) {
      g.save(); rr(g, -118, -118, 236, 236, 40); g.clip();
      const top = lerp(130, -140, fill);
      g.beginPath(); g.moveTo(-130, 140);
      for (let xx = -130; xx <= 130; xx += 8) g.lineTo(xx, top + Math.sin(xx * 0.045 + t * 9) * 9 * (1 - fill * 0.8) + Math.sin(xx * 0.09 - t * 6) * 4 * (1 - fill));
      g.lineTo(130, 140); g.closePath(); g.clip();
      g.fillStyle = '#1f6b2c'; rr(g, -118, -118, 236, 236, 40); g.fill();
      const gr = g.createLinearGradient(0, -100, 0, 100); gr.addColorStop(0, '#b4f9a6'); gr.addColorStop(1, '#46c653');
      g.fillStyle = gr; rr(g, -101, -101, 202, 202, 26); g.fill();
      // glossy shine
      g.globalAlpha *= 0.35; g.fillStyle = '#ffffff'; rr(g, -88, -92, 120, 26, 13); g.fill();
      g.restore();
    }
    logoFace(g, o.face || '#0f2f14', fill > 0.6 ? '#eaffe6' : null);
    g.restore();
  }
  // rounded-square outline (half 118, r 40) as length along the path from the top middle, clockwise
  const RR = (() => {
    const h = 118, r = 40, s = h - r, q = (Math.PI * r) / 2;
    const segs = [['l', 0, -h, s, -h], ['a', s, -s, -Math.PI / 2, 0], ['l', h, -s, h, s], ['a', s, s, 0, Math.PI / 2],
      ['l', s, h, -s, h], ['a', -s, s, Math.PI / 2, Math.PI], ['l', -h, s, -h, -s], ['a', -s, -s, Math.PI, Math.PI * 1.5], ['l', -s, -h, 0, -h]];
    const lens = segs.map((sg) => (sg[0] === 'l' ? Math.hypot(sg[3] - sg[1], sg[4] - sg[2]) : q));
    const total = lens.reduce((a, b) => a + b, 0);
    function at(d) {
      d = cl(d, 0, total);
      for (let i = 0; i < segs.length; i++) {
        const sg = segs[i];
        if (d <= lens[i] || i === segs.length - 1) {
          const f = cl(d / lens[i]);
          if (sg[0] === 'l') return [lerp(sg[1], sg[3], f), lerp(sg[2], sg[4], f)];
          const a = lerp(sg[3], sg[4], f); return [sg[1] + Math.cos(a) * r, sg[2] + Math.sin(a) * r];
        }
        d -= lens[i];
      }
      return [0, -h];
    }
    function path(g, upto) {
      g.beginPath(); const n = Math.max(2, Math.ceil(upto / 6)); const p0 = at(0); g.moveTo(p0[0], p0[1]);
      for (let i = 1; i <= n; i++) { const p = at((upto * i) / n); g.lineTo(p[0], p[1]); }
    }
    return { total, at, path };
  })();

  function glowDot(g, x, y, r, col, a = 1) {
    const gr = g.createRadialGradient(x, y, 0, x, y, r);
    gr.addColorStop(0, `rgba(255,255,255,${a})`); gr.addColorStop(0.25, col.replace('A', a * 0.8)); gr.addColorStop(1, col.replace('A', 0));
    g.fillStyle = gr; g.beginPath(); g.arc(x, y, r, 0, Math.PI * 2); g.fill();
  }
  function flare(g, x, y, s, a, rot = 0, col = '255,255,255') {
    if (a <= 0 || s <= 0) return;
    g.save(); g.translate(x, y); g.rotate(rot); g.globalAlpha *= a;
    const gr = g.createRadialGradient(0, 0, 0, 0, 0, s * 1.4); gr.addColorStop(0, `rgba(${col},0.9)`); gr.addColorStop(1, `rgba(${col},0)`);
    g.fillStyle = gr; g.beginPath(); g.arc(0, 0, s * 1.4, 0, Math.PI * 2); g.fill();
    g.fillStyle = '#fff';
    g.beginPath(); g.moveTo(0, -s * 2.2); g.quadraticCurveTo(0, 0, s * 2.2, 0); g.quadraticCurveTo(0, 0, 0, s * 2.2); g.quadraticCurveTo(0, 0, -s * 2.2, 0); g.quadraticCurveTo(0, 0, 0, -s * 2.2); g.fill();
    g.restore();
  }
  function heart(g, x, y, s, fill, stroke, lw) {
    g.save(); g.translate(x, y); g.scale(s / 20, s / 20);
    g.beginPath(); g.moveTo(0, 7); g.bezierCurveTo(-14, -2, -10, -16, 0, -8); g.bezierCurveTo(10, -16, 14, -2, 0, 7); g.closePath();
    if (stroke) { g.lineJoin = 'round'; g.lineWidth = lw * (20 / s); g.strokeStyle = stroke; g.stroke(); }
    g.fillStyle = fill; g.fill(); g.restore();
  }
  function grain(g, W, H, t, a) {
    const n = A.grain[Math.floor(t * 24) % A.grain.length];
    if (!n) return;
    g.save(); g.globalAlpha = a; g.globalCompositeOperation = 'overlay';
    const p = g.createPattern(n, 'repeat'); g.fillStyle = p; g.fillRect(0, 0, W, H); g.restore();
  }
  function vignette(g, W, H, a, col = '0,0,0') {
    const gr = g.createRadialGradient(W / 2, H / 2, Math.min(W, H) * 0.3, W / 2, H / 2, Math.max(W, H) * 0.75);
    gr.addColorStop(0, `rgba(${col},0)`); gr.addColorStop(1, `rgba(${col},${a})`); g.fillStyle = gr; g.fillRect(0, 0, W, H);
  }
  function layer(W, H) {
    if (!A.layer || A.layer.width !== W || A.layer.height !== H) A.layer = mk(W, H);
    const g = A.layer.getContext('2d'); g.setTransform(1, 0, 0, 1, 0, 0); g.clearRect(0, 0, W, H); return g;
  }
  // per-letter layout with fixed tracking
  function letters(g, text, font, track) {
    g.font = font; const out = []; let x = 0;
    for (const ch of text) { const w = g.measureText(ch).width; out.push({ ch, x, w }); x += w + track; }
    const total = x - track; for (const l of out) l.cx = l.x + l.w / 2 - total / 2;
    return { list: out, width: total };
  }

  // ================================================================ 1. NEON CORE
  const CORE = { dur: 4.6, name: 'Neon Core' };
  const coreParts = (() => {
    const r = rng(7), out = [];
    for (let i = 0; i < 34; i++) {
      const a = r() * Math.PI * 2, sp = 260 + r() * 620;
      out.push({ a, sp, s: 5 + r() * 11, spin: (r() - 0.5) * 14, c: ['#7cff6b', '#b4f9a6', '#46c653', '#eaffe6'][i % 4], life: 0.6 + r() * 0.6 });
    }
    return out;
  })();
  CORE.draw = function (g, t, W, H, s) {
    // background
    g.fillStyle = '#040605'; g.fillRect(0, 0, W, H);
    const ig = pr(t, 1.55, 2.4);
    const glowA = 0.05 + 0.22 * E.outCubic(ig) * (0.85 + 0.15 * Math.sin(t * 3));
    let gr = g.createRadialGradient(W / 2, H * 0.42, 0, W / 2, H * 0.42, Math.max(W, H) * 0.6);
    gr.addColorStop(0, `rgba(60,255,110,${glowA})`); gr.addColorStop(1, 'rgba(0,0,0,0)'); g.fillStyle = gr; g.fillRect(0, 0, W, H);
    // faint grid that only shows around the centre
    g.save(); g.globalAlpha = 0.06 * pr(t, 0.1, 0.8) * (1 - 0.6 * ig); g.strokeStyle = '#7cff6b'; g.lineWidth = 1;
    const step = 48 * s, ox = (W / 2) % step, oy = (H / 2 + t * 10 * s) % step;
    g.beginPath(); for (let x = ox; x < W; x += step) { g.moveTo(x, 0); g.lineTo(x, H); } for (let y = oy; y < H; y += step) { g.moveTo(0, y); g.lineTo(W, y); } g.stroke(); g.restore();

    g.save();
    // camera shake on ignition
    const sh = Math.max(0, 1 - (t - 1.55) / 0.35) * (t > 1.55 ? 1 : 0), rs = rng(Math.floor(t * 60));
    g.translate(W / 2 + (rs() - 0.5) * 14 * sh * s, H / 2 + (rs() - 0.5) * 14 * sh * s); g.scale(s, s);
    const push = 1 + 0.035 * E.outCubic(pr(t, 0, 4.6)); g.scale(push, push);
    // ---- HUD corners
    const bIn = E.outExpo(pr(t, 0.05, 0.6)), bOut = pr(t, 1.55, 1.75);
    if (bOut < 1) {
      const hw = lerp(420, 165, bIn) - 30 * E.inCubic(bOut), hh = lerp(300, 150, bIn) - 30 * E.inCubic(bOut), cy = -40, arm = 34;
      g.save(); g.globalAlpha = bIn * (1 - bOut) * (t > 1.15 && t < 1.55 ? 0.6 + 0.4 * (Math.sin(t * 90) > 0 ? 1 : 0) : 1);
      g.strokeStyle = '#eafff0'; g.lineWidth = 3; g.lineCap = 'square';
      for (const [sx, sy] of [[-1, -1], [1, -1], [1, 1], [-1, 1]]) {
        const x = sx * hw, y = cy + sy * hh; g.beginPath(); g.moveTo(x, y - sy * -arm); g.lineTo(x, y); g.lineTo(x - sx * arm, y); g.stroke();
      }
      // typed label
      const label = 'SLIME.SYS // CALIBRATING', n = Math.floor(pr(t, 0.2, 0.9) * label.length);
      g.font = '600 11px Consolas, monospace'; g.fillStyle = 'rgba(200,255,210,.75)'; g.textBaseline = 'top';
      g.fillText(label.slice(0, n) + (n < label.length && Math.floor(t * 8) % 2 ? '_' : ''), -hw + 10, cy - hh + 10);
      const pct = Math.floor(E.outCubic(pr(t, 0.3, 1.5)) * 100);
      g.textAlign = 'right'; g.fillText(String(pct).padStart(3, '0') + '%', hw - 10, cy + hh - 22); g.textAlign = 'left';
      g.restore();
    }
    // ---- logo
    const LY = lerp(-40, -84, E.outCubic(pr(t, 1.85, 2.45))) + Math.sin((t - 2.45) * 2.4) * 4 * pr(t, 2.45, 3.2);
    const punch = t < 1.55 ? 1 : 1 + 0.16 * wob(t - 1.55, 18, 7) - 0.1 * E.outCubic(pr(t, 1.85, 2.45));
    const size = 218 * punch;
    const tr = E.inOutCubic(pr(t, 0.35, 1.15)), trI = E.inOutCubic(pr(t, 0.75, 1.25));
    if (t < 1.75) {
      g.save(); g.translate(0, LY); g.scale(size / 256, size / 256);
      g.lineJoin = 'round'; g.lineCap = 'round';
      const half = RR.total / 2;
      // two strokes from the top middle meeting at the bottom
      for (const m of [1, -1]) {
        g.save(); g.scale(m, 1);
        g.strokeStyle = 'rgba(235,255,240,.95)'; g.lineWidth = 5; RR.path(g, half * tr); g.stroke();
        g.restore();
      }
      // face outlines
      g.strokeStyle = 'rgba(235,255,240,.95)'; g.lineWidth = 4;
      for (const e of [...L.eyes, L.mouth]) {
        const per = 2 * (e[2] + e[3]); g.setLineDash([per * trI, per + 1]); g.strokeRect(e[0], e[1], e[2], e[3]);
      }
      g.setLineDash([]);
      // comet heads
      if (tr > 0 && tr < 1) for (const m of [1, -1]) { const p = RR.at(half * tr); glowDot(g, p[0] * m, p[1], 34, 'rgba(150,255,170,A)'); }
      // light sweep across the outline
      const sw = pr(t, 1.15, 1.55);
      if (sw > 0 && sw < 1) {
        const x = lerp(-220, 220, E.inOutCubic(sw));
        const lg = g.createLinearGradient(x - 90, 0, x + 90, 0);
        lg.addColorStop(0, 'rgba(124,255,107,0)'); lg.addColorStop(0.5, 'rgba(124,255,107,1)'); lg.addColorStop(1, 'rgba(124,255,107,0)');
        g.strokeStyle = lg; g.lineWidth = 12; g.shadowColor = '#7cff6b'; g.shadowBlur = 30;
        RR.path(g, RR.total); g.closePath(); g.stroke();
        for (const e of [...L.eyes, L.mouth]) g.strokeRect(e[0], e[1], e[2], e[3]);
        g.shadowBlur = 0;
        // bright edge
        g.strokeStyle = 'rgba(255,255,255,.9)'; g.lineWidth = 2; g.save(); g.beginPath(); g.rect(x - 14, -140, 28, 280); g.clip(); RR.path(g, RR.total); g.closePath(); g.stroke(); g.restore();
      }
      g.restore();
      // crosshair
      const ch = pr(t, 0.45, 0.7) * (1 - pr(t, 1.2, 1.4));
      if (ch > 0) {
        g.save(); g.translate(0, LY); g.rotate(t * 1.6); g.globalAlpha = ch * 0.8; g.strokeStyle = '#ffffff'; g.lineWidth = 2;
        g.beginPath(); g.moveTo(-14, 0); g.lineTo(14, 0); g.moveTo(0, -14); g.lineTo(0, 14); g.stroke(); g.restore();
      }
    }
    if (t >= 1.55) {
      // flash -> white body -> slime rises inside
      const fill = E.inOutCubic(pr(t, 1.62, 2.35));
      g.save();
      g.shadowColor = 'rgba(124,255,107,.55)'; g.shadowBlur = 40 * (0.6 + 0.4 * Math.sin(t * 2.5));
      drawLogo(g, 0, LY, size, { fill, t, base: '#f4fff2' });
      g.restore();
      // white flash overlay on the logo
      const fl = 1 - pr(t, 1.55, 1.8);
      if (fl > 0) { g.save(); g.globalAlpha = fl; g.fillStyle = '#ffffff'; g.translate(0, LY); g.scale(size / 256, size / 256); rr(g, -118, -118, 236, 236, 40); g.fill(); g.restore(); }
      // shockwave rings
      for (const [d, mx] of [[0, 520], [0.08, 360]]) {
        const q = pr(t, 1.55 + d, 2.2 + d);
        if (q > 0 && q < 1) { g.save(); g.globalAlpha = (1 - q) * 0.7; g.strokeStyle = d ? '#7cff6b' : '#ffffff'; g.lineWidth = 6 * (1 - q) + 1;
          g.beginPath(); g.arc(0, LY, 90 + mx * E.outCubic(q), 0, Math.PI * 2); g.stroke(); g.restore(); }
      }
      // slime bits
      const u = t - 1.55;
      for (const p of coreParts) {
        if (u > p.life) continue;
        const x = Math.cos(p.a) * p.sp * u * (1 - u * 0.5), y = LY + Math.sin(p.a) * p.sp * u * (1 - u * 0.5) + 520 * u * u;
        g.save(); g.translate(x, y); g.rotate(p.spin * u); g.globalAlpha = 1 - u / p.life; g.fillStyle = p.c; g.fillRect(-p.s / 2, -p.s / 2, p.s, p.s); g.restore();
      }
    }
    // ---- the name
    const font = '800 66px Outfit', TY = 112;
    const lay = letters(g, 'SLIME CLIENT', font, 14);
    g.font = font; g.textAlign = 'center'; g.textBaseline = 'middle';
    lay.list.forEach((l, i) => {
      if (l.ch === ' ') return;
      const t0 = 1.98 + i * 0.055, q = pr(t, t0, t0 + 0.26);
      if (q <= 0) return;
      const rq = rng(Math.floor(t * 50) * 31 + i * 7);
      if (q < 1) {
        // shards flying in
        g.save(); g.strokeStyle = i % 3 ? '#ffffff' : '#7cff6b'; g.lineWidth = 2; g.globalAlpha = 1 - q;
        for (let k = 0; k < 3; k++) {
          const r2 = rng(i * 13 + k), a = r2() * Math.PI * 2, dist = (60 + r2() * 120) * (1 - E.outCubic(q)), len = 26 * (1 - q);
          const x = l.cx + Math.cos(a) * dist, y = TY + Math.sin(a) * dist;
          g.beginPath(); g.moveTo(x, y); g.lineTo(x + Math.cos(a) * len, y + Math.sin(a) * len); g.stroke();
        }
        g.restore();
        // sliced, rgb-split letter
        const amp = (1 - E.outCubic(q)) * 26;
        g.save(); g.globalCompositeOperation = 'lighter';
        g.globalAlpha = 0.7 * (1 - q); g.fillStyle = '#ff2d55'; g.fillText(l.ch, l.cx - amp * 0.4 - 3, TY);
        g.fillStyle = '#22e6ff'; g.fillText(l.ch, l.cx + amp * 0.4 + 3, TY); g.restore();
        for (let k = 0; k < 4; k++) {
          if (rq() < 0.25 * (1 - q)) continue;
          g.save(); g.beginPath(); g.rect(l.cx - 60, TY - 40 + k * 20, 120, 20); g.clip();
          g.fillStyle = '#ffffff'; g.fillText(l.ch, l.cx + (rq() - 0.5) * amp * 2, TY); g.restore();
        }
      } else {
        g.save(); g.shadowColor = 'rgba(124,255,107,.45)'; g.shadowBlur = 18; g.fillStyle = '#f4fff4'; g.fillText(l.ch, l.cx, TY); g.restore();
      }
    });
    // sheen over the finished name
    const sh2 = pr(t, 3.55, 4.15);
    if (sh2 > 0 && sh2 < 1) {
      g.save(); g.beginPath();
      const x = lerp(-lay.width / 2 - 120, lay.width / 2 + 120, E.inOutCubic(sh2));
      g.rect(x - 40, TY - 50, 80, 100); g.clip(); g.globalCompositeOperation = 'source-over';
      const lg = g.createLinearGradient(x - 40, 0, x + 40, 0); lg.addColorStop(0, 'rgba(124,255,107,0)'); lg.addColorStop(0.5, 'rgba(180,255,170,1)'); lg.addColorStop(1, 'rgba(124,255,107,0)');
      g.fillStyle = lg; lay.list.forEach((l) => l.ch !== ' ' && g.fillText(l.ch, l.cx, TY)); g.restore();
    }
    // ---- tagline with a travelling spark
    const tq = pr(t, 2.85, 3.5);
    if (tq > 0) {
      const tl = letters(g, 'PLAY DIFFERENT', '600 15px Inter', 9), y = 168;
      const x = lerp(-tl.width / 2 - 10, tl.width / 2 + 10, E.inOutCubic(tq));
      g.save(); g.beginPath(); g.rect(-tl.width / 2 - 20, y - 15, x + tl.width / 2 + 20, 30); g.clip();
      g.font = '600 15px Inter'; g.fillStyle = 'rgba(220,255,225,.62)'; tl.list.forEach((l) => g.fillText(l.ch, l.cx, y)); g.restore();
      // thin lines either side
      const ln = E.outCubic(pr(t, 3.2, 3.8)) * 70;
      g.save(); g.strokeStyle = 'rgba(124,255,107,.5)'; g.lineWidth = 1.5; g.beginPath();
      g.moveTo(-tl.width / 2 - 18, y); g.lineTo(-tl.width / 2 - 18 - ln, y); g.moveTo(tl.width / 2 + 18, y); g.lineTo(tl.width / 2 + 18 + ln, y); g.stroke(); g.restore();
      if (tq < 1) flare(g, x, y, 7, Math.sin(tq * Math.PI), t * 3, '160,255,170');
    }
    g.restore();
    vignette(g, W, H, 0.75);
    grain(g, W, H, t, 0.09);
    // fade in from black
    const fi = 1 - pr(t, 0, 0.25); if (fi > 0) { g.fillStyle = `rgba(0,0,0,${fi})`; g.fillRect(0, 0, W, H); }
  };
  CORE.sound = function (S) {
    S.noise(0.0, 1.1, { from: 300, to: 2600, gain: 0.12, q: 0.8 });
    S.play('game_tick', 0.42, { gain: 0.35, rate: 1.3 });
    S.play('game_tick', 0.5, { gain: 0.25, rate: 1.6 });
    S.play('fx_riser', 0.35, { gain: 0.32, rate: 1.15, dur: 1.25 });
    S.play('hit_slash', 1.15, { gain: 0.45, rate: 1.2 });
    S.play('hit_bass', 1.55, { gain: 0.55 });
    S.play('game_boom', 1.55, { gain: 0.25, rate: 1.1 });
    S.sub(1.55, 0.9, 0.38);
    S.play('game_splash', 1.66, { gain: 0.22, rate: 1.3 });
    for (let i = 0; i < 11; i++) S.play('game_tick', 1.98 + i * 0.055 + (i > 4 ? 0.055 : 0), { gain: 0.16, rate: 1.5 + (i % 3) * 0.18 });
    S.play('fx_sparkle', 2.85, { gain: 0.45, rate: 1.1 });
    S.play('ui_chime', 3.55, { gain: 0.22, rate: 1.2 });
  };

  // ================================================================ 2. SWEET POP
  const SWEET = { dur: 5.4, name: 'Sweet Pop' };
  const sweetBits = (() => {
    const r = rng(42), hearts = [], stars = [], burst = [];
    for (let i = 0; i < 16; i++) hearts.push({ x: r() * VW - VW / 2, t0: 1.9 + r() * 3.2, sp: 55 + r() * 70, s: 10 + r() * 14, ph: r() * 6, c: r() < 0.5 ? '#ffffff' : '#ff6fae' });
    for (let i = 0; i < 18; i++) stars.push({ x: r() * VW - VW / 2, y: r() * VH - VH / 2, s: 3 + r() * 6, ph: r() * 6, f: 1.5 + r() * 2 });
    for (let i = 0; i < 14; i++) burst.push({ a: -Math.PI / 2 + (r() - 0.5) * 2.6, sp: 300 + r() * 380, s: 9 + r() * 10, kind: i % 3, rot: r() * 6 });
    return { hearts, stars, burst };
  })();
  function bow(g, x, y, s, rot) {
    g.save(); g.translate(x, y); g.rotate(rot); g.scale(s / 40, s / 40);
    g.lineJoin = 'round'; g.lineWidth = 7; g.strokeStyle = '#ffffff';
    const shape = () => {
      g.beginPath(); g.moveTo(0, 0); g.bezierCurveTo(-18, -22, -40, -14, -34, 4); g.bezierCurveTo(-30, 16, -12, 10, 0, 0);
      g.bezierCurveTo(12, 10, 30, 16, 34, 4); g.bezierCurveTo(40, -14, 18, -22, 0, 0); g.closePath();
      g.moveTo(-4, 2); g.lineTo(-14, 26); g.lineTo(-6, 22); g.lineTo(-2, 30); g.lineTo(2, 4);
      g.moveTo(4, 2); g.lineTo(14, 26); g.lineTo(6, 22); g.lineTo(2, 30); g.lineTo(-2, 4);
    };
    shape(); g.stroke(); g.fillStyle = '#e0283f'; g.fill();
    g.fillStyle = 'rgba(255,255,255,.35)'; g.beginPath(); g.ellipse(-20, -6, 8, 4, -0.4, 0, Math.PI * 2); g.ellipse(20, -6, 8, 4, 0.4, 0, Math.PI * 2); g.fill();
    g.fillStyle = '#b81830'; g.beginPath(); g.arc(0, 1, 6, 0, Math.PI * 2); g.fill();
    g.restore();
  }
  SWEET.draw = function (g, t, W, H, s) {
    // pink room with a soft light in the middle and drifting polka dots
    let gr = g.createRadialGradient(W / 2, H * 0.45, 0, W / 2, H * 0.45, Math.max(W, H) * 0.7);
    gr.addColorStop(0, '#ffe3f2'); gr.addColorStop(0.55, '#ffb5da'); gr.addColorStop(1, '#f48cc0');
    g.fillStyle = gr; g.fillRect(0, 0, W, H);
    g.save(); g.fillStyle = 'rgba(255,255,255,.22)';
    const st = 54 * s, off = (t * 14 * s) % st;
    for (let y = -st; y < H + st; y += st) for (let x = -st, row = Math.round(y / st); x < W + st; x += st) {
      g.beginPath(); g.arc(x + off + (row % 2) * st / 2, y + off * 0.6, 3.2 * s, 0, Math.PI * 2); g.fill();
    }
    g.restore();

    g.save(); g.translate(W / 2, H / 2); g.scale(s, s);
    // twinkles
    for (const p of sweetBits.stars) { const a = Math.max(0, Math.sin(t * p.f + p.ph)) * pr(t, 0.2, 1); flare(g, p.x, p.y, p.s, a * 0.8, 0.3); }
    // rising hearts
    for (const h of sweetBits.hearts) {
      const u = t - h.t0; if (u < 0) continue; const y = 400 - u * h.sp; if (y < -420) continue;
      g.save(); g.globalAlpha = Math.min(1, u * 3) * 0.75; heart(g, h.x + Math.sin(u * 2 + h.ph) * 16, y, h.s, h.c, null); g.restore();
    }
    // text group moves down when the sticker appears
    const mv = pr(t, 1.42, 1.95), mvE = E.outBack(mv, 1.4);
    const TY = lerp(0, 205, mvE), TS = lerp(1, 0.84, E.outCubic(mv));
    // ---- sticker girl (behind the text)
    const st0 = 1.58, u = t - st0;
    if (u > 0 && A.girl) {
      const sc = spring(u, 13, 5.2), rise = (1 - E.outBack(pr(u, 0, 0.55), 2)) * 130;
      const bob = t > 2.1 ? Math.sin((t - 2.1) * 3.2) * 4 * pr(t, 2.1, 2.6) : 0;
      const rot = -0.035 - 0.14 * wob(u, 9, 4) + (t > 2.1 ? Math.sin((t - 2.1) * 2.1) * 0.012 : 0);
      // white pop ring behind
      const rq = pr(u, 0, 0.6);
      if (rq > 0 && rq < 1) { g.save(); g.globalAlpha = (1 - rq) * 0.85; g.strokeStyle = '#ffffff'; g.lineWidth = 14 * (1 - rq) + 2;
        g.beginPath(); g.arc(0, -60, 80 + 300 * E.outCubic(rq), 0, Math.PI * 2); g.stroke(); g.restore(); }
      // burst confetti
      for (const b of sweetBits.burst) {
        const v = u; if (v > 1.1) continue;
        const x = Math.cos(b.a) * b.sp * v * (1 - v * 0.45), y = -60 + Math.sin(b.a) * b.sp * v * (1 - v * 0.45) + 380 * v * v;
        g.save(); g.globalAlpha = 1 - v / 1.1; g.translate(x, y); g.rotate(b.rot + v * 6);
        if (b.kind === 0) heart(g, 0, 0, b.s, '#ff4f9a', '#fff', 3); else if (b.kind === 1) flare(g, 0, 0, b.s * 0.45, 1); else { g.fillStyle = '#fff'; g.beginPath(); g.arc(0, 0, b.s * 0.35, 0, Math.PI * 2); g.fill(); }
        g.restore();
      }
      const img = (t > 2.47 && t < 2.5) || (t > 2.8 && t < 2.84) ? A.girlHalf : t >= 2.5 && t <= 2.8 ? A.girlWink : A.girl;
      const h = 452, w = (img.width / img.height) * h;
      g.save(); g.translate(0, 228 + rise + bob); g.rotate(rot); g.scale(sc, sc);
      g.drawImage(img, -w / 2, -h, w, h);
      g.restore();
      // sparkle next to the winking eye (eye at about 47% across, 29% down the sticker)
      const wk = pr(t, 2.5, 3.3);
      if (wk > 0 && wk < 1) {
        const ex = -w * 0.5 + w * 0.335 - 46, ey = 228 + bob - h + h * 0.3 - 30;
        flare(g, ex, ey, 13 * E.outBack(pr(t, 2.5, 2.7), 3), 1 - E.inCubic(wk), wk * 2.5);
        heart(g, ex - 22 - wk * 20, ey - 30 - wk * 60, 16 * E.outBack(pr(t, 2.55, 2.75), 3), '#ff3d6e', '#fff', 3);
      }
    }
    // ---- the name
    g.save(); g.translate(0, TY); g.scale(TS, TS);
    const font = '700 112px Fredoka', lay = letters(g, 'Slıme Clıent', font, 13);
    g.font = font; g.textAlign = 'center'; g.textBaseline = 'middle'; g.lineJoin = 'round';
    lay.list.forEach((l, i) => {
      if (l.ch === ' ') return;
      const t0 = 0.12 + i * 0.085, v = t - t0; if (v <= 0) return;
      const sc = spring(v, 15, 6.5), sq = 0.22 * wob(v, 15, 6.5);
      const rot = (i % 2 ? 1 : -1) * 0.38 * Math.exp(-5 * v) * Math.cos(11 * v);
      const wave = t > 2.2 ? Math.sin(t * 4.2 - i * 0.55) * 4 * pr(t, 2.2, 2.8) : 0;
      g.save(); g.translate(l.cx, wave - 34 * Math.exp(-9 * v)); g.rotate(rot); g.scale(sc * (1 + sq), sc * (1 - sq));
      // shadow, deep outline, white outline, candy fill, gloss
      g.fillStyle = 'rgba(190,30,105,.22)'; g.strokeStyle = 'rgba(190,30,105,.22)'; g.lineWidth = 24; g.strokeText(l.ch, 0, 9); g.fillText(l.ch, 0, 9);
      g.strokeStyle = '#ff6fae'; g.lineWidth = 24; g.strokeText(l.ch, 0, 0);
      g.strokeStyle = '#ffffff'; g.lineWidth = 14; g.strokeText(l.ch, 0, 0);
      const fg = g.createLinearGradient(0, -48, 0, 46); fg.addColorStop(0, '#ffd2ea'); fg.addColorStop(0.42, '#ff8cc6'); fg.addColorStop(1, '#ff3f92');
      g.fillStyle = fg; g.fillText(l.ch, 0, 0);
      g.fillStyle = 'rgba(255,255,255,.85)'; g.beginPath(); g.ellipse(-l.w * 0.2, -30, 7, 3.6, -0.6, 0, Math.PI * 2); g.fill();
      // heart for the i dots, bow on the S
      if (l.ch === 'ı') { const hp = spring(v - 0.12, 15, 6); if (hp > 0) heart(g, 0, -62, 30 * hp, '#ff3d6e', '#ffffff', 6); }
      g.restore();
      // doodle strokes around every other letter as it lands
      if (i % 3 === 0) {
        const d = pr(v, 0.02, 0.4);
        if (d > 0 && d < 1) {
          g.save(); g.strokeStyle = '#ffffff'; g.lineCap = 'round'; g.lineWidth = 6; g.globalAlpha = 1 - d * d;
          for (let k = -1; k <= 1; k++) {
            const a = -Math.PI / 2 + k * 0.6 + (i % 2 ? 0.2 : -0.2), r0 = 62 + 26 * E.outCubic(d), r1 = r0 + 22 * Math.sin(Math.PI * d);
            g.beginPath(); g.moveTo(l.cx + Math.cos(a) * r0, Math.sin(a) * r0 - 4); g.lineTo(l.cx + Math.cos(a) * r1, Math.sin(a) * r1 - 4); g.stroke();
          }
          g.restore();
        }
      }
    });
    const b0 = lay.list[0], bp = spring(t - 1.05, 14, 6);
    if (bp > 0) bow(g, b0.cx - 26, -48, 46 * bp, -0.35 + 0.2 * wob(t - 1.05, 14, 5));
    g.restore();
    g.restore();
    vignette(g, W, H, 0.22, '200,40,120');
    // starts with a white flash fading out
    const fi = 1 - pr(t, 0, 0.3); if (fi > 0) { g.fillStyle = `rgba(255,240,248,${fi})`; g.fillRect(0, 0, W, H); }
  };
  SWEET.sound = function (S) {
    S.play('fx_sparkle', 0.02, { gain: 0.3, rate: 1.2 });
    const chars = 'Slıme Clıent'; let k = 0;
    for (let i = 0; i < chars.length; i++) { if (chars[i] === ' ') continue; S.play('emote_pop', 0.12 + i * 0.085, { gain: 0.42, rate: 0.95 + k * 0.07 }); k++; }
    S.play('hit_pop', 1.05, { gain: 0.35, rate: 1.4 });
    S.play('emote_whoosh', 1.4, { gain: 0.28, rate: 1.3 });
    S.play('emote_thwip', 1.58, { gain: 0.55, rate: 1.05 });
    S.play('hit_pop', 1.6, { gain: 0.5, rate: 0.9 });
    S.play('fx_harp', 1.62, { gain: 0.25, rate: 1.1 });
    S.play('fx_sparkle', 2.5, { gain: 0.6, rate: 1.35 });
    S.play('ui_chime', 2.52, { gain: 0.3, rate: 1.5 });
    S.play('emote_pop', 2.58, { gain: 0.3, rate: 1.8 });
  };

  // ================================================================ 3. TIME STROKE
  const TIME = { dur: 5.0, name: 'Time Stroke' };
  const V = '139,92,255';
  const handAngle = (t) => { // minute hand: spins up, 3 turns, eases out
    const q = pr(t, 0.55, 1.95); return -Math.PI / 2 + E.inOutCubic(q) * Math.PI * 2 * 3;
  };
  const curve = (u) => { // the brush stroke path
    const p0 = [-420, 170], p1 = [-180, 330], p2 = [260, 300], p3 = [330, -140];
    const m = 1 - u; return [m * m * m * p0[0] + 3 * m * m * u * p1[0] + 3 * m * u * u * p2[0] + u * u * u * p3[0], m * m * m * p0[1] + 3 * m * m * u * p1[1] + 3 * m * u * u * p2[1] + u * u * u * p3[1]];
  };
  TIME.draw = function (g, t, W, H, s) {
    g.fillStyle = '#07060d'; g.fillRect(0, 0, W, H);
    let gr = g.createRadialGradient(W / 2, H / 2, 0, W / 2, H / 2, Math.max(W, H) * 0.6);
    const pulse = 0.18 + 0.1 * pr(t, 3.3, 4) + 0.04 * Math.sin(t * 2);
    gr.addColorStop(0, `rgba(70,40,150,${pulse})`); gr.addColorStop(1, 'rgba(0,0,0,0)'); g.fillStyle = gr; g.fillRect(0, 0, W, H);
    g.save(); g.translate(W / 2, H / 2); g.scale(s, s);
    // ---- clock
    const R = 122, ci = E.outBack(pr(t, 0.08, 0.55), 2.2), co = pr(t, 1.95, 2.3), coE = E.inCubic(co);
    if (co < 1 && t > 0.08) {
      g.save(); g.rotate(coE * Math.PI * 0.9 + Math.sin(t * 1.3) * 0.02); g.scale(1 - coE, 1 - coE);
      g.globalAlpha = 1 - co * 0.3;
      g.shadowColor = `rgba(${V},.9)`; g.shadowBlur = 22;
      g.strokeStyle = `rgba(${V},1)`; g.lineWidth = 4; g.beginPath(); g.arc(0, 0, R * ci, 0, Math.PI * 2); g.stroke();
      g.shadowBlur = 0; g.strokeStyle = `rgba(${V},.28)`; g.lineWidth = 1.5; g.beginPath(); g.arc(0, 0, (R - 16) * ci, 0, Math.PI * 2); g.stroke();
      for (let k = 0; k < 12; k++) {
        const q = E.outBack(pr(t, 0.28 + k * 0.035, 0.5 + k * 0.035), 2.5); if (q <= 0) continue;
        const a = (k / 12) * Math.PI * 2 - Math.PI / 2, big = k % 3 === 0, r1 = R - 12, r0 = r1 - (big ? 22 : 12) * q;
        g.strokeStyle = big ? '#ffffff' : `rgba(${V},.95)`; g.lineWidth = big ? 4 : 3; g.lineCap = 'round';
        g.beginPath(); g.moveTo(Math.cos(a) * r0, Math.sin(a) * r0); g.lineTo(Math.cos(a) * r1, Math.sin(a) * r1); g.stroke();
      }
      const hv = pr(t, 0.4, 0.65);
      if (hv > 0) {
        const am = handAngle(t), ah = -Math.PI / 2 + (am + Math.PI / 2) / 12 + 0.9;
        // motion blur ghosts
        for (let k = 6; k >= 0; k--) {
          const ag = handAngle(t - k * 0.012); g.globalAlpha = (k ? 0.12 : 1) * hv * (1 - co * 0.3);
          g.strokeStyle = '#ffffff'; g.lineWidth = 4; g.beginPath(); g.moveTo(0, 0); g.lineTo(Math.cos(ag) * 88 * hv, Math.sin(ag) * 88 * hv); g.stroke();
        }
        g.globalAlpha = hv; g.lineWidth = 6; g.strokeStyle = `rgba(${V},1)`;
        g.beginPath(); g.moveTo(0, 0); g.lineTo(Math.cos(ah) * 54 * hv, Math.sin(ah) * 54 * hv); g.stroke();
        g.fillStyle = '#ffffff'; g.beginPath(); g.arc(0, 0, 6, 0, Math.PI * 2); g.fill();
      }
      g.restore();
    }
    // implosion flash
    const fq = pr(t, 2.22, 2.5);
    if (fq > 0 && fq < 1) { glowDot(g, 0, 0, 140 * Math.sin(fq * Math.PI), `rgba(${V},A)`, 1 - fq); flare(g, 0, 0, 16 * Math.sin(fq * Math.PI), 1, fq * 2); }
    // ---- brush stroke comet
    const cq = pr(t, 2.32, 2.92), cE = E.inOutCubic(cq), fade = 1 - pr(t, 2.9, 3.25);
    const word = { y: -6 }, font = '800 150px Outfit', lay = letters(g, 'Slıme', font, 4);
    // where the font itself puts the dot of an i (measured once from the real glyphs)
    const D = A.idot || { dx: 0, dy: -62, rx: 15, ry: 15 };
    const iL = lay.list[2], dotHome = [iL.cx + D.dx, word.y + D.dy];
    if (cq > 0 && fade > 0) {
      // drawn opaque on a layer, then faded as a whole (no beads where segments overlap)
      const lg = layer(W, H); lg.setTransform(g.getTransform());
      const n = 60, tail = 0.42;
      for (let k = n; k >= 1; k--) {
        const u0 = Math.max(0, cE - (tail * k) / n), u1 = Math.max(0, cE - (tail * (k - 1)) / n);
        if (u1 <= 0) continue;
        const a = curve(u0), b = curve(u1), f = 1 - k / n;
        lg.strokeStyle = f > 0.72 ? '#ffffff' : `rgb(${Math.round(20 + 119 * f * 1.35)},${Math.round(12 + 80 * f * 1.35)},${Math.round(40 + 215 * f * 1.35)})`;
        lg.lineWidth = 3 + 20 * f; lg.lineCap = 'round'; lg.beginPath(); lg.moveTo(a[0], a[1]); lg.lineTo(b[0], b[1]); lg.stroke();
      }
      g.save(); g.setTransform(1, 0, 0, 1, 0, 0); g.globalAlpha = fade; g.globalCompositeOperation = 'lighter'; g.drawImage(A.layer, 0, 0); g.restore();
    }
    // the glowing blob: comet head that waits above the word, then drops in as the i dot
    let bx, by, sx = 1, sy = 1;
    if (t > 2.32) {
      const head = curve(cE), wait = [dotHome[0] + 40, dotHome[1] - 120];
      if (t < 2.92) { bx = head[0]; by = head[1]; }
      // hovering drift fades out before the drop, so the fall starts exactly where the blob is
      const drift = (x) => [Math.sin(x * 7) * 6 * (1 - pr(x, 3.2, 3.42)), Math.cos(x * 5) * 8 * (1 - pr(x, 3.2, 3.42))];
      if (t < 2.92) { bx = head[0]; by = head[1]; }
      else if (t < 3.42) { const q = E.inOutCubic(pr(t, 2.92, 3.2)), d = drift(t); bx = lerp(head[0], wait[0], q) + d[0]; by = lerp(head[1], wait[1], q) + d[1]; }
      else {
        const q = pr(t, 3.42, 3.62); // fall, stretched, then a squash that settles to the exact dot
        bx = lerp(wait[0], dotHome[0], E.outCubic(q)); by = lerp(wait[1], dotHome[1], E.inCubic(q));
        if (q < 1) { sx = lerp(1, 0.8, q); sy = lerp(1, 1.3, q); } else { const v = t - 3.62, w = 0.4 * wob(v + 0.04, 20, 8); sx = 1 + w; sy = 1 - w; by += D.ry * (1 - sy); }
      }
      g.save(); g.translate(bx, by); g.scale(sx, sy);
      const landed = pr(t, 3.62, 3.9);
      if (t < 3.9) glowDot(g, 0, 0, 46, `rgba(${V},A)`, 0.9 * (1 - landed));
      // same colour and glow as the letters once it has landed
      g.fillStyle = landed > 0 ? '#f4f1ff' : '#ffffff'; g.shadowColor = `rgba(${V},.5)`; g.shadowBlur = 24 * landed;
      g.beginPath(); g.ellipse(0, 0, lerp(15, D.rx, landed > 0 ? 1 : pr(t, 3.42, 3.62)), lerp(15, D.ry, landed > 0 ? 1 : pr(t, 3.42, 3.62)), 0, 0, Math.PI * 2); g.fill();
      g.restore();
    }
    // ---- the word, brushed in letter by letter
    g.font = font; g.textAlign = 'center'; g.textBaseline = 'middle';
    const sGrad = pr(t, 3.7, 4.15);
    lay.list.forEach((l, i) => {
      const t0 = 2.62 + i * 0.13, q = pr(t, t0, t0 + 0.3); if (q <= 0) return;
      const sc = 1 + 0.22 * (1 - E.outBack(q, 2.4)), kick = i === 0 ? -0.35 * wob(t - 3.7, 16, 6) : 0;
      g.save(); g.translate(l.cx, word.y); g.scale(sc, sc); g.transform(1, 0, kick, 1, 0, 0);
      // diagonal brush wipe
      if (q < 1) {
        g.save(); g.rotate(-0.35); g.beginPath(); const x = lerp(-130, 130, E.outCubic(q)); g.rect(-160, -160, x + 160, 320); g.clip(); g.rotate(0.35);
      }
      if (i === 0 && sGrad > 0) {
        const lg = g.createLinearGradient(-60, 0, 60, 0), e = E.inOutCubic(sGrad);
        lg.addColorStop(0, '#7cff6b'); lg.addColorStop(Math.min(0.999, e * 0.9), '#8b5cff'); lg.addColorStop(Math.min(1, e * 0.9 + 0.001), '#f4f1ff'); lg.addColorStop(1, '#f4f1ff');
        g.fillStyle = lg;
      } else g.fillStyle = '#f4f1ff';
      g.shadowColor = `rgba(${V},.5)`; g.shadowBlur = 24; g.fillText(l.ch, 0, 0); g.shadowBlur = 0;
      if (q < 1) {
        g.restore();
        // bright brush edge, only inside the letter
        g.save(); g.rotate(-0.35); const x = lerp(-130, 130, E.outCubic(q));
        g.beginPath(); g.rect(x - 26, -200, 26, 400); g.clip(); g.rotate(0.35);
        g.shadowColor = `rgba(${V},1)`; g.shadowBlur = 30; g.fillStyle = '#ffffff'; g.fillText(l.ch, 0, 0); g.restore();
      }
      g.restore();
      // violet ribbons orbiting off the letter
      const rq = pr(t, t0, t0 + 0.55);
      if (rq > 0 && rq < 1) {
        g.save(); g.strokeStyle = `rgba(${V},${1 - rq})`; g.lineWidth = 5 * (1 - rq) + 1; g.lineCap = 'round';
        const a0 = i * 1.7 + rq * 4, rr2 = 70 + rq * 50;
        g.beginPath(); g.arc(l.cx, word.y, rr2, a0, a0 + 1.1 * (1 - rq)); g.stroke();
        g.beginPath(); g.arc(l.cx, word.y, rr2 * 0.8, a0 + 3, a0 + 3 + 0.8 * (1 - rq)); g.stroke(); g.restore();
      }
    });
    // ---- CLIENT underline text
    const cq2 = pr(t, 3.85, 4.5);
    if (cq2 > 0) {
      const tr = lerp(42, 18, E.outCubic(cq2)), tl = letters(g, 'CLIENT', '600 22px Outfit', tr);
      g.font = '600 22px Outfit'; g.fillStyle = `rgba(230,225,255,${0.75 * E.outCubic(cq2)})`;
      tl.list.forEach((l) => g.fillText(l.ch, l.cx, 104));
      const ln = E.outCubic(pr(t, 4.0, 4.6)) * 90;
      g.strokeStyle = `rgba(${V},.8)`; g.lineWidth = 2; g.beginPath();
      g.moveTo(-tl.width / 2 - 24, 104); g.lineTo(-tl.width / 2 - 24 - ln, 104); g.moveTo(tl.width / 2 + 24, 104); g.lineTo(tl.width / 2 + 24 + ln, 104); g.stroke();
    }
    g.restore();
    vignette(g, W, H, 0.7);
    grain(g, W, H, t, 0.08);
  };
  TIME.sound = function (S) {
    S.play('fx_bell', 0.1, { gain: 0.25, rate: 0.8 });
    // a tick every time the minute hand passes a mark
    let last = Math.floor((handAngle(0.5) + Math.PI / 2) / (Math.PI / 6));
    for (let x = 0.55; x < 1.95; x += 0.004) {
      const k = Math.floor((handAngle(x) + Math.PI / 2) / (Math.PI / 6));
      if (k !== last) { S.play('game_tick', x, { gain: 0.28, rate: 1.1 + 0.4 * pr(x, 0.6, 1.4) }); last = k; }
    }
    S.noise(1.95, 0.35, { from: 3000, to: 200, gain: 0.18, q: 2 });
    S.play('hit_crit', 2.3, { gain: 0.35, rate: 1.1 });
    S.play('emote_whoosh', 2.32, { gain: 0.6, rate: 1.0 });
    for (let i = 0; i < 5; i++) S.play('hit_slash', 2.62 + i * 0.13, { gain: 0.2, rate: 1.3 + i * 0.08 });
    S.play('emote_pop', 3.62, { gain: 0.55, rate: 0.85 });
    S.play('fx_sparkle', 3.7, { gain: 0.4, rate: 1.0 });
    S.play('ui_chime', 3.9, { gain: 0.22, rate: 1.0 });
  };

  const STYLES = { core: CORE, sweet: SWEET, time: TIME };

  // ---------------------------------------------------------------- assets
  // sticker: white outline + soft shadow around the cut-out girl, with open, half-closed and winking eye versions
  function skinAt(img, x, y) {
    const c = mk(7, 7), g = c.getContext('2d'); g.drawImage(img, x - 3, y - 3, 7, 7, 0, 0, 7, 7);
    const d = g.getImageData(0, 0, 7, 7).data; let r = 0, gg = 0, b = 0;
    for (let i = 0; i < d.length; i += 4) { r += d[i]; gg += d[i + 1]; b += d[i + 2]; }
    const n = d.length / 4; return `rgb(${Math.round(r / n)},${Math.round(gg / n)},${Math.round(b / n)})`;
  }
  function sticker(img, crop, eye) {
    const [cx, cy, cw, ch] = crop, k = 900 / ch, pad = 40;
    const W = Math.round(cw * k) + pad * 2, H = 900 + pad * 2;
    const base = mk(W, H), bg = base.getContext('2d');
    bg.drawImage(img, cx, cy, cw, ch, pad, pad, cw * k, ch * k);
    // fade the cut bottom edge so the text can sit over it
    const make = (closed) => {
      const fig = mk(W, H), fg = fig.getContext('2d'); fg.drawImage(base, 0, 0);
      if (closed) {
        const tx = (x) => pad + (x - cx) * k, ty = (y) => pad + (y - cy) * k;
        fg.save();
        const [x0, y0, x1, y1] = eye.box;
        // skin over the open eye, coloured from the real skin just above and below it
        const sk = fg.createLinearGradient(0, ty(y0), 0, ty(y1)); sk.addColorStop(0, skinAt(img, (x0 + x1) / 2 + 14, y0 - 10)); sk.addColorStop(0.55, skinAt(img, x1 - 6, (y0 + y1) / 2 + 30)); sk.addColorStop(1, skinAt(img, (x0 + x1) / 2 + 8, y1 + 12));
        fg.fillStyle = sk; fg.filter = `blur(${2.5 * k}px)`;
        fg.beginPath(); fg.ellipse(tx((x0 + x1) / 2), ty((y0 + y1) / 2), ((x1 - x0) / 2) * k, ((y1 - y0) / 2) * k, eye.tilt, 0, Math.PI * 2); fg.fill();
        fg.filter = 'none';
        if (closed === 1) {
          // closed lid: a soft lash curve
          fg.strokeStyle = '#2b1216'; fg.lineCap = 'round'; fg.lineWidth = 7 * k;
          fg.beginPath(); fg.moveTo(tx(x0 + 4), ty(eye.lineY - 4)); fg.quadraticCurveTo(tx((x0 + x1) / 2), ty(eye.lineY + 26), tx(x1 - 2), ty(eye.lineY + 2)); fg.stroke();
          fg.lineWidth = 4.5 * k;
          fg.beginPath(); fg.moveTo(tx(x0 + 6), ty(eye.lineY - 3)); fg.lineTo(tx(x0 - 10), ty(eye.lineY - 14)); fg.stroke();
          fg.beginPath(); fg.moveTo(tx(x0 + 14), ty(eye.lineY + 4)); fg.lineTo(tx(x0 + 2), ty(eye.lineY + 2)); fg.stroke();
        } else {
          // half closed: lid line across the middle, lower half of the iris still visible
          fg.save(); fg.beginPath(); fg.rect(0, ty((y0 + y1) / 2 + 4), W, H); fg.clip(); fg.drawImage(base, 0, 0); fg.restore();
          fg.strokeStyle = '#2b1216'; fg.lineCap = 'round'; fg.lineWidth = 8 * k;
          fg.beginPath(); fg.moveTo(tx(x0 + 2), ty((y0 + y1) / 2 + 2)); fg.quadraticCurveTo(tx((x0 + x1) / 2), ty((y0 + y1) / 2 + 10), tx(x1), ty((y0 + y1) / 2 + 6)); fg.stroke();
        }
        fg.restore();
      }
      // outline: stamp a white silhouette around
      const sil = mk(W, H), sg = sil.getContext('2d'); sg.drawImage(fig, 0, 0); sg.globalCompositeOperation = 'source-in'; sg.fillStyle = '#ffffff'; sg.fillRect(0, 0, W, H);
      const out = mk(W, H), og = out.getContext('2d');
      // shadow
      og.save(); og.globalAlpha = 0.28; og.filter = 'blur(10px)';
      const sh = mk(W, H), shg = sh.getContext('2d'); shg.drawImage(sil, 0, 0); shg.globalCompositeOperation = 'source-in'; shg.fillStyle = '#b0206a'; shg.fillRect(0, 0, W, H);
      for (let a = 0; a < 16; a++) og.drawImage(sh, Math.cos((a / 16) * Math.PI * 2) * 16, 14 + Math.sin((a / 16) * Math.PI * 2) * 16);
      og.restore();
      for (let r = 4; r <= 16; r += 4) for (let a = 0; a < 24; a++) og.drawImage(sil, Math.cos((a / 24) * Math.PI * 2) * r, Math.sin((a / 24) * Math.PI * 2) * r);
      og.drawImage(fig, 0, 0);
      return out;
    };
    return { open: make(0), half: make(2), wink: make(1) };
  }

  // the sticker girl (Sweet Pop): a cut-out picture and where her right eye is, for the wink
  const GIRL = { src: '../../assets/intro/girl.png', eye: { box: [353, 331, 457, 422], tilt: 0.16, lineY: 374 } };
  let base = null;
  /** Fonts, film grain and the i dot – once. o.girl: also the sticker girl (only Sweet Pop needs her). Never throws. */
  async function load(o = {}) {
    if (!base) base = (async () => {
      for (let i = 0; i < 4; i++) {
        const c = mk(160, 160), g = c.getContext('2d'), d = g.createImageData(160, 160), r = rng(i + 1);
        for (let k = 0; k < d.data.length; k += 4) { const v = r() * 255; d.data[k] = d.data[k + 1] = d.data[k + 2] = v; d.data[k + 3] = 255; }
        g.putImageData(d, 0, 0); A.grain.push(c);
      }
      // the web fonts – but never wait long for them (offline the fallback fonts draw)
      if (document.fonts) await Promise.race([
        Promise.all(['800 66px Outfit', '800 150px Outfit', '600 22px Outfit', '700 112px Fredoka', '600 15px Inter'].map((f) => document.fonts.load(f, 'Slıme Client').catch(() => {}))),
        new Promise((r) => setTimeout(r, o.fontWait || 2000)),
      ]);
      try { A.idot = measureDot('800 150px Outfit'); } catch {}
    })();
    await base;
    if (o.girl && !A.girl) {
      if (!A.girlLoad) A.girlLoad = (async () => {
        try {
          const src = typeof o.girl === 'string' ? o.girl : GIRL.src;
          // fetched as a blob, so reading its pixels (the wink's skin colour) never hits a tainted canvas
          const img = await createImageBitmap(await (await fetch(src)).blob());
          const st = sticker(img, [0, 0, 860, 1010], o.eye || GIRL.eye);
          A.girl = st.open; A.girlHalf = st.half; A.girlWink = st.wink;
        } catch {}
      })();
      await A.girlLoad;
    }
  }
  // the dot of "i" = pixels of "i" that "ı" does not have; returned relative to the glyph's centre (textAlign centre, baseline middle)
  function measureDot(font) {
    const S = 400, draw = (ch) => { const c = mk(S, S), g = c.getContext('2d'); g.font = font; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillStyle = '#fff'; g.fillText(ch, S / 2, S / 2); return g.getImageData(0, 0, S, S).data; };
    const a = draw('i'), b = draw('ı'); let x0 = S, y0 = S, x1 = -1, y1 = -1;
    for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) { const k = (y * S + x) * 4 + 3; if (a[k] > 128 && b[k] < 40) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; } }
    if (x1 < 0) return null;
    return { dx: (x0 + x1 + 1) / 2 - S / 2, dy: (y0 + y1 + 1) / 2 - S / 2, rx: (x1 - x0 + 1) / 2, ry: (y1 - y0 + 1) / 2 };
  }

  function draw(id, g, t, W, H) {
    const st = STYLES[id]; const s = Math.min(W / VW, H / VH);
    g.save(); st.draw(g, Math.min(t, st.dur), W, H, s); g.restore();
  }

  // sound: buffers = { name: AudioBuffer }, out = destination node, when = audio time of t = 0
  function sound(id, ac, out, when, buffers) {
    const S = {
      play(name, at, o = {}) {
        const b = buffers[name]; if (!b) return;
        const src = ac.createBufferSource(); src.buffer = b; src.playbackRate.value = o.rate || 1;
        const gn = ac.createGain(); gn.gain.value = o.gain == null ? 0.5 : o.gain;
        src.connect(gn); gn.connect(out);
        const start = when + at; src.start(start);
        if (o.dur) { gn.gain.setValueAtTime(gn.gain.value, start + o.dur - 0.08); gn.gain.linearRampToValueAtTime(0, start + o.dur); src.stop(start + o.dur + 0.02); }
      },
      noise(at, dur, o) { // filtered noise sweep (whoosh / suck)
        const len = Math.ceil(ac.sampleRate * dur), b = ac.createBuffer(1, len, ac.sampleRate), d = b.getChannelData(0);
        for (let i = 0; i < len; i++) d[i] = Math.random() * 2 - 1;
        const src = ac.createBufferSource(); src.buffer = b;
        const f = ac.createBiquadFilter(); f.type = 'bandpass'; f.Q.value = o.q || 1;
        const t0 = when + at; f.frequency.setValueAtTime(o.from, t0); f.frequency.exponentialRampToValueAtTime(o.to, t0 + dur);
        const gn = ac.createGain(); gn.gain.setValueAtTime(0, t0); gn.gain.linearRampToValueAtTime(o.gain, t0 + dur * 0.7); gn.gain.linearRampToValueAtTime(0, t0 + dur);
        src.connect(f); f.connect(gn); gn.connect(out); src.start(t0); src.stop(t0 + dur);
      },
      sub(at, dur, gain) { // deep sine drop for impacts
        const o = ac.createOscillator(), gn = ac.createGain(), t0 = when + at;
        o.frequency.setValueAtTime(90, t0); o.frequency.exponentialRampToValueAtTime(38, t0 + dur);
        gn.gain.setValueAtTime(gain, t0); gn.gain.exponentialRampToValueAtTime(0.001, t0 + dur);
        o.connect(gn); gn.connect(out); o.start(t0); o.stop(t0 + dur);
      },
    };
    STYLES[id].sound(S);
  }
  const SOUND_NAMES = ['game_tick', 'fx_riser', 'hit_slash', 'hit_bass', 'game_boom', 'game_splash', 'fx_sparkle', 'ui_chime', 'emote_pop', 'hit_pop', 'emote_whoosh', 'emote_thwip', 'fx_harp', 'fx_bell', 'hit_crit'];

  window.SlimeIntro = {
    load, draw, sound, SOUND_NAMES,
    list: Object.keys(STYLES).map((id) => ({ id, name: STYLES[id].name, dur: STYLES[id].dur })),
    has: (id) => Boolean(STYLES[id]),
    duration: (id) => STYLES[id].dur,
  };
})();
