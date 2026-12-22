/* Link your Discord (2.39): the card under Slime+ in the shop, the window while Discord's sign-in page is open, the
   show when it worked, and the Discord row in Settings. Linking gives the Discord cape + bandana (catalog
   "discord": true) and shows the Discord name on the profile card. The server checks the account with Discord itself.
   window.DiscordLink = { render, open } */
(() => {
  const q = (s, r = document) => r.querySelector(s);
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const tone = (k) => { try { if (window.sfx && window.sfx.tour) window.sfx.tour(k); } catch {} };
  const PATH = 'M107.7,8.07A105.15,105.15,0,0,0,81.47,0a72.06,72.06,0,0,0-3.36,6.83A97.68,97.68,0,0,0,49,6.83,72.37,72.37,0,0,0,45.64,0,105.89,105.89,0,0,0,19.39,8.09C2.79,32.65-1.71,56.6.54,80.21h0A105.73,105.73,0,0,0,32.71,96.36,77.7,77.7,0,0,0,39.6,85.25a68.42,68.42,0,0,1-10.85-5.18c.91-.66,1.8-1.34,2.66-2a75.57,75.57,0,0,0,64.32,0c.87.71,1.76,1.39,2.66,2a68.68,68.68,0,0,1-10.87,5.19,77,77,0,0,0,6.89,11.1A105.25,105.25,0,0,0,126.6,80.22h0C129.24,52.84,122.09,29.11,107.7,8.07ZM42.45,65.69C36.18,65.69,31,60,31,53s5-12.74,11.43-12.74S54,46,53.89,53,48.84,65.69,42.45,65.69Zm42.24,0C78.41,65.69,73.25,60,73.25,53s5-12.74,11.44-12.74S96.23,46,96.12,53,91.08,65.69,84.69,65.69Z';
  window.DISCORD_PATH = PATH;
  window.DISCORD_SVG = `<svg viewBox="0 0 127.14 96.36" aria-hidden="true"><path fill-rule="evenodd" d="${PATH}"/></svg>`;
  const LOGO = `<svg class="dl-clyde" viewBox="0 0 127.14 96.36"><path fill-rule="evenodd" d="${PATH}"/></svg>`;
  const rewards = () => [['capes', 'Discord Cape'], ['bandanas', 'Discord Bandana']]
    .map(([type, name]) => [type, ((state.catalog && state.catalog[type]) || []).find((i) => i.discord) || null, name]);

  // ------------------------------------------------------------------ star field (card and window)
  function stars(canvas, n = 60) {
    const g = canvas.getContext('2d');
    const pts = Array.from({ length: n }, () => ({ x: Math.random(), y: Math.random(), s: 0.5 + Math.random() * 1.6, v: 0.02 + Math.random() * 0.05, p: Math.random() * 6 }));
    let raf = 0, last = performance.now();
    const frame = (now) => {
      if (!canvas.isConnected) return;
      const dt = Math.min(0.05, (now - last) / 1000); last = now;
      const w = canvas.width = canvas.clientWidth, h = canvas.height = canvas.clientHeight;
      g.clearRect(0, 0, w, h);
      for (const p of pts) {
        p.y -= p.v * dt; if (p.y < -0.02) { p.y = 1.02; p.x = Math.random(); }
        const a = 0.35 + 0.65 * (0.5 + 0.5 * Math.sin(now / 600 + p.p));
        g.fillStyle = `rgba(${p.p > 4 ? '235,140,200' : '200,208,255'},${a})`;
        g.fillRect(Math.round(p.x * w), Math.round(p.y * h), Math.ceil(p.s), Math.ceil(p.s));
      }
      raf = requestAnimationFrame(frame);
    };
    raf = requestAnimationFrame(frame);
    return () => cancelAnimationFrame(raf);
  }

  function rewardTile(type, item, name) {
    const t = document.createElement('div');
    t.className = 'dl-reward';
    if (item && typeof cosmeticCanvas === 'function') t.append(cosmeticCanvas(item, type));
    t.insertAdjacentHTML('beforeend', `<div><b>${esc(name)}</b><span class="rarity exclusive">Exclusive · animated</span></div>`);
    return t;
  }

  // ------------------------------------------------------------------ the shop card
  let celebrating = false;
  function render() {
    const host = q('#discord-link-card');
    if (!host) return;
    const u = user();
    renderSettings(u);
    if (celebrating) return;
    if (!u || u.discord || !rewards().some(([, it]) => it)) { host.innerHTML = ''; return; }
    if (q('.dl-card', host)) return; // already there: keep its animations running
    host.innerHTML = `<div class="dl-card">
      <canvas class="dl-stars"></canvas><div class="dl-aurora"></div><div class="dl-shine"></div>
      <div class="dl-logo"><i></i><i></i><i></i>${LOGO}</div>
      <div class="dl-copy">
        <span class="dl-tag">FREE · EXCLUSIVE REWARDS</span>
        <h3>Link your <span>Discord</span></h3>
        <p>Connect your Discord account with Slime Client and get two animated cosmetics you can't buy anywhere – for free.</p>
      </div>
      <button class="dl-btn">${LOGO}<span>Link your Discord</span></button>
      <div class="dl-rewards"></div>
    </div>`;
    const list = q('.dl-rewards', host);
    for (const [type, item, name] of rewards()) list.append(rewardTile(type, item, name));
    list.insertAdjacentHTML('beforeend', `<div class="dl-reward perk"><span class="dl-perk-ic"><svg viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="14" rx="3"/><circle cx="9" cy="11" r="2.2"/><path d="M5.8 16.2c.6-1.6 1.8-2.4 3.2-2.4s2.6.8 3.2 2.4M14.5 10h4M14.5 13.5h3"/></svg></span>
      <div><b>Discord on your card</b><span>Your Discord name on your profile card</span></div></div>`);
    stars(q('.dl-stars', host), 70);
    q('.dl-btn', host).addEventListener('click', open);
  }

  // ------------------------------------------------------------------ the window
  let root = null, polling = 0, linkUrl = null;
  function close() {
    clearInterval(polling); polling = 0;
    if (!root) return;
    const r = root; root = null;
    r.classList.add('out');
    setTimeout(() => r.remove(), 320);
  }
  function setStatus(kind, text) {
    if (!root) return;
    const s = q('.dlx-status', root);
    s.className = `dlx-status ${kind}`;
    q('span', s).textContent = text;
  }

  async function open() {
    const u = user();
    if (!u) return toast('Connect to the Slime server first.', 'error');
    if (u.discord) return toast(`Discord is already linked (${u.discord.name}).`);
    if (root) return;
    root = document.createElement('div');
    root.className = 'dlx';
    root.innerHTML = `<canvas class="dlx-stars"></canvas>
      <div class="dlx-card">
        <button class="dlx-close" title="Close"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button>
        <div class="dlx-pair"><div class="dlx-orb d">${LOGO}</div><div class="dlx-beam"><i></i><i></i><i></i></div><div class="dlx-orb s"><img src="../../assets/icon.png" alt=""></div></div>
        <h2>Link your Discord</h2>
        <p class="dlx-sub">Discord's sign-in page opens in your browser. Press <b>Authorize</b> there and come back – your rewards unlock by themselves.</p>
        <div class="dlx-get"><h5>What you get</h5><div class="dlx-list"></div></div>
        <div class="dlx-status wait"><i class="dlx-spin"></i><span>Opening Discord…</span></div>
        <div class="dlx-actions"><button class="btn btn-ghost" data-again>Open the Discord page again</button><button class="btn btn-ghost" data-cancel>Cancel</button></div>
        <small class="dlx-fine">Slime Client only sees your Discord name and picture – never your messages, servers or password.</small>
      </div>`;
    document.body.append(root);
    const list = q('.dlx-list', root);
    for (const [type, item, name] of rewards()) list.append(rewardTile(type, item, name));
    list.insertAdjacentHTML('beforeend', `<div class="dl-reward perk"><span class="dl-perk-ic"><svg viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="14" rx="3"/><circle cx="9" cy="11" r="2.2"/><path d="M5.8 16.2c.6-1.6 1.8-2.4 3.2-2.4s2.6.8 3.2 2.4M14.5 10h4M14.5 13.5h3"/></svg></span>
      <div><b>Discord on your card</b><span>Your Discord name on your profile card</span></div></div>`);
    stars(q('.dlx-stars', root), 110);
    q('.dlx-close', root).addEventListener('click', close);
    q('[data-cancel]', root).addEventListener('click', close);
    q('[data-again]', root).addEventListener('click', () => { if (linkUrl) api.discord.openLink(linkUrl); });
    root.addEventListener('mousedown', (e) => { if (e.target === root) close(); });
    tone('open');
    try {
      const { result } = await api.account.request('POST', '/api/discord/start');
      if (result.discord) return success(result.discord);
      linkUrl = result.url;
      await api.discord.openLink(linkUrl);
      setStatus('wait', 'Waiting for you to press Authorize in Discord…');
    } catch (e) {
      setStatus('bad', (e && e.message ? e.message.replace(/^Error invoking remote method '[^']+': (Error: )?/, '') : '') || 'Could not reach the Slime server.');
      return;
    }
    const started = Date.now();
    polling = setInterval(async () => {
      if (!root) return clearInterval(polling);
      if (Date.now() - started > 15 * 60 * 1000) { clearInterval(polling); return setStatus('bad', 'The link timed out. Close this and try again.'); }
      try {
        const { result } = await api.account.request('GET', '/api/discord/status');
        if (result && result.discord) { clearInterval(polling); polling = 0; success(result.discord); }
      } catch {}
    }, 2000);
  }

  // ------------------------------------------------------------------ it worked: the show
  function burst(x, y, n, spread) {
    const cols = ['#5865F2', '#EB459E', '#ffffff', '#8EA1FF', '#3DD6FF'];
    for (let i = 0; i < n; i++) {
      const s = document.createElement('i');
      s.className = 'dlx-bit';
      const a = Math.random() * Math.PI * 2, d = spread * (0.35 + Math.random() * 0.8);
      s.style.left = `${x}px`; s.style.top = `${y}px`;
      s.style.background = cols[i % cols.length];
      s.style.setProperty('--dx', `${Math.cos(a) * d}px`);
      s.style.setProperty('--dy', `${Math.sin(a) * d}px`);
      s.style.setProperty('--r', `${Math.random() * 720 - 360}deg`);
      s.style.setProperty('--s', (0.5 + Math.random() * 1.1).toFixed(2));
      s.style.animationDelay = `${Math.random() * 120}ms`;
      document.body.append(s);
      setTimeout(() => s.remove(), 1700);
    }
  }

  async function success(d) {
    celebrating = true;
    // the window was closed meanwhile: the show still plays
    if (!root) { root = document.createElement('div'); root.className = 'dlx'; root.innerHTML = '<canvas class="dlx-stars"></canvas><div class="dlx-card"></div>'; document.body.append(root); stars(q('.dlx-stars', root), 110); }
    const card = q('.dlx-card', root);
    card.classList.add('fade');
    await wait(280);
    root.classList.add('won');
    card.className = 'dlx-card won';
    card.innerHTML = `<div class="dlx-rings"><i></i><i></i><i></i></div>
      <div class="dlx-hero">${LOGO}<b class="dlx-check"><svg viewBox="0 0 24 24"><path d="M5 12.5l4.5 4.5L19 7.5"/></svg></b></div>
      <span class="dlx-tag">DISCORD LINKED</span>
      <h2>Welcome, <span>${esc(d.name || d.username || 'friend')}</span>!</h2>
      <p class="dlx-sub">Your rewards are unlocked and waiting in your wardrobe.</p>
      <div class="dlx-won"></div>
      <div class="dlx-actions"><button class="btn btn-accent dlx-wear">Wear them now</button><button class="btn btn-ghost dlx-ok">Awesome!</button></div>`;
    const won = q('.dlx-won', card);
    rewards().forEach(([type, item, name], i) => {
      const t = rewardTile(type, item, name);
      t.classList.add('dlx-unlock');
      t.style.animationDelay = `${700 + i * 220}ms`;
      t.insertAdjacentHTML('beforeend', '<em class="dlx-stamp">UNLOCKED</em>');
      won.append(t);
    });
    tone('done');
    const r = q('.dlx-hero', card).getBoundingClientRect();
    burst(r.left + r.width / 2, r.top + r.height / 2, 70, 320);
    setTimeout(() => burst(r.left + r.width / 2, r.top + r.height / 2, 40, 220), 450);
    // the account now owns both: load it so the shop and wardrobe show them
    const done = refreshAccount().catch(() => {});
    q('.dlx-ok', card).addEventListener('click', () => finish());
    q('.dlx-wear', card).addEventListener('click', async () => {
      await done;
      for (const [type, item] of rewards()) if (item && owns(type, item)) await selectCosmetic(type, item).catch(() => {});
      toast('Discord cape and bandana equipped');
      finish();
    });
    root.addEventListener('mousedown', (e) => { if (e.target === root) finish(); });
  }

  // the window closes and the shop card folds away
  async function finish() {
    close();
    const c = q('#discord-link-card .dl-card');
    if (c) {
      c.style.height = `${c.offsetHeight}px`;
      c.getBoundingClientRect();
      c.classList.add('gone');
      await wait(750);
    }
    celebrating = false;
    render();
    if (typeof renderShop === 'function') renderShop();
  }

  // ------------------------------------------------------------------ Settings → Discord status: the linked account
  function renderSettings(u) {
    const anchor = q('#discord-id-row');
    if (!anchor) return;
    let row = q('#discord-linked-row');
    if (!row) {
      row = document.createElement('div');
      row.id = 'discord-linked-row';
      row.className = 'dl-settings';
      anchor.after(row);
    }
    if (!u) { row.innerHTML = ''; return; }
    if (u.discord) {
      row.innerHTML = `<span class="dl-set-ic">${LOGO}</span><div><b>Linked as ${esc(u.discord.name)}</b><small>${u.discord.username ? `@${esc(u.discord.username)} · ` : ''}Discord cape and bandana unlocked</small></div>
        <button class="btn btn-ghost" data-unlink>Unlink</button>`;
      q('[data-unlink]', row).addEventListener('click', async (e) => {
        const b = e.currentTarget;
        if (b.dataset.sure !== '1') { b.dataset.sure = '1'; b.textContent = 'Sure? You lose the rewards'; return; }
        try {
          await api.account.request('POST', '/api/discord/unlink');
          await refreshAccount();
          toast('Discord unlinked');
          render();
          if (typeof renderShop === 'function') renderShop();
        } catch { toast('Could not unlink – check your connection.', 'error'); }
      });
    } else {
      row.innerHTML = `<span class="dl-set-ic">${LOGO}</span><div><b>Discord not linked</b><small>Link it for the exclusive Discord cape and bandana</small></div>
        <button class="btn btn-accent" data-link>Link</button>`;
      q('[data-link]', row).addEventListener('click', open);
    }
  }

  window.DiscordLink = { render, open };
})();
