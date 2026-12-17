/* Slime Client – 2.19: the clip editor and shared clips. Cut a clip to the part you want, put text on it (drag it
   where you like), change the speed, add a filter and the Slime watermark – then save it as a video or share it:
   it is uploaded to the Slime server (kept 14 days), you get a link and can send it to friends, who find it under
   "Shared with you" on their Clips page. Uses app.js's helpers. */
(() => {
  const CE = (window.CE = {});
  const req = (m, p, b) => (window.R ? R.req(m, p, b) : api.account.request(m, p, b).then((r) => r.result));
  const online = () => Boolean(state.account && state.account.online && !state.account.offline);
  const FILTERS = { none: ['None', 'none'], vivid: ['Vivid', 'saturate(1.6) contrast(1.1)'], mono: ['Mono', 'grayscale(1) contrast(1.15)'],
    warm: ['Warm', 'sepia(0.35) saturate(1.3) hue-rotate(-10deg)'], cool: ['Cool', 'saturate(1.2) hue-rotate(18deg) brightness(1.05)'], retro: ['Retro', 'sepia(0.6) contrast(1.2) brightness(0.95)'] };
  const STYLES = { outline: 'Outline', glow: 'Glow', box: 'Box', impact: 'Big' };
  const COLORS = ['#FFFFFF', '#7CFF6B', '#FFD65C', '#FF4D8D', '#4DB8FF', '#C77DFF'];
  const MAX_W = 1280; // shared clips are at most 1280 wide (smaller upload)

  // ===================================================================== drawing (preview and export share it)
  function drawText(g, t, W, H) {
    const size = Math.round(H * (t.size || 0.08) * (t.style === 'impact' ? 1.5 : 1));
    g.save();
    g.font = `${t.style === 'impact' ? 900 : 800} ${size}px Outfit, "Segoe UI", sans-serif`;
    g.textAlign = 'center'; g.textBaseline = 'middle';
    const x = t.x * W, y = t.y * H, w = g.measureText(t.text).width;
    if (t.style === 'box') {
      g.fillStyle = 'rgba(0,0,0,0.6)';
      g.beginPath(); g.roundRect(x - w / 2 - size * 0.4, y - size * 0.7, w + size * 0.8, size * 1.4, size * 0.3); g.fill();
    }
    if (t.style === 'glow') { g.shadowColor = t.color; g.shadowBlur = size * 0.6; }
    if (t.style === 'outline' || t.style === 'impact') { g.lineWidth = Math.max(2, size * 0.14); g.strokeStyle = '#000'; g.lineJoin = 'round'; g.strokeText(t.text, x, y); }
    g.fillStyle = t.color;
    g.fillText(t.text, x, y);
    g.restore();
    return { x: x - w / 2, y: y - size * 0.7, w, h: size * 1.4 };
  }
  function drawFrame(g, img, ed, i, W, H) {
    if (!img) return;
    g.filter = FILTERS[ed.filter][1];
    g.drawImage(img, 0, 0, W, H);
    g.filter = 'none';
    const at = (i - ed.from) / ed.fps; // seconds into the cut clip
    for (const t of ed.texts) if (t.text && at >= (t.start || 0) && (t.end == null || at <= t.end)) drawText(g, t, W, H);
    if (ed.watermark && ed.logo) {
      const s = Math.round(H * 0.06);
      g.globalAlpha = 0.85;
      g.drawImage(ed.logo, W - s * 4.6, H - s * 1.5, s, s);
      g.font = `800 ${Math.round(s * 0.55)}px Outfit, "Segoe UI", sans-serif`; g.textBaseline = 'middle'; g.textAlign = 'left';
      g.lineWidth = 3; g.strokeStyle = 'rgba(0,0,0,0.6)'; g.strokeText('SLIME', W - s * 3.4, H - s); g.fillStyle = '#fff'; g.fillText('SLIME', W - s * 3.4, H - s);
      g.globalAlpha = 1;
    }
  }

  // 2.37: frames load in the background, in order, a few at a time – the editor opens at once and plays what is there
  function lazyFrames(urls) {
    const imgs = urls.map((u) => { const im = new Image(); im.decoding = 'async'; im.dataset.src = u; return im; });
    const whenReady = (im) => (im.ready ? Promise.resolve() : new Promise((r) => { im.addEventListener('load', r); im.addEventListener('error', r); }));
    let next = 0;
    const pump = () => {
      if (next >= imgs.length) return;
      const im = imgs[next++];
      const done = () => { im.ready = true; pump(); };
      im.addEventListener('load', done, { once: true });
      im.addEventListener('error', done, { once: true });
      im.src = im.dataset.src;
    };
    for (let k = 0; k < 6; k++) pump();
    imgs.first = () => whenReady(imgs[0]);
    imgs.all = () => Promise.all(imgs.map(whenReady));
    /** frame i, or the nearest one before it that has loaded */
    imgs.at = (i) => { for (let j = i; j >= 0; j--) if (imgs[j].ready && imgs[j].naturalWidth) return imgs[j]; return null; };
    return imgs;
  }

  // ===================================================================== export: the cut frames played once onto a recorded canvas
  /** → { data, ext } – 2.39.3: 'mp4' (H.264 + AAC, the graphics card) for saving; sharing stays WebM */
  async function record(ed, maxW, bps, format = 'webm') {
    // 2.39.3: the frame-exact path reads the frames itself (a few ahead) – only the old recorder needs all of them
    if (ed.imgs.all && !window.ClipVideo) await ed.imgs.all();
    else if (ed.imgs.first) await ed.imgs.first();
    const W0 = ed.imgs[0].width, H0 = ed.imgs[0].height, k = Math.min(1, maxW / W0);
    const W = Math.round((W0 * k) / 2) * 2, H = Math.round((H0 * k) / 2) * 2;
    const rec = document.createElement('canvas');
    rec.width = W; rec.height = H;
    const g = rec.getContext('2d');
    // 2.39.2: frame-exact encoding (WebCodecs) – every frame gets its own time stamp, so the video can no longer turn
    // into slow motion when the PC (or a launcher in the background) can't draw the frames in real time
    if (window.ClipVideo) {
      const srcFps = ed.fps * ed.speed, outFps = Math.min(60, srcFps), count = ed.to - ed.from + 1;
      const frames = Math.max(1, Math.round((count / srcFps) * outFps));
      let audio = null;
      if (ed.audio && ed.voice && ed.from / ed.fps < ed.audio.duration) {
        audio = ed.audio;
        audio.startAt = ed.from / ed.fps;
      }
      const getFrame = ClipVideo.frames(ed.imgs.map((im) => im.dataset.src || im.src));
      const out = await ClipVideo.encode({
        format, width: W, height: H, fps: outFps, frames, audio, rate: ed.speed, bps,
        draw: async (n, ctx) => { const i = Math.min(ed.to, ed.from + Math.floor((n * srcFps) / outFps)); drawFrame(ctx, await getFrame(i), ed, i, W, H); },
        onProgress: ed.onProgress,
      }).catch((e) => { console.warn('clip encode failed, recording instead', e); return null; });
      if (out) return out;
      if (ed.imgs.all) await ed.imgs.all();
    }
    drawFrame(g, ed.imgs[ed.from], ed, ed.from, W, H);
    // 2.37: clips can have up to 100 FPS – the video keeps up to 60
    const stream = rec.captureStream(Math.max(30, Math.min(60, Math.round(ed.fps * ed.speed))));
    // 2.37: the voice chat recorded with the clip goes into the video as its sound
    let ac = null, voice = null;
    if (ed.audio && ed.voice) {
      ac = new AudioContext({ sampleRate: 48000 });
      const dest = ac.createMediaStreamDestination();
      voice = ac.createBufferSource();
      voice.buffer = ed.audio;
      voice.playbackRate.value = ed.speed;
      voice.connect(dest);
      dest.stream.getAudioTracks().forEach((t) => stream.addTrack(t));
    }
    const vp9 = voice ? 'video/webm;codecs=vp9,opus' : 'video/webm;codecs=vp9';
    const mr = new MediaRecorder(stream, { mimeType: MediaRecorder.isTypeSupported(vp9) ? vp9 : 'video/webm', videoBitsPerSecond: bps, audioBitsPerSecond: 128000 });
    const chunks = [];
    mr.ondataavailable = (ev) => ev.data.size && chunks.push(ev.data);
    const stopped = new Promise((res) => (mr.onstop = res));
    mr.start();
    if (voice && ed.from / ed.fps < ed.audio.duration) voice.start(0, ed.from / ed.fps);
    const step = 1000 / (ed.fps * ed.speed), t0 = performance.now();
    for (let i = ed.from; i <= ed.to; i++) {
      drawFrame(g, ed.imgs[i], ed, i, W, H);
      ed.onProgress && ed.onProgress((i - ed.from) / Math.max(1, ed.to - ed.from));
      const due = t0 + (i - ed.from + 1) * step;
      await sleep(Math.max(0, due - performance.now()));
    }
    mr.stop();
    await stopped;
    if (ac) { try { voice.stop(); } catch {} ac.close().catch(() => {}); }
    return { data: new Uint8Array(await new Blob(chunks, { type: 'video/webm' }).arrayBuffer()), ext: 'webm' };
  }

  // ===================================================================== the editor
  CE.open = async function open(c) {
    const frames = await api.clips.frames(c.id).catch(() => []);
    if (!frames.length) return toast('This clip has no frames.', 'error');
    const ov = document.createElement('div');
    ov.className = 'modal open clip-modal';
    ov.innerHTML = '<div class="modal-card cx"><div class="empty">Loading the clip…</div></div>';
    document.body.append(ov);
    const imgs = lazyFrames(frames);
    await imgs.first();
    const logo = await loadImage(state.catalog.icon).catch(() => null);
    // 2.37: voice chat audio (clip.wav), played with the clip and put into the video
    let actx = null, abuf = null;
    try {
      const wav = await api.clips.audio(c.id);
      if (wav) { actx = new AudioContext(); abuf = await actx.decodeAudioData(new Uint8Array(wav).buffer); }
    } catch { abuf = null; }
    const ed = { audio: abuf, voice: true, imgs, logo, fps: c.fps || 20, from: 0, to: imgs.length - 1, speed: 1, filter: 'none', watermark: true, texts: [], sel: -1 };
    const len = (n) => `${(n / ed.fps / ed.speed).toFixed(1)}s`;
    ov.querySelector('.cx').innerHTML = `
      <div class="cx-head"><b>Clip editor</b><small>${esc(c.server || c.world || 'Clip')} · ${new Date(c.at || Date.now()).toLocaleString()}</small>
        <button class="icon-btn cx-x" title="Close"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button></div>
      <div class="cx-main">
        <div class="cx-stage"><canvas class="cx-canvas"></canvas><span class="cx-hint">Drag the text to move it</span></div>
        <div class="cx-side">
          <div class="cx-sec"><h5>Text</h5>
            <div class="cx-row"><input id="cx-text" maxlength="60" placeholder="Type something…"><button class="btn btn-accent" id="cx-add">Add</button></div>
            <div class="cx-texts" id="cx-texts"></div>
            <div class="cx-tedit hidden" id="cx-tedit">
              <div class="cx-chips" id="cx-colors"></div>
              <div class="cx-chips" id="cx-styles"></div>
              <label class="cx-lab">Size <input type="range" class="range" id="cx-size" min="0.04" max="0.16" step="0.005"></label>
              <div class="cx-row"><button class="btn btn-ghost" id="cx-tnow">Show from here</button><button class="btn btn-ghost" id="cx-tend">…until here</button><button class="btn btn-ghost" id="cx-tall">Whole clip</button></div>
            </div></div>
          <div class="cx-sec"><h5>Speed</h5><div class="cx-chips" id="cx-speed"></div></div>
          <div class="cx-sec"><h5>Filter</h5><div class="cx-chips" id="cx-filter"></div></div>
          <label class="cx-check"><input type="checkbox" id="cx-wm" checked> Slime watermark</label>
          ${abuf ? '<label class="cx-check"><input type="checkbox" id="cx-voice" checked> Sound (game + voice chat)</label>' : ''}
        </div>
      </div>
      <div class="cx-time">
        <button class="btn btn-ghost cx-pp" id="cx-pp">Pause</button>
        <div class="cx-track" id="cx-track"><div class="cx-strip" id="cx-strip"></div><div class="cx-sel" id="cx-sel"></div>
          <i class="cx-handle" data-h="from"></i><i class="cx-handle" data-h="to"></i><i class="cx-head-line" id="cx-playhead"></i></div>
        <span class="cx-len" id="cx-len"></span>
      </div>
      <div class="cx-actions">
        <button class="btn btn-ghost danger" id="cx-del">Delete</button><button class="btn btn-ghost" id="cx-folder">Show file</button>
        <span class="cx-prog hidden" id="cx-prog"><i></i></span><span class="spacer"></span>
        <button class="btn btn-ghost" id="cx-save">Save as video</button>
        <button class="btn btn-accent" id="cx-share">Share</button>
      </div>`;
    const cv = $('.cx-canvas', ov), g = cv.getContext('2d');
    const W0 = imgs[0].width, H0 = imgs[0].height, k = Math.min(1, 1280 / W0);
    cv.width = Math.round(W0 * k); cv.height = Math.round(H0 * k);
    let i = 0, playing = true, raf = 0, clock = null, src = null;
    const draw = () => {
      drawFrame(g, imgs.at(i), ed, i, cv.width, cv.height);
      const t = ed.texts[ed.sel];
      if (t) { const b = boxOf(t); g.save(); g.strokeStyle = '#7CFF6B'; g.setLineDash([6, 4]); g.lineWidth = 2; g.strokeRect(b.x - 6, b.y - 4, b.w + 12, b.h + 8); g.restore(); }
      $('#cx-playhead', ov).style.left = `${(i / (imgs.length - 1)) * 100}%`;
    };
    const boxOf = (t) => { const tmp = document.createElement('canvas').getContext('2d'); tmp.canvas.width = cv.width; tmp.canvas.height = cv.height; return drawText(tmp, t, cv.width, cv.height); };
    const stopAudio = () => { if (src) { try { src.stop(); } catch {} src = null; } };
    const startAudio = () => {
      stopAudio();
      if (!abuf || !playing || !ed.voice) return;
      const off = i / ed.fps;
      if (off >= abuf.duration) return;
      if (actx.state === 'suspended') actx.resume().catch(() => {});
      src = actx.createBufferSource(); src.buffer = abuf; src.playbackRate.value = ed.speed; src.connect(actx.destination); src.start(0, off);
    };
    const sync = () => { clock = { t: performance.now(), i }; startAudio(); };
    const tickPlay = () => {
      raf = requestAnimationFrame(tickPlay);
      if (!playing) return;
      if (!clock) sync();
      const n = clock.i + Math.floor(((performance.now() - clock.t) / 1000) * ed.fps * ed.speed);
      if (n > ed.to || n < ed.from) { i = ed.from; sync(); draw(); return; }
      if (n !== i) { i = n; draw(); }
    };
    const restart = () => { clock = null; if (!raf) raf = requestAnimationFrame(tickPlay); };
    // filmstrip under the trim handles
    const strip = $('#cx-strip', ov);
    for (let n = 0; n < 12; n++) { const im = imgs[Math.round((n / 11) * (imgs.length - 1))]; const s = document.createElement('img'); s.src = im.dataset.src; strip.append(s); }
    const track = $('#cx-track', ov);
    const layoutTrim = () => {
      const a = (ed.from / (imgs.length - 1)) * 100, b = (ed.to / (imgs.length - 1)) * 100;
      $('#cx-sel', ov).style.left = `${a}%`; $('#cx-sel', ov).style.width = `${b - a}%`;
      $('[data-h="from"]', ov).style.left = `${a}%`; $('[data-h="to"]', ov).style.left = `${b}%`;
      $('#cx-len', ov).textContent = `${len(ed.to - ed.from + 1)} of ${len(imgs.length)}`;
    };
    const frameAt = (ev) => { const r = track.getBoundingClientRect(); return Math.round(Math.max(0, Math.min(1, (ev.clientX - r.left) / r.width)) * (imgs.length - 1)); };
    let drag = null;
    track.addEventListener('pointerdown', (ev) => {
      const h = ev.target.dataset && ev.target.dataset.h;
      drag = h || 'seek';
      track.setPointerCapture(ev.pointerId);
      if (drag === 'seek') { i = Math.max(ed.from, Math.min(ed.to, frameAt(ev))); clock = null; draw(); }
    });
    track.addEventListener('pointermove', (ev) => {
      if (!drag) return;
      const f = frameAt(ev);
      if (drag === 'from') { ed.from = Math.min(f, ed.to - Math.round(ed.fps / 2)); i = ed.from; }
      else if (drag === 'to') { ed.to = Math.max(f, ed.from + Math.round(ed.fps / 2)); i = ed.to; }
      else i = Math.max(ed.from, Math.min(ed.to, f));
      clock = null;
      layoutTrim(); draw();
    });
    track.addEventListener('pointerup', () => { drag = null; });
    // text: add, select, drag on the canvas
    const renderTexts = () => {
      const list = $('#cx-texts', ov);
      list.innerHTML = '';
      ed.texts.forEach((t, n) => {
        const row = document.createElement('div');
        row.className = `cx-trow${n === ed.sel ? ' on' : ''}`;
        row.innerHTML = `<i style="background:${t.color}"></i><span>${esc(t.text)}</span><small>${t.start ? `${t.start.toFixed(1)}s` : '0s'} – ${t.end != null ? `${t.end.toFixed(1)}s` : 'end'}</small><button class="icon-btn" title="Remove"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button>`;
        row.addEventListener('click', (ev) => {
          if (ev.target.closest('button')) { ed.texts.splice(n, 1); ed.sel = -1; } else ed.sel = n;
          renderTexts(); draw();
        });
        list.append(row);
      });
      const t = ed.texts[ed.sel];
      $('#cx-tedit', ov).classList.toggle('hidden', !t);
      if (t) {
        $('#cx-colors', ov).innerHTML = COLORS.map((c) => `<button class="cx-col${t.color === c ? ' on' : ''}" data-c="${c}" style="background:${c}"></button>`).join('');
        $('#cx-styles', ov).innerHTML = Object.entries(STYLES).map(([k, v]) => `<button class="pe-chip${t.style === k ? ' on' : ''}" data-s="${k}">${v}</button>`).join('');
        $('#cx-size', ov).value = t.size;
      }
    };
    $('#cx-add', ov).addEventListener('click', () => {
      const text = $('#cx-text', ov).value.trim();
      if (!text) return;
      ed.texts.push({ text, x: 0.5, y: ed.texts.length % 2 ? 0.82 : 0.16, color: '#FFFFFF', style: 'outline', size: 0.08, start: 0, end: null });
      ed.sel = ed.texts.length - 1;
      $('#cx-text', ov).value = '';
      renderTexts(); draw();
    });
    $('#cx-text', ov).addEventListener('keydown', (e) => e.key === 'Enter' && $('#cx-add', ov).click());
    $('#cx-colors', ov).addEventListener('click', (e) => { const b = e.target.closest('[data-c]'); if (b && ed.texts[ed.sel]) { ed.texts[ed.sel].color = b.dataset.c; renderTexts(); draw(); } });
    $('#cx-styles', ov).addEventListener('click', (e) => { const b = e.target.closest('[data-s]'); if (b && ed.texts[ed.sel]) { ed.texts[ed.sel].style = b.dataset.s; renderTexts(); draw(); } });
    $('#cx-size', ov).addEventListener('input', (e) => { if (ed.texts[ed.sel]) { ed.texts[ed.sel].size = Number(e.target.value); draw(); } });
    const nowS = () => (i - ed.from) / ed.fps;
    $('#cx-tnow', ov).addEventListener('click', () => { const t = ed.texts[ed.sel]; if (t) { t.start = Math.max(0, nowS()); renderTexts(); } });
    $('#cx-tend', ov).addEventListener('click', () => { const t = ed.texts[ed.sel]; if (t) { t.end = Math.max(t.start || 0, nowS()); renderTexts(); } });
    $('#cx-tall', ov).addEventListener('click', () => { const t = ed.texts[ed.sel]; if (t) { t.start = 0; t.end = null; renderTexts(); } });
    let tdrag = null;
    const toCanvas = (ev) => { const r = cv.getBoundingClientRect(); return [((ev.clientX - r.left) / r.width) * cv.width, ((ev.clientY - r.top) / r.height) * cv.height]; };
    cv.addEventListener('pointerdown', (ev) => {
      const [x, y] = toCanvas(ev);
      const hit = ed.texts.map((t, n) => [n, boxOf(t)]).reverse().find(([, b]) => x >= b.x - 8 && x <= b.x + b.w + 8 && y >= b.y - 6 && y <= b.y + b.h + 6);
      ed.sel = hit ? hit[0] : -1;
      if (hit) { tdrag = { dx: x - ed.texts[hit[0]].x * cv.width, dy: y - ed.texts[hit[0]].y * cv.height }; cv.setPointerCapture(ev.pointerId); }
      renderTexts(); draw();
    });
    cv.addEventListener('pointermove', (ev) => {
      if (!tdrag || !ed.texts[ed.sel]) return;
      const [x, y] = toCanvas(ev);
      ed.texts[ed.sel].x = Math.max(0.05, Math.min(0.95, (x - tdrag.dx) / cv.width));
      ed.texts[ed.sel].y = Math.max(0.05, Math.min(0.95, (y - tdrag.dy) / cv.height));
      draw();
    });
    cv.addEventListener('pointerup', () => { tdrag = null; });
    // speed, filter, watermark
    $('#cx-speed', ov).innerHTML = [0.5, 1, 1.5, 2].map((s) => `<button class="pe-chip${s === 1 ? ' on' : ''}" data-sp="${s}">${s}×</button>`).join('');
    $('#cx-speed', ov).addEventListener('click', (e) => {
      const b = e.target.closest('[data-sp]'); if (!b) return;
      ed.speed = Number(b.dataset.sp);
      $$('#cx-speed .pe-chip', ov).forEach((x) => x.classList.toggle('on', x === b));
      layoutTrim(); restart();
    });
    $('#cx-filter', ov).innerHTML = Object.entries(FILTERS).map(([k, [n]]) => `<button class="pe-chip${k === 'none' ? ' on' : ''}" data-f="${k}">${n}</button>`).join('');
    $('#cx-filter', ov).addEventListener('click', (e) => {
      const b = e.target.closest('[data-f]'); if (!b) return;
      ed.filter = b.dataset.f;
      $$('#cx-filter .pe-chip', ov).forEach((x) => x.classList.toggle('on', x === b));
      draw();
    });
    $('#cx-wm', ov).addEventListener('change', (e) => { ed.watermark = e.target.checked; draw(); });
    $('#cx-pp', ov).addEventListener('click', (e) => { playing = !playing; e.target.textContent = playing ? 'Pause' : 'Play'; if (playing) clock = null; else stopAudio(); });
    const vbox = $('#cx-voice', ov);
    if (vbox) vbox.addEventListener('change', (e) => { ed.voice = e.target.checked; clock = null; if (!ed.voice) stopAudio(); });
    // close, delete, folder
    const close = () => { cancelAnimationFrame(raf); raf = -1; stopAudio(); if (actx) actx.close().catch(() => {}); ov.remove(); };
    $('.cx-x', ov).addEventListener('click', close);
    ov.addEventListener('click', (e) => { if (e.target === ov && !busy) close(); });
    $('#cx-folder', ov).addEventListener('click', () => api.clips.open(c.id));
    $('#cx-del', ov).addEventListener('click', async () => { await api.clips.remove(c.id); close(); R.renderClips(); toast('Clip deleted.'); });
    // save / share
    let busy = false;
    const prog = (p) => { $('#cx-prog', ov).classList.remove('hidden'); $('#cx-prog i', ov).style.width = `${Math.round(p * 100)}%`; };
    const run = async (btn, label, fn) => {
      if (busy) return;
      busy = true;
      const old = btn.textContent;
      $$('.cx-actions .btn', ov).forEach((b) => (b.disabled = true));
      btn.textContent = label;
      ed.onProgress = prog;
      try { await fn(); } catch (e) { toast(cleanError(e), 'error'); }
      busy = false; ed.onProgress = null;
      $('#cx-prog', ov).classList.add('hidden');
      $$('.cx-actions .btn', ov).forEach((b) => (b.disabled = false));
      btn.textContent = old;
    };
    $('#cx-save', ov).addEventListener('click', (e) => run(e.target, 'Rendering…', async () => {
      const out = await record(ed, 1920, 10e6, 'mp4');
      await api.clips.saveVideo(c.id, out.data, out.ext);
      // 2.39.2: the frames are gone now (only the video stays) – the clip opens as that video from here on
      close(); R.renderClips();
      toast(`Saved as clip.${out.ext} – click the clip to watch it`);
    }));
    $('#cx-share', ov).addEventListener('click', (e) => {
      if (!online()) return toast('Connect to the Slime server to share clips.', 'error');
      run(e.target, 'Rendering…', async () => {
        const { data } = await record(ed, MAX_W, data16(ed));
        e.target.textContent = 'Uploading…';
        const title = (ed.texts[0] && ed.texts[0].text) || `${(user() && user().name) || 'My'} clip${c.server ? ` on ${c.server}` : ''}`;
        const r = await api.account.uploadClip(data, title);
        shareDone(r.clip);
      });
    });
    restart(); layoutTrim(); renderTexts(); draw();
  };
  // a bitrate that keeps the upload under the server's 16 MB
  const data16 = (ed) => { const secs = (ed.to - ed.from + 1) / ed.fps / ed.speed; return Math.max(1.5e6, Math.min(6e6, (14 * 8 * 1024 * 1024) / Math.max(1, secs))); };

  /** After the upload: the link (copy / open) and your friends to send it to. */
  async function shareDone(clip) {
    const m = document.createElement('div');
    m.className = 'modal open cx-share-modal';
    m.innerHTML = `<div class="modal-card cx-share"><div class="cx-share-top"><span class="cx-ok">✓</span><div><b>Your clip is online</b><small>Anyone with the link can watch it for 14 days.</small></div></div>
      <div class="cx-link"><input readonly value="${esc(clip.url)}"><button class="btn btn-accent" data-copy>Copy link</button><a class="btn btn-ghost" href="${esc(clip.url)}" target="_blank">Open</a></div>
      <h5>Send it to friends</h5><div class="cx-friends" id="cx-friends"><div class="hint">Loading…</div></div>
      <div class="cx-share-btns"><button class="btn btn-ghost" data-x>Done</button><button class="btn btn-accent" data-send disabled>Send</button></div></div>`;
    document.body.append(m);
    $('[data-copy]', m).addEventListener('click', () => { navigator.clipboard.writeText(clip.url); toast('Link copied – paste it anywhere.'); });
    $('[data-x]', m).addEventListener('click', () => m.remove());
    let friends = [];
    try { friends = ((await api.friends.list()).friends || []).filter((f) => f.mutual); } catch {}
    const box = $('#cx-friends', m);
    box.innerHTML = friends.length ? '' : '<div class="hint">No friends yet – copy the link instead.</div>';
    const picked = new Set();
    for (const f of friends) {
      const b = document.createElement('button');
      b.className = 'cx-friend';
      b.innerHTML = `<img alt=""><span>${esc(f.name)}</span>`;
      friendHead(f.name, $('img', b));
      b.addEventListener('click', () => { if (picked.has(f.name)) picked.delete(f.name); else picked.add(f.name); b.classList.toggle('on'); $('[data-send]', m).disabled = !picked.size; });
      box.append(b);
    }
    $('[data-send]', m).addEventListener('click', async (e) => {
      e.target.disabled = true;
      try {
        const r = await req('POST', '/api/clips/send', { id: clip.id, to: [...picked] });
        toast(r.sent.length ? `Sent to ${r.sent.join(', ')}` : 'Nobody got it – only friends who added you back can.');
        m.remove();
      } catch (err) { toast(cleanError(err), 'error'); e.target.disabled = false; }
    });
    CE.renderShared();
  }

  // ===================================================================== the Clips page: shared with you + your shared clips
  CE.renderShared = async function renderShared() {
    let host = $('#clips-shared');
    if (!host) {
      host = document.createElement('div');
      host.id = 'clips-shared';
      $('#clip-grid').before(host);
    }
    if (!online()) { host.innerHTML = ''; return; }
    const inbox = (user() && user().sharedClips) || [];
    let mine = [];
    try { mine = (await req('GET', '/api/clips/mine')).clips || []; } catch {}
    const ago2 = (t) => ago(t).replace(' ago', '');
    const card = (c, from) => `<a class="sclip" href="${esc(c.url)}" target="_blank" title="Open in your browser">
      <span class="sclip-icon">▶</span><span class="sclip-text"><b>${esc(c.title)}</b><small>${from ? `from ${esc(c.from)} · ` : ''}${ago2(c.at)} ago · ${c.views} view${c.views === 1 ? '' : 's'}</small></span>
      ${from ? '' : `<button class="icon-btn" data-copy="${esc(c.url)}" title="Copy link"><svg viewBox="0 0 24 24"><rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8V5a1 1 0 0 0-1-1H5a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1h3"/></svg></button>
        <button class="icon-btn" data-del="${esc(c.id)}" title="Stop sharing"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button>`}</a>`;
    host.innerHTML = (inbox.length ? `<div class="sclips new"><h4>Shared with you ${inbox.some((c) => c.new) ? `<span class="tab-count">${inbox.filter((c) => c.new).length} new</span>` : ''}</h4><div class="sclip-list">${inbox.map((c) => card(c, true)).join('')}</div></div>` : '')
      + (mine.length ? `<div class="sclips"><h4>Your shared clips <small>online for 14 days</small></h4><div class="sclip-list">${mine.map((c) => card(c, false)).join('')}</div></div>` : '');
    host.querySelectorAll('[data-copy]').forEach((b) => b.addEventListener('click', (e) => { e.preventDefault(); navigator.clipboard.writeText(b.dataset.copy); toast('Link copied.'); }));
    host.querySelectorAll('[data-del]').forEach((b) => b.addEventListener('click', async (e) => {
      e.preventDefault();
      try { await req('POST', '/api/clips/delete', { id: b.dataset.del }); toast('Not shared any more.'); renderShared(); } catch (err) { toast(cleanError(err), 'error'); }
    }));
    if (inbox.some((c) => c.new)) req('POST', '/api/clips/seen').catch(() => {});
  };
  const orig = R.renderClips;
  R.renderClips = async function renderClips() { await orig(); CE.renderShared(); };
})();
