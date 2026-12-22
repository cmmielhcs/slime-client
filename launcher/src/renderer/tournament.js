/* Slime Client – 2.42: the tournament on Home. The owner pushes one tournament (Community → Tournaments → "Show on start
   screen"); everybody then sees one card here: a countdown and Sign up before it starts, JOIN NOW once it runs. The click
   picks the tournament's Minecraft version when it has one and starts the game straight on the server.
   The same tournament shows in the in-game menu (mod: gui/home/SlimeHomeScreen.java). No tournament: no card. */
(() => {
  const card = $('#home-tour'), home = $('#page-home');
  if (!card || !home) return;
  const T = (x) => (window.I18N ? I18N.t(x) : x);
  const EVERY = 60000;
  let t = null, skew = 0, shownKey = '', joining = false, askedAtStart = '', endSeen = '';

  const now = () => Date.now() + skew;
  const isLive = () => Boolean(t && !t.ended && (t.live || (t.startsAt && now() >= t.startsAt)));
  function countdown() {
    const s = Math.max(0, Math.ceil((t.startsAt - now()) / 1000)), p = (n) => String(n).padStart(2, '0');
    const d = Math.floor(s / 86400), h = Math.floor((s % 86400) / 3600), m = Math.floor((s % 3600) / 60);
    return d ? `${d}d ${p(h)}h ${p(m)}m` : `${p(h)}:${p(m)}:${p(s % 60)}`;
  }

  function render() {
    home.classList.toggle('has-tour', Boolean(t));
    card.classList.toggle('hidden', !t);
    if (!t) { shownKey = ''; card.innerHTML = ''; return; }
    const live = isLive();
    const key = JSON.stringify([t, live, joining, T('players')]);
    if (key !== shownKey) {
      shownKey = key;
      card.classList.toggle('live', live);
      card.classList.toggle('ended', Boolean(t.ended));
      const facts = [t.prize ? `<span class="ht-prize">🏆 ${esc(t.prize)}</span>` : '', t.boost > 1 ? `<span class="ht-boost">⚡ ${t.boost}× ${esc(T('Slimepoints'))}</span>` : '', t.mc ? `<span>${esc(t.mc)}</span>` : '', `<span>${t.players} / ${t.maxPlayers} ${esc(T('players'))}</span>`].join('');
      const cta = live ? `<button class="ht-join" data-ht="play" ${joining ? 'disabled' : ''}><svg viewBox="0 0 24 24"><path d="M7 4.5v15a1 1 0 0 0 1.5.86l12-7.5a1 1 0 0 0 0-1.72l-12-7.5A1 1 0 0 0 7 4.5z"/></svg>${esc(T(joining ? 'Starting…' : 'JOIN NOW'))}</button>`
        : t.ended ? `<button class="ht-in" data-ht="open">${esc(T('Details'))}</button>`
        : t.joined ? `<button class="ht-in" data-ht="open">✓ ${esc(T("You're in"))}</button>`
          : t.canJoin ? `<button class="ht-sign" data-ht="sign">${esc(T('Sign up'))}</button>`
            : `<button class="ht-in" data-ht="open">${esc(T('Details'))}</button>`;
      card.innerHTML = `<span class="ht-cup" aria-hidden="true"><svg viewBox="0 0 24 24"><path d="M7 3h10v2h3.5v3.2A4.3 4.3 0 0 1 16.4 12.5 5 5 0 0 1 13 14.9V17h3.5v3.5h-9V17H11v-2.1a5 5 0 0 1-3.4-2.4A4.3 4.3 0 0 1 3.5 8.2V5H7zm0 4H5.4v1.2c0 1 .6 1.8 1.6 2.1zm10 0v3.3c1-.3 1.6-1.1 1.6-2.1V7z"/></svg></span>
        <div class="ht-main">
          <div class="ht-top"><span class="ht-pill">${live ? `<i></i>${esc(T('TOURNAMENT LIVE NOW'))}` : t.ended ? esc(T('TOURNAMENT ENDED')) : t.startsAt ? `${esc(T('TOURNAMENT STARTS IN'))} <b id="ht-count">${countdown()}</b>` : esc(T('TOURNAMENT COMING SOON'))}</span></div>
          <button class="ht-title${t.title.length > 18 ? ' long' : ''}" data-ht="open" title="${esc(t.title)}"><span>${esc(t.title)}</span></button>
          ${t.ended ? `<div class="ht-over">${esc(T('It is over – thanks to everyone who played!'))}</div>` : `<div class="ht-row"><button class="ht-ip" data-ht="copy" title="${esc(T('Copy the server address'))}"><code>${esc(t.server)}</code><svg viewBox="0 0 24 24"><rect x="8" y="8" width="12" height="12" rx="2.5"/><path d="M16 8V6.5A2.5 2.5 0 0 0 13.5 4h-7A2.5 2.5 0 0 0 4 6.5v7A2.5 2.5 0 0 0 6.5 16H8"/></svg></button>${t.discord ? `<button class="ht-dc" data-ht="discord" title="${esc(T('Join the Discord server'))}">${window.DISCORD_SVG || ''}Discord</button>` : ''}</div>
          <div class="ht-facts">${facts}</div>`}
        </div>${cta}`;
    } else if (!live && !t.ended && t.startsAt) $('#ht-count', card).textContent = countdown();
  }

  async function refresh() {
    try {
      const r = (await api.account.request('GET', '/api/tournaments/featured')).result;
      skew = r.now - Date.now();
      t = r.tournament;
      // it just ended: fetch the account, places 1-3 get their podium (community.js)
      if (t && t.ended && endSeen !== t.id) { endSeen = t.id; setTimeout(() => refreshAccount(false, { quiet: true }), 50); }
    } catch { return; } // offline or an older server: keep what is there
    render();
  }

  async function play() {
    if (joining) return;
    if (state.busy) return toast(T('The game is already starting.'));
    if (state.running) return toast(T('Minecraft is open – join from its start screen.'));
    // the tournament's own Minecraft version, unless the selected version or modpack is on it already
    const pack = selectedPack();
    if (t.mc && (pack ? pack.mc : state.settings.version) !== t.mc && state.versions.some((v) => v.id === t.mc)) {
      await saveSettings({ version: t.mc, pack: null });
      updateVersionUI();
      state.mods.loadedFor = null;
    }
    joining = true; render();
    try { await playGame(() => api.friends.join(t.server)); } finally { joining = false; render(); }
  }

  card.addEventListener('click', async (e) => {
    const b = e.target.closest('[data-ht]');
    if (!b || !t) return;
    const what = b.dataset.ht;
    if (what === 'play') return play();
    if (what === 'copy') { await navigator.clipboard.writeText(t.server).catch(() => {}); return toast(T('Server address copied'), 'ok'); }
    if (what === 'discord') { if (!(await api.discord.openInvite(t.discord))) toast(T('That Discord link does not work.'), 'error'); return; }
    if (what === 'open') { go('community'); const tab = $('#cm-tabs [data-t="tourney"]'); if (tab) tab.click(); return; }
    b.disabled = true;
    try { await api.account.request('POST', '/api/tournaments/join', { id: t.id }); toast(T('You are signed up!'), 'ok'); await refresh(); }
    catch (err) { toast(cleanError(err), 'error'); b.disabled = false; }
  });

  setInterval(() => {
    if (!t || document.hidden || !home.classList.contains('active')) return;
    render();
    if (isLive() && askedAtStart !== t.id) { askedAtStart = t.id; refresh(); }
  }, 1000);
  setInterval(() => { if (!document.hidden) refresh(); }, EVERY);
  addEventListener('focus', refresh);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) refresh(); });

  window.HomeTournament = { refresh, dev: (x) => { t = x; skew = 0; render(); } };
})();
