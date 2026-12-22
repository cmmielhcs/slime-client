/* Slime Client – 2.43: Slime Hideouts. Three things live here:
   1. ShopTabs: the shop's parts (Item Shop, Decorations, Slime+, Free points)
   2. Deco: the decorations shop – three featured ones in 3D, the daily ones and the whole catalogue – and its buy window
   3. the Hideout page: your own hideout, your clan's, your friends', all their settings, and "Enter" (starts the game in it)
   Everything is decided by the Slime server (hideout.js there); this page only shows it. The 3D models (deco.js, 2.4 MB)
   load when they are needed first. */
(() => {
  const T = (x) => (window.I18N ? I18N.t(x) : x);
  const req = async (m, p, b) => { const r = await api.account.request(m, p, b); if (r.account) { state.account = r.account; renderAccount(); } return r.result; };
  const fail = (e) => toast(cleanError(e), 'error');
  const online = () => Boolean(state.account && state.account.online);
  const KINDS = [['all', 'All'], ['light', 'Light'], ['furniture', 'Furniture'], ['fantasy', 'Fantasy'], ['tech', 'Tech'], ['nature', 'Nature'], ['water', 'Water'], ['music', 'Music'], ['fun', 'Fun'], ['trophy', 'Trophy room']];
  const RANK = { ultra: 0, mythic: 1, legendary: 2, epic: 3, rare: 4 };
  const GLOW = { ultra: '#ff3b5c', mythic: '#ff4dd8', legendary: '#ff9f43', epic: '#c77dff', rare: '#4db8ff' };
  const I = {
    door: '<svg viewBox="0 0 24 24"><path d="M5 21V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v16M3 21h18M15 12h.01"/></svg>',
    eye: '<svg viewBox="0 0 24 24"><path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/></svg>',
    users: '<svg viewBox="0 0 24 24"><circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6"/><path d="M17 5.2a3.4 3.4 0 0 1 0 6.4M18.5 14.6c1.9.8 3 2.7 3 5"/></svg>',
    size: '<svg viewBox="0 0 24 24"><path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/></svg>',
    tv: '<svg viewBox="0 0 24 24"><rect x="3" y="7" width="18" height="12" rx="2"/><path d="M8 3l4 4 4-4"/></svg>',
    undo: '<svg viewBox="0 0 24 24"><path d="M9 7L4 12l5 5M4 12h10a6 6 0 0 1 0 12"/></svg>',
    sofa: '<svg viewBox="0 0 24 24"><path d="M5 11V8a3 3 0 0 1 3-3h8a3 3 0 0 1 3 3v3"/><path d="M3 13a2 2 0 0 1 4 0v2h10v-2a2 2 0 0 1 4 0v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2zM6 19v2M18 19v2"/></svg>',
  };

  // -------------------------------------------------------------------------------------------------- data
  const D = { decos: null, hide: null, at: 0, old: false };
  async function load(force) {
    if (!online()) return false;
    try {
      if (!D.decos) D.decos = (await api.account.request('GET', '/api/decos')).result.decos;
      if (force || !D.hide || Date.now() - D.at > 20000) { D.hide = (await api.account.request('GET', '/api/hideout')).result; D.at = Date.now(); }
      D.old = false;
      return true;
    } catch (e) { D.old = /out of date/.test(cleanError(e)); if (!D.hide) throw e; return true; }
  }
  const byId = (id) => D.decos.find((d) => d.id === id);
  const ownsDeco = (d) => !d.price || (user() && user().owner) || D.hide.owned.includes(d.id);
  const price = (d) => (typeof salePrice === 'function' ? salePrice(d.price) : d.price);
  let models = null;
  const loadModels = () => (models = models || new Promise((ok) => {
    const add = (src, then) => { const s = document.createElement('script'); s.src = src; s.onload = then; s.onerror = () => ok(false); document.head.append(s); };
    add('deco.js', () => add('decofx.js', () => DecoFX.ready.then(ok)));
  }));
  const pic = (d) => `../assets/deco/${d.id}.webp`;
  /** A decoration as a picture; `live` turns it into the moving 3D model (always, or while the mouse is on `over`). */
  function show(box, d, o = {}) {
    box.classList.add('dc-stage');
    box.style.setProperty('--g', GLOW[d.rarity] || d.accent);
    box.innerHTML = `<i class="dc-glow"></i><i class="dc-floor"></i><img alt="" loading="lazy" draggable="false" src="${pic(d)}">`;
    let cv = null, v = null;
    const on = async () => {
      if (cv || document.documentElement.dataset.perf === 'low' && !o.big) return;
      cv = document.createElement('canvas');
      const mine = cv;
      if (!(await loadModels()) || cv !== mine) return;
      box.append(mine);
      v = DecoFX.view(mine, d.id, { drag: Boolean(o.big), fps: o.big ? 0 : 40, yaw: 28 });
      setTimeout(() => { if (cv === mine) box.classList.add('live'); }, 90);
    };
    const off = () => { if (v) v.stop(); if (cv) cv.remove(); cv = v = null; box.classList.remove('live'); };
    if (o.live) on();
    else if (o.over) { o.over.addEventListener('mouseenter', on); o.over.addEventListener('mouseleave', off); }
    return { off };
  }

  // -------------------------------------------------------------------------------------------------- the shop's tabs
  const seg = initSeg($('#shop-tabs'), (t) => showTab(t), 'st');
  let shopTab = 'items';
  function showTab(t) {
    shopTab = t;
    seg.setActive(t);
    $$('#shop-scroll > [data-part]').forEach((e) => e.classList.toggle('hidden', e.dataset.part !== t));
    $('#shop-scroll').scrollTop = 0;
    if (t === 'deco') renderShopPart();
  }
  window.ShopTabs = { show: (t) => { if (shopTab !== t) showTab(t); }, tab: () => shopTab };

  let kind = 'all';
  async function renderShopPart() {
    const root = $('#shop-deco');
    if (!online()) { root.innerHTML = `<div class="empty nice">${I.sofa}<b>Connect to the Slime server</b>Decorations need a connection.</div>`; return; }
    if (!D.hide) root.innerHTML = '<div class="empty">Loading…</div>';
    try { await load(); } catch (e) { root.innerHTML = `<div class="empty nice">${I.sofa}<b>The decorations are not here right now</b>${esc(cleanError(e))}</div>`; return; }
    const s = D.hide.shop, bal = user() ? user().points : 0;
    root.innerHTML = `
      <div class="shop-rotation dc-head"><div><h3>Hideout Decorations</h3><p>Animated 3D furniture, lights and magic for your Slime Hideout – yours forever, place each one as often as you like.</p></div>
        <button class="btn btn-ghost" data-go="hideout">${I.door}My Hideout</button>
        <div class="shop-timer"><svg viewBox="0 0 24 24"><circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2M9 2h6"/></svg><span>New items in</span><b id="dc-reset"></b></div></div>
      <div class="dc-featured"></div>
      <div class="shop-section"><h4>Daily <small>for sale today</small></h4><div class="dc-grid" id="dc-daily"></div></div>
      <div class="shop-section"><h4>The whole collection <small>${D.decos.filter(ownsDeco).length} of ${D.decos.length} yours</small></h4>
        <div class="dc-kinds">${KINDS.map(([k, n]) => `<button class="${k === kind ? 'on' : ''}" data-kind="${k}">${n}</button>`).join('')}</div>
        <div class="dc-grid small" id="dc-all"></div></div>`;
    $('#dc-reset', root).textContent = fmtLeft(s.resetsAt - Date.now());
    s.featured.map(byId).filter(Boolean).forEach((d, i) => $('.dc-featured', root).append(card(d, bal, { hero: true, n: i, sale: true })));
    s.daily.map(byId).filter(Boolean).forEach((d, i) => $('#dc-daily', root).append(card(d, bal, { n: i, sale: true })));
    const fill = () => {
      const box = $('#dc-all', root), today = new Set([...s.featured, ...s.daily]);
      box.innerHTML = '';
      D.decos.filter((d) => kind === 'all' || d.kind === kind).sort((a, b) => RANK[a.rarity] - RANK[b.rarity] || b.price - a.price).forEach((d, i) => box.append(card(d, bal, { n: i, sale: today.has(d.id), small: true })));
    };
    fill();
    $$('[data-kind]', root).forEach((b) => b.addEventListener('click', () => { kind = b.dataset.kind; $$('[data-kind]', root).forEach((x) => x.classList.toggle('on', x === b)); fill(); }));
    $('[data-go]', root).addEventListener('click', () => go('hideout'));
  }
  function card(d, bal, o) {
    const el = document.createElement('div'), mine = ownsDeco(d);
    el.className = `dc-card r-${d.rarity}${o.hero ? ' hero' : ''}${o.small ? ' small' : ''}${mine ? ' mine' : ''}`;
    el.style.setProperty('--g', GLOW[d.rarity] || d.accent);
    el.style.animationDelay = `${Math.min(o.n, 14) * 28}ms`;
    el.tabIndex = 0;
    const right = mine ? `<span class="dc-own">${CHECK}${d.price ? 'Owned' : 'Free'}</span>` : o.sale ? `<span class="dc-price${bal < price(d) ? ' short' : ''}"><i class="coin"></i>${priceHtml(d.price)}</span>` : '<span class="dc-wait">Not today</span>';
    el.innerHTML = `<div class="dc-pic"></div><div class="dc-info"><div><b>${esc(d.name)}</b><span class="rarity ${d.rarity}">${d.rarity}</span></div>${right}</div>${o.hero ? `<p>${esc(d.desc)}</p>` : ''}`;
    show($('.dc-pic', el), d, o.hero ? { live: true } : { over: el });
    el.addEventListener('click', () => open(d, o.sale || mine));
    el.addEventListener('keydown', (e) => { if (e.key === 'Enter') open(d, o.sale || mine); });
    return el;
  }

  // -------------------------------------------------------------------------------------------------- a decoration up close
  const modal = document.createElement('div');
  modal.className = 'modal';
  modal.id = 'deco-modal';
  document.body.append(modal);
  let stage = null;
  const close = () => { modal.classList.remove('open'); if (stage) stage.off(); stage = null; };
  modal.addEventListener('mousedown', (e) => { if (e.target === modal) close(); });
  addEventListener('keydown', (e) => { if (e.key === 'Escape' && modal.classList.contains('open')) close(); });
  const MOUNT = { floor: 'Stands on the floor', wall: 'Hangs on a wall', ceiling: 'Hangs from the ceiling' };
  function open(d, sale) {
    const bal = user() ? user().points : 0, mine = ownsDeco(d), p = price(d), can = !mine && sale;
    modal.innerHTML = `<div class="modal-card dc-modal r-${d.rarity}" style="--g:${GLOW[d.rarity] || d.accent}"><div class="dc-big"></div><div class="dc-body">
      <span class="rarity ${d.rarity}">${d.rarity}</span><h3>${esc(d.name)}</h3><p>${esc(d.desc)}</p>
      <ul><li>${I.sofa}<span>${MOUNT[d.mount] || MOUNT.floor}</span></li><li>${I.eye}<span>Everybody who visits you sees it move and glow</span></li><li>${I.size}<span>Turn and resize it freely, use it as often as you like</span></li></ul>
      ${can ? `<div class="buy-balance"><span>Your balance</span><b>${pts(bal)} SP</b></div><div class="buy-balance after${bal < p ? ' short' : ''}"><span>After purchase</span><b>${pts(bal - p)} SP</b></div>` : ''}
      <div class="buy-actions"><button class="btn btn-ghost" data-x>${can ? 'Cancel' : 'Close'}</button>
        ${can ? `<button class="btn btn-accent" data-buy ${bal < p ? 'disabled' : ''}><span>${bal < p ? `${pts(p - bal)} SP missing` : `Buy for ${pts(p)} SP`}</span><i class="spinner"></i></button>`
          : mine ? '<button class="btn btn-accent" data-home>To my Hideout</button>' : '<button class="btn" disabled>Not in the shop today</button>'}</div></div></div>`;
    stage = show($('.dc-big', modal), d, { live: true, big: true });
    $('.dc-big', modal).insertAdjacentHTML('beforeend', '<span class="dc-hint">Drag to turn · scroll to zoom</span>');
    $('[data-x]', modal).addEventListener('click', close);
    const h = $('[data-home]', modal);
    if (h) h.addEventListener('click', () => { close(); go('hideout'); });
    const b = $('[data-buy]', modal);
    if (b) b.addEventListener('click', async () => {
      b.classList.add('loading');
      try {
        await req('POST', '/api/deco/buy', { id: d.id });
        D.hide.owned.push(d.id);
        bumpWallet();
        window.sfx && sfx.ui('equip');
        $('.dc-modal', modal).classList.add('bought');
        $('.dc-body', modal).innerHTML = `<span class="dc-yay">${CHECK}</span><h3>${esc(d.name)}</h3><p>It is yours! Enter your hideout and press <kbd>G</kbd> to place it.</p><div class="buy-actions"><button class="btn btn-ghost" data-x>Close</button><button class="btn btn-accent" data-home>To my Hideout</button></div>`;
        $('[data-x]', modal).addEventListener('click', close);
        $('[data-home]', modal).addEventListener('click', () => { close(); go('hideout'); });
        const top = $('#shop-scroll').scrollTop;
        await renderShopPart();
        $('#shop-scroll').scrollTop = top;
      } catch (e) { fail(e); b.classList.remove('loading'); }
    });
    modal.classList.add('open');
  }

  // -------------------------------------------------------------------------------------------------- the Hideout page
  const page = $('#hideout-body');
  let where = 'me', found = null, busyEnter = '';
  const VISIT = { me: [['friends', 'Friends'], ['all', 'Everyone'], ['closed', 'Nobody']], clan: [['members', 'Clan only'], ['all', 'Everyone']] };
  const TIMES = [['day', 'Day', '☀'], ['sunset', 'Sunset', '🌇'], ['night', 'Night', '🌙'], ['dawn', 'Dawn', '🌅']];
  const SUPPORTED = ['26.4', '26.3', '26.2', '26.1', '1.21.11', '1.21.10', '1.21.8', '1.21.5', '1.21.4'];
  const nameOf = (m) => ({ none: 'Off', far: 'Far', precipice: 'Precipice' }[m] || m[0].toUpperCase() + m.slice(1));

  async function openPage(force) {
    if (!online()) { page.innerHTML = `<div class="empty nice">${I.door}<b>Connect to the Slime server</b>Your hideout lives there, so your friends can visit it any time.</div>`; return; }
    if (!D.hide) page.innerHTML = '<div class="empty">Loading…</div>';
    try { await load(force !== false); } catch (e) { page.innerHTML = `<div class="empty nice">${I.door}<b>Hideouts are not here right now</b>${esc(cleanError(e))}</div>`; return; }
    if (where === 'clan' && !D.hide.clan) where = 'me';
    render();
  }

  function hero(h, w) {
    const clan = w === 'clan';
    if (!h) return `<div class="ho-hero none"><div class="ho-none">${I.users}<b>Clan Hideout</b><p>Build one together: join a clan or start your own.</p><button class="btn btn-ghost" data-clan>Find a clan</button></div></div>`;
    return `<div class="ho-hero${where === w ? ' on' : ''}${clan ? ' clan' : ''}" data-where="${w}" style="${clan ? `--c:${esc(h.color)}` : ''}"><i class="ho-art"></i>
      <div class="ho-top"><span class="ho-tag">${clan ? `[${esc(h.tag)}] Clan` : 'Yours'}</span>${h.inside ? `<span class="ho-live"><i></i>${h.inside} inside</span>` : ''}</div>
      <div class="ho-bottom"><div><h3>${clan ? esc(h.name) : 'My Hideout'}</h3><div class="ho-facts"><span>${I.eye}${pts(h.visits)} visits</span><span>${I.size}${h.size} × ${h.size}</span>${h.edit ? '' : '<span>Look around only</span>'}</div></div>
        <button class="btn btn-accent ho-enter" data-enter="${esc(h.key)}">${I.door}<span>${busyEnter === h.key ? 'Starting…' : 'Enter'}</span></button></div></div>`;
  }

  function render() {
    const { me, clan, friends, templates, music } = D.hide, h = where === 'clan' ? clan : me, mine = D.decos.filter(ownsDeco);
    page.innerHTML = `
      <div class="ho-heroes">${hero(me, 'me')}${hero(clan, 'clan')}</div>
      <div class="ho-cols"><div class="ho-left">
        <div class="ho-card" id="ho-set"><div class="ho-h"><h4>Settings</h4>${clan ? `<div class="seg" id="ho-where"><i class="seg-pill"></i><button data-w="me" class="${where === 'me' ? 'active' : ''}">My Hideout</button><button data-w="clan" class="${where === 'clan' ? 'active' : ''}">Clan Hideout</button></div>` : ''}</div>
          ${h.manage ? '' : '<p class="ho-lock">Only the clan leader and clan moderators can change these.</p>'}
          <div class="ho-row"><div><b>Who can visit</b><span>Visitors can only look around – they can never change anything.</span></div><div class="ho-chips">${VISIT[where].map(([v, n]) => `<button data-set="visit" data-v="${v}" class="${h.visit === v ? 'on' : ''}" ${h.manage ? '' : 'disabled'}>${n}</button>`).join('')}</div></div>
          <div class="ho-row"><div><b>Sky</b><span>It stays like this for everyone inside.</span></div><div class="ho-chips">${TIMES.map(([v, n, e]) => `<button data-set="time" data-v="${v}" class="${h.time === v ? 'on' : ''}" ${h.manage ? '' : 'disabled'}><i>${e}</i>${n}</button>`).join('')}</div></div>
          <div class="ho-row"><div><b>Music</b><span>A record that plays in your hideout.</span></div><select class="ho-select" id="ho-music" ${h.manage ? '' : 'disabled'}>${music.map((m) => `<option value="${m}" ${h.music === m ? 'selected' : ''}>${nameOf(m)}</option>`).join('')}</select></div>
          <div class="ho-row"><div><b>Clip TV</b><span>${h.tv ? 'A clip is playing on it right now.' : 'Show one of your clips on the TV in the trophy room.'}</span></div><div class="ho-chips">${h.tv && h.edit ? '<button data-tv="off">Turn off</button>' : ''}<button data-tv="pick" class="go" ${h.edit ? '' : 'disabled'}>${I.tv}Choose a clip</button></div></div>
        </div>
        ${where === 'clan' ? builders(clan) : ''}
        <div class="ho-card"><div class="ho-h"><h4>Start with a ready-made place</h4>${h.backup ? `<button class="btn btn-ghost ho-undo" data-tpl="undo">${I.undo}Bring the last one back</button>` : ''}</div>
          <div class="ho-tpls">${templates.map((t) => `<button class="ho-tpl t-${t.id}" data-tpl="${t.id}" ${h.manage && (where === 'me' || clan.role === 'leader') ? '' : 'disabled'}><i></i><b>${esc(t.name)}</b><span>${esc(t.desc)}</span></button>`).join('')}</div></div>
      </div><div class="ho-right">
        <div class="ho-card"><div class="ho-h"><h4>Visit somebody</h4></div>
          <form class="search ho-find"><svg viewBox="0 0 24 24"><circle cx="11" cy="11" r="7"/><path d="M20 20l-3.5-3.5"/></svg><input id="ho-q" placeholder="Player name or clan tag" maxlength="24" spellcheck="false"><button class="btn btn-accent">Find</button></form>
          <div id="ho-found"></div>
          <div class="ho-friends">${friends.length ? friends.sort((a, b) => b.inside - a.inside || b.open - a.open).map((f) => `<div class="ho-friend${f.open ? '' : ' shut'}"><img alt="" data-face="${esc(f.name)}"><div><b>${esc(f.name)}</b><span>${f.inside ? `<em>${f.inside} inside</em>` : f.open ? 'Open for you' : 'Closed'}</span></div>${f.open ? `<button class="btn btn-ghost" data-enter="${esc(f.key)}">Visit</button>` : ''}</div>`).join('') : '<p class="ho-note">Your friends\' hideouts show up here. Add friends on the Friends page.</p>'}</div></div>
        <div class="ho-card"><div class="ho-h"><h4>Your decorations</h4><button class="btn btn-ghost" data-shop>To the shop</button></div>
          <p class="ho-note">In your hideout, press <kbd>G</kbd> to place them.</p>
          <div class="ho-decos">${mine.map((d) => `<button title="${esc(d.name)}" data-deco="${d.id}" style="--g:${GLOW[d.rarity] || d.accent}"><img alt="" loading="lazy" src="${pic(d)}"></button>`).join('')}</div></div>
      </div></div>`;
    showFound();
    $$('[data-face]', page).forEach((img) => face(img, img.dataset.face));
    const w = $('#ho-where', page);
    if (w) initSeg(w, (v) => { where = v; keep(render); }, 'w');
  }
  const keep = (fn) => { const s = $('#hideout-scroll'), top = s.scrollTop; fn(); s.scrollTop = top; };
  const faces = new Map();
  async function face(img, name) {
    try { if (!faces.has(name)) faces.set(name, api.skins.head(name).then((s) => headFromSkin(s))); img.src = await faces.get(name); } catch { faces.delete(name); }
  }
  function builders(c) {
    return `<div class="ho-card"><div class="ho-h"><h4>Who can build</h4></div><p class="ho-note">Builders get Creative in the clan hideout. The leader and moderators always can; they give the Hideout permission to everybody else.</p>
      <div class="ho-members">${c.members.map((m) => `<label class="ho-member"><img alt="" data-face="${esc(m.name)}"><b>${esc(m.name)}</b><small>${m.role === 'leader' ? 'Leader' : m.role === 'mod' ? 'Moderator' : m.edit ? 'Builder' : 'Looks around only'}</small>
        <input type="checkbox" data-builder="${esc(m.name)}" ${m.edit ? 'checked' : ''} ${c.manage && m.role === 'member' ? '' : 'disabled'}><i class="switch"></i></label>`).join('')}</div></div>`;
  }
  function showFound() {
    const box = $('#ho-found', page);
    if (box) box.innerHTML = (found || []).map((f) => `<div class="ho-friend${f.open ? '' : ' shut'}"><span class="ho-dot">${f.clan ? I.users : I.door}</span><div><b>${esc(f.title)}</b><span>${f.open ? (f.inside ? `<em>${f.inside} inside</em>` : 'Open for you') : 'Closed for you'}</span></div>${f.open ? `<button class="btn btn-ghost" data-enter="${esc(f.key)}">Visit</button>` : ''}</div>`).join('');
  }

  /** Starts Minecraft right in a hideout; a version without hideouts is swapped for the newest one that has them. */
  async function enter(key) {
    if (busyEnter || state.busy) return toast(T('The game is already starting.'));
    if (state.running) return toast(T('Minecraft is open – go there with Right Shift → Slime Hideouts.'));
    const pack = selectedPack();
    if (!SUPPORTED.includes(pack ? pack.mc : state.settings.version)) {
      const v = SUPPORTED.find((x) => state.versions.some((y) => y.id === x));
      await saveSettings({ version: v, pack: null });
      updateVersionUI();
      state.mods.loadedFor = null;
      toast(`${T('Hideouts need a newer Minecraft – starting')} ${v}`);
    }
    busyEnter = key;
    keep(render);
    try { await playGame(() => api.friends.hideout(key)); } finally { busyEnter = ''; if ($('#page-hideout').classList.contains('active')) keep(render); }
  }

  const change = async (p, b, msg) => { try { D.hide = { ...D.hide, ...(await req('POST', p, b)) }; if (msg) toast(T(msg)); } catch (e) { fail(e); } keep(render); };
  page.addEventListener('click', async (e) => {
    const b = e.target.closest('button');
    if (b && b.dataset.enter) return enter(b.dataset.enter);
    if (b && b.dataset.set) return change('/api/hideout/settings', { where, [b.dataset.set]: b.dataset.v });
    if (b && b.dataset.tpl) return template(b.dataset.tpl);
    if (b && b.dataset.tv === 'off') return change('/api/hideout/tv', { where, off: true }, 'The TV is off.');
    if (b && b.dataset.tv) return pickClip();
    if (b && b.dataset.deco) return open(byId(b.dataset.deco), true);
    if (b && 'shop' in b.dataset) { go('shop'); return showTab('deco'); }
    if (b && 'clan' in b.dataset) { go('community'); const t = $('#cm-tabs [data-t="clan"]'); return t && t.click(); }
    const card = e.target.closest('[data-where]');
    if (card && !b && where !== card.dataset.where) { where = card.dataset.where; keep(render); }
  });
  page.addEventListener('change', (e) => {
    if (e.target.id === 'ho-music') change('/api/hideout/settings', { where, music: e.target.value });
    if (e.target.dataset.builder) change('/api/hideout/builder', { name: e.target.dataset.builder, on: e.target.checked }, e.target.checked ? 'They can build in the clan hideout now.' : 'They can only look around now.');
  });
  page.addEventListener('submit', async (e) => {
    e.preventDefault();
    const q = $('#ho-q', page).value.trim();
    if (!q) return;
    try { found = (await req('POST', '/api/hideout/find', { name: q })).found; } catch (err) { found = null; fail(err); }
    showFound();
  });

  /** A small window with a question or a choice. */
  function ask(html, cls = '') {
    const m = document.createElement('div');
    m.className = 'modal';
    m.innerHTML = `<div class="modal-card ho-ask ${cls}">${html}</div>`;
    document.body.append(m);
    requestAnimationFrame(() => m.classList.add('open'));
    const end = () => { m.classList.remove('open'); setTimeout(() => m.remove(), 300); };
    m.addEventListener('mousedown', (e) => { if (e.target === m) end(); });
    $$('[data-x]', m).forEach((b) => b.addEventListener('click', end));
    return { m, end };
  }
  function template(id) {
    if (id === 'undo') return change('/api/hideout/template', { where, template: 'undo' }, 'Your last hideout is back.');
    const t = D.hide.templates.find((x) => x.id === id);
    const { m, end } = ask(`<i class="ho-tplpic t-${id}"></i><h3>Start over with “${esc(t.name)}”?</h3><p>Everything in ${where === 'clan' ? 'the clan hideout' : 'your hideout'} is replaced. You can bring the old one back once with “Bring the last one back”.</p><div class="buy-actions"><button class="btn btn-ghost" data-x>Cancel</button><button class="btn btn-accent" data-ok>Start over</button></div>`);
    $('[data-ok]', m).addEventListener('click', () => { end(); change('/api/hideout/template', { where, template: id }, 'Your new hideout is ready.'); });
  }

  // ---- the clip on the TV: up to 60 small pictures below each other, 8 a second
  const wait = (el, ev) => new Promise((ok, no) => { el.addEventListener(ev, ok, { once: true }); el.addEventListener('error', () => no(new Error('That clip could not be read.')), { once: true }); });
  async function strip(clip) {
    const cv = document.createElement('canvas'), W = 160, N = 60;
    let n, ms = 125, H, draw;
    const g = cv.getContext('2d'), frames = clip.hasFrames ? await api.clips.frames(clip.id) : [];
    if (frames.length) {
      const first = await loadImage(frames[0]), secs = frames.length / (clip.fps || 20);
      n = Math.min(N, Math.max(1, Math.round(secs * 8)), frames.length);
      H = Math.max(36, Math.min(160, Math.round(W * first.height / first.width)));
      draw = async (i) => loadImage(frames[Math.floor(i * Math.min(frames.length, (clip.fps || 20) * n / 8) / n)]);
    } else {
      const v = document.createElement('video');
      v.muted = true; v.preload = 'auto'; v.src = await api.clips.videoUrl(clip.id);
      if (v.readyState < 2) await wait(v, 'loadeddata');
      n = Math.max(1, Math.min(N, Math.round((Number.isFinite(v.duration) ? v.duration : 7) * 8)));
      H = Math.max(36, Math.min(160, Math.round(W * v.videoHeight / v.videoWidth)));
      draw = async (i) => { const p = wait(v, 'seeked'); v.currentTime = i / 8 + 0.01; await p; return v; };
    }
    cv.width = W; cv.height = H * n;
    for (let i = 0; i < n; i++) g.drawImage(await draw(i), 0, i * H, W, H);
    return { png: cv.toDataURL('image/png').split(',')[1], w: W, h: H, frames: n, ms };
  }
  async function pickClip() {
    const list = await api.clips.list().catch(() => []);
    const { m, end } = ask(`<h3>Which clip should run on the TV?</h3><p>${list.length ? 'The first seconds play in a loop, without sound. Only your friends and your clan can see it.' : 'You have no clips yet: turn on the Clips module in game and press its hotkey.'}</p><div class="ho-clips">${list.slice(0, 30).map((c, i) => `<button data-i="${i}" style="${c.thumb ? `background-image:url(${c.thumb})` : ''}"><span>${esc(c.title || c.server || 'Clip')}</span></button>`).join('')}</div><div class="buy-actions"><button class="btn btn-ghost" data-x>Close</button></div>`, 'wide');
    $$('[data-i]', m).forEach((b) => b.addEventListener('click', async () => {
      if (m.classList.contains('work')) return;
      m.classList.add('work');
      b.classList.add('busy');
      try { const s = await strip(list[b.dataset.i]); end(); await change('/api/hideout/tv', { where, ...s }, 'Your clip is on the TV.'); } catch (e) { fail(e); m.classList.remove('work'); b.classList.remove('busy'); }
    }));
  }

  // -------------------------------------------------------------------------------------------------- Home: three tiles
  let tileKey = '', tileAt = 0;
  function tiles() {
    const u = user();
    $('#plus-strip').classList.toggle('hidden', Boolean(u && u.rank === 'plus'));
    $('#home-tiles').classList.toggle('hidden', !u || !online());
    if (!u || !online()) return;
    const all = [];
    for (const [st, ids] of Object.entries(u.shop || {})) {
      const type = st === 'bundle' ? null : listOf(st);
      for (const id of type ? ids : []) { const item = (state.catalog[type] || []).find((i) => i.id === id); if (item && FEATURED_RARITIES.includes(item.rarity)) all.push([type, item]); }
    }
    const hit = all.length ? all[Math.floor(Date.now() / 12000) % all.length] : null, key = hit ? hit[1].id : '';
    if (key !== tileKey) {
      tileKey = key;
      const box = $('#ht-shop');
      box.innerHTML = '';
      if (hit) { box.append(cosmeticCanvas(hit[1], hit[0])); $('#ht-shop-name').textContent = hit[1].name; box.parentElement.style.setProperty('--c', hit[1].accent || 'var(--accent)'); }
    }
    const p = u.pass;
    if (p) { $('#ht-pass').textContent = `${T("Level")} ${p.level}`; $('#ht-pass-bar').style.width = `${Math.round(100 * Math.min(1, (p.xpInLevel || 0) / (p.xpLevel || 1)))}%`; $('#ht-pass').closest('button').style.setProperty('--c', (p.season && p.season.color) || '#ffb347'); }
    if (Date.now() - tileAt > 60000) {
      tileAt = Date.now();
      load(true).then(() => { const n = D.hide.friends.filter((f) => f.inside).length + (D.hide.clan && D.hide.clan.inside ? 1 : 0); $('#ht-hide').textContent = D.hide.me.inside ? `${D.hide.me.inside} ${T('inside right now')}` : n ? T('Friends are in theirs') : D.hide.me.started ? T('Go to your place') : T('Build your own place'); }).catch(() => $('.ht-tile.hide').classList.add('hidden'));
    }
  }
  $('#home-tiles').addEventListener('click', (e) => { const b = e.target.closest('[data-ht-go]'); if (b) go(b.dataset.htGo); });
  $('#plus-strip').addEventListener('click', () => showTab('plus'));
  setInterval(() => { if (!document.hidden && $('#page-home').classList.contains('active')) tiles(); }, 4000);

  window.Hideouts = { tiles, open: openPage, shop: () => { go('shop'); showTab('deco'); }, refreshShop: () => { if (shopTab === 'deco') renderShopPart(); }, card: open, data: D, load };
  showTab('items');
  setInterval(() => { const r = $('#dc-reset'); if (r && D.hide) { const l = D.hide.shop.resetsAt - Date.now(); r.textContent = fmtLeft(l); if (l < 0) { D.at = 0; if (shopTab === 'deco') renderShopPart(); } } }, 20000);
})();
