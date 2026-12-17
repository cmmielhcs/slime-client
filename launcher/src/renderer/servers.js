/* Slime Client – 2.28: the Server Browser. The list comes from the Slime server (the owner edits it); every server is
   pinged from this PC (players, ping, version, icon, message of the day). Play starts the selected version or modpack
   straight on it; + puts it into the in-game server list of every version. Typing an address checks any server. */
(() => {
  const page = $('#page-servers');
  if (!page) return;
  const list = $('#srv-list'), search = $('#srv-search'), filterBar = $('#srv-filter');
  let servers = [], info = {}, mine = new Set(), filter = 'All', loaded = 0, custom = false;
  const CACHE = 'slime.servers';

  const key = (a) => String(a || '').toLowerCase();
  const pingClass = (ms) => (ms == null ? '' : ms < 80 ? 'good' : ms < 180 ? 'ok' : 'bad');
  const fmtN = (n) => (n >= 10000 ? `${Math.round(n / 1000)}k` : n >= 1000 ? `${(n / 1000).toFixed(1)}k` : String(n));

  function filters() {
    const tags = ['All', ...new Set(servers.flatMap((s) => s.tags || []))].slice(0, 9);
    if (!tags.includes(filter)) filter = 'All';
    filterBar.innerHTML = tags.map((t) => `<button class="${t === filter ? 'active' : ''}" data-t="${esc(t)}">${esc(t)}</button>`).join('');
  }
  filterBar.addEventListener('click', (e) => { const b = e.target.closest('button'); if (!b) return; filter = b.dataset.t; filters(); render(); });

  function shown() {
    const q = search.value.trim().toLowerCase();
    let out = servers.filter((s) => (filter === 'All' || (s.tags || []).includes(filter)) && (!q || [s.name, s.address, ...(s.tags || [])].some((x) => String(x).toLowerCase().includes(q))));
    // an address that is not in the list: check it too
    if (q && /^[\w-]+(\.[\w-]+)+(:\d{1,5})?$/.test(q) && !servers.some((s) => key(s.address) === q)) out = [{ address: q, name: q, tags: [], lang: '', typed: true }, ...out];
    // the busiest first once the pings are in
    return out.sort((a, b) => (b.typed ? 1 : 0) - (a.typed ? 1 : 0) || ((info[key(b.address)] || {}).online || -1) - ((info[key(a.address)] || {}).online || -1));
  }

  function card(s) {
    const i = info[key(s.address)], have = mine.has(key(s.address));
    const status = !i ? '<span class="srv-status">…</span>' : i.error ? `<span class="srv-status off">Offline</span>`
      : `<span class="srv-players"><b>${fmtN(i.online)}</b>${i.max > i.online ? ` / ${fmtN(i.max)}` : ''} online</span><span class="srv-ping ${pingClass(i.ping)}">${i.ping != null ? `${i.ping} ms` : ''}</span>`;
    return `<div class="srv-card${i && i.error ? ' down' : ''}" data-a="${esc(s.address)}">
      <div class="srv-icon">${i && i.icon ? `<img src="${i.icon}" alt="">` : `<span>${esc((s.name || '?')[0].toUpperCase())}</span>`}</div>
      <div class="srv-body">
        <div class="srv-title"><b>${esc(s.name)}</b>${s.lang ? `<span class="tag">${esc(s.lang)}</span>` : ''}${(s.tags || []).map((t) => `<span class="tag">${esc(t)}</span>`).join('')}</div>
        <div class="srv-motd">${i && !i.error ? esc(i.motd || '').replace(/\n/g, '<br>') : esc(s.address)}</div>
        <div class="srv-meta">${status}${i && i.version ? `<span class="srv-ver" title="Versions the server takes">${esc(i.version)}</span>` : ''}<code>${esc(s.address)}</code></div>
      </div>
      <div class="srv-actions">
        <button class="btn btn-gold srv-play"${i && i.error ? ' disabled' : ''}>Play</button>
        <button class="btn btn-ghost srv-add" title="${have ? 'In your server list' : 'Add to the in-game server list'}"${have ? ' disabled' : ''}>${have ? '✓ Added' : '+ Add'}</button>
      </div>
    </div>`;
  }

  function render() {
    const l = shown();
    list.innerHTML = l.length ? l.map(card).join('') : `<div class="empty"><b>No servers</b>${servers.length ? 'Nothing matches that – type a full address to check any server.' : 'Connect to the Slime server to load the list.'}</div>`;
    for (const s of l) if (!info[key(s.address)]) pingOne(s.address);
  }

  const pinging = new Set();
  async function pingOne(address) {
    const k = key(address);
    if (pinging.has(k)) return;
    pinging.add(k);
    try { info[k] = await api.friends.pingServer(address); } catch (e) { info[k] = { error: cleanError(e) }; }
    pinging.delete(k);
    const el = list.querySelector(`.srv-card[data-a="${CSS.escape(address)}"]`);
    if (el) el.outerHTML = card(servers.find((s) => key(s.address) === k) || { address, name: address, tags: [], typed: true });
    // all answers in: the busiest servers move to the top (once, so nothing jumps around while you look)
    if (!pinging.size) { const top = list.scrollTop; render(); list.scrollTop = top; }
  }

  async function load(force) {
    if (!force && Date.now() - loaded < 60000) return render();
    try {
      const r = (await api.account.request('GET', '/api/servers')).result;
      servers = r.servers || [];
      custom = Boolean(r.custom);
      try { localStorage.setItem(CACHE, JSON.stringify(servers)); } catch {}
    } catch {
      try { servers = JSON.parse(localStorage.getItem(CACHE) || '[]'); } catch { servers = []; }
    }
    try { mine = new Set((await api.friends.myServers()).map(key)); } catch {}
    loaded = Date.now();
    info = {};
    filters();
    render();
    owner();
  }

  page.addEventListener('click', async (e) => {
    const c = e.target.closest('.srv-card');
    if (!c) return;
    const address = c.dataset.a, s = servers.find((x) => key(x.address) === key(address)) || { address, name: address };
    if (e.target.closest('.srv-add')) {
      try {
        await api.friends.addServer(address, s.name);
        mine.add(key(address));
        toast(`${s.name} is in your server list now`, 'ok');
        c.outerHTML = card(s);
      } catch (err) { toast(cleanError(err), 'error'); }
    }
    if (e.target.closest('.srv-play')) {
      const btn = e.target.closest('.srv-play');
      btn.classList.add('loading'); btn.disabled = true;
      try {
        await api.friends.join(address);
        toast(`Starting ${profileLabel()} on ${s.name}…`, 'ok');
      } catch (err) { toast(cleanError(err), 'error'); }
      finally { btn.classList.remove('loading'); btn.disabled = false; }
    }
  });
  let t;
  search.addEventListener('input', () => { clearTimeout(t); t = setTimeout(render, 250); });
  $('#srv-refresh').addEventListener('click', () => load(true));

  // ---- owner: edit the list
  function owner() {
    const u = state.account && state.account.user, box = $('#srv-owner');
    const isOwner = Boolean(u && u.owner && state.account.online);
    box.classList.toggle('hidden', !isOwner);
    if (isOwner && document.activeElement !== $('#srv-owner-list')) {
      $('#srv-owner-list').value = servers.map((s) => [s.address, s.name, (s.tags || []).join(', '), s.lang].join(' | ')).join('\n');
      $('#srv-owner-reset').disabled = !custom;
    }
  }
  async function saveList(body) {
    try {
      const r = (await api.account.request('POST', '/api/admin/servers', body)).result;
      servers = r.servers; custom = r.custom;
      filters(); render(); owner();
      toast(body.reset ? 'Back to the standard list' : `Server list saved (${servers.length})`, 'ok');
    } catch (e) { toast(cleanError(e), 'error'); }
  }
  $('#srv-owner-save').addEventListener('click', () => {
    const lines = $('#srv-owner-list').value.split('\n').map((l) => l.trim()).filter(Boolean);
    saveList({ servers: lines.map((l) => { const [address, name, tags, lang] = l.split('|').map((x) => (x || '').trim()); return { address, name, tags, lang }; }) });
  });
  $('#srv-owner-reset').addEventListener('click', () => saveList({ reset: true }));

  window.SB = { open: () => load(false) };
})();
