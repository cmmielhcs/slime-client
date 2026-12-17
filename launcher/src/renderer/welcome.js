/* Slime Client – 2.38 welcome setup. The very first thing a new player sees, before the sign-in and before the tour:
   Welcome → launcher performance (2.41) → bring your Minecraft files → language → account → module preset → suggested mods → style → all set.
   Back / Next at the bottom right; Finish opens the launcher and starts the client tour. */
(() => {
  const STEPS = ['welcome', 'perf', 'import', 'language', 'account', 'preset', 'mods', 'style', 'done'];
  const LANGS = [
    { id: 'en', name: 'English', sub: 'English' },
    { id: 'de', name: 'Deutsch', sub: 'German' },
    { id: 'es', name: 'Español', sub: 'Spanish' },
    { id: 'fr', name: 'Français', sub: 'French' },
  ];
  // small flags drawn as SVG (Windows shows emoji flags as two letters)
  const FLAG = {
    en: '<svg viewBox="0 0 60 40"><rect width="60" height="40" fill="#012169"/><path d="M0 0l60 40M60 0L0 40" stroke="#fff" stroke-width="8"/><path d="M0 0l60 40M60 0L0 40" stroke="#c8102e" stroke-width="3"/><path d="M30 0v40M0 20h60" stroke="#fff" stroke-width="12"/><path d="M30 0v40M0 20h60" stroke="#c8102e" stroke-width="7"/></svg>',
    de: '<svg viewBox="0 0 60 40"><rect width="60" height="13.4" fill="#000"/><rect y="13.3" width="60" height="13.4" fill="#dd0000"/><rect y="26.6" width="60" height="13.4" fill="#ffce00"/></svg>',
    es: '<svg viewBox="0 0 60 40"><rect width="60" height="40" fill="#aa151b"/><rect y="10" width="60" height="20" fill="#f1bf00"/></svg>',
    fr: '<svg viewBox="0 0 60 40"><rect width="20" height="40" fill="#002395"/><rect x="20" width="20" height="40" fill="#fff"/><rect x="40" width="20" height="40" fill="#ed2939"/></svg>',
  };
  const ICONS = {
    perf: '<svg viewBox="0 0 24 24"><path d="M4 17a8 8 0 1 1 16 0"/><path d="m12 17 4.5-5.5"/><circle cx="12" cy="17" r="1.4"/></svg>',
    import: '<svg viewBox="0 0 24 24"><path d="M4 7h11M11 3l4 4-4 4"/><path d="M20 17H9m4 4-4-4 4-4"/></svg>',
    language: '<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c2.5 2.6 3.8 5.6 3.8 9s-1.3 6.4-3.8 9c-2.5-2.6-3.8-5.6-3.8-9S9.5 5.6 12 3"/></svg>',
    account: '<svg viewBox="0 0 24 24"><circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 3.6-7 8-7s8 3 8 7"/></svg>',
    preset: '<svg viewBox="0 0 24 24"><rect x="3" y="3" width="7" height="7" rx="2"/><rect x="14" y="3" width="7" height="7" rx="2"/><rect x="3" y="14" width="7" height="7" rx="2"/><path d="M17.5 14v7M14 17.5h7"/></svg>',
    mods: '<svg viewBox="0 0 24 24"><path d="M12 2 3 7v10l9 5 9-5V7z"/><path d="M3 7l9 5 9-5M12 12v10"/></svg>',
    style: '<svg viewBox="0 0 24 24"><path d="M12 3a9 9 0 1 0 0 18c1.1 0 1.6-.9 1.2-1.8-.5-1-.1-2.2 1.2-2.2H17a4 4 0 0 0 4-4c0-5.5-4-10-9-10z"/><circle cx="7.5" cy="11" r="1.3"/><circle cx="10.5" cy="7" r="1.3"/><circle cx="15.5" cy="7.5" r="1.3"/></svg>',
    done: '<svg viewBox="0 0 24 24"><path d="m5 12.5 4.5 4.5L19 7.5"/></svg>',
    check: '<svg viewBox="0 0 24 24"><path d="m5 12.5 4.5 4.5L19 7.5"/></svg>',
    none: '<svg viewBox="0 0 24 24"><path d="M12 3v12M7 10l5 5 5-5"/><path d="M5 21h14"/></svg>',
    folder: '<svg viewBox="0 0 24 24"><path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/></svg>',
    edit: '<svg viewBox="0 0 24 24"><path d="M4 20h4L19 9l-4-4L4 16z"/></svg>',
    back: '<svg viewBox="0 0 24 24"><path d="M15 6l-6 6 6 6"/></svg>',
    next: '<svg viewBox="0 0 24 24"><path d="M9 6l6 6-6 6"/></svg>',
    play: '<svg viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg>',
  };
  const T = (s) => (window.I18N ? I18N.t(s) : s);

  let W = null; // the open setup
  const short = (c) => String(c || '').split(' / ')[0];

  // ------------------------------------------------------------------ data the steps need
  let MODS = null;
  async function moduleData() {
    if (MODS) return MODS;
    MODS = (await api.auth.welcomeModules().catch(() => null)) || { modules: [], presets: [] };
    return MODS;
  }
  /** on/off for every module: the start defaults with the preset's on and off lists on top */
  function presetMap(p) {
    const map = {};
    for (const m of MODS.modules) map[m.name] = m.on;
    if (p.modules) { for (const [k, v] of Object.entries(p.modules)) if (k in map) map[k] = Boolean(v && (v.e ?? v)); return map; }
    for (const n of p.on || []) if (n in map) map[n] = true;
    for (const n of p.off || []) if (n in map) map[n] = false;
    return map;
  }
  async function presets() {
    const d = await moduleData();
    let list = d.presets.map((p) => ({ id: p.id, name: p.name, desc: p.desc, on: p.on, off: p.off }));
    // the owner's presets from the server (the same ones the game shows), when there are any
    try {
      const r = (await api.account.request('GET', '/api/module-presets')).result;
      if (r && Array.isArray(r.presets) && r.presets.length) list = r.presets.map((p) => ({ id: p.id, name: p.name, desc: p.desc, modules: p.data && p.data.modules }));
    } catch {}
    return list;
  }

  // ------------------------------------------------------------------ the frame
  function build() {
    const el = document.createElement('div');
    el.id = 'welcome';
    el.className = 'screen wl';
    el.innerHTML = `
      <div class="wl-glow"><i></i><i></i><i></i></div>
      <div class="wl-frame">
        <div class="wl-art"><div class="wl-art-in"></div></div>
        <div class="wl-main"><div class="wl-body"></div></div>
      </div>
      <div class="wl-foot">
        <div class="wl-dots">${STEPS.map((s, i) => `<i data-i="${i}"></i>`).join('')}</div>
        <span class="wl-sp"></span>
        <button class="btn btn-ghost wl-back">${ICONS.back}<span>Back</span></button>
        <button class="btn btn-accent wl-next"><span>Next</span>${ICONS.next}<i class="spinner"></i></button>
      </div>`;
    document.body.append(el);
    $('.wl-back', el).addEventListener('click', () => go(-1));
    $('.wl-next', el).addEventListener('click', () => go(1));
    return el;
  }

  function art(step) {
    const logo = (state.catalog && state.catalog.icon) || '';
    if (step === 'welcome' || step === 'done') {
      return `<div class="wl-logo${step === 'done' ? ' done' : ''}"><img src="${esc(logo)}" alt="" /><div class="wl-logo-shadow"></div>
        ${Array.from({ length: 9 }, (_, i) => `<b class="wl-cube" style="--i:${i}"></b>`).join('')}</div>`;
    }
    if (step === 'language') {
      const l = W.lang || 'en';
      return `<div class="wl-badge"><div class="wl-badge-main">${ICONS.language}</div><div class="wl-badge-flag">${FLAG[l]}</div></div>`;
    }
    if (step === 'account' && W.profile) {
      return `<div class="wl-badge"><div class="wl-badge-main wl-head"><canvas width="96" height="96"></canvas></div><div class="wl-badge-ok">${ICONS.check}</div></div>`;
    }
    return `<div class="wl-badge"><div class="wl-badge-main">${ICONS[step]}</div><div class="wl-badge-dot">${ICONS[step === 'perf' ? 'check' : step === 'import' ? 'folder' : step === 'account' ? 'next' : step === 'mods' ? 'mods' : step === 'style' ? 'edit' : 'check']}</div></div>`;
  }

  // ------------------------------------------------------------------ steps
  const titleFx = (text) => text.split('').map((c, i) => (c === ' ' ? '<span class="sp"> </span>' : `<span style="--d:${i * 0.045}s">${esc(c)}</span>`)).join('');

  const RENDER = {
    welcome() {
      return `<div class="wl-hello">
          <small class="wl-kicker">${esc(T('Welcome to'))}</small>
          <h1 class="wl-big">${titleFx('SLIME')} <em>${titleFx('CLIENT')}</em></h1>
          <p class="wl-lead">Let's get you set up. It only takes a minute.</p>
          <ul class="wl-teaser">
            <li>${ICONS.import}<span>Bring your settings from another client</span></li>
            <li>${ICONS.preset}<span>Pick your modules and mods</span></li>
            <li>${ICONS.style}<span>Make the launcher yours</span></li>
          </ul>
        </div>`;
    },
    perf() {
      return `<div class="wl-lperf"><h2>${esc(T('How should the launcher run?'))}</h2>
        <p class="wl-sub">${esc(T('Low keeps the launcher smooth on any PC, High makes everything more animated and polished. Try them – it changes right away. You can switch any time in Settings → Launcher performance.'))}</p>
        ${window.Perf ? Perf.cards() : ''}</div>`;
    },
    import() {
      const rows = (W.found || []).reduce((acc, f) => { if (!acc.some((x) => x.client === f.client)) acc.push(f); return acc; }, []);
      const opt = (id, icon, title, sub, extra = '') => `<button class="wl-opt${W.importId === id ? ' on' : ''}" data-imp="${esc(id)}">
          <i class="wl-opt-ic">${icon}</i><span class="wl-opt-t"><b>${esc(title)}</b><small>${esc(sub)}</small>${extra}</span><i class="wl-tick">${ICONS.check}</i></button>`;
      return `<h2>Bring over your Minecraft files</h2>
        <p class="wl-sub">Coming from another client? Slime Client can take your keybinds, FOV, GUI scale, sensitivity and sounds – into every version. Worlds, servers and resource packs are not touched.</p>
        <div class="wl-opts">
          ${opt('none', ICONS.none, "Don't import files", 'Start fresh with the Slime Client settings')}
          ${W.scanning ? '<div class="wl-scan"><i class="spinner"></i><span>Looking for other clients on this PC…</span></div>' : ''}
          ${rows.map((f) => opt(f.id, `<b class="wl-cl">${esc(short(f.client).slice(0, 1))}</b>`, short(f.client), T('Found on this PC') + (f.profile ? ` · ${f.profile}` : ''),
            `<span class="wl-chips">${[f.keys && `${f.keys} ${T('keybinds')}`, f.fov != null && `FOV ${f.fov}`, f.gui != null && `${T('GUI scale')} ${f.gui}`].filter(Boolean).map((c) => `<em>${esc(c)}</em>`).join('')}</span>`)).join('')}
          ${W.other ? opt(W.other.id, ICONS.folder, T('Other client') + ' · ' + (W.other.profile || ''), T('Picked by you')) : ''}
          <button class="wl-opt wl-opt-more" data-imp="pick"><i class="wl-opt-ic">${ICONS.folder}</i><span class="wl-opt-t"><b>Other client…</b><small>Pick its options.txt yourself</small></span></button>
        </div>`;
    },
    language() {
      return `<h2>Choose your language</h2>
        <p class="wl-sub">The launcher, Minecraft and all Slime Client modules in-game switch to it. You can change it any time in Settings.</p>
        <div class="wl-langs">${LANGS.map((l) => `<button class="wl-lang${W.lang === l.id ? ' on' : ''}" data-lang="${l.id}">
            <i class="wl-flag">${FLAG[l.id]}</i><span><b>${esc(l.name)}</b><small>${esc(l.sub)}</small></span><i class="wl-tick">${ICONS.check}</i></button>`).join('')}</div>`;
    },
    account() {
      if (W.profile) {
        return `<h2>Account</h2>
          <p class="wl-sub">You're signed in. Your Slimepoints, cosmetics and friends come with you.</p>
          <div class="wl-acc"><canvas class="wl-acc-head" width="64" height="64"></canvas><span><b>${esc(W.profile.name)}</b><small>Minecraft: Java Edition</small></span><i class="wl-tick on">${ICONS.check}</i></div>
          ${W.replay ? '' : '<button class="wl-link" data-a="switch">Use another account</button>'}`;
      }
      const waiting = W.login && W.login.state;
      return `<h2>Account</h2>
        <p class="wl-sub">Before you continue, sign in with the Microsoft account that owns Minecraft: Java Edition.</p>
        ${waiting ? `<div class="wl-wait"><i class="spinner"></i><span><b>${esc(T(waiting === 'finishing' ? 'Signing you in…' : 'Waiting for your browser…'))}</b>
            <small>${esc(T('Pick your account on the Microsoft page that just opened. Then come back here.'))}</small></span></div>
            ${W.login.code ? `<p class="wl-code">${esc(T('Code'))} <b>${esc(W.login.code)}</b></p>` : ''}
            <div class="wl-row"><button class="btn btn-ghost" data-a="reopen">Open the page again</button><button class="btn btn-ghost" data-a="cancel">Cancel</button></div>`
          : `<button class="btn btn-ms wl-ms" data-a="login"><svg viewBox="0 0 21 21" class="ms-logo"><rect x="1" y="1" width="9" height="9" fill="#f25022"/><rect x="11" y="1" width="9" height="9" fill="#7fba00"/><rect x="1" y="11" width="9" height="9" fill="#00a4ef"/><rect x="11" y="11" width="9" height="9" fill="#ffb900"/></svg><span>Sign in with Microsoft</span></button>
            <p class="wl-note">Opens login.live.com in your browser. Your password is entered on Microsoft's own page – Slime Client never sees it.</p>
            <button class="wl-link" data-a="window">Use a sign-in window instead</button>`}`;
    },
    preset() {
      if (!W.presets) return `<h2>Module preset</h2><div class="wl-scan"><i class="spinner"></i><span>Loading the presets…</span></div>`;
      const cur = W.presets.find((p) => p.id === W.presetId) || W.presets[0];
      if (W.editing) {
        const map = W.modules;
        const cats = ['HUD', 'Render', 'Player'];
        const q = (W.q || '').toLowerCase();
        return `<div class="wl-edit-head"><button class="icon-btn" data-a="done-edit">${ICONS.back}</button><div><h2>${esc(T(cur.name))}</h2><p class="wl-sub">${esc(T('Turn single modules on or off. They are set like this when you start the game.'))}</p></div></div>
          <div class="wl-edit-bar"><input class="wl-search" placeholder="${esc(T('Search modules'))}" value="${esc(W.q || '')}" /><span class="wl-count"><b>${Object.values(map).filter(Boolean).length}</b> ${esc(T('on'))}</span></div>
          <div class="wl-mods">${cats.map((c) => {
            const list = MODS.modules.filter((m) => m.cat === c && (!q || m.name.toLowerCase().includes(q) || T(m.name).toLowerCase().includes(q)));
            if (!list.length) return '';
            return `<h5>${esc(T(c))}</h5>` + list.map((m) => `<label class="wl-mod"><span><b>${esc(T(m.name))}</b><small>${esc(T(m.desc))}</small></span>
              <input type="checkbox" class="wl-sw" data-mod="${esc(m.name)}"${map[m.name] ? ' checked' : ''} /></label>`).join('');
          }).join('')}</div>`;
      }
      return `<h2>Module preset</h2>
        <p class="wl-sub">Pick the modules you want in-game. Edit turns single modules on or off. You can switch presets any time with Right Shift → More → Module Presets.</p>
        <div class="wl-presets">${W.presets.map((p) => {
          const map = p.id === W.presetId && W.modules ? W.modules : presetMap(p);
          const on = MODS.modules.filter((m) => map[m.name]).map((m) => T(m.name));
          return `<div class="wl-preset${p.id === W.presetId ? ' on' : ''}" data-preset="${esc(p.id)}">
            <div class="wl-pr-head"><i class="wl-check">${ICONS.check}</i><b>${esc(T(p.name))}</b><button class="wl-pr-edit" data-edit="${esc(p.id)}">${ICONS.edit}<span>${esc(T('Edit'))}</span></button></div>
            <small>${esc(T(p.desc || ''))}</small>
            <p class="wl-pr-list">${esc(on.slice(0, 6).join(', '))}${on.length > 6 ? ` ${esc(T('and'))} ${on.length - 6} ${esc(T('more'))}` : ''}</p>
            <em>${on.length} ${esc(T('modules'))}${p.id === W.presetId && W.edited ? ` · ${esc(T('edited'))}` : ''}</em></div>`;
        }).join('')}</div>`;
    },
    mods() {
      const v = state.settings.version;
      if (!W.sugg) return `<h2>Mods</h2><div class="wl-scan"><i class="spinner"></i><span>Loading the suggested mods…</span></div>`;
      if (!W.sugg.length) return `<h2>Mods</h2><p class="wl-sub">${esc(T('No suggested mods could be loaded right now. You can add mods any time under Play → Mods.'))}</p>`;
      return `<h2>Mods</h2>
        <p class="wl-sub">${esc(T('Mods Slime Client suggests for'))} ${esc('Minecraft ' + v)}. ${esc(T('Click to add them – they are installed when you press Next.'))}</p>
        <div class="wl-row wl-row-top"><button class="wl-link" data-a="all">${esc(T(W.sugg.every((m) => W.pick.has(m.id)) ? 'Select none' : 'Select all'))}</button><span class="wl-count"><b>${W.pick.size}</b> ${esc(T('selected'))}</span></div>
        <div class="wl-modlist">${W.sugg.map((m) => `<button class="wl-mcard${W.pick.has(m.id) ? ' on' : ''}${m.installed ? ' have' : ''}" data-mod="${esc(m.id)}">
            <img src="${esc(m.icon || '')}" alt="" onerror="this.style.visibility='hidden'" /><span><b>${esc(m.title)}</b><small>${esc(m.description || '')}</small></span>
            <i class="wl-tick">${ICONS.check}</i></button>`).join('')}</div>`;
    },
    style() {
      const s = state.settings, theme = { ...THEME_DEFAULT, ...(s.theme || {}) };
      const bgs = Backgrounds.looks().filter((k) => { const i = Backgrounds.info(k); return i && !i.interactive && k !== 'image'; });
      const intros = window.StartIntro ? StartIntro.choices() : [];
      const curIntro = s.startIntro || 'core', curFont = (s.font && s.font.id) || 'slime', curBg = s.background || 'slime';
      return `<h2>Appearance</h2>
        <p class="wl-sub">Choose your colours, background, font and start animation. Everything can be changed later in Settings.</p>
        <div class="wl-style">
          <h5>Color</h5>
          <div class="wl-swatches">${THEME_PRESETS.map(([a, b, t]) => `<button class="wl-sw-c${theme.accent === a && theme.bg === b ? ' on' : ''}" data-theme="${a},${b},${t}" style="--a:${a};--b:${b}"><i></i></button>`).join('')}</div>
          <h5>Background</h5>
          <div class="wl-bgs">${bgs.map((k) => `<button class="wl-bg${curBg === k ? ' on' : ''}" data-bg="${k}"><canvas width="132" height="74"></canvas><span>${esc(T(Backgrounds.info(k).name))}</span></button>`).join('')}</div>
          <h5>Font</h5>
          <div class="wl-fonts">${FONTS.map((f) => `<button class="wl-font${curFont === f.id ? ' on' : ''}" data-font="${f.id}" style="font-family:${esc(f.display)}"><b>Aa</b><span>${esc(f.name)}</span></button>`).join('')}</div>
          <h5>Start animation</h5>
          <div class="wl-intros">${intros.map((c) => `<button class="wl-intro${curIntro === c.id ? ' on' : ''}" data-intro="${c.id}"><span><b>${esc(T(c.name))}</b><small>${esc(T(c.sub))}</small></span>${c.id === 'off' ? '' : `<i class="wl-play" data-preview="${c.id}" title="${esc(T('Preview'))}">${ICONS.play}</i>`}</button>`).join('')}</div>
        </div>`;
    },
    done() {
      const lang = LANGS.find((l) => l.id === W.lang) || LANGS[0];
      const imp = W.importId === 'none' ? T("Don't import files") : W.imported ? `${T('Imported from')} ${W.imported}` : T("Don't import files");
      const pr = W.presets && (W.presets.find((p) => p.id === W.presetId) || W.presets[0]);
      const s = state.settings;
      const rows = [
        ['perf', 'Launcher performance', window.Perf ? T({ low: 'Low', normal: 'Normal', high: 'High' }[Perf.mode]) : '–'],
        ['import', 'Minecraft files', imp],
        ['language', 'Language', lang.name],
        ['account', 'Account', W.profile ? W.profile.name : '–'],
        ['preset', 'Module preset', pr ? `${T(pr.name)}${W.edited ? ` (${T('edited')})` : ''} · ${Object.values(W.modules || {}).filter(Boolean).length} ${T('modules')}` : '–'],
        ['mods', 'Mods', W.installed ? `${W.installed} ${T('added')}` : T('None added')],
        ['style', 'Appearance', [Backgrounds.info(s.background || 'slime') && `${T('Background')} ${T(Backgrounds.info(s.background || 'slime').name)}`, `${T('Font')} ${(FONTS.find((f) => f.id === ((s.font && s.font.id) || 'slime')) || FONTS[0]).name}`].filter(Boolean).join(' · ')],
      ];
      return `<div class="wl-done">
          <div><h1 class="wl-big wl-big-s">${esc(T("You're all set"))}</h1>
          <p class="wl-lead">${esc(T('Press Finish and the Slime Client tour shows you around.'))}</p></div>
          <ul class="wl-sum">${rows.map(([ic, k, v], i) => `<li style="--i:${i}"><i>${ICONS[ic]}</i><span><small>${esc(T(k))}</small><b>${esc(v)}</b></span><em>${ICONS.check}</em></li>`).join('')}</ul>
        </div>`;
    },
  };

  // ------------------------------------------------------------------ show a step
  function paint(dir = 1) {
    const step = STEPS[W.i];
    const el = W.el;
    el.dataset.step = step;
    const body = $('.wl-body', el), artIn = $('.wl-art-in', el);
    body.classList.remove('in-l', 'in-r');
    void body.offsetWidth;
    body.innerHTML = RENDER[step]();
    body.classList.add(dir < 0 ? 'in-l' : 'in-r');
    if (W.artStep !== step + (W.profile ? 1 : 0) + (W.lang || '')) {
      W.artStep = step + (W.profile ? 1 : 0) + (W.lang || '');
      artIn.classList.remove('pop');
      void artIn.offsetWidth;
      artIn.innerHTML = art(step);
      artIn.classList.add('pop');
    }
    $$('.wl-dots i', el).forEach((d, i) => { d.classList.toggle('on', i === W.i); d.classList.toggle('past', i < W.i); });
    $('.wl-back', el).style.visibility = W.i === 0 ? 'hidden' : '';
    const next = $('.wl-next', el);
    $('span', next).textContent = T(step === 'done' ? 'Finish' : step === 'welcome' ? "Let's go" : 'Next');
    next.disabled = step === 'account' && !W.profile;
    if (window.I18N) I18N.apply(el);
    after(step);
  }

  function heads() {
    const src = state.skin || null;
    $$('.wl-acc-head, .wl-head canvas', W.el).forEach((c) => {
      const g = c.getContext('2d'); g.imageSmoothingEnabled = false;
      const draw = (img) => { g.clearRect(0, 0, c.width, c.height); g.drawImage(img, 8, 8, 8, 8, 0, 0, c.width, c.height); g.drawImage(img, 40, 8, 8, 8, 0, 0, c.width, c.height); };
      if (src) loadImage(src).then(draw).catch(() => {});
    });
  }

  function after(step) {
    // a new player starts with the mode that fits the PC (they can pick another right here)
    if (step === 'perf' && !W.perfSeen && window.Perf) {
      W.perfSeen = true;
      const r = Perf.recommend();
      if (!W.replay && r.mode !== Perf.mode) { Perf.set(r.mode); paint(0); }
    }
    if (step === 'account' && W.profile) heads();
    if (step === 'style') {
      $$('.wl-bg canvas', W.el).forEach((cv) => { try { Backgrounds.still(cv.parentElement.dataset.bg, cv); } catch {} });
    }
    if (step === 'import' && !W.found && !W.scanning) {
      W.scanning = true;
      api.clientImport.scan().then((r) => { W.found = r.found || []; }).catch(() => { W.found = []; }).finally(() => { W.scanning = false; if (W && STEPS[W.i] === 'import') paint(0); });
    }
    if (step === 'preset' && !W.presets) {
      presets().then((list) => {
        W.presets = list;
        if (!W.presetId) W.presetId = (list.find((p) => p.id === 'default') || list[0] || {}).id;
        if (!W.modules) { const p = list.find((x) => x.id === W.presetId); W.modules = p ? presetMap(p) : {}; }
        if (W && STEPS[W.i] === 'preset') paint(0);
      });
    }
    if (step === 'mods' && !W.sugg) loadSugg();
  }

  async function loadSugg() {
    const v = state.settings.version;
    try {
      const list = await suggestedList();
      const res = await api.mods.projects({ entries: list.mods, version: v, kind: 'mod' });
      const have = new Set(((await api.mods.installed(v).catch(() => [])) || []).map((m) => m.id));
      W.sugg = (res.hits || []).map((m) => ({ ...m, installed: have.has(m.id) }));
      W.pick = new Set(W.sugg.filter((m) => m.installed).map((m) => m.id));
    } catch { W.sugg = []; }
    if (W && STEPS[W.i] === 'mods') paint(0);
  }

  // ------------------------------------------------------------------ clicks
  async function onClick(e) {
    const t = e.target;
    const imp = t.closest('[data-imp]');
    if (imp) {
      if (imp.dataset.imp === 'pick') {
        try {
          const f = await api.clientImport.pick();
          if (f) { W.other = f; W.importId = f.id; }
        } catch (err) { toast(cleanError(err), 'error'); }
      } else W.importId = imp.dataset.imp;
      return paint(0);
    }
    const lp = t.closest('[data-lperf]');
    if (lp && window.Perf) { W.perf = lp.dataset.lperf; Perf.set(W.perf); return paint(0); }
    const lang = t.closest('[data-lang]');
    if (lang) { W.lang = lang.dataset.lang; if (window.I18N) await I18N.set(W.lang); return paint(0); }
    const a = t.closest('[data-a]');
    if (a) return action(a.dataset.a, a);
    const ed = t.closest('[data-edit]');
    if (ed) {
      if (W.presetId !== ed.dataset.edit) choosePreset(ed.dataset.edit);
      W.editing = true; W.q = '';
      return paint(1);
    }
    const pr = t.closest('[data-preset]');
    if (pr) { choosePreset(pr.dataset.preset); return paint(0); }
    const mc = t.closest('.wl-mcard');
    if (mc) { const id = mc.dataset.mod; if (W.pick.has(id)) W.pick.delete(id); else W.pick.add(id); return paint(0); }
    const th = t.closest('[data-theme]');
    if (th) { const [accent, bg, text] = th.dataset.theme.split(','); applyTheme({ accent, bg, text }); await saveSettings({ theme: { accent, bg, text } }); return paint(0); }
    const bg = t.closest('[data-bg]');
    if (bg) { Backgrounds.set(bg.dataset.bg); await saveSettings({ background: bg.dataset.bg }); return paint(0); }
    const fo = t.closest('[data-font]');
    if (fo) { const font = { id: fo.dataset.font }; applyFont(font); await saveSettings({ font }); return paint(0); }
    const pv = t.closest('[data-preview]');
    if (pv) { e.stopPropagation(); if (window.StartIntro) { try { await StartIntro.preview(pv.dataset.preview); } catch {} } return; }
    const it = t.closest('[data-intro]');
    if (it) { await saveSettings({ startIntro: it.dataset.intro }); return paint(0); }
  }

  function choosePreset(id) {
    const p = W.presets.find((x) => x.id === id);
    if (!p) return;
    W.presetId = id; W.modules = presetMap(p); W.edited = false;
  }

  let unStatus = null;
  async function action(a, btn) {
    if (a === 'login') {
      W.login = { state: 'waiting' };
      paint(0);
      if (unStatus) unStatus();
      unStatus = api.auth.onBrowserStatus((st) => { if (!W || !W.login) return; W.login = { ...W.login, ...st }; if (STEPS[W.i] === 'account') paint(0); });
      try {
        const profile = await api.auth.loginBrowser();
        signedIn(profile);
      } catch (err) {
        const msg = cleanError(err);
        if (W) { W.login = null; paint(0); }
        if (!/cancel/i.test(msg)) toast(msg, 'error');
      } finally { if (unStatus) { unStatus(); unStatus = null; } }
    } else if (a === 'window') {
      btn.classList.add('loading');
      try { signedIn(await api.auth.login()); } catch (err) { const msg = cleanError(err); toast(/cancel|closed/i.test(msg) ? T('Sign-in was cancelled.') : msg, 'error'); } finally { btn.classList.remove('loading'); }
    } else if (a === 'reopen') {
      api.auth.reopenBrowser();
    } else if (a === 'cancel') {
      api.auth.cancelBrowser(); W.login = null; paint(0);
    } else if (a === 'switch') {
      await api.auth.logout(); W.profile = null; state.profile = null; W.artStep = null; paint(0);
    } else if (a === 'done-edit') {
      W.editing = false; paint(-1);
    } else if (a === 'all') {
      const all = W.sugg.every((m) => W.pick.has(m.id));
      W.pick = new Set(all ? W.sugg.filter((m) => m.installed).map((m) => m.id) : W.sugg.map((m) => m.id));
      paint(0);
    }
  }

  async function signedIn(profile) {
    if (!W) return;
    W.login = null;
    W.profile = profile;
    state.profile = profile;
    state.skin = await api.auth.skin(profile.skinUrl || STEVE).catch(() => null);
    paint(0);
    toast(`${T('Signed in as')} ${profile.name}`, 'ok');
  }

  function onInput(e) {
    const sw = e.target.closest('[data-mod]');
    if (sw && sw.type === 'checkbox') {
      W.modules[sw.dataset.mod] = sw.checked; W.edited = true;
      const c = $('.wl-count b', W.el); if (c) c.textContent = Object.values(W.modules).filter(Boolean).length;
      return;
    }
    if (e.target.classList.contains('wl-search')) {
      W.q = e.target.value;
      const pos = e.target.selectionStart;
      paint(0);
      const inp = $('.wl-search', W.el); inp.focus(); inp.setSelectionRange(pos, pos);
    }
  }

  // ------------------------------------------------------------------ Next / Back (with the work a step does when you leave it)
  async function go(d) {
    const step = STEPS[W.i], next = $('.wl-next', W.el);
    if (next.classList.contains('loading')) return;
    if (d > 0) {
      next.classList.add('loading');
      try { if ((await leave(step)) === false) return; } finally { next.classList.remove('loading'); }
      if (step === 'done') return finish();
    }
    if (step === 'preset' && W.editing && d < 0) { W.editing = false; return paint(-1); }
    W.i = Math.max(0, Math.min(STEPS.length - 1, W.i + d));
    W.editing = false;
    paint(d);
  }

  async function leave(step) {
    if (step === 'import' && W.importId && W.importId !== 'none' && W.imported !== W.importId) {
      const f = (W.found || []).concat(W.other ? [W.other] : []).find((x) => x.id === W.importId);
      try {
        const r = await api.clientImport.run(W.importId, { keys: true, video: true, controls: true });
        W.imported = short(f ? f.client : 'Other client');
        toast(`${T('Imported')} ${r.settings} ${T('settings from')} ${W.imported}`, 'ok');
      } catch (err) { toast(cleanError(err), 'error'); return false; }
    }
    if (step === 'perf' && window.Perf) await saveSettings({ launcherPerf: Perf.mode });
    if (step === 'language') {
      const lang = W.lang || 'en';
      await saveSettings({ lang, gameLang: lang, gameLangAt: Date.now() });
    }
    if (step === 'account' && !W.profile) return false;
    if (step === 'preset' && W.modules) {
      await saveSettings({ welcomeModules: { at: Date.now(), preset: W.presetId, modules: W.modules } });
    }
    if (step === 'mods' && W.sugg) {
      const v = state.settings.version;
      const todo = W.sugg.filter((m) => W.pick.has(m.id) && !m.installed);
      let n = 0;
      for (const m of todo) {
        const span = $('.wl-next span', W.el);
        span.textContent = `${n + 1}/${todo.length}`;
        try { await api.mods.install(m.id, v); m.installed = true; n++; } catch (err) { toast(`${m.title}: ${cleanError(err)}`, 'error'); }
      }
      W.installed = (W.installed || 0) + n;
      if (n) toast(`${n} ${T('mods added')}`, 'ok');
    }
    return true;
  }

  async function finish() {
    const el = W.el, replay = W.replay, profile = W.profile;
    await saveSettings({ welcomeDone: true, clientImportOffered: true });
    el.classList.add('leaving');
    const done = W.done;
    W = null;
    setTimeout(() => el.remove(), 650);
    state.welcomeTour = true; // tour.js starts the tour (instead of offering it) once the launcher is calm
    if (!replay) enterApp(profile);
    if (done) done();
  }

  // ------------------------------------------------------------------ open
  /** opts.replay: the owner's "Start over" (already signed in; the launcher stays as it is) */
  function open(opts = {}) {
    if (W) return Promise.resolve();
    return new Promise((res) => {
      const el = build();
      W = { el, i: 0, lang: state.settings.lang || 'en', importId: 'none', profile: opts.replay ? state.profile : null, replay: Boolean(opts.replay), pick: new Set(), done: res };
      el.addEventListener('click', onClick);
      el.addEventListener('change', onInput);
      el.addEventListener('input', (e) => { if (e.target.classList.contains('wl-search')) onInput(e); });
      requestAnimationFrame(() => el.classList.add('open'));
      paint(1);
    });
  }

  /** Closes the setup without saving the last step (the owner's test runs) */
  function close() {
    if (!W) return;
    const el = W.el, done = W.done;
    W = null; el.remove();
    if (done) done();
  }

  window.Welcome = { open, close, busy: () => Boolean(W) };
})();
