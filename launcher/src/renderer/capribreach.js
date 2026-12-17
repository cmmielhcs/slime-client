/* Slime Client – buying Capri: the launcher "breaks". window.capriBreach({ item, onClose })
   1. 0 – 2.6 s   it glitches harder and harder: the screen tears into shifted slices, splits into red and cyan,
                  flashes inverted, error pop-ups cascade and a breach terminal types itself out;
   2. 2.6 – 3.3 s everything freezes and goes silent, cracks run out from the middle;
   3. 3.3 s       the screen shatters: the shards fly apart and fall away into the dark;
   4. 3.7 s+      Capri glitches in, red glow behind her, and says hi (her recorded voice, the rest synthesized).
   The screen is a capture of the window (main process, app:snapshot). Click to close once she has spoken. */
(function () {
  const T_FREEZE = 2.6, T_SHATTER = 3.3, T_REVEAL = 3.7, T_VOICE = 3.95, T_CLOSABLE = 7.2;
  const POPUPS = [
    [0.75, 'slimeclient.exe', 'The application has encountered a fatal error.\nException 0xC4PR1 at SLIME_CORE+0x00FF1E46'],
    [1.15, 'Security warning', 'An unknown process (CAPRI.EXE) is reading your memory.'],
    [1.45, 'Firewall', 'Firewall disabled by CAPRI.EXE.'],
    [1.7, 'slimeclient.exe', 'Not responding.'],
    [1.9, 'SYSTEM', 'D̷o̷ ̷n̷o̷t̷ ̷t̷u̷r̷n̷ ̷o̷f̷f̷ ̷y̷o̷u̷r̷ ̷c̷o̷m̷p̷u̷t̷e̷r̷'],
    [2.05, 'CAPRI.EXE', 'hi :)'],
    [2.15, 'CAPRI.EXE', 'hi :)'],
    [2.25, 'CAPRI.EXE', 'hi :)'],
    [2.32, 'CAPRI.EXE', 'hi :)'],
  ];
  const TERMINAL = [
    [0.35, '> anomaly detected in cosmetics/companions'],
    [0.7, '> tracing origin......... UNKNOWN'],
    [1.0, '> bypassing firewall..... done'],
    [1.3, '> injecting capri.core [#####-----] 48%'],
    [1.6, '> injecting capri.core [#########-] 91%'],
    [1.85, '> rewriting ownership: YOU'],
    [2.1, '> SLIME_CORE: c0rrupt3d'],
    [2.35, '> hello.'],
  ];
  const LINE = "System breach complete. Hi. I'm yours now. Try not to bore me.";

  let root = null;

  // ------------------------------------------------------------------ sound (Web Audio, synthesized)
  function audio() {
    if (window.sfx && (window.sfx.enabled === false || (window.sfx.allowed && !window.sfx.allowed('celebrate')))) return null;
    const AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return null;
    const ctx = new AC(), master = ctx.createGain();
    master.gain.value = (window.sfx && window.sfx.volume) || 0.55;
    const comp = ctx.createDynamicsCompressor();
    comp.threshold.value = -12; comp.ratio.value = 5;
    master.connect(comp).connect(ctx.destination);
    const noise = ctx.createBuffer(1, ctx.sampleRate * 2, ctx.sampleRate), d = noise.getChannelData(0);
    for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
    // a 4-bit crusher for the digital crunch
    const crush = ctx.createWaveShaper(), curve = new Float32Array(1024);
    for (let i = 0; i < curve.length; i++) curve[i] = Math.round((i / 511.5 - 1) * 7) / 7;
    crush.curve = curve;
    crush.connect(master);
    const t0 = ctx.currentTime + 0.05;
    const env = (g, t, peak, a, dur) => {
      g.gain.setValueAtTime(0.0001, t);
      g.gain.exponentialRampToValueAtTime(Math.max(0.0002, peak), t + a);
      g.gain.exponentialRampToValueAtTime(0.0001, t + a + dur);
    };
    const tone = (t, f, o = {}) => {
      const osc = ctx.createOscillator(), g = ctx.createGain();
      osc.type = o.type || 'square';
      osc.frequency.setValueAtTime(f, t);
      if (o.to) osc.frequency.exponentialRampToValueAtTime(o.to, t + (o.dur || 0.2));
      env(g, t, o.gain ?? 0.1, o.a ?? 0.003, o.dur ?? 0.08);
      osc.connect(g).connect(o.dest || crush);
      osc.start(t); osc.stop(t + (o.a ?? 0.003) + (o.dur ?? 0.08) + 0.05);
    };
    const hiss = (t, dur, o = {}) => {
      const src = ctx.createBufferSource(), g = ctx.createGain(), f = ctx.createBiquadFilter();
      src.buffer = noise; src.loop = true;
      f.type = o.type || 'bandpass'; f.frequency.value = o.f || 3000; f.Q.value = o.q || 0.8;
      env(g, t, o.gain ?? 0.2, o.a ?? 0.002, dur);
      src.connect(f).connect(g).connect(o.dest || master);
      src.start(t, Math.random()); src.stop(t + dur + 0.1);
    };
    // 1. glitch stutters, denser and denser, over a drone that climbs
    for (let t = 0; t < T_FREEZE; ) {
      const k = t / T_FREEZE;
      const n = 1 + Math.floor(Math.random() * 3);
      for (let i = 0; i < n; i++) tone(t0 + t + i * 0.022, 60 + Math.random() * 1800, { gain: 0.05 + 0.1 * k, dur: 0.015 + Math.random() * 0.05 });
      if (Math.random() < 0.5) hiss(t0 + t, 0.03 + Math.random() * 0.08, { f: 800 + Math.random() * 6000, gain: 0.08 + 0.2 * k, dest: crush });
      t += 0.2 - 0.17 * k + Math.random() * 0.06;
    }
    {
      const osc = ctx.createOscillator(), osc2 = ctx.createOscillator(), g = ctx.createGain(), f = ctx.createBiquadFilter();
      osc.type = osc2.type = 'sawtooth';
      osc.frequency.setValueAtTime(38, t0); osc.frequency.exponentialRampToValueAtTime(95, t0 + T_FREEZE);
      osc2.frequency.setValueAtTime(38.6, t0); osc2.frequency.exponentialRampToValueAtTime(97, t0 + T_FREEZE);
      f.type = 'lowpass'; f.frequency.setValueAtTime(200, t0); f.frequency.exponentialRampToValueAtTime(2400, t0 + T_FREEZE);
      g.gain.setValueAtTime(0.0001, t0); g.gain.exponentialRampToValueAtTime(0.28, t0 + T_FREEZE - 0.05);
      g.gain.setValueAtTime(0.0001, t0 + T_FREEZE); // cut dead: the freeze
      osc.connect(f); osc2.connect(f); f.connect(g).connect(master);
      osc.start(t0); osc2.start(t0); osc.stop(t0 + T_FREEZE + 0.05); osc2.stop(t0 + T_FREEZE + 0.05);
    }
    // error pings with every pop-up
    for (const [t] of POPUPS) { tone(t0 + t, 660, { type: 'triangle', gain: 0.12, dur: 0.12, dest: master }); tone(t0 + t + 0.09, 495, { type: 'triangle', gain: 0.1, dur: 0.18, dest: master }); }
    // 2. silence, then the cracks: dry clicks, faster and faster
    for (let t = T_FREEZE + 0.18; t < T_SHATTER; t += 0.11 - (t - T_FREEZE) * 0.12) {
      hiss(t0 + t, 0.012, { type: 'highpass', f: 2500, gain: 0.5 });
      tone(t0 + t, 2200 + Math.random() * 2000, { type: 'sine', gain: 0.04, dur: 0.03, dest: master });
    }
    // 3. the shatter: a boom, a burst of glass and its tinkles
    {
      const osc = ctx.createOscillator(), g = ctx.createGain();
      osc.frequency.setValueAtTime(90, t0 + T_SHATTER); osc.frequency.exponentialRampToValueAtTime(28, t0 + T_SHATTER + 0.9);
      env(g, t0 + T_SHATTER, 0.9, 0.004, 1.1);
      osc.connect(g).connect(master); osc.start(t0 + T_SHATTER); osc.stop(t0 + T_SHATTER + 1.3);
    }
    hiss(t0 + T_SHATTER, 0.9, { type: 'highpass', f: 2500, gain: 0.7, a: 0.002 });
    hiss(t0 + T_SHATTER, 0.5, { f: 1200, q: 0.6, gain: 0.5 });
    for (let i = 0; i < 46; i++) {
      const t = T_SHATTER + 0.02 + Math.pow(Math.random(), 1.6) * 1.4;
      tone(t0 + t, 2600 + Math.random() * 5200, { type: 'sine', gain: 0.03 + Math.random() * 0.05, dur: 0.06 + Math.random() * 0.2, dest: master });
    }
    // 4. her entrance: a rising digital swell under the voice
    tone(t0 + T_REVEAL - 0.1, 120, { type: 'sawtooth', to: 900, gain: 0.08, a: 0.25, dur: 0.5 });
    hiss(t0 + T_REVEAL - 0.1, 0.6, { f: 4000, gain: 0.1, a: 0.3 });
    return ctx;
  }

  // ------------------------------------------------------------------ pictures
  function tinted(img, w, h, color) {
    const c = document.createElement('canvas'); c.width = w; c.height = h;
    const g = c.getContext('2d');
    g.drawImage(img, 0, 0, w, h);
    g.globalCompositeOperation = 'multiply'; g.fillStyle = color; g.fillRect(0, 0, w, h);
    g.globalCompositeOperation = 'destination-in'; g.drawImage(img, 0, 0, w, h);
    return c;
  }

  const loadImg = (src) => new Promise((res) => {
    if (!src) return res(null);
    const i = new Image();
    i.onload = () => res(i); i.onerror = () => res(null);
    i.src = src;
  });

  /** Jagged cracks running out from (cx, cy): polylines in screen pixels, each with the time it starts to grow. */
  function cracks(cx, cy, W, H) {
    const out = [], R = Math.hypot(W, H);
    for (let i = 0; i < 16; i++) {
      let a = (i / 16) * Math.PI * 2 + (Math.random() - 0.5) * 0.35, x = cx, y = cy;
      const pts = [[x, y]];
      while (x > -50 && x < W + 50 && y > -50 && y < H + 50) {
        a += (Math.random() - 0.5) * 0.5;
        const s = 18 + Math.random() * 40;
        x += Math.cos(a) * s; y += Math.sin(a) * s;
        pts.push([x, y]);
        if (Math.random() < 0.12) out.push({ pts: [[x, y], [x + Math.cos(a + 1) * 60, y + Math.sin(a + 1) * 60], [x + Math.cos(a + 1.2) * 110, y + Math.sin(a + 0.8) * 120]], at: 0.25 + Math.random() * 0.35 });
      }
      out.push({ pts, at: Math.random() * 0.15 });
    }
    // rings around the impact
    for (const r of [60, 140, 260]) {
      const pts = [];
      for (let k = 0; k <= 24; k++) { const a = (k / 24) * Math.PI * 2; const rr = r * (0.85 + Math.random() * 0.3); pts.push([cx + Math.cos(a) * rr, cy + Math.sin(a) * rr]); }
      out.push({ pts, at: 0.1 + r / R });
    }
    return out;
  }

  /** The screen cut into shards: a jittered grid, each cell split into two triangles. */
  function shards(W, H, cx, cy) {
    const cols = 11, rows = 7, P = [];
    for (let j = 0; j <= rows; j++) for (let i = 0; i <= cols; i++) {
      const edgeX = i === 0 || i === cols, edgeY = j === 0 || j === rows;
      P.push([(i / cols) * W + (edgeX ? 0 : (Math.random() - 0.5) * (W / cols) * 0.8), (j / rows) * H + (edgeY ? 0 : (Math.random() - 0.5) * (H / rows) * 0.8)]);
    }
    const out = [], p = (i, j) => P[j * (cols + 1) + i];
    for (let j = 0; j < rows; j++) for (let i = 0; i < cols; i++) {
      const tris = Math.random() < 0.5 ? [[p(i, j), p(i + 1, j), p(i + 1, j + 1)], [p(i, j), p(i + 1, j + 1), p(i, j + 1)]]
        : [[p(i, j), p(i + 1, j), p(i, j + 1)], [p(i + 1, j), p(i + 1, j + 1), p(i, j + 1)]];
      for (const tri of tris) {
        const mx = (tri[0][0] + tri[1][0] + tri[2][0]) / 3, my = (tri[0][1] + tri[1][1] + tri[2][1]) / 3;
        const dx = mx - cx, dy = my - cy, d = Math.hypot(dx, dy) || 1, sp = 260 + Math.random() * 520 + 300 * (1 - Math.min(1, d / 600));
        out.push({ tri, mx, my, vx: (dx / d) * sp, vy: (dy / d) * sp - 120 - Math.random() * 200, rot: 0, vr: (Math.random() - 0.5) * 7, delay: Math.min(0.18, d / 4000) });
      }
    }
    return out;
  }

  // ------------------------------------------------------------------ the show
  window.capriBreach = async function capriBreach(o = {}) {
    if (root) { if (o.onClose) o.onClose(); return; }
    const item = o.item || {};
    // the first moments: the live page itself starts to jitter while the capture is taken
    document.body.classList.add('capri-glitch');
    const shotP = (window.slime && window.slime.app && window.slime.app.snapshot ? window.slime.app.snapshot() : Promise.resolve(null)).catch(() => null);
    const [shotUrl] = await Promise.all([shotP, new Promise((r) => setTimeout(r, 120))]);
    const [shot, atlas] = await Promise.all([loadImg(shotUrl), loadImg(item.atlas || item.image)]);
    document.body.classList.remove('capri-glitch');

    const dpr = Math.min(2, window.devicePixelRatio || 1), W = innerWidth, H = innerHeight;
    root = document.createElement('div');
    root.id = 'capri-breach';
    const canvas = document.createElement('canvas');
    canvas.width = W * dpr; canvas.height = H * dpr;
    const g = canvas.getContext('2d');
    g.scale(dpr, dpr);
    const pops = document.createElement('div'); pops.className = 'cb-pops';
    const term = document.createElement('pre'); term.className = 'cb-term';
    const reveal = document.createElement('div'); reveal.className = 'cb-reveal';
    reveal.innerHTML = '<div class="cb-name" data-t="CAPRI">CAPRI</div><div class="cb-tier">ULTRA · COMPANION</div><div class="cb-line"></div><div class="cb-sub">Unlocked and equipped – everyone using Slime Client sees her in-game.</div><div class="cb-hint">Click to continue</div>';
    // gifts: "Gift from X" / "Gifted by X …" (set as text, the names come from players)
    if (o.rarity) reveal.querySelector('.cb-tier').textContent = `ULTRA · ${o.rarity}`;
    if (o.sub) reveal.querySelector('.cb-sub').textContent = o.sub;
    root.append(canvas, pops, term, reveal);
    document.body.append(root);

    // the screen as a picture (fall back to the page's dark background)
    const base = document.createElement('canvas'); base.width = W; base.height = H;
    const bg = base.getContext('2d');
    if (shot) bg.drawImage(shot, 0, 0, W, H); else { bg.fillStyle = '#0b0d0c'; bg.fillRect(0, 0, W, H); }
    const red = tinted(base, W, H, '#ff0000'), cyan = tinted(base, W, H, '#00ffff');
    const frameC = document.createElement('canvas'); frameC.width = W; frameC.height = H;
    const fg = frameC.getContext('2d');
    // her picture for the reveal
    let capri = null;
    if (atlas) {
      capri = document.createElement('canvas'); capri.width = 201; capri.height = 420;
      capri.getContext('2d').drawImage(atlas, 28, 46, 201, 420, 0, 0, 201, 420);
    }
    const capriRed = capri && tinted(capri, 201, 420, '#ff1e50'), capriCyan = capri && tinted(capri, 201, 420, '#30ffd0');

    const cx = W / 2, cy = H * 0.45;
    const crackSet = cracks(cx, cy, W, H);
    let shardSet = null;
    const ac = audio();
    let voice = null;
    const start = performance.now();
    let raf = 0, closable = false, closed = false, popsShown = 0, termShown = 0, frozen = null;

    const close = () => {
      if (!closable || closed) return;
      closed = true;
      root.classList.add('out');
      if (voice) voice.pause();
      setTimeout(() => {
        cancelAnimationFrame(raf);
        root.remove(); root = null;
        if (ac) ac.close().catch(() => {});
        if (o.onClose) o.onClose();
      }, 450);
    };
    root.addEventListener('mousedown', close);

    const popup = (title, text) => {
      const p = document.createElement('div');
      p.className = 'cb-pop';
      p.style.left = `${8 + Math.random() * 58}%`;
      p.style.top = `${8 + Math.random() * 60}%`;
      p.innerHTML = `<div class="cb-pop-bar"><span></span><b>×</b></div><div class="cb-pop-body"><i>!</i><p></p></div><div class="cb-pop-btn">OK</div>`;
      p.querySelector('.cb-pop-bar span').textContent = title;
      p.querySelector('p').textContent = text;
      pops.append(p);
    };

    const frame = (now) => {
      const t = (now - start) / 1000;
      g.setTransform(dpr, 0, 0, dpr, 0, 0);
      if (t < T_FREEZE) {
        // ---- 1. glitching harder and harder
        const k = t / T_FREEZE, k2 = k * k;
        fg.globalCompositeOperation = 'source-over';
        fg.fillStyle = '#000'; fg.fillRect(0, 0, W, H);
        const split = (2 + 26 * k2) * (Math.random() < 0.3 ? 2 : 1);
        fg.globalCompositeOperation = 'lighter';
        fg.drawImage(red, split, (Math.random() - 0.5) * 4 * k);
        fg.drawImage(cyan, -split, (Math.random() - 0.5) * 4 * k);
        fg.globalCompositeOperation = 'source-over';
        g.fillStyle = '#000'; g.fillRect(0, 0, W, H);
        const shake = 10 * k2;
        g.translate((Math.random() - 0.5) * shake, (Math.random() - 0.5) * shake);
        // torn into slices
        let y = 0;
        while (y < H) {
          const sh = 4 + Math.random() * (60 - 40 * k);
          const torn = Math.random() < 0.15 + 0.6 * k;
          const dx = torn ? (Math.random() - 0.5) * (30 + 260 * k2) : 0;
          g.drawImage(frameC, 0, y, W, sh, dx, y, W, sh);
          y += sh;
        }
        // flashes: inverted, red, or a dropout
        const r = Math.random();
        if (r < 0.04 + 0.12 * k) { g.globalCompositeOperation = 'difference'; g.fillStyle = '#fff'; g.fillRect(0, 0, W, H); }
        else if (r < 0.08 + 0.18 * k) { g.globalCompositeOperation = 'multiply'; g.fillStyle = '#ff1e50'; g.fillRect(0, 0, W, H); }
        else if (r < 0.1 + 0.1 * k) { g.globalCompositeOperation = 'source-over'; g.fillStyle = 'rgba(0,0,0,0.85)'; g.fillRect(0, Math.random() * H, W, 20 + Math.random() * 120); }
        g.globalCompositeOperation = 'source-over';
        // blocks of digital static
        for (let i = 0; i < 4 + 40 * k2; i++) {
          const bw = 10 + Math.random() * 120, bh = 4 + Math.random() * 24;
          g.fillStyle = ['#ff1e50', '#30ff9a', '#ffffff', '#000000', '#2a0a14'][(Math.random() * 5) | 0];
          g.globalAlpha = 0.3 + Math.random() * 0.6;
          g.fillRect(Math.random() * W, Math.random() * H, bw, bh);
        }
        g.globalAlpha = 1;
        // pop-ups and the terminal
        while (popsShown < POPUPS.length && t >= POPUPS[popsShown][0]) { popup(POPUPS[popsShown][1], POPUPS[popsShown][2]); popsShown++; }
        while (termShown < TERMINAL.length && t >= TERMINAL[termShown][0]) { term.textContent += (termShown ? '\n' : '') + TERMINAL[termShown][1]; termShown++; }
        root.style.setProperty('--jx', `${(Math.random() - 0.5) * 12 * k}px`);
        root.classList.toggle('jolt', Math.random() < 0.1 + 0.3 * k);
      } else if (t < T_SHATTER) {
        // ---- 2. frozen, silent, cracking
        if (!frozen) {
          frozen = document.createElement('canvas'); frozen.width = W; frozen.height = H;
          const f = frozen.getContext('2d');
          f.drawImage(canvas, 0, 0, W, H);
          // the pop-ups and terminal freeze into the picture too
          pops.classList.add('frozen'); term.classList.add('frozen'); root.classList.remove('jolt');
        }
        g.drawImage(frozen, 0, 0, W, H);
        const k = (t - T_FREEZE) / (T_SHATTER - T_FREEZE);
        g.lineCap = 'round'; g.lineJoin = 'round';
        for (const c of crackSet) {
          const p = Math.max(0, Math.min(1, (k - c.at) / 0.5));
          if (p <= 0) continue;
          const n = Math.max(2, Math.ceil(c.pts.length * p));
          for (const [w, col] of [[5, 'rgba(255,255,255,0.12)'], [1.6, 'rgba(255,255,255,0.9)']]) {
            g.strokeStyle = col; g.lineWidth = w; g.beginPath();
            for (let i = 0; i < n; i++) (i ? g.lineTo : g.moveTo).call(g, c.pts[i][0], c.pts[i][1]);
            g.stroke();
          }
        }
        // a white-hot point where it gives way
        const gr = g.createRadialGradient(cx, cy, 0, cx, cy, 30 + 80 * k);
        gr.addColorStop(0, `rgba(255,255,255,${0.5 + 0.5 * k})`); gr.addColorStop(1, 'rgba(255,30,80,0)');
        g.fillStyle = gr; g.fillRect(0, 0, W, H);
      } else {
        // ---- 3. shattered; 4. Capri
        if (!shardSet) {
          shardSet = shards(W, H, cx, cy);
          // the cracked picture is what breaks
          const f = frozen.getContext('2d');
          f.drawImage(canvas, 0, 0, W, H);
          pops.remove(); term.remove();
        }
        const ts = t - T_SHATTER;
        // the dark behind the screen, a red glow growing in it
        g.fillStyle = '#050206'; g.fillRect(0, 0, W, H);
        const glow = Math.min(1, Math.max(0, (t - T_REVEAL + 0.3) / 0.8));
        if (glow > 0) {
          const gr = g.createRadialGradient(cx, H * 0.48, 0, cx, H * 0.48, H * 0.75);
          gr.addColorStop(0, `rgba(255,30,80,${0.38 * glow})`); gr.addColorStop(0.5, `rgba(120,10,40,${0.18 * glow})`); gr.addColorStop(1, 'rgba(0,0,0,0)');
          g.fillStyle = gr; g.fillRect(0, 0, W, H);
          // scanlines
          g.fillStyle = 'rgba(0,0,0,0.25)';
          for (let y = 0; y < H; y += 3) g.fillRect(0, y, W, 1);
        }
        // her
        if (capri && t >= T_REVEAL) {
          const k = Math.min(1, (t - T_REVEAL) / 0.5);
          const h = H * 0.56, w = h * 201 / 420, x = cx - w / 2, y = H * 0.07;
          const glitching = k < 1 || Math.random() < 0.06;
          const off = glitching ? (1 - k) * 40 + Math.random() * 10 : 1.5;
          g.globalAlpha = k;
          g.globalCompositeOperation = 'lighter';
          g.drawImage(capriRed, x - off, y + (glitching ? (Math.random() - 0.5) * 6 : 0), w, h);
          g.drawImage(capriCyan, x + off, y, w, h);
          g.globalCompositeOperation = 'source-over';
          if (glitching) {
            // torn
            for (let i = 0; i < 12; i++) {
              const sy = Math.random() * 420, sh = 6 + Math.random() * 40, dx = (Math.random() - 0.5) * 50 * (1 - k * 0.7);
              g.drawImage(capri, 0, sy, 201, sh, x + dx, y + (sy / 420) * h, w, (sh / 420) * h);
            }
          } else g.drawImage(capri, x, y, w, h);
          g.globalAlpha = 1;
        }
        // the shards falling away
        const sk = Math.min(1, ts / 1.6);
        if (sk < 1) {
          for (const s of shardSet) {
            const tt = Math.max(0, ts - s.delay);
            const dx = s.vx * tt, dy = s.vy * tt + 900 * tt * tt, rot = s.vr * tt;
            if (s.my + dy > H + 300) continue;
            g.save();
            g.translate(s.mx + dx, s.my + dy); g.rotate(rot); g.translate(-s.mx, -s.my);
            g.beginPath(); g.moveTo(...s.tri[0]); g.lineTo(...s.tri[1]); g.lineTo(...s.tri[2]); g.closePath();
            g.save(); g.clip();
            g.globalAlpha = 1 - sk * 0.6;
            g.drawImage(frozen, 0, 0, W, H);
            g.restore();
            g.strokeStyle = `rgba(255,255,255,${0.5 * (1 - sk)})`; g.lineWidth = 1; g.stroke();
            g.restore();
          }
          // the flash of the break
          if (ts < 0.25) { g.fillStyle = `rgba(255,255,255,${0.85 * (1 - ts / 0.25)})`; g.fillRect(0, 0, W, H); }
        }
        if (t >= T_REVEAL && !root.classList.contains('show')) root.classList.add('show');
        if (t >= T_VOICE && !voice) {
          voice = new Audio('../../assets/sounds/capri-buy.wav');
          voice.volume = window.sfx && window.sfx.enabled === false ? 0 : Math.min(1, ((window.sfx && window.sfx.volume) || 0.55) * 1.6);
          const lineEl = reveal.querySelector('.cb-line'), started = performance.now();
          let dur = 4.2;
          voice.addEventListener('loadedmetadata', () => { if (isFinite(voice.duration)) dur = voice.duration; });
          voice.play().catch(() => {});
          const type = () => {
            if (closed) return;
            const p = Math.min(1, (performance.now() - started) / 1000 / dur);
            lineEl.textContent = LINE.slice(0, Math.ceil(LINE.length * p));
            if (p < 1) requestAnimationFrame(type);
          };
          type();
        }
        if (t >= T_CLOSABLE && !closable) { closable = true; root.classList.add('closable'); }
      }
      raf = requestAnimationFrame(frame);
    };
    raf = requestAnimationFrame(frame);
  };
})();
