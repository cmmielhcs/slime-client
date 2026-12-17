/* Slime Client 2.30 – Start animation. The intro (intro.js) plays on the splash while the saved sign-in loads; the
   launcher appears when both are done (a click or Esc skips it). Settings → Start animation picks it:
   startIntro 'core' (Neon Core, default) | 'sweet' (Sweet Pop) | 'time' (Time Stroke) | 'off' (the plain logo from before).
   Its sound is in the "Start sound" group; during a holiday look the holiday jingle plays when the intro is over. */
(function () {
  const CHOICES = [
    { id: 'core', name: 'Neon Core', sub: 'The logo draws itself and fills with slime' },
    { id: 'sweet', name: 'Sweet Pop', sub: 'Bubbly letters and a winking sticker girl' },
    { id: 'time', name: 'Time Stroke', sub: 'A clock spins into a brush stroke' },
    { id: 'off', name: 'Simple', sub: 'Just the logo – the fastest start' },
  ];
  const STILL = { core: 4.4, sweet: 3.4, time: 4.8 }; // the moment each tile shows
  const ok = () => Boolean(window.SlimeIntro);
  const choice = (s) => {
    const v = s && s.startIntro;
    if (v === 'off') return 'off';
    return ok() && SlimeIntro.has(v) ? v : 'core';
  };
  // the sound settings, before Settings has run (the intro plays first)
  function soundSettings(s) {
    const x = window.sfx;
    if (!x || !s) return;
    x.enabled = s.sounds !== false;
    x.off = new Set(s.soundOff || []);
    x.legacy = s.soundStyle === 'legacy';
    x.master = (s.soundMaster ?? 100) / 100;
    x.level = Object.fromEntries(Object.entries(s.soundLevel || {}).map(([k, v]) => [k, v / 100]));
  }

  /** Plays one intro on a canvas filling `host`. Resolves 'done' or 'skipped'; the last frame stays until the canvas is removed. */
  function run(host, id, o = {}) {
    return new Promise((resolve) => {
      const cv = document.createElement('canvas');
      cv.className = 'intro-canvas';
      host.append(cv);
      const g = cv.getContext('2d');
      const size = () => { const d = Math.min(2, devicePixelRatio || 1); cv.width = Math.max(2, Math.round(host.clientWidth * d)); cv.height = Math.max(2, Math.round(host.clientHeight * d)); };
      size();
      addEventListener('resize', size);
      let over = false, skipped = false, audio = null, t0 = 0, started = false;
      const finish = () => {
        if (over) return;
        over = true;
        host.removeEventListener('click', skip);
        removeEventListener('keydown', key, true);
        resolve(skipped ? 'skipped' : 'done');
      };
      const skip = () => { if (over) return; skipped = true; if (window.sfx && sfx.introStop) sfx.introStop(); finish(); };
      const key = (e) => { if (['Escape', ' ', 'Enter'].includes(e.key)) { e.preventDefault(); skip(); } };
      host.addEventListener('click', skip);
      addEventListener('keydown', key, true);
      // black until it is ready, so nothing half-loaded flashes
      g.fillStyle = id === 'sweet' ? '#ffe3f2' : '#050507'; g.fillRect(0, 0, cv.width, cv.height);
      const dur = SlimeIntro.duration(id);
      const now = () => (audio ? audio.ctx.currentTime - audio.at : (performance.now() - t0) / 1000);
      const frame = () => {
        if (!cv.isConnected) { removeEventListener('resize', size); return finish(); }
        if (started) {
          const t = Math.max(0, skipped ? dur : now());
          try { SlimeIntro.draw(id, g, t, cv.width, cv.height); } catch {}
          if (t >= dur) finish();
        }
        // over: the last frame stays on the canvas, nothing more is drawn
        if (over) { removeEventListener('resize', size); return; }
        requestAnimationFrame(frame);
      };
      requestAnimationFrame(frame);
      SlimeIntro.load({ girl: id === 'sweet' })
        .then(() => (window.sfx && sfx.intro ? sfx.intro(id, o.force) : null))
        .catch(() => null)
        .then((a) => { audio = a; t0 = performance.now(); started = true; });
    });
  }

  // ===================================================================== on start
  let pending = null;
  /** Called by app.js boot() with the settings: starts the intro on the splash. Resolves when it is over (at once for 'off'). */
  function boot(settings) {
    const id = choice(settings);
    if (id === 'off' || !ok()) return Promise.resolve();
    const splash = document.getElementById('splash');
    if (!splash) return Promise.resolve();
    soundSettings(settings);
    splash.classList.add('intro');
    document.body.classList.add('intro-on');
    const hint = document.createElement('div');
    hint.className = 'intro-skip';
    hint.textContent = 'Click to skip';
    splash.append(hint);
    pending = run(splash, id).catch(() => {}).then(() => { document.body.classList.remove('intro-on'); hint.remove(); });
    return pending;
  }

  // ===================================================================== Settings → Start animation
  function preview(id) {
    if (id === 'off' || !ok()) return;
    const box = document.createElement('div');
    box.id = 'intro-preview';
    const hint = document.createElement('div');
    hint.className = 'intro-skip';
    hint.textContent = 'Click to close';
    box.append(hint);
    document.body.append(box);
    requestAnimationFrame(() => box.classList.add('on'));
    return run(box, id, { force: window.sfx ? sfx.enabled !== false : false }).then((how) => new Promise((done) => {
      setTimeout(() => {
        box.classList.remove('on');
        setTimeout(() => { box.remove(); done(how); }, 350);
      }, how === 'skipped' ? 0 : 700);
    }));
  }
  function drawStill(id, cv) {
    const g = cv.getContext('2d');
    SlimeIntro.load({ girl: id === 'sweet' }).then(() => { try { SlimeIntro.draw(id, g, STILL[id], cv.width, cv.height); } catch {} });
  }
  function mark() {
    const cur = choice(state.settings);
    document.querySelectorAll('[data-intro]').forEach((b) => b.classList.toggle('active', b.dataset.intro === cur));
  }
  function buildCard() {
    const grid = document.getElementById('intro-grid');
    if (!grid || grid.childElementCount) return;
    // the stills are drawn once the card comes into view, not while the launcher starts
    const seen = new IntersectionObserver((list) => list.forEach((e) => {
      if (!e.isIntersecting) return;
      seen.unobserve(e.target);
      drawStill(e.target.dataset.still, e.target);
    }));
    for (const c of CHOICES) {
      const b = document.createElement('button');
      b.className = 'bg-choice intro-choice';
      b.dataset.intro = c.id;
      b.innerHTML = c.id === 'off'
        ? '<div class="bg-upload intro-simple"><img alt="" /></div><b></b><span></span>'
        : '<canvas width="320" height="180"></canvas><i class="intro-play"><svg viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg></i><b></b><span></span>';
      b.querySelector('b').textContent = c.name;
      b.querySelector('span').textContent = c.sub;
      if (c.id === 'off') { const img = b.querySelector('img'); if (state.catalog && state.catalog.icon) img.src = state.catalog.icon; }
      else { const cv = b.querySelector('canvas'); cv.dataset.still = c.id; seen.observe(cv); }
      b.addEventListener('click', async () => {
        const was = choice(state.settings);
        if (typeof saveSettings === 'function') await saveSettings({ startIntro: c.id });
        mark();
        if (c.id !== 'off') preview(c.id);
        else if (was !== 'off' && typeof toast === 'function') toast('The launcher starts with just the logo now.');
      });
      grid.append(b);
    }
    mark();
  }
  const wait = setInterval(() => {
    if (typeof state === 'undefined' || !state.settings) return;
    clearInterval(wait);
    buildCard();
  }, 400);

  window.StartIntro = { boot, preview, choice, pending: () => pending, choices: () => CHOICES.slice() };
})();
