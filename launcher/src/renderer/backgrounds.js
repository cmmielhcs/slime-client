/* Slime Client – 2.26: the launcher's animated background, picked in Settings → Background.
   Every look is drawn live on the #bg canvas behind the launcher and follows the accent colour (Settings → Colors),
   so it also matches the seasonal looks. 'image' shows a picture of your own (kept only on this PC). */
(() => {
  const TAU = Math.PI * 2;
  const rnd = (a, b) => a + Math.random() * (b - a);
  const accent = () => (document.documentElement.style.getPropertyValue('--accent-rgb') || '124, 255, 107').trim();
  const alt = () => (document.documentElement.style.getPropertyValue('--accent-alt-rgb') || accent()).trim();
  const IMG_KEY = 'slime-bg-image';

  /**
   * The looks. Each: name, sub (one line for Settings), make(W, H) → its particles, draw(g, s, W, H, dt, t, mx, my).
   * W/H are CSS pixels; the canvas is already scaled for the screen.
   */
  const LOOKS = {
    slime: {
      name: 'Slime', sub: 'Floating slime cubes (default)',
      make: () => Array.from({ length: 38 }, () => ({ x: Math.random(), y: Math.random(), s: 3 + Math.random() * 9, v: 0.00008 + Math.random() * 0.00025, r: Math.random() * 6, vr: (Math.random() - 0.5) * 0.004, a: 0.05 + Math.random() * 0.16, d: 0.3 + Math.random() })),
      draw(g, s, W, H, dt, t, mx, my) {
        const c = accent(), k = dt * 60;
        for (const p of s) {
          p.y -= p.v * k; p.r += p.vr * k;
          if (p.y < -0.05) { p.y = 1.05; p.x = Math.random(); }
          g.save(); g.translate((p.x + mx * 0.02 * p.d) * W, (p.y + my * 0.02 * p.d) * H); g.rotate(p.r);
          g.fillStyle = `rgba(${c},${p.a})`; g.shadowColor = `rgba(${c},0.6)`; g.shadowBlur = p.s * 1.5;
          g.beginPath(); g.roundRect(-p.s / 2, -p.s / 2, p.s, p.s, p.s * 0.28); g.fill(); g.restore();
        }
      },
    },
    stars: {
      name: 'Starry Night', sub: 'Twinkling stars and shooting stars',
      make: () => ({ stars: Array.from({ length: 220 }, () => ({ x: Math.random(), y: Math.random(), r: rnd(0.3, 1.6), ph: rnd(0, TAU), sp: rnd(0.6, 2.4), d: rnd(0.2, 1) })), shoot: [], next: 0 }),
      draw(g, s, W, H, dt, t, mx, my) {
        const c = accent();
        for (const p of s.stars) {
          const a = 0.25 + 0.6 * (0.5 + 0.5 * Math.sin(t * p.sp + p.ph));
          g.fillStyle = p.r > 1.2 ? `rgba(${c},${a})` : `rgba(255,255,255,${a * 0.8})`;
          g.beginPath(); g.arc((p.x + mx * 0.015 * p.d) * W, (p.y + my * 0.015 * p.d) * H, p.r, 0, TAU); g.fill();
        }
        if (t > s.next) { s.next = t + rnd(2.5, 6); s.shoot.push({ x: rnd(0.1, 0.9) * W, y: rnd(0, 0.4) * H, vx: rnd(500, 800) * (Math.random() < 0.5 ? -1 : 1), vy: rnd(200, 350), life: 0.9 }); }
        for (const m of s.shoot) {
          m.x += m.vx * dt; m.y += m.vy * dt; m.life -= dt;
          const grad = g.createLinearGradient(m.x, m.y, m.x - m.vx * 0.12, m.y - m.vy * 0.12);
          grad.addColorStop(0, `rgba(255,255,255,${Math.max(0, m.life)})`); grad.addColorStop(1, 'rgba(255,255,255,0)');
          g.strokeStyle = grad; g.lineWidth = 2; g.beginPath(); g.moveTo(m.x, m.y); g.lineTo(m.x - m.vx * 0.12, m.y - m.vy * 0.12); g.stroke();
        }
        s.shoot = s.shoot.filter((m) => m.life > 0);
      },
    },
    aurora: {
      name: 'Aurora', sub: 'Northern lights waving across the sky',
      make: () => Array.from({ length: 4 }, (_, i) => ({ y: 0.18 + i * 0.1, amp: rnd(30, 70), f: rnd(1.2, 2.4), sp: rnd(0.15, 0.35), ph: rnd(0, TAU), alt: i % 2 })),
      draw(g, s, W, H, dt, t) {
        g.globalCompositeOperation = 'lighter';
        for (const b of s) {
          const c = b.alt ? alt() : accent();
          for (let x = 0; x <= W; x += 6) {
            const y = b.y * H + Math.sin((x / W) * TAU * b.f + t * b.sp + b.ph) * b.amp + Math.sin((x / W) * TAU * 3.1 + t * 0.5) * 12;
            const h = 120 + 60 * Math.sin(x * 0.01 + t * 0.7 + b.ph);
            const grad = g.createLinearGradient(0, y, 0, y + h);
            grad.addColorStop(0, `rgba(${c},0)`); grad.addColorStop(0.35, `rgba(${c},0.07)`); grad.addColorStop(1, `rgba(${c},0)`);
            g.fillStyle = grad; g.fillRect(x, y, 6, h);
          }
        }
        g.globalCompositeOperation = 'source-over';
      },
    },
    bubbles: {
      name: 'Bubbles', sub: 'Slime bubbles rising and popping',
      make: () => Array.from({ length: 34 }, () => ({ x: Math.random(), y: Math.random(), r: rnd(4, 22), v: rnd(12, 40), sw: rnd(0.5, 1.6), ph: rnd(0, TAU) })),
      draw(g, s, W, H, dt, t) {
        const c = accent();
        for (const b of s) {
          b.y -= (b.v * dt) / H;
          if (b.y < -0.05) { b.y = 1.05; b.x = Math.random(); b.r = rnd(4, 22); }
          const x = b.x * W + Math.sin(t * b.sw + b.ph) * 14, y = b.y * H;
          g.strokeStyle = `rgba(${c},0.32)`; g.lineWidth = 1.4;
          g.fillStyle = `rgba(${c},0.05)`;
          g.beginPath(); g.arc(x, y, b.r, 0, TAU); g.fill(); g.stroke();
          g.fillStyle = 'rgba(255,255,255,0.25)';
          g.beginPath(); g.arc(x - b.r * 0.35, y - b.r * 0.35, b.r * 0.18, 0, TAU); g.fill();
        }
      },
    },
    fireflies: {
      name: 'Fireflies', sub: 'Glowing lights drifting in the dark',
      make: () => Array.from({ length: 46 }, () => ({ x: Math.random(), y: Math.random(), a: rnd(0, TAU), v: rnd(8, 22), ph: rnd(0, TAU), sp: rnd(0.8, 2) })),
      draw(g, s, W, H, dt, t) {
        const c = accent();
        g.globalCompositeOperation = 'lighter';
        for (const f of s) {
          f.a += rnd(-1.5, 1.5) * dt;
          f.x = (f.x + (Math.cos(f.a) * f.v * dt) / W + 1) % 1; f.y = (f.y + (Math.sin(f.a) * f.v * dt) / H + 1) % 1;
          const glow = Math.max(0, Math.sin(t * f.sp + f.ph));
          const x = f.x * W, y = f.y * H, r = 14 * glow + 2;
          const grad = g.createRadialGradient(x, y, 0, x, y, r);
          grad.addColorStop(0, `rgba(${c},${0.7 * glow + 0.1})`); grad.addColorStop(1, `rgba(${c},0)`);
          g.fillStyle = grad; g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill();
        }
        g.globalCompositeOperation = 'source-over';
      },
    },
    rain: {
      name: 'Rain', sub: 'A calm rainy night',
      make: () => Array.from({ length: 160 }, () => ({ x: Math.random(), y: Math.random(), l: rnd(10, 26), v: rnd(500, 900), a: rnd(0.08, 0.3) })),
      draw(g, s, W, H, dt) {
        const c = accent();
        g.lineWidth = 1.2;
        for (const d of s) {
          d.y += (d.v * dt) / H; d.x += (d.v * 0.18 * dt) / W;
          if (d.y > 1.05) { d.y = -0.05; d.x = rnd(-0.2, 1); }
          const x = d.x * W, y = d.y * H;
          g.strokeStyle = `rgba(${c},${d.a})`;
          g.beginPath(); g.moveTo(x, y); g.lineTo(x - d.l * 0.18, y - d.l); g.stroke();
        }
      },
    },
    matrix: {
      name: 'Code Rain', sub: 'Falling glowing symbols',
      make: (W) => Array.from({ length: Math.ceil(W / 18) }, () => ({ y: rnd(-40, 0), v: rnd(6, 16), len: Math.floor(rnd(8, 24)) })),
      draw(g, s, W, H, dt) {
        const c = accent(), size = 16;
        g.font = `600 ${size - 2}px Consolas, monospace`; g.textAlign = 'center';
        s.forEach((col, i) => {
          col.y += col.v * dt;
          if ((col.y - col.len) * size > H) { col.y = rnd(-20, 0); col.v = rnd(6, 16); }
          for (let k = 0; k < col.len; k++) {
            const y = Math.floor(col.y - k) * size;
            if (y < -size || y > H + size) continue;
            const ch = String.fromCharCode(0x30a0 + ((i * 31 + Math.floor(col.y - k) * 17) % 90));
            g.fillStyle = k === 0 ? 'rgba(255,255,255,0.75)' : `rgba(${c},${0.42 * (1 - k / col.len)})`;
            g.fillText(ch, i * 18 + 9, y);
          }
        });
      },
    },
    synthwave: {
      name: 'Synthwave', sub: 'A neon grid racing to a retro sun',
      make: () => ({ off: 0 }),
      draw(g, s, W, H, dt, t) {
        const c = accent(), c2 = alt(), hz = H * 0.58;
        s.off = (s.off + dt * 0.6) % 1;
        // the sun with its stripes
        const sx = W / 2, sr = Math.min(W, H) * 0.17, sy = hz - sr * 0.35;
        const sg = g.createLinearGradient(0, sy - sr, 0, sy + sr);
        sg.addColorStop(0, `rgba(${c2},0.5)`); sg.addColorStop(1, `rgba(${c},0.35)`);
        g.save(); g.beginPath(); g.arc(sx, sy, sr, 0, TAU); g.clip(); g.fillStyle = sg; g.fillRect(sx - sr, sy - sr, sr * 2, sr * 2);
        for (let i = 0; i < 6; i++) { const y = sy + sr * (0.1 + i * 0.16); g.clearRect(sx - sr, y, sr * 2, 2 + i * 1.4); }
        g.restore();
        // the grid
        g.strokeStyle = `rgba(${c},0.32)`; g.lineWidth = 1.2;
        for (let i = -16; i <= 16; i++) { g.beginPath(); g.moveTo(W / 2 + i * 8, hz); g.lineTo(W / 2 + i * W * 0.14, H); g.stroke(); }
        for (let i = 0; i < 14; i++) {
          const z = (i + s.off) / 14, y = hz + (H - hz) * z * z;
          g.globalAlpha = z; g.beginPath(); g.moveTo(0, y); g.lineTo(W, y); g.stroke();
        }
        g.globalAlpha = 1;
        const hg = g.createLinearGradient(0, hz - 30, 0, hz + 10);
        hg.addColorStop(0, `rgba(${c},0)`); hg.addColorStop(1, `rgba(${c},0.25)`);
        g.fillStyle = hg; g.fillRect(0, hz - 30, W, 40);
      },
    },
    waves: {
      name: 'Ocean', sub: 'Slow layered waves',
      make: () => Array.from({ length: 5 }, (_, i) => ({ y: 0.6 + i * 0.07, amp: 18 + i * 6, f: 1 + i * 0.35, sp: 0.4 + i * 0.12, ph: rnd(0, TAU) })),
      draw(g, s, W, H, dt, t) {
        const c = accent();
        s.forEach((w, i) => {
          g.fillStyle = `rgba(${c},${0.04 + i * 0.025})`;
          g.beginPath(); g.moveTo(0, H);
          for (let x = 0; x <= W; x += 8) g.lineTo(x, w.y * H + Math.sin((x / W) * TAU * w.f + t * w.sp + w.ph) * w.amp);
          g.lineTo(W, H); g.closePath(); g.fill();
        });
      },
    },
    hexagons: {
      name: 'Hex Grid', sub: 'A honeycomb that pulses with light',
      make: () => ({}),
      draw(g, s, W, H, dt, t, mx, my) {
        const c = accent(), r = 26, w = Math.sqrt(3) * r;
        g.lineWidth = 1;
        for (let row = -1; row * r * 1.5 < H + r; row++) {
          for (let col = -1; col * w < W + w; col++) {
            const x = col * w + (row % 2 ? w / 2 : 0), y = row * r * 1.5;
            const d = Math.hypot(x / W - 0.5 - mx * 0.6, y / H - 0.5 - my * 0.6);
            const pulse = 0.5 + 0.5 * Math.sin(t * 1.4 - d * 9);
            g.strokeStyle = `rgba(${c},${0.04 + pulse * 0.12})`;
            g.beginPath();
            for (let k = 0; k < 6; k++) { const a = TAU / 6 * k + Math.PI / 6; g[k ? 'lineTo' : 'moveTo'](x + Math.cos(a) * r * 0.92, y + Math.sin(a) * r * 0.92); }
            g.closePath(); g.stroke();
          }
        }
      },
    },
    network: {
      name: 'Constellation', sub: 'Connected dots that follow your mouse',
      make: () => Array.from({ length: 70 }, () => ({ x: Math.random(), y: Math.random(), vx: rnd(-0.02, 0.02), vy: rnd(-0.02, 0.02) })),
      draw(g, s, W, H, dt, t, mx, my) {
        const c = accent(), px = (mx + 0.5) * W, py = (my + 0.5) * H;
        for (const p of s) { p.x = (p.x + p.vx * dt + 1) % 1; p.y = (p.y + p.vy * dt + 1) % 1; }
        g.lineWidth = 1;
        for (let i = 0; i < s.length; i++) {
          const a = s[i], ax = a.x * W, ay = a.y * H;
          for (let j = i + 1; j < s.length; j++) {
            const b = s[j], d = Math.hypot(ax - b.x * W, ay - b.y * H);
            if (d < 140) { g.strokeStyle = `rgba(${c},${0.18 * (1 - d / 140)})`; g.beginPath(); g.moveTo(ax, ay); g.lineTo(b.x * W, b.y * H); g.stroke(); }
          }
          const dm = Math.hypot(ax - px, ay - py);
          if (dm < 180) { g.strokeStyle = `rgba(${c},${0.3 * (1 - dm / 180)})`; g.beginPath(); g.moveTo(ax, ay); g.lineTo(px, py); g.stroke(); }
          g.fillStyle = `rgba(${c},0.55)`; g.beginPath(); g.arc(ax, ay, 1.8, 0, TAU); g.fill();
        }
      },
    },
    sakura: {
      name: 'Cherry Blossom', sub: 'Pink petals drifting down',
      make: () => Array.from({ length: 40 }, () => ({ x: Math.random(), y: Math.random(), r: rnd(3, 7), v: rnd(20, 50), sw: rnd(0.6, 1.6), ph: rnd(0, TAU), rot: rnd(0, TAU), vr: rnd(-1.5, 1.5), c: ['#FFB7D5', '#FF9EC7', '#FFD6E8', '#FFFFFF'][Math.floor(rnd(0, 4))] })),
      draw(g, s, W, H, dt, t) {
        for (const p of s) {
          p.y += (p.v * dt) / H; p.rot += p.vr * dt;
          if (p.y > 1.05) { p.y = -0.05; p.x = Math.random(); }
          g.save(); g.translate(p.x * W + Math.sin(t * p.sw + p.ph) * 30, p.y * H); g.rotate(p.rot);
          g.globalAlpha = 0.75; g.fillStyle = p.c;
          g.beginPath(); g.ellipse(0, 0, p.r, p.r * 0.55, 0, 0, TAU); g.fill(); g.restore();
        }
        g.globalAlpha = 1;
      },
    },
    snow: {
      name: 'Snowfall', sub: 'Gentle snow, all year round',
      make: () => Array.from({ length: 140 }, () => ({ x: Math.random(), y: Math.random(), r: rnd(0.8, 3.2), v: rnd(18, 55), sw: rnd(0.4, 1.4), ph: rnd(0, TAU), a: rnd(0.3, 0.85) })),
      draw(g, s, W, H, dt, t) {
        g.fillStyle = '#FFFFFF';
        for (const p of s) {
          p.y += (p.v * dt) / H;
          if (p.y > 1.02) { p.y = -0.02; p.x = Math.random(); }
          g.globalAlpha = p.a; g.beginPath(); g.arc(p.x * W + Math.sin(t * p.sw + p.ph) * 12, p.y * H, p.r, 0, TAU); g.fill();
        }
        g.globalAlpha = 1;
      },
    },
    blocks: {
      name: 'Blocks', sub: 'Pixel blocks tumbling through space',
      make: () => Array.from({ length: 22 }, () => ({ x: Math.random(), y: Math.random(), s: rnd(14, 34), v: rnd(8, 24), r: rnd(0, TAU), vr: rnd(-0.5, 0.5), kind: Math.floor(rnd(0, 4)) })),
      draw(g, s, W, H, dt) {
        const c = accent();
        const KINDS = [[`rgba(${c},0.55)`, `rgba(${c},0.3)`], ['rgba(122,82,48,0.45)', 'rgba(94,186,64,0.5)'], ['rgba(130,130,130,0.4)', 'rgba(160,160,160,0.4)'], ['rgba(70,200,230,0.4)', 'rgba(160,240,255,0.45)']];
        for (const b of s) {
          b.y -= (b.v * dt) / H; b.r += b.vr * dt;
          if (b.y < -0.08) { b.y = 1.08; b.x = Math.random(); }
          const [body, top] = KINDS[b.kind], n = 4, px = b.s / n;
          g.save(); g.translate(b.x * W, b.y * H); g.rotate(b.r);
          for (let i = 0; i < n; i++) for (let j = 0; j < n; j++) {
            g.fillStyle = j === 0 ? top : body;
            g.globalAlpha = 0.75 + (((i * 7 + j * 3) % 5) / 5) * 0.25;
            g.fillRect(-b.s / 2 + i * px, -b.s / 2 + j * px, px + 0.5, px + 0.5);
          }
          g.restore();
        }
        g.globalAlpha = 1;
      },
    },
    nebula: {
      name: 'Nebula', sub: 'Slow swirling colour clouds',
      make: () => Array.from({ length: 6 }, (_, i) => ({ x: Math.random(), y: Math.random(), r: rnd(0.25, 0.45), sp: rnd(0.03, 0.08), ph: rnd(0, TAU), alt: i % 2 })),
      draw(g, s, W, H, dt, t) {
        g.globalCompositeOperation = 'lighter';
        for (const n of s) {
          const x = (n.x + Math.sin(t * n.sp + n.ph) * 0.12) * W, y = (n.y + Math.cos(t * n.sp * 0.8 + n.ph) * 0.1) * H, r = n.r * Math.max(W, H);
          const grad = g.createRadialGradient(x, y, 0, x, y, r);
          grad.addColorStop(0, `rgba(${n.alt ? alt() : accent()},0.14)`); grad.addColorStop(1, 'rgba(0,0,0,0)');
          g.fillStyle = grad; g.fillRect(0, 0, W, H);
        }
        g.globalCompositeOperation = 'source-over';
      },
    },
    none: { name: 'Plain', sub: 'Just your background colour', make: () => null, draw() {} },
    image: { name: 'Your picture', sub: 'Any picture from your PC', make: () => null, draw() {} },
  };
  const ORDER = ['slime', 'stars', 'aurora', 'nebula', 'bubbles', 'fireflies', 'rain', 'snow', 'sakura', 'matrix', 'synthwave', 'waves', 'hexagons', 'network', 'blocks', 'none', 'image'];

  // ===================================================================== 2.36: Interactive (Slime+) – they move with your music
  /**
   * The sound your PC plays right now (Spotify, YouTube, a game …), analysed live: level, bass/mid/high, beat (1 on a
   * beat, then fading) and music (0 = quiet … 1 = music is playing). Nothing is recorded, saved or sent.
   */
  const A = { level: 0, bass: 0, mid: 0, high: 0, beat: 0, beats: 0, bpm: 0, pulse: 0, music: 0, freq: new Uint8Array(256), wave: new Uint8Array(512).fill(128), on: false, err: null };
  const audio = { want: false, live: false, off: null, frame: null, at: 0, avgBass: 0, loud: 0, quiet: 9, lastBeat: 0 };
  // the frames come from a small helper in the launcher (main/loopback.js), not from Chromium
  function audioStart() {
    if (audio.live || !(window.slime && slime.pcSound)) return;
    audio.live = true;
    if (!audio.off) audio.off = slime.pcSound.onFrame((f) => {
      if (f.err) { A.err = f.err; return; }
      if (f.ready) { A.on = true; A.err = null; return; }
      if (f.freq) {
        audio.frame = f; audio.at = performance.now(); A.on = true;
        // beats are counted the moment they arrive (not on the next picture), so the tempo is exact
        const now = performance.now() / 1000;
        if (!audio.ivs) { audio.ivs = []; audio.period = 0; audio.missed = 0; audio.hb = null; }
        if (audio.hb !== null && f.beats > audio.hb) onBeat(now, Math.max(0.6, f.strength), true);
        audio.hb = f.beats;
      }
    });
    slime.pcSound.watch(true);
  }
  function audioStop() {
    if (!audio.live) return;
    audio.live = false; A.on = false; audio.frame = null;
    slime.pcSound.watch(false);
  }
  /** A beat: from the helper, or – once the tempo is known – filled in when one was missed. */
  function onBeat(now, strength, real) {
    A.beats++;
    A.beat = Math.max(A.beat, strength);
    if (real) {
      const iv = now - audio.lastBeat;
      if (iv > 0.26 && iv < 1.25) { audio.ivs.push(iv); if (audio.ivs.length > 12) audio.ivs.shift(); }
      else if (iv >= 1.25) audio.ivs.length = 0;
      audio.lastBeat = now; audio.missed = 0;
      // the tempo: the middle of the recent gaps, if they agree
      if (audio.ivs.length >= 4) {
        const v = audio.ivs.slice().sort((a, b) => a - b), med = v[v.length >> 1];
        const close = audio.ivs.filter((x) => Math.abs(x - med) < med * 0.12 || Math.abs(x - med * 2) < med * 0.2).length;
        audio.period = close >= audio.ivs.length * 0.6 ? med : 0;
      }
    } else { audio.lastBeat += audio.period; audio.missed++; }
  }
  function audioTick(dt, now) {
    // real time for the counters (a hidden or slow window must not stretch them)
    const rt = audio.t ? Math.min(1, Math.max(0, now - audio.t)) : dt;
    audio.t = now;
    if (!audio.ivs) { audio.ivs = []; audio.period = 0; audio.missed = 0; audio.hb = null; }
    const fr = audio.frame && performance.now() - audio.at < 600 ? audio.frame : null;
    A.beat *= Math.exp(-rt * 7);
    const sound = Boolean(fr && fr.sound);
    if (fr) {
      A.freq.set(fr.freq.subarray ? fr.freq.subarray(0, 256) : fr.freq.slice(0, 256));
      for (let i = 0; i < 512; i++) A.wave[i] = fr.wave[i >> 2] === undefined ? 128 : fr.wave[i >> 2];
    } else { A.freq.fill(0); A.wave.fill(128); }
    const band = (a, b) => { let s = 0; for (let i = a; i < b; i++) s += A.freq[i]; return s / (b - a) / 255; };
    // levels from the helper are already scaled to how loud your PC plays: quiet music moves things just as much
    const lv = fr ? fr.level : 0, bs = fr ? fr.bass : 0;
    A.level += (lv - A.level) * Math.min(1, rt * (lv > A.level ? 20 : 6));
    A.bass += (bs - A.bass) * Math.min(1, rt * (bs > A.bass ? 30 : 8));
    A.mid += (band(6, 48) - A.mid) * Math.min(1, rt * 14); A.high += (band(48, 200) - A.high) * Math.min(1, rt * 14);
    // music: sound for a moment – or Spotify (any player) says it plays; quiet again ~1.5 s after it stops
    const playing = NP.playing && npOn;
    if (sound) { audio.loud += rt; audio.quiet = 0; } else { audio.quiet += rt; if (audio.quiet > 0.3) audio.loud = 0; }
    const target = audio.loud > 0.25 || (playing && audio.quiet < 4) ? 1 : audio.quiet > 1.5 ? 0 : A.music > 0.5 ? 1 : 0;
    A.music += (target - A.music) * Math.min(1, rt * (target ? 4 : 1.2));
    // missed a beat? with a steady tempo it is filled in (at most two in a row)
    const P = audio.period;
    if (P && sound && audio.missed < 2 && now - audio.lastBeat > P * 1.18) onBeat(now, 0.55, false);
    A.bpm = P && sound ? Math.round(60 / P) : 0;
    // a pulse on the tempo, for looks that breathe with it
    A.pulse = P && sound ? Math.exp(-(((now - audio.lastBeat) % P) / P) * 5) : A.beat;
  }
  /** Made-up music for the tiles in Settings, so you can see what each look does with sound. */
  function fakeAudio(t) {
    const f = new Uint8Array(256), w = new Uint8Array(512), b = Math.pow(0.5 + 0.5 * Math.sin(t * 7.5), 4);
    for (let i = 0; i < 256; i++) f[i] = Math.max(0, 230 - i * 1.1 + Math.sin(i * 0.4 + t * 5) * 30 + (i < 8 ? b * 40 : 0));
    for (let i = 0; i < 512; i++) w[i] = 128 + Math.sin(i * 0.09 + t * 9) * 40 * (0.6 + b) + Math.sin(i * 0.37) * 14;
    return { level: 0.55 + b * 0.3, bass: 0.5 + b * 0.4, mid: 0.5, high: 0.4, beat: b, beats: Math.floor(t * 2.4), bpm: 144, pulse: b, music: 1, freq: f, wave: w, on: true };
  }
  const mixC = (k) => `rgba(${k},`; // 'rgba(r, g, b,' – finish with the alpha
  const INTERACTIVE = {
    beatorb: {
      name: 'Bass Orb', sub: 'A slime orb that bounces to the bass',
      make: () => ({ rings: [], lb: 0, blobs: Array.from({ length: 9 }, (_, i) => ({ a: (i / 9) * TAU, ph: rnd(0, TAU), sp: rnd(0.4, 1) })) }),
      draw(g, s, W, H, dt, t, mx, my, a) {
        const c = accent(), c2 = alt(), cx = W / 2 + mx * 30, cy = H / 2 + my * 30, R = Math.min(W, H) * (0.13 + a.bass * 0.06 * a.music + a.beat * 0.03 * a.music);
        if (a.beats !== s.lb) { s.lb = a.beats; if (a.music > 0.3) s.rings.push({ r: R, life: 1 }); }
        if (a.music < 0.3 && t > (s.next || 0)) { s.next = t + 3.2; s.rings.push({ r: R, life: 0.45 }); }
        g.globalCompositeOperation = 'lighter';
        for (const r of s.rings) {
          r.r += dt * (220 + 260 * a.level); r.life -= dt * 0.55;
          g.strokeStyle = mixC(r.life > 0.6 ? c2 : c) + `${Math.max(0, r.life) * 0.5})`; g.lineWidth = 2 + r.life * 5;
          g.beginPath(); g.arc(cx, cy, r.r, 0, TAU); g.stroke();
        }
        s.rings = s.rings.filter((r) => r.life > 0);
        const glow = g.createRadialGradient(cx, cy, 0, cx, cy, R * 3.2);
        glow.addColorStop(0, mixC(c) + `${0.18 + a.level * 0.25})`); glow.addColorStop(1, mixC(c) + '0)');
        g.fillStyle = glow; g.fillRect(0, 0, W, H);
        // the wobbly slime body
        g.beginPath();
        for (let i = 0; i <= 64; i++) {
          const ang = (i / 64) * TAU; let k = 1 + Math.sin(t * 0.9 + ang * 3) * 0.04;
          for (const b of s.blobs) k += Math.cos(ang - b.a - t * b.sp * 0.3) * 0.03 * Math.sin(t * b.sp + b.ph);
          const fi = Math.floor((i % 32) * 2 + 2); k += (a.freq[fi] / 255) * 0.22 * a.music;
          const x = cx + Math.cos(ang) * R * k, y = cy + Math.sin(ang) * R * k;
          g[i ? 'lineTo' : 'moveTo'](x, y);
        }
        const body = g.createRadialGradient(cx - R * 0.3, cy - R * 0.35, R * 0.1, cx, cy, R * 1.3);
        body.addColorStop(0, mixC(c2) + '0.55)'); body.addColorStop(1, mixC(c) + '0.16)');
        g.fillStyle = body; g.fill();
        g.globalCompositeOperation = 'source-over';
        g.fillStyle = 'rgba(255,255,255,0.22)'; g.beginPath(); g.ellipse(cx - R * 0.35, cy - R * 0.4, R * 0.2, R * 0.12, -0.6, 0, TAU); g.fill();
      },
    },
    equalizer: {
      name: 'Neon Equalizer', sub: 'Bars that dance with every frequency',
      make: () => ({ peaks: new Float32Array(48), sm: new Float32Array(48) }),
      draw(g, s, W, H, dt, t, mx, my, a) {
        const c = accent(), c2 = alt(), n = 48, gap = 4, bw = (W - gap * (n + 1)) / n, base = H * 0.78;
        for (let i = 0; i < n; i++) {
          // low notes on the left, log-ish spread over the bins
          const fi = Math.floor(Math.pow(i / n, 1.7) * 180) + 1;
          const live = (a.freq[fi] / 255) * a.music;
          const idle = 0.05 + 0.04 * Math.sin(t * 1.2 + i * 0.35) + 0.03 * Math.sin(t * 0.7 - i * 0.2);
          const v = Math.max(idle, live);
          s.sm[i] += (v - s.sm[i]) * Math.min(1, dt * 16);
          s.peaks[i] = Math.max(s.sm[i], s.peaks[i] - dt * 0.35);
          const h = s.sm[i] * H * 0.55, x = gap + i * (bw + gap);
          const gr = g.createLinearGradient(0, base - h, 0, base);
          gr.addColorStop(0, mixC(c2) + `${0.35 + a.beat * 0.3 * a.music})`); gr.addColorStop(1, mixC(c) + '0.12)');
          g.fillStyle = gr; g.beginPath(); g.roundRect(x, base - h, bw, h, Math.min(4, bw / 2)); g.fill();
          g.fillStyle = mixC(c) + '0.06)'; g.fillRect(x, base + 4, bw, h * 0.35); // the reflection
          g.fillStyle = mixC(c2) + '0.7)'; g.fillRect(x, base - s.peaks[i] * H * 0.55 - 5, bw, 2);
        }
        const fl = g.createLinearGradient(0, base - 2, 0, base + 3); fl.addColorStop(0, mixC(c) + `${0.25 + a.level * 0.4})`); fl.addColorStop(1, mixC(c) + '0)');
        g.fillStyle = fl; g.fillRect(0, base - 2, W, 5);
      },
    },
    soundwave: {
      name: 'Sound Wave', sub: 'A glowing line that draws your music',
      make: () => ({ hist: [] }),
      draw(g, s, W, H, dt, t, mx, my, a) {
        const c = accent(), c2 = alt(), cy = H / 2, pts = [];
        for (let i = 0; i <= 128; i++) {
          const x = (i / 128) * W, e = Math.sin((i / 128) * Math.PI);
          const live = ((a.wave[i * 4] - 128) / 128) * H * 0.32 * a.music;
          const idle = Math.sin(i * 0.08 + t * 1.3) * 14 + Math.sin(i * 0.031 - t * 0.6) * 22;
          pts.push([x, cy + (idle * (1 - a.music * 0.6) + live) * e]);
        }
        s.hist.unshift(pts); if (s.hist.length > 7) s.hist.pop();
        g.globalCompositeOperation = 'lighter';
        s.hist.forEach((p, k) => {
          g.strokeStyle = mixC(k % 2 ? c2 : c) + `${(0.55 - k * 0.07) * (k ? 0.5 : 1)})`;
          g.lineWidth = k ? 1.2 : 2.6 + a.beat * 3 * a.music; g.shadowColor = mixC(c) + '0.9)'; g.shadowBlur = k ? 0 : 12 + a.level * 20;
          g.beginPath(); p.forEach(([x, y], i) => g[i ? 'lineTo' : 'moveTo'](x, y + k * 6 * (1 + a.bass))); g.stroke();
        });
        g.shadowBlur = 0; g.globalCompositeOperation = 'source-over';
      },
    },
    beatburst: {
      name: 'Beat Burst', sub: 'Sparks explode out on every beat',
      make: () => ({ p: [], dust: Array.from({ length: 60 }, () => ({ x: Math.random(), y: Math.random(), v: rnd(4, 12), ph: rnd(0, TAU) })), lb: 0 }),
      draw(g, s, W, H, dt, t, mx, my, a) {
        const c = accent(), c2 = alt();
        g.fillStyle = mixC(c) + '0.6)';
        for (const d of s.dust) {
          d.y -= (d.v * (1 + a.level * 6) * dt) / H; if (d.y < -0.02) { d.y = 1.02; d.x = Math.random(); }
          g.globalAlpha = 0.3 + 0.3 * Math.sin(t + d.ph); g.beginPath(); g.arc(d.x * W, d.y * H, 1.4, 0, TAU); g.fill();
        }
        g.globalAlpha = 1;
        if (a.beats !== s.lb) {
          s.lb = a.beats;
          if (a.music > 0.3) {
            const ox = rnd(0.2, 0.8) * W, oy = rnd(0.25, 0.75) * H, n = 26 + Math.floor(a.level * 40), hue = Math.random() < 0.5;
            for (let i = 0; i < n; i++) { const an = rnd(0, TAU), sp = rnd(80, 380) * (0.6 + a.bass); s.p.push({ x: ox, y: oy, vx: Math.cos(an) * sp, vy: Math.sin(an) * sp, life: 1, r: rnd(1.2, 3.4), c: hue ? c : c2 }); }
          }
        }
        if (a.music < 0.3 && t > (s.next || 0)) { s.next = t + rnd(1.8, 3.2); const ox = rnd(0.2, 0.8) * W, oy = rnd(0.25, 0.75) * H; for (let i = 0; i < 12; i++) { const an = rnd(0, TAU), sp = rnd(30, 80); s.p.push({ x: ox, y: oy, vx: Math.cos(an) * sp, vy: Math.sin(an) * sp, life: 0.7, r: rnd(1, 2.2), c }); } }
        g.globalCompositeOperation = 'lighter';
        for (const q of s.p) {
          q.x += q.vx * dt; q.y += q.vy * dt; q.vx *= 1 - dt * 1.6; q.vy = q.vy * (1 - dt * 1.6) + 40 * dt; q.life -= dt * 0.7;
          g.fillStyle = mixC(q.c) + `${Math.max(0, q.life) * 0.8})`; g.beginPath(); g.arc(q.x, q.y, q.r, 0, TAU); g.fill();
        }
        g.globalCompositeOperation = 'source-over';
        s.p = s.p.filter((q) => q.life > 0);
        if (s.p.length > 900) s.p.splice(0, s.p.length - 900);
      },
    },
    galaxy: {
      name: 'Slime Galaxy', sub: 'A spiral that spins faster with the music',
      make: () => ({ rot: 0, st: Array.from({ length: 420 }, () => { const arm = Math.floor(rnd(0, 3)), d = Math.pow(Math.random(), 0.7); return { arm, d, off: rnd(-0.35, 0.35) * (1 - d * 0.5), r: rnd(0.9, 2.8), alt: Math.random() < 0.35, fi: Math.floor(d * 120) + 1 }; }) }),
      draw(g, s, W, H, dt, t, mx, my, a) {
        const c = accent(), c2 = alt(), cx = W / 2 + mx * 40, cy = H / 2 + my * 40, R = Math.max(W, H) * 0.55;
        s.rot += dt * (0.05 + a.level * 0.9 * a.music + a.beat * 0.6 * a.music);
        g.globalCompositeOperation = 'lighter';
        const core = g.createRadialGradient(cx, cy, 0, cx, cy, R * (0.18 + a.bass * 0.12 * a.music));
        core.addColorStop(0, mixC(c2) + `${0.35 + a.beat * 0.35 * a.music})`); core.addColorStop(1, mixC(c) + '0)');
        g.fillStyle = core; g.fillRect(0, 0, W, H);
        for (const p of s.st) {
          const ang = p.arm * (TAU / 3) + p.d * 5.2 + p.off + s.rot * (1.4 - p.d * 0.8);
          const bump = 1 + (a.freq[p.fi] / 255) * 0.08 * a.music;
          const x = cx + Math.cos(ang) * p.d * R * bump, y = cy + Math.sin(ang) * p.d * R * 0.62 * bump;
          g.fillStyle = mixC(p.alt ? c2 : c) + `${0.45 + (1 - p.d) * 0.45 + a.high * 0.3 * a.music})`;
          g.beginPath(); g.arc(x, y, p.r * (1 + a.beat * 0.6 * a.music), 0, TAU); g.fill();
        }
        g.globalCompositeOperation = 'source-over';
      },
    },
    stage: {
      name: 'Stage Lights', sub: 'Spotlights that sweep and flash to the beat',
      make: () => ({ beams: Array.from({ length: 6 }, (_, i) => ({ x: (i + 0.5) / 6, ph: rnd(0, TAU), sp: rnd(0.25, 0.5), alt: i % 2, ang: 0, hit: 0 })), lb: 0, flash: 0 }),
      draw(g, s, W, H, dt, t, mx, my, a) {
        const c = accent(), c2 = alt();
        if (a.beats !== s.lb) { s.lb = a.beats; if (a.music > 0.3) { s.flash = 0.5 + a.bass * 0.5; const b = s.beams[Math.floor(rnd(0, s.beams.length))]; b.hit = 1; } }
        s.flash = Math.max(0, s.flash - dt * 3);
        g.globalCompositeOperation = 'lighter';
        for (const b of s.beams) {
          b.hit = Math.max(0, b.hit - dt * 2.5);
          const swing = Math.sin(t * b.sp * (1 + a.level * 3 * a.music) + b.ph) * (0.35 + 0.25 * a.music);
          b.ang += (swing - b.ang) * Math.min(1, dt * 6);
          const x = b.x * W, y = -10, len = H * 1.25, wdt = 0.09 + b.hit * 0.05;
          const k = 0.05 + (0.1 + b.hit * 0.25) * Math.max(0.25, a.music) + a.mid * 0.1 * a.music;
          g.save(); g.translate(x, y); g.rotate(b.ang);
          const gr = g.createLinearGradient(0, 0, 0, len); gr.addColorStop(0, mixC(b.alt ? c2 : c) + `${k * 2})`); gr.addColorStop(1, mixC(b.alt ? c2 : c) + '0)');
          g.fillStyle = gr; g.beginPath(); g.moveTo(-4, 0); g.lineTo(-len * wdt, len); g.lineTo(len * wdt, len); g.lineTo(4, 0); g.closePath(); g.fill();
          g.restore();
          g.fillStyle = mixC(b.alt ? c2 : c) + `${0.4 + b.hit * 0.6})`; g.beginPath(); g.arc(x, 4, 7 + b.hit * 5, 0, TAU); g.fill();
        }
        // the haze on the floor
        const fl = g.createLinearGradient(0, H * 0.75, 0, H); fl.addColorStop(0, mixC(c) + '0)'); fl.addColorStop(1, mixC(c) + `${0.08 + a.level * 0.18 * a.music})`);
        g.fillStyle = fl; g.fillRect(0, H * 0.75, W, H * 0.25);
        if (s.flash > 0) { g.fillStyle = mixC(c2) + `${s.flash * 0.07})`; g.fillRect(0, 0, W, H); }
        g.globalCompositeOperation = 'source-over';
      },
    },
  };
  // ---- the song playing now (Spotify or any player in Windows' media controls) with its cover
  const NP = { title: '', artist: '', playing: false, img: null, back: null, tint: '124, 255, 107', ready: false, swap: 0, src: '' };
  /** A cover to show while no song plays (and on the Settings tiles): the accent colours with a note. */
  function placeholder() {
    const cv = document.createElement('canvas'); cv.width = cv.height = 256;
    const x = cv.getContext('2d'), gr = x.createLinearGradient(0, 0, 256, 256);
    gr.addColorStop(0, `rgb(${alt()})`); gr.addColorStop(1, `rgb(${accent()})`);
    x.fillStyle = gr; x.fillRect(0, 0, 256, 256);
    x.fillStyle = 'rgba(0,0,0,0.25)'; x.beginPath(); x.arc(128, 128, 84, 0, TAU); x.fill();
    x.fillStyle = 'rgba(255,255,255,0.9)'; x.font = '700 110px "Segoe UI Symbol", sans-serif'; x.textAlign = 'center'; x.textBaseline = 'middle'; x.fillText('♪', 128, 136);
    return cv;
  }
  function useCover(img) {
    // a soft blurred copy fills the screen behind it, and its main colour tints the glow
    const b = document.createElement('canvas'); b.width = 320; b.height = 180;
    const x = b.getContext('2d'); x.filter = 'blur(14px) saturate(1.4)';
    x.drawImage(img, -40, -110, 400, 400);
    const t = document.createElement('canvas'); t.width = t.height = 8;
    const tx = t.getContext('2d'); tx.drawImage(img, 0, 0, 8, 8);
    const px = tx.getImageData(0, 0, 8, 8).data; let r = 0, gg = 0, bb = 0, n = 0;
    for (let i = 0; i < px.length; i += 4) { const m = Math.max(px[i], px[i + 1], px[i + 2]), lo = Math.min(px[i], px[i + 1], px[i + 2]); const w = (m - lo) / 255 + 0.05; r += px[i] * w; gg += px[i + 1] * w; bb += px[i + 2] * w; n += w; }
    const k = 255 / Math.max(1, Math.max(r, gg, bb) / n); // as bright as it can be
    NP.tint = `${Math.round((r / n) * Math.min(k, 1.6))}, ${Math.round((gg / n) * Math.min(k, 1.6))}, ${Math.round((bb / n) * Math.min(k, 1.6))}`;
    NP.img = img; NP.back = b; NP.ready = true; NP.swap = 1;
  }
  function onTrack(t) {
    NP.title = (t && t.title) || ''; NP.artist = (t && t.artist) || ''; NP.playing = Boolean(t && t.playing);
    const src = (t && t.cover) || '';
    if (src === NP.src) return;
    NP.src = src;
    if (!src) { useCover(placeholder()); return; }
    const img = new Image(); img.onload = () => useCover(img); img.src = src;
  }
  let npOn = false, npOff = null;
  function npWatch(on) {
    if (on === npOn || !(window.slime && slime.nowPlaying)) return;
    npOn = on;
    slime.nowPlaying.watch(on);
    if (on && !npOff) npOff = slime.nowPlaying.onTrack(onTrack);
    if (on && !NP.ready) useCover(placeholder());
  }
  const coverOf = (s) => (s && s.tile ? s.tile : NP);
  function coverBack(g, n, W, H, alpha) {
    if (!n.back) return;
    g.globalAlpha = alpha; g.drawImage(n.back, 0, 0, W, H); g.globalAlpha = 1;
    const v = g.createRadialGradient(W / 2, H / 2, Math.min(W, H) * 0.2, W / 2, H / 2, Math.max(W, H) * 0.75);
    v.addColorStop(0, 'rgba(7,10,8,0.35)'); v.addColorStop(1, 'rgba(7,10,8,0.92)');
    g.fillStyle = v; g.fillRect(0, 0, W, H);
  }
  function songText(g, n, x, y, W, a) {
    if (!n.title) return;
    g.textAlign = 'center'; g.shadowColor = 'rgba(0,0,0,0.6)'; g.shadowBlur = 8;
    g.fillStyle = `rgba(255,255,255,${0.85})`; g.font = '700 18px "Segoe UI", sans-serif'; g.fillText(n.title.length > 48 ? n.title.slice(0, 47) + '…' : n.title, x, y);
    g.fillStyle = `rgba(${n.tint},0.9)`; g.font = '600 13px "Segoe UI", sans-serif'; g.fillText(n.artist, x, y + 20);
    g.shadowBlur = 0;
  }
  const tileCover = () => { const img = placeholder(); const n = { ...NP, title: '', img }; const b = document.createElement('canvas'); b.width = 32; b.height = 18; b.getContext('2d').drawImage(img, 0, -7, 32, 32); n.back = b; n.tint = accent(); return n; };
  Object.assign(INTERACTIVE, {
    coverbeat: {
      name: 'Cover Beat', sub: 'Your Spotify cover pounding to the beat', cover: true,
      make: (W, H, tile) => ({ tile: tile ? tileCover() : null, rings: [], lb: 0, rot: 0, kick: 0 }),
      draw(g, s, W, H, dt, t, mx, my, a) {
        const n = coverOf(s); if (!n.img) return;
        const m = a.music, tint = n.tint, small = W < 400;
        coverBack(g, n, W, H, 0.55 + a.level * 0.35 * m);
        if (a.beats !== s.lb) { s.lb = a.beats; if (m > 0.3) { s.kick = 1; s.rings.push({ r: 0, life: 1 }); } }
        s.kick *= Math.exp(-dt * 7);
        s.rot += dt * (0.02 + a.level * 0.25 * m) * (Math.sin(t * 0.13) > 0 ? 1 : -1);
        const S = Math.min(W, H) * (small ? 0.5 : 0.36) * (1 + 0.035 * Math.sin(t * 1.4) * (1 - m) + s.kick * 0.09 + a.bass * 0.05 * m);
        const cx = W / 2 + mx * 24, cy = H / 2 - (small ? 0 : 14) + my * 24;
        // shock rings on the beat
        g.globalCompositeOperation = 'lighter';
        for (const r of s.rings) { r.r += dt * (300 + 400 * a.level); r.life -= dt * 0.9; g.strokeStyle = `rgba(${tint},${Math.max(0, r.life) * 0.5})`; g.lineWidth = 3 + r.life * 8; g.beginPath(); g.roundRect(cx - S / 2 - r.r, cy - S / 2 - r.r, S + r.r * 2, S + r.r * 2, 18 + r.r * 0.3); g.stroke(); }
        s.rings = s.rings.filter((r) => r.life > 0);
        // light rays around it, the louder the longer
        g.save(); g.translate(cx, cy); g.rotate(s.rot);
        for (let i = 0; i < 48; i++) {
          const v = a.freq[Math.floor(Math.pow(i / 48, 1.5) * 160) + 1] / 255 * m, len = S * 0.58 + 6 + v * S * 0.7 + Math.sin(t * 2 + i) * 4 * (1 - m);
          g.rotate(TAU / 48); g.fillStyle = `rgba(${tint},${0.12 + v * 0.5})`; g.fillRect(-2, S * 0.56, 4, len - S * 0.56);
        }
        g.restore();
        g.globalCompositeOperation = 'source-over';
        // the cover, tilting a little with the mouse and the beat
        g.save(); g.translate(cx, cy); g.rotate(Math.sin(t * 0.5) * 0.03 + s.kick * 0.04 * Math.sin(a.beats));
        g.shadowColor = `rgba(${tint},${0.5 + s.kick * 0.4})`; g.shadowBlur = 40 + s.kick * 40;
        g.beginPath(); g.roundRect(-S / 2, -S / 2, S, S, S * 0.06); g.fillStyle = '#000'; g.fill(); g.shadowBlur = 0; g.clip();
        g.drawImage(n.img, -S / 2, -S / 2, S, S);
        if (s.kick > 0.05) { g.fillStyle = `rgba(255,255,255,${s.kick * 0.12})`; g.fillRect(-S / 2, -S / 2, S, S); }
        const sh = g.createLinearGradient(-S / 2, -S / 2, S / 2, S / 2); sh.addColorStop(0, 'rgba(255,255,255,0.14)'); sh.addColorStop(0.5, 'rgba(255,255,255,0)'); g.fillStyle = sh; g.fillRect(-S / 2, -S / 2, S, S);
        g.restore();
        if (!small) songText(g, n, cx, cy + S / 2 + 34, W, a);
      },
    },
    vinyl: {
      name: 'Vinyl', sub: 'The cover on a record that spins with the music', cover: true,
      make: (W, H, tile) => ({ tile: tile ? tileCover() : null, ang: 0, lb: 0, kick: 0 }),
      draw(g, s, W, H, dt, t, mx, my, a) {
        const n = coverOf(s); if (!n.img) return;
        const m = a.music, tint = n.tint, small = W < 400;
        coverBack(g, n, W, H, 0.45 + a.level * 0.3 * m);
        if (a.beats !== s.lb) { s.lb = a.beats; if (m > 0.3) s.kick = 1; }
        s.kick *= Math.exp(-dt * 6);
        s.ang += dt * (0.25 + m * (2.2 + a.level * 3) + s.kick * 2);
        const R = Math.min(W, H) * (small ? 0.4 : 0.3) * (1 + s.kick * 0.04), cx = W / 2 + mx * 20, cy = H / 2 - (small ? 0 : 12) + my * 20;
        g.save(); g.translate(cx, cy);
        g.shadowColor = `rgba(${tint},${0.35 + s.kick * 0.4})`; g.shadowBlur = 50;
        g.fillStyle = '#0c0d0e'; g.beginPath(); g.arc(0, 0, R, 0, TAU); g.fill(); g.shadowBlur = 0;
        // grooves that shimmer with the highs
        for (let i = 0; i < 22; i++) {
          const rr = R * (0.42 + i * 0.026), v = a.freq[i * 6 + 8] / 255 * m;
          g.strokeStyle = `rgba(${i % 3 ? '255,255,255' : tint},${0.04 + v * 0.22})`; g.lineWidth = 1;
          g.beginPath(); g.arc(0, 0, rr, s.ang + i, s.ang + i + 1.4 + v * 2); g.stroke();
        }
        const shine = g.createConicGradient(s.ang * 0.2, 0, 0);
        shine.addColorStop(0, 'rgba(255,255,255,0.07)'); shine.addColorStop(0.12, 'rgba(255,255,255,0)'); shine.addColorStop(0.5, 'rgba(255,255,255,0.07)'); shine.addColorStop(0.62, 'rgba(255,255,255,0)'); shine.addColorStop(1, 'rgba(255,255,255,0.07)');
        g.fillStyle = shine; g.beginPath(); g.arc(0, 0, R, 0, TAU); g.fill();
        // the cover as the label
        g.rotate(s.ang); g.save(); g.beginPath(); g.arc(0, 0, R * 0.38, 0, TAU); g.clip(); g.drawImage(n.img, -R * 0.38, -R * 0.38, R * 0.76, R * 0.76); g.restore();
        g.fillStyle = '#0c0d0e'; g.beginPath(); g.arc(0, 0, R * 0.035, 0, TAU); g.fill();
        g.restore();
        // the tone arm
        const ax = cx + R * 1.08, ay = cy - R * 0.9, tip = 0.42 + 0.02 * Math.sin(t * 30) * m;
        g.strokeStyle = 'rgba(220,225,230,0.8)'; g.lineWidth = Math.max(2, R * 0.025); g.lineCap = 'round';
        g.beginPath(); g.moveTo(ax, ay); g.lineTo(cx + R * 0.58, cy + R * tip); g.stroke();
        g.fillStyle = 'rgba(200,205,210,0.9)'; g.beginPath(); g.arc(ax, ay, R * 0.07, 0, TAU); g.fill(); g.lineCap = 'butt';
        if (!small) songText(g, n, cx, cy + R + 34, W, a);
      },
    },
    shatter: {
      name: 'Cover Shatter', sub: 'The cover bursts into pieces on every beat', cover: true,
      make: (W, H, tile) => ({ tile: tile ? tileCover() : null, lb: 0, k: Array.from({ length: 64 }, () => ({ x: 0, y: 0, vx: 0, vy: 0, r: 0, vr: 0 })) }),
      draw(g, s, W, H, dt, t, mx, my, a) {
        const n = coverOf(s); if (!n.img) return;
        const m = a.music, tint = n.tint, small = W < 400, N = 8;
        coverBack(g, n, W, H, 0.5 + a.level * 0.3 * m);
        const S = Math.min(W, H) * (small ? 0.5 : 0.38), cx = W / 2 + mx * 20, cy = H / 2 - (small ? 0 : 14) + my * 20, p = S / N;
        if (a.beats !== s.lb) {
          s.lb = a.beats;
          if (m > 0.3) {
            const pow = 120 + a.bass * 420;
            s.k.forEach((q, i) => { const dx = (i % N) - (N - 1) / 2, dy = Math.floor(i / N) - (N - 1) / 2, d = Math.hypot(dx, dy) + 0.5; q.vx += (dx / d) * pow * rnd(0.6, 1.3); q.vy += (dy / d) * pow * rnd(0.6, 1.3); q.vr += rnd(-4, 4) * a.bass; });
          }
        }
        // idle: a slow breathing gap between the pieces
        const gap = (1 - m) * (1.5 + Math.sin(t * 1.3) * 1.5);
        const vib = g.createRadialGradient(cx, cy, 0, cx, cy, S);
        vib.addColorStop(0, `rgba(${tint},${0.25 + a.level * 0.3 * m})`); vib.addColorStop(1, `rgba(${tint},0)`);
        g.fillStyle = vib; g.fillRect(cx - S, cy - S, S * 2, S * 2);
        const iw = n.img.width, ih = n.img.height;
        s.k.forEach((q, i) => {
          // springs pull every piece back home
          q.vx += -q.x * 60 * dt; q.vy += -q.y * 60 * dt; q.vr += -q.r * 50 * dt;
          const damp = Math.exp(-dt * 7); q.vx *= damp; q.vy *= damp; q.vr *= damp;
          q.x += q.vx * dt; q.y += q.vy * dt; q.r += q.vr * dt;
          const col = i % N, row = Math.floor(i / N), bx = cx - S / 2 + col * p + p / 2, by = cy - S / 2 + row * p + p / 2;
          const dx = (col - (N - 1) / 2) * gap, dy = (row - (N - 1) / 2) * gap;
          g.save(); g.translate(bx + q.x + dx, by + q.y + dy); g.rotate(q.r);
          g.drawImage(n.img, (col / N) * iw, (row / N) * ih, iw / N, ih / N, -p / 2, -p / 2, p + 0.6, p + 0.6);
          const off = Math.min(1, Math.hypot(q.x, q.y) / 60);
          if (off > 0.05) { g.strokeStyle = `rgba(${tint},${off * 0.8})`; g.lineWidth = 1.5; g.strokeRect(-p / 2, -p / 2, p, p); }
          g.restore();
        });
        if (!small) songText(g, n, cx, cy + S / 2 + 34, W, a);
      },
    },
  });
  for (const [k, L] of Object.entries(INTERACTIVE)) LOOKS[k] = { ...L, interactive: true };
  const IORDER = ['coverbeat', 'vinyl', 'shatter', 'beatorb', 'equalizer', 'soundwave', 'beatburst', 'galaxy', 'stage'];
  const plus = () => { try { return typeof isPlus === 'function' && isPlus(); } catch { return false; } };

  // ===================================================================== the live background
  const c = document.getElementById('bg'), g = c.getContext('2d');
  let id = 'slime', look = LOOKS.slime, st = null, mx = 0, my = 0, last = performance.now(), W = 0, H = 0;
  let chosen = 'slime', lastPlusCheck = 0, stillKey = '';
  const lowPerf = () => Boolean(window.Perf && Perf.low());
  function fit() {
    const d = devicePixelRatio || 1;
    W = innerWidth; H = innerHeight;
    c.width = W * d; c.height = H * d;
  }
  fit();
  addEventListener('resize', () => { fit(); if (id === 'matrix') st = look.make(W, H); });
  addEventListener('mousemove', (e) => { mx = e.clientX / innerWidth - 0.5; my = e.clientY / innerHeight - 0.5; });

  function showImage() {
    let el = document.getElementById('bg-image');
    let src = null;
    try { src = localStorage.getItem(IMG_KEY); } catch {}
    if (id !== 'image' || !src) { if (el) el.remove(); return; }
    if (!el) { el = document.createElement('div'); el.id = 'bg-image'; c.after(el); }
    el.style.backgroundImage = `url("${src}")`;
  }
  /** The look really drawn: an Interactive one only with Slime+ (otherwise the default until you have it). */
  function apply() {
    const want = LOOKS[chosen] ? chosen : 'slime';
    const next = LOOKS[want].interactive && !plus() ? 'slime' : want;
    const live = LOOKS[next].interactive && !document.hidden && !lowPerf(); // Low launcher performance: no audio listening
    audio.want = live;
    if (live) audioStart(); else audioStop();
    npWatch(Boolean(LOOKS[next].interactive) && !document.hidden); // the song (and whether it plays) helps every Interactive look
    if (next === id && st) return;
    id = next; look = LOOKS[id];
    st = look.make(W, H);
    document.documentElement.dataset.bg = id;
    showImage();
  }
  function set(next) {
    chosen = LOOKS[next] ? next : 'slime';
    st = null; id = '';
    apply();
  }
  document.addEventListener('visibilitychange', () => apply());
  function frame(now) {
    const dt = Math.min(0.05, (now - last) / 1000);
    last = now;
    // Slime+ may come (or go) after start-up – check now and then
    if (now - lastPlusCheck > 1500) { lastPlusCheck = now; apply(); markLive(); }
    // Low launcher performance: one still frame, drawn again only when the size, look or colour changes
    if (lowPerf()) {
      const key = `${id}|${W}x${H}|${accent()}|${alt()}`;
      if (!document.hidden && key !== stillKey) {
        stillKey = key;
        const d = devicePixelRatio || 1;
        g.setTransform(d, 0, 0, d, 0, 0);
        g.clearRect(0, 0, W, H);
        if (!st) st = look.make(W, H);
        for (let i = 0; i < 4; i++) { if (i) g.clearRect(0, 0, W, H); try { look.draw(g, st, W, H, 1 / 30, 3 + i / 30, 0, 0, fakeAudio(3 + i / 30)); } catch {} }
      }
      requestAnimationFrame(frame);
      return;
    }
    stillKey = '';
    if (!document.hidden) {
      const d = devicePixelRatio || 1;
      g.setTransform(d, 0, 0, d, 0, 0);
      g.clearRect(0, 0, W, H);
      if (look.interactive) audioTick(dt, now / 1000);
      try { look.draw(g, st, W, H, dt, now / 1000, mx, my, A); } catch (e) { if (!frame.warned) { frame.warned = true; console.warn('background', e); } }
    }
    requestAnimationFrame(frame);
  }
  set('slime');
  if (window.Perf) Perf.on(() => { stillKey = ''; apply(); });
  requestAnimationFrame(frame);

  // ===================================================================== Settings → Background
  /** A still of each look for its tile: the look run for a moment on a small canvas. */
  function still(key, cv) {
    const L = LOOKS[key], w = cv.width, h = cv.height, gg = cv.getContext('2d');
    const s = L.make(w, h, true);
    if (!s) return;
    for (let i = 0; i < 40; i++) { gg.clearRect(0, 0, w, h); try { L.draw(gg, s, w, h, 1 / 30, 3 + i / 30, 0, 0, fakeAudio(3 + i / 30)); } catch {} }
  }
  function pickImage() {
    const inp = document.createElement('input');
    inp.type = 'file'; inp.accept = 'image/*';
    inp.addEventListener('change', () => {
      const f = inp.files && inp.files[0];
      if (!f) return;
      const img = new Image();
      img.onload = () => {
        // shrunk to at most 1920 px wide so it stays small
        const k = Math.min(1, 1920 / img.width), cv = document.createElement('canvas');
        cv.width = Math.round(img.width * k); cv.height = Math.round(img.height * k);
        cv.getContext('2d').drawImage(img, 0, 0, cv.width, cv.height);
        try { localStorage.setItem(IMG_KEY, cv.toDataURL('image/jpeg', 0.86)); } catch { if (typeof toast === 'function') toast('That picture is too big.', 'error'); return; }
        choose('image');
        URL.revokeObjectURL(img.src);
      };
      img.src = URL.createObjectURL(f);
    });
    inp.click();
  }
  function choose(key) {
    if (LOOKS[key] && LOOKS[key].interactive && !plus()) {
      if (typeof toast === 'function') toast('Interactive backgrounds come with Slime+.', 'info');
      if (window.PlusUI && PlusUI.openBuy) PlusUI.openBuy();
      return;
    }
    set(key);
    if (typeof saveSettings === 'function') saveSettings({ background: key });
    mark();
  }
  function mark() {
    document.querySelectorAll('.bg-choice').forEach((b) => b.classList.toggle('active', b.dataset.bg === chosen));
    markLive();
  }
  /** The line above the Interactive tiles: Slime+ or not, and whether music is heard right now. */
  function markLive() {
    const has = plus();
    document.querySelectorAll('#bg-igrid .bg-choice').forEach((b) => b.classList.toggle('locked', !has));
    const el = document.getElementById('bg-live');
    if (!el) return;
    const L = LOOKS[chosen], on = L && L.interactive && has;
    let text = '', cls = '';
    if (!has) { text = '★ Slime+ only'; cls = 'lock'; }
    else if (!on) text = 'Pick one to try it';
    else if (A.err) { text = 'Could not hear your PC’s sound'; cls = 'err'; }
    else if (A.music > 0.5) { text = (L.cover && NP.title ? `♪ ${NP.title}${NP.artist ? ' – ' + NP.artist : ''}` : '♪ Music playing – it moves with it') + (A.bpm ? ` · ${A.bpm} BPM` : ''); cls = 'on'; }
    else text = L.cover ? 'Play a song on Spotify (or any player)' : 'Listening – play some music';
    el.textContent = text; el.className = `bg-live ${cls}`;
  }
  function tile(key, grid) {
    const L = LOOKS[key];
    const b = document.createElement('button');
    b.className = 'bg-choice' + (L.interactive ? ' interactive' : '');
    b.dataset.bg = key;
    b.innerHTML = `<canvas width="160" height="90"></canvas><b></b><span></span>`;
    b.querySelector('b').textContent = L.name;
    b.querySelector('span').textContent = L.sub;
    if (L.interactive) b.insertAdjacentHTML('afterbegin', `<i class="bg-itag">${L.cover ? '♪ Cover' : '♪'} Interactive</i><i class="bg-lock"><svg viewBox="0 0 24 24"><rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/></svg>Slime+</i>`);
    if (key === 'image') b.querySelector('canvas').outerHTML = '<div class="bg-upload"><svg viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="14" rx="2"/><circle cx="9" cy="10" r="1.6"/><path d="m21 16-5-5-8 8"/></svg></div>';
    b.addEventListener('click', () => {
      let has = false;
      try { has = Boolean(localStorage.getItem(IMG_KEY)); } catch {}
      if (key === 'image' && (!has || chosen === 'image')) return pickImage();
      choose(key);
    });
    grid.append(b);
    const cv = b.querySelector('canvas');
    if (!cv) return;
    setTimeout(() => still(key, cv), 50);
    if (!L.interactive) return;
    // hover: the tile plays with made-up music, so you see what it does
    let run = 0;
    b.addEventListener('mouseenter', () => {
      const s = L.make(cv.width, cv.height, true), gg = cv.getContext('2d'), my = ++run;
      let prev = performance.now();
      const loop = (now) => {
        if (run !== my) return;
        const dt = Math.min(0.05, (now - prev) / 1000); prev = now;
        gg.setTransform(1, 0, 0, 1, 0, 0); gg.clearRect(0, 0, cv.width, cv.height);
        try { L.draw(gg, s, cv.width, cv.height, dt, now / 1000, 0, 0, fakeAudio(now / 1000)); } catch {}
        requestAnimationFrame(loop);
      };
      requestAnimationFrame(loop);
    });
    b.addEventListener('mouseleave', () => { run++; });
  }
  function buildCard() {
    const grid = document.getElementById('bg-grid');
    if (!grid || grid.childElementCount) return;
    for (const key of ORDER) tile(key, grid);
    // 2.36: the Interactive ones (Slime+)
    const head = document.createElement('div');
    head.className = 'bg-ihead'; head.id = 'bg-interactive';
    head.innerHTML = `<div><b>Interactive</b><span class="bg-plus">★ Slime+</span></div>
      <p>They move with the music playing on your PC – Spotify, YouTube, anything. With no music they just float gently. The cover ones show the cover of the song playing now. The sound is only listened to in the launcher, never recorded or sent.</p>
      <span class="bg-live" id="bg-live"></span>`;
    const ig = document.createElement('div');
    ig.className = 'bg-grid'; ig.id = 'bg-igrid';
    grid.after(head, ig);
    for (const key of IORDER) tile(key, ig);
    mark();
  }

  const boot = setInterval(() => {
    if (typeof state === 'undefined' || !state.settings) return;
    clearInterval(boot);
    set(state.settings.background || 'slime');
    buildCard();
  }, 200);

  window.Backgrounds = { set, info: (k) => (LOOKS[k] ? { name: LOOKS[k].name, sub: LOOKS[k].sub, interactive: Boolean(LOOKS[k].interactive) } : null), still, looks: () => ORDER.concat(IORDER), interactive: () => IORDER.slice(), current: () => id, chosen: () => chosen, audio: A, song: NP };
})();
