/* Slime Client – 2.28: Achievements, under the quests. Milestones (playtime, friends, cosmetics, streak, wheel spins,
   gifts, servers, kills, wins, pass level, invites) that each pay Slimepoints once. The Slime server keeps them. */
(() => {
  const wrap = $('#ach-wrap'), grid = $('#ach-grid'), allBtn = $('#ach-all');
  if (!wrap) return;
  const ICON = { play: '⏱', friends: '🤝', cosmetics: '👕', streak: '🔥', wheel: '🎡', gifts: '🎁', servers: '🌍', kills: '⚔', wins: '🏆', pass: '⭐', invites: '✉' };
  let list = [];

  const fmt = (n) => (Number.isInteger(n) ? n.toLocaleString('en-US') : n.toFixed(1));
  function render() {
    // per group: the finished ones, then the next one to do; later tiers stay hidden until then
    const groups = {};
    for (const a of list) (groups[a.group] = groups[a.group] || []).push(a);
    const shown = [];
    for (const g of Object.values(groups)) {
      const next = g.find((a) => !a.done);
      for (const a of g) if (a.claimed || a.done || a === next) shown.push(a);
    }
    shown.sort((a, b) => (b.done && !b.claimed) - (a.done && !a.claimed) || Boolean(a.claimed) - Boolean(b.claimed) || b.have / b.goal - a.have / a.goal);
    grid.innerHTML = shown.map((a, i) => {
      const pct = Math.round((a.have / a.goal) * 100), ready = a.done && !a.claimed;
      return `<div class="ach${a.claimed ? ' got' : ''}${ready ? ' ready' : ''}" style="animation-delay:${Math.min(i, 14) * 35}ms">
        <div class="ach-ic">${ICON[a.group] || '★'}</div>
        <div class="ach-b"><b>${esc(a.name)}</b><span>${esc(a.desc)}</span>
          ${a.claimed ? `<small>Done · ${new Date(a.claimed).toLocaleDateString()}</small>` : `<div class="ach-bar"><i style="width:${pct}%"></i></div><small>${fmt(a.have)} / ${fmt(a.goal)}</small>`}</div>
        ${ready ? `<button class="btn btn-gold" data-ach="${esc(a.id)}">+${a.points}</button>` : `<span class="ach-pts">${a.claimed ? '✓' : `+${a.points}`}</span>`}
      </div>`;
    }).join('');
    const ready = list.filter((a) => a.done && !a.claimed).length;
    allBtn.classList.toggle('hidden', ready < 2);
    allBtn.textContent = `Collect all (${ready})`;
  }

  async function load() {
    if (document.body.classList.contains('offline-edition')) return;
    try {
      list = (await api.account.request('GET', '/api/achievements')).result.achievements || [];
      wrap.classList.remove('hidden');
      render();
    } catch { wrap.classList.add('hidden'); }
  }
  async function claim(body, btn) {
    if (btn) { btn.classList.add('loading'); btn.disabled = true; }
    try {
      const r = await api.account.request('POST', '/api/achievements/claim', body);
      list = r.result.achievements;
      if (r.account) state.account = r.account;
      render();
      if (typeof renderAccount === 'function') renderAccount();
      toast(`+${r.result.points} Slimepoints`, 'ok');
      try { window.sfx.show('questclaim'); } catch {}
    } catch (e) {
      toast(cleanError(e), 'error');
      if (btn) { btn.classList.remove('loading'); btn.disabled = false; }
    }
  }
  grid.addEventListener('click', (e) => { const b = e.target.closest('[data-ach]'); if (b) claim({ id: b.dataset.ach }, b); });
  allBtn.addEventListener('click', () => claim({ all: true }, allBtn));

  window.ACH = { load };
})();
