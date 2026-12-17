/* Slime Client – the Apex Pass bundle finales. Each of the four sections of the Apex track ends in a big cosmetic, and
   claiming it takes over the whole launcher:
     blossom – a cherry tree grows out of the bottom, branches creep in from every edge, it blooms, petals rain down
     tech    – a metal panel slams in, its four screws unscrew and fly off, the plate lifts, LEDs, beams and circuit traces
               light up behind it and the cosmetic rises out of the slot
     acid    – a nuke falls on the launcher: white flash, mushroom cloud, everything turns radioactive and starts dripping
     demon   – the launcher cracks with every quake, lava pours out of the cracks, they tear open and you look into hell
   window.apexFx.play(kind, { item: Element, kicker, title, sub, chips: [text], color, onClose }) – returns a Promise that
   resolves when it was closed. Only uses a canvas over everything plus a few classes on <html> for the launcher itself. */
(() => {
  let root, cv, g, raf = 0, cur = null;
  const rnd = (a, b) => a + Math.random() * (b - a);
  const clamp = (k) => Math.min(1, Math.max(0, k));
  const ease = (k) => 1 - Math.pow(1 - clamp(k), 3);
  const easeIn = (k) => Math.pow(clamp(k), 2.2);
  const back = (k) => { k = clamp(k); const s = 1.9; return 1 + (s + 1) * Math.pow(k - 1, 3) + s * Math.pow(k - 1, 2); };
  const lerp = (a, b, k) => a + (b - a) * k;
  const HTML_FX = ['ax-rad', 'ax-hell', 'ax-quake', 'ax-dim'];
  const offscreen = (w, h) => { const c = document.createElement('canvas'); c.width = w; c.height = h; return c; };

  function build() {
    root = document.createElement('div');
    root.id = 'apex-fx';
    root.hidden = true;
    root.innerHTML = `<canvas></canvas><div class="ax-stage"><div class="ax-kicker"></div><div class="ax-item"><i class="ax-halo"></i></div>
      <div class="ax-title"></div><div class="ax-sub"></div><div class="ax-chips"></div><div class="ax-hint">Click to continue</div></div>`;
    document.body.append(root);
    cv = root.querySelector('canvas');
    g = cv.getContext('2d');
    root.addEventListener('click', () => cur && cur.closable && close());
    addEventListener('keydown', (e) => { if (cur && cur.closable && ['Escape', 'Enter', ' '].includes(e.key)) { e.preventDefault(); e.stopPropagation(); close(); } }, true);
    addEventListener('resize', () => { if (cur) size(); });
  }
  function size() {
    const d = devicePixelRatio || 1;
    cv.width = innerWidth * d; cv.height = innerHeight * d;
    cv.style.width = innerWidth + 'px'; cv.style.height = innerHeight + 'px';
  }
  function close() {
    const c = cur;
    if (!c) return;
    cur = null;
    root.classList.add('out');
    document.documentElement.classList.remove(...HTML_FX);
    setTimeout(() => { if (!cur) { root.hidden = true; cancelAnimationFrame(raf); } }, 500);
    if (window.sfx && window.sfx.stop) window.sfx.stop();
    if (c.o.onClose) c.o.onClose();
    c.resolve();
  }
  const quake = () => {
    const h = document.documentElement;
    h.classList.remove('ax-quake'); void h.offsetWidth; h.classList.add('ax-quake');
    root.classList.remove('shake'); void root.offsetWidth; root.classList.add('shake');
  };

  // ===================================================================== Cherry Blossom
  const blossom = {
    reveal: 3800, sfx: 'blossomfx',
    init(c) {
      const { W, H } = c;
      const segs = [], tips = [];
      const grow = (x, y, ang, len, w, depth, t0) => {
        const x1 = x + Math.cos(ang) * len, y1 = y + Math.sin(ang) * len, dur = 90 + len * 1.4;
        segs.push({ x0: x, y0: y, x1, y1, w, t0, dur });
        if (depth <= 0 || len < 6) { tips.push({ x: x1, y: y1, t: t0 + dur, r: rnd(5, 10) }); return; }
        const n = Math.random() < 0.28 ? 3 : 2;
        for (let i = 0; i < n; i++) {
          const spread = n === 3 ? (i - 1) * 0.55 : (i ? 1 : -1) * rnd(0.28, 0.62);
          grow(x1, y1, ang + spread + rnd(-0.15, 0.15), len * rnd(0.66, 0.8), w * 0.68, depth - 1, t0 + dur * 0.82);
        }
        if (depth < 3 && Math.random() < 0.2) tips.push({ x: lerp(x, x1, 0.6), y: lerp(y, y1, 0.6), t: t0 + dur, r: rnd(3.5, 6) });
      };
      // the main tree, then branches creeping in from the edges and corners
      grow(W / 2, H + 10, -Math.PI / 2 + rnd(-0.05, 0.05), H * 0.26, Math.max(20, W * 0.02), 7, 0);
      const edge = Math.max(W, H) * 0.1;
      for (const k of [0.3, 0.72]) {
        grow(-10, H * k, rnd(-0.25, 0.25), edge, 10, 5, rnd(200, 900));
        grow(W + 10, H * k, Math.PI + rnd(-0.25, 0.25), edge, 10, 5, rnd(200, 900));
      }
      for (const [x, y, a] of [[-10, -10, 0.75], [W + 10, -10, Math.PI - 0.75], [-10, H + 10, -0.75], [W + 10, H + 10, -Math.PI + 0.75]]) {
        grow(x, y, a + rnd(-0.15, 0.15), edge * 1.1, 11, 5, rnd(300, 1000));
      }
      for (const t of tips) t.r *= 0.85;
      // stretch the timing so everything has grown by ~3 s
      const end = Math.max(...segs.map((s) => s.t0 + s.dur));
      const k = 2900 / end;
      for (const s of segs) { s.t0 = 120 + s.t0 * k; s.dur *= k; }
      for (const t of tips) t.t = 120 + t.t * k + rnd(0, 500);
      tips.sort((a, b) => a.t - b.t);
      c.segs = segs; c.tips = tips; c.petals = [];
      c.bake = offscreen(cv.width, cv.height);
      c.bg = c.bake.getContext('2d');
      c.bg.setTransform(devicePixelRatio, 0, 0, devicePixelRatio, 0, 0);
      c.bg.lineCap = 'round';
    },
    branch(ctx, s, k) {
      ctx.strokeStyle = s.w > 9 ? '#3d1f1c' : s.w > 4 ? '#5a2e2a' : '#7a3f3a';
      ctx.lineWidth = s.w;
      ctx.beginPath(); ctx.moveTo(s.x0, s.y0); ctx.lineTo(lerp(s.x0, s.x1, k), lerp(s.y0, s.y1, k)); ctx.stroke();
    },
    flower(ctx, x, y, r, rot, k) {
      if (k <= 0) return;
      ctx.save(); ctx.translate(x, y); ctx.rotate(rot); ctx.scale(k, k);
      for (let i = 0; i < 5; i++) {
        ctx.rotate((Math.PI * 2) / 5);
        ctx.fillStyle = i % 2 ? '#ffb7d0' : '#ff9cc4';
        ctx.beginPath(); ctx.ellipse(0, -r * 0.62, r * 0.45, r * 0.62, 0, 0, Math.PI * 2); ctx.fill();
      }
      ctx.fillStyle = '#fff1f6'; ctx.beginPath(); ctx.arc(0, 0, r * 0.32, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = '#ffcf5c'; ctx.beginPath(); ctx.arc(0, 0, r * 0.14, 0, Math.PI * 2); ctx.fill();
      ctx.restore();
    },
    draw(c, t) {
      const { W, H } = c;
      g.fillStyle = `rgba(26,6,16,${0.78 * ease(t / 1400)})`;
      g.fillRect(0, 0, W, H);
      // a soft pink dawn behind the tree
      const glow = g.createRadialGradient(W / 2, H * 0.45, 10, W / 2, H * 0.45, Math.max(W, H) * 0.6);
      glow.addColorStop(0, `rgba(255,143,187,${0.28 * ease((t - 600) / 2000)})`); glow.addColorStop(1, 'rgba(255,143,187,0)');
      g.fillStyle = glow; g.fillRect(0, 0, W, H);
      g.drawImage(c.bake, 0, 0, W, H);
      g.lineCap = 'round';
      for (const s of c.segs) {
        if (s.baked || t < s.t0) continue;
        const k = ease((t - s.t0) / s.dur);
        if (k >= 1) { this.branch(c.bg, s, 1); s.baked = true; } else this.branch(g, s, k);
      }
      for (const b of c.tips) {
        if (b.baked || t < b.t) continue;
        const k = back((t - b.t) / 380);
        if (!b.rot) b.rot = Math.random() * 6;
        if (t - b.t > 380) { this.flower(c.bg, b.x, b.y, b.r, b.rot, 1); b.baked = true; } else this.flower(g, b.x, b.y, b.r, b.rot, k);
        if (!b.popped) { b.popped = true; if (Math.random() < 0.35) c.petals.push(this.petal(b.x, b.y)); }
      }
      // falling petals, more and more of them
      if (t > 1500 && c.petals.length < 260) for (let i = 0; i < (t > c.reveal ? 4 : 2); i++) c.petals.push(this.petal(rnd(0, W), -10));
      for (const p of c.petals) {
        p.vy = Math.min(p.vy + 0.02, 1.8); p.x += p.vx + Math.sin((t + p.ph) / 420) * 0.7; p.y += p.vy; p.rot += p.vr;
        g.save(); g.translate(p.x, p.y); g.rotate(p.rot); g.scale(1, Math.abs(Math.sin((t + p.ph) / 260)) * 0.7 + 0.3);
        g.fillStyle = p.col; g.beginPath(); g.ellipse(0, 0, p.s, p.s * 0.62, 0, 0, Math.PI * 2); g.fill(); g.restore();
      }
      c.petals = c.petals.filter((p) => p.y < H + 20);
      // a clearing in the blossoms for the reveal
      if (t > c.reveal - 300) {
        const k = ease((t - c.reveal + 300) / 700), R = Math.min(W, H) * 0.5;
        const cl = g.createRadialGradient(W / 2, H * 0.44, 0, W / 2, H * 0.44, R);
        cl.addColorStop(0, `rgba(30,6,18,${0.88 * k})`); cl.addColorStop(0.55, `rgba(30,6,18,${0.6 * k})`); cl.addColorStop(1, 'rgba(30,6,18,0)');
        g.fillStyle = cl; g.fillRect(0, 0, W, H);
      }
    },
    petal: (x, y) => ({ x, y, vx: rnd(-0.6, 0.9), vy: rnd(0.3, 1.2), rot: rnd(0, 6), vr: rnd(-0.06, 0.06), s: rnd(3, 6.5), ph: rnd(0, 2000), col: ['#ffb7d0', '#ff8fbb', '#ffd3e4', '#ffffff'][(Math.random() * 4) | 0] }),
    onReveal(c) {
      const { W, H } = c;
      for (let i = 0; i < 120; i++) { const p = this.petal(W / 2, H * 0.42); const a = rnd(0, Math.PI * 2), v = rnd(2, 9); p.vx = Math.cos(a) * v; p.vy = Math.sin(a) * v - 2; c.petals.push(p); }
    },
  };

  // ===================================================================== Tech
  const tech = {
    reveal: 3950, sfx: 'techfx',
    init(c) {
      const { W, H } = c;
      c.S = Math.min(300, W * 0.36, H * 0.44);
      c.cx = W / 2; c.cy = H * 0.42;
      const S = c.S, o = S * 0.38;
      c.screws = [[-o, -o], [o, -o], [o, o], [-o, o]].map(([x, y], i) => ({ x, y, t0: 500 + i * 450, vx: 0, vy: 0, px: 0, py: 0, out: false }));
      c.sparks = [];
      // the plate's brushed metal, drawn once
      const d = devicePixelRatio || 1, pc = offscreen(S * d, S * d), p = pc.getContext('2d');
      p.scale(d, d);
      const gr = p.createLinearGradient(0, 0, S, S);
      gr.addColorStop(0, '#a9b6c2'); gr.addColorStop(0.45, '#5b6772'); gr.addColorStop(0.55, '#7a8794'); gr.addColorStop(1, '#3c4650');
      p.fillStyle = gr; rr(p, 0, 0, S, S, S * 0.08); p.fill();
      p.globalAlpha = 0.07; p.strokeStyle = '#fff';
      for (let y = 2; y < S; y += 2) { p.lineWidth = Math.random() * 0.8 + 0.2; p.beginPath(); p.moveTo(4, y + Math.random()); p.lineTo(S - 4, y + Math.random()); p.stroke(); }
      p.globalAlpha = 1;
      p.strokeStyle = '#d7e2ec'; p.lineWidth = 2; rr(p, 1, 1, S - 2, S - 2, S * 0.08); p.stroke();
      p.strokeStyle = '#1d242b'; p.lineWidth = 3; rr(p, S * 0.2, S * 0.2, S * 0.6, S * 0.6, S * 0.05); p.stroke();
      // hazard band and the hex emblem
      p.save(); rr(p, S * 0.2, S * 0.82, S * 0.6, S * 0.07, 4); p.clip();
      for (let x = S * 0.1; x < S; x += 14) { p.fillStyle = '#ffcc00'; p.beginPath(); p.moveTo(x, S * 0.82); p.lineTo(x + 7, S * 0.82); p.lineTo(x - 3, S * 0.89); p.lineTo(x - 10, S * 0.89); p.fill(); }
      p.restore();
      p.strokeStyle = '#4FE3FF'; p.lineWidth = 3; p.shadowColor = '#4FE3FF'; p.shadowBlur = 12;
      p.beginPath(); for (let i = 0; i < 6; i++) { const a = Math.PI / 6 + (i * Math.PI) / 3; p[i ? 'lineTo' : 'moveTo'](S / 2 + Math.cos(a) * S * 0.17, S / 2 + Math.sin(a) * S * 0.17); } p.closePath(); p.stroke();
      p.font = `900 ${S * 0.14}px monospace`; p.fillStyle = '#4FE3FF'; p.textAlign = 'center'; p.textBaseline = 'middle'; p.fillText('?', S / 2, S / 2 + 2);
      c.plate = pc;
      // circuit traces from the slot out to the edges
      c.traces = [];
      for (let i = 0; i < 26; i++) {
        const side = i % 4, pts = [];
        let x = c.cx + (side === 0 ? -S / 2 : side === 1 ? S / 2 : rnd(-S / 2, S / 2)), y = c.cy + (side === 2 ? -S / 2 : side === 3 ? S / 2 : rnd(-S / 2, S / 2));
        pts.push([x, y]);
        let dir = side;
        for (let k = 0; k < 8; k++) {
          const L = rnd(30, 130);
          if (dir === 0) x -= L; else if (dir === 1) x += L; else if (dir === 2) y -= L; else y += L;
          pts.push([x, y]);
          if (x < -20 || x > W + 20 || y < -20 || y > H + 20) break;
          dir = dir < 2 ? (Math.random() < 0.5 ? 2 : 3) : Math.random() < 0.5 ? 0 : 1;
          if (Math.random() < 0.5) dir = side; // mostly keep heading outwards
        }
        let len = 0;
        for (let k = 1; k < pts.length; k++) len += Math.hypot(pts[k][0] - pts[k - 1][0], pts[k][1] - pts[k - 1][1]);
        c.traces.push({ pts, len, col: ['#4FE3FF', '#4FE3FF', '#B98CFF', '#7CFF6B'][i % 4], t0: 3000 + rnd(0, 400), ph: rnd(0, 1) });
      }
      c.leds = [];
      for (let y = 0; y < 7; y++) for (let x = 0; x < 7; x++) c.leds.push({ x: (x - 3) / 3.6, y: (y - 3) / 3.6, col: ['#4FE3FF', '#FF4DD8', '#7CFF6B', '#FFD65C'][(Math.random() * 4) | 0], ph: rnd(0, 6) });
    },
    pointAt(tr, d) {
      for (let k = 1; k < tr.pts.length; k++) {
        const [x0, y0] = tr.pts[k - 1], [x1, y1] = tr.pts[k], l = Math.hypot(x1 - x0, y1 - y0);
        if (d <= l) return [lerp(x0, x1, d / l), lerp(y0, y1, d / l)];
        d -= l;
      }
      return tr.pts[tr.pts.length - 1];
    },
    draw(c, t) {
      const { W, H, S, cx, cy } = c;
      g.fillStyle = `rgba(2,10,20,${0.86 * ease(t / 500)})`; g.fillRect(0, 0, W, H);
      // scrolling HUD grid
      g.strokeStyle = 'rgba(79,227,255,0.07)'; g.lineWidth = 1;
      const off = (t / 30) % 40;
      for (let x = -40 + off; x < W; x += 40) { g.beginPath(); g.moveTo(x, 0); g.lineTo(x, H); g.stroke(); }
      for (let y = -40 + off; y < H; y += 40) { g.beginPath(); g.moveTo(0, y); g.lineTo(W, y); g.stroke(); }
      const lift = clamp((t - 2600) / 700);
      // behind the plate: the lit cavity
      if (t > 2500) {
        const on = ease((t - 2700) / 500);
        g.save();
        const beams = g.createRadialGradient(cx, cy, 0, cx, cy, Math.max(W, H) * 0.7);
        beams.addColorStop(0, `rgba(79,227,255,${0.55 * on})`); beams.addColorStop(0.25, `rgba(185,140,255,${0.18 * on})`); beams.addColorStop(1, 'rgba(79,227,255,0)');
        g.translate(cx, cy); g.rotate(t / 2500);
        g.fillStyle = beams;
        for (let i = 0; i < 12; i++) { g.rotate(Math.PI / 6); g.beginPath(); g.moveTo(-8, 0); g.lineTo(-70, -Math.max(W, H)); g.lineTo(70, -Math.max(W, H)); g.lineTo(8, 0); g.fill(); }
        g.restore();
        g.fillStyle = '#05080d'; rr(g, cx - S / 2, cy - S / 2, S, S, S * 0.08); g.fill();
        g.strokeStyle = `rgba(79,227,255,${0.8 * on})`; g.lineWidth = 2; g.stroke();
        for (const l of c.leds) {
          const a = (0.4 + 0.6 * Math.max(0, Math.sin(t / 140 + l.ph * 3))) * on;
          g.fillStyle = l.col; g.globalAlpha = a; g.shadowColor = l.col; g.shadowBlur = 10;
          g.beginPath(); g.arc(cx + l.x * S * 0.42, cy + l.y * S * 0.42, S * 0.018, 0, Math.PI * 2); g.fill();
        }
        g.globalAlpha = 1; g.shadowBlur = 0;
        const core = g.createRadialGradient(cx, cy, 0, cx, cy, S * 0.45);
        core.addColorStop(0, `rgba(255,255,255,${0.9 * on})`); core.addColorStop(0.3, `rgba(79,227,255,${0.6 * on})`); core.addColorStop(1, 'rgba(79,227,255,0)');
        g.fillStyle = core; g.fillRect(cx - S / 2, cy - S / 2, S, S);
      }
      // circuit traces running out to the edges, with data pulses
      for (const tr of c.traces) {
        if (t < tr.t0) continue;
        const k = ease((t - tr.t0) / 900), d = tr.len * k;
        g.strokeStyle = tr.col; g.globalAlpha = 0.55; g.lineWidth = 2; g.shadowColor = tr.col; g.shadowBlur = 8;
        g.beginPath(); g.moveTo(tr.pts[0][0], tr.pts[0][1]);
        let acc = 0;
        for (let i = 1; i < tr.pts.length; i++) {
          const [x0, y0] = tr.pts[i - 1], [x1, y1] = tr.pts[i], l = Math.hypot(x1 - x0, y1 - y0);
          if (acc + l >= d) { g.lineTo(lerp(x0, x1, (d - acc) / l), lerp(y0, y1, (d - acc) / l)); break; }
          g.lineTo(x1, y1); acc += l;
        }
        g.stroke();
        g.globalAlpha = 1;
        const [px, py] = this.pointAt(tr, (((t - tr.t0) / 1400 + tr.ph) % 1) * d);
        g.fillStyle = '#fff'; g.beginPath(); g.arc(px, py, 2.6, 0, Math.PI * 2); g.fill();
        g.shadowBlur = 0;
      }
      // the plate: slams in, loses its screws, then lifts off on its top hinge and flies away
      const inK = back(t / 450);
      if (lift < 1) {
        g.save();
        g.translate(cx, cy - S / 2 - lift * lift * H * 0.9);
        g.scale(inK, inK * Math.max(0.02, Math.cos(lift * 1.35)));
        g.rotate(lift * -0.25);
        g.shadowColor = 'rgba(0,0,0,0.7)'; g.shadowBlur = 30; g.shadowOffsetY = 12;
        g.drawImage(c.plate, -S / 2, 0, S, S);
        g.shadowColor = 'transparent';
        // screws (still in the plate)
        for (const s of c.screws) if (!s.out) this.screw(g, s.x, s.y + S / 2, S * 0.055, t < s.t0 ? 0 : ((t - s.t0) / 400) * Math.PI * 5, 1 + clamp((t - s.t0) / 400) * 0.35);
        g.restore();
        // HUD read-out under the plate
        if (lift === 0) {
          const done = c.screws.filter((s) => t > s.t0 + 400).length;
          g.font = '700 12px monospace'; g.textAlign = 'center'; g.fillStyle = '#4FE3FF';
          g.fillText(done < 4 ? `RELEASING LOCK ${done}/4  ${'▮'.repeat(done)}${'▯'.repeat(4 - done)}` : 'LOCK RELEASED // OPENING', cx, cy + S / 2 + 30);
        }
      }
      // screws that came out fall away
      for (const s of c.screws) {
        if (!s.out && t > s.t0 + 400) {
          s.out = true; s.px = cx + s.x; s.py = cy + s.y; s.vx = Math.sign(s.x) * rnd(2, 5); s.vy = rnd(-7, -4); s.rot = 0;
          for (let i = 0; i < 14; i++) c.sparks.push({ x: s.px, y: s.py, vx: rnd(-4, 4), vy: rnd(-5, 1), life: rnd(250, 600) });
        }
        if (s.out) { s.vy += 0.35; s.px += s.vx; s.py += s.vy; s.rot += 0.3; if (s.py < H + 40) this.screw(g, s.px, s.py, S * 0.055 * 1.35, s.rot, 1); }
      }
      for (const p of c.sparks) { p.vy += 0.2; p.x += p.vx; p.y += p.vy; p.life -= 16; g.fillStyle = p.life > 300 ? '#fff6c0' : '#FFB347'; g.fillRect(p.x, p.y, 2.5, 2.5); }
      c.sparks = c.sparks.filter((p) => p.life > 0);
      // scanline glitches
      if (t > 2900 && Math.random() < 0.15) { g.fillStyle = 'rgba(79,227,255,0.12)'; g.fillRect(0, rnd(0, H), W, rnd(2, 10)); }
    },
    screw(ctx, x, y, r, rot, sc) {
      ctx.save(); ctx.translate(x, y); ctx.scale(sc, sc);
      const gr = ctx.createRadialGradient(-r * 0.3, -r * 0.3, 1, 0, 0, r);
      gr.addColorStop(0, '#ffffff'); gr.addColorStop(0.5, '#b8c2cc'); gr.addColorStop(1, '#4a545e');
      ctx.fillStyle = gr; ctx.beginPath(); ctx.arc(0, 0, r, 0, Math.PI * 2); ctx.fill();
      ctx.strokeStyle = '#20272e'; ctx.lineWidth = 1.5; ctx.stroke();
      ctx.rotate(rot); ctx.fillStyle = '#20272e';
      ctx.fillRect(-r * 0.7, -r * 0.13, r * 1.4, r * 0.26); ctx.fillRect(-r * 0.13, -r * 0.7, r * 0.26, r * 1.4);
      ctx.restore();
    },
    onReveal(c) { for (let i = 0; i < 60; i++) c.sparks.push({ x: c.cx + rnd(-c.S / 3, c.S / 3), y: c.cy, vx: rnd(-6, 6), vy: rnd(-9, -2), life: rnd(400, 900) }); },
  };

  // ===================================================================== Acid
  const acid = {
    reveal: 3800, sfx: 'acidfx',
    init(c) {
      const { W, H } = c;
      c.gx = W / 2; c.gy = H * 0.66; c.smoke = []; c.debris = []; c.drips = [];
      c.puffs = [];
      for (let i = 0; i < 46; i++) { const a = rnd(0, Math.PI * 2), r = Math.sqrt(Math.random()); c.puffs.push({ kind: 'cap', ox: Math.cos(a) * r, oy: Math.sin(a) * r * 0.5, r: rnd(0.25, 0.5), ph: rnd(0, 6) }); }
      for (let i = 0; i < 22; i++) c.puffs.push({ kind: 'stem', f: i / 22, ox: rnd(-0.12, 0.12), r: rnd(0.12, 0.2), ph: rnd(0, 6) });
      for (let i = 0; i < 26; i++) { const a = rnd(0, Math.PI * 2); c.puffs.push({ kind: 'skirt', ox: Math.cos(a), oy: Math.sin(a) * 0.18, r: rnd(0.12, 0.25), ph: rnd(0, 6) }); }
      c.signs = Array.from({ length: 7 }, () => ({ x: rnd(0.05, 0.95) * W, y: rnd(0.08, 0.92) * H, r: rnd(18, 40), vr: rnd(-0.02, 0.02), vy: rnd(-0.25, -0.05), t0: rnd(1700, 2800) }));
      for (let i = 0; i < 46; i++) c.drips.push({ x: rnd(0, W), len: 0, max: rnd(40, H * 0.5), v: rnd(0.4, 2.2), w: rnd(3, 9), t0: rnd(1600, 3200) });
    },
    trefoil(ctx, x, y, r, rot, a) {
      ctx.save(); ctx.translate(x, y); ctx.rotate(rot); ctx.globalAlpha = a;
      ctx.fillStyle = '#E8FF3A'; ctx.beginPath(); ctx.arc(0, 0, r, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = '#151a05';
      for (let i = 0; i < 3; i++) { const s = (i * Math.PI * 2) / 3 - Math.PI / 2 - Math.PI / 6; ctx.beginPath(); ctx.moveTo(0, 0); ctx.arc(0, 0, r * 0.85, s, s + Math.PI / 3); ctx.closePath(); ctx.fill(); }
      ctx.fillStyle = '#E8FF3A'; ctx.beginPath(); ctx.arc(0, 0, r * 0.26, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = '#151a05'; ctx.beginPath(); ctx.arc(0, 0, r * 0.16, 0, Math.PI * 2); ctx.fill();
      ctx.restore();
    },
    draw(c, t) {
      const { W, H, gx, gy } = c;
      const hit = 1300;
      if (t < hit) {
        // incoming: red alarm vignette and a missile with a smoke trail
        const blink = 0.5 + 0.5 * Math.sin(t / 90);
        g.fillStyle = `rgba(10,0,0,${0.55 * ease(t / 600)})`; g.fillRect(0, 0, W, H);
        const v = g.createRadialGradient(W / 2, H / 2, Math.min(W, H) * 0.3, W / 2, H / 2, Math.max(W, H) * 0.75);
        v.addColorStop(0, 'rgba(255,0,0,0)'); v.addColorStop(1, `rgba(255,30,30,${0.45 * blink})`);
        g.fillStyle = v; g.fillRect(0, 0, W, H);
        g.font = '900 22px monospace'; g.textAlign = 'center'; g.fillStyle = `rgba(255,80,80,${blink})`; g.fillText('⚠  INCOMING  ⚠', W / 2, 60);
        const k = easeIn(t / hit), my = lerp(-120, gy, k), mx = gx + Math.sin(t / 200) * 3 * (1 - k);
        c.smoke.push({ x: mx + rnd(-4, 4), y: my - 40, r: rnd(5, 9), life: 900 });
        for (const s of c.smoke) { s.r += 0.25; s.life -= 16; g.fillStyle = `rgba(160,160,160,${Math.max(0, s.life / 900) * 0.5})`; g.beginPath(); g.arc(s.x, s.y, s.r, 0, Math.PI * 2); g.fill(); }
        c.smoke = c.smoke.filter((s) => s.life > 0);
        this.missile(g, mx, my, t);
        return;
      }
      const T = t - hit;
      if (!c.boomed) {
        c.boomed = true; quake();
        document.documentElement.classList.add('ax-rad');
        for (let i = 0; i < 90; i++) { const a = rnd(Math.PI, Math.PI * 2), v = rnd(3, 14); c.debris.push({ x: gx, y: gy, vx: Math.cos(a) * v, vy: Math.sin(a) * v, life: rnd(600, 1400), s: rnd(2, 6) }); }
      }
      // the radioactive world: a sickly green tint over the launcher with noise and scanlines
      g.fillStyle = `rgba(16,40,4,${0.72 * ease(T / 900)})`; g.fillRect(0, 0, W, H);
      const rad = g.createRadialGradient(gx, gy, 10, gx, gy, Math.max(W, H));
      rad.addColorStop(0, `rgba(141,255,58,${0.35 * ease(T / 1200)})`); rad.addColorStop(1, 'rgba(141,255,58,0)');
      g.fillStyle = rad; g.fillRect(0, 0, W, H);
      for (let i = 0; i < 6; i++) if (Math.random() < 0.35) { g.fillStyle = `rgba(200,255,106,${rnd(0.03, 0.12)})`; g.fillRect(0, rnd(0, H), W, rnd(1, 6)); }
      // shockwaves
      for (const [d, col] of [[0, '#ffffff'], [140, '#C8FF6A'], [300, '#8DFF3A']]) {
        const k = (T - d) / 1300;
        if (k > 0 && k < 1) { g.strokeStyle = col; g.globalAlpha = 1 - k; g.lineWidth = 14 * (1 - k) + 1; g.beginPath(); g.ellipse(gx, gy, k * W * 0.9, k * W * 0.25, 0, 0, Math.PI * 2); g.stroke(); }
      }
      g.globalAlpha = 1;
      // the mushroom cloud
      const rise = ease(T / 2000), fade = t > c.reveal ? Math.max(0.45, 1 - (t - c.reveal) / 1500) : 1;
      const capY = lerp(gy, H * 0.26, rise), capR = lerp(30, Math.min(W * 0.2, H * 0.24), ease(T / 1600)), toxic = ease((T - 300) / 1800);
      const fire = (a) => `rgba(${Math.round(lerp(255, 141, toxic))},${Math.round(lerp(190, 255, toxic))},${Math.round(lerp(60, 58, toxic))},${a})`;
      const smoke = (a) => `rgba(${Math.round(lerp(120, 40, toxic))},${Math.round(lerp(70, 90, toxic))},${Math.round(lerp(40, 20, toxic))},${a})`;
      g.globalAlpha = fade;
      for (const p of c.puffs) {
        let x, y, r;
        if (p.kind === 'cap') { x = gx + p.ox * capR * 1.1 + Math.sin(T / 500 + p.ph) * 4; y = capY + p.oy * capR; r = p.r * capR; }
        else if (p.kind === 'stem') { if (p.f > rise) continue; x = gx + p.ox * capR + Math.sin(T / 400 + p.ph) * 3; y = lerp(gy, capY, p.f); r = p.r * capR * (1 + (1 - p.f) * 0.4); }
        else { const k = ease(T / 1500); x = gx + p.ox * capR * 2.2 * k; y = gy + p.oy * capR * 2 * k; r = p.r * capR * k; }
        const gr = g.createRadialGradient(x - r * 0.3, y - r * 0.3, 1, x, y, r);
        gr.addColorStop(0, fire(0.95)); gr.addColorStop(0.55, smoke(0.85)); gr.addColorStop(1, smoke(0));
        g.fillStyle = gr; g.beginPath(); g.arc(x, y, r, 0, Math.PI * 2); g.fill();
      }
      g.globalAlpha = 1;
      for (const d of c.debris) { d.vy += 0.25; d.x += d.vx; d.y += d.vy; d.life -= 16; g.fillStyle = d.life > 600 ? '#fff3a0' : '#4a5a20'; g.fillRect(d.x, d.y, d.s, d.s); }
      c.debris = c.debris.filter((d) => d.life > 0);
      // radiation signs and acid dripping down from the top of the launcher
      for (const s of c.signs) {
        if (t < s.t0) continue;
        s.y += s.vy; s.rot = (s.rot || 0) + s.vr;
        this.trefoil(g, s.x, s.y, s.r * back((t - s.t0) / 500), s.rot, 0.75);
      }
      g.shadowColor = '#8DFF3A'; g.shadowBlur = 12;
      for (const d of c.drips) {
        if (t < d.t0) continue;
        d.len = Math.min(d.max, d.len + d.v);
        const gr = g.createLinearGradient(0, 0, 0, d.len);
        gr.addColorStop(0, 'rgba(141,255,58,0.95)'); gr.addColorStop(1, 'rgba(200,255,106,0.95)');
        g.fillStyle = gr; g.fillRect(d.x - d.w / 2, 0, d.w, d.len);
        g.beginPath(); g.arc(d.x, d.len, d.w * 0.85, 0, Math.PI * 2); g.fill();
      }
      g.shadowBlur = 0;
      // the flash itself
      if (T < 900) { g.fillStyle = `rgba(255,255,240,${1 - T / 900})`; g.fillRect(0, 0, W, H); }
    },
    missile(ctx, x, y, t) {
      ctx.save(); ctx.translate(x, y);
      ctx.fillStyle = '#ffb347'; ctx.globalAlpha = 0.6 + 0.4 * Math.random();
      ctx.beginPath(); ctx.moveTo(-8, -46); ctx.lineTo(0, -46 - rnd(20, 40)); ctx.lineTo(8, -46); ctx.fill();
      ctx.globalAlpha = 1;
      ctx.fillStyle = '#556b2f'; ctx.fillRect(-11, -46, 22, 46);
      ctx.fillStyle = '#ffcc00'; for (let i = 0; i < 3; i++) ctx.fillRect(-11, -36 + i * 9, 22, 4);
      ctx.fillStyle = '#3d4d20'; ctx.beginPath(); ctx.moveTo(-11, -46); ctx.lineTo(-22, -54); ctx.lineTo(-11, -32); ctx.fill();
      ctx.beginPath(); ctx.moveTo(11, -46); ctx.lineTo(22, -54); ctx.lineTo(11, -32); ctx.fill();
      ctx.fillStyle = '#8DFF3A'; ctx.beginPath(); ctx.moveTo(-11, 0); ctx.quadraticCurveTo(0, 30, 11, 0); ctx.fill();
      this.trefoil(ctx, 0, -22, 7, 0, 1);
      ctx.restore();
    },
    onReveal(c) { quake(); },
  };

  // ===================================================================== Demon
  const demon = {
    reveal: 4500, sfx: 'demonfx',
    init(c) {
      const { W, H } = c;
      const quakes = [300, 900, 1400, 1800, 2150, 2450];
      c.quakes = quakes.slice();
      c.cracks = [];
      const cx = W / 2, cy = H * 0.45, far = Math.hypot(W, H);
      const crack = (x, y, ang, steps, w, t0, depth) => {
        const pts = [[x, y]];
        for (let i = 0; i < steps; i++) {
          ang += rnd(-0.3, 0.3);
          const L = rnd(40, 80);
          x += Math.cos(ang) * L; y += Math.sin(ang) * L;
          pts.push([x, y]);
          if (depth > 0 && i > 1 && Math.random() < 0.12) crack(x, y, ang + (Math.random() < 0.5 ? 1 : -1) * rnd(0.6, 1.1), Math.max(2, (steps - i) * 0.4) | 0, w * 0.6, t0 + i * 22, depth - 1);
          if (x < -60 || x > W + 60 || y < -60 || y > H + 60) break;
        }
        c.cracks.push({ pts, w, t0, dur: 260 + pts.length * 18 });
        return pts;
      };
      // the first quake splits the launcher from the middle, every later one adds a couple of cracks off the existing ones
      const roots = [];
      quakes.forEach((q, i) => {
        const n = i === 0 ? 5 : 2;
        for (let k = 0; k < n; k++) {
          const from = i === 0 || !roots.length ? [cx, cy] : (() => { const r = roots[(Math.random() * roots.length) | 0]; return r[(1 + Math.random() * (r.length - 2)) | 0] || r[0]; })();
          const ang = i === 0 ? (k / n) * Math.PI * 2 + rnd(-0.3, 0.3) : rnd(0, Math.PI * 2);
          roots.push(crack(from[0], from[1], ang, Math.ceil(far / 55), 4.5 - i * 0.4, q, 1));
        }
      });
      c.lava = []; c.embers = [];
      // hell, painted once: a burning sky, black crags and a lava sea
      const d = devicePixelRatio || 1;
      c.hell = offscreen(W * d, H * d);
      const h = c.hell.getContext('2d');
      h.scale(d, d);
      const sky = h.createLinearGradient(0, 0, 0, H);
      sky.addColorStop(0, '#120000'); sky.addColorStop(0.45, '#5a0800'); sky.addColorStop(0.75, '#c42a00'); sky.addColorStop(1, '#ff8a00');
      h.fillStyle = sky; h.fillRect(0, 0, W, H);
      const moon = h.createRadialGradient(W * 0.5, H * 0.3, 10, W * 0.5, H * 0.3, H * 0.28);
      moon.addColorStop(0, 'rgba(255,90,42,0.95)'); moon.addColorStop(0.4, 'rgba(180,20,0,0.6)'); moon.addColorStop(1, 'rgba(120,0,0,0)');
      h.fillStyle = moon; h.fillRect(0, 0, W, H);
      const crags = (base, amp, col, step) => {
        h.fillStyle = col; h.beginPath(); h.moveTo(0, H);
        for (let x = 0; x <= W + step; x += step) h.lineTo(x, base - Math.abs(Math.sin(x * 0.013 + base)) * amp - rnd(0, amp * 0.5));
        h.lineTo(W, H); h.closePath(); h.fill();
      };
      crags(H * 0.62, H * 0.22, '#2a0300', 34);
      crags(H * 0.72, H * 0.16, '#160100', 24);
      const sea = h.createLinearGradient(0, H * 0.78, 0, H);
      sea.addColorStop(0, '#ff5a00'); sea.addColorStop(0.4, '#ffb000'); sea.addColorStop(1, '#ff3a00');
      h.fillStyle = sea; h.fillRect(0, H * 0.8, W, H * 0.2);
      for (let i = 0; i < 70; i++) { h.fillStyle = `rgba(255,240,150,${rnd(0.2, 0.6)})`; h.fillRect(rnd(0, W), rnd(H * 0.81, H), rnd(10, 60), rnd(1, 3)); }
      // spikes / pillars in silhouette
      for (let i = 0; i < 9; i++) { const x = rnd(0, W), w = rnd(14, 34), top = rnd(H * 0.35, H * 0.62); h.fillStyle = '#0d0000'; h.beginPath(); h.moveTo(x - w, H * 0.82); h.lineTo(x, top); h.lineTo(x + w, H * 0.82); h.fill(); }
      c.mask = offscreen(W * d, H * d);
      c.mg = c.mask.getContext('2d');
      c.mg.setTransform(d, 0, 0, d, 0, 0);
    },
    path(ctx, cr, k) {
      const n = cr.pts.length - 1, upto = n * k, whole = Math.floor(upto);
      ctx.beginPath(); ctx.moveTo(cr.pts[0][0], cr.pts[0][1]);
      for (let i = 1; i <= whole; i++) ctx.lineTo(cr.pts[i][0], cr.pts[i][1]);
      if (whole < n) { const [x0, y0] = cr.pts[whole], [x1, y1] = cr.pts[whole + 1], f = upto - whole; ctx.lineTo(lerp(x0, x1, f), lerp(y0, y1, f)); }
    },
    draw(c, t) {
      const { W, H } = c;
      while (c.quakes.length && t >= c.quakes[0]) { c.quakes.shift(); quake(); }
      if (t > 900) document.documentElement.classList.add('ax-hell');
      g.fillStyle = `rgba(14,0,0,${0.62 * ease(t / 2400)})`; g.fillRect(0, 0, W, H);
      const open = ease((t - 3000) / 1300);
      // hell, seen through the widening cracks
      if (open >= 1) g.drawImage(c.hell, 0, 0, W, H);
      else if (open > 0) {
        const m = c.mg;
        m.globalCompositeOperation = 'source-over';
        m.clearRect(0, 0, W, H);
        m.lineCap = 'round'; m.lineJoin = 'round'; m.strokeStyle = '#fff';
        for (const cr of c.cracks) { m.lineWidth = cr.w * 3 + open * open * Math.max(W, H) * 0.55; this.path(m, cr, 1); m.stroke(); }
        m.globalCompositeOperation = 'source-in';
        m.drawImage(c.hell, 0, 0, W, H);
        g.drawImage(c.mask, 0, 0, W, H);
      }
      // the glowing cracks (they melt away once hell is open)
      g.lineCap = 'round'; g.lineJoin = 'round';
      const heat = 0.7 + 0.3 * Math.sin(t / 120);
      for (const cr of c.cracks) {
        if (t < cr.t0 || open >= 1) continue;
        const k = ease((t - cr.t0) / cr.dur), w = cr.w * (1 + ease((t - 1800) / 1500) * 1.6);
        g.shadowColor = '#ff4a00'; g.shadowBlur = 22;
        g.strokeStyle = `rgba(255,${Math.round(90 + 60 * heat)},0,${1 - open})`; g.lineWidth = w + 3; this.path(g, cr, k); g.stroke();
        g.shadowBlur = 0;
        g.strokeStyle = `rgba(255,243,192,${1 - open})`; g.lineWidth = Math.max(1, w * 0.35); g.stroke();
        // lava pours out of the finished cracks
        if (k >= 1 && t > 1900 && t < 3800 && Math.random() < 0.12 && c.lava.length < 90) {
          const p = cr.pts[(Math.random() * cr.pts.length) | 0];
          c.lava.push({ x: p[0], y: p[1], vx: rnd(-0.4, 0.4), vy: rnd(0, 1), r: rnd(3, 7), trail: [] });
        }
      }
      for (const l of c.lava) {
        l.vy = Math.min(l.vy + 0.12, 7); l.x += l.vx; l.y += l.vy;
        l.trail.push([l.x, l.y]); if (l.trail.length > 14) l.trail.shift();
        g.strokeStyle = '#ff6a00'; g.lineWidth = l.r * 1.4; g.shadowColor = '#ff4a00'; g.shadowBlur = 14;
        g.beginPath(); l.trail.forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y))); g.stroke();
        g.fillStyle = '#ffd36a'; g.beginPath(); g.arc(l.x, l.y, l.r, 0, Math.PI * 2); g.fill();
        g.shadowBlur = 0;
      }
      c.lava = c.lava.filter((l) => l.y < H + 40);
      // fire and embers rising out of hell
      if (t > 2800) {
        for (let i = 0; i < (open > 0.5 ? 5 : 2); i++) c.embers.push({ x: rnd(0, W), y: H + 10, vx: rnd(-0.6, 0.6), vy: rnd(-4.5, -1.5), life: rnd(900, 2200), s: rnd(2, 5), max: 2200 });
      }
      for (const e of c.embers) {
        e.x += e.vx + Math.sin((t + e.y) / 200) * 0.6; e.y += e.vy; e.life -= 16;
        const a = Math.max(0, e.life / e.max);
        g.fillStyle = `rgba(255,${Math.round(120 + 120 * a)},${Math.round(40 * a)},${a})`;
        g.fillRect(e.x, e.y, e.s, e.s);
      }
      c.embers = c.embers.filter((e) => e.life > 0 && e.y > -10);
      if (t > c.reveal) {
        const fl = g.createRadialGradient(W / 2, H * 0.45, 10, W / 2, H * 0.45, Math.min(W, H) * 0.45);
        fl.addColorStop(0, `rgba(255,90,42,${0.45 * ease((t - c.reveal) / 600)})`); fl.addColorStop(1, 'rgba(255,90,42,0)');
        g.fillStyle = fl; g.fillRect(0, 0, W, H);
      }
    },
    onReveal(c) {
      quake();
      for (let i = 0; i < 120; i++) c.embers.push({ x: c.W / 2 + rnd(-40, 40), y: c.H * 0.45, vx: rnd(-6, 6), vy: rnd(-8, 2), life: rnd(800, 1800), s: rnd(2, 6), max: 1800 });
    },
  };

  function rr(ctx, x, y, w, h, r) {
    ctx.beginPath(); ctx.moveTo(x + r, y); ctx.arcTo(x + w, y, x + w, y + h, r); ctx.arcTo(x + w, y + h, x, y + h, r);
    ctx.arcTo(x, y + h, x, y, r); ctx.arcTo(x, y, x + w, y, r); ctx.closePath();
  }

  const SCENES = { blossom, tech, acid, demon };
  const COLORS = { blossom: '#FF8FBB', tech: '#4FE3FF', acid: '#8DFF3A', demon: '#FF5A2A' };

  function frame(now) {
    const c = cur;
    if (!c) return;
    const t = now - c.start;
    g.setTransform(devicePixelRatio || 1, 0, 0, devicePixelRatio || 1, 0, 0);
    g.clearRect(0, 0, c.W, c.H);
    c.scene.draw(c, t);
    if (!c.revealed && t >= c.reveal) {
      c.revealed = true;
      if (c.scene.onReveal) c.scene.onReveal(c);
      const st = root.querySelector('.ax-stage');
      [['.ax-item', 0], ['.ax-kicker', 250], ['.ax-title', 400], ['.ax-sub', 600], ['.ax-chips', 750]].forEach(([s, d]) => setTimeout(() => cur === c && st.querySelector(s).classList.add('in'), d));
      setTimeout(() => { if (cur === c) { c.closable = true; st.querySelector('.ax-hint').classList.add('in'); } }, 1200);
      setTimeout(() => cur === c && close(), 16000);
    }
    raf = requestAnimationFrame(frame);
  }

  function play(kind, o = {}) {
    if (!root) build();
    if (cur) close();
    cancelAnimationFrame(raf);
    const scene = SCENES[kind] || SCENES.blossom;
    root.hidden = false;
    root.className = `open k-${kind}`;
    root.style.setProperty('--ac', o.color || COLORS[kind] || '#B98CFF');
    const st = root.querySelector('.ax-stage');
    for (const el of st.children) el.classList.remove('in');
    st.querySelector('.ax-kicker').textContent = o.kicker || '';
    const item = st.querySelector('.ax-item');
    item.innerHTML = '<i class="ax-halo"></i>';
    if (o.item) item.append(o.item);
    st.querySelector('.ax-title').textContent = o.title || '';
    st.querySelector('.ax-sub').textContent = o.sub || '';
    st.querySelector('.ax-chips').innerHTML = (o.chips || []).map((c) => `<span>${String(c).replace(/[&<>"]/g, (m) => `&#${m.charCodeAt(0)};`)}</span>`).join('');
    size();
    document.documentElement.classList.remove(...HTML_FX);
    document.documentElement.classList.add('ax-dim');
    return new Promise((resolve) => {
      cur = { kind, o, scene, start: performance.now(), W: innerWidth, H: innerHeight, reveal: scene.reveal, closable: false, resolve };
      scene.init(cur);
      if (window.sfx && window.sfx.show) window.sfx.show(scene.sfx);
      raf = requestAnimationFrame(frame);
    });
  }

  window.apexFx = { play, colors: COLORS, active: () => Boolean(cur) };
})();
