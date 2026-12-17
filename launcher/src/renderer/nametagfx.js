// The Item Shop nametag effects (Hazard, Outline, Scanner, Melt, Pop, Lava, Echo) for the launcher's previews.
// A port of the mod's NametagFx.java to canvas: the same font (Kanit), layout and maths, so the shop shows what
// everyone sees in-game. Sizes are in nametag units (one pixel of Minecraft's font); `u` is canvas pixels per unit.
window.NametagFx = (() => {
  const PAD = 5;
  const LOOP = { hazard: 1.2, outline: 3.2, scanner: 3.6, melt: 3.6, popshade: 2.6, lava: 4, echo: 2.4 };
  const FONT = 'SlimeTag';
  let fontReady = false;
  const face = new FontFace(FONT, 'url(fonts/kanit.ttf)');
  document.fonts.add(face);
  face.load().then(() => { fontReady = true; }, () => { fontReady = true; });

  const rgb = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
  const hex = (c) => '#' + c.map((v) => Math.round(Math.max(0, Math.min(255, v))).toString(16).padStart(2, '0')).join('');
  const mix = (a, b, t) => { const A = rgb(a), B = rgb(b); t = Math.max(0, Math.min(1, t)); return hex(A.map((v, k) => v + (B[k] - v) * t)); };
  const rgba = (h, a) => { const [r, g, b] = rgb(h); return `rgba(${r},${g},${b},${Math.max(0, Math.min(1, a))})`; };
  function hash(a, b) {
    let h = (Math.imul(a, 374761393) + Math.imul(b, 668265263)) | 0;
    h = Math.imul(h ^ (h >>> 13), 1274126177);
    return ((h ^ (h >>> 16)) & 0x7fffffff) / 0x7fffffff;
  }
  const smooth = (x) => { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); };

  /** The theme's second colour: the accent turned a little further round the colour wheel (as in the mod). */
  function alt(h) {
    let [r, g, b] = rgb(h).map((v) => v / 255);
    const max = Math.max(r, g, b), min = Math.min(r, g, b), d = max - min;
    let hue = 0;
    if (d) hue = max === r ? ((g - b) / d) % 6 : max === g ? (b - r) / d + 2 : (r - g) / d + 4;
    hue = ((hue / 6) + 1) % 1;
    const s = Math.max(0.45, max ? d / max : 0), v = Math.max(0.75, max);
    const H = (hue + 0.3) % 1, i = Math.floor(H * 6), f = H * 6 - i, p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
    [r, g, b] = [[v, t, p], [q, v, p], [p, v, t], [p, q, v], [t, p, v], [v, p, q]][i % 6];
    return hex([r * 255, g * 255, b * 255]);
  }

  const still = () => Boolean(window.Perf && Perf.low());
  if (window.Perf) Perf.on(() => { for (const p of live) p.done = false; });
  const scratch = () => document.createElement('canvas');
  const layer = scratch(), layer2 = scratch();

  // the height of a capital at 100px, measured once the font is there (was measured on every frame: slow on weak PCs)
  let capAt100 = 0;
  function setFont(g, u) {
    let cap = capAt100;
    if (!cap) {
      g.font = `100px ${FONT}`;
      cap = g.measureText('H').actualBoundingBoxAscent || 70;
      if (fontReady) capAt100 = cap;
    }
    const size = (100 * 7 * u) / cap;
    g.font = `${size}px ${FONT}`;
    return size;
  }

  /** {w, h} of a frame for this name in canvas pixels, and the text width. */
  function measure(name, u) {
    const g = layer.getContext('2d');
    setFont(g, u);
    const tw = g.measureText(name).width;
    return { w: Math.ceil(tw + 2 * PAD * u), h: (8 + 2 * PAD) * u, tw };
  }

  /** Where each letter starts (kerning included), measured as the width of the text before it. */
  function letters(g, name) {
    const chars = [...name], out = [];
    let before = '';
    for (const ch of chars) { out.push([ch, g.measureText(before).width]); before += ch; }
    return out;
  }

  /** A canvas the size of the frame holding the text drawn by `paint`, for compositing. */
  function offscreen(c, w, h, u, paint) {
    c.width = w; c.height = h;
    const g = c.getContext('2d');
    setFont(g, u);
    g.textBaseline = 'alphabetic';
    paint(g);
    return c;
  }

  const LAVA = ['#D0103C', '#FF2D5A', '#FF5A1F', '#FF9A14', '#FFD43B', '#FFF4B8'].map(rgb);

  /**
   * Draws frame `t` (seconds) of effect `fx` for `name` with its top-left at the canvas origin; `c1` is the wearer's
   * theme colour. `bg` draws Minecraft's dark box behind the name.
   */
  function draw(g, fx, name, t, c1, u, bg = true) {
    const L = LOOP[fx] || 2.4;
    t = ((t % L) + L) % L;
    const { w, h, tw } = measure(name, u);
    const ox = PAD * u, oy = PAD * u, base = oy + 7 * u;
    g.save();
    setFont(g, u);
    g.textBaseline = 'alphabetic';
    if (bg) { g.fillStyle = 'rgba(0,0,0,0.25)'; g.fillRect(ox - u, oy - u, tw + 2 * u, 10 * u); }
    const text = (gg, x = 0, y = 0) => gg.fillText(name, ox + x, base + y);
    switch (fx) {
      case 'hazard': {
        g.save(); g.filter = `blur(${1.6 * u * 0.6}px)`; g.fillStyle = 'rgba(0,0,0,0.75)'; text(g, 1.1 * u, 1.4 * u); g.restore();
        g.lineJoin = 'round'; g.lineWidth = 1.3 * u; g.strokeStyle = '#141414'; g.strokeText(name, ox, base);
        const A = offscreen(layer, w, h, u, (a) => {
          a.fillStyle = '#FFD21F'; text(a);
          a.globalCompositeOperation = 'source-atop';
          const period = 3.4 * u, band = period * 0.5, phase = (t / L) * period;
          a.fillStyle = '#1B1B1B';
          for (let x = -h - period + phase; x < w + period; x += period) {
            a.beginPath(); a.moveTo(x, 0); a.lineTo(x + band, 0); a.lineTo(x + band + h, h); a.lineTo(x + h, h); a.closePath(); a.fill();
          }
          let seed = 7;
          for (const ch of name) seed = (Math.imul(seed, 31) + ch.charCodeAt(0)) | 0;
          for (let i = 0; i < (tw / u) * 1.6; i++) {
            const r = (k) => hash(seed + i * 7, k);
            const x = ox + r(1) * tw, y = oy - u + r(2) * 10 * u, s = (0.25 + r(3) * 0.9) * u;
            a.fillStyle = r(4) < 0.6 ? `rgba(42,36,24,${0.25 + r(5) * 0.35})` : `rgba(255,244,192,${0.18 + r(5) * 0.2})`;
            a.beginPath(); a.ellipse(x, y, (s * (0.6 + r(6))) / 2, (s * (0.4 + r(7) * 0.6)) / 2, 0, 0, Math.PI * 2); a.fill();
          }
          a.strokeStyle = 'rgba(255,255,255,0.22)'; a.lineWidth = 0.5 * u; a.strokeText(name, ox, base + 0.6 * u);
        });
        g.drawImage(A, 0, 0);
        break;
      }
      case 'outline': {
        g.fillStyle = rgba(mix(c1, '#2B2536', 0.82), 0.6); text(g);
        g.save(); g.filter = `blur(${1.4 * u * 0.6}px)`; g.strokeStyle = rgba(c1, 0.32); g.lineWidth = 0.6 * u; g.strokeText(name, ox, base); g.restore();
        const period = 10 * u;
        g.setLineDash([7 * u, 3 * u]); g.lineDashOffset = period * 2 * (1 - t / L);
        g.lineCap = 'round'; g.lineJoin = 'round'; g.lineWidth = 0.45 * u; g.strokeStyle = mix(c1, '#FFFFFF', 0.18);
        g.strokeText(name, ox, base);
        g.setLineDash([]);
        break;
      }
      case 'scanner': {
        const p = 0.5 - 0.5 * Math.cos((t / L) * Math.PI * 2), dir = Math.sin((t / L) * Math.PI * 2) >= 0 ? 1 : -1;
        const bar = ox - 1.5 * u + p * (tw + 3 * u);
        g.fillStyle = rgba(mix('#FFFFFF', c1, 0.12), 0.34); text(g);
        const x0 = bar, x1 = bar - dir * 16 * u;
        const A = offscreen(layer, w, h, u, (a) => {
          a.fillStyle = '#fff'; text(a);
          a.globalCompositeOperation = 'source-in';
          const gr = a.createLinearGradient(x0, 0, x1, 0);
          gr.addColorStop(0, mix('#FFFFFF', c1, 0.45)); gr.addColorStop(0.12, 'rgba(255,255,255,0.95)'); gr.addColorStop(1, 'rgba(255,255,255,0)');
          a.fillStyle = gr; a.fillRect(Math.min(x0, x1), 0, Math.abs(x1 - x0), h);
        });
        g.drawImage(A, 0, 0);
        const top = oy - 2 * u, bh = 12 * u;
        for (const [lw, al] of [[3.4, 0.08], [2.2, 0.16], [1.4, 0.3]]) {
          const ww = lw * u;
          g.fillStyle = rgba(c1, al); g.beginPath(); g.roundRect(bar - ww / 2, top - ww / 3, ww, bh + ww / 1.5, ww / 2); g.fill();
        }
        g.fillStyle = mix(c1, '#FFFFFF', 0.25); g.beginPath(); g.roundRect(bar - 0.45 * u, top, 0.9 * u, bh, 0.45 * u); g.fill();
        break;
      }
      case 'melt': {
        const body = mix(c1, '#FFFFFF', 0.08), top = base - 7 * u;
        letters(g, name).forEach(([ch, x], i) => {
          const start = hash(i, 11) * 0.72 * L, uu = ((((t - start) % L) + L) % L) / 1.15;
          const bump = uu < 1 ? Math.pow(Math.sin(Math.PI * uu), 1.4) : 0;
          if (bump <= 0.001) { g.fillStyle = body; g.fillText(ch, ox + x, base); return; }
          const dy = bump * 2.6 * u, stretch = 1 + 0.32 * bump;
          for (let k = 0; k <= 6; k++) {
            const kk = k / 6;
            g.save(); g.translate(0, top + dy * kk); g.scale(1, 1 + (stretch - 1) * kk); g.translate(0, -top);
            g.fillStyle = rgba(body, k === 6 ? 0.85 : 0.16); g.fillText(ch, ox + x, base); g.restore();
          }
        });
        break;
      }
      case 'popshade': {
        letters(g, name).forEach(([ch, x], i) => {
          const k = (((t / L - i * 0.085) % 1) + 1) % 1, jump = k < 0.24 ? Math.sin((Math.PI * k) / 0.24) : 0;
          g.fillStyle = c1; g.fillText(ch, ox + x, base + 0.7 * u);
          g.fillStyle = '#F5F0FF'; g.fillText(ch, ox + x - 0.2 * u * jump, base - 2.6 * u * jump);
        });
        break;
      }
      case 'lava': {
        const W = (t / L) * Math.PI * 2;
        const fat = (a, color) => { a.fillStyle = color; a.strokeStyle = color; a.lineWidth = 0.55 * u; a.lineJoin = 'round'; text(a); a.strokeText(name, ox, base); };
        g.save(); g.filter = `blur(${2.4 * u * 0.6}px)`; g.globalAlpha = (0.7 + 0.15 * Math.sin(W * 2)) * 0.9; fat(g, '#FF5A14'); g.restore();
        const A = offscreen(layer, w, h, u, (a) => fat(a, '#fff'));
        const ag = A.getContext('2d'), img = ag.getImageData(0, 0, w, h), d = img.data, k4 = 4 / u;
        for (let y = 0; y < h; y++) {
          for (let x = 0; x < w; x++) {
            const i = (y * w + x) * 4;
            if (!d[i + 3]) continue;
            const X = x * k4, Y = y * k4;
            let v = 0.5 + 0.3 * Math.sin(X * 0.07 + Y * 0.05 - W) + 0.22 * Math.sin(X * 0.033 - Y * 0.11 + 2 * W + 1.7) + 0.16 * Math.sin((X - Y) * 0.09 + W + 4.1);
            v = smooth((v - 0.12) / 0.86) * (LAVA.length - 1);
            const s0 = Math.min(LAVA.length - 2, Math.floor(v)), f = v - s0, A0 = LAVA[s0], B0 = LAVA[s0 + 1];
            d[i] = A0[0] + (B0[0] - A0[0]) * f; d[i + 1] = A0[1] + (B0[1] - A0[1]) * f; d[i + 2] = A0[2] + (B0[2] - A0[2]) * f;
          }
        }
        ag.putImageData(img, 0, 0);
        g.drawImage(A, 0, 0);
        break;
      }
      default: { // echo
        const c2 = alt(c1), a = 0.5 + 0.5 * Math.sin((t / L) * Math.PI * 2);
        for (const [color, dx] of [[c1, -(1.2 + 3.6 * a) * u], [c2, (1.2 + 3.6 * (1 - a)) * u]]) {
          g.save(); g.filter = `blur(${1.1 * u * 0.6}px)`; g.fillStyle = rgba(color, 0.85); text(g, dx); text(g, dx); g.restore();
        }
        g.fillStyle = rgba(c1, 0.9 * a); text(g, -0.6 * u * a);
        g.fillStyle = rgba(c2, 0.9 * (1 - a)); text(g, 0.6 * u * (1 - a));
        g.fillStyle = '#F7F4FF'; text(g);
      }
    }
    g.restore();
  }

  // one ticker redraws every live preview, at the 20 frames a second the game's sheets have
  const live = new Set();
  let ticking = false;
  function tick() {
    for (const p of live) {
      if (!p.canvas.isConnected) { live.delete(p); continue; }
      if (p.canvas.__vis === false) continue; // off screen (app.js whenSeen)
      if (still() && p.done) continue; // Low launcher performance: one still picture
      paint(p);
    }
    if (live.size) setTimeout(() => requestAnimationFrame(tick), 50); else ticking = false;
  }
  function paint(p) {
    const name = p.name(), unit = p.unit, c = p.canvas;
    const { w, h } = measure(name, unit);
    if (c.width !== w || c.height !== h) { c.width = w; c.height = h; }
    const g = c.getContext('2d');
    g.clearRect(0, 0, w, h);
    if (!fontReady) return;
    draw(g, p.fx, name, still() ? (LOOP[p.fx] || 2) * 0.35 : performance.now() / 1000, p.color(), unit, p.bg);
    p.done = true;
  }

  /**
   * A live preview canvas of `fx`. `name` and `color` are functions, so a new name or theme colour shows on the next
   * frame. The canvas sizes itself to the name; style its CSS height to scale it.
   */
  function canvas(fx, { name, color, unit = 3, bg = false, className = '' }) {
    const c = document.createElement('canvas');
    c.className = `nametag-fx ${className}`.trim();
    const p = { canvas: c, fx, name, color, unit, bg };
    live.add(p);
    paint(p);
    if (!ticking) { ticking = true; requestAnimationFrame(tick); }
    return c;
  }

  return { canvas, draw, measure, alt, LOOP, PAD };
})();
