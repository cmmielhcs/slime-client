/* Slime Client – 2.26: the screenshot gallery. A "Screenshots" tab on the Clips page: every screenshot and Photo Mode
   picture of every version and modpack, newest first, grouped by day. Click one for the big view (arrow keys, copy, show
   in folder, delete to the recycle bin) or Edit it: crop (free, 16:9, 1:1, 9:16), brightness / contrast / colour and a
   Slime frame with your name – saved as a copy next to the original (name_edit.png), the original stays untouched. */
(() => {
  const page = $('#page-clips');
  if (!page) return;
  const head = $('.page-head', page);
  const clipScroll = $('.scroll', page);
  let tab = 'clips', items = [], filter = 'all', version = 'all', loaded = false;

  // ---- tabs in the page head
  const tabs = document.createElement('div');
  tabs.className = 'seg gal-tabs';
  tabs.innerHTML = '<button data-t="clips" class="active">Clips</button><button data-t="shots">Screenshots</button>';
  head.querySelector('h2').after(tabs);
  const title = head.querySelector('h2'), sub = head.querySelector('p'), folderBtn = $('#clips-folder');
  const clipTitle = title.innerHTML, clipSub = sub.innerHTML;

  const view = document.createElement('div');
  view.className = 'scroll gal-scroll hidden';
  view.innerHTML = `<div class="gal-bar"><div class="seg gal-filter"><button data-f="all" class="active">All</button><button data-f="photo">📸 Photo Mode</button><button data-f="edit">✂ Edited</button></div>
    <select class="input gal-version"></select><span class="gal-count"></span><button class="btn btn-ghost gal-refresh" title="Look again">↻</button></div><div class="gal-grid"></div>`;
  page.append(view);
  const grid = $('.gal-grid', view);

  function setTab(t) {
    tab = t;
    tabs.querySelectorAll('button').forEach((b) => b.classList.toggle('active', b.dataset.t === t));
    clipScroll.classList.toggle('hidden', t !== 'clips');
    view.classList.toggle('hidden', t !== 'shots');
    if (folderBtn) folderBtn.classList.toggle('hidden', t !== 'clips');
    title.innerHTML = t === 'clips' ? clipTitle : 'Screenshots';
    sub.innerHTML = t === 'clips' ? clipSub : 'Every screenshot (F2) and Photo Mode picture (F6) from all your versions – click one to look, edit or share.';
    if (t === 'shots') load();
  }
  tabs.addEventListener('click', (e) => { const b = e.target.closest('button'); if (b) setTab(b.dataset.t); });
  view.querySelector('.gal-filter').addEventListener('click', (e) => {
    const b = e.target.closest('button'); if (!b) return;
    filter = b.dataset.f;
    view.querySelectorAll('.gal-filter button').forEach((x) => x.classList.toggle('active', x === b));
    render();
  });
  view.querySelector('.gal-version').addEventListener('change', (e) => { version = e.target.value; render(); });
  view.querySelector('.gal-refresh').addEventListener('click', () => load(true));

  async function load(force) {
    if (loaded && !force) return render();
    try { items = await api.gallery.list(); } catch (e) { items = []; toast(cleanError(e), 'error'); }
    loaded = true;
    const versions = [...new Set(items.map((i) => i.version))];
    const sel = view.querySelector('.gal-version');
    sel.innerHTML = `<option value="all">All versions</option>` + versions.map((v) => `<option value="${esc(v)}">${esc(label(v))}</option>`).join('');
    if (!versions.includes(version)) version = 'all';
    sel.value = version;
    render();
  }
  const label = (v) => (v.startsWith('pack:') ? ((state.packs && state.packs.list || []).find((p) => p.id === v.slice(5)) || {}).name || 'Modpack' : `Minecraft ${v}`);
  const shown = () => items.filter((i) => (filter === 'all' || (filter === 'photo' ? i.photo : i.edit)) && (version === 'all' || i.version === version));
  function dayName(t) {
    const d = new Date(t), now = new Date();
    const same = (a, b) => a.toDateString() === b.toDateString();
    if (same(d, now)) return 'Today';
    if (same(d, new Date(now - 864e5))) return 'Yesterday';
    return d.toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long', year: d.getFullYear() === now.getFullYear() ? undefined : 'numeric' });
  }

  // thumbnails load when they scroll into view
  const io = new IntersectionObserver((entries) => {
    for (const en of entries) {
      if (!en.isIntersecting) continue;
      io.unobserve(en.target);
      const el = en.target;
      api.gallery.thumb(el.dataset.id).then((t) => {
        if (!t) return el.classList.add('broken');
        el.style.backgroundImage = `url(${t.url})`;
        el.classList.add('ready');
      }).catch(() => el.classList.add('broken'));
    }
  }, { root: view, rootMargin: '400px' });

  function render() {
    const list = shown();
    view.querySelector('.gal-count').textContent = `${list.length} picture${list.length === 1 ? '' : 's'}`;
    grid.innerHTML = '';
    if (!list.length) {
      grid.innerHTML = `<div class="gal-empty"><div>📷</div><b>${items.length ? 'Nothing here with this filter' : 'No screenshots yet'}</b><p>Press <kbd>F2</kbd> in game for a screenshot, or <kbd>F6</kbd> in singleplayer for Photo Mode.</p></div>`;
      return;
    }
    let day = '';
    list.forEach((it, i) => {
      const d = dayName(it.at);
      if (d !== day) {
        day = d;
        const h = document.createElement('h4');
        h.className = 'gal-day';
        h.textContent = d;
        grid.append(h);
      }
      const card = document.createElement('button');
      card.className = 'gal-item';
      card.dataset.id = it.id;
      card.style.animationDelay = `${Math.min(i, 20) * 18}ms`;
      card.innerHTML = `${it.photo ? '<span class="gal-tag">📸</span>' : ''}${it.edit ? '<span class="gal-tag e">✂</span>' : ''}<span class="gal-time">${new Date(it.at).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</span>`;
      card.addEventListener('click', () => openViewer(list, i));
      grid.append(card);
      io.observe(card);
    });
  }

  // ===================================================================== the big view
  function openViewer(list, index) {
    let i = index;
    const ov = document.createElement('div');
    ov.className = 'gal-viewer';
    ov.innerHTML = `<div class="gv-top"><div class="gv-info"><b></b><small></small></div><div class="gv-actions">
        <button class="btn btn-accent" data-a="edit">✂ Edit</button><button class="btn btn-ghost" data-a="copy">Copy</button>
        <button class="btn btn-ghost" data-a="folder">Show in folder</button><button class="btn btn-ghost gv-del" data-a="trash" title="Moves it to the recycle bin">Delete</button>
        <button class="icon-btn" data-a="close" title="Close (Esc)"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button></div></div>
      <button class="gv-nav prev" title="Previous (←)">‹</button><div class="gv-stage"><img alt="" /><i class="spinner"></i></div><button class="gv-nav next" title="Next (→)">›</button>
      <div class="gv-strip"></div>`;
    document.body.append(ov);
    requestAnimationFrame(() => ov.classList.add('open'));
    const img = $('.gv-stage img', ov);
    const strip = $('.gv-strip', ov);
    // a small strip of the neighbours
    async function show() {
      const it = list[i];
      $('.gv-info b', ov).textContent = it.photo ? 'Photo Mode picture' : it.edit ? 'Edited picture' : 'Screenshot';
      $('.gv-info small', ov).textContent = `${new Date(it.at).toLocaleString()} · ${label(it.version)} · ${(it.size / 1048576).toFixed(1)} MB`;
      ov.classList.add('loading');
      img.classList.remove('in');
      const want = it.id;
      const url = await api.gallery.image(it.id).catch(() => null);
      if (list[i].id !== want) return;
      ov.classList.remove('loading');
      if (url) { img.src = url; requestAnimationFrame(() => img.classList.add('in')); }
      $('.prev', ov).disabled = i === 0;
      $('.next', ov).disabled = i === list.length - 1;
      strip.innerHTML = '';
      for (let k = Math.max(0, i - 4); k <= Math.min(list.length - 1, i + 4); k++) {
        const b = document.createElement('button');
        b.className = 'gv-thumb' + (k === i ? ' on' : '');
        api.gallery.thumb(list[k].id).then((t) => { if (t) b.style.backgroundImage = `url(${t.url})`; });
        b.addEventListener('click', () => { i = k; show(); });
        strip.append(b);
      }
    }
    const close = () => { removeEventListener('keydown', onKey, true); ov.classList.remove('open'); setTimeout(() => ov.remove(), 250); };
    const onKey = (e) => {
      if ($('.gal-editor')) return;
      if (e.key === 'Escape') { e.stopPropagation(); close(); }
      else if (e.key === 'ArrowLeft' && i > 0) { i--; show(); }
      else if (e.key === 'ArrowRight' && i < list.length - 1) { i++; show(); }
    };
    addEventListener('keydown', onKey, true);
    $('.prev', ov).addEventListener('click', () => { if (i > 0) { i--; show(); } });
    $('.next', ov).addEventListener('click', () => { if (i < list.length - 1) { i++; show(); } });
    ov.addEventListener('mousedown', (e) => { if (e.target === ov || e.target.classList.contains('gv-stage')) close(); });
    $('.gv-actions', ov).addEventListener('click', async (e) => {
      const b = e.target.closest('[data-a]'); if (!b) return;
      const it = list[i];
      if (b.dataset.a === 'close') return close();
      if (b.dataset.a === 'copy') { await api.gallery.copy(it.id); return toast('Copied – paste it into Discord or anywhere.'); }
      if (b.dataset.a === 'folder') return api.gallery.reveal(it.id);
      if (b.dataset.a === 'edit') return openEditor(it, img.src, async (saved) => { close(); await load(true); toast(`Saved as ${saved.name}`); });
      if (b.dataset.a === 'trash') {
        if (!b.classList.contains('sure')) { b.classList.add('sure'); b.textContent = 'Sure? Click again'; setTimeout(() => { b.classList.remove('sure'); b.textContent = 'Delete'; }, 3000); return; }
        try { await api.gallery.trash(it.id); } catch (err) { return toast(cleanError(err), 'error'); }
        items = items.filter((x) => x.id !== it.id);
        list.splice(i, 1);
        toast('Moved to the recycle bin.');
        render();
        if (!list.length) return close();
        i = Math.min(i, list.length - 1);
        b.classList.remove('sure'); b.textContent = 'Delete';
        show();
      }
    });
    show();
  }

  // ===================================================================== the editor
  const ASPECTS = [['Free', 0], ['16:9', 16 / 9], ['1:1', 1], ['9:16', 9 / 16], ['4:3', 4 / 3]];
  function openEditor(it, src, onSaved) {
    const ov = document.createElement('div');
    ov.className = 'gal-editor';
    ov.innerHTML = `<div class="ge-main"><div class="ge-stage"><canvas class="ge-cv"></canvas><div class="ge-crop"><i data-h="nw"></i><i data-h="ne"></i><i data-h="sw"></i><i data-h="se"></i></div></div></div>
      <div class="ge-side"><h3>Edit picture</h3>
        <label>Crop</label><div class="seg ge-aspect">${ASPECTS.map(([n], k) => `<button data-k="${k}" class="${k ? '' : 'active'}">${n}</button>`).join('')}</div>
        <label>Brightness <span data-v="b">100%</span></label><input type="range" class="range" data-s="b" min="50" max="150" value="100" />
        <label>Contrast <span data-v="c">100%</span></label><input type="range" class="range" data-s="c" min="50" max="160" value="100" />
        <label>Colour <span data-v="s">100%</span></label><input type="range" class="range" data-s="s" min="0" max="200" value="100" />
        <label class="switch-row ge-frame"><span>Slime frame with my name</span><input type="checkbox" /><i class="switch"></i></label>
        <div class="ge-btns"><button class="btn btn-ghost" data-a="reset">Reset</button><button class="btn btn-ghost" data-a="copy">Copy</button><button class="btn btn-accent" data-a="save">Save copy</button></div>
        <button class="btn btn-ghost ge-cancel" data-a="cancel">Cancel</button>
        <p class="ge-note">The original stays as it is – the edit is saved next to it.</p></div>`;
    document.body.append(ov);
    requestAnimationFrame(() => ov.classList.add('open'));
    const cv = $('.ge-cv', ov), g = cv.getContext('2d'), cropEl = $('.ge-crop', ov), stage = $('.ge-stage', ov);
    const st = { b: 100, c: 100, s: 100, frame: false, aspect: 0 };
    const image = new Image();
    let crop = null, scale = 1;
    image.onload = () => { fitStage(); crop = { x: 0, y: 0, w: image.width, h: image.height }; draw(); };
    image.src = src;
    function fitStage() {
      const r = stage.getBoundingClientRect();
      scale = Math.min(r.width / image.width, r.height / image.height);
      cv.width = Math.round(image.width * scale); cv.height = Math.round(image.height * scale);
    }
    const filt = () => `brightness(${st.b}%) contrast(${st.c}%) saturate(${st.s}%)`;
    function draw() {
      g.filter = filt();
      g.drawImage(image, 0, 0, cv.width, cv.height);
      g.filter = 'none';
      const off = cv.getBoundingClientRect(), so = stage.getBoundingClientRect();
      Object.assign(cropEl.style, { left: `${off.left - so.left + crop.x * scale}px`, top: `${off.top - so.top + crop.y * scale}px`, width: `${crop.w * scale}px`, height: `${crop.h * scale}px` });
      ov.querySelectorAll('[data-v]').forEach((s) => { s.textContent = `${st[s.dataset.v]}%`; });
      ov.querySelectorAll('[data-s]').forEach((r) => r.style.setProperty('--p', `${((r.value - r.min) / (r.max - r.min)) * 100}%`));
    }
    function setAspect(a) {
      st.aspect = a;
      if (!a) { crop = { x: 0, y: 0, w: image.width, h: image.height }; return draw(); }
      let w = image.width, h = w / a;
      if (h > image.height) { h = image.height; w = h * a; }
      crop = { x: (image.width - w) / 2, y: (image.height - h) / 2, w, h };
      draw();
    }
    // drag the crop box (move) or a corner (resize, keeping the aspect when one is picked)
    let drag = null;
    cropEl.addEventListener('mousedown', (e) => { e.preventDefault(); drag = { h: e.target.dataset.h || 'move', x: e.clientX, y: e.clientY, c: { ...crop } }; });
    const onMove = (e) => {
      if (!drag) return;
      const dx = (e.clientX - drag.x) / scale, dy = (e.clientY - drag.y) / scale, c = { ...drag.c }, W = image.width, H = image.height;
      if (drag.h === 'move') { c.x = Math.max(0, Math.min(W - c.w, c.x + dx)); c.y = Math.max(0, Math.min(H - c.h, c.y + dy)); }
      else {
        const left = drag.h.includes('w'), top = drag.h.includes('n');
        let w = Math.max(60, c.w + (left ? -dx : dx)), h = Math.max(60, c.h + (top ? -dy : dy));
        if (st.aspect) h = w / st.aspect;
        let x = left ? c.x + c.w - w : c.x, y = top ? c.y + c.h - h : c.y;
        if (x < 0 || y < 0 || x + w > W || y + h > H) return;
        Object.assign(c, { x, y, w, h });
      }
      crop = c;
      draw();
    };
    const onUp = () => { drag = null; };
    addEventListener('mousemove', onMove);
    addEventListener('mouseup', onUp);
    const onResize = () => { fitStage(); draw(); };
    addEventListener('resize', onResize);
    ov.querySelector('.ge-aspect').addEventListener('click', (e) => {
      const b = e.target.closest('button'); if (!b) return;
      ov.querySelectorAll('.ge-aspect button').forEach((x) => x.classList.toggle('active', x === b));
      setAspect(ASPECTS[+b.dataset.k][1]);
    });
    ov.querySelectorAll('[data-s]').forEach((r) => r.addEventListener('input', () => { st[r.dataset.s] = +r.value; draw(); }));
    ov.querySelector('.ge-frame input').addEventListener('change', (e) => { st.frame = e.target.checked; stage.classList.toggle('framed', st.frame); });

    /** The finished picture at full resolution (with the frame when it is on). */
    function render() {
      const out = document.createElement('canvas');
      const pad = st.frame ? Math.round(Math.max(crop.w, crop.h) * 0.03) : 0, strip = st.frame ? Math.round(Math.max(crop.w, crop.h) * 0.06) : 0;
      out.width = Math.round(crop.w + pad * 2); out.height = Math.round(crop.h + pad * 2 + strip);
      const o = out.getContext('2d');
      if (st.frame) {
        const css = getComputedStyle(document.documentElement);
        const accent = css.getPropertyValue('--accent').trim() || '#7cff6b';
        const gr = o.createLinearGradient(0, 0, out.width, out.height);
        gr.addColorStop(0, accent); gr.addColorStop(0.5, '#0b100d'); gr.addColorStop(1, accent);
        o.fillStyle = '#0b100d'; o.fillRect(0, 0, out.width, out.height);
        o.fillStyle = gr; o.globalAlpha = 0.55; o.fillRect(0, 0, out.width, out.height); o.globalAlpha = 1;
      }
      o.filter = filt();
      o.drawImage(image, crop.x, crop.y, crop.w, crop.h, pad, pad, crop.w, crop.h);
      o.filter = 'none';
      if (st.frame) {
        const y = pad * 2 + crop.h + strip / 2 - pad / 2, fs = Math.round(strip * 0.42);
        o.fillStyle = '#ffffff';
        o.font = `900 ${fs}px Outfit, 'Segoe UI', sans-serif`;
        o.textBaseline = 'middle';
        o.fillText('SLIME CLIENT', pad, y);
        const name = (state.profile && state.profile.name) || (user() && user().name) || '';
        o.font = `600 ${Math.round(fs * 0.8)}px Inter, 'Segoe UI', sans-serif`;
        o.textAlign = 'right';
        o.globalAlpha = 0.85;
        o.fillText(`${name ? name + ' · ' : ''}${new Date(it.at).toLocaleDateString()}`, out.width - pad, y);
        o.globalAlpha = 1;
      }
      return out;
    }
    const close = () => {
      removeEventListener('mousemove', onMove); removeEventListener('mouseup', onUp); removeEventListener('resize', onResize); removeEventListener('keydown', onKey, true);
      ov.classList.remove('open'); setTimeout(() => ov.remove(), 250);
    };
    const onKey = (e) => { if (e.key === 'Escape') { e.stopPropagation(); close(); } };
    addEventListener('keydown', onKey, true);
    ov.querySelector('.ge-btns').addEventListener('click', async (e) => {
      const b = e.target.closest('[data-a]'); if (!b) return;
      if (b.dataset.a === 'reset') {
        Object.assign(st, { b: 100, c: 100, s: 100 });
        ov.querySelectorAll('[data-s]').forEach((r) => { r.value = 100; });
        ov.querySelectorAll('.ge-aspect button').forEach((x, k) => x.classList.toggle('active', k === 0));
        return setAspect(0);
      }
      const out = render();
      if (b.dataset.a === 'copy') { await api.gallery.copy(out.toDataURL('image/png')); return toast('Copied – paste it into Discord or anywhere.'); }
      if (b.dataset.a === 'save') {
        b.classList.add('loading');
        try {
          const blob = await new Promise((r) => out.toBlob(r, 'image/png'));
          const saved = await api.gallery.save(it.id, new Uint8Array(await blob.arrayBuffer()));
          close();
          onSaved(saved);
        } catch (err) { toast(cleanError(err), 'error'); } finally { b.classList.remove('loading'); }
      }
    });
    ov.querySelector('.ge-cancel').addEventListener('click', close);
  }

  window.Gallery = { setTab, load, openEditor };
})();
