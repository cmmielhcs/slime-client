/* Slime Client – 2.19: what is live right now. The rare events (Double XP Weekend, Crate Week …: a banner on Home
   and in the shop, a show the first time you see one, its free crate), the Item of the Day with the shop's rotation
   countdown and a little show the first time you open the shop on a new day, and the owner's event tools.
   Uses app.js's helpers. */
(() => {
  const L = (window.L = {});
  const LIST = { cape: 'capes', shield: 'shields', wings: 'wings', bandana: 'bandanas', companion: 'companions', death: 'deaths', aura: 'auras', armor: 'armors', emote: 'emotes', tag: 'nametags' };
  const RC = { rare: '#4DB8FF', epic: '#C77DFF', legendary: '#FF9F43', mythic: '#FF4DD8', ultra: '#FF3B5C', common: '#9FB2A5' };
  const touring = () => Boolean(window.TOUR && TOUR.busy && TOUR.busy());
  const store = { get(k) { try { return localStorage.getItem(k); } catch { return null; } }, set(k, v) { try { localStorage.setItem(k, v); } catch {} } };
  const req = (m, p, b) => (window.R ? R.req(m, p, b) : api.account.request(m, p, b).then((r) => r.result));
  const clock = (ms) => {
    const s = Math.max(0, Math.floor(ms / 1000)), d = Math.floor(s / 86400), h = Math.floor((s % 86400) / 3600), m = Math.floor((s % 3600) / 60);
    return d ? `${d}d ${h}h ${String(m).padStart(2, '0')}m` : `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`;
  };
  const KIND = { weekend: 'This weekend', week: 'This week', day: 'Today only', hours: 'Right now' };
  const iotd = () => { const u = user(); const r = u && u.itemOfDay; if (!r) return null; const it = (state.catalog[LIST[r.type]] || []).find((i) => i.id === r.id); return it ? [LIST[r.type], it] : null; };

  // ===================================================================== the event banner (Home + shop)
  function eventStrip(e, cls = '') {
    const el = document.createElement('div');
    el.className = `event-strip ${cls}`;
    el.style.setProperty('--ec', e.color);
    el.innerHTML = `<span class="es-icon">${eventIcon(e.icon)}</span>
      <div class="es-text"><small>${KIND[e.kind] || 'Event'} · LIVE</small><b>${esc(e.name)}</b><span>${esc(e.short)}</span></div>
      <div class="es-time"><small>ends in</small><b data-ends="${e.endsAt}">${clock(e.endsAt - Date.now())}</b></div>`;
    el.addEventListener('click', () => intro(e, true));
    return el;
  }
  setInterval(() => {
    for (const b of document.querySelectorAll('[data-ends]')) {
      const left = Number(b.dataset.ends) - Date.now();
      b.textContent = clock(left);
      if (left <= 0 && !L.refreshing) { L.refreshing = true; setTimeout(() => refreshAccount().finally(() => { L.refreshing = false; }), 1500); }
    }
    const t = $('#iotd-timer');
    const u = user();
    if (t && u && u.shopResetsAt) {
      const left = u.shopResetsAt - Date.now();
      t.textContent = clock(left);
      const hero = t.closest('.iotd');
      if (hero) hero.classList.toggle('soon', left < 3600000);
    }
  }, 1000);

  function homeBanner() {
    const u = user(), e = u && u.event;
    let host = $('#home-event');
    if (!host) {
      host = document.createElement('div');
      host.id = 'home-event';
      const row = $('#page-home .stat-row');
      if (row) row.after(host);
    }
    host.innerHTML = '';
    if (e) host.append(eventStrip(e, 'home'));
  }

  // ===================================================================== the event show (once per event)
  function intro(e, again) {
    if ($('#event-show')) return;
    const el = document.createElement('div');
    el.id = 'event-show';
    el.style.setProperty('--ec', e.color);
    el.innerHTML = `<div class="evs-rays"></div><div class="evs-card">
      <small class="evs-kick">${again ? 'LIVE NOW' : 'A RARE EVENT IS LIVE'}</small>
      <span class="evs-icon">${eventIcon(e.icon)}</span>
      <h2>${esc(e.name)}</h2><p>${esc(e.desc)}</p>
      <div class="evs-time">${KIND[e.kind] || ''} · ends in <b data-ends="${e.endsAt}">${clock(e.endsAt - Date.now())}</b></div>
      <button class="btn btn-accent evs-go">Let's go!</button></div>`;
    document.body.append(el);
    requestAnimationFrame(() => el.classList.add('in'));
    try { if (window.sfx && sfx.show) sfx.show('legendary'); } catch {}
    const close = () => { el.classList.remove('in'); el.classList.add('out'); setTimeout(() => el.remove(), 450); try { if (window.sfx && sfx.stop) sfx.stop(); } catch {} };
    el.addEventListener('click', (ev) => { if (ev.target === el || ev.target.closest('.evs-go')) close(); });
    if (!again) req('POST', '/api/events/seen', { key: e.key }).catch(() => {});
  }

  let lastGift = null;
  L.onAccount = function onAccount() {
    const u = user();
    homeBanner();
    if (!u) return;
    const e = u.event;
    // first time this event is seen: the show (after the launcher has settled)
    if (e && u.eventSeen !== e.key && store.get('event-shown') !== e.key && !$('#app').classList.contains('hidden')) {
      store.set('event-shown', e.key);
      const show = () => (touring() ? setTimeout(show, 1500) : intro(e)); // 2.34.1: waits for the client tour
      setTimeout(show, 2500);
    }
    if (u.eventGift && lastGift !== `${e && e.key}:${u.eventGift.tier}`) {
      lastGift = `${e && e.key}:${u.eventGift.tier}`;
      const tier = u.eventGift.tier[0].toUpperCase() + u.eventGift.tier.slice(1);
      setTimeout(() => toast(`🎁 ${u.eventGift.event}: a free ${tier} Crate is waiting in Rewards → Crates!`), 4200);
      if ($('#rewards-dot')) $('#rewards-dot').classList.remove('hidden');
    }
    // a friend sent you a clip
    const fresh = (u.sharedClips || []).filter((c) => c.new && !toldClips.has(c.id));
    if (fresh.length) {
      fresh.forEach((c) => toldClips.add(c.id));
      setTimeout(() => toast(`🎬 ${fresh[0].from} sent you a clip: “${fresh[0].title}” – find it on the Clips page`), 5200);
    }
    if (u.owner) ownerTools();
  };
  const toldClips = new Set();

  // ===================================================================== Item of the Day (shop)
  L.shopHero = function shopHero(root, balance) {
    const u = user();
    if (u && u.event) root.append(eventStrip(u.event, 'shop'));
    const it = iotd();
    if (!it) return;
    const [type, item] = it;
    const hero = document.createElement('div');
    hero.className = 'iotd';
    hero.style.setProperty('--c', item.accent || RC[item.rarity]);
    hero.style.setProperty('--rc', RC[item.rarity] || '#7CFF6B');
    const own = owns(type, item);
    hero.innerHTML = `<div class="iotd-rays"></div>
      <div class="iotd-vis"></div>
      <div class="iotd-info">
        <small class="iotd-kick">★ ITEM OF THE DAY</small>
        <h3>${esc(item.name)}</h3>
        <div class="iotd-tags"><span class="rarity ${item.rarity}">${item.rarity}</span><span class="shop-kind">${esc(TYPE_LABEL[type])}</span></div>
        <div class="iotd-btns">${own ? `<button class="btn owned">${CHECK} Owned</button>`
          : `<button class="btn glass ${balance < salePrice(item.price) ? 'short' : ''}" data-buy><i class="coin" style="width:12px;height:12px"></i>${priceHtml(item.price)}</button>`}
          <button class="btn btn-ghost gift-btn" data-gift title="Gift it">${GIFT_ICON}</button></div>
      </div>
      <div class="iotd-clock"><small>Shop rotates in</small><b id="iotd-timer">${clock((u.shopResetsAt || Date.now()) - Date.now())}</b><span class="iotd-soon">Last hour – grab it!</span></div>`;
    const vis = cosmeticCanvas(item, type);
    $('.iotd-vis', hero).append(vis);
    const b = $('[data-buy]', hero);
    if (b) b.addEventListener('click', () => openBuy(type, item));
    $('[data-gift]', hero).addEventListener('click', () => openBuy(type, item, true));
    if (window.R) R.wishHeart(hero, type, item);
    if (typeof tryOnButton === 'function') tryOnButton($('.iotd-btns', hero), type, item, b ? () => openBuy(type, item) : null);
    root.append(hero);
  };

  // the show: the first time the shop is opened on a new shop day
  L.shopOpened = function shopOpened(force) {
    const u = user(), it = iotd();
    if (!u || !it || !u.shopDay || $('#iotd-show')) return;
    if (touring()) return; // 2.34.1: not during the client tour – it comes the next time the shop is opened
    if (!force && store.get('iotd-show') === u.shopDay) return;
    store.set('iotd-show', u.shopDay);
    const [type, item] = it;
    const el = document.createElement('div');
    el.id = 'iotd-show';
    el.style.setProperty('--c', item.accent || RC[item.rarity]);
    el.style.setProperty('--rc', RC[item.rarity] || '#7CFF6B');
    el.innerHTML = `<div class="ish-rays"></div><div class="ish-flash"></div>
      <small class="ish-kick">THE SHOP HAS ROTATED</small>
      <h2 class="ish-title">ITEM OF THE DAY</h2>
      <div class="ish-card"><div class="ish-back">?</div><div class="ish-front"></div></div>
      <div class="ish-name"><b>${esc(item.name)}</b><span class="rarity ${item.rarity}">${item.rarity} ${esc(TYPE_LABEL[type])}</span>${item.limited ? '<span class="limited-tag">Limited</span>' : ''}</div>
      <button class="btn btn-accent ish-go">See today's shop</button>
      <i class="ish-hint">click anywhere</i>`;
    $('.ish-front', el).append(cosmeticCanvas(item, type));
    for (let i = 0; i < 26; i++) {
      const s = document.createElement('i');
      s.className = 'ish-spark';
      const a = (i / 26) * Math.PI * 2, d = 160 + Math.random() * 180;
      s.style.cssText = `--x:${Math.cos(a) * d}px;--y:${Math.sin(a) * d}px;--d:${Math.random() * 0.25}s`;
      $('.ish-card', el).append(s);
    }
    document.body.append(el);
    requestAnimationFrame(() => el.classList.add('in'));
    try { if (window.sfx && sfx.show) sfx.show(['ultra', 'mythic', 'legendary', 'epic', 'rare'].includes(item.rarity) ? item.rarity : 'rare'); } catch {}
    const close = () => { if (el.classList.contains('out')) return; el.classList.add('out'); setTimeout(() => el.remove(), 500); try { if (window.sfx && sfx.stop) sfx.stop(); } catch {} };
    setTimeout(() => el.addEventListener('click', close), 900);
    setTimeout(close, 9000);
  };

  // ===================================================================== owner: events
  async function ownerTools() {
    const card = $('#owner-card');
    if (!card || $('#oevents', card)) return;
    const box = document.createElement('div');
    box.id = 'oevents';
    box.className = 'oevents';
    box.innerHTML = `<h4>Events</h4><p class="hint">Rare events plan themselves (about 3 in 10 weeks). Start one yourself for testing or a surprise.</p>
      <div class="oev-now" id="oev-now"></div>
      <div class="oev-row"><select id="oev-id"></select><input id="oev-hours" type="number" min="0.1" max="168" step="0.5" value="24" title="Hours"><span>h</span>
        <label><input type="checkbox" id="oev-post"> Post on Discord</label>
        <button class="btn btn-accent" id="oev-start">Start</button><button class="btn btn-ghost" id="oev-stop">Stop running</button></div>
      <div class="oev-plan" id="oev-plan"></div>`;
    card.append(box);
    const fill = (r) => {
      $('#oev-now').innerHTML = r.event ? `Live: <b style="color:${r.event.color}">${esc(r.event.name)}</b> · ends in ${clock(r.event.endsAt - Date.now())}` : 'No event running.';
      if (r.events) $('#oev-id').innerHTML = r.events.map((e) => `<option value="${e.id}">${esc(e.name)} – ${esc(e.short)}</option>`).join('');
      if (r.plan) {
        $('#oev-plan').innerHTML = `<small>Planned (next 12 weeks)${r.discord ? ` · posts to ${r.discord} Discord channel${r.discord > 1 ? 's' : ''}` : ' · no Discord webhook set'}:</small>`
          + (r.plan.length ? r.plan.map((p) => `<div>${new Date(p.startsAt).toLocaleDateString('de-DE', { weekday: 'short', day: '2-digit', month: '2-digit' })} · <b>${esc(p.name)}</b></div>`).join('') : '<div>none</div>');
      }
    };
    try { fill(await req('POST', '/api/admin/event', {})); } catch (e) { $('#oev-now').textContent = cleanError(e); }
    $('#oev-start').addEventListener('click', async () => {
      try {
        const r = await req('POST', '/api/admin/event', { action: 'start', id: $('#oev-id').value, hours: Number($('#oev-hours').value), silent: !$('#oev-post').checked });
        fill(r); toast(`${r.event.name} started`); refreshAccount();
      } catch (e) { toast(cleanError(e), 'error'); }
    });
    $('#oev-stop').addEventListener('click', async () => {
      try { fill(await req('POST', '/api/admin/event', { action: 'stop' })); toast('Event stopped'); refreshAccount(); } catch (e) { toast(cleanError(e), 'error'); }
    });
  }
  L.intro = intro;
})();
