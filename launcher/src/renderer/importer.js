/* Slime Client – 2.31: take your settings from Lunar Client, Feather / Dawn, NoRisk, the Modrinth App … (main/clientimport.js).
   A card in Settings, plus a one-time offer after the first start when another client is found on this PC. */
(() => {
  const what = { keys: true, video: true, controls: true };
  let found = [], chosen = null, card = null, undoable = false;
  const ICON = '<svg viewBox="0 0 24 24"><path d="M4 7h11M11 3l4 4-4 4"/><path d="M20 17H9m4 4-4-4 4-4"/></svg>';
  const short = (c) => c.split(' / ')[0];
  const ago = (t) => { const d = Math.floor((Date.now() - t) / 86400000); return d <= 0 ? 'today' : d === 1 ? 'yesterday' : d < 60 ? `${d} days ago` : new Date(t).toLocaleDateString(); };
  const chips = (f) => [f.inventory && ['Inventory', f.inventory], f.drop && ['Drop', f.drop], f.fov != null && ['FOV', f.fov], f.gui != null && ['GUI scale', f.gui], f.sens != null && ['Sensitivity', `${f.sens}%`]]
    .filter(Boolean).map(([k, v]) => `<span><em>${esc(k)}</em>${esc(String(v).toUpperCase().length <= 3 ? String(v).toUpperCase() : String(v))}</span>`).join('');

  /** Newest profile per client, the others in a menu. */
  const groups = () => {
    const g = new Map();
    for (const f of found) { const k = f.client; if (!g.has(k)) g.set(k, []); g.get(k).push(f); }
    return [...g.entries()];
  };

  function render() {
    if (!card) return;
    const list = $('.imp-list', card);
    if (!found.length) {
      list.innerHTML = `<div class="imp-empty">No other client found on this PC. Use <b>Other client…</b> and pick its <code>options.txt</code>.</div>`;
    } else {
      list.innerHTML = groups().map(([client, fs]) => {
        const cur = fs.find((f) => chosen && f.id === chosen.id) || fs[0];
        const sel = chosen && chosen.id === cur.id;
        const menu = fs.length > 1 ? `<select data-g="${esc(client)}">${fs.map((f) => `<option value="${esc(f.id)}"${f.id === cur.id ? ' selected' : ''}>${esc(f.profile || 'Default')} · ${esc(ago(f.at))}</option>`).join('')}</select>` : `<small>${esc(cur.profile ? `${cur.profile} · ` : '')}${esc(ago(cur.at))}</small>`;
        return `<div class="imp-row${sel ? ' on' : ''}" data-id="${esc(cur.id)}"><i class="imp-dot"></i><div class="imp-main"><b>${esc(client)}</b>${menu}<div class="imp-chips">${chips(cur)}</div></div></div>`;
      }).join('');
    }
    $('[data-a="go"]', card).disabled = !chosen;
    $('[data-a="go"] span', card).textContent = chosen ? `Import from ${short(chosen.client)}` : 'Import';
    $('[data-a="undo"]', card).classList.toggle('hidden', !undoable);
  }

  async function load() {
    try { const r = await api.clientImport.scan(); found = r.found || []; undoable = r.canUndo; } catch { found = []; }
    if (!chosen && found[0]) chosen = found[0];
    render();
    return found;
  }

  function build() {
    const grid = $('#page-settings .settings-grid');
    if (!grid || $('#imp-card')) return;
    card = document.createElement('div');
    card.className = 'card setting-card imp-card';
    card.id = 'imp-card';
    card.innerHTML = `<div class="sc-head"><div class="sc-icon">${ICON}</div>
        <div><h3>Switching from another client?</h3><p>Bring your keybinds (like Tab for the inventory), FOV, GUI scale, sensitivity and sounds from Lunar, Feather / Dawn, NoRisk, Modrinth and more – into every Slime version.</p></div></div>
      <div class="imp-list"></div>
      <div class="imp-what">
        <label><input type="checkbox" data-w="keys" checked /><span>Keybinds</span></label>
        <label><input type="checkbox" data-w="video" checked /><span>FOV, GUI scale &amp; video</span></label>
        <label><input type="checkbox" data-w="controls" checked /><span>Mouse, sounds &amp; chat</span></label>
      </div>
      <div class="cloud-btns"><button class="btn btn-accent" data-a="go"><span>Import</span><i class="spinner"></i></button><button class="btn btn-ghost" data-a="pick">Other client…</button><button class="btn btn-ghost hidden" data-a="undo">Undo import</button></div>
      <p class="imp-note">Resource packs, servers, worlds and accounts are not touched. Your current settings are saved first, so you can undo it.</p>`;
    const cloud = $('#cloud-card');
    if (cloud) cloud.before(card); else grid.prepend(card);
    card.addEventListener('click', onClick);
    card.addEventListener('change', (e) => {
      const s = e.target.closest('select[data-g]');
      if (s) { chosen = found.find((f) => f.id === s.value) || chosen; render(); return; }
      const w = e.target.closest('[data-w]');
      if (w) { what[w.dataset.w] = w.checked; $('[data-a="go"]', card).disabled = !chosen || !Object.values(what).some(Boolean); }
    });
    load();
  }

  async function run(f, btn) {
    if (!Object.values(what).some(Boolean)) return;
    btn && btn.classList.add('loading');
    try {
      const r = await api.clientImport.run(f.id, what);
      undoable = true;
      toast(`Imported ${r.settings} settings from ${short(f.client)}${r.keys ? ` (${r.keys} keybinds)` : ''} ✓`);
      render();
      return r;
    } catch (e) { toast(cleanError(e), 'error'); return null; } finally { btn && btn.classList.remove('loading'); }
  }

  async function onClick(e) {
    const row = e.target.closest('.imp-row');
    if (row && !e.target.closest('select')) { chosen = found.find((f) => f.id === row.dataset.id) || chosen; render(); return; }
    const b = e.target.closest('[data-a]');
    if (!b) return;
    if (b.dataset.a === 'go' && chosen) run(chosen, b);
    else if (b.dataset.a === 'pick') {
      try {
        const f = await api.clientImport.pick();
        if (!f) return;
        found = [f, ...found.filter((x) => x.id !== f.id)];
        chosen = f; render();
      } catch (err) { toast(cleanError(err), 'error'); }
    } else if (b.dataset.a === 'undo') {
      try { const r = await api.clientImport.undo(); undoable = false; render(); toast(`Your settings from before the import are back (${r.instances} version${r.instances === 1 ? '' : 's'})`); } catch (err) { toast(cleanError(err), 'error'); }
    }
  }

  // ------------------------------------------------------------------ one-time offer after the first start
  async function offer() {
    if (!state.settings || state.settings.clientImportOffered) return;
    const list = await load();
    saveSettings({ clientImportOffered: true });
    if (!list.length) return;
    const f = list[0];
    const el = document.createElement('div');
    el.className = 'imp-offer';
    el.innerHTML = `<div class="imp-o-icon">${ICON}</div><div class="imp-o-text"><b>Coming from ${esc(short(f.client))}?</b><p>Take your keybinds, FOV and GUI scale with one click.</p><div class="imp-chips">${chips(f)}</div></div>
      <div class="imp-o-btns"><button class="btn btn-accent" data-a="yes"><span>Import</span><i class="spinner"></i></button><button class="btn btn-ghost" data-a="no">Not now</button><button class="imp-o-more" data-a="more">Other client…</button></div>`;
    document.body.append(el);
    requestAnimationFrame(() => el.classList.add('open'));
    const close = () => { el.classList.remove('open'); setTimeout(() => el.remove(), 400); };
    el.addEventListener('click', async (e) => {
      const b = e.target.closest('[data-a]');
      if (!b) return;
      if (b.dataset.a === 'yes') { if (await run(f, b)) close(); }
      else if (b.dataset.a === 'no') close();
      else { close(); go('settings'); setTimeout(() => { const c = $('#imp-card'); if (c) c.scrollIntoView({ behavior: 'smooth', block: 'center' }); }, 300); }
    });
  }

  const boot = setInterval(() => { if (!state.settings || !$('#page-settings .settings-grid')) return; clearInterval(boot); build(); }, 400);
  // the offer waits until the welcome card and the client tour are gone
  // 2.33: arm() again for a test account that started over; the offer then also waits for the sound picker
  let wait = null;
  function arm() {
    clearInterval(wait);
    wait = setInterval(() => {
      if (!state.settings || !state.account) return;
      if (state.settings.clientImportOffered) return clearInterval(wait);
      if ((window.TOUR && TOUR.busy && TOUR.busy()) || $('.ctour-offer') || $('.ctour') || $('.snd-pick') || $('.modal.open') || $('#intro-preview')) return;
      clearInterval(wait);
      setTimeout(offer, 1500);
    }, 1000);
  }
  arm();
  window.ClientImport = { refresh: load, arm };
})();
