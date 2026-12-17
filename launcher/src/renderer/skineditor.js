/* Skin pixel editor (2.34): paint a new skin or change the one you wear – on the flat skin map or right on the 3D model.
 * Layers like in a paint program (show/hide, opacity, order, merge), tools (pencil, eraser, fill, picker, shade, noise),
 * undo/redo, a draft that is kept when you close it, and "Use skin" hands the result to the Change skin dialog.
 * SkinEditor.open({ image, variant, name }, (image, variant, name) => …) */
(() => {
  const S = 64;
  const $ = (q, r = document) => r.querySelector(q);
  const DRAFT = 'slime.skinDraft';

  // ------------------------------------------------------------------ the skin map: every face of every box
  const FACE_NAMES = ['Top', 'Bottom', 'Right', 'Front', 'Left', 'Back'];
  function boxFaces(u, v, w, h, d) {
    return [
      [u + d, v, w, d], [u + d + w, v, w, d],
      [u, v + d, d, h], [u + d, v + d, w, h], [u + d + w, v + d, d, h], [u + d + w + d, v + d, w, h],
    ];
  }
  function partsFor(slim) {
    const a = slim ? 3 : 4;
    return [
      ['Head', 0, 0, 8, 8, 8, false], ['Hat', 32, 0, 8, 8, 8, true],
      ['Body', 16, 16, 8, 12, 4, false], ['Jacket', 16, 32, 8, 12, 4, true],
      ['Right Arm', 40, 16, a, 12, 4, false], ['Right Sleeve', 40, 32, a, 12, 4, true],
      ['Left Arm', 32, 48, a, 12, 4, false], ['Left Sleeve', 48, 48, a, 12, 4, true],
      ['Right Leg', 0, 16, 4, 12, 4, false], ['Right Pants', 0, 32, 4, 12, 4, true],
      ['Left Leg', 16, 48, 4, 12, 4, false], ['Left Pants', 0, 48, 4, 12, 4, true],
    ];
  }
  let FACES = [];
  let faceAt = new Int16Array(S * S);
  function buildFaces(slim) {
    FACES = [];
    for (const [name, u, v, w, h, d, outer] of partsFor(slim)) {
      boxFaces(u, v, w, h, d).forEach((r, i) => FACES.push({ part: name, face: FACE_NAMES[i], x: r[0], y: r[1], w: r[2], h: r[3], outer }));
    }
    faceAt = new Int16Array(S * S).fill(-1);
    FACES.forEach((f, i) => {
      for (let y = f.y; y < f.y + f.h; y++) for (let x = f.x; x < f.x + f.w; x++) faceAt[y * S + x] = i;
    });
  }

  // ------------------------------------------------------------------ mirror (2.35): the same pixel on the other side of the body
  // Head, body, hat, jacket: mirrored inside the same box (front/back/top/bottom flipped, right side <-> left side).
  // Arms and legs: right <-> left limb, the same face flipped, its right side <-> the other limb's left side.
  const swapSide = (n) => n.replace(/^Right /, '\u0000').replace(/^Left /, 'Right ').replace('\u0000', 'Left ');
  const swapFace = (n) => (n === 'Right' ? 'Left' : n === 'Left' ? 'Right' : n);
  function mirrorPx(x, y) {
    const f = FACES[faceAt[y * S + x]];
    if (!f) return null;
    const g = FACES.find((o) => o.part === swapSide(f.part) && o.face === swapFace(f.face));
    if (!g || g.w !== f.w || g.h !== f.h) return null;
    return [g.x + (f.w - 1 - (x - f.x)), g.y + (y - f.y)];
  }
  /** the brush's pixels, plus their mirror images when Mirror is on */
  function brushAll(x, y) {
    const px = brush(x, y);
    if (!st.mirror) return px;
    const seen = new Set(px.map(([a, b]) => b * S + a)), out = [...px];
    for (const [a, b] of px) {
      const m = mirrorPx(a, b);
      if (m && !seen.has(m[1] * S + m[0])) { seen.add(m[1] * S + m[0]); out.push(m); }
    }
    return out;
  }

  // ------------------------------------------------------------------ state
  const st = {
    layers: [], active: 0, tool: 'pencil', size: 1, color: '#3aa0ff', variant: 'classic', name: '',
    target: 'base', showOuter: true, undo: [], redo: [], dirty: false, done: null, recent: [], mirror: false, strokes: 0,
  };
  const TOOLS = [
    ['pencil', 'Pencil', 'B', '<path d="M4 20l4-1 11-11-3-3L5 16z"/><path d="M14 6l3 3"/>'],
    ['eraser', 'Eraser', 'E', '<path d="M7 20h12"/><path d="M5 15l8-8 6 6-6 6H9z"/>'],
    ['fill', 'Fill', 'G', '<path d="M5 12l7-7 7 7-7 7z"/><path d="M19 15s2 2.5 2 4a2 2 0 0 1-4 0c0-1.5 2-4 2-4z"/>'],
    ['picker', 'Color picker', 'I', '<path d="M14 4l6 6-2 2-6-6z"/><path d="M12 8l-8 8v4h4l8-8"/>'],
    ['shade', 'Shade (Shift: lighten)', 'S', '<circle cx="12" cy="12" r="8"/><path d="M12 4v16a8 8 0 0 0 0-16z" fill="currentColor"/>'],
    ['noise', 'Noise', 'N', '<path d="M5 5h3v3H5zM11 8h3v3h-3zM16 5h3v3h-3zM7 13h3v3H7zM14 15h3v3h-3zM5 18h3v1H5z"/>'],
  ];
  const PALETTE = ['#000000', '#3b3b3b', '#7a7a7a', '#bdbdbd', '#ffffff', '#5c3a1e', '#8b5a2b', '#c68642', '#e0ac69', '#f1c27d',
    '#ffdbac', '#b71c1c', '#ff5d6c', '#ff9800', '#ffc94d', '#fff176', '#7cff6b', '#2fd06b', '#1b5e20', '#4db8ff', '#1565c0',
    '#0d1b52', '#c77dff', '#6a1b9a', '#ff80ab'];

  // ------------------------------------------------------------------ layers
  function newLayer(name, fromCanvas) {
    const c = document.createElement('canvas');
    c.width = S; c.height = S;
    const g = c.getContext('2d', { willReadFrequently: true });
    if (fromCanvas) g.drawImage(fromCanvas, 0, 0);
    return { id: Math.random().toString(36).slice(2), name, visible: true, opacity: 1, c, g };
  }
  const activeLayer = () => st.layers[st.active];
  const comp = document.createElement('canvas');
  comp.width = S; comp.height = S;
  const cg = comp.getContext('2d', { willReadFrequently: true });
  let compData = null;
  function composite() {
    cg.clearRect(0, 0, S, S);
    for (let i = st.layers.length - 1; i >= 0; i--) {
      const l = st.layers[i];
      if (!l.visible || l.opacity <= 0) continue;
      cg.globalAlpha = l.opacity;
      cg.drawImage(l.c, 0, 0);
    }
    cg.globalAlpha = 1;
    compData = cg.getImageData(0, 0, S, S).data;
  }

  // ------------------------------------------------------------------ undo
  function snapshot() {
    return { active: st.active, layers: st.layers.map((l) => ({ id: l.id, name: l.name, visible: l.visible, opacity: l.opacity, data: l.g.getImageData(0, 0, S, S) })) };
  }
  function restore(s) {
    st.layers = s.layers.map((x) => {
      const l = newLayer(x.name);
      Object.assign(l, { id: x.id, visible: x.visible, opacity: x.opacity });
      l.g.putImageData(x.data, 0, 0);
      return l;
    });
    st.active = Math.min(s.active, st.layers.length - 1);
    changed(true);
  }
  function pushUndo() {
    st.undo.push(snapshot());
    if (st.undo.length > 80) st.undo.shift();
    st.redo.length = 0;
  }
  function undo() {
    if (!st.undo.length) return;
    st.redo.push(snapshot());
    restore(st.undo.pop());
  }
  function redo() {
    if (!st.redo.length) return;
    st.undo.push(snapshot());
    restore(st.redo.pop());
  }

  // ------------------------------------------------------------------ colour helpers
  const hex2rgb = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
  const rgb2hex = (r, g, b) => '#' + [r, g, b].map((v) => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0')).join('');
  function hsv2rgb(h, s, v) {
    const f = (n) => { const k = (n + h * 6) % 6; return v - v * s * Math.max(0, Math.min(k, 4 - k, 1)); };
    return [f(5) * 255, f(3) * 255, f(1) * 255];
  }
  function rgb2hsv(r, g, b) {
    r /= 255; g /= 255; b /= 255;
    const mx = Math.max(r, g, b), mn = Math.min(r, g, b), d = mx - mn;
    let h = 0;
    if (d) h = mx === r ? ((g - b) / d) % 6 : mx === g ? (b - r) / d + 2 : (r - g) / d + 4;
    return [((h / 6) + 1) % 1, mx ? d / mx : 0, mx];
  }

  // ------------------------------------------------------------------ painting
  /** pixels of a brush around (x, y), kept inside the face it starts on */
  function brush(x, y) {
    const f = FACES[faceAt[y * S + x]];
    if (!f) return [];
    const out = [], r = st.size - 1;
    for (let dy = -r; dy <= r; dy++) for (let dx = -r; dx <= r; dx++) {
      if (st.size === 3 && Math.abs(dx) + Math.abs(dy) > 2) continue;
      const px = x + dx, py = y + dy;
      if (px < f.x || py < f.y || px >= f.x + f.w || py >= f.y + f.h) continue;
      out.push([px, py]);
    }
    return out;
  }
  function setPx(g, x, y, rgba) {
    const id = g.createImageData(1, 1);
    id.data.set(rgba);
    g.putImageData(id, x, y);
  }
  function pixelOf(g, x, y) {
    return g.getImageData(x, y, 1, 1).data;
  }
  const strokeDone = new Set();
  function paintAt(x, y, e) {
    if (x < 0 || y < 0 || x >= S || y >= S || faceAt[y * S + x] < 0) return;
    const l = activeLayer();
    if (!l) return;
    if (st.tool === 'picker' || e.altKey) return pick(x, y);
    if (st.tool === 'fill') {
      fill(x, y, e.shiftKey);
      const m = st.mirror && !e.shiftKey ? mirrorPx(x, y) : null;
      if (m) fill(m[0], m[1], false);
      return;
    }
    for (const [px, py] of brushAll(x, y)) {
      const k = py * S + px;
      if ((st.tool === 'shade' || st.tool === 'noise') && strokeDone.has(k)) continue;
      strokeDone.add(k);
      if (st.tool === 'eraser') l.g.clearRect(px, py, 1, 1);
      else if (st.tool === 'pencil') setPx(l.g, px, py, [...hex2rgb(st.color), 255]);
      else {
        const p = pixelOf(l.g, px, py);
        if (!p[3]) {
          // shading a pixel this layer does not have: start from what you see
          const c = compData ? compData.slice(k * 4, k * 4 + 4) : null;
          if (!c || !c[3]) continue;
          p.set(c);
        }
        let f;
        if (st.tool === 'shade') f = e.shiftKey ? 1.12 : 0.88;
        else f = 0.9 + Math.random() * 0.2;
        const lift = st.tool === 'shade' && e.shiftKey ? 8 : 0;
        setPx(l.g, px, py, [p[0] * f + lift, p[1] * f + lift, p[2] * f + lift, 255]);
      }
    }
    changed();
  }
  function pick(x, y) {
    composite();
    const k = (y * S + x) * 4;
    if (!compData[k + 3]) return toast2('Nothing to pick there');
    setColor(rgb2hex(compData[k], compData[k + 1], compData[k + 2]));
    if (st.tool === 'picker') setTool(st.prevTool || 'pencil');
  }
  function fill(x, y, everywhere) {
    const l = activeLayer();
    const img = l.g.getImageData(0, 0, S, S), d = img.data;
    const f = FACES[faceAt[y * S + x]];
    const start = (y * S + x) * 4, from = [d[start], d[start + 1], d[start + 2], d[start + 3]];
    const to = [...hex2rgb(st.color), 255];
    if (from.every((v, i) => v === to[i])) return;
    const same = (k) => Math.abs(d[k] - from[0]) + Math.abs(d[k + 1] - from[1]) + Math.abs(d[k + 2] - from[2]) + Math.abs(d[k + 3] - from[3]) < 8;
    const inside = (px, py) => everywhere ? faceAt[py * S + px] >= 0 && FACES[faceAt[py * S + px]].outer === f.outer
      : px >= f.x && py >= f.y && px < f.x + f.w && py < f.y + f.h;
    const seen = new Uint8Array(S * S), stack = [[x, y]];
    while (stack.length) {
      const [px, py] = stack.pop();
      if (px < 0 || py < 0 || px >= S || py >= S || seen[py * S + px] || !inside(px, py)) continue;
      seen[py * S + px] = 1;
      const k = (py * S + px) * 4;
      if (!same(k)) continue;
      d[k] = to[0]; d[k + 1] = to[1]; d[k + 2] = to[2]; d[k + 3] = 255;
      stack.push([px + 1, py], [px - 1, py], [px, py + 1], [px, py - 1]);
    }
    l.g.putImageData(img, 0, 0);
    changed();
  }

  // ------------------------------------------------------------------ DOM
  let root, flat, fg, view3d, viewer, hoverPx = null, painting = false, ready = false;
  function build() {
    root = document.createElement('div');
    root.className = 'se-root';
    root.innerHTML = `
      <div class="se-card">
        <header class="se-head">
          <div class="se-title"><h3>Skin Editor</h3><input class="se-name" maxlength="32" spellcheck="false" placeholder="Name your skin" /></div>
          <div class="se-head-btns">
            <button class="se-ic" data-act="undo" title="Undo (Ctrl+Z)"><svg viewBox="0 0 24 24"><path d="M9 14L4 9l5-5"/><path d="M4 9h11a5 5 0 0 1 0 10h-3"/></svg></button>
            <button class="se-ic" data-act="redo" title="Redo (Ctrl+Y)"><svg viewBox="0 0 24 24"><path d="M15 14l5-5-5-5"/><path d="M20 9H9a5 5 0 0 0 0 10h3"/></svg></button>
            <span class="se-sep"></span>
            <button class="btn btn-ghost se-sm se-hist-btn" data-act="history">History</button>
            <button class="btn btn-ghost se-sm" data-act="import">Add PNG as layer</button>
            <button class="btn btn-ghost se-sm" data-act="export">Save PNG</button>
            <button class="btn btn-accent se-use" data-act="use">Use skin</button>
            <button class="icon-btn" data-act="close" title="Close"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button>
          </div>
        </header>
        <div class="se-body">
          <aside class="se-tools"></aside>
          <section class="se-flat-wrap">
            <canvas class="se-flat"></canvas>
            <div class="se-hover"></div>
            <div class="se-draft"></div>
            <div class="se-history">
              <div class="se-hist-head"><b>History</b><button class="btn btn-accent se-sm" data-act="saveversion">Save version</button><button class="se-x" data-act="history" title="Close">✕</button></div>
              <div class="se-label">Versions of this drawing</div>
              <div class="se-versions"></div>
              <div class="se-label">Skins you used</div>
              <div class="se-used"></div>
            </div>
          </section>
          <section class="se-3d-wrap">
            <canvas class="se-3d"></canvas>
            <div class="se-3d-bar">
              <div class="se-seg" data-seg="target"><button data-v="base">Skin</button><button data-v="outer">2nd layer</button></div>
              <div class="se-seg" data-seg="variant"><button data-v="classic">4 px arms</button><button data-v="slim">3 px</button></div>
            </div>
            <div class="se-3d-tip">Paint right on the model · right mouse: turn · wheel: zoom · H: hide 2nd layer</div>
          </section>
          <aside class="se-side">
            <div class="se-label">Color</div>
            <div class="se-color">
              <canvas class="se-sv" width="160" height="110"></canvas>
              <canvas class="se-hue" width="160" height="12"></canvas>
              <div class="se-color-row"><i class="se-swatch"></i><input class="se-hex" maxlength="7" spellcheck="false" /></div>
              <div class="se-palette"></div>
              <div class="se-recent"></div>
            </div>
            <div class="se-label">Brush <span class="se-size-lbl"></span></div>
            <div class="se-seg se-sizes" data-seg="size"><button data-v="1">1</button><button data-v="2">2</button><button data-v="3">3</button></div>
            <div class="se-label se-layers-head">Layers <button class="se-mini" data-act="addlayer" title="New layer">+</button></div>
            <div class="se-layers"></div>
            <div class="se-layer-ops">
              <button class="se-mini" data-act="up" title="Move up">↑</button><button class="se-mini" data-act="down" title="Move down">↓</button>
              <button class="se-mini" data-act="dup" title="Duplicate">⧉</button><button class="se-mini" data-act="merge" title="Merge down">⤓</button>
              <button class="se-mini se-danger" data-act="del" title="Delete layer">✕</button>
            </div>
            <input class="se-opacity" type="range" min="0" max="100" value="100" title="Layer opacity" />
          </aside>
        </div>
      </div>`;
    document.body.append(root);
    flat = $('.se-flat', root);
    fg = flat.getContext('2d');
    view3d = $('.se-3d', root);

    const tools = $('.se-tools', root);
    for (const [id, label, key, svg] of TOOLS) {
      const b = document.createElement('button');
      b.className = 'se-tool';
      b.dataset.tool = id;
      b.title = `${label} (${key})`;
      b.innerHTML = `<svg viewBox="0 0 24 24">${svg}</svg><kbd>${key}</kbd>`;
      b.onclick = () => setTool(id);
      tools.append(b);
    }
    const mb = document.createElement('button');
    mb.className = 'se-tool se-mirror';
    mb.title = 'Mirror – paint both sides at once (M)';
    mb.innerHTML = '<svg viewBox="0 0 24 24"><path d="M12 3v18" stroke-dasharray="2 2"/><path d="M9 7L4 12l5 5z"/><path d="M15 7l5 5-5 5z"/></svg><kbd>M</kbd>';
    mb.onclick = () => setMirror(!st.mirror);
    tools.append(mb);
    const pal = $('.se-palette', root);
    for (const c of PALETTE) {
      const b = document.createElement('button');
      b.style.background = c;
      b.title = c;
      b.onclick = () => setColor(c);
      pal.append(b);
    }
    root.addEventListener('click', (e) => {
      const a = e.target.closest('[data-act]');
      if (a) act(a.dataset.act);
      const sb = e.target.closest('.se-seg button');
      if (sb) seg(sb.parentElement.dataset.seg, sb.dataset.v);
    });
    $('.se-name', root).addEventListener('input', (e) => { st.name = e.target.value; });
    $('.se-hex', root).addEventListener('change', (e) => {
      const v = e.target.value.trim().replace(/^#?/, '#');
      if (/^#[0-9a-f]{6}$/i.test(v)) setColor(v.toLowerCase());
      else e.target.value = st.color;
    });
    $('.se-opacity', root).addEventListener('input', (e) => {
      const l = activeLayer();
      if (!l) return;
      if (!e.target.dataset.held) { pushUndo(); e.target.dataset.held = '1'; }
      l.opacity = e.target.value / 100;
      changed(true);
    });
    $('.se-opacity', root).addEventListener('change', (e) => delete e.target.dataset.held);
    colorPicker();
    flatEvents();
    window.addEventListener('keydown', onKey, true);
    new ResizeObserver(layoutFlat).observe($('.se-flat-wrap', root));
  }

  // ------------------------------------------------------------------ colour picker (saturation/brightness square + hue bar)
  let hsv = [0.58, 0.77, 1];
  function colorPicker() {
    const sv = $('.se-sv', root), hue = $('.se-hue', root);
    const drag = (el, fn) => {
      const go = (e) => { const r = el.getBoundingClientRect(); fn(Math.max(0, Math.min(1, (e.clientX - r.left) / r.width)), Math.max(0, Math.min(1, (e.clientY - r.top) / r.height))); };
      el.addEventListener('mousedown', (e) => {
        go(e);
        const mv = (ev) => go(ev), up = () => { window.removeEventListener('mousemove', mv); window.removeEventListener('mouseup', up); remember(st.color); };
        window.addEventListener('mousemove', mv);
        window.addEventListener('mouseup', up);
      });
    };
    drag(sv, (x, y) => { hsv[1] = x; hsv[2] = 1 - y; setColor(rgb2hex(...hsv2rgb(...hsv)), true); });
    drag(hue, (x) => { hsv[0] = Math.min(0.999, x); setColor(rgb2hex(...hsv2rgb(...hsv)), true); });
  }
  function drawPicker() {
    const sv = $('.se-sv', root), g = sv.getContext('2d'), w = sv.width, h = sv.height;
    g.fillStyle = rgb2hex(...hsv2rgb(hsv[0], 1, 1));
    g.fillRect(0, 0, w, h);
    let gr = g.createLinearGradient(0, 0, w, 0);
    gr.addColorStop(0, '#fff'); gr.addColorStop(1, 'rgba(255,255,255,0)');
    g.fillStyle = gr; g.fillRect(0, 0, w, h);
    gr = g.createLinearGradient(0, 0, 0, h);
    gr.addColorStop(0, 'rgba(0,0,0,0)'); gr.addColorStop(1, '#000');
    g.fillStyle = gr; g.fillRect(0, 0, w, h);
    g.strokeStyle = hsv[2] > 0.55 ? '#000' : '#fff';
    g.lineWidth = 2;
    g.beginPath(); g.arc(hsv[1] * w, (1 - hsv[2]) * h, 5, 0, Math.PI * 2); g.stroke();
    const hu = $('.se-hue', root), hg = hu.getContext('2d');
    const hgr = hg.createLinearGradient(0, 0, hu.width, 0);
    for (let i = 0; i <= 6; i++) hgr.addColorStop(i / 6, rgb2hex(...hsv2rgb(i / 6 % 1, 1, 1)));
    hg.fillStyle = hgr; hg.fillRect(0, 0, hu.width, hu.height);
    hg.fillStyle = '#fff'; hg.fillRect(hsv[0] * hu.width - 1.5, 0, 3, hu.height);
  }
  function setColor(c, fromPicker) {
    st.color = c;
    if (!fromPicker) hsv = rgb2hsv(...hex2rgb(c));
    $('.se-swatch', root).style.background = c;
    $('.se-hex', root).value = c;
    drawPicker();
    if (!fromPicker) remember(c);
  }
  function remember(c) {
    st.recent = [c, ...st.recent.filter((x) => x !== c)].slice(0, 10);
    const box = $('.se-recent', root);
    box.innerHTML = '';
    for (const r of st.recent) {
      const b = document.createElement('button');
      b.style.background = r;
      b.title = r;
      b.onclick = () => setColor(r);
      box.append(b);
    }
  }

  // ------------------------------------------------------------------ tools, segments, actions
  function setTool(t) {
    if (t === 'picker' && st.tool !== 'picker') st.prevTool = st.tool;
    st.tool = t;
    root.querySelectorAll('.se-tool').forEach((b) => b.classList.toggle('on', b.dataset.tool === t));
    flat.style.cursor = t === 'picker' ? 'copy' : 'crosshair';
  }
  function setMirror(on) {
    st.mirror = on;
    root.querySelector('.se-mirror').classList.toggle('on', on);
    drawFlat();
    toast2(on ? 'Mirror on – the other arm, leg or side is painted too' : 'Mirror off');
  }
  function seg(which, v) {
    if (which === 'target') {
      st.target = v;
      if (viewer) viewer.playerObject.skin.setOuterLayerVisible(v === 'outer' || st.showOuter);
    } else if (which === 'variant') {
      st.variant = v;
      buildFaces(v === 'slim');
      changed(true);
    } else if (which === 'size') st.size = Number(v);
    syncSegs();
  }
  function syncSegs() {
    const vals = { target: st.target, variant: st.variant, size: String(st.size) };
    root.querySelectorAll('.se-seg').forEach((s) => s.querySelectorAll('button').forEach((b) => b.classList.toggle('on', b.dataset.v === vals[s.dataset.seg])));
    $('.se-size-lbl', root).textContent = `${st.size} px`;
  }
  async function act(a) {
    const i = st.active, L = st.layers;
    switch (a) {
      case 'undo': return undo();
      case 'redo': return redo();
      case 'close': return close();
      case 'use': return use();
      case 'export': return exportPng();
      case 'import': return importLayer();
      case 'history': return toggleHistory();
      case 'saveversion': return saveVersion(true);
      case 'addlayer':
        pushUndo();
        L.splice(i, 0, newLayer(`Layer ${L.length + 1}`));
        return changed(true);
      case 'up':
        if (i <= 0) return;
        pushUndo();
        [L[i - 1], L[i]] = [L[i], L[i - 1]]; st.active = i - 1;
        return changed(true);
      case 'down':
        if (i >= L.length - 1) return;
        pushUndo();
        [L[i + 1], L[i]] = [L[i], L[i + 1]]; st.active = i + 1;
        return changed(true);
      case 'dup': {
        pushUndo();
        const c = newLayer(`${L[i].name} copy`, L[i].c);
        c.opacity = L[i].opacity;
        L.splice(i, 0, c);
        return changed(true);
      }
      case 'merge': {
        if (i >= L.length - 1) return toast2('Nothing below to merge into');
        pushUndo();
        const below = L[i + 1];
        below.g.globalAlpha = L[i].opacity;
        below.g.drawImage(L[i].c, 0, 0);
        below.g.globalAlpha = 1;
        L.splice(i, 1);
        return changed(true);
      }
      case 'del':
        if (L.length <= 1) return toast2('A skin needs at least one layer');
        pushUndo();
        L.splice(i, 1);
        st.active = Math.min(i, L.length - 1);
        return changed(true);
    }
  }

  function renderLayers() {
    const box = $('.se-layers', root);
    box.innerHTML = '';
    st.layers.forEach((l, i) => {
      const row = document.createElement('div');
      row.className = 'se-layer' + (i === st.active ? ' on' : '') + (l.visible ? '' : ' hidden');
      row.innerHTML = `<button class="se-eye" title="Show / hide">${l.visible ? '<svg viewBox="0 0 24 24"><path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/></svg>' : '<svg viewBox="0 0 24 24"><path d="M3 3l18 18"/><path d="M10.6 5.1A10 10 0 0 1 12 5c6 0 10 7 10 7a17 17 0 0 1-3 3.6M6.2 6.3C3.6 8 2 12 2 12s4 7 10 7c1.6 0 3-.4 4.3-1"/></svg>'}</button>
        <canvas width="${S}" height="${S}"></canvas><span class="se-lname"></span><small>${Math.round(l.opacity * 100)}%</small>`;
      $('canvas', row).getContext('2d').drawImage(l.c, 0, 0);
      const nm = $('.se-lname', row);
      nm.textContent = l.name;
      nm.title = 'Double-click to rename';
      nm.ondblclick = () => {
        const inp = document.createElement('input');
        inp.value = l.name; inp.maxLength = 24; inp.className = 'se-lrename';
        nm.replaceWith(inp); inp.focus(); inp.select();
        const ok = () => { l.name = inp.value.trim() || l.name; renderLayers(); saveDraft(); };
        inp.onblur = ok;
        inp.onkeydown = (e) => { e.stopPropagation(); if (e.key === 'Enter') inp.blur(); if (e.key === 'Escape') { inp.value = l.name; inp.blur(); } };
      };
      $('.se-eye', row).onclick = (e) => { e.stopPropagation(); pushUndo(); l.visible = !l.visible; changed(true); };
      row.onclick = () => { st.active = i; renderLayers(); };
      box.append(row);
    });
    const l = activeLayer();
    if (l) $('.se-opacity', root).value = Math.round(l.opacity * 100);
  }

  // ------------------------------------------------------------------ the flat skin map
  let scale = 8, ox = 0, oy = 0;
  function layoutFlat() {
    const wrap = $('.se-flat-wrap', root), r = wrap.getBoundingClientRect();
    if (!r.width) return;
    const dpr = window.devicePixelRatio || 1;
    flat.width = Math.round(r.width * dpr); flat.height = Math.round(r.height * dpr);
    flat.style.width = r.width + 'px'; flat.style.height = r.height + 'px';
    scale = Math.max(2, Math.floor(Math.min(r.width - 24, r.height - 24) / S * dpr));
    ox = Math.round((flat.width - S * scale) / 2); oy = Math.round((flat.height - S * scale) / 2);
    drawFlat();
  }
  function drawFlat() {
    if (!fg) return;
    const W = flat.width, H = flat.height;
    fg.clearRect(0, 0, W, H);
    fg.imageSmoothingEnabled = false;
    // the 64x64 area: unused parts darker, faces with a checkerboard under see-through pixels
    fg.fillStyle = '#0a0f0c';
    fg.fillRect(ox, oy, S * scale, S * scale);
    for (const f of FACES) {
      for (let y = f.y; y < f.y + f.h; y++) for (let x = f.x; x < f.x + f.w; x++) {
        fg.fillStyle = (x + y) % 2 ? (f.outer ? '#1a1f2b' : '#1b221d') : (f.outer ? '#141823' : '#151b17');
        fg.fillRect(ox + x * scale, oy + y * scale, scale, scale);
      }
    }
    fg.drawImage(comp, ox, oy, S * scale, S * scale);
    // grid
    if (scale >= 8) {
      fg.strokeStyle = 'rgba(255,255,255,0.05)';
      fg.lineWidth = 1;
      fg.beginPath();
      for (let i = 0; i <= S; i++) {
        fg.moveTo(ox + i * scale + 0.5, oy); fg.lineTo(ox + i * scale + 0.5, oy + S * scale);
        fg.moveTo(ox, oy + i * scale + 0.5); fg.lineTo(ox + S * scale, oy + i * scale + 0.5);
      }
      fg.stroke();
    }
    // face outlines; the hovered face stands out
    const hf = hoverPx ? faceAt[hoverPx[1] * S + hoverPx[0]] : -1;
    const mp = st.mirror && hoverPx ? mirrorPx(hoverPx[0], hoverPx[1]) : null, mf = mp ? faceAt[mp[1] * S + mp[0]] : -1;
    FACES.forEach((f, i) => {
      if (i === mf && i !== hf) { fg.strokeStyle = 'rgba(77,184,255,0.8)'; fg.lineWidth = 2; fg.strokeRect(ox + f.x * scale + 0.5, oy + f.y * scale + 0.5, f.w * scale - 1, f.h * scale - 1); return; }
      fg.strokeStyle = i === hf ? 'rgba(124,255,107,0.9)' : f.outer ? 'rgba(120,160,255,0.22)' : 'rgba(255,255,255,0.16)';
      fg.lineWidth = i === hf ? 2 : 1;
      fg.strokeRect(ox + f.x * scale + 0.5, oy + f.y * scale + 0.5, f.w * scale - 1, f.h * scale - 1);
    });
    // brush preview
    if (hoverPx && st.tool !== 'fill' && st.tool !== 'picker') {
      fg.fillStyle = st.tool === 'eraser' ? 'rgba(255,93,108,0.35)' : st.color + '99';
      for (const [px, py] of brush(hoverPx[0], hoverPx[1])) fg.fillRect(ox + px * scale, oy + py * scale, scale, scale);
      if (st.mirror) {
        fg.globalAlpha = 0.55;
        for (const [px, py] of brushAll(hoverPx[0], hoverPx[1]).slice(brush(hoverPx[0], hoverPx[1]).length)) fg.fillRect(ox + px * scale, oy + py * scale, scale, scale);
        fg.globalAlpha = 1;
      }
    }
    if (hoverPx) {
      fg.strokeStyle = '#fff';
      fg.lineWidth = 1.5;
      fg.strokeRect(ox + hoverPx[0] * scale + 0.75, oy + hoverPx[1] * scale + 0.75, scale - 1.5, scale - 1.5);
    }
  }
  function flatPx(e) {
    const r = flat.getBoundingClientRect(), dpr = flat.width / r.width;
    const x = Math.floor(((e.clientX - r.left) * dpr - ox) / scale), y = Math.floor(((e.clientY - r.top) * dpr - oy) / scale);
    return x >= 0 && y >= 0 && x < S && y < S ? [x, y] : null;
  }
  let last = null;
  function line(a, b, e) {
    // every pixel between two mouse events, so fast strokes have no gaps
    let [x0, y0] = a; const [x1, y1] = b;
    const dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
    let err = dx + dy;
    for (;;) {
      paintAt(x0, y0, e);
      if (x0 === x1 && y0 === y1) break;
      const e2 = 2 * err;
      if (e2 >= dy) { err += dy; x0 += sx; }
      if (e2 <= dx) { err += dx; y0 += sy; }
    }
  }
  function beginStroke() {
    pushUndo();
    strokeDone.clear();
    painting = true;
  }
  function endStroke() {
    if (!painting) return;
    painting = false;
    last = null;
    if (['pencil', 'fill'].includes(st.tool)) remember(st.color);
    renderLayers();
    saveDraft();
    if (++st.strokes % 25 === 0) saveVersion(false);
  }
  function flatEvents() {
    flat.addEventListener('mousedown', (e) => {
      if (e.button !== 0) return;
      const p = flatPx(e);
      if (!p || faceAt[p[1] * S + p[0]] < 0) return;
      if (st.tool === 'picker' || e.altKey) return pick(p[0], p[1]);
      beginStroke();
      paintAt(p[0], p[1], e);
      last = p;
      if (st.tool === 'fill') endStroke();
    });
    flat.addEventListener('mousemove', (e) => {
      const p = flatPx(e);
      hoverPx = p;
      const f = p ? FACES[faceAt[p[1] * S + p[0]]] : null;
      const hv = $('.se-hover', root);
      hv.textContent = f ? `${f.part} · ${f.face}   ${p[0]}, ${p[1]}` : '';
      hv.classList.toggle('show', Boolean(f));
      if (painting && p && last && (p[0] !== last[0] || p[1] !== last[1])) {
        line(last, p, e);
        last = p;
      }
      drawFlat();
    });
    flat.addEventListener('mouseleave', () => { hoverPx = null; $('.se-hover', root).classList.remove('show'); drawFlat(); });
    window.addEventListener('mouseup', endStroke);
    flat.addEventListener('contextmenu', (e) => {
      // right click: pick the colour
      e.preventDefault();
      const p = flatPx(e);
      if (p && faceAt[p[1] * S + p[0]] >= 0) pick(p[0], p[1]);
    });
  }

  // ------------------------------------------------------------------ the 3D model: paint on it
  const PARTS = ['head', 'body', 'rightArm', 'leftArm', 'rightLeg', 'leftLeg'];
  function make3d() {
    viewer = new skinview3d.SkinViewer({ canvas: view3d, width: 300, height: 400 });
    viewer.fov = 40;
    viewer.zoom = 0.86;
    viewer.autoRotate = false;
    viewer.animation = null;
    viewer.globalLight.intensity = 2.6;
    viewer.cameraLight.intensity = 0.9;
    viewer.playerObject.rotation.y = 0.45;
    viewer.controls.enablePan = false;
    viewer.controls.enableZoom = true;
    // left mouse paints; the right one turns the model
    viewer.controls.mouseButtons = { LEFT: -1, MIDDLE: 1, RIGHT: 0 };
    const wrap = view3d.parentElement;
    new ResizeObserver(() => {
      const r = wrap.getBoundingClientRect();
      if (r.width > 0 && r.height > 0) viewer.setSize(r.width, r.height);
    }).observe(wrap);
    let down = false, lastHit = null;
    view3d.addEventListener('contextmenu', (e) => e.preventDefault());
    view3d.addEventListener('mousedown', (e) => {
      if (e.button !== 0) return;
      const h = hit3d(e);
      if (!h) return;
      if (st.tool === 'picker' || e.altKey) return pick(h[0], h[1]);
      beginStroke();
      down = true;
      paintAt(h[0], h[1], e);
      lastHit = h;
      if (st.tool === 'fill') { down = false; endStroke(); }
    });
    view3d.addEventListener('mousemove', (e) => {
      const h = hit3d(e);
      hoverPx = h;
      view3d.style.cursor = h ? (st.tool === 'picker' ? 'copy' : 'crosshair') : 'grab';
      const f = h ? FACES[faceAt[h[1] * S + h[0]]] : null;
      const hv = $('.se-hover', root);
      hv.textContent = f ? `${f.part} · ${f.face}   ${h[0]}, ${h[1]}` : '';
      hv.classList.toggle('show', Boolean(f));
      if (down && h && lastHit && (h[0] !== lastHit[0] || h[1] !== lastHit[1])) {
        // on the same face: fill the gap; across an edge: just the new pixel
        if (faceAt[h[1] * S + h[0]] === faceAt[lastHit[1] * S + lastHit[0]]) line(lastHit, h, e);
        else paintAt(h[0], h[1], e);
        lastHit = h;
      }
      drawFlat();
    });
    window.addEventListener('mouseup', () => { if (down) { down = false; endStroke(); } });
  }

  /** The skin pixel under the mouse on the 3D model (or null): our own ray and box test, then the face's UV. */
  function hit3d(e) {
    if (!viewer) return null;
    const r = view3d.getBoundingClientRect();
    const nx = ((e.clientX - r.left) / r.width) * 2 - 1, ny = -((e.clientY - r.top) / r.height) * 2 + 1;
    const cam = viewer.camera;
    cam.updateMatrixWorld();
    const origin = cam.position.clone().setFromMatrixPosition(cam.matrixWorld);
    const far = cam.position.clone().set(nx, ny, 0.5).unproject(cam);
    const dir = far.sub(origin).normalize();
    const hits = [];
    const skin = viewer.playerObject.skin;
    skin.updateMatrixWorld(true);
    for (const p of PARTS) {
      const part = skin[p];
      for (const outer of [false, true]) {
        if (st.target === 'outer' && !outer) continue;
        if (st.target === 'base' && outer) continue;
        const mesh = outer ? part.outerLayer : part.innerLayer;
        if (!mesh || !mesh.visible || !mesh.geometry || !mesh.geometry.parameters) continue;
        const inv = mesh.matrixWorld.clone().invert();
        const o = origin.clone().applyMatrix4(inv);
        const d = origin.clone().add(dir).applyMatrix4(inv).sub(o);
        const { width: w, height: h, depth: dp } = mesh.geometry.parameters;
        const t = slab(o, d, w / 2, h / 2, dp / 2);
        if (t == null) continue;
        const pnt = o.clone().add(d.clone().multiplyScalar(t));
        const px = uvPixel(mesh.geometry, pnt, w / 2, h / 2, dp / 2);
        if (px) hits.push({ t, px });
      }
    }
    hits.sort((a, b) => a.t - b.t);
    return hits.length ? hits[0].px : null;
  }
  function slab(o, d, hx, hy, hz) {
    let tmin = -Infinity, tmax = Infinity;
    for (const [oo, dd, hh] of [[o.x, d.x, hx], [o.y, d.y, hy], [o.z, d.z, hz]]) {
      if (Math.abs(dd) < 1e-9) { if (oo < -hh || oo > hh) return null; continue; }
      let t1 = (-hh - oo) / dd, t2 = (hh - oo) / dd;
      if (t1 > t2) [t1, t2] = [t2, t1];
      tmin = Math.max(tmin, t1); tmax = Math.min(tmax, t2);
      if (tmin > tmax) return null;
    }
    return tmax < 0 ? null : tmin >= 0 ? tmin : null;
  }
  /** BoxGeometry faces are +x, -x, +y, -y, +z, -z with 4 vertices each: find the face, then interpolate its UVs. */
  function uvPixel(geo, p, hx, hy, hz) {
    const ex = [Math.abs(p.x - hx), Math.abs(p.x + hx), Math.abs(p.y - hy), Math.abs(p.y + hy), Math.abs(p.z - hz), Math.abs(p.z + hz)];
    const face = ex.indexOf(Math.min(...ex));
    const pos = geo.attributes.position, uv = geo.attributes.uv;
    const base = face * 4;
    const v = (i) => [pos.getX(base + i), pos.getY(base + i), pos.getZ(base + i)];
    const t = (i) => [uv.getX(base + i), uv.getY(base + i)];
    const v0 = v(0), v1 = v(1), v2 = v(2);
    const e1 = v1.map((c, i) => c - v0[i]), e2 = v2.map((c, i) => c - v0[i]), q = [p.x - v0[0], p.y - v0[1], p.z - v0[2]];
    const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    const a = Math.max(0, Math.min(0.9999, dot(q, e1) / dot(e1, e1))), b = Math.max(0, Math.min(0.9999, dot(q, e2) / dot(e2, e2)));
    const u0 = t(0), u1 = t(1), u2 = t(2);
    const u = u0[0] + a * (u1[0] - u0[0]) + b * (u2[0] - u0[0]);
    const w = u0[1] + a * (u1[1] - u0[1]) + b * (u2[1] - u0[1]);
    const x = Math.floor(u * S), y = Math.floor((1 - w) * S);
    if (x < 0 || y < 0 || x >= S || y >= S || faceAt[y * S + x] < 0) return null;
    return [x, y];
  }

  // ------------------------------------------------------------------ updates
  let raf = 0;
  function changed(layersToo, quiet) {
    if (!quiet) st.dirty = true;
    composite();
    if (layersToo) renderLayers();
    if (raf) return;
    raf = requestAnimationFrame(() => {
      raf = 0;
      drawFlat();
      if (viewer) {
        viewer.loadSkin(comp, { model: st.variant === 'slim' ? 'slim' : 'default' });
        viewer.playerObject.skin.setOuterLayerVisible(st.target === 'outer' || st.showOuter);
      }
    });
    if (layersToo && !quiet) saveDraft();
  }

  // ------------------------------------------------------------------ draft (kept when you close the editor)
  let draftTimer = 0;
  function saveDraft() {
    clearTimeout(draftTimer);
    draftTimer = setTimeout(() => {
      try {
        localStorage.setItem(DRAFT, JSON.stringify({
          at: Date.now(), name: st.name, variant: st.variant, active: st.active,
          layers: st.layers.map((l) => ({ name: l.name, visible: l.visible, opacity: l.opacity, png: l.c.toDataURL() })),
        }));
      } catch {}
    }, 400);
  }
  async function loadDraft(d, keepUndo) {
    const layers = [];
    for (const x of d.layers) {
      const l = newLayer(x.name);
      Object.assign(l, { visible: x.visible, opacity: x.opacity });
      l.g.drawImage(await img(x.png), 0, 0);
      layers.push(l);
    }
    st.layers = layers;
    st.active = Math.min(d.active || 0, layers.length - 1);
    st.variant = d.variant || 'classic';
    st.name = d.name || '';
    $('.se-name', root).value = st.name;
    buildFaces(st.variant === 'slim');
    if (!keepUndo) { st.undo = []; st.redo = []; }
    syncSegs();
    changed(true);
  }
  function offerDraft() {
    const box = $('.se-draft', root);
    box.innerHTML = '';
    let d = null;
    try { d = JSON.parse(localStorage.getItem(DRAFT) || 'null'); } catch {}
    if (!d || !d.layers || !d.layers.length) return;
    const mins = Math.max(1, Math.round((Date.now() - d.at) / 60000));
    const ago = mins < 60 ? `${mins} min ago` : mins < 1440 ? `${Math.round(mins / 60)} h ago` : `${Math.round(mins / 1440)} days ago`;
    box.innerHTML = `<span>Your last drawing${d.name ? ` "${esc(d.name)}"` : ''} from ${ago}</span><button class="btn btn-accent se-sm">Continue it</button><button class="se-x" title="Dismiss">✕</button>`;
    box.classList.add('show');
    $('.btn', box).onclick = () => { box.classList.remove('show'); loadDraft(d); };
    $('.se-x', box).onclick = () => box.classList.remove('show');
  }
  const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));

  // ------------------------------------------------------------------ history (2.35): versions of the drawing + the skins you used
  const VERSIONS = 'slime.skinVersions';
  const versions = () => { try { return JSON.parse(localStorage.getItem(VERSIONS) || '[]'); } catch { return []; } };
  function saveVersion(byHand) {
    composite();
    const v = {
      at: Date.now(), name: st.name, variant: st.variant, active: st.active, auto: !byHand, preview: comp.toDataURL(),
      layers: st.layers.map((l) => ({ name: l.name, visible: l.visible, opacity: l.opacity, png: l.c.toDataURL() })),
    };
    let list = versions();
    // the same picture twice is kept once
    if (list[0] && list[0].preview === v.preview) { if (!byHand) return; list.shift(); }
    // hand-saved versions stay; the automatic ones make room first (30 at most)
    list.unshift(v);
    while (list.length > 30) { const i = list.map((x) => x.auto).lastIndexOf(true); list.splice(i >= 0 ? i : list.length - 1, 1); }
    for (;;) {
      try { localStorage.setItem(VERSIONS, JSON.stringify(list)); break; } catch { if (list.length <= 1) break; list.pop(); }
    }
    if (byHand) toast2('Version saved – find it under History');
    if (root.querySelector('.se-history').classList.contains('show')) renderHistory();
  }
  function toggleHistory() {
    const h = root.querySelector('.se-history');
    h.classList.toggle('show');
    root.querySelector('.se-hist-btn').classList.toggle('on', h.classList.contains('show'));
    if (h.classList.contains('show')) renderHistory();
  }
  const ago = (t) => {
    const m = Math.round((Date.now() - t) / 60000);
    return m < 1 ? 'just now' : m < 60 ? `${m} min ago` : m < 1440 ? `${Math.round(m / 60)} h ago` : `${Math.round(m / 1440)} days ago`;
  };
  function tile(src, title, sub, btns) {
    const t = document.createElement('div');
    t.className = 'se-htile';
    t.innerHTML = `<div class="se-hpic"><img alt="" /></div><div class="se-hinfo"><b></b><small></small></div><div class="se-hbtns"></div>`;
    headPreview(src).then((u) => ($('img', t).src = u));
    $('b', t).textContent = title;
    $('small', t).textContent = sub;
    for (const [label, fn, accent] of btns) {
      const b = document.createElement('button');
      b.className = 'btn se-sm ' + (accent ? 'btn-accent' : 'btn-ghost');
      b.textContent = label;
      b.onclick = fn;
      $('.se-hbtns', t).append(b);
    }
    return t;
  }
  /** a small front view (head + body + arms + legs) of a skin, for the history list */
  async function headPreview(src) {
    const c = await toCanvas(src), o = document.createElement('canvas');
    o.width = 16; o.height = 32;
    const g = o.getContext('2d');
    g.drawImage(c, 8, 8, 8, 8, 4, 0, 8, 8); g.drawImage(c, 40, 8, 8, 8, 4, 0, 8, 8);
    g.drawImage(c, 20, 20, 8, 12, 4, 8, 8, 12);
    g.drawImage(c, 44, 20, 4, 12, 0, 8, 4, 12); g.drawImage(c, 36, 52, 4, 12, 12, 8, 4, 12);
    g.drawImage(c, 4, 20, 4, 12, 4, 20, 4, 12); g.drawImage(c, 20, 52, 4, 12, 8, 20, 4, 12);
    return o.toDataURL();
  }
  async function renderHistory() {
    const vb = root.querySelector('.se-versions'), ub = root.querySelector('.se-used');
    vb.innerHTML = ''; ub.innerHTML = '';
    const list = versions();
    if (!list.length) vb.innerHTML = '<div class="se-hempty">Every 25 strokes a version is kept by itself – or press Save version.</div>';
    list.forEach((v, i) => vb.append(tile(v.preview, (v.name || 'Skin') + (v.auto ? '' : ' ★'), `${ago(v.at)} · ${v.layers.length} layer${v.layers.length === 1 ? '' : 's'}`, [
      ['Open', async () => { pushUndo(); await loadDraft(v, true); toast2('Version opened – Ctrl+Z takes you back'); }, true],
      ['+ Layer', async () => { pushUndo(); st.layers.splice(st.active, 0, newLayer(`${v.name || 'Version'} (${ago(v.at)})`, await toCanvas(v.preview))); changed(true); }],
      ['✕', () => { const l = versions(); l.splice(i, 1); try { localStorage.setItem(VERSIONS, JSON.stringify(l)); } catch {} renderHistory(); }],
    ])));
    let used = [];
    try { used = await api.skins.library(); } catch {}
    const cur = typeof state !== 'undefined' && state.skin ? [{ image: state.skin, variant: state.profile && state.profile.slim ? 'slim' : 'classic', name: 'Worn now' }] : [];
    used = [...cur, ...used.filter((s) => !cur.length || s.image !== cur[0].image)];
    if (!used.length) ub.innerHTML = '<div class="se-hempty">Skins you apply in the launcher show up here.</div>';
    for (const s of used) ub.append(tile(s.image, s.name || 'Skin', s.variant === 'slim' ? '3 px arms' : '4 px arms', [
      ['Open', async () => {
        pushUndo();
        st.variant = s.variant === 'slim' ? 'slim' : 'classic';
        buildFaces(st.variant === 'slim');
        st.layers = [newLayer('Paint'), newLayer(s.name || 'Skin', await toCanvas(s.image))];
        st.active = 0;
        syncSegs();
        changed(true);
        toast2(`"${s.name || 'Skin'}" opened – Ctrl+Z takes you back`);
      }, true],
      ['+ Layer', async () => { pushUndo(); st.layers.splice(st.active, 0, newLayer(s.name || 'Skin', await toCanvas(s.image))); changed(true); toast2('Added as a layer'); }],
    ]));
  }

  // ------------------------------------------------------------------ images in and out
  const img = (src) => new Promise((ok, bad) => { const i = new Image(); i.onload = () => ok(i); i.onerror = bad; i.src = src; });
  /** a skin image as a 64x64 canvas (old 64x32 skins get their left arm and leg from the right ones) */
  async function toCanvas(src) {
    const i = await img(src);
    const c = document.createElement('canvas');
    c.width = S; c.height = S;
    const g = c.getContext('2d');
    g.imageSmoothingEnabled = false;
    if (i.width === i.height) g.drawImage(i, 0, 0, S, S);
    else {
      g.drawImage(i, 0, 0, S, 32, 0, 0, S, 32);
      g.drawImage(c, 0, 16, 16, 16, 16, 48, 16, 16);
      g.drawImage(c, 40, 16, 16, 16, 32, 48, 16, 16);
    }
    return c;
  }
  /** a simple person to start from: skin, shirt, trousers, shoes – each colour on its own layer */
  function starter() {
    buildFaces(st.variant === 'slim');
    const body = newLayer('Body'), clothes = newLayer('Clothes'), face = newLayer('Face');
    const col = (l, part, c) => {
      l.g.fillStyle = c;
      for (const f of FACES) if (f.part === part) l.g.fillRect(f.x, f.y, f.w, f.h);
    };
    for (const p of ['Head', 'Body', 'Right Arm', 'Left Arm', 'Right Leg', 'Left Leg']) col(body, p, '#e0ac69');
    col(clothes, 'Body', '#2fa7c9');
    for (const p of ['Right Arm', 'Left Arm']) {
      clothes.g.fillStyle = '#2fa7c9';
      for (const f of FACES) if (f.part === p && f.face !== 'Bottom') clothes.g.fillRect(f.x, f.y, f.w, f.face === 'Top' ? f.h : 4);
    }
    for (const p of ['Right Leg', 'Left Leg']) {
      col(clothes, p, '#33468f');
      clothes.g.fillStyle = '#4a4a4a';
      for (const f of FACES) if (f.part === p && f.face !== 'Top') f.face === 'Bottom' ? clothes.g.fillRect(f.x, f.y, f.w, f.h) : clothes.g.fillRect(f.x, f.y + f.h - 3, f.w, 3);
    }
    // hair on the head, a face on the front
    face.g.fillStyle = '#4a2e14';
    for (const f of FACES) if (f.part === 'Head') f.face === 'Top' ? face.g.fillRect(f.x, f.y, f.w, f.h) : f.face !== 'Bottom' && face.g.fillRect(f.x, f.y, f.w, f.face === 'Front' ? 2 : 3);
    const fr = FACES.find((f) => f.part === 'Head' && f.face === 'Front');
    face.g.fillStyle = '#ffffff'; face.g.fillRect(fr.x + 1, fr.y + 4, 2, 1); face.g.fillRect(fr.x + 5, fr.y + 4, 2, 1);
    face.g.fillStyle = '#3b2a7a'; face.g.fillRect(fr.x + 2, fr.y + 4, 1, 1); face.g.fillRect(fr.x + 5, fr.y + 4, 1, 1);
    face.g.fillStyle = '#9c5b3a'; face.g.fillRect(fr.x + 3, fr.y + 6, 2, 1);
    return [face, clothes, body];
  }
  async function importLayer() {
    try {
      const r = await api.skins.pick();
      if (!r) return;
      pushUndo();
      const l = newLayer(r.name || 'Imported', await toCanvas(r.image));
      st.layers.splice(st.active, 0, l);
      changed(true);
      toast2(`"${l.name}" added as a layer`);
    } catch (e) {
      toast2(String(e.message || e).replace(/^Error invoking remote method '[^']+': (Error: )?/, ''));
    }
  }
  function exportPng() {
    composite();
    const a = document.createElement('a');
    a.href = comp.toDataURL('image/png');
    a.download = `${(st.name || 'skin').replace(/[^\w -]/g, '').trim() || 'skin'}.png`;
    a.click();
  }
  function use() {
    composite();
    // a skin's base layer is solid in Minecraft: tell the player when parts would show up black
    let holes = 0;
    for (let i = 0; i < FACES.length; i++) {
      const f = FACES[i];
      if (f.outer) continue;
      for (let y = f.y; y < f.y + f.h; y++) for (let x = f.x; x < f.x + f.w; x++) if (compData[(y * S + x) * 4 + 3] < 255) holes++;
    }
    saveVersion(false);
    const image = comp.toDataURL('image/png');
    const done = st.done;
    st.dirty = false;
    // it is used now: no draft to continue
    clearTimeout(draftTimer);
    try { localStorage.removeItem(DRAFT); } catch {}
    hide();
    if (done) done(image, st.variant, (st.name || 'My skin').slice(0, 32));
    if (holes) setTimeout(() => toast2(`${holes} see-through pixels on the body show as black in Minecraft`), 300);
  }

  // ------------------------------------------------------------------ open / close
  let toastEl;
  function toast2(msg) {
    if (typeof window.toast === 'function') return window.toast(msg);
    if (!toastEl) { toastEl = document.createElement('div'); toastEl.className = 'se-toast'; root.append(toastEl); }
    toastEl.textContent = msg;
    toastEl.classList.add('show');
    clearTimeout(toastEl.t);
    toastEl.t = setTimeout(() => toastEl.classList.remove('show'), 2600);
  }
  function onKey(e) {
    if (!root || !root.classList.contains('open')) return;
    if (e.target.matches('input')) return;
    const k = e.key.toLowerCase();
    if ((e.ctrlKey || e.metaKey) && k === 'z') { e.preventDefault(); e.stopPropagation(); return e.shiftKey ? redo() : undo(); }
    if ((e.ctrlKey || e.metaKey) && k === 'y') { e.preventDefault(); e.stopPropagation(); return redo(); }
    if (e.ctrlKey || e.metaKey || e.altKey) return;
    const t = TOOLS.find((x) => x[2].toLowerCase() === k);
    if (t) { setTool(t[0]); e.stopPropagation(); return; }
    if (k === 'm') { setMirror(!st.mirror); e.stopPropagation(); return; }
    if (k === '[') { seg('size', Math.max(1, st.size - 1)); return; }
    if (k === ']') { seg('size', Math.min(3, st.size + 1)); return; }
    if (k === 'h') { st.showOuter = !st.showOuter; if (viewer) viewer.playerObject.skin.setOuterLayerVisible(st.target === 'outer' || st.showOuter); toast2(st.showOuter ? '2nd layer shown' : '2nd layer hidden'); return; }
    if (e.key === 'Escape') { e.stopPropagation(); close(); }
  }
  function hide() {
    root.classList.remove('open');
  }
  function close() {
    if (st.dirty && !confirmClose) {
      confirmClose = true;
      toast2('Your drawing is kept as a draft – press close again to leave');
      setTimeout(() => (confirmClose = false), 2500);
      saveDraft();
      return;
    }
    confirmClose = false;
    saveDraft();
    hide();
  }
  let confirmClose = false;

  async function open(opts = {}, done) {
    if (!root) build();
    st.done = done;
    st.variant = opts.variant === 'slim' ? 'slim' : 'classic';
    st.name = opts.name && !/^Current skin$/.test(opts.name) ? opts.name : opts.image ? 'My skin' : 'New skin';
    st.target = 'base';
    st.undo = []; st.redo = [];
    $('.se-name', root).value = st.name;
    buildFaces(st.variant === 'slim');
    if (opts.image) {
      try {
        const base = newLayer('Skin', await toCanvas(opts.image));
        st.layers = [newLayer('Paint'), base];
      } catch {
        st.layers = starter();
      }
    } else st.layers = starter();
    st.active = 0;
    root.classList.add('open');
    if (!ready) {
      ready = true;
      make3d();
      setTool('pencil');
      setColor(st.color);
    }
    syncSegs();
    changed(true, true);
    st.dirty = false;
    layoutFlat();
    offerDraft();
  }

  window.SkinEditor = { open, image: () => { composite(); return comp.toDataURL(); }, get open_() { return Boolean(root && root.classList.contains("open")); } };
})();
