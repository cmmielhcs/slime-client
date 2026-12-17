/* Slime Client – 2.26: Settings → Cloud Backup. Shows the last backup, backs up now, restores (after asking), and the
   "after playing" switch. The backing up itself happens in main/cloudbackup.js. */
(() => {
  const ago = (t) => {
    const s = Math.max(0, (Date.now() - t) / 1000);
    if (s < 60) return 'just now';
    if (s < 3600) return `${Math.floor(s / 60)} min ago`;
    if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
    const d = Math.floor(s / 86400);
    return d === 1 ? 'yesterday' : `${d} days ago`;
  };
  let card = null, info = null;
  const online = () => Boolean(state.account && state.account.online && !state.account.offline && user());

  function build() {
    const grid = $('#page-settings .settings-grid');
    if (!grid || $('#cloud-card')) return;
    card = document.createElement('div');
    card.className = 'card setting-card cloud-card';
    card.id = 'cloud-card';
    card.innerHTML = `<div class="sc-head"><div class="sc-icon"><svg viewBox="0 0 24 24"><path d="M7 18a5 5 0 1 1 1-9.9A6 6 0 0 1 19.5 10 4 4 0 0 1 18 18z"/><path d="M12 11v6M9.5 13.5 12 11l2.5 2.5"/></svg></div>
        <div><h3>Cloud Backup</h3><p>Your settings, keybinds, HUD layout, waypoints and Pack Mixer presets – safe on your Slime account and back on any PC.</p></div></div>
      <div class="cloud-status"><i></i><div><b>Checking…</b><small></small></div></div>
      <div class="sc-row"><div><b>Back up after playing</b><p>Every time you close Minecraft (and once a day).</p></div><label class="switch-row"><input type="checkbox" id="set-cloud" /><i class="switch"></i></label></div>
      <div class="cloud-btns"><button class="btn btn-accent" data-a="now"><span>Back up now</span><i class="spinner"></i></button><button class="btn btn-ghost" data-a="restore">Restore…</button></div>
      <div class="cloud-confirm hidden"><p></p><div><button class="btn btn-ghost" data-a="no">Cancel</button><button class="btn btn-accent" data-a="yes"><span>Restore</span><i class="spinner"></i></button></div><button class="cloud-prev hidden" data-a="prev">Use the backup before that one instead</button></div>`;
    // after the Colors card
    const colors = $('#theme-reset') && $('#theme-reset').closest('.setting-card');
    if (colors) colors.after(card); else grid.append(card);
    const sw = $('#set-cloud', card);
    sw.checked = !state.settings || state.settings.cloudBackup !== false;
    sw.addEventListener('change', () => saveSettings({ cloudBackup: sw.checked }));
    card.addEventListener('click', onClick);
    refresh();
  }
  async function refresh() {
    if (!card) return;
    if (!online()) return show(null, 'Sign in to your Slime account to use cloud backup.', 'off');
    try { info = await api.backup.status(); } catch (e) { return show(null, cleanError(e), 'off'); }
    show(info);
  }
  function show(b, msg, kind) {
    const st = $('.cloud-status', card);
    st.className = `cloud-status ${kind || (b ? 'ok' : 'none')}`;
    $('b', st).textContent = msg || (b ? `Last backup ${ago(b.at)}` : 'No backup yet');
    $('small', st).textContent = b ? `${new Date(b.at).toLocaleString()}${b.device ? ` · from ${b.device}` : ''} · ${b.versions.length} version${b.versions.length === 1 ? '' : 's'}, ${b.files} files` : msg ? '' : 'Back up now to keep your settings safe.';
    card.querySelectorAll('.cloud-btns button').forEach((x) => { x.disabled = !online(); });
    $('[data-a="restore"]', card).disabled = !online() || !b;
  }
  async function onClick(e) {
    const b = e.target.closest('[data-a]');
    if (!b) return;
    const a = b.dataset.a, confirmBox = $('.cloud-confirm', card);
    if (a === 'now') {
      b.classList.add('loading');
      try { info = await api.backup.now(); show(info); toast('Backed up ☁'); } catch (err) { toast(cleanError(err), 'error'); } finally { b.classList.remove('loading'); }
    } else if (a === 'restore') {
      if (!info) return;
      confirmBox.classList.remove('hidden');
      confirmBox.dataset.prev = '';
      $('p', confirmBox).innerHTML = `This puts the backup from <b>${esc(new Date(info.at).toLocaleString())}</b>${info.device ? ` (${esc(info.device)})` : ''} on this PC. What you have now is kept in a safety copy first.`;
      $('.cloud-prev', confirmBox).classList.toggle('hidden', !info.prevAt);
    } else if (a === 'prev') {
      confirmBox.dataset.prev = '1';
      $('p', confirmBox).innerHTML = `This puts the <b>older</b> backup from <b>${esc(new Date(info.prevAt).toLocaleString())}</b> on this PC. What you have now is kept in a safety copy first.`;
      $('.cloud-prev', confirmBox).classList.add('hidden');
    } else if (a === 'no') {
      confirmBox.classList.add('hidden');
    } else if (a === 'yes') {
      b.classList.add('loading');
      try {
        const r = await api.backup.restore(confirmBox.dataset.prev === '1');
        toast(`Restored ${r.files} files for ${r.versions.length} version${r.versions.length === 1 ? '' : 's'} – reloading…`);
        // the launcher's own settings (colours, font …) take effect after a reload
        setTimeout(() => location.reload(), 1200);
      } catch (err) { toast(cleanError(err), 'error'); b.classList.remove('loading'); }
    }
  }
  api.backup.onDone(({ backup }) => { info = backup; if (card) show(info); });
  const boot = setInterval(() => { if (!state.settings || !$('#theme-reset')) return; clearInterval(boot); build(); }, 400);
  // the status follows the account (sign in / out)
  let lastU = '';
  setInterval(() => { const k = user() ? user().uuid : ''; if (k !== lastU) { lastU = k; refresh(); } }, 3000);
  window.CloudBackup = { refresh };
})();
