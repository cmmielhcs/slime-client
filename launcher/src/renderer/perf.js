/* Slime Client – 2.41 Launcher performance: Low / Normal / High. Picked in the first-start setup and in
   Settings → Launcher performance, and switched live (no restart).
   - low:    for weak PCs. Nothing moves on its own: no CSS animations or transitions, no blur behind panels, a still
             background, every requestAnimationFrame loop (3D previews, effects) capped at 30 fps, long lists only
             painted where you look.
   - normal: the launcher as it always was.
   - high:   for strong PCs. Extra polish on top: page and card entrances, a light that follows the mouse, glowing
             borders, springy buttons (perf.css + polishhigh.js).
   Loaded first in index.html, so the mode is set before anything is drawn; localStorage mirrors the setting for that. */
(() => {
  const KEY = 'slime-launcher-perf';
  const MODES = ['low', 'normal', 'high'];
  let mode = 'normal';
  try { const m = localStorage.getItem(KEY); if (MODES.includes(m)) mode = m; } catch {}
  const root = document.documentElement;
  root.dataset.perf = mode;

  // ------------------------------------------------------------------ Low: every animation frame loop at 30 fps
  const raf = window.requestAnimationFrame.bind(window), caf = window.cancelAnimationFrame.bind(window);
  const STEP = 1000 / 30;
  let queue = new Map(), nextId = 1, timer = 0, lastFire = 0;
  function tick(t) {
    if (t - lastFire < STEP - 2) { timer = raf(tick); return; }
    timer = 0; lastFire = t;
    const q = queue; queue = new Map();
    for (const cb of q.values()) { try { cb(t); } catch (e) { console.error(e); } }
  }
  window.requestAnimationFrame = (cb) => {
    if (mode !== 'low') return raf(cb);
    const id = -(nextId++); // negative ids are ours, so cancelAnimationFrame knows which queue to look in
    queue.set(id, cb);
    if (!timer) timer = raf(tick);
    return id;
  };
  window.cancelAnimationFrame = (id) => { if (id < 0) queue.delete(id); else caf(id); };

  // ------------------------------------------------------------------ which mode fits this PC
  function gpuName() {
    try {
      const c = document.createElement('canvas');
      const gl = c.getContext('webgl') || c.getContext('experimental-webgl');
      if (!gl) return '';
      const ext = gl.getExtension('WEBGL_debug_renderer_info');
      const name = String(ext ? gl.getParameter(ext.UNMASKED_RENDERER_WEBGL) : gl.getParameter(gl.RENDERER) || '');
      const lose = gl.getExtension('WEBGL_lose_context');
      if (lose) lose.loseContext();
      return name;
    } catch { return ''; }
  }
  /** { mode, why }: a guess from CPU threads, memory and the graphics card */
  function recommend() {
    const cores = navigator.hardwareConcurrency || 4;
    const mem = navigator.deviceMemory || 8; // Chromium reports at most 8
    const gpu = gpuName();
    const soft = /swiftshader|llvmpipe|basic render|microsoft basic|software/i.test(gpu) || !gpu;
    const discrete = /nvidia|geforce|rtx|gtx|radeon rx|radeon pro|arc a\d|arc b\d/i.test(gpu);
    const weakIgpu = /intel\(r\) (hd|uhd)|intel hd|intel uhd|vega [3-8]\b|radeon\(tm\) graphics|mali|adreno/i.test(gpu);
    if (soft) return { mode: 'low', why: 'No graphics card acceleration found', gpu };
    if (cores <= 4 || mem <= 4) return { mode: 'low', why: `${cores} CPU threads · ${mem} GB memory`, gpu };
    if (discrete && cores >= 6) return { mode: 'high', why: `${cores} CPU threads · dedicated graphics`, gpu };
    if (weakIgpu) return { mode: 'normal', why: 'Built-in graphics', gpu };
    return { mode: 'normal', why: `${cores} CPU threads`, gpu };
  }

  const listeners = new Set();
  window.Perf = {
    MODES,
    get mode() { return mode; },
    low: () => mode === 'low',
    high: () => mode === 'high',
    /** low mode, or Windows' "show animations" switched off */
    reduced: () => mode === 'low' || Boolean(window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches),
    set(m) {
      if (!MODES.includes(m) || m === mode) return;
      mode = m;
      root.dataset.perf = m;
      try { localStorage.setItem(KEY, m); } catch {}
      if (m !== 'low' && queue.size) { const q = queue; queue = new Map(); for (const cb of q.values()) raf(cb); }
      for (const f of listeners) { try { f(m); } catch (e) { console.error(e); } }
    },
    /** f(mode) after every change */
    on(f) { listeners.add(f); return () => listeners.delete(f); },
    recommend,
    cards,
    choose,
  };

  // ------------------------------------------------------------------ the picker (first-start setup + Settings)
  const T = (x) => (window.I18N ? I18N.t(x) : x);
  const esc = (x) => String(x).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]);
  const INFO = {
    low: { name: 'Low', tag: 'Smooth on every PC', text: 'No animations, no blur and a still background. For older or weaker PCs – the launcher stays smooth.' },
    normal: { name: 'Normal', tag: 'Balanced', text: 'The launcher as you know it, with its animations and the animated background.' },
    high: { name: 'High', tag: 'Max polish', text: 'Extra effects everywhere: glowing cards, a light that follows your mouse, springy buttons and smooth page moves. For strong PCs.' },
  };
  let rec = null;
  /** three cards; the one in use is marked, the one that fits this PC says so */
  function cards() {
    if (!rec) rec = recommend();
    return `<div class="lperf-grid">${MODES.map((m) => `<button class="lperf-opt lperf-${m}${m === mode ? ' on' : ''}" data-lperf="${m}" type="button">
        <span class="lperf-art" aria-hidden="true"><i></i><i></i><i></i><i></i><i></i></span>
        <span class="lperf-t"><b>${esc(T(INFO[m].name))}</b><em>${esc(T(INFO[m].tag))}</em></span>
        <small>${esc(T(INFO[m].text))}</small>
        ${rec.mode === m ? `<span class="lperf-rec">${esc(T('Recommended for your PC'))}</span>` : ''}
      </button>`).join('')}</div>`;
  }
  /** use and save a mode (saveSettings lives in app.js) */
  async function choose(m) {
    set(m);
    try { if (typeof saveSettings === 'function') await saveSettings({ launcherPerf: m }); } catch {}
    document.querySelectorAll('.lperf-opt').forEach((b) => b.classList.toggle('on', b.dataset.lperf === m));
  }
  function set(m) { window.Perf.set(m); }

  // Settings → Launcher performance
  function mountSettings() {
    const grid = document.getElementById('lperf-grid');
    if (!grid) return;
    grid.innerHTML = cards();
    grid.addEventListener('click', (e) => { const b = e.target.closest('[data-lperf]'); if (b) choose(b.dataset.lperf); });
    window.Perf.on(() => grid.querySelectorAll('.lperf-opt').forEach((b) => b.classList.toggle('on', b.dataset.lperf === mode)));
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', mountSettings); else mountSettings();
})();
